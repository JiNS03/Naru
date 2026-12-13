# AGENTS.md — 나루 저장소에서 일하는 코딩 에이전트용 안내

이 파일은 Claude Code, Codex 같은 코딩 에이전트가 이 저장소에서 작업할 때 먼저 읽는 규칙이다.
앱 소개는 `README.md`, 프로젝트 보고서·실행 안내는 `docs/REPORT.md`, 해야 할 작업 목록은 `docs/tasks/README.md` 에 있다.

## 프로젝트 한 줄 요약

대전 지하철 1호선 시간표와 버스 실시간 도착을 즐겨찾기·홈 화면 위젯으로 보는 **안드로이드 전용** 앱.
버스 정보는 `proxy/`(Cloudflare Worker)를 거쳐 받는다.

## 작업 시작 전에

1. `docs/tasks/` 에서 맡은 작업 파일(`T??-*.md`)을 끝까지 읽는다. 그 파일의 **범위와 완료 기준**이 이 작업의 계약이다.
2. 작업 파일의 "선행 조건"이 충족되지 않았으면 코드를 고치지 말고 무엇이 빠졌는지 보고한 뒤 멈춘다.
   (예: 실제 시간표 CSV, 버스 API 실제 응답 같은 사람만 줄 수 있는 입력)
3. 브랜치 이름: `task/T??-짧은-설명` (예: `task/T02-build-security`).

## 명령어

| 목적 | 명령 | 필요한 것 |
| --- | --- | --- |
| 앱 디버그 빌드 | `./gradlew assembleDebug` | JDK 17+, Android SDK 35 (`local.properties` 의 `sdk.dir`) |
| 앱 단위 테스트 | `./gradlew testDebugUnitTest` | 위와 같음 |
| 린트 | `./gradlew lintDebug` | 위와 같음 |
| 프록시 테스트 | `cd proxy && npm test` | Node 20+ |
| 시간표 변환 | `python3 tools/timetable_to_json.py 입력.csv --version YYYY-MM > app/src/main/assets/subway_line1.json` | Python 3.10+ |
| 버스 시간표 변환 | `python3 tools/bus_timetable_to_json.py 버스시간표.xlsx --network app/src/main/assets/bus_network.json --version YYYY-MM-DD > app/src/main/assets/bus_timetable.json` | Python 3.10+ |

`local.properties` 가 없으면 `local.properties.example` 을 복사하고 `sdk.dir` 만 채운다. 프록시 값은 비워 둬도 빌드된다.

## 반드시 지킬 것

### 보안
- **비밀값을 커밋하지 않는다.** 공공데이터 인증키, 앱 토큰, 키스토어, `local.properties`, `.dev.vars` 는 절대 저장소에 넣지 않는다.
- 공공데이터 인증키는 앱 코드에 넣지 않는다. 버스·정류장·노선 데이터는 항상 `proxy/` 를 거친다.
- 평문 HTTP를 허용하지 않는다 (`network_security_config.xml` 유지).
- 프록시에 새 경로를 열 때는 GET만, 입력값은 정규식으로 검증, 앱 토큰 확인과 호출 제한을 그대로 적용한다.
- 앱이 외부에서 실행 코드를 내려받게 만들지 않는다. 외부 데이터는 JSON으로 받고 형식을 검증한다.
- `AndroidManifest.xml` 에 권한을 추가하면 PR 설명에 이유를 적는다.
- 모든 `PendingIntent` 는 `FLAG_IMMUTABLE`, 내부 리시버는 `exported=false`.
- 새 라이브러리는 `gradle/libs.versions.toml` 에 버전을 고정해서 추가하고, 의존성 검증 파일이 있으면 함께 갱신한다.
- 라이브러리나 플러그인을 추가·변경하면 `./gradlew --write-verification-metadata sha256 assembleDebug testDebugUnitTest lintDebug` 로 `gradle/verification-metadata.xml` 을 갱신해 같은 커밋에 넣는다. 갱신하지 않으면 빌드가 검증 실패로 멈춘다.

### 코드
- Kotlin, Jetpack Compose, Material 3. 색은 `ui/theme/Theme.kt` 의 `TransitColors` 만 쓴다.
- 시간 계산은 `data/subway/TimetableEngine.kt` 에 순수 함수로 두고 단위 테스트를 붙인다. 안드로이드 API를 섞지 않는다.
- 화면 문구는 한국어 해요체, 짧게 ("지금 출발하세요", "운행이 끝났어요").
- 터치 영역 48dp 이상, 아이콘 버튼에는 `contentDescription`.
- 가짜 데이터를 실제처럼 보이게 하지 않는다. 예시 데이터에는 `isSample` 같은 표시를 남기고 화면에 안내한다.

### 커밋과 PR
- `main` 에 직접 푸시하지 않는다. 작업 브랜치에서 PR을 연다.
- PR 설명: 무엇을 왜 바꿨는지, 실행한 명령과 결과, 확인하지 못한 것.
- 빌드나 테스트를 실행하지 못했으면 "통과"라고 쓰지 말고 실행하지 못했다고 쓴다.
- 작업 파일의 완료 기준을 모두 만족했으면 `docs/tasks/README.md` 의 상태 칸을 `완료` 로 바꾼다.

## 폴더 지도

```
app/src/main/java/com/daejeontransit/app/
  MainActivity.kt        하단 탭, 내비게이션, 딥링크
  TransitApp.kt          의존성 컨테이너
  data/subway            시간표 모델, TimetableEngine, TimetableRepository
  data/bus               프록시 API 클라이언트
  data/fav               Room (즐겨찾기, 그룹)
  ui/screens             화면
  widget                 Glance 위젯
  alarm                  막차 알림
app/src/main/assets      subway_line1.json(공사 2026-03-30 시간표), holidays.json
app/src/test             단위 테스트
proxy/                   Cloudflare Worker + node 테스트
tools/                   시간표 변환 도구
docs/tasks/              작업 지시서
```
