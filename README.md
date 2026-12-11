<div align="center">

<img src="docs/images/icon.svg" width="112" alt="나루 앱 아이콘" />

# 나루

**대전 지하철·버스를 한눈에**

열자마자 보이는 즐겨찾기, 앱을 열지 않아도 되는 홈 화면 위젯, 앱 안에서 끝나는 길찾기

[![CI](https://github.com/JiNS03/Naru/actions/workflows/ci.yml/badge.svg)](https://github.com/JiNS03/Naru/actions/workflows/ci.yml)
![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.5-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)

</div>

> **나루** — 배를 타고 내리던 곳. 오늘날의 정류장과 역을 뜻하는 순우리말이에요.

<br />

<div align="center">
<img src="docs/images/screen-welcome.png" width="19%" alt="소개: 대전 지하철·버스를 한눈에" />
<img src="docs/images/screen-favorites.png" width="19%" alt="즐겨찾기" />
<img src="docs/images/screen-widget.png" width="19%" alt="홈 화면 위젯" />
<img src="docs/images/screen-directions.png" width="19%" alt="길찾기" />
<img src="docs/images/screen-timetable.png" width="19%" alt="버스 운행 시간표" />
</div>

<br />

## 왜 만들었나요

대전에서 버스·지하철 시간을 확인하려면 매번 역을 다시 찾고, 버튼을 눌러야 시간이 바뀌고, 광고가 화면을 가렸어요.
나루는 **"앱을 열지 않고 위젯만 보고 탈 수 있게"**를 목표로 만들었어요.

## 주요 기능

| | 기능 | 이렇게 동작해요 |
| :---: | --- | --- |
| ⭐ | **즐겨찾기** | 역·정류장·버스 하나를 별표로 저장해요. 지하철은 시간표로 매초, 버스는 실시간으로 남은 시간이 줄어요. 길게 누르면 그룹·막차 알림, '편집'에서 순서를 바꿔요. |
| 🏠 | **홈 화면 위젯** | 띄울 것을 위젯마다 골라요(순서대로·그룹·직접 고르기). 1줄 띠부터 큰 위젯까지 크기에 맞춰 배치하고, 배경 진하기와 글자색도 정해요. |
| 🧭 | **길찾기** | 휴대폰 안에서 경로를 계산해요(RAPTOR). 걷기·버스·지하철을 실제 도로 위에 그리고, 버스만·지하철만도 골라요. 운행이 끝난 시간엔 첫차를 알려 줘요. |
| 🚇 | **지하철 1호선** | 대전교통공사 시간표로 양방향 다음 열차, 첫차·막차를 보여 줘요. 노선도 모양으로 역을 고르고 기본 역을 정해요. |
| 🚌 | **버스** | 정류장 실시간 도착, 노선 위 버스 위치, 운행 시간표(평일·토·일)를 봐요. 차고지에서 실제로 떠난 시각을 휴대폰에 모아 출발 예정 시각을 고쳐요. |
| 📍 | **내 주변** | 가까운 정류장을 지도와 함께 보여 줘요. 반경은 직접 정해요. |
| 🔔 | **막차 알림** | 걸어가는 시간까지 계산해서 막차 몇 분 전에 알려 줘요. |

## 개인정보를 지켜요

- **회원가입·광고·사용 통계가 없어요.** 즐겨찾기, 검색 기록, 위젯 설정은 휴대폰에만 있어요.
- **위치는 휴대폰 밖으로 나가지 않아요.** 내 주변·길찾기 계산은 기기 안에서 해요.
- 버스 정보를 받을 때 서버에는 **정류장·노선 번호만** 보내요.
- 공공데이터 인증키는 앱에 넣지 않고 서버(Cloudflare Worker)에만 둬요.
- 백업·기기 이전에서도 앱 데이터를 빼고, 잠금 화면 알림은 내용을 숨겨요.

자세한 점검 내용은 [보안·개인정보 점검](docs/security.md)에 있어요.

## 어떻게 만들었나요

```mermaid
flowchart LR
    subgraph Phone["안드로이드 휴대폰"]
        UI["앱 화면<br/>Jetpack Compose"]
        W["홈 화면 위젯<br/>Glance"]
        R["길찾기 엔진<br/>RAPTOR (Kotlin)"]
        D[("내장 데이터<br/>지하철 시간표 · 버스 노선 · 보행로")]
        DB[("즐겨찾기<br/>Room · DataStore")]
    end
    P["프록시<br/>Cloudflare Worker"]
    BIS["대전 버스정보시스템<br/>공공데이터 API"]
    UI --- R
    R --- D
    UI --- DB
    W --- DB
    UI -- "정류장·노선 번호" --> P
    W -- "정류장 번호" --> P
    P -- "인증키" --> BIS
```

| 영역 | 사용한 것 |
| --- | --- |
| 앱 | Kotlin, Jetpack Compose(Material 3), Glance 위젯, Room, DataStore, WorkManager |
| 지도 | 카카오맵 SDK |
| 서버 | Cloudflare Worker (GET만, 앱 토큰·호출 제한·짧은 캐시) |
| 데이터 도구 | Python (시간표·노선·보행로 변환) |
| 품질 | 단위 테스트, Android Lint, GitHub Actions CI, 의존성 sha256 검증 |

## 직접 빌드하기

JDK 17과 Android SDK가 필요해요.

```bash
cp local.properties.example local.properties   # sdk.dir 만 채우면 빌드돼요
./gradlew assembleDebug                         # 앱
./gradlew testDebugUnitTest lintDebug           # 테스트·린트
cd proxy && npm test                            # 프록시 테스트
```

버스 실시간 정보와 지도를 쓰려면 프록시 주소·앱 토큰과 카카오맵 키가 필요해요. 설정 방법은 [프로젝트 보고서 · 실행 방법](docs/REPORT.md#9-실행-방법)을 보세요.

## 문서

| 문서 | 내용 |
| --- | --- |
| [프로젝트 보고서](docs/REPORT.md) | 배경, 설계, 테스트 결과, 실행 방법 |
| [길찾기](docs/directions.md) | RAPTOR 엔진과 경로 데이터 |
| [버스 API](docs/bus-api.md) | 대전 버스 API 필드와 프록시 응답 |
| [보안·개인정보](docs/security.md) | 무엇이 어디로 가는지, 남은 위험 |
| [차량 정보·혼잡도 계획](docs/bus-vehicle-congestion.md) | 저상버스·혼잡도 조사와 계획 |
| [작업 목록](docs/tasks/README.md) | 진행 중인 작업과 상태 |

## 데이터 출처

- 대전교통공사 도시철도 1호선 시간표
- 대전광역시 버스정보시스템 (공공데이터포털)
- 보행로·역 위치 © [OpenStreetMap](https://www.openstreetmap.org/copyright) 기여자 (ODbL)

파일별 출처와 이용 조건은 [데이터 출처와 라이선스](docs/DATA_LICENSE.md)에 있어요. OpenStreetMap 에서 만든 길찾기 데이터는 ODbL 1.0 을 따라요.
