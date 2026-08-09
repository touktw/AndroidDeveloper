# 딥링크/인텐트 테스터 설계 스펙

이슈 #15. 임의의 URI로 `ACTION_VIEW` Intent를 보내 (내 앱이든 다른 설치 앱이든) 딥링크 핸들링이 의도대로 동작하는지 바로 검증할 수 있는 도구를 추가한다.

## 목표

- URI를 입력하고 바로 `ACTION_VIEW` Intent를 실행할 수 있다.
- 최근 실행한 URI가 히스토리로 남아 탭 한 번으로 재실행할 수 있다.
- 매칭되는 앱이 없을 때 스낵바로 에러를 안내한다.

## 아키텍처

새 `feature/intents` 패키지. QR 생성/스캔과는 성격이 다른 별개 도구이므로 `feature/network`가 아닌 새 패키지로 분리한다. 특별한 권한이 필요 없으므로 `feature/devoptions`류의 권한 안내 UX는 쓰지 않는다.

### IntentHistoryStore

```kotlin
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

`HomeToolOrderStore`와 동일하게 SharedPreferences에 구분자로 join한 문자열 하나로 순서 있는 리스트를 저장하는 패턴. 구분자는 `,` 대신 `\n`을 쓴다 — URI에 쉼표가 포함될 수 있어(`,` 자체는 URI 예약 문자가 아니라 쿼리 파라미터 값 등에 그대로 나타날 수 있음) 콤마 join은 데이터를 깨뜨릴 수 있지만, 개행은 단일 라인 텍스트 입력에서 나올 일이 없다.

### DeepLinkTesterViewModel

```kotlin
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
     * 이 ViewModel은 Context를 들고 있지 않으므로 startActivity 자체는 Screen의 책임이다
     * (QuickLaunchViewModel과 동일한 분리).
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

### support/Context.kt 확장 추가

기존 `Context.launchApp(packageName)`과 같은 자리에, 성공 여부를 반환하는 버전을 추가한다 (에러 안내를 위해 실패를 알아야 하므로 `launchApp`처럼 조용히 삼키면 안 됨):

```kotlin
fun Context.launchUri(uri: String): Boolean =
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))) }
        .logOnFailure("Failed to launch URI: $uri")
        .isSuccess
```

### DeepLinkTesterScreen

```kotlin
@Composable
fun DeepLinkTesterScreen(viewModel: DeepLinkTesterViewModel = koinViewModel())
```

- `CommonContainer(title = "딥링크/인텐트 테스터", viewModel = viewModel, ...)` — `viewModel`을 넘기면 `CommonContainer`가 `CommonEvent.Error`를 자동으로 스낵바로 띄우므로 별도 에러 UI가 필요 없다(Logcat/QR 화면과 동일한 기존 인프라 재사용).
- URI 입력 `OutlinedTextField` + "실행" `CommonButton`(입력이 공백이면 비활성화).
- 실행 흐름은 Screen에 로컬 함수로:
  ```kotlin
  fun launch(uri: String) {
      val target = viewModel.prepareLaunch(uri) ?: return
      if (!context.launchUri(target)) viewModel.reportLaunchFailed()
  }
  ```
  "실행" 버튼과 히스토리 항목 탭이 동일한 `launch()`를 호출한다.
- 히스토리 목록은 `LazyColumn`. 각 행은 URI 텍스트(탭하면 `launch(uri)`) + 삭제 아이콘 버튼(`Icons.Filled.Close`, `viewModel.deleteHistoryItem(uri)`). 비어 있으면 "최근 실행한 URI가 없습니다" 안내 텍스트.

## 네비게이션 & 홈 화면

- `Navigation.kt`에 `DeepLinkTesterKey : NavKey` 추가, `entry<DeepLinkTesterKey> { DeepLinkTesterScreen() }` 등록
- `HomeScreen.kt`의 `defaultHomeTools`에 `HomeTool("deeplink_tester", "딥링크 테스터", DeepLinkTesterKey)` 추가

## DI

`AppModule.kt`에 추가:

```kotlin
single { IntentHistoryStore(androidContext()) }
viewModel { DeepLinkTesterViewModel(get()) }
```

## 테스트

- `DeepLinkTesterViewModelTest` (JUnit5 + MockK, `IntentHistoryStore`를 목킹):
  - 공백/빈 문자열 입력 시 `prepareLaunch`가 null을 반환하고 `record()`가 호출되지 않는다.
  - 정상 입력 시 trim된 값으로 `record()`가 호출되고, 상태의 `uriInput`/`history`가 갱신되며, trim된 URI가 반환된다.
  - `deleteHistoryItem` 호출 시 `remove()`가 호출되고 상태의 `history`가 갱신된다.
- `IntentHistoryStore` 자체는 `PinnedAppsStore`/`HomeToolOrderStore`와 동일하게 SharedPreferences 래퍼라 별도 유닛 테스트 없음(Robolectric 미사용 정책, 기존 스토어 클래스들과 동일하게 취급).

## 범위에서 제외한 것

- QR 코드 생성 연계(딥링크 → QR 공유): 이슈 Technical Notes에 "후속 고려 가능"으로 명시되어 있어 이번 범위에서 제외.
- Action 타입 선택(SEND 등), extras/category 입력: 이슈 범위는 `ACTION_VIEW` + URI 단일 케이스로 명시되어 있어 제외.
- URI 형식 사전 검증(정규식 등): `Uri.parse`는 사실상 실패하지 않으며, 실제 검증은 `startActivity`의 `ActivityNotFoundException` 여부로 자연스럽게 이뤄지므로 별도 파서/검증 로직을 두지 않는다.
