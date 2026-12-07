# 대전 버스 API 정리 (T05)

공공데이터포털 개발계정으로 승인받은 대전광역시 버스정보시스템 API 4종. 루트는 `https://apis.data.go.kr/6300000`.
오퍼레이션과 요청변수는 포털 상세 페이지 명세(2026-12-05 확인), 응답은 `tools/fetch_bus_samples.ps1` 로 받은 실제 응답(`proxy/test/fixtures/`)을 기준으로 한다.

| API (포털 번호) | 경로 | 오퍼레이션 | 요청변수 | 나루에서 쓰는 곳 |
| --- | --- | --- | --- | --- |
| 정류소별 도착정보 (15157920) | `/arrive` | `getArrInfoByUid` / `getArrInfoByStopID` | `arsId`(5자리) / `BusStopID`(7자리) | 프록시 `/arrivals` |
| 정류소정보 (15157895) | `/stationinfo` | `getStationByUid` / `getStationByStopID` | `arsId` / `BusStopID` | 도착 버스가 없을 때 정류장 이름 (T06에서 검색) |
| 노선정보 (15157896) | `/busRouteInfo` | `getRouteInfoAll`, `getRouteInfo`, `getStaionByRoute`, `getStaionByRouteAll` | `reqPage` / `busRouteId` | T08 |
| 버스 위치정보 (15157881) | `/busposinfo` | `getBusPosByRtid` | `busRouteId` | T08 |

정류장 번호는 두 가지다. **표지판에 적힌 5자리(ARS, `arsId`)** 와 시스템 내부 **7자리(`BUS_NODE_ID`)**. 앱은 둘 다 받고, 사용자에게는 5자리를 안내한다.

## 응답 공통

```xml
<ServiceResult><msgHeader><headerCd>0</headerCd><headerMsg>정상적으로 처리되었습니다.</headerMsg>…</msgHeader><msgBody><itemList>…</itemList>…</msgBody></ServiceResult>
```

| `headerCd` | 뜻 | 프록시 처리 |
| --- | --- | --- |
| 0 | 정상 | 파싱 |
| 4 | 결과 없음 (예: 오는 버스 없음) | 빈 목록 |
| 그 밖 | 오류 | 502 `upstream_failed` |

게이트웨이 오류는 `<OpenAPI_ServiceResponse><cmmMsgHeader><returnAuthMsg>…` 형태(예: 필수 변수 누락 시 `HTTP 에러`). 잘못된 키는 HTTP 403.

## 도착정보 `itemList` 필드

| 태그 | 명세상 뜻 | 실제 값 예 | 프록시 JSON | 앱에서 쓰는 곳 |
| --- | --- | --- | --- | --- |
| `ROUTE_NO` | 노선번호 | `1001` (앞에 공백이 올 수 있음) | `routeNo` | 노선 번호 |
| `ROUTE_TP` | 노선 타입 1 급행 2 간선 3 지선 4 외곽 5 마을 6 첨단 | `3  ` | `routeType` ("지선") | 노선 번호 아래 |
| `DESTINATION` | 종점 | `시청환승지` | `destination` | "○○ 방면" |
| `EXTIME_MIN` / `EXTIME_SEC` | 도착예정 분 / 초 | `6` / `341` | `minutes` / `seconds` | 큰 숫자, 정렬 |
| `STATUS_POS` | 잔여 정류장 수 | `2` | `stopsAway` | "2정거장 전" |
| `LAST_CAT` | 1 첫차 2 막차 3 일반 | `2` | `isFirst` / `isLast` | "첫차"·"막차" |
| `MSG_TP` | 01 도착 02 출발 03 몇분후 도착 04 교차로 통과 06 진입중 07 차고지 운행대기중 | `03` | `message` (03은 null) | 분 옆 상태 문구 |
| `STOP_NAME` | 명세: 최근 통과 정류소 명칭 | `국립중앙과학관입구` | `stopName` | 정류장 이름 (아래 참고) |
| `BUS_NODE_ID` / `BUS_STOP_ID` | 요청 정류소 7자리 / 5자리 | `8002203` / `43210` | `busNodeId` / `arsId` | 정류장 번호 표시 |
| `CAR_REG_NO` | 차량번호 | `대전75자9816` | `carNo` | 화면에는 표시 안 함 |
| `ROUTE_CD` | 노선ID | `30300151` | (미사용) | T08에서 노선 상세 연결 |
| `LAST_STOP_ID`, `INFO_OFFER_TM` | 최근 통과 정류소ID, 정보생성시간 | | (미사용) | |

**명세와 실제가 다른 점**: `STOP_NAME` 은 명세에 "최근 통과 정류소 명칭"이라고 되어 있지만, 실제 응답에서는 버스마다 `LAST_STOP_ID` 가 달라도 모두 조회한 정류장 이름이었다. 그래서 정류장 이름으로 쓴다.

**고친 버그**: 이전 프록시는 `LAST_CAT=1`(첫차)을 막차로 표시했다. 이제 2가 막차다.

## 샘플 다시 받기

```powershell
powershell -ExecutionPolicy Bypass -File tools\fetch_bus_samples.ps1
```
인증키는 실행할 때만 입력하고 저장 파일에서는 지운다. 빈 결과(`arrivals-empty.xml`)는 덮어쓰지 않는다.

## 노선·정류장 내장 데이터 (T06~T08)

대전 API에는 **정류장 이름 검색이 없다**. 전체 정류장은 `getStaionByRouteAll` 을 100건씩 여러 페이지 받아야 얻을 수 있다.
Cloudflare Workers 무료 플랜은 요청 하나에서 외부 호출을 50번까지만 허용해서, 지시서(T06)처럼 프록시가 매일 목록을 받는 방식은 쓸 수 없다.
그래서 지하철 시간표처럼 **앱에 내장**한다.

```powershell
powershell -ExecutionPolicy Bypass -File toolsetch_bus_network.ps1      # data/bus/raw/ 에 원본 저장 (git 제외)
python tools/bus_network_to_json.py data/bus/raw --version YYYY-MM-DD > app/src/main/assets/bus_network.json
```

| 쓰는 곳 | 데이터 |
| --- | --- |
| 검색 탭 정류장 이름 검색 (T06) | `stops[].name`, `ars` — 기기 안에서 찾고 검색어를 서버로 보내지 않음 |
| 내 주변 (T07) | `stops[].lat/lng` — 위치는 기기 안에서 거리 계산에만 씀 |
| 노선 상세 (T08) | `routes[]`, `routeStops` (경유 순서), `turnIndex` 로 방향 나눔 |

실시간 버스 위치만 프록시 `GET /routes/{노선ID 8자리}/buses` (→ `getBusPosByRtid`, 15초 캐시)로 받는다.

### 버스 위치 `itemList` 필드

| 태그 | 명세상 뜻 | 프록시 JSON |
| --- | --- | --- |
| `BUS_NODE_ID` / `BUS_STOP_ID` | 정류소ID 7자리 / 5자리 | `nodeId` / `arsId` |
| `DIR` | 0 상행, 1 하행 | `dir` (반환점처럼 양방향에 있는 정류소일 때 방향 결정에 사용) |
| `PLATE_NO` | 버스 번호(차량번호) | `plateNo` |
| `GPS_LATI` / `GPS_LONG`, `TOTAL_DIST`, `EVT_CD`, `ARR_TIME`, `ud_type` | 차량 좌표, 누적 거리, 이벤트 유형 등 | (미사용) |
