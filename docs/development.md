# 개발 안내

앱을 직접 빌드하거나 고치려는 사람을 위한 문서예요. 앱 소개는 [README](../README.md)에 있어요.

## 구조

| 구분 | 선택 | 이유 |
| --- | --- | --- |
| 화면 | Jetpack Compose, Material 3 | 매초 바뀌는 남은 시간을 상태 하나로 처리 |
| 위젯 | Jetpack Glance | 앱과 같은 Kotlin 문법으로 작성 |
| 저장 | Room, DataStore | 즐겨찾기·그룹은 DB, 설정값은 DataStore |
| 통신 | Retrofit, OkHttp, kotlinx.serialization | 프록시 JSON 을 형식에 맞게 받음 |
| 백그라운드 | AlarmManager, WorkManager | 막차 알림, 15분 주기 위젯 갱신 |
| 서버 | Cloudflare Worker (`proxy/`) | 공공데이터 인증키를 앱에 넣지 않으려고 |

```
app/src/main/java/com/daejeontransit/app/
├── MainActivity.kt      하단 탭, 화면 이동, 위젯·알림에서 들어오는 요청
├── TransitApp.kt        의존성 묶음, 알림 채널
├── data/                지하철 시간표, 버스, 길찾기, 즐겨찾기, 설정
├── ui/                  테마, 공용 부품, 화면
├── widget/              홈 화면 위젯과 설정 화면
└── alarm/               막차 알림
app/src/main/assets/     앱에 넣은 데이터 (시간표, 노선, 길찾기)
proxy/                   버스 정보 서버와 테스트
tools/                   데이터 변환 도구
```

### 시간표 계산 규칙 (`TimetableEngine`)

- **운행일**: 새벽 3시 전은 전날 운행으로 봐요. 00:04 막차는 전날 시간표 끝에 붙어요.
- **시간표 종류**: 공사 시간표가 평일과 주말·휴일 두 가지라 토요일에도 휴일 시간표를 써요.
- **다음 열차**: 지금과 같은 분에 떠나는 열차는 아직 안 떠난 것으로 봐요.
- **막차 알림 시각**: `막차 − 도보 시간 − 미리 알림 분`. 이미 지났으면 다음 운행일로 예약해요.

## 앱 빌드

JDK 17과 Android SDK 가 필요해요.

1. `local.properties.example` 을 `local.properties` 로 복사하고 `sdk.dir` 을 채워요. 이것만으로 빌드되고 지하철·길찾기는 동작해요.
2. 버스 실시간 정보: `proxy.baseUrl`, `proxy.appToken` 에 직접 배포한 프록시 주소와 토큰을 넣어요.
3. 지도: 카카오 개발자 콘솔에 Android 플랫폼(패키지 `com.naru.transit`, 내 서명 키의 해시)을 등록하고 네이티브 앱 키를 `kakao.nativeAppKey` 에 넣어요.
   디버그 키 해시는 이렇게 구해요.
   `keytool -exportcert -alias androiddebugkey -keystore ~/.android/debug.keystore -storepass android | openssl sha1 -binary | openssl base64`

```bash
./gradlew assembleDebug                  # 앱
./gradlew testDebugUnitTest lintDebug    # 테스트와 린트
cd proxy && npm test                     # 프록시 테스트
python -m unittest discover -s tools     # 데이터 도구 테스트
```

## 프록시 배포

```bash
cd proxy
npx wrangler login
npx wrangler secret put SERVICE_KEY   # 공공데이터포털 일반 인증키(Decoding)
npx wrangler secret put APP_TOKEN     # 긴 무작위 문자열
npx wrangler deploy
```

Windows 에서는 `powershell -ExecutionPolicy Bypass -File tools\set_app_token.ps1` 이 새 토큰을 만들어 프록시와 `local.properties` 에 함께 넣어요.
이미 배포한 앱이 있으면 `-Next`, `-Promote` 로 두 단계에 나눠 바꿔요 ([보안 문서](security.md)).

## 데이터 갱신

| 데이터 | 방법 |
| --- | --- |
| 지하철 시간표 | `python tools/djtc_xlsx_to_csv.py 시각표.xlsx > data/timetable.csv` → `python tools/timetable_to_json.py data/timetable.csv --version YYYY-MM-DD > app/src/main/assets/subway_line1.json` → `python tools/validate_timetable.py app/src/main/assets/subway_line1.json` |
| 버스 운행시간표 | `python tools/bus_timetable_to_json.py 버스시간표.xlsx --network app/src/main/assets/bus_network.json --version YYYY-MM-DD > app/src/main/assets/bus_timetable.json` |
| 정류장·노선 | `tools/fetch_bus_network.ps1` → `tools/bus_network_to_json.py` |
| 저상버스 차량 | `tools/fetch_bus_vehicles.ps1` → `python tools/bus_vehicles_to_json.py data/bus/vehicles --version YYYY-MM-DD > app/src/main/assets/bus_vehicles.json` |
| 길찾기 데이터 | [길찾기 문서](directions.md) |
| 공휴일 | `app/src/main/assets/holidays.json` 을 직접 고쳐요. 2027년은 공식 발표 뒤 다시 대조해야 해요 (`verified: false`) |

## 새 버전 내보내기

1. `app/build.gradle.kts` 의 `versionCode`, `versionName` 을 올려요.
2. `./gradlew assembleRelease` 로 만든 APK 를 `naru.apk` 라는 이름으로 GitHub 릴리스에 올리고 SHA-256 을 적어요.
   README 의 내려받기 단추와 앱의 새 버전 안내가 이 파일 이름을 가리켜요.
   태그는 꼭 `v1.2.3` 모양이어야 앱이 새 버전으로 알아봐요.
