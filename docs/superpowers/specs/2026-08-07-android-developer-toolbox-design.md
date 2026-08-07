# Android Developer — 온디바이스 개발자 툴박스 앱 설계

- **앱 이름**: Android Developer
- **패키지**: `com.touktw.devtool`
- **날짜**: 2026-08-07

## 개요

안드로이드 개발자가 자신의 폰에 설치해서 쓰는 유틸리티 툴박스 앱. 기기/앱 정보 조회,
네트워크 상태 확인, QR 생성/스캔, 각종 인코딩/변환 도구, 개발자 옵션 및 USB 디버깅
토글을 하나의 앱에서 제공한다.

## 아키텍처

- **언어/UI**: Kotlin 2.0 (K2 컴파일러), Jetpack Compose, Material 3
- **모듈 구조**: 단일 모듈(app), feature-package 구조로 경계만 명확히 유지
  - `feature/deviceinfo`, `feature/network`, `feature/encoding`, `feature/devoptions`
  - `core/di`, `core/ui`
  - 현재 규모에서 멀티모듈은 과설계(YAGNI)로 판단. 기능이 커지면 패키지를
    그대로 Gradle 모듈로 승격 가능하도록 경계를 유지한다.
- **내비게이션**: Navigation 3 (`androidx.navigation3`). 문자열 route 대신 타입-세이프 `NavKey` + 백스택 리스트 방식. 홈 화면(툴 카드 그리드) → 각 툴 상세 화면
- **DI**: Koin
- **상태 관리**: 시스템 API 접근이 필요한 화면(기기정보, 네트워크, USB 디버깅)만
  ViewModel + StateFlow 사용. 순수 변환 로직(인코딩 도구)은 ViewModel 없이
  Composable 로컬 state로 처리
- **minSdk 26 / target latest**

## 기능 범위 (MVP)

### 1. 기기/앱 정보 (`feature/deviceinfo`)
- 기기 스펙: 모델명, OS 버전, API 레벨, CPU, RAM, 저장공간
- 화면 정보: 해상도, 밀도(dp/px), refresh rate
- 설치된 앱 목록 + 상세: 버전, 패키지명, 권한 목록, 서명(SHA-1/SHA-256)

### 2. 네트워크 · QR (`feature/network`)
- 네트워크 상태: Wi-Fi/모바일 여부, IP 주소 등 조회 가능한 범위
- QR 코드 생성: 텍스트/URL 입력 → QR 이미지 생성
- QR 코드 스캔: 카메라로 스캔 후 결과 표시
- (HTTP 요청 테스터는 이번 MVP 범위 밖. 필요 시 다음 단계에서 별도 스펙으로 추가)

### 3. 인코딩/변환 도구 (`feature/encoding`)
- Base64 encode/decode
- URL encode/decode
- Hex ↔ String
- JSON pretty-print / minify
- Timestamp ↔ 날짜 변환
- UUID 생성기

### 4. 개발자 옵션 · USB/무선 디버깅 (`feature/devoptions`)
- "개발자 옵션" 설정 화면 바로가기 (`Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS` Intent)
- "USB 디버깅" 설정 화면 바로가기
- **USB 디버깅 실제 토글**:
  - `WRITE_SECURE_SETTINGS` 권한 필요. **매니페스트에 `<uses-permission>`으로 선언 필요** —
    signature 레벨 권한이라 선언해도 자동으로 부여되진 않지만(설치 시 아무 다이얼로그도
    뜨지 않음), `adb shell pm grant`가 성공하려면 대상 앱이 해당 권한을 요청 목록에
    올려둔 상태여야 함. 선언하지 않으면 `pm grant`가 "package has not requested
    permission" 오류로 실패해서 토글 기능 자체가 동작하지 않음 (실기기 테스트로 발견된
    최초 설계 오류 — 원래는 "매니페스트 선언 불필요"라고 잘못 기술되어 있었음)
  - 권한 미보유 시: 안내 화면에 `adb shell pm grant com.touktw.devtool android.permission.WRITE_SECURE_SETTINGS`
    명령어 표시 + 클립보드 복사 버튼 제공
  - 권한 보유 시: 스위치 UI로 `Settings.Global.putInt(ADB_ENABLED, 0/1)` 직접 토글
  - 앱 시작 시마다 `checkSelfPermission`으로 권한 보유 여부 재확인 (adb로 권한을 취소할 수도 있으므로)
- **무선 디버깅(Wireless debugging) 실제 토글** (Android 11 / API 30 이상에서만 노출):
  - 동일한 `WRITE_SECURE_SETTINGS` 권한 재사용 (추가 권한 불필요)
  - 스위치 UI로 hidden 전역 설정 키 `adb_wifi_enabled`를
    `Settings.Global.putInt(resolver, "adb_wifi_enabled", 0/1)` 리플렉션/문자열 키로 직접 토글
    - 공개 상수가 아니므로 문자열 키 사용, 기기 제조사별로 동작하지 않을 가능성을 안내 문구로 명시
  - API 30 미만 기기에서는 해당 스위치를 숨김 처리 (기능 자체가 OS에 없음)
  - 전용 설정 화면으로 바로가기 Intent는 공개 API가 없어 제공하지 않고, 대신
    "개발자 옵션" 화면 바로가기로 대체 안내

## 권한

| 권한 | 용도 | 부여 방식 |
|---|---|---|
| `CAMERA` | QR 스캔 | 런타임 요청 |
| `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE` | 네트워크 상태 조회 | 설치 시 자동(normal) |
| `QUERY_ALL_PACKAGES` | 설치 앱 목록 조회, 시스템 앱 포함 (Android 11+ 패키지 가시성 제한 우회) | 매니페스트 선언. Play 스토어 배포가 아닌 개인용 사이드로드 앱이라 정책 제약 없음 |
| `WRITE_SECURE_SETTINGS` | USB/무선 디버깅 토글 | 매니페스트에 `<uses-permission>` 선언 필요(자동 부여는 안 됨) + adb로 사용자가 직접 `pm grant` |

## 에러 처리

- 권한이 없는 기능은 크래시 대신 비활성화 상태 + 안내 문구로 우아하게 저하
- 시스템 API 호출 실패는 `Result` 래핑 후 화면에 에러 상태로 노출

## 테스트

- 순수 로직(인코딩/변환, UUID, timestamp 변환)은 JUnit5 유닛 테스트
- ViewModel/Repository는 MockK로 Android 시스템 API 목킹
- Compose UI 테스트는 이번 MVP 범위 밖

## 스코프 밖 (다음 단계 후보)

- 간단 HTTP 요청 테스터
- SharedPreferences 뷰어/에디터
- Gradle 의존성 검색 도구
- 다크모드/테마 커스터마이징
