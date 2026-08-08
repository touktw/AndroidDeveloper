# ADB 디버깅 Quick Settings 타일 설계

- **날짜**: 2026-08-08
- **관련 이슈**: [#17](https://github.com/touktw/AndroidDeveloper/issues/17) 무선 디버깅 Quick Settings 타일 추가
- **범위**: USB 디버깅 / 무선 디버깅 / 둘 다 한번에, 총 3개의 Quick Settings 타일

## 개요

기존 `feature/devoptions`의 `AdbSettingsRepository`(USB/무선 디버깅 토글 로직)를
Android Quick Settings 타일로 노출해, 앱을 열지 않고도 알림바에서 바로 켜고 끌 수
있게 한다. 이슈 #17은 무선 디버깅 타일 하나만 요구했지만, USB 디버깅 타일과 두
설정을 한 번에 켜고 끄는 통합 타일까지 함께 추가하고, 앞으로 타일이 더 늘어나도
쉽게 추가할 수 있도록 구조화한다.

## 아키텍처

세 타일 모두 "현재 상태 조회" + "토글"이라는 동일한 인터페이스로 표현되므로,
정책(무엇을 켜고 끄는지)과 Android 프레임워크 연동(TileService 생명주기, 권한,
코루틴)을 분리한다.

### 1. `AdbTileSpec` (순수 Kotlin, `feature/devoptions/tile/AdbTileSpec.kt`)

```kotlin
interface AdbTileSpec {
    val label: String
    fun isActive(repository: AdbSettingsRepository): Boolean
    fun setActive(repository: AdbSettingsRepository, active: Boolean)
    fun isAvailable(repository: AdbSettingsRepository): Boolean = true
}
```

- `UsbDebuggingTileSpec`: `isActive` = `isUsbDebuggingEnabled()`, `setActive` = `setUsbDebuggingEnabled()`
- `WirelessDebuggingTileSpec`: 동일하되 무선 디버깅 메서드 사용, `isAvailable` = `isWirelessDebuggingSupported()`
- `AllDebuggingTileSpec`: `isActive` = USB && 무선 모두 true, `setActive(true)`는 둘 다 켬,
  `setActive(false)`는 둘 다 끔, `isAvailable` = `isWirelessDebuggingSupported()`
  (미지원 기기에서는 이 타일도 숨김 — USB만 토글하는 건 별도 USB 타일의 역할이므로)

Android 프레임워크 의존성이 없어 `AdbSettingsRepositoryTest`와 동일하게 MockK로
바로 유닛 테스트 가능하다.

### 2. `BaseAdbTileService` (abstract, `feature/devoptions/tile/BaseAdbTileService.kt`)

`TileService`를 상속하고 `KoinComponent`로 `AdbSettingsRepository`를 주입받는
추상 클래스. `abstract val spec: AdbTileSpec`만 요구하고 나머지를 전부 처리한다:

- `onStartListening()` / `onClick()` 시점에 `Dispatchers.IO`에서 `spec.isActive()`/
  `spec.isAvailable()` 조회 후 타일 아이콘·라벨·상태(`Tile.State`) 갱신
- `onClick()`에서 권한(`SecureSettingsPermission.isGranted`) 미보유 시 타일을 토글하지
  않고 앱의 devoptions 안내 화면으로 이동
- 권한 보유 시 `spec.setActive(!spec.isActive())`로 토글 후 재조회하여 갱신
  (`DevOptionsViewModel`의 "쓰기 반환값을 믿지 않고 재조회" 패턴 재사용)
- `onCreate()`에서 생성하고 `onDestroy()`에서 취소하는 자체 `CoroutineScope(SupervisorJob() + Dispatchers.IO)`

### 3. 3개의 얇은 concrete `TileService`

`UsbDebuggingTileService` / `WirelessDebuggingTileService` / `AllDebuggingTileService`는
각각 `override val spec = ...` 한 줄만 갖는다.

**확장성**: 새 타일을 추가하려면 `AdbTileSpec` object 1개(테스트 가능) + `TileService`
서브클래스 1줄 + 매니페스트 `<service>` 1개만 추가하면 된다.

## 매니페스트 연동

타일마다 `<service>` 엔트리 + `BIND_QUICK_SETTINGS_TILE` 권한 + `QS_TILE` 인텐트 필터:

```xml
<service
    android:name=".feature.devoptions.tile.UsbDebuggingTileService"
    android:label="USB 디버깅"
    android:icon="@drawable/ic_usb_debugging"
    android:permission="android.permission.BIND_QUICK_SETTINGS_TILE"
    android:exported="true">
    <intent-filter>
        <action android:name="android.service.quicksettings.action.QS_TILE" />
    </intent-filter>
</service>
```

무선 디버깅, 디버깅 한번에 타일도 동일한 패턴으로 추가한다.

### API 34+ 분기

`startActivityAndCollapse(Intent)`는 API 34에서 deprecated되었고 34+에서는
`PendingIntent`를 받는 오버로드를 써야 한다. `targetSdk 35`이므로
`BaseAdbTileService`에서 `Build.VERSION.SDK_INT >= 34` 분기로 두 오버로드를
나눠 처리한다 (이 프로젝트가 이미 여러 번 겪은 API 레벨 분기 패턴, 예:
`versionCode`의 API 28 분기).

## 탭 동작 정리

| 상황 | 동작 |
|---|---|
| 권한 없음 | 타일 상태 변경 없이 앱의 devoptions 안내 화면(권한 부여 커맨드 안내)으로 이동 |
| USB/무선 개별 타일, 권한 있음 | 현재 상태의 반대로 토글 |
| 통합 타일, 권한 있음, 하나만 켜져 있음(mixed) | 둘 다 켜짐으로 수렴 (mixed는 "비활성"으로 간주) |
| 통합 타일, 권한 있음, 둘 다 켜져 있음 | 둘 다 꺼짐 |
| 무선 디버깅 미지원 기기(API 30 미만) | 무선/통합 타일은 `Tile.STATE_UNAVAILABLE`로 표시, 탭 무시 |

## 에러 처리

- `setActive()` 실패(예: adb로 권한이 도중에 취소된 경우)는 `AdbSettingsRepository`가
  이미 `runCatching`으로 감싸므로 예외가 올라오지 않는다. 타일은 쓰기 후 실제 상태를
  재조회해 표시하므로, 쓰기가 조용히 실패해도 타일이 잘못된 상태를 보여주지 않는다.
- 타일 갱신 중 예외가 나더라도 `TileService`가 죽지 않도록 상태 조회/갱신 블록을
  `runCatching`으로 감싸고, 실패 시 `Tile.STATE_UNAVAILABLE`로 안전하게 표시한다.

## 테스트

- `AdbTileSpec` 구현체 3개: `AdbSettingsRepository`를 MockK로 목킹해 `isActive`/
  `setActive`/`isAvailable` 유닛 테스트. 특히 `AllDebuggingTileSpec`의 "하나만
  켜져 있으면 비활성으로 간주" 로직과 "탭 시 항상 완전 ON/완전 OFF로 수렴" 로직을
  집중 검증.
- `BaseAdbTileService`와 매니페스트 연동은 Robolectric·계측 테스트가 필요해
  MVP 범위 밖(CLAUDE.md 컨벤션과 동일).

## 스코프 밖

- 타일 커스터마이징(순서, 노출 여부)은 OS 기본 Quick Settings 편집 화면에 위임 —
  앱에서 별도 UI 제공하지 않음
- 타일 상태 실시간 반영(다른 곳에서 설정이 바뀌었을 때 타일이 자동 갱신)은
  `onStartListening()` 호출 시점(패널을 열 때)에만 갱신하는 것으로 충분 —
  백그라운드 폴링/옵저버는 만들지 않음
