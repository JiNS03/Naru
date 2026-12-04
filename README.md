# 나루 — 대전 버스·지하철 도착 앱 (안드로이드)


> 나루: 배를 타고 내리던 곳. 오늘날의 정류장과 역을 뜻하는 순우리말.
대전 지하철 1호선 시간표와 버스 실시간 도착을 즐겨찾기·홈 화면 위젯으로 보는 개인용 앱.
명세서와 와이어프레임(v1)을 기준으로 만든 첫 버전이다.

## 구성

```
app/      안드로이드 앱 (Kotlin, Jetpack Compose, Glance 위젯, Room)
proxy/    버스 API 프록시 (Cloudflare Worker). 공공데이터 인증키는 여기에만 둔다
tools/    시간표 CSV → 앱용 JSON 변환 스크립트
```

## v1에서 되는 것

| 기능 | 상태 | 위치 |
| --- | --- | --- |
| 하단 탭 (즐겨찾기 · 내 주변 · 검색 · 지하철 · 길찾기 v2) | 구현 | `MainActivity.kt` |
| 지하철 역·방향별 다음 열차, 매초 자동 갱신 | 구현 | `SubwayScreen.kt`, `TimetableEngine.kt` |
| 평일·토요일·휴일 시간표 자동 전환, 자정 넘은 막차 처리 | 구현 | `TimetableEngine.kt` |
| 즐겨찾기 (별표 추가, 별칭, 도보 시간, 순서, 그룹·시간대 자동 전환) | 구현 | `FavoritesScreen.kt`, `EditDialogs.kt` |
| 나가야 할 시간 (도보 시간 반영) | 구현 | 즐겨찾기 카드, 지하철 탭, 위젯 |
| 막차 알림 (기기 안에서 예약, 재부팅 후 재예약) | 구현 | `alarm/` |
| 홈 화면 위젯 (작게: 1개, 크게: 3개, 탭하면 해당 화면) | 구현 | `widget/` |
| 버스 정류장 실시간 도착 (정류소 ID 7자리로 조회) | 구현, 실제 응답으로 확인 필요 | `StopScreen.kt`, `proxy/` |
| 오프라인 동작 (지하철) | 구현 (시간표 내장) | `assets/` |
| 정류장 이름·버스 번호 검색, 내 주변, 노선 상세(버스 위치) | 다음 버전 | 정류소·노선 정보 API 필요 |
| 길찾기 | v2 | ODsay 또는 TMAP API |

## 꼭 바꿔야 하는 데이터 3가지

1. **지하철 시간표** — 지금 `app/src/main/assets/subway_line1.json` 은 **가짜 예시**다 (`isSample: true`, 앱 상단에 안내가 뜬다).
   대전교통공사 홈페이지의 역별 시간표를 CSV로 옮긴 뒤 변환한다.
   ```bash
   python3 tools/timetable_to_json.py 시간표.csv --version 2026-12 > app/src/main/assets/subway_line1.json
   ```
   CSV 형식은 `tools/timetable_to_json.py` 맨 위 설명 참고. 역 이름 목록(반석~판암 22개 역)도 그 파일에 있으니 실제 역명과 맞는지 한 번 확인할 것.
2. **공휴일** — `assets/holidays.json` 의 2026·2027년 날짜는 직접 정리한 값이라 `verified: false` 다. 공식 발표(대체공휴일, 임시공휴일)와 대조해서 고친다.
3. **버스 API 응답 필드** — 대전 정류소별 도착정보 API의 상세 응답 항목이 포털 소개 페이지에 나와 있지 않다.
   활용신청 후 받은 요청주소로 실제 응답을 한 번 받아 보고, `proxy/wrangler.toml` 의 `ARRIVE_OPERATION` 과
   `proxy/src/index.js` 의 `FIELD` 목록을 맞춘다.

## 실행 방법

### 1. 프록시 배포 (버스 기능을 쓸 때)

```bash
cd proxy
npm test                              # 파싱·호출 제한 테스트
npx wrangler login
npx wrangler secret put SERVICE_KEY   # 공공데이터포털 일반 인증키(Decoding)
npx wrangler secret put APP_TOKEN     # 긴 무작위 문자열 (예: openssl rand -hex 32)
npx wrangler deploy
```

### 2. 앱 빌드

1. Android Studio에서 이 폴더를 연다 (Gradle 동기화에 몇 분 걸린다).
2. `local.properties.example` 을 참고해 `local.properties` 에 `proxy.baseUrl`, `proxy.appToken` 을 넣는다.
   프록시 없이도 지하철 기능과 위젯은 동작한다.
3. 휴대폰을 개발자 모드 + USB 디버깅으로 연결하고 Run.
4. 단위 테스트: `./gradlew test` (시간표 계산, 그룹 시간대)

## 보안 메모

- 공공데이터 인증키는 앱·저장소 어디에도 없다. 프록시의 비밀 값(`wrangler secret`)에만 있다.
- 앱 → 프록시 통신은 HTTPS만 허용한다 (`network_security_config.xml`, `proxy.baseUrl` 이 https가 아니면 빌드 실패).
- 프록시는 `GET /arrivals?stopId=7자리숫자` 하나만 열어 두고, 앱 토큰 확인, IP당 분당 60회 제한, 30초 캐시를 건다.
  앱 토큰은 APK를 풀면 보이므로 "아무나 못 쓰게 하는 1차 장벽"일 뿐이다. 더 막으려면 Cloudflare의 Rate Limiting 규칙을 추가한다.
- 로그인과 개인정보가 없다. 즐겨찾기는 기기 안(Room)에만 저장되고 `allowBackup=false` 다.
- 릴리스 빌드는 코드 축소(R8)를 켠다.

## 구조 한눈에 보기

```
data/subway  TimetableEngine(순수 계산) ← TimetableRepository(assets 읽기)
data/bus     BusRepository → Retrofit → 프록시
data/fav     Room: favorites, fav_groups
ui/screens   즐겨찾기 / 내 주변 / 검색 / 지하철 / 정류장 상세
widget       Glance 위젯, 다음 분 갱신 예약, 15분 주기 WorkManager
alarm        막차 알림 예약(AlarmManager), 부팅 후 재예약
```
