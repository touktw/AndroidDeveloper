# 앱 아이콘 설계

- **날짜**: 2026-08-08
- **범위**: `com.touktw.devtool` 런처 아이콘 (Adaptive Icon)

## 개요

지금까지 앱에 런처 아이콘이 없었다(`AndroidManifest.xml`에 `android:icon` 미선언).
브라우저 비주얼 컴패니언으로 여러 구도를 비교하며 아래 디자인으로 확정했다.

## 컨셉

Android 로봇(bugdroid) 머리 + 렌치. "안드로이드 개발자 툴박스"라는 정체성을
로봇 머리로, "개발자 도구"라는 성격을 렌치로 표현한다. 몸통/팔은 108dp 크기에서
디테일이 뭉개지고 우상단 여백이 불안정해 보여 제거했고, 렌치는 머리 아래에
가로로 배치해 균형을 맞췄다.

## 색상

- 배경: 진회색 `#2B2F33` 단색
- 전경(로봇 머리, 렌치): Android 그린 `#3DDC84` 단색
- 눈(음각): 배경색과 동일한 `#2B2F33`로 로봇 머리 위에 덮어 그려 네거티브 스페이스로 표현

## 구성 (108x108dp 캔버스 기준)

전체 전경 그룹을 캔버스 중심(54,54) 기준 82% 스케일로 인셋 처리
(Adaptive Icon 안전 원 66dp 권고에 맞춰 조정 — 아래 참고).

- 더듬이 2개: 머리 좌우에서 대각선으로 뻗어나가는 선 + 끝의 원형 점
- 머리: 반원형 돔 (`M28,60 A26,26 0 0,1 80,60 Z`)
- 눈 2개: 머리 위에 배경색으로 덮어 그린 작은 원
- 렌치: Material Symbols "build" 아이콘의 검증된 path를 사용. 머리 아래에
  가로로 배치 (중심 `(54,79)`, `rotate(135deg)`, `scale(1.85)`)

## 구현 방식

- minSdk 26이므로 레거시 PNG mipmap 없이 Adaptive Icon(`mipmap-anydpi-v26`)만 지원
- `res/drawable/ic_launcher_background.xml`: 108x108 전체를 채우는 단색 벡터
- `res/drawable/ic_launcher_foreground.xml`: 위 구성을 그대로 옮긴 벡터 (로봇 머리 + 렌치)
- `res/mipmap-anydpi-v26/ic_launcher.xml`, `ic_launcher_round.xml`: background/foreground를
  묶는 adaptive-icon 정의
- `AndroidManifest.xml`의 `<application>`에 `android:icon`, `android:roundIcon` 추가

## 안전 원 검증

Google 권고(Adaptive Icon 안전 원 지름 66dp, 중심 반경 33dp)에 맞춰 전체
스케일을 95% → 82%로 낮췄다. 가장 바깥으로 뻗는 요소(렌치 조 끝, 더듬이 끝)의
중심 기준 반경이 스케일 적용 전 약 38~39dp였고, 82% 스케일에서 약 31~32dp로
안전 원 안에 들어온다.
