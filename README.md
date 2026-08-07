# Android Developer

안드로이드 개발자가 자신의 폰에 설치해서 쓰는 온디바이스 개발자 툴박스 앱입니다.

- **패키지**: `com.touktw.devtool`
- **언어/UI**: Kotlin 2.0 (K2), Jetpack Compose, Material 3
- **DI**: Koin
- **minSdk**: 26

## 기능

- **기기/앱 정보**: 기기 스펙, 화면 정보, 설치된 앱 목록/권한/서명 조회
- **네트워크 · QR**: 네트워크 상태 조회, QR 코드 생성/스캔
- **인코딩/변환**: Base64, URL 인코딩, Hex ↔ String, JSON pretty-print, Timestamp 변환, UUID 생성
- **개발자 옵션**: 개발자 옵션/USB 디버깅 화면 바로가기, USB·무선 디버깅 실제 토글

각 기능의 상세 설계는 [`docs/superpowers/specs`](docs/superpowers/specs)를 참고하세요.

## 아키텍처

단일 모듈(app) + feature-package 구조로 경계를 유지합니다.

```
feature/deviceinfo
feature/network
feature/encoding
feature/devoptions
core/di
core/ui
```

## 테스트

- 순수 로직: JUnit5
- ViewModel/Repository: MockK로 Android 시스템 API 목킹
