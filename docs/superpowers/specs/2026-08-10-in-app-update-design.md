# 인앱 업데이트 설계 스펙

앱 실행 시 GitHub Releases의 최신 릴리스와 현재 버전을 비교해 새 버전이 있으면
홈 화면에 배지를 띄우고, 업데이트 화면에서 APK를 앱 내에서 다운로드/설치할 수 있게 한다.

이미 스캐폴딩된 파일(`feature/home/UpdateRepository.kt`, `feature/home/HomeViewModel.kt`,
`feature/updateinfo/UpdateInfoScreen.kt`, `HomeScreen`/`Navigation.kt`/`AppModule.kt`의
관련 배선)을 기반으로 TODO를 채운다.

## 목표

- 홈 화면 진입 시 자동으로 최신 릴리스를 조회해 새 버전 여부를 판단한다.
- 새 버전이 있으면 홈 화면에 "업데이트 확인" 버튼을 노출하고, 누르면 업데이트 화면으로 이동한다.
- 업데이트 화면에서 최신 버전 정보를 보여주고, 버튼 하나로 APK를 앱 내부에 다운로드한 뒤
  설치 화면까지 자동으로 띄운다.
- 버전 비교는 GitHub 릴리스 태그(`v{versionName}`)의 versionName 문자열과
  `BuildConfig.VERSION_NAME`을 비교한다. versionCode는 쓰지 않는다 — 이 저장소는
  릴리스마다 versionCode/versionName을 항상 함께 올리는 관례가 있어(`f9ef6e5` 등)
  versionName 비교만으로 충분하고, GitHub Release API에는 versionCode를 실을 표준 필드가
  없어 태그/본문/파일명 중 하나에 새로 인코딩해야 하는 부담이 생긴다. 그 비용을 들일 이유가
  없다고 판단해 기존 관례에 올라탄다.

## 범위 밖 (YAGNI)

- 릴리스 노트(release body) 표시
- 업데이트 체크 주기 제한/캐싱 (홈 화면 진입마다 매번 조회. 개인 개발자용 devtool이라
  트래픽이 GitHub 비인증 API 레이트리밋(시간당 60회)에 걸릴 일이 없음)
- "알 수 없는 출처 설치 허용" 권한을 앱에서 선제적으로 요청하는 플로우 (OS가 설치 인텐트
  실행 시 자체적으로 안내하므로 별도 구현 없이도 동작)

## 아키텍처

기존 feature 패턴(Provider/Repository 인터페이스 + Android 구현체 + ViewModel + Screen)을
따른다. `UpdateRepository`/`GitHubReleaseApi`는 이미 스캐폴딩된 대로 `feature/home` 패키지에
두고, `feature/updateinfo`는 이를 그대로 가져다 쓴다(이 프로젝트에서 feature 간 단방향 의존은
강제되지 않음 — `HomeScreen`도 이미 `ui.components.CommonButton`을 가져다 쓰는 식으로 공용
컴포넌트를 자유롭게 참조).

### 데이터 흐름

```
[HomeScreen 진입]
        │ LaunchedEffect(Unit)
        ▼
HomeViewModel.checkUpdate()
        │
        ▼
UpdateRepository.getLatestVersion(): String
        │
        ├─ GitHubReleaseApi.fetchLatestRelease()
        │     GET https://api.github.com/repos/touktw/AndroidDeveloper/releases/latest
        │     → GitHubRelease(tagName, assets: List<GitHubReleaseAsset>)
        │
        ├─ 조회한 GitHubRelease를 UpdateRepositoryImpl 내부에 캐시
        │  (downloadLatest()에서 재조회 없이 재사용)
        │
        └─ tagName에서 선행 "v" 제거 → versionName 문자열 반환

HomeViewModel: VersionComparator.compare(latest, BuildConfig.VERSION_NAME) > 0
        → hasNewVersion = true → "업데이트 확인" 버튼 노출

[사용자가 버튼 클릭 → UpdateInfoScreen 이동]
        │
        ▼
UpdateInfoViewModel (진입 시 getLatestVersion() 재호출 — 캐시 미스여도 안전하게 재조회)
        │  화면에 현재 버전 / 최신 버전 표시
        │
        ▼ [다운로드 및 설치 버튼 클릭]
UpdateRepository.downloadLatest(onProgress: (Int) -> Unit)
        │
        ├─ 캐시된 release에서 이름이 ".apk"로 끝나는 asset 탐색
        │    없으면 IllegalStateException("설치 가능한 APK를 찾을 수 없습니다") throw
        │
        ├─ Ktor HttpClient로 asset.browserDownloadUrl 스트리밍 다운로드
        │    → context.cacheDir/update.apk 에 저장, onDownload 콜백으로 % 진행률 전달
        │
        └─ 다운로드 완료 후:
              FileProvider.getUriForFile(...) 로 content:// Uri 생성
              → Intent(ACTION_VIEW, uri, type="application/vnd.android.package-archive")
                  .addFlags(FLAG_ACTIVITY_NEW_TASK or FLAG_GRANT_READ_URI_PERMISSION)
              → context.startActivity(intent)
              (출처 미허용 기기는 OS가 자체적으로 "알 수 없는 앱 설치 허용" 화면으로 안내)
```

### 인터페이스

```kotlin
// feature/home/GitHubReleaseApi.kt
@Serializable
data class GitHubReleaseAsset(val name: String, @SerialName("browser_download_url") val browserDownloadUrl: String)

@Serializable
data class GitHubRelease(@SerialName("tag_name") val tagName: String, val assets: List<GitHubReleaseAsset>)

class GitHubReleaseApi(private val client: HttpClient) {
    suspend fun fetchLatestRelease(): GitHubRelease =
        client.get("https://api.github.com/repos/touktw/AndroidDeveloper/releases/latest").body()
}

// feature/home/UpdateRepository.kt
interface UpdateRepository {
    suspend fun getLatestVersion(): String
    suspend fun downloadLatest(onProgress: (Int) -> Unit)
}

class UpdateRepositoryImpl(
    private val api: GitHubReleaseApi,
    private val context: Context,
) : UpdateRepository {
    private var cachedRelease: GitHubRelease? = null
    // getLatestVersion(): fetchLatestRelease() → cachedRelease에 저장 → tagName에서 "v" 제거
    // downloadLatest(): cachedRelease가 없으면 다시 fetch, apk asset 탐색 후 다운로드+설치 인텐트
}
```

`downloadLatest()`는 원래 스캐폴딩에서 `fun downloadLatest()`(non-suspend, 매개변수 없음)였으나,
다운로드는 네트워크/파일 I/O라 suspend가 맞고 진행률 콜백이 필요해 시그니처를 위와 같이 바꾼다.
호출부(`UpdateInfoViewModel`)만 있고 아직 다른 곳에서 쓰이지 않으므로 영향 없음.

### HomeViewModel / HomeScreen

- `HomeUiState`는 변경 없음 (`hasNewVersion`만 사용).
- `HomeViewModel.checkUpdate()`의 `TODO(...)`를 제거하고 `viewModelScope.launch { runCatching { ... } }`로
  구현. 실패 시 조용히 무시(배지 노출 안 함) — 사용자가 홈 화면에서 네트워크 에러를 볼 필요는 없음.
- `HomeScreen`에 `LaunchedEffect(Unit) { viewModel.checkUpdate() }` 추가.

### UpdateInfoScreen / UpdateInfoViewModel (신규)

```kotlin
sealed interface UpdateInfoUiState {
    data object Loading : UpdateInfoUiState
    data class Ready(val currentVersion: String, val latestVersion: String) : UpdateInfoUiState
    data class Downloading(val currentVersion: String, val latestVersion: String, val progress: Int) : UpdateInfoUiState
    data class Failed(val message: String) : UpdateInfoUiState
}

class UpdateInfoViewModel(
    private val updateRepository: UpdateRepository,
) : BaseViewModel() {
    // init { loadLatestVersion() } → Loading → Ready/Failed
    // fun downloadAndInstall() → Ready → Downloading(progress 갱신) → (설치 인텐트 실행 후) Ready로 복귀
}
```

- `UpdateInfoScreen`은 상태별로 `CommonLoading`(로딩), 버전 텍스트 2줄 + `CommonButton`("다운로드 및 설치"),
  다운로드 중엔 `LinearProgressIndicator(progress)`, 실패 시 에러 문구 + 재시도 버튼을 보여준다.
- apk asset을 못 찾는 경우(`Failed`로 처리)는 버튼 비활성화 대신 에러 상태로 통일해 별도 분기를 늘리지 않는다.

### 매니페스트 / 리소스 변경

- `AndroidManifest.xml`에 `<uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES" />` 추가.
- `<provider>`로 `androidx.core.content.FileProvider` 선언 (authority: `${applicationId}.fileprovider`),
  `res/xml/file_paths.xml`에 `cache-path` 하나만 노출(다운로드 저장 위치와 일치).

### Navigation.kt

- `entry<UpdateInfoKey> {}` → `entry<UpdateInfoKey> { UpdateInfoScreen() }`로 교체.

### DI (AppModule.kt)

```kotlin
single { GitHubReleaseApi(get()) }
single<UpdateRepository> { UpdateRepositoryImpl(get(), androidContext()) }
viewModel { HomeViewModel(get()) }        // 이미 스캐폴딩됨
viewModel { UpdateInfoViewModel(get()) }
```

## 에러 처리

| 상황 | 처리 |
|---|---|
| `checkUpdate()` 중 네트워크/파싱 실패 | 무시, `hasNewVersion = false` 유지 |
| `UpdateInfoViewModel` 최신 버전 조회 실패 | `Failed` 상태로 에러 메시지 노출 |
| apk asset 없음 | `downloadLatest()`가 예외 던짐 → `Failed` 상태 |
| 다운로드 중 네트워크 끊김 | 예외를 `Failed`로 매핑, 재시도는 처음부터 다시 다운로드 |

## 테스트

- `UpdateRepositoryImplTest`: Ktor `MockEngine`으로 `GitHubReleaseApi` 응답을 모킹해
  `getLatestVersion()`의 "v" 접두사 제거, `downloadLatest()`의 apk asset 탐색 실패 케이스를 검증.
- `HomeViewModelTest`: `UpdateRepository`를 MockK로 모킹해 `hasNewVersion` 갱신 여부(신버전 있음/없음/에러) 검증.
- `UpdateInfoViewModelTest`: `UpdateRepository`를 MockK로 모킹해 `Loading → Ready`,
  `Ready → Downloading(진행률) → Ready`, 실패 케이스의 상태 전이를 검증.
- 모두 JUnit5 + MockK 컨벤션(`docs/superpowers/plans/...` 및 기존 `*ViewModelTest`와 동일).
