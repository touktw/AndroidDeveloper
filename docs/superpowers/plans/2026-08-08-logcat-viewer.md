# Logcat 뷰어 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 이슈 #14 — `READ_LOGS` 권한을 안내받아 부여받은 뒤, 기기에서 바로 logcat을 실시간 스트리밍하며 최소 로그레벨/검색어로 필터링해서 볼 수 있는 새 도구를 추가한다.

**Architecture:** 새 `feature/logcat` 패키지를 기존 feature 패턴(Provider 인터페이스 + Android 구현체 + `BaseViewModel` 상속 ViewModel + Screen)으로 만든다. `Runtime.exec("logcat -v threadtime")`의 stdout을 한 줄씩 파싱해 `Flow<LogLine>`으로 흘려보내고, ViewModel이 100ms 단위로 배칭해 상태에 반영한다. 패키지명 필터는 각 줄의 PID로 `/proc/[pid]/cmdline`을 읽어 유추하며, 실패해도 태그/메시지 검색은 계속 동작한다.

**Tech Stack:** Kotlin Coroutines(Flow/Channel), Jetpack Compose Material3, Koin, JUnit 5 + MockK.

## Global Constraints

- 신규 코드는 기존 `feature/devoptions` 패턴(Provider 인터페이스 + Android 구현체 + ViewModel + Screen)을 따른다.
- ViewModel은 `com.touktw.devtool.architecture.BaseViewModel`을 상속하고, 실패는 `com.touktw.devtool.support.CommonEvent.Error(...).send()`로 알린다 — 화면에는 기존 `CommonContainer(viewModel = viewModel, ...)`가 자동으로 스낵바를 띄운다.
- 상태 갱신은 `_state.update { copy(...) }`(`BaseViewModel`이 제공하는 compare-and-set 확장, `it.copy`가 아니라 `copy`를 바로 쓴다)로 통일한다.
- 시스템 API 호출/블로킹 I/O는 반드시 `ioDispatcher`(생성자 주입, 기본값 `Dispatchers.IO`)로 감싼다. 테스트에서는 `StandardTestDispatcher`로 교체한다.
- `Result`를 삼키는 지점(`getOrNull()` 등)에는 `com.touktw.devtool.core.util.logOnFailure("...")`를 체이닝한다(`InstalledAppsProvider.kt` 참고).
- 테스트는 JUnit 5 + MockK. Robolectric/계측 테스트는 쓰지 않는다 — 실제 프로세스 실행이나 `/proc` 파일 읽기처럼 플랫폼 I/O인 코드는 다른 Provider들과 동일하게 유닛 테스트 범위 밖으로 둔다.
- `CommonContainer`의 현재 시그니처는 `content: @Composable () -> Unit`이다(패딩은 내부에서 자동 적용, `padding ->` 파라미터 없음) — `DevOptionsScreen.kt`가 이미 이 형태로 쓰고 있다.
- 스펙 문서(`docs/superpowers/specs/2026-08-08-logcat-viewer-design.md`)의 `LogcatReader` 예시 코드는 `callbackFlow` 기반이었지만, 이 플랜에서는 블로킹 read 루프를 확실히 취소시키기 위해 `flow { }` + `Job.invokeOnCompletion`으로 교체한다(Task 3에서 이유 설명). 나머지 설계는 스펙과 동일.

---

## 파일 구조

**생성:**
- `app/src/main/java/com/touktw/devtool/feature/logcat/LogcatModels.kt` — `LogLevel`, `LogLine`
- `app/src/main/java/com/touktw/devtool/feature/logcat/LogcatLineParser.kt` — 순수 파서 함수
- `app/src/main/java/com/touktw/devtool/feature/logcat/LogcatPermission.kt`
- `app/src/main/java/com/touktw/devtool/feature/logcat/PackageNameResolver.kt`
- `app/src/main/java/com/touktw/devtool/feature/logcat/LogcatReader.kt`
- `app/src/main/java/com/touktw/devtool/feature/logcat/LogcatViewModel.kt`
- `app/src/main/java/com/touktw/devtool/feature/logcat/LogcatScreen.kt`
- `app/src/main/java/com/touktw/devtool/ui/components/AdbPermissionGuide.kt`
- `app/src/test/java/com/touktw/devtool/feature/logcat/LogcatLineParserTest.kt`
- `app/src/test/java/com/touktw/devtool/feature/logcat/LogcatViewModelTest.kt`

**수정:**
- `app/src/main/java/com/touktw/devtool/feature/devoptions/DevOptionsScreen.kt` — 권한 안내 블록을 `AdbPermissionGuide`로 교체
- `app/src/main/java/com/touktw/devtool/core/di/AppModule.kt` — `LogcatReader`/`PackageNameResolver`/`LogcatViewModel` 바인딩 추가
- `app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt` — `LogcatKey` + `entry<LogcatKey>` 추가
- `app/src/main/java/com/touktw/devtool/feature/home/HomeScreen.kt` — 홈 타일 추가
- `app/src/main/AndroidManifest.xml` — `READ_LOGS` 권한 선언 추가

---

### Task 1: LogLine 모델 + 순수 파서

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/logcat/LogcatModels.kt`
- Create: `app/src/main/java/com/touktw/devtool/feature/logcat/LogcatLineParser.kt`
- Test: `app/src/test/java/com/touktw/devtool/feature/logcat/LogcatLineParserTest.kt`

**Interfaces:**
- Produces: `enum class LogLevel { VERBOSE, DEBUG, INFO, WARN, ERROR, FATAL }` (선언 순서 = 심각도 순서, `ordinal` 비교로 필터링에 사용), `data class LogLine(timestamp: String, pid: Int, tid: Int, level: LogLevel, tag: String, message: String, packageName: String? = null)`, `fun parseLogcatLine(raw: String): LogLine?`

- [ ] **Step 1: 실패하는 테스트 작성**

`app/src/test/java/com/touktw/devtool/feature/logcat/LogcatLineParserTest.kt`:

```kotlin
package com.touktw.devtool.feature.logcat

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class LogcatLineParserTest {

    @Test
    fun `parses a standard threadtime line`() {
        val raw = "08-08 15:30:12.345  1234  5678 I ActivityManager: Displayed com.example.app/.MainActivity"

        val line = parseLogcatLine(raw)

        assertEquals(
            LogLine(
                timestamp = "08-08 15:30:12.345",
                pid = 1234,
                tid = 5678,
                level = LogLevel.INFO,
                tag = "ActivityManager",
                message = "Displayed com.example.app/.MainActivity",
            ),
            line,
        )
    }

    @Test
    fun `preserves colons inside the message`() {
        val raw = "08-08 15:30:12.345  1234  5678 D MyTag: key: value: more"

        val line = parseLogcatLine(raw)

        assertEquals("key: value: more", line?.message)
    }

    @Test
    fun `maps every threadtime level character to the matching LogLevel`() {
        val cases = mapOf(
            "V" to LogLevel.VERBOSE,
            "D" to LogLevel.DEBUG,
            "I" to LogLevel.INFO,
            "W" to LogLevel.WARN,
            "E" to LogLevel.ERROR,
            "F" to LogLevel.FATAL,
        )

        cases.forEach { (char, expected) ->
            val raw = "08-08 15:30:12.345  1234  5678 $char Tag: message"
            assertEquals(expected, parseLogcatLine(raw)?.level, "level char $char")
        }
    }

    @Test
    fun `returns null for lines that do not match the threadtime format`() {
        assertNull(parseLogcatLine("--------- beginning of main"))
        assertNull(parseLogcatLine(""))
        assertNull(parseLogcatLine("not a logcat line at all"))
    }
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.logcat.LogcatLineParserTest"`
Expected: FAIL — `LogLine`/`LogLevel`/`parseLogcatLine`이 존재하지 않아 컴파일 자체가 실패한다.

- [ ] **Step 3: 최소 구현 작성**

`app/src/main/java/com/touktw/devtool/feature/logcat/LogcatModels.kt`:

```kotlin
package com.touktw.devtool.feature.logcat

enum class LogLevel { VERBOSE, DEBUG, INFO, WARN, ERROR, FATAL }

data class LogLine(
    val timestamp: String,
    val pid: Int,
    val tid: Int,
    val level: LogLevel,
    val tag: String,
    val message: String,
    val packageName: String? = null,
)
```

`app/src/main/java/com/touktw/devtool/feature/logcat/LogcatLineParser.kt`:

```kotlin
package com.touktw.devtool.feature.logcat

// logcat -v threadtime 포맷: "MM-DD HH:MM:SS.mmm  PID  TID LEVEL TAG: message"
// 예: "08-08 15:30:12.345  1234  5678 I ActivityManager: Displayed com.example/.MainActivity"
private val THREADTIME_REGEX = Regex(
    """^(\d{2}-\d{2}\s+\d{2}:\d{2}:\d{2}\.\d{3})\s+(\d+)\s+(\d+)\s+([VDIWEF])\s+([^:]*):\s?(.*)$"""
)

fun parseLogcatLine(raw: String): LogLine? {
    val match = THREADTIME_REGEX.matchEntire(raw) ?: return null
    val (timestamp, pidStr, tidStr, levelChar, tag, message) = match.destructured

    val level = when (levelChar) {
        "V" -> LogLevel.VERBOSE
        "D" -> LogLevel.DEBUG
        "I" -> LogLevel.INFO
        "W" -> LogLevel.WARN
        "E" -> LogLevel.ERROR
        "F" -> LogLevel.FATAL
        else -> return null
    }
    val pid = pidStr.toIntOrNull() ?: return null
    val tid = tidStr.toIntOrNull() ?: return null

    return LogLine(
        timestamp = timestamp,
        pid = pid,
        tid = tid,
        level = level,
        tag = tag.trim(),
        message = message,
    )
}
```

- [ ] **Step 4: 테스트 통과 확인**

Run: `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.logcat.LogcatLineParserTest"`
Expected: PASS (4 tests)

- [ ] **Step 5: 커밋**

```bash
git add app/src/main/java/com/touktw/devtool/feature/logcat/LogcatModels.kt app/src/main/java/com/touktw/devtool/feature/logcat/LogcatLineParser.kt app/src/test/java/com/touktw/devtool/feature/logcat/LogcatLineParserTest.kt
git commit -m "Logcat 라인 모델 + 순수 파서 추가"
```

---

### Task 2: AdbPermissionGuide 공용 컴포넌트 추출

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/ui/components/AdbPermissionGuide.kt`
- Modify: `app/src/main/java/com/touktw/devtool/feature/devoptions/DevOptionsScreen.kt`

**Interfaces:**
- Produces: `@Composable fun AdbPermissionGuide(command: String, onClickRefresh: () -> Unit, modifier: Modifier = Modifier)` — Task 5(`LogcatScreen`)에서 그대로 재사용한다.
- Consumes: `com.touktw.devtool.ui.components.CommonButton`(이미 존재, 시그니처 `CommonButton(modifier: Modifier = Modifier, text: String = "", enabled: Boolean = true, onClick: () -> Unit)`)

이 태스크는 동작을 바꾸지 않는 리팩터링이라 TDD 사이클 대신 "추출 → 빌드 확인" 순서로 진행한다.

- [ ] **Step 1: AdbPermissionGuide 작성**

`app/src/main/java/com/touktw/devtool/ui/components/AdbPermissionGuide.kt`:

```kotlin
package com.touktw.devtool.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

@Composable
fun AdbPermissionGuide(
    command: String,
    onClickRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Column(modifier = modifier) {
        Text("권한이 없습니다. PC에서 아래 명령어를 실행한 뒤 새로고침하세요:")
        Text(command)
        CommonButton(
            text = "명령어 복사",
            onClick = {
                val clipboard =
                    context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("adb grant command", command))
            }
        )
        CommonButton(text = "새로고침", onClick = onClickRefresh)
    }
}
```

- [ ] **Step 2: DevOptionsScreen이 이 컴포넌트를 쓰도록 교체**

`app/src/main/java/com/touktw/devtool/feature/devoptions/DevOptionsScreen.kt`에서 다음 블록(현재 파일의 `if (!hasPermission) { ... }` 내부)을:

```kotlin
            if (!hasPermission) {
                val command = SecureSettingsPermission.grantCommand(context)
                Text("권한이 없습니다. PC에서 아래 명령어를 실행한 뒤 새로고침하세요:")
                Text(command)
                CommonButton(
                    text = "명령어 복사",
                    onClick = {
                        val clipboard =
                            context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(
                            ClipData.newPlainText(
                                "adb grant command",
                                command
                            )
                        )
                    }
                )
                CommonButton(text = "새로고침", onClick = onClickRefresh)
            } else {
```

다음으로 교체:

```kotlin
            if (!hasPermission) {
                AdbPermissionGuide(
                    command = SecureSettingsPermission.grantCommand(context),
                    onClickRefresh = onClickRefresh,
                )
            } else {
```

파일 상단 import에서 더 이상 쓰지 않는 `android.content.ClipData`, `android.content.ClipboardManager`, `android.content.Context`, `com.touktw.devtool.ui.components.CommonButton`를 제거하고 `com.touktw.devtool.ui.components.AdbPermissionGuide`를 추가한다(단, `android.content.Context`가 `LocalContext.current`의 타입으로 다른 곳에서 쓰이는지 먼저 확인 — `val context = LocalContext.current` 자체는 import 불필요).

- [ ] **Step 3: 빌드 확인**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL, `DevOptionsScreen.kt`에 미사용 import 경고 없음

- [ ] **Step 4: 커밋**

```bash
git add app/src/main/java/com/touktw/devtool/ui/components/AdbPermissionGuide.kt app/src/main/java/com/touktw/devtool/feature/devoptions/DevOptionsScreen.kt
git commit -m "adb 권한 안내 UI를 AdbPermissionGuide로 추출"
```

---

### Task 3: LogcatPermission, PackageNameResolver, LogcatReader

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/logcat/LogcatPermission.kt`
- Create: `app/src/main/java/com/touktw/devtool/feature/logcat/PackageNameResolver.kt`
- Create: `app/src/main/java/com/touktw/devtool/feature/logcat/LogcatReader.kt`

**Interfaces:**
- Consumes: `parseLogcatLine(raw: String): LogLine?`(Task 1), `com.touktw.devtool.core.util.logOnFailure`(기존)
- Produces: `object LogcatPermission { fun isGranted(context: Context): Boolean; fun grantCommand(context: Context): String }`, `interface PackageNameResolver { fun resolve(pid: Int): String? }`, `interface LogcatReader { fun start(): Flow<LogLine> }`

이 세 클래스는 전부 실제 OS 프로세스 실행/`/proc` 파일 읽기 같은 플랫폼 I/O라, 다른 Provider들(`AndroidDeviceInfoProvider`, `AndroidInstalledAppsProvider`)과 동일하게 유닛 테스트를 작성하지 않는다. 대신 Task 4에서 인터페이스를 가짜로 대체해 `LogcatViewModel`을 테스트한다.

- [ ] **Step 1: LogcatPermission 작성**

`app/src/main/java/com/touktw/devtool/feature/logcat/LogcatPermission.kt`:

```kotlin
package com.touktw.devtool.feature.logcat

import android.content.Context
import android.content.pm.PackageManager

object LogcatPermission {
    private const val PERMISSION = "android.permission.READ_LOGS"

    fun isGranted(context: Context): Boolean =
        context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    fun grantCommand(context: Context): String =
        "adb shell pm grant ${context.packageName} $PERMISSION"
}
```

- [ ] **Step 2: PackageNameResolver 작성**

`app/src/main/java/com/touktw/devtool/feature/logcat/PackageNameResolver.kt`:

```kotlin
package com.touktw.devtool.feature.logcat

import com.touktw.devtool.core.util.logOnFailure
import java.io.File

interface PackageNameResolver {
    fun resolve(pid: Int): String?
}

/**
 * /proc/[pid]/cmdline로 패키지명을 유추한다. ActivityManager.getRunningAppProcesses()는
 * API 21+ 샌드박스 정책상 자기 앱 프로세스만 반환하므로 쓸 수 없다 — 이 방식은 로그 줄에
 * 이미 찍혀 있는 PID 하나만 조회하므로 그 제약과 무관하다. 다만 기기의 SELinux 정책에
 * 따라 다른 프로세스의 /proc/[pid]/cmdline 읽기가 막힐 수 있어 100% 보장되지는 않는다 —
 * 이 경우 null을 반환해 해당 줄의 패키지명 매칭만 빠지고, 태그/메시지 검색은 정상 동작한다.
 */
class ProcCmdlinePackageNameResolver : PackageNameResolver {
    private val cache = mutableMapOf<Int, String?>()

    override fun resolve(pid: Int): String? = cache.getOrPut(pid) {
        runCatching {
            File("/proc/$pid/cmdline").readText()
                .substringBefore('\u0000')
                .takeIf { it.isNotBlank() }
        }.logOnFailure("Failed to resolve package name for pid=$pid").getOrNull()
    }
}
```

- [ ] **Step 3: LogcatReader 작성**

`app/src/main/java/com/touktw/devtool/feature/logcat/LogcatReader.kt`:

```kotlin
package com.touktw.devtool.feature.logcat

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.job

interface LogcatReader {
    /** 호출한 쪽이 IO 디스패처에서 collect해야 한다 — 내부가 블로킹 read 루프다. */
    fun start(): Flow<LogLine>
}

class AndroidLogcatReader : LogcatReader {
    override fun start(): Flow<LogLine> = flow {
        val process = Runtime.getRuntime().exec(arrayOf("logcat", "-v", "threadtime"))
        // readLine()은 블로킹 호출이라 코루틴 취소만으로는 중간에 끊을 수 없다. 코루틴의
        // Job이 끝나는 즉시(취소 포함) process.destroy()가 실행되도록 등록해두면,
        // process.inputStream이 닫히면서 블로킹 중이던 readLine()이 IOException으로
        // 풀려난다 - Runtime.exec 기반 블로킹 루프를 취소 가능하게 만드는 표준 패턴이다.
        currentCoroutineContext().job.invokeOnCompletion { process.destroy() }

        val bufferedReader = process.inputStream.bufferedReader()
        try {
            while (true) {
                val raw = bufferedReader.readLine() ?: break
                parseLogcatLine(raw)?.let { emit(it) }
            }
        } finally {
            process.destroy()
        }
    }
}
```

- [ ] **Step 4: 빌드 확인**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 5: 커밋**

```bash
git add app/src/main/java/com/touktw/devtool/feature/logcat/LogcatPermission.kt app/src/main/java/com/touktw/devtool/feature/logcat/PackageNameResolver.kt app/src/main/java/com/touktw/devtool/feature/logcat/LogcatReader.kt
git commit -m "Logcat 권한/패키지명 조회/프로세스 리더 추가"
```

---

### Task 4: LogcatViewModel

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/logcat/LogcatViewModel.kt`
- Test: `app/src/test/java/com/touktw/devtool/feature/logcat/LogcatViewModelTest.kt`

**Interfaces:**
- Consumes: `LogcatReader.start(): Flow<LogLine>`(Task 3), `PackageNameResolver.resolve(pid: Int): String?`(Task 3), `CommonEvent.Error`/`BaseViewModel`(기존)
- Produces: `data class LogcatUiState(hasPermission: Boolean = false, isStreaming: Boolean = false, lines: List<LogLine> = emptyList(), searchQuery: String = "", minLevel: LogLevel = LogLevel.VERBOSE) { val displayedLines: List<LogLine> }`, `class LogcatViewModel(reader: LogcatReader, packageNameResolver: PackageNameResolver, hasPermission: () -> Boolean, ioDispatcher: CoroutineDispatcher = Dispatchers.IO, batchWindowMs: Long = 100) : BaseViewModel()` — 공개 함수 `refreshPermission()`, `updateSearchQuery(query: String)`, `updateMinLevel(level: LogLevel)`, `clear()`, 프로퍼티 `state: StateFlow<LogcatUiState>`, `event`(`BaseViewModel`에서 상속)

- [ ] **Step 1: 실패하는 테스트 작성**

`app/src/test/java/com/touktw/devtool/feature/logcat/LogcatViewModelTest.kt`:

```kotlin
package com.touktw.devtool.feature.logcat

import com.touktw.devtool.support.CommonEvent
import com.touktw.devtool.support.Event
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@ExperimentalCoroutinesApi
class LogcatViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    private val infoLine = LogLine("08-08 10:00:00.000", 100, 100, LogLevel.INFO, "TagA", "info message")
    private val warnLine = LogLine("08-08 10:00:00.100", 200, 200, LogLevel.WARN, "TagB", "warn message")
    private val errorLine = LogLine("08-08 10:00:00.200", 300, 300, LogLevel.ERROR, "TagC", "error message")

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `streams lines from the reader into state when permission is granted`() = runTest(dispatcher) {
        val reader = mockk<LogcatReader> { every { start() } returns flowOf(infoLine, warnLine) }
        val resolver = mockk<PackageNameResolver> { every { resolve(any()) } returns null }

        val viewModel = LogcatViewModel(reader, resolver, hasPermission = { true }, ioDispatcher = dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(listOf(infoLine, warnLine), viewModel.state.value.lines)
    }

    @Test
    fun `resolves package name for each line via the injected resolver`() = runTest(dispatcher) {
        val reader = mockk<LogcatReader> { every { start() } returns flowOf(infoLine) }
        val resolver = mockk<PackageNameResolver> { every { resolve(100) } returns "com.example.app" }

        val viewModel = LogcatViewModel(reader, resolver, hasPermission = { true }, ioDispatcher = dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals("com.example.app", viewModel.state.value.lines.single().packageName)
    }

    @Test
    fun `minLevel filters displayedLines but keeps lines intact`() = runTest(dispatcher) {
        val reader = mockk<LogcatReader> { every { start() } returns flowOf(infoLine, warnLine, errorLine) }
        val resolver = mockk<PackageNameResolver> { every { resolve(any()) } returns null }
        val viewModel = LogcatViewModel(reader, resolver, hasPermission = { true }, ioDispatcher = dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.updateMinLevel(LogLevel.WARN)

        assertEquals(3, viewModel.state.value.lines.size)
        assertEquals(listOf(warnLine, errorLine), viewModel.state.value.displayedLines)
    }

    @Test
    fun `searchQuery matches tag, message, or resolved package name`() = runTest(dispatcher) {
        val reader = mockk<LogcatReader> { every { start() } returns flowOf(infoLine, warnLine, errorLine) }
        val resolver = mockk<PackageNameResolver> {
            every { resolve(100) } returns null
            every { resolve(200) } returns null
            every { resolve(300) } returns "com.example.target"
        }
        val viewModel = LogcatViewModel(reader, resolver, hasPermission = { true }, ioDispatcher = dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.updateSearchQuery("TagA")
        assertEquals(listOf(infoLine), viewModel.state.value.displayedLines)

        viewModel.updateSearchQuery("warn message")
        assertEquals(listOf(warnLine), viewModel.state.value.displayedLines)

        viewModel.updateSearchQuery("example.target")
        assertEquals(listOf(errorLine.copy(packageName = "com.example.target")), viewModel.state.value.displayedLines)
    }

    @Test
    fun `clear empties lines without stopping the stream`() = runTest(dispatcher) {
        val source = MutableSharedFlow<LogLine>()
        val reader = mockk<LogcatReader> { every { start() } returns source }
        val resolver = mockk<PackageNameResolver> { every { resolve(any()) } returns null }
        val viewModel = LogcatViewModel(reader, resolver, hasPermission = { true }, ioDispatcher = dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        source.emit(infoLine)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(1, viewModel.state.value.lines.size)

        viewModel.clear()
        assertTrue(viewModel.state.value.lines.isEmpty())

        source.emit(warnLine)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(listOf(warnLine), viewModel.state.value.lines)
    }

    @Test
    fun `does not start streaming when permission is not granted`() = runTest(dispatcher) {
        val reader = mockk<LogcatReader>()
        val resolver = mockk<PackageNameResolver>()

        val viewModel = LogcatViewModel(reader, resolver, hasPermission = { false }, ioDispatcher = dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        assertFalse(viewModel.state.value.isStreaming)
        assertTrue(viewModel.state.value.lines.isEmpty())
        verify(exactly = 0) { reader.start() }
    }

    @Test
    fun `refreshPermission starts streaming once permission becomes available`() = runTest(dispatcher) {
        var granted = false
        val reader = mockk<LogcatReader> { every { start() } returns flowOf(infoLine) }
        val resolver = mockk<PackageNameResolver> { every { resolve(any()) } returns null }
        val viewModel = LogcatViewModel(reader, resolver, hasPermission = { granted }, ioDispatcher = dispatcher)
        dispatcher.scheduler.advanceUntilIdle()
        assertTrue(viewModel.state.value.lines.isEmpty())

        granted = true
        viewModel.refreshPermission()
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(listOf(infoLine), viewModel.state.value.lines)
    }

    @Test
    fun `sends an error event and stops streaming when the reader throws`() = runTest(dispatcher) {
        val reader = mockk<LogcatReader> { every { start() } returns flow { throw RuntimeException("boom") } }
        val resolver = mockk<PackageNameResolver>()
        val viewModel = LogcatViewModel(reader, resolver, hasPermission = { true }, ioDispatcher = dispatcher)

        val events = mutableListOf<Event>()
        val collectJob = launch { viewModel.event.toList(events) }
        dispatcher.scheduler.advanceUntilIdle()
        collectJob.cancel()

        assertFalse(viewModel.state.value.isStreaming)
        assertEquals(1, events.size)
        assertEquals("boom", (events.single() as CommonEvent.Error).message)
    }
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.logcat.LogcatViewModelTest"`
Expected: FAIL — `LogcatViewModel`이 존재하지 않아 컴파일 실패

- [ ] **Step 3: LogcatViewModel 구현**

`app/src/main/java/com/touktw/devtool/feature/logcat/LogcatViewModel.kt`:

```kotlin
package com.touktw.devtool.feature.logcat

import androidx.lifecycle.viewModelScope
import com.touktw.devtool.architecture.BaseViewModel
import com.touktw.devtool.support.CommonEvent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class LogcatUiState(
    val hasPermission: Boolean = false,
    val isStreaming: Boolean = false,
    val lines: List<LogLine> = emptyList(),
    val searchQuery: String = "",
    val minLevel: LogLevel = LogLevel.VERBOSE,
) {
    val displayedLines: List<LogLine>
        get() = lines
            .filter { it.level.ordinal >= minLevel.ordinal }
            .filter {
                searchQuery.isBlank() ||
                    it.tag.contains(searchQuery, ignoreCase = true) ||
                    it.message.contains(searchQuery, ignoreCase = true) ||
                    it.packageName?.contains(searchQuery, ignoreCase = true) == true
            }
}

@OptIn(ExperimentalCoroutinesApi::class)
class LogcatViewModel(
    private val reader: LogcatReader,
    private val packageNameResolver: PackageNameResolver,
    private val hasPermission: () -> Boolean,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val batchWindowMs: Long = 100,
) : BaseViewModel() {

    private val _state = MutableStateFlow(LogcatUiState())
    val state: StateFlow<LogcatUiState> = _state.asStateFlow()

    init {
        refreshPermission()
    }

    fun refreshPermission() {
        val granted = hasPermission()
        _state.update { copy(hasPermission = granted) }
        if (granted && !_state.value.isStreaming) {
            startStreaming()
        }
    }

    fun updateSearchQuery(query: String) {
        _state.update { copy(searchQuery = query) }
    }

    fun updateMinLevel(level: LogLevel) {
        _state.update { copy(minLevel = level) }
    }

    fun clear() {
        _state.update { copy(lines = emptyList()) }
    }

    private fun startStreaming() {
        _state.update { copy(isStreaming = true) }
        viewModelScope.launch {
            val channel: ReceiveChannel<LogLine> = reader.start()
                .map { line -> line.copy(packageName = packageNameResolver.resolve(line.pid)) }
                .flowOn(ioDispatcher)
                .catch { e ->
                    CommonEvent.Error(
                        e.message?.takeIf { it.isNotBlank() } ?: "logcat 스트림을 시작하지 못했습니다"
                    ).send()
                }
                .produceIn(this)

            while (isActive) {
                val first = channel.receiveCatching().getOrNull() ?: break
                val batch = mutableListOf(first)
                withTimeoutOrNull(batchWindowMs) {
                    while (true) {
                        val next = channel.receiveCatching().getOrNull() ?: return@withTimeoutOrNull
                        batch.add(next)
                    }
                }
                _state.update { copy(lines = lines + batch) }
            }
            _state.update { copy(isStreaming = false) }
        }
    }
}
```

`onCleared()`를 따로 오버라이드하지 않는다 — `viewModelScope`는 ViewModel이 정리될 때 자동으로 취소되고, 그 취소가 `produceIn`의 producer 코루틴을 거쳐 `LogcatReader.start()`(Task 3의 `flow { }` + `invokeOnCompletion`)까지 전파되어 프로세스가 정리된다.

- [ ] **Step 4: 테스트 통과 확인**

Run: `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.logcat.LogcatViewModelTest"`
Expected: PASS (8 tests)

- [ ] **Step 5: 커밋**

```bash
git add app/src/main/java/com/touktw/devtool/feature/logcat/LogcatViewModel.kt app/src/test/java/com/touktw/devtool/feature/logcat/LogcatViewModelTest.kt
git commit -m "LogcatViewModel 추가: 배칭 스트리밍 + 레벨/검색어 필터링"
```

---

### Task 5: LogcatScreen

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/logcat/LogcatScreen.kt`

**Interfaces:**
- Consumes: `LogcatViewModel`(Task 4), `AdbPermissionGuide`(Task 2), `LogcatPermission`(Task 3), `com.touktw.devtool.ui.components.CommonContainer(title: String, viewModel: BaseViewModel? = null, content: @Composable () -> Unit)`(기존), `com.touktw.devtool.ui.components.CommonButton`(기존)

Compose UI라 이 프로젝트의 다른 화면들과 동일하게 별도 유닛 테스트는 작성하지 않는다(빌드 확인으로 대체).

- [ ] **Step 1: LogcatScreen 작성**

`app/src/main/java/com/touktw/devtool/feature/logcat/LogcatScreen.kt`:

```kotlin
package com.touktw.devtool.feature.logcat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.touktw.devtool.ui.components.AdbPermissionGuide
import com.touktw.devtool.ui.components.CommonButton
import com.touktw.devtool.ui.components.CommonContainer
import org.koin.androidx.compose.koinViewModel

private val LogWarnColor = Color(0xFFFFA000)

@Composable
fun LogcatScreen(viewModel: LogcatViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current

    CommonContainer(
        title = "Logcat",
        viewModel = viewModel,
    ) {
        if (!state.hasPermission) {
            AdbPermissionGuide(
                command = LogcatPermission.grantCommand(context),
                onClickRefresh = viewModel::refreshPermission,
                modifier = Modifier.padding(16.dp),
            )
            return@CommonContainer
        }

        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = viewModel::updateSearchQuery,
                    label = { Text("검색") },
                    modifier = Modifier.weight(1f),
                )
                CommonButton(text = "지우기", onClick = viewModel::clear)
            }

            var levelMenuExpanded by remember { mutableStateOf(false) }
            Box(modifier = Modifier.padding(vertical = 8.dp)) {
                CommonButton(
                    text = "최소 레벨: ${state.minLevel}",
                    onClick = { levelMenuExpanded = true },
                )
                DropdownMenu(
                    expanded = levelMenuExpanded,
                    onDismissRequest = { levelMenuExpanded = false },
                ) {
                    LogLevel.entries.forEach { level ->
                        DropdownMenuItem(
                            text = { Text(level.name) },
                            onClick = {
                                viewModel.updateMinLevel(level)
                                levelMenuExpanded = false
                            }
                        )
                    }
                }
            }

            val listState = rememberLazyListState()
            LaunchedEffect(state.displayedLines.size) {
                if (state.displayedLines.isNotEmpty()) {
                    listState.scrollToItem(state.displayedLines.size - 1)
                }
            }

            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                items(state.displayedLines) { line ->
                    Text(
                        text = "${line.timestamp} ${line.tag}: ${line.message}",
                        color = when (line.level) {
                            LogLevel.FATAL, LogLevel.ERROR -> MaterialTheme.colorScheme.error
                            LogLevel.WARN -> LogWarnColor
                            LogLevel.INFO -> MaterialTheme.colorScheme.onSurface
                            LogLevel.DEBUG, LogLevel.VERBOSE -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}
```

- [ ] **Step 2: 빌드 확인**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: 커밋**

```bash
git add app/src/main/java/com/touktw/devtool/feature/logcat/LogcatScreen.kt
git commit -m "LogcatScreen 추가: 검색/레벨 필터 + 자동 스크롤 로그 목록"
```

---

### Task 6: DI/네비게이션/홈 타일/매니페스트 연결

**Files:**
- Modify: `app/src/main/java/com/touktw/devtool/core/di/AppModule.kt`
- Modify: `app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt`
- Modify: `app/src/main/java/com/touktw/devtool/feature/home/HomeScreen.kt`
- Modify: `app/src/main/AndroidManifest.xml`

**Interfaces:**
- Consumes: `LogcatReader`/`AndroidLogcatReader`/`PackageNameResolver`/`ProcCmdlinePackageNameResolver`/`LogcatPermission`(Task 3), `LogcatViewModel`(Task 4), `LogcatScreen`(Task 5)

- [ ] **Step 1: AppModule.kt에 바인딩 추가**

`app/src/main/java/com/touktw/devtool/core/di/AppModule.kt` 상단 import 블록에 추가:

```kotlin
import com.touktw.devtool.feature.logcat.AndroidLogcatReader
import com.touktw.devtool.feature.logcat.LogcatPermission
import com.touktw.devtool.feature.logcat.LogcatReader
import com.touktw.devtool.feature.logcat.LogcatViewModel
import com.touktw.devtool.feature.logcat.PackageNameResolver
import com.touktw.devtool.feature.logcat.ProcCmdlinePackageNameResolver
```

`val appModule = module { ... }` 블록 안, `viewModel { (packageName: String) -> AppDetailViewModel(packageName, get()) }` 다음 줄에 추가:

```kotlin
    single<LogcatReader> { AndroidLogcatReader() }
    single<PackageNameResolver> { ProcCmdlinePackageNameResolver() }
    viewModel {
        LogcatViewModel(
            reader = get(),
            packageNameResolver = get(),
            hasPermission = { LogcatPermission.isGranted(androidContext()) },
        )
    }
```

- [ ] **Step 2: Navigation.kt에 NavKey/entry 추가**

`app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt` import 블록에 추가:

```kotlin
import com.touktw.devtool.feature.logcat.LogcatScreen
```

`@Serializable data object AddQuickLaunchKey : NavKey` 다음 줄에 추가:

```kotlin

@Serializable
data object LogcatKey : NavKey
```

`entryProvider { ... }` 블록 안, `entry<DevOptionsKey> { DevOptionsScreen() }` 다음 줄에 추가:

```kotlin
            entry<LogcatKey> { LogcatScreen() }
```

- [ ] **Step 3: HomeScreen.kt에 타일 추가**

`app/src/main/java/com/touktw/devtool/feature/home/HomeScreen.kt` import 블록에 추가:

```kotlin
import com.touktw.devtool.core.ui.LogcatKey
```

`defaultHomeTools` 리스트에 추가:

```kotlin
    HomeTool("logcat", "Logcat", LogcatKey),
```

- [ ] **Step 4: 매니페스트에 권한 선언**

`app/src/main/AndroidManifest.xml`의 `<uses-permission android:name="android.permission.WRITE_SECURE_SETTINGS" />` 다음 줄에 추가:

```xml
    <uses-permission android:name="android.permission.READ_LOGS" />
```

(`WRITE_SECURE_SETTINGS`와 마찬가지로 매니페스트 선언만으로는 자동 부여되지 않는다 — `adb shell pm grant`로만 부여 가능.)

- [ ] **Step 5: 전체 빌드/테스트 확인**

Run: `./gradlew testDebugUnitTest assembleDebug`
Expected: BUILD SUCCESSFUL, 전체 유닛 테스트 통과(기존 테스트 + 이번에 추가한 12개: `LogcatLineParserTest` 4개 + `LogcatViewModelTest` 8개)

- [ ] **Step 6: 커밋**

```bash
git add app/src/main/java/com/touktw/devtool/core/di/AppModule.kt app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt app/src/main/java/com/touktw/devtool/feature/home/HomeScreen.kt app/src/main/AndroidManifest.xml
git commit -m "Logcat 뷰어를 DI/네비게이션/홈 화면에 연결 (#14)"
```

---

## 셀프 리뷰 결과

- **스펙 커버리지**: 스펙의 아키텍처(LogcatModels/LogcatPermission/LogcatReader/PackageNameResolver/LogcatViewModel/LogcatScreen), AdbPermissionGuide 추출, 네비게이션/홈/DI/매니페스트, 테스트 범위 전부 Task 1~6에 매핑됨.
- **스펙과의 차이**: `LogcatReader`의 `callbackFlow` 예시를 `flow { } + Job.invokeOnCompletion`으로 교체(Global Constraints/Task 3에 명시) — `callbackFlow`는 `awaitClose`가 producer 블록의 나머지 코드가 끝난 뒤에야 실행되므로, 블로킹 read 루프 도중에는 취소가 프로세스를 정리하지 못하는 문제가 있었음. `LogcatUiState.displayedLines`는 스펙에 없던 필드지만 `AddQuickLaunchUiState.displayedApps`의 기존 컨벤션을 따라 추가(패키지명은 파서가 아니라 ViewModel이 스트리밍 시점에 `LogLine.copy(packageName = ...)`로 채워 넣으므로, 필터링 자체는 `PackageNameResolver` 의존성 없이 순수 계산 가능).
- **타입 일관성**: `LogcatReader.start()`/`PackageNameResolver.resolve()`/`LogcatViewModel` 생성자 파라미터 이름과 타입이 Task 3~4에서 동일하게 유지됨.
