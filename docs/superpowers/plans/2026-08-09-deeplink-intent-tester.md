# 딥링크/인텐트 테스터 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** URI를 입력해 `ACTION_VIEW` Intent를 바로 실행하고, 최근 실행한 URI 히스토리를 보고 재실행/삭제할 수 있는 `feature/intents` 도구를 추가한다 (이슈 #15).

**Architecture:** 새 `feature/intents` 패키지에 SharedPreferences 기반 `IntentHistoryStore`, `Context`를 들고 있지 않은 `DeepLinkTesterViewModel`(BaseViewModel), `startActivity`를 실제로 호출하는 `DeepLinkTesterScreen`을 추가한다. 기존 `feature/quicklaunch`(Store/ViewModel 분리, Screen이 startActivity 담당) 및 `feature/logcat`(`CommonContainer(viewModel=...)` 를 통한 `CommonEvent.Error` 스낵바) 패턴을 그대로 재사용한다.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), Koin, Navigation 3, JUnit 5 + MockK.

## Global Constraints

- 새 패키지 경로: `com.touktw.devtool.feature.intents` (파일 위치: `app/src/main/java/com/touktw/devtool/feature/intents/`)
- 히스토리 최대 20개, 초과 시 가장 오래된 항목부터 제거, 동일 URI 재기록 시 기존 위치 제거 후 맨 앞으로 이동(dedup)
- 히스토리 저장 포맷: SharedPreferences 문자열 하나에 `\n`으로 join (`,` 금지 — URI에 쉼표가 포함될 수 있음)
- 에러 메시지 문구는 정확히 `"실행할 수 있는 앱이 없습니다."`
- `DeepLinkTesterViewModel`은 `Context`를 생성자로 받지 않는다 — 실제 `startActivity`는 Screen의 책임
- 테스트는 JUnit 5(`org.junit.jupiter.api.*`) + MockK, Robolectric/Compose UI 테스트는 사용하지 않음(기존 프로젝트 정책)
- `IntentHistoryStore`와 `support/Context.kt`의 `launchUri` 확장은 기존 `PinnedAppsStore`/`launchApp`과 동일하게 별도 유닛 테스트를 만들지 않는다(SharedPreferences/플랫폼 I/O 래퍼는 테스트 범위 밖 — 기존 컨벤션)
- 홈 화면 도구 id는 정확히 `"deeplink_tester"`, 제목은 `"딥링크 테스터"`
- 참고 스펙: `docs/superpowers/specs/2026-08-09-deeplink-intent-tester-design.md`

---

### Task 1: IntentHistoryStore

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/intents/IntentHistoryStore.kt`

**Interfaces:**
- Consumes: `android.content.Context`, `androidx.core.content.edit`(기존 `PinnedAppsStore.kt`와 동일한 import)
- Produces: `class IntentHistoryStore(context: Context)`, `fun load(): List<String>`, `fun record(uri: String)`, `fun remove(uri: String)` — Task 3(`DeepLinkTesterViewModel`)이 생성자로 주입받아 사용.

- [ ] **Step 1: 파일 작성**

```kotlin
package com.touktw.devtool.feature.intents

import android.content.Context
import androidx.core.content.edit

private const val PREFS_NAME = "intent_history"
private const val KEY_HISTORY = "history"
private const val MAX_HISTORY = 20

class IntentHistoryStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): List<String> =
        prefs.getString(KEY_HISTORY, null)?.split("\n")?.filter { it.isNotBlank() } ?: emptyList()

    /** [uri]를 최상단으로 올린다. 이미 있으면 기존 위치에서 제거 후 다시 맨 앞에 추가(dedup). */
    fun record(uri: String) {
        val updated = listOf(uri) + load().filter { it != uri }
        save(updated.take(MAX_HISTORY))
    }

    fun remove(uri: String) {
        save(load().filter { it != uri })
    }

    private fun save(list: List<String>) {
        prefs.edit { putString(KEY_HISTORY, list.joinToString("\n")) }
    }
}
```

- [ ] **Step 2: 컴파일 확인**

Run: `./gradlew compileDebugKotlin`
Expected: BUILD SUCCESSFUL (아직 이 클래스를 쓰는 곳이 없어도 그 자체로 컴파일되어야 함)

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/touktw/devtool/feature/intents/IntentHistoryStore.kt
git commit -m "feat: IntentHistoryStore로 딥링크 실행 히스토리 저장"
```

---

### Task 2: Context.launchUri 확장 함수

**Files:**
- Modify: `app/src/main/java/com/touktw/devtool/support/Context.kt`

**Interfaces:**
- Consumes: `com.touktw.devtool.core.util.logOnFailure` (기존 `fun <T> Result<T>.logOnFailure(message: String? = null): Result<T>`, 이미 이 파일에서 `launchApp`이 사용 중)
- Produces: `fun Context.launchUri(uri: String): Boolean` — Task 4(`DeepLinkTesterScreen`)에서 사용.

- [ ] **Step 1: 기존 파일에 함수 추가**

`app/src/main/java/com/touktw/devtool/support/Context.kt`의 `launchApp` 함수 바로 아래에 추가하고, 상단 import에 `android.content.Intent`, `android.net.Uri`를 추가한다.

파일 상단 import 블록을 다음과 같이 수정:

```kotlin
package com.touktw.devtool.support

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.touktw.devtool.core.util.logOnFailure
import timber.log.Timber
```

`launchApp` 함수 바로 다음에 추가:

```kotlin
/** [uri]로 ACTION_VIEW Intent를 실행한다. 매칭되는 앱이 없으면(ActivityNotFoundException 등) false를 반환한다. */
fun Context.launchUri(uri: String): Boolean =
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))) }
        .logOnFailure("Failed to launch URI: $uri")
        .isSuccess
```

- [ ] **Step 2: 컴파일 확인**

Run: `./gradlew compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/touktw/devtool/support/Context.kt
git commit -m "feat: Context.launchUri로 성공 여부를 반환하는 ACTION_VIEW 실행 확장 추가"
```

---

### Task 3: DeepLinkTesterViewModel (TDD)

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/intents/DeepLinkTesterViewModel.kt`
- Test: `app/src/test/java/com/touktw/devtool/feature/intents/DeepLinkTesterViewModelTest.kt`

**Interfaces:**
- Consumes: `IntentHistoryStore`(Task 1) — `load(): List<String>`, `record(uri: String)`, `remove(uri: String)`; `com.touktw.devtool.architecture.BaseViewModel`(`protected fun Event.send()`, `protected fun <T> MutableStateFlow<T>.update(update: T.() -> T)`); `com.touktw.devtool.support.CommonEvent`
- Produces:
  - `data class DeepLinkTesterUiState(val uriInput: String = "", val history: List<String> = emptyList())`
  - `class DeepLinkTesterViewModel(private val historyStore: IntentHistoryStore) : BaseViewModel()`
    - `val state: StateFlow<DeepLinkTesterUiState>`
    - `fun onUriInputChange(value: String)`
    - `fun prepareLaunch(uri: String): String?`
    - `fun reportLaunchFailed()`
    - `fun deleteHistoryItem(uri: String)`
  - Task 4(`DeepLinkTesterScreen`), Task 6(`AppModule.kt`)가 이 시그니처를 그대로 사용.

- [ ] **Step 1: 실패하는 테스트 작성**

```kotlin
package com.touktw.devtool.feature.intents

import com.touktw.devtool.support.CommonEvent
import com.touktw.devtool.support.Event
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@ExperimentalCoroutinesApi
class DeepLinkTesterViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state loads history from the store`() {
        val store = mockk<IntentHistoryStore> { every { load() } returns listOf("myapp://a", "myapp://b") }

        val viewModel = DeepLinkTesterViewModel(store)

        assertEquals(listOf("myapp://a", "myapp://b"), viewModel.state.value.history)
    }

    @Test
    fun `prepareLaunch with blank input does nothing and returns null`() {
        val store = mockk<IntentHistoryStore> { every { load() } returns emptyList() }
        val viewModel = DeepLinkTesterViewModel(store)

        val result = viewModel.prepareLaunch("   ")

        assertNull(result)
        verify(exactly = 0) { store.record(any()) }
    }

    @Test
    fun `prepareLaunch trims input, records it, and updates state`() {
        val store = mockk<IntentHistoryStore>(relaxed = true) {
            every { load() } returnsMany listOf(emptyList(), listOf("myapp://a"))
        }
        val viewModel = DeepLinkTesterViewModel(store)

        val result = viewModel.prepareLaunch("  myapp://a  ")

        assertEquals("myapp://a", result)
        verify { store.record("myapp://a") }
        assertEquals("myapp://a", viewModel.state.value.uriInput)
        assertEquals(listOf("myapp://a"), viewModel.state.value.history)
    }

    @Test
    fun `deleteHistoryItem removes from store and updates state`() {
        val store = mockk<IntentHistoryStore>(relaxed = true) {
            every { load() } returnsMany listOf(listOf("myapp://a"), emptyList())
        }
        val viewModel = DeepLinkTesterViewModel(store)
        assertEquals(listOf("myapp://a"), viewModel.state.value.history)

        viewModel.deleteHistoryItem("myapp://a")

        verify { store.remove("myapp://a") }
        assertEquals(emptyList<String>(), viewModel.state.value.history)
    }

    @Test
    fun `reportLaunchFailed sends an error event`() = runTest(dispatcher) {
        val store = mockk<IntentHistoryStore> { every { load() } returns emptyList() }
        val viewModel = DeepLinkTesterViewModel(store)

        val events = mutableListOf<Event>()
        val collectJob = launch { viewModel.event.toList(events) }
        viewModel.reportLaunchFailed()
        dispatcher.scheduler.advanceUntilIdle()
        collectJob.cancel()

        assertEquals(1, events.size)
        assertEquals("실행할 수 있는 앱이 없습니다.", (events.single() as CommonEvent.Error).message)
    }
}
```

- [ ] **Step 2: 테스트 실행 → 컴파일 실패(구현체 없음) 확인**

Run: `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.intents.DeepLinkTesterViewModelTest"`
Expected: FAIL (컴파일 에러 — `DeepLinkTesterViewModel`, `DeepLinkTesterUiState`가 존재하지 않음)

- [ ] **Step 3: 최소 구현 작성**

```kotlin
package com.touktw.devtool.feature.intents

import com.touktw.devtool.architecture.BaseViewModel
import com.touktw.devtool.support.CommonEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DeepLinkTesterUiState(
    val uriInput: String = "",
    val history: List<String> = emptyList(),
)

class DeepLinkTesterViewModel(
    private val historyStore: IntentHistoryStore,
) : BaseViewModel() {

    private val _state = MutableStateFlow(DeepLinkTesterUiState(history = historyStore.load()))
    val state: StateFlow<DeepLinkTesterUiState> = _state.asStateFlow()

    fun onUriInputChange(value: String) {
        _state.update { copy(uriInput = value) }
    }

    /**
     * 공백이면 아무 것도 하지 않고 null을 반환한다. 그 외에는 trim한 URI를 히스토리에 기록하고
     * 입력 필드도 그 값으로 맞춘 뒤, Screen이 실제 startActivity에 사용할 URI 문자열을 반환한다.
     */
    fun prepareLaunch(uri: String): String? {
        val trimmed = uri.trim()
        if (trimmed.isEmpty()) return null
        historyStore.record(trimmed)
        _state.update { copy(uriInput = trimmed, history = historyStore.load()) }
        return trimmed
    }

    fun reportLaunchFailed() {
        CommonEvent.Error("실행할 수 있는 앱이 없습니다.").send()
    }

    fun deleteHistoryItem(uri: String) {
        historyStore.remove(uri)
        _state.update { copy(history = historyStore.load()) }
    }
}
```

- [ ] **Step 4: 테스트 실행 → 통과 확인**

Run: `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.intents.DeepLinkTesterViewModelTest"`
Expected: PASS (5개 테스트 모두 성공)

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/touktw/devtool/feature/intents/DeepLinkTesterViewModel.kt app/src/test/java/com/touktw/devtool/feature/intents/DeepLinkTesterViewModelTest.kt
git commit -m "feat: DeepLinkTesterViewModel 추가"
```

---

### Task 4: DeepLinkTesterScreen

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/intents/DeepLinkTesterScreen.kt`

**Interfaces:**
- Consumes:
  - Task 2: `fun Context.launchUri(uri: String): Boolean`
  - Task 3: `DeepLinkTesterViewModel`(`state: StateFlow<DeepLinkTesterUiState>`, `onUriInputChange`, `prepareLaunch`, `reportLaunchFailed`, `deleteHistoryItem`)
  - 기존 공용 컴포넌트: `com.touktw.devtool.ui.components.CommonContainer`, `com.touktw.devtool.ui.components.CommonButton`
  - `org.koin.androidx.compose.koinViewModel`
- Produces: `@Composable fun DeepLinkTesterScreen(viewModel: DeepLinkTesterViewModel = koinViewModel())` — Task 5(`Navigation.kt`)의 `entry<DeepLinkTesterKey>`에서 사용.

Compose UI 테스트는 프로젝트 정책상 범위 밖이므로(CLAUDE.md 참고) 이 태스크는 단위 테스트 없이 진행하고, Task 6 완료 후 빌드로 컴파일만 검증한다.

- [ ] **Step 1: 파일 작성**

```kotlin
package com.touktw.devtool.feature.intents

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.touktw.devtool.support.launchUri
import com.touktw.devtool.ui.components.CommonButton
import com.touktw.devtool.ui.components.CommonContainer
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeepLinkTesterScreen(viewModel: DeepLinkTesterViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current

    fun launch(uri: String) {
        val target = viewModel.prepareLaunch(uri) ?: return
        if (!context.launchUri(target)) {
            viewModel.reportLaunchFailed()
        }
    }

    CommonContainer(
        title = "딥링크/인텐트 테스터",
        viewModel = viewModel,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            OutlinedTextField(
                value = state.uriInput,
                onValueChange = viewModel::onUriInputChange,
                label = { Text("URI") },
                modifier = Modifier.fillMaxWidth(),
            )
            CommonButton(
                modifier = Modifier.fillMaxWidth(),
                text = "실행",
                enabled = state.uriInput.isNotBlank(),
                onClick = { launch(state.uriInput) },
            )
            if (state.history.isEmpty()) {
                Text("최근 실행한 URI가 없습니다.", modifier = Modifier.padding(top = 16.dp))
            } else {
                LazyColumn {
                    items(state.history, key = { it }) { uri ->
                        ListItem(
                            headlineContent = { Text(uri) },
                            trailingContent = {
                                IconButton(onClick = { viewModel.deleteHistoryItem(uri) }) {
                                    Icon(Icons.Filled.Close, contentDescription = "히스토리에서 삭제")
                                }
                            },
                            modifier = Modifier.clickable { launch(uri) },
                        )
                    }
                }
            }
        }
    }
}
```

- [ ] **Step 2: Commit**

```bash
git add app/src/main/java/com/touktw/devtool/feature/intents/DeepLinkTesterScreen.kt
git commit -m "feat: DeepLinkTesterScreen 추가"
```

(컴파일 검증은 Task 5의 Navigation 연결 이후 `./gradlew compileDebugKotlin`으로 한 번에 수행 — 이 시점에는 `DeepLinkTesterScreen`을 참조하는 곳이 없어도 그 자체로 유효한 Kotlin이므로 문제 없음.)

---

### Task 5: Navigation 및 홈 화면 연결

**Files:**
- Modify: `app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt`
- Modify: `app/src/main/java/com/touktw/devtool/feature/home/HomeScreen.kt`

**Interfaces:**
- Consumes: Task 4의 `DeepLinkTesterScreen()`
- Produces: `DeepLinkTesterKey : NavKey`(`com.touktw.devtool.core.ui` 패키지) — Task 6에서는 사용하지 않지만 홈 화면 카드 클릭 시 이 키로 내비게이션됨.

- [ ] **Step 1: `Navigation.kt`에 import와 NavKey 추가**

`import com.touktw.devtool.feature.home.HomeScreen` 위쪽의 다른 feature import들 사이에 추가:

```kotlin
import com.touktw.devtool.feature.intents.DeepLinkTesterScreen
```

`LogcatKey` 선언 바로 아래에 추가:

```kotlin
@Serializable
data object LogcatKey : NavKey

@Serializable
data object DeepLinkTesterKey : NavKey
```

- [ ] **Step 2: `entryProvider` 블록에 entry 추가**

`entry<LogcatKey> { LogcatScreen() }` 바로 아래, `// Each feature task appends...` 주석 이전에 추가:

```kotlin
            entry<LogcatKey> { LogcatScreen() }
            entry<DeepLinkTesterKey> { DeepLinkTesterScreen() }
```

- [ ] **Step 3: `HomeScreen.kt`에 import와 도구 카드 추가**

import 블록에 추가 (다른 `com.touktw.devtool.core.ui.*Key` import들 사이, 알파벳 순서 유지):

```kotlin
import com.touktw.devtool.core.ui.DeepLinkTesterKey
```

`defaultHomeTools` 리스트에 추가 (`"quick_launch"` 항목 다음 줄):

```kotlin
private val defaultHomeTools = listOf(
    HomeTool("device_info", "기기 정보", DeviceSpecKey),
    HomeTool("installed_apps", "설치된 앱", InstalledAppsKey),
    HomeTool("qr_generate", "QR 생성", QrGenerateKey),
    HomeTool("qr_scan", "QR 스캔", QrScanKey),
    HomeTool("dev_options", "개발자 옵션", DevOptionsKey),
    HomeTool("logcat", "Logcat", LogcatKey),
    HomeTool("quick_launch", "빠른 실행", QuickLaunchKey),
    HomeTool("deeplink_tester", "딥링크 테스터", DeepLinkTesterKey),
)
```

- [ ] **Step 4: 컴파일 확인**

Run: `./gradlew compileDebugKotlin`
Expected: BUILD SUCCESSFUL

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt app/src/main/java/com/touktw/devtool/feature/home/HomeScreen.kt
git commit -m "feat: 딥링크 테스터를 Navigation과 홈 화면에 연결"
```

---

### Task 6: DI 등록 및 전체 검증

**Files:**
- Modify: `app/src/main/java/com/touktw/devtool/core/di/AppModule.kt`

**Interfaces:**
- Consumes: Task 1의 `IntentHistoryStore(context: Context)`, Task 3의 `DeepLinkTesterViewModel(historyStore: IntentHistoryStore)`
- Produces: Koin 컨테이너에서 `DeepLinkTesterScreen`의 `koinViewModel()` 호출이 해석 가능해짐 — 이 태스크 이후 앱이 실제로 빌드/실행 가능한 상태가 된다.

- [ ] **Step 1: import 추가**

기존 `com.touktw.devtool.feature.home.HomeToolOrderStore` import 근처, 알파벳 순서를 유지해 추가:

```kotlin
import com.touktw.devtool.feature.intents.DeepLinkTesterViewModel
import com.touktw.devtool.feature.intents.IntentHistoryStore
```

- [ ] **Step 2: 바인딩 추가**

`appModule` 블록의 마지막 `viewModel { QuickLaunchViewModel(...) }` 블록 다음에 추가:

```kotlin
    single { IntentHistoryStore(androidContext()) }
    viewModel { DeepLinkTesterViewModel(get()) }
```

- [ ] **Step 3: 전체 유닛 테스트 실행**

Run: `./gradlew testDebugUnitTest`
Expected: BUILD SUCCESSFUL, 기존 테스트 포함 전부 통과 (새로 추가한 `DeepLinkTesterViewModelTest` 포함)

- [ ] **Step 4: 전체 빌드 및 lint 확인**

Run: `./gradlew assembleDebug lint`
Expected: BUILD SUCCESSFUL

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/touktw/devtool/core/di/AppModule.kt
git commit -m "feat: DeepLinkTesterViewModel/IntentHistoryStore를 Koin에 등록"
```

- [ ] **Step 6: 수동 검증 (기기/에뮬레이터 필요 — 사용자가 직접 확인)**

`./gradlew installDebug`로 설치 후:
1. 홈 화면에서 "딥링크 테스터" 카드 진입
2. 브라우저 등이 처리하는 URI(예: `https://www.google.com`) 입력 후 "실행" → 매칭 앱 선택기/앱이 뜨는지 확인
3. 존재하지 않는 스킴(예: `nonexistentscheme://test`) 입력 후 "실행" → "실행할 수 있는 앱이 없습니다." 스낵바 확인
4. 히스토리에 두 URI가 최신순으로 쌓였는지, 항목 탭 시 재실행되는지, 삭제 아이콘으로 개별 삭제되는지 확인
5. 21번째 서로 다른 URI를 실행해 가장 오래된 항목이 사라지는지 확인(선택적)

---

## Self-Review Notes

- **스펙 커버리지**: URI 입력+실행(Task 4), 히스토리(Task 1/3/4), 에러 안내(Task 2/3/4), `feature/intents` 신규 패키지(전체), Navigation/홈 연결(Task 5), DI(Task 6), 테스트 범위(Task 3 및 Global Constraints의 제외 근거) — 스펙의 모든 절이 태스크에 대응됨.
- **플레이스홀더 스캔**: 없음 — 모든 스텝에 실제 코드/명령어 포함.
- **타입 일관성**: `IntentHistoryStore`(Task1) → `DeepLinkTesterViewModel` 생성자(Task3) → `AppModule`(Task6) 순서로 시그니처 동일하게 유지 확인. `DeepLinkTesterUiState`/`DeepLinkTesterViewModel`의 필드·함수명이 Task 3(정의)과 Task 4(사용) 간 동일함 확인.
