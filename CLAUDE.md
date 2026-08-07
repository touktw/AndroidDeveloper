# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## 현재 상태

앱 구현체는 아직 `android-developer-toolbox` 브랜치에만 있고
(`.worktrees/android-developer-toolbox/`에 체크아웃되어 있음), `main`에는
머지되지 않았습니다. 아래 커맨드/아키텍처 설명은 이 구현체 기준이며,
경로는 Gradle 프로젝트 루트(`app/build.gradle.kts` 등) 기준입니다. 머지되면
이 경로들이 `main`의 루트와 그대로 일치합니다.

## 커맨드

Gradle 프로젝트 루트에서 실행:

- `./gradlew assembleDebug` — debug APK 빌드
- `./gradlew installDebug` — 연결된 기기/에뮬레이터에 설치
- `./gradlew testDebugUnitTest` — 전체 유닛 테스트 실행
- `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.devoptions.UsbDebuggingViewModelTest"` — 단일 테스트 클래스 실행
- `./gradlew lint` — lint 실행

## 아키텍처

- **단일 모듈**(`app`) + feature-package 경계 구조. Gradle 멀티모듈은 쓰지 않음 —
  `docs/superpowers/specs/2026-08-07-android-developer-toolbox-design.md`에
  기록된 의도적인 YAGNI 판단. 패키지 구조: `com.touktw.devtool.{core.di, core.ui, feature.<name>}`.
- **feature 패턴**: 각 `feature/<name>` 패키지는 Android 시스템 API를 추상화한
  `Provider`/`Repository` 인터페이스(`DeviceInfoProvider`, `InstalledAppsProvider`,
  `NetworkStatusProvider`, `AdbSettingsRepository`), 이를 구현한 `Android*` 클래스,
  해당 인터페이스에 생성자 주입되는 `ViewModel`(테스트 용이성을 위해 `hasPermission`
  같은 함수 타입 파라미터를 추가로 받기도 함), `Screen` composable로 구성됩니다.
  순수 변환 기능(`feature/encoding`)은 ViewModel 없이 로컬 Compose state만 사용합니다.
- **DI**: Koin, 모듈은 `core/di/AppModule.kt` 하나. 컨벤션(파일 내 주석 참고):
  feature별로 별도 Koin 모듈을 만들지 않고 각 feature가 이 파일에 자기 바인딩을 추가합니다.
- **내비게이션**: Navigation 3(`androidx.navigation3`, alpha)이며 Navigation-Compose가
  아닙니다 — 설계 문서는 원래 Navigation-Compose로 명시했지만 구현 단계에서 전환되었습니다.
  `NavKey` 타입, 백스택, `entryProvider`가 모두 `core/ui/Navigation.kt`에 있으며,
  화면을 새로 추가할 때마다 `NavKey` 선언과 `entry<...>` 등록을 여기에 함께 추가해야 합니다.
- **`WRITE_SECURE_SETTINGS` 권한이 필요한 기능**(`feature/devoptions`의 USB/무선 디버깅
  토글)은 매니페스트로 부여할 수 없고, 사용자가
  `adb shell pm grant com.touktw.devtool android.permission.WRITE_SECURE_SETTINGS`를
  직접 실행해야 합니다. `SecureSettingsPermission.isGranted()`는 adb로 권한이 임의로
  취소될 수 있으므로 앱 시작 시마다 런타임에 재확인합니다.
- **테스트**: JUnit4가 아니라 JUnit 5(`de.mannodermaus.android-junit5` 플러그인) + MockK.
  ViewModel/Repository를 인터페이스 mocking으로 테스트하며, Robolectric·계측 테스트·
  Compose UI 테스트는 MVP 범위에 없습니다.

## 설계/계획 문서

- `docs/superpowers/specs/2026-08-07-android-developer-toolbox-design.md` — 원본 설계 스펙
- `docs/superpowers/plans/2026-08-07-android-developer-toolbox.md` — 태스크별 구현 계획 + 리뷰 노트 (스펙과 충돌하면 이 문서가 우선, 예: Navigation 3 전환)
