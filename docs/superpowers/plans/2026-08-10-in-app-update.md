# 인앱 업데이트 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 홈 화면 진입 시 GitHub Releases의 최신 버전을 확인해 배지를 띄우고, 업데이트 화면에서 APK를 앱 내부에서 다운로드/설치할 수 있게 한다.

**Architecture:** 기존 feature 패턴(Provider/Repository 인터페이스 + Android 구현체 + ViewModel + Screen)을 따른다. `feature/home`에 `GitHubReleaseApi`(Ktor)와 `UpdateRepository`/`UpdateRepositoryImpl`을 두고, `feature/updateinfo`가 그 `UpdateRepository`를 가져다 쓴다. 버전 비교는 `feature/librarysearch`의 기존 `VersionComparator`를 재사용한다.

**Tech Stack:** Kotlin, Ktor Client(OkHttp 엔진, 기존 싱글턴), kotlinx.serialization, Koin, Jetpack Compose, JUnit5 + MockK.

---

## 참고: 관련 스펙

`docs/superpowers/specs/2026-08-10-in-app-update-design.md`. 아래 두 가지는 스펙 작성 이후 구현 단계에서 확정한 세부사항이며 스펙과 다르지 않고 구체화한 것이다:

- 에러 노출은 스펙의 `Failed` 상태 대신, 이 코드베이스 전역에서 쓰이는 `CommonEvent.Error(...).send()` + `CommonContainer`의 스낵바 표시 관례를 그대로 따른다(`UpdateInfoUiState`는 `sealed interface` 대신 `HomeUiState`와 동일한 스타일의 `data class`).
- `UpdateRepositoryImpl.downloadLatest()`가 실제로 파일을 쓰고 `FileProvider`/`Intent`로 설치 화면을 띄우는 부분은 Android 프레임워크 클래스에 의존해 JVM 유닛 테스트로 의미 있게 검증할 수 없다(이 프로젝트는 Robolectric/계측 테스트를 MVP 범위에 포함하지 않음 — `CLAUDE.md` 참고). 이 부분은 Task 10에서 실기기로 수동 검증한다. 유닛 테스트는 `Context`에 닿기 전에 끝나는 로직(“v” 접두사 제거, apk asset 탐색, asset 없을 때 예외)까지만 커버한다.

---

### Task 1: GitHubReleaseApi — GitHub Releases API 클라이언트

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/home/GitHubReleaseApi.kt`
- Test: `app/src/test/java/com/touktw/devtool/feature/home/GitHubReleaseApiTest.kt`

- [ ] **Step 1: 실패하는 JSON 디코딩 테스트 작성**

```kotlin
package com.touktw.devtool.feature.home

import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class GitHubReleaseApiTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `decodes tag name and apk asset from a github release response, ignoring extra fields`() {
        val body = """
            {
              "tag_name": "v1.0.2",
              "name": "1.0.2",
              "assets": [
                {
                  "name": "AndroidDeveloper-1.0.2.apk",
                  "browser_download_url": "https://github.com/touktw/AndroidDeveloper/releases/download/v1.0.2/AndroidDeveloper-1.0.2.apk",
                  "size": 36544540,
                  "content_type": "application/vnd.android.package-archive"
                }
              ]
            }
        """.trimIndent()

        val decoded = json.decodeFromString<GitHubRelease>(body)

        assertEquals("v1.0.2", decoded.tagName)
        assertEquals(
            listOf(
                GitHubReleaseAsset(
                    name = "AndroidDeveloper-1.0.2.apk",
                    browserDownloadUrl = "https://github.com/touktw/AndroidDeveloper/releases/download/v1.0.2/AndroidDeveloper-1.0.2.apk",
                )
            ),
            decoded.assets,
        )
    }

    @Test
    fun `decodes a release with no assets`() {
        val body = """{"tag_name": "v1.0.0", "assets": []}"""

        val decoded = json.decodeFromString<GitHubRelease>(body)

        assertEquals(emptyList<GitHubReleaseAsset>(), decoded.assets)
    }
}
```

- [ ] **Step 2: 테스트 실행, 컴파일 실패로 실패하는지 확인**

Run: `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.home.GitHubReleaseApiTest"`
Expected: FAIL — `GitHubRelease`, `GitHubReleaseAsset`가 아직 없어 컴파일 에러.

- [ ] **Step 3: GitHubReleaseApi 구현**

```kotlin
package com.touktw.devtool.feature.home

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import io.ktor.client.request.onDownload
import io.ktor.client.statement.bodyAsBytes
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

private const val GITHUB_API_BASE_URL = "https://api.github.com/repos/touktw/AndroidDeveloper"

// APK 다운로드는 JSON 조회보다 훨씬 오래 걸릴 수 있어(수십 MB), AppModule의 공용
// HttpClient에 걸린 15초 기본 타임아웃 대신 이 요청에서만 넉넉하게 오버라이드한다.
private const val DOWNLOAD_TIMEOUT_MS = 120_000L

@Serializable
data class GitHubReleaseAsset(
    val name: String,
    @SerialName("browser_download_url") val browserDownloadUrl: String,
)

@Serializable
data class GitHubRelease(
    @SerialName("tag_name") val tagName: String,
    val assets: List<GitHubReleaseAsset>,
)

class GitHubReleaseApi(private val client: HttpClient) {
    suspend fun fetchLatestRelease(): GitHubRelease =
        client.get("$GITHUB_API_BASE_URL/releases/latest").body()

    suspend fun downloadApk(url: String, onProgress: (percent: Int) -> Unit): ByteArray {
        val response = client.get(url) {
            timeout { requestTimeoutMillis = DOWNLOAD_TIMEOUT_MS }
            onDownload { bytesSentTotal, contentLength ->
                val percent = if (contentLength != null && contentLength > 0) {
                    ((bytesSentTotal * 100) / contentLength).toInt()
                } else {
                    0
                }
                onProgress(percent)
            }
        }
        return response.bodyAsBytes()
    }
}
```

- [ ] **Step 4: 테스트 실행, 통과 확인**

Run: `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.home.GitHubReleaseApiTest"`
Expected: PASS (2 tests)

- [ ] **Step 5: 커밋**

```bash
git add app/src/main/java/com/touktw/devtool/feature/home/GitHubReleaseApi.kt app/src/test/java/com/touktw/devtool/feature/home/GitHubReleaseApiTest.kt
git commit -m "feat: GitHub Releases API 클라이언트 추가"
```

---

### Task 2: 버전/에셋 파싱 순수 함수 (versionFromTag, findApkAsset)

**Files:**
- Modify: `app/src/main/java/com/touktw/devtool/feature/home/UpdateRepository.kt`
- Test: `app/src/test/java/com/touktw/devtool/feature/home/UpdateRepositoryTest.kt`

현재 `UpdateRepository.kt`는 스캐폴딩 상태(`TODO("Not yet implemented")`)다. 이번 태스크에서는 `Context`에 닿지 않는 순수 함수 두 개만 먼저 추가한다.

- [ ] **Step 1: 실패하는 테스트 작성**

```kotlin
package com.touktw.devtool.feature.home

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class UpdateRepositoryTest {

    @Test
    fun `strips the leading v from a github tag name`() {
        assertEquals("1.0.2", versionFromTag("v1.0.2"))
    }

    @Test
    fun `leaves a tag without a v prefix unchanged`() {
        assertEquals("1.0.2", versionFromTag("1.0.2"))
    }

    @Test
    fun `finds the apk asset among release assets`() {
        val release = GitHubRelease(
            tagName = "v1.0.2",
            assets = listOf(
                GitHubReleaseAsset("release-notes.md", "https://example.com/notes.md"),
                GitHubReleaseAsset("AndroidDeveloper-1.0.2.apk", "https://example.com/app.apk"),
            ),
        )

        assertEquals("AndroidDeveloper-1.0.2.apk", findApkAsset(release)?.name)
    }

    @Test
    fun `returns null when no asset ends with apk`() {
        val release = GitHubRelease(
            tagName = "v1.0.2",
            assets = listOf(GitHubReleaseAsset("release-notes.md", "https://example.com/notes.md")),
        )

        assertNull(findApkAsset(release))
    }
}
```

- [ ] **Step 2: 테스트 실행, 컴파일 실패로 실패하는지 확인**

Run: `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.home.UpdateRepositoryTest"`
Expected: FAIL — `versionFromTag`, `findApkAsset`가 아직 없어 컴파일 에러.

- [ ] **Step 3: 순수 함수 추가**

`UpdateRepository.kt` 맨 아래(기존 `interface UpdateRepository` 선언 다음, `UpdateRepositoryImpl` 이전)에 추가한다. 이 시점에는 아직 `UpdateRepositoryImpl`을 건드리지 않는다:

```kotlin
internal fun versionFromTag(tagName: String): String = tagName.removePrefix("v")

internal fun findApkAsset(release: GitHubRelease): GitHubReleaseAsset? =
    release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
```

- [ ] **Step 4: 테스트 실행, 통과 확인**

Run: `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.home.UpdateRepositoryTest"`
Expected: PASS (4 tests)

- [ ] **Step 5: 커밋**

```bash
git add app/src/main/java/com/touktw/devtool/feature/home/UpdateRepository.kt app/src/test/java/com/touktw/devtool/feature/home/UpdateRepositoryTest.kt
git commit -m "feat: 릴리스 태그/apk 에셋 파싱 순수 함수 추가"
```

---

### Task 3: UpdateRepositoryImpl 완성

**Files:**
- Modify: `app/src/main/java/com/touktw/devtool/feature/home/UpdateRepository.kt`
- Test: `app/src/test/java/com/touktw/devtool/feature/home/UpdateRepositoryImplTest.kt`

`downloadLatest()`는 원래 스캐폴딩에서 `fun downloadLatest()`(non-suspend, 매개변수 없음)였다. 다운로드는 네트워크/파일 I/O이고 진행률 콜백이 필요해 `suspend fun downloadLatest(onProgress: (Int) -> Unit)`으로 시그니처를 바꾼다. 아직 어디서도 호출되지 않는 스캐폴딩이라 영향 범위 없음.

- [ ] **Step 1: 실패하는 테스트 작성**

`Context`에 닿기 전에 끝나는 경로(버전 조회, apk 에셋 없을 때 예외)만 테스트한다. 다운로드 성공 후 파일 저장/`FileProvider`/설치 `Intent` 실행 경로는 Android 프레임워크 의존적이라 Task 10에서 수동 검증한다(플랜 상단 "참고" 절 참고).

```kotlin
package com.touktw.devtool.feature.home

import android.content.Context
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class UpdateRepositoryImplTest {

    private val api = mockk<GitHubReleaseApi>()
    private val context = mockk<Context>(relaxed = true)

    @Test
    fun `getLatestVersion strips the v prefix from the fetched release tag`() = runTest {
        coEvery { api.fetchLatestRelease() } returns GitHubRelease(tagName = "v1.0.3", assets = emptyList())
        val repository = UpdateRepositoryImpl(api, context)

        assertEquals("1.0.3", repository.getLatestVersion())
    }

    @Test
    fun `downloadLatest throws when the cached release has no apk asset`() = runTest {
        coEvery { api.fetchLatestRelease() } returns GitHubRelease(tagName = "v1.0.3", assets = emptyList())
        val repository = UpdateRepositoryImpl(api, context)
        repository.getLatestVersion()

        assertThrows<IllegalStateException> { repository.downloadLatest {} }
    }

    @Test
    fun `downloadLatest fetches its own release when getLatestVersion was never called`() = runTest {
        coEvery { api.fetchLatestRelease() } returns GitHubRelease(tagName = "v1.0.3", assets = emptyList())
        val repository = UpdateRepositoryImpl(api, context)

        assertThrows<IllegalStateException> { repository.downloadLatest {} }

        coVerify(exactly = 1) { api.fetchLatestRelease() }
    }
}
```

- [ ] **Step 2: 테스트 실행, 컴파일/런타임 실패로 실패하는지 확인**

Run: `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.home.UpdateRepositoryImplTest"`
Expected: FAIL — `UpdateRepositoryImpl` 생성자가 아직 `Context`만 받고 `GitHubReleaseApi`를 받지 않아 컴파일 에러.

- [ ] **Step 3: UpdateRepositoryImpl 구현**

`UpdateRepository.kt`의 기존 `interface UpdateRepository`와 `UpdateRepositoryImpl` 부분을 아래로 전부 교체한다(순수 함수 `versionFromTag`/`findApkAsset`는 그대로 둔다):

```kotlin
interface UpdateRepository {
    suspend fun getLatestVersion(): String
    suspend fun downloadLatest(onProgress: (percent: Int) -> Unit)
}

class UpdateRepositoryImpl(
    private val api: GitHubReleaseApi,
    private val context: Context,
) : UpdateRepository {
    private var cachedRelease: GitHubRelease? = null

    override suspend fun getLatestVersion(): String {
        val release = api.fetchLatestRelease()
        cachedRelease = release
        return versionFromTag(release.tagName)
    }

    override suspend fun downloadLatest(onProgress: (percent: Int) -> Unit) {
        val release = cachedRelease ?: api.fetchLatestRelease().also { cachedRelease = it }
        val asset = findApkAsset(release)
            ?: throw IllegalStateException("설치 가능한 APK를 찾을 수 없습니다")

        val bytes = api.downloadApk(asset.browserDownloadUrl, onProgress)
        val apkFile = File(context.cacheDir, "update.apk")
        apkFile.writeBytes(bytes)

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(installIntent)
    }
}
```

파일 최상단 import 블록을 아래로 교체한다(기존 `import android.content.Context`만 있던 것에 추가):

```kotlin
package com.touktw.devtool.feature.home

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
```

- [ ] **Step 4: 테스트 실행, 통과 확인**

Run: `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.home.UpdateRepositoryImplTest"`
Expected: PASS (3 tests)

- [ ] **Step 5: 커밋**

```bash
git add app/src/main/java/com/touktw/devtool/feature/home/UpdateRepository.kt app/src/test/java/com/touktw/devtool/feature/home/UpdateRepositoryImplTest.kt
git commit -m "feat: UpdateRepositoryImpl 구현 (GitHub 최신 릴리스 조회 및 APK 다운로드/설치)"
```

---

### Task 4: 매니페스트 + FileProvider 리소스

**Files:**
- Modify: `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/res/xml/file_paths.xml`

이 태스크는 XML 설정이라 TDD 대상이 아니다. 빌드로 검증한다.

- [ ] **Step 1: `REQUEST_INSTALL_PACKAGES` 권한 추가**

`app/src/main/AndroidManifest.xml`의 기존 `<uses-permission android:name="android.permission.READ_LOGS" />` 바로 아래에 추가:

```xml
    <uses-permission android:name="android.permission.READ_LOGS" />
    <uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES" />
```

- [ ] **Step 2: `file_paths.xml` 생성**

```xml
<?xml version="1.0" encoding="utf-8"?>
<paths xmlns:android="http://schemas.android.com/apk/res/android">
    <cache-path name="update_apk" path="." />
</paths>
```

- [ ] **Step 3: FileProvider `<provider>` 선언 추가**

`app/src/main/AndroidManifest.xml`의 마지막 `<service ... AllDebuggingTileService ...>` 블록이 끝나는 `</service>` 바로 다음, `</application>` 앞에 추가:

```xml
        <provider
            android:name="androidx.core.content.FileProvider"
            android:authorities="${applicationId}.fileprovider"
            android:exported="false"
            android:grantUriPermissions="true">
            <meta-data
                android:name="android.support.FILE_PROVIDER_PATHS"
                android:resource="@xml/file_paths" />
        </provider>
```

- [ ] **Step 4: 빌드로 매니페스트 검증**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 5: 커밋**

```bash
git add app/src/main/AndroidManifest.xml app/src/main/res/xml/file_paths.xml
git commit -m "feat: APK 설치용 REQUEST_INSTALL_PACKAGES 권한 및 FileProvider 추가"
```

---

### Task 5: DI 배선 (AppModule)

**Files:**
- Modify: `app/src/main/java/com/touktw/devtool/core/di/AppModule.kt`

- [ ] **Step 1: import 추가**

기존 `import com.touktw.devtool.feature.home.UpdateRepository`, `import com.touktw.devtool.feature.home.UpdateRepositoryImpl` 바로 위에 추가:

```kotlin
import com.touktw.devtool.feature.home.GitHubReleaseApi
```

- [ ] **Step 2: 바인딩 교체**

기존 마지막 줄 `single<UpdateRepository> { UpdateRepositoryImpl(androidContext()) }`을 아래로 교체:

```kotlin
    single { GitHubReleaseApi(get()) }
    single<UpdateRepository> { UpdateRepositoryImpl(get(), androidContext()) }
```

- [ ] **Step 3: 빌드로 DI 배선 검증**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: 커밋**

```bash
git add app/src/main/java/com/touktw/devtool/core/di/AppModule.kt
git commit -m "feat: GitHubReleaseApi/UpdateRepositoryImpl DI 배선"
```

---

### Task 6: HomeViewModel.checkUpdate() 구현

**Files:**
- Modify: `app/src/main/java/com/touktw/devtool/feature/home/HomeViewModel.kt`
- Test: `app/src/test/java/com/touktw/devtool/feature/home/HomeViewModelTest.kt`

- [ ] **Step 1: 실패하는 테스트 작성**

```kotlin
package com.touktw.devtool.feature.home

import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@ExperimentalCoroutinesApi
class HomeViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val repository = mockk<UpdateRepository>()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `shows the update badge when the latest version is newer than the current one`() = runTest(dispatcher) {
        coEvery { repository.getLatestVersion() } returns "1.1.0"
        val viewModel = HomeViewModel(repository, currentVersion = "1.0.2")

        viewModel.checkUpdate()
        dispatcher.scheduler.advanceUntilIdle()

        assertTrue(viewModel.state.value.hasNewVersion)
    }

    @Test
    fun `hides the update badge when already on the latest version`() = runTest(dispatcher) {
        coEvery { repository.getLatestVersion() } returns "1.0.2"
        val viewModel = HomeViewModel(repository, currentVersion = "1.0.2")

        viewModel.checkUpdate()
        dispatcher.scheduler.advanceUntilIdle()

        assertFalse(viewModel.state.value.hasNewVersion)
    }

    @Test
    fun `hides the update badge when the version check fails`() = runTest(dispatcher) {
        coEvery { repository.getLatestVersion() } throws RuntimeException("network error")
        val viewModel = HomeViewModel(repository, currentVersion = "1.0.2")

        viewModel.checkUpdate()
        dispatcher.scheduler.advanceUntilIdle()

        assertFalse(viewModel.state.value.hasNewVersion)
    }
}
```

- [ ] **Step 2: 테스트 실행, 컴파일 실패로 실패하는지 확인**

Run: `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.home.HomeViewModelTest"`
Expected: FAIL — `HomeViewModel`이 아직 `currentVersion` 파라미터를 받지 않아 컴파일 에러.

- [ ] **Step 3: HomeViewModel 구현**

`HomeViewModel.kt` 전체를 아래로 교체:

```kotlin
package com.touktw.devtool.feature.home

import androidx.lifecycle.viewModelScope
import com.touktw.devtool.BuildConfig
import com.touktw.devtool.architecture.BaseViewModel
import com.touktw.devtool.feature.librarysearch.VersionComparator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class HomeUiState(
    val hasNewVersion: Boolean = false
)

class HomeViewModel(
    private val updateRepository: UpdateRepository,
    private val currentVersion: String = BuildConfig.VERSION_NAME,
) : BaseViewModel() {
    private val _state = MutableStateFlow(HomeUiState())
    val state = _state.asStateFlow()

    fun checkUpdate() {
        viewModelScope.launch {
            runCatching { updateRepository.getLatestVersion() }
                .onSuccess { latest ->
                    val isNewer = VersionComparator.compare(latest, currentVersion) > 0
                    _state.update { copy(hasNewVersion = isNewer) }
                }
        }
    }
}
```

버전 조회 실패는 조용히 무시한다(스펙의 에러 처리 표: `checkUpdate()` 실패 시 배지 노출 안 함) — 홈 화면에서 사용자에게 네트워크 에러를 보여줄 필요가 없어 `onFailure`에서 아무것도 하지 않는다.

- [ ] **Step 4: 테스트 실행, 통과 확인**

Run: `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.home.HomeViewModelTest"`
Expected: PASS (3 tests)

- [ ] **Step 5: 커밋**

```bash
git add app/src/main/java/com/touktw/devtool/feature/home/HomeViewModel.kt app/src/test/java/com/touktw/devtool/feature/home/HomeViewModelTest.kt
git commit -m "feat: HomeViewModel에서 GitHub 최신 버전 확인 구현"
```

---

### Task 7: HomeScreen에서 진입 시 자동 업데이트 체크

**Files:**
- Modify: `app/src/main/java/com/touktw/devtool/feature/home/HomeScreen.kt`

Compose UI 테스트는 이 프로젝트 MVP 범위 밖이라(CLAUDE.md 참고) 빌드로만 검증한다.

- [ ] **Step 1: import 추가**

기존 `import androidx.compose.runtime.Composable` 바로 아래에 추가:

```kotlin
import androidx.compose.runtime.LaunchedEffect
```

- [ ] **Step 2: 진입 시 체크 호출 추가**

`HomeScreen` 함수 본문의 `val state by viewModel.state.collectAsState()` 바로 다음 줄에 추가:

```kotlin
    val state by viewModel.state.collectAsState()
    LaunchedEffect(Unit) { viewModel.checkUpdate() }
```

- [ ] **Step 3: 빌드 검증**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: 커밋**

```bash
git add app/src/main/java/com/touktw/devtool/feature/home/HomeScreen.kt
git commit -m "feat: 홈 화면 진입 시 업데이트 자동 확인"
```

---

### Task 8: UpdateInfoViewModel 구현

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/updateinfo/UpdateInfoViewModel.kt`
- Test: `app/src/test/java/com/touktw/devtool/feature/updateinfo/UpdateInfoViewModelTest.kt`

- [ ] **Step 1: 실패하는 테스트 작성**

```kotlin
package com.touktw.devtool.feature.updateinfo

import com.touktw.devtool.feature.home.UpdateRepository
import com.touktw.devtool.support.CommonEvent
import com.touktw.devtool.support.Event
import io.mockk.coEvery
import io.mockk.mockk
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
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@ExperimentalCoroutinesApi
class UpdateInfoViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val repository = mockk<UpdateRepository>()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `loads the latest version on init`() = runTest(dispatcher) {
        coEvery { repository.getLatestVersion() } returns "1.1.0"

        val viewModel = UpdateInfoViewModel(repository, currentVersion = "1.0.2")
        dispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals("1.0.2", state.currentVersion)
        assertEquals("1.1.0", state.latestVersion)
        assertFalse(state.isLoading)
    }

    @Test
    fun `sends an error event when fetching the latest version fails`() = runTest(dispatcher) {
        coEvery { repository.getLatestVersion() } throws RuntimeException("network error")

        val viewModel = UpdateInfoViewModel(repository, currentVersion = "1.0.2")
        val events = mutableListOf<Event>()
        val collectJob = launch { viewModel.event.toList(events) }
        dispatcher.scheduler.advanceUntilIdle()
        collectJob.cancel()

        assertFalse(viewModel.state.value.isLoading)
        assertEquals(1, events.size)
        assertEquals("network error", (events.single() as CommonEvent.Error).message)
    }

    @Test
    fun `tracks download progress and clears the downloading flag when done`() = runTest(dispatcher) {
        coEvery { repository.getLatestVersion() } returns "1.1.0"
        coEvery { repository.downloadLatest(any()) } coAnswers {
            val onProgress = firstArg<(Int) -> Unit>()
            onProgress(50)
            onProgress(100)
        }

        val viewModel = UpdateInfoViewModel(repository, currentVersion = "1.0.2")
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.downloadAndInstall()
        dispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(100, state.downloadProgress)
        assertFalse(state.isDownloading)
    }
}
```

- [ ] **Step 2: 테스트 실행, 컴파일 실패로 실패하는지 확인**

Run: `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.updateinfo.UpdateInfoViewModelTest"`
Expected: FAIL — `UpdateInfoViewModel`, `UpdateInfoUiState`가 아직 없어 컴파일 에러.

- [ ] **Step 3: UpdateInfoViewModel 구현**

```kotlin
package com.touktw.devtool.feature.updateinfo

import androidx.lifecycle.viewModelScope
import com.touktw.devtool.BuildConfig
import com.touktw.devtool.architecture.BaseViewModel
import com.touktw.devtool.feature.home.UpdateRepository
import com.touktw.devtool.support.CommonEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class UpdateInfoUiState(
    val isLoading: Boolean = true,
    val currentVersion: String = "",
    val latestVersion: String? = null,
    val isDownloading: Boolean = false,
    val downloadProgress: Int = 0,
)

class UpdateInfoViewModel(
    private val updateRepository: UpdateRepository,
    private val currentVersion: String = BuildConfig.VERSION_NAME,
) : BaseViewModel() {
    private val _state = MutableStateFlow(UpdateInfoUiState(currentVersion = currentVersion))
    val state = _state.asStateFlow()

    init {
        loadLatestVersion()
    }

    fun loadLatestVersion() {
        _state.update { copy(isLoading = true) }
        viewModelScope.launch {
            runCatching { updateRepository.getLatestVersion() }
                .onSuccess { latest ->
                    _state.update { copy(isLoading = false, latestVersion = latest) }
                }
                .onFailure { e ->
                    _state.update { copy(isLoading = false) }
                    CommonEvent.Error(e.message?.takeIf { it.isNotBlank() } ?: "최신 버전 정보를 가져오지 못했습니다").send()
                }
        }
    }

    fun downloadAndInstall() {
        _state.update { copy(isDownloading = true, downloadProgress = 0) }
        viewModelScope.launch {
            runCatching {
                updateRepository.downloadLatest { percent ->
                    _state.update { copy(downloadProgress = percent) }
                }
            }.onSuccess {
                _state.update { copy(isDownloading = false) }
            }.onFailure { e ->
                _state.update { copy(isDownloading = false) }
                CommonEvent.Error(e.message?.takeIf { it.isNotBlank() } ?: "업데이트 다운로드에 실패했습니다").send()
            }
        }
    }
}
```

- [ ] **Step 4: 테스트 실행, 통과 확인**

Run: `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.updateinfo.UpdateInfoViewModelTest"`
Expected: PASS (3 tests)

- [ ] **Step 5: 커밋**

```bash
git add app/src/main/java/com/touktw/devtool/feature/updateinfo/UpdateInfoViewModel.kt app/src/test/java/com/touktw/devtool/feature/updateinfo/UpdateInfoViewModelTest.kt
git commit -m "feat: UpdateInfoViewModel 구현 (최신 버전 조회, 다운로드 진행률 추적)"
```

---

### Task 9: UpdateInfoScreen 구현 + 네비게이션 연결

**Files:**
- Modify: `app/src/main/java/com/touktw/devtool/feature/updateinfo/UpdateInfoScreen.kt`
- Modify: `app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt`

Compose UI 테스트는 MVP 범위 밖이라 빌드 + Task 10의 수동 확인으로 검증한다.

- [ ] **Step 1: UpdateInfoScreen 구현**

`UpdateInfoScreen.kt` 전체를 아래로 교체:

```kotlin
package com.touktw.devtool.feature.updateinfo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.touktw.devtool.ui.components.CommonButton
import com.touktw.devtool.ui.components.CommonContainer
import com.touktw.devtool.ui.components.CommonLoading
import org.koin.androidx.compose.koinViewModel

@Composable
fun UpdateInfoScreen(viewModel: UpdateInfoViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsState()

    CommonContainer(title = "업데이트", viewModel = viewModel) {
        if (state.isLoading) {
            CommonLoading()
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text("현재 버전: ${state.currentVersion}")
                Text("최신 버전: ${state.latestVersion ?: "확인 불가"}")
                if (state.isDownloading) {
                    LinearProgressIndicator(
                        progress = { state.downloadProgress / 100f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    CommonButton(text = "다운로드 및 설치", onClick = viewModel::downloadAndInstall)
                }
            }
        }
    }
}
```

- [ ] **Step 2: Navigation.kt에서 실제 화면 연결**

`Navigation.kt`에 import 추가:

```kotlin
import com.touktw.devtool.feature.updateinfo.UpdateInfoScreen
```

`entry<UpdateInfoKey> {}`를 아래로 교체:

```kotlin
            entry<UpdateInfoKey> { UpdateInfoScreen() }
```

- [ ] **Step 3: 빌드 검증**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: 커밋**

```bash
git add app/src/main/java/com/touktw/devtool/feature/updateinfo/UpdateInfoScreen.kt app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt
git commit -m "feat: UpdateInfoScreen 구현 및 네비게이션 연결"
```

---

### Task 10: 전체 검증

**Files:** 없음 (검증 전용)

- [ ] **Step 1: 전체 유닛 테스트 실행**

Run: `./gradlew testDebugUnitTest`
Expected: BUILD SUCCESSFUL, 모든 테스트 PASS (Task 1/2/3/6/8에서 추가한 테스트 포함)

- [ ] **Step 2: lint 실행**

Run: `./gradlew lint`
Expected: BUILD SUCCESSFUL (새 매니페스트 권한/provider 관련 오류 없음)

- [ ] **Step 3: 디버그 APK 설치 후 실기기 수동 검증**

Run: `./gradlew installDebug`

다음을 실기기에서 직접 확인한다(유닛 테스트로 커버되지 않는 Android I/O 경로):

1. 앱을 실행하고 홈 화면 진입 — GitHub에 현재 설치된 버전(`versionName`)보다 높은 릴리스가 있으면 "업데이트 확인" 버튼이 보인다. (없다면 `gh release create`로 테스트용 태그를 하나 더 올려 확인하거나, `BuildConfig.VERSION_NAME`을 일시적으로 낮춰 로컬 빌드 후 확인)
2. 버튼을 눌러 업데이트 화면으로 이동 — 현재 버전/최신 버전이 올바르게 표시된다.
3. "다운로드 및 설치" 클릭 — 진행률 바가 0→100으로 올라간다.
4. 다운로드 완료 후 Android 설치 화면이 자동으로 뜬다. ("출처를 알 수 없는 앱" 경고가 뜨면 허용 후 재시도해도 정상 동작해야 한다.)
5. 네트워크를 끄고 1번을 반복 — 배지가 뜨지 않고 앱이 크래시하지 않는다.
6. 네트워크를 끈 채 업데이트 화면에 진입 — 로딩 종료 후 에러 스낵바가 뜬다.

- [ ] **Step 4: 최종 커밋 (필요 시)**

수동 검증 중 수정 사항이 없었다면 이 스텝은 생략한다. 수정이 있었다면 해당 변경만 별도로 커밋한다.
