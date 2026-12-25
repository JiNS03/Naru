<div align="center">

<img src="docs/images/icon.svg" width="112" alt="나루 앱 아이콘" />

# 나루

**대전 지하철·버스를 한눈에**

열자마자 보이는 즐겨찾기, 앱을 열지 않아도 되는 홈 화면 위젯, 앱 안에서 끝나는 길찾기

[![CI](https://github.com/JiNS03/Naru/actions/workflows/ci.yml/badge.svg)](https://github.com/JiNS03/Naru/actions/workflows/ci.yml)
![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.5-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)

<br />

<a href="https://github.com/JiNS03/Naru/releases/latest/download/naru.apk"><img src="https://img.shields.io/badge/APK%20%EB%82%B4%EB%A0%A4%EB%B0%9B%EA%B8%B0-%EC%B5%9C%EC%8B%A0%20%EB%B2%84%EC%A0%84-2563EB?style=for-the-badge&logo=android&logoColor=white" height="52" alt="APK 내려받기 (최신 버전)" /></a>
<br />
<sub>안드로이드 8.0 이상 · [모든 버전과 변경 내용](https://github.com/JiNS03/Naru/releases) · [설치 방법](#-설치하기)</sub>

</div>

> **나루** — 배를 타고 내리던 곳. 오늘날의 정류장과 역을 뜻하는 순우리말이에요.

<br />

<div align="center">
<img src="docs/images/app-directions.png" width="24%" alt="길찾기: 대전역에서 갤러리아타임월드까지, 지도에 실제 경로" />
<img src="docs/images/app-stop.png" width="24%" alt="정류장 실시간 도착: 대전역" />
<img src="docs/images/app-subway.png" width="24%" alt="지하철 1호선: 시청역 양방향 다음 열차" />
<img src="docs/images/app-timetable.png" width="24%" alt="버스 운행 시간표: 116번" />
<br /><sub>실제 앱 화면 (대전역 → 갤러리아타임월드 길찾기, 대전역 정류장, 시청역, 116번 시간표). 어두운 화면으로 찍었고, 처음 설치하면 밝은 화면이에요.</sub>
</div>

<br />

## 📲 설치하기

1. 휴대폰에서 [**최신 APK 내려받기**](https://github.com/JiNS03/Naru/releases/latest/download/naru.apk)를 눌러요.
2. 내려받은 `naru.apk` 를 열어요. 처음이면 "출처를 알 수 없는 앱 설치"를 브라우저(또는 내 파일)에 허용해 달라고 나와요.
3. 설치가 끝나면 나루를 열어 즐겨찾기를 추가하고, 홈 화면을 꾹 눌러 **위젯 → 나루**를 놓아요. 자세한 방법은 앱의 **설정 → 위젯 사용법 보기**가 알려 줘요.

새 버전이 나오면 앱의 즐겨찾기 화면에 알려 줘요 (1.0.18 부터). 받아서 덮어 설치하면 즐겨찾기와 위젯 설정이 그대로 이어져요.
내려받은 파일이 맞는지 확인하려면 [릴리스 페이지](https://github.com/JiNS03/Naru/releases)에 적힌 SHA-256 값과 비교해요.

## 왜 만들었나요

대전에서 버스·지하철 시간을 확인하려면 매번 역을 다시 찾고, 버튼을 눌러야 시간이 바뀌고, 광고가 화면을 가렸어요.
나루는 **"앱을 열지 않고 위젯만 보고 탈 수 있게"**를 목표로 만들었어요.

## 주요 기능

| | 기능 | 이렇게 동작해요 |
| :---: | --- | --- |
| ⭐ | **즐겨찾기** | 역·정류장·버스 하나를 별표로 저장해요. 지하철은 시간표로 매초, 버스는 실시간으로 남은 시간이 줄어요. 길게 누르면 그룹·막차 알림, '편집'에서 순서를 바꿔요. |
| 🏠 | **홈 화면 위젯** | 띄울 것을 위젯마다 골라요(순서대로·그룹·직접 고르기). 1줄 띠부터 큰 위젯까지 크기에 맞춰 배치하고, 배경 진하기와 글자색도 정해요. |
| 🧭 | **길찾기** | 휴대폰 안에서 경로를 계산해요(RAPTOR). 도착지는 역·정류장뿐 아니라 장소 이름(가게·학교·건물)이나 지도에서 찍은 곳도 돼요. 여러 경로를 시간·환승·걷기를 함께 따진 추천 순으로 보여 주고, 걷기·버스·지하철을 실제 도로 위에 그려요. |
| 🚇 | **지하철 1호선** | 대전교통공사 시간표로 양방향 다음 열차, 첫차·막차를 보여 줘요. 노선도 모양으로 역을 고르고 기본 역을 정해요. |
| 🚌 | **버스** | 정류장 실시간 도착, 노선 위 버스 위치, 대전시 운행시간표 그대로의 회차별 출발 시각(평일·토·일)을 봐요. 차고지 대기 버스는 공식 시간표로 출발 시각을 알려 주고, 실제로 떠난 시각을 휴대폰에 모아 고쳐요. |
| 📍 | **내 주변** | 가까운 정류장을 지도와 함께 보여 줘요. 반경은 직접 정해요. |
| 🔔 | **막차 알림** | 걸어가는 시간까지 계산해서 막차 몇 분 전에 알려 줘요. |

## 화면 둘러보기

### ⭐ 즐겨찾기와 홈 화면 위젯

<table>
<tr>
<td width="33%"><img src="docs/images/app-favorites.png" alt="즐겨찾기: 그룹, 정류장·버스·지하철 카드" /></td>
<td width="33%"><img src="docs/images/app-favorites-edit.png" alt="즐겨찾기 편집: 화살표로 순서 바꾸기" /></td>
<td width="33%"><img src="docs/images/app-widget.png" alt="홈 화면 위젯" /><br /><br /><img src="docs/images/app-widget-look.png" alt="위젯 설정: 배경 진하기, 글자색, 최대 개수, 미리보기" /></td>
</tr>
<tr>
<td><b>즐겨찾기</b><br />정류장은 오는 버스 3대, 버스 한 대만 고르면 번호를 크게. 그룹으로 나눠 보고, 카드를 길게 누르면 그룹·막차 알림을 바꿔요.</td>
<td><b>순서 바꾸기</b><br />'편집'을 누르면 카드 옆 화살표로 바로 옮겨요. 움직이는 게 그대로 보여요.</td>
<td><b>홈 화면 위젯</b><br />위젯마다 띄울 것(순서대로·그룹·직접 고르기)과 배경 진하기·글자색·최대 개수를 정하고, 미리보기로 확인해요.</td>
</tr>
</table>

### 🧭 길찾기 — 출발과 도착만 고르면

<table>
<tr>
<td width="33%"><img src="docs/images/app-directions-list.png" alt="경로 목록: 추천 순" /></td>
<td width="33%"><img src="docs/images/app-trip-map.png" alt="경로 상세: 지도" /></td>
<td width="33%"><img src="docs/images/app-trip-steps.png" alt="경로 상세: 단계별 안내와 실시간 정보" /></td>
</tr>
<tr>
<td><b>여러 경로를 한눈에</b><br />여러 경로를 추천 순으로 (환승·걷기가 적고 빨리 가는 순). 구간 막대로 걷기·버스·지하철 비율을 보여 줘요.</td>
<td><b>실제 도로 위 경로</b><br />버스는 실제 주행 경로, 걷기는 보행로. 지도는 크게 볼 수 있어요.</td>
<td><b>단계별 안내</b><br />타는 곳·내리는 곳·기다리는 시간, 첫 버스는 실시간 정보까지. 운행이 끝났으면 첫차를 알려 줘요.</td>
</tr>
</table>

### 🚌 버스 — 실시간 도착부터 시간표까지

<table>
<tr>
<td width="33%"><img src="docs/images/app-stop.png" alt="정류장 실시간 도착" /></td>
<td width="33%"><img src="docs/images/app-route.png" alt="노선 상세: 버스 위치" /></td>
<td width="33%"><img src="docs/images/app-timetable.png" alt="운행 시간표" /></td>
</tr>
<tr>
<td><b>정류장 실시간</b><br />3분 안은 초 단위로, 매초 줄어요. ☆로 정류장이나 버스 한 대만 즐겨찾기해요.</td>
<td><b>노선 위 버스 위치</b><br />지금 몇 대가 어디쯤 오는지. 30초마다 새로 받아요.</td>
<td><b>운행 시간표</b><br />대전시 운행시간표의 기점·회차지 회차별 출발 시각, 다음 출발 강조. 노선 유형과 저상·전기·수소 버스 안내도 보여요. 시간표가 없는 노선은 간격으로 계산한 예상이라고 밝혀요.</td>
</tr>
</table>

### 🚇 지하철 · 검색 · 위젯 설정

<table>
<tr>
<td width="33%"><img src="docs/images/app-subway.png" alt="지하철 1호선 시청역" /></td>
<td width="33%"><img src="docs/images/app-search.png" alt="검색: 201" /></td>
<td width="33%"><img src="docs/images/app-widget-settings.png" alt="위젯 설정: 보여 줄 것 고르기" /></td>
</tr>
<tr>
<td><b>1호선 시간표</b><br />양방향 다음 열차와 남은 열차 목록, 첫차·막차. 시간표라 인터넷이 없어도 돼요.</td>
<td><b>검색</b><br />역·정류장 이름, 정류장 번호(5자리), 버스 번호. 검색은 휴대폰 안에서 해요.</td>
<td><b>위젯 설정</b><br />홈 화면에서 위젯을 길게 누르거나 앱 설정 탭에서 열어요. 그룹 하나만 띄울 수도 있어요.</td>
</tr>
</table>

### ✨ 처음 써도 어렵지 않게

<div align="center">
<img src="docs/images/screen-welcome.png" width="19%" alt="소개: 대전 지하철·버스를 한눈에" />
<img src="docs/images/screen-favorites.png" width="19%" alt="소개: 즐겨찾기" />
<img src="docs/images/screen-widget.png" width="19%" alt="소개: 홈 화면 위젯" />
<img src="docs/images/screen-directions.png" width="19%" alt="소개: 길찾기" />
<img src="docs/images/screen-style.png" width="19%" alt="소개: 밝은 화면과 어두운 화면 고르기" />
<br /><sub>처음 열면 움직이는 그림으로 핵심 기능을 소개해요. 화면 색도 바로 골라 볼 수 있어요.</sub>
<br /><br />
<img src="docs/images/guide-kinds.png" width="19%" alt="위젯 사용법: 위젯 두 가지" />
<img src="docs/images/guide-place.png" width="19%" alt="위젯 사용법: 홈 화면에 놓기" />
<img src="docs/images/guide-settings.png" width="19%" alt="위젯 사용법: 꾹 눌러 설정 열기" />
<img src="docs/images/guide-resize.png" width="19%" alt="위젯 사용법: 크기와 개수 바꾸기" />
<img src="docs/images/guide-look.png" width="19%" alt="위젯 사용법: 색과 배경 바꾸기" />
<br /><sub>첫 즐겨찾기를 만들면 위젯 사용법을 따로 알려 줘요. 둘 다 설정 탭에서 다시 볼 수 있어요.</sub>
</div>

## 개인정보를 지켜요

- **회원가입·광고·사용 통계가 없어요.** 즐겨찾기, 검색 기록, 위젯 설정은 휴대폰에만 있어요.
- **내 위치 좌표를 나루 서버로 보내지 않아요.** 내 주변·길찾기 계산은 휴대폰 안에서 해요.
- 나루 서버로 보내는 것은 **정류장·노선 번호**와, 길찾기에서 장소를 찾을 때 입력한 **검색어**뿐이에요. 검색어는 카카오 장소 검색에 쓰고 저장하지 않아요.
- 하루에 한 번 GitHub 에서 **새 버전이 있는지** 확인해요. 보내는 개인정보는 없지만 GitHub 는 접속 IP 를 알 수 있어요. 설정에서 끌 수 있어요.
- 지도를 열면 카카오가 **화면에 보이는 지역**을 알 수 있어요. 지도 그림을 카카오에서 받아 오기 때문이에요.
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

## 개발자라면

빌드 방법과 폴더 구조는 [개발 안내](docs/development.md)에 있어요.

| 문서 | 내용 |
| --- | --- |
| [개발 안내](docs/development.md) | 구조, 빌드, 프록시 배포, 데이터 갱신 |
| [길찾기](docs/directions.md) | RAPTOR 엔진과 경로 데이터 |
| [버스 API](docs/bus-api.md) | 대전 버스 API 필드와 프록시 응답 |
| [보안·개인정보](docs/security.md) | 무엇이 어디로 가는지, 남은 위험 |

## 데이터 출처

- 대전교통공사 도시철도 1호선 시간표
- 대전광역시 시내버스 운행시간표
- 길찾기 장소 검색: 카카오 로컬 API
- 대전광역시 버스정보시스템 (공공데이터포털)
- 보행로·역 위치 © [OpenStreetMap](https://www.openstreetmap.org/copyright) 기여자 (ODbL)

파일별 출처와 이용 조건은 [데이터 출처와 라이선스](docs/DATA_LICENSE.md)에 있어요. OpenStreetMap 에서 만든 길찾기 데이터는 ODbL 1.0 을 따라요.

## 라이선스

코드는 [MIT 라이선스](LICENSE)예요. 앱에 들어 있는 데이터 파일은 코드 라이선스와 따로, 각 출처의 이용 조건을 따라요 ([데이터 출처와 라이선스](docs/DATA_LICENSE.md)).
