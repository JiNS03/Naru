# 앱 안 길찾기

출발지(기본은 지금 위치, 역·정류장으로 바꿀 수 있음)에서 도착지까지 버스·지하철 경로를 **휴대폰 안에서** 계산한다. 위치는 서버로 보내지 않는다.
출발·도착은 ⇅ 버튼으로 바꿀 수 있고, "지금 위치"는 어느 쪽에도 둘 수 있다.

지금 위치: 정확한 위치를 허용하면 GPS·네트워크·통합 위치를 함께 받아 오차 30m 안이 오면 바로 쓴다 (최대 15초).
휴대폰에 남은 위치는 2분 안·오차 150m 안일 때만 그대로 쓰고, 아니면 "지난 위치"로 표시한 뒤 새 위치로 바꾼다.
예전 방식(카카오맵 앱으로 연결)은 브랜치 `backup/directions-kakao-link` 에 남아 있고, 앱 안에서도 "카카오맵으로도 보기" 버튼으로 쓸 수 있다.

## 구성

| 파일 | 역할 |
| --- | --- |
| `data/directions/RaptorEngine.kt` | 경로 계산 (RAPTOR). 안드로이드 API 없이 순수 계산 |
| `data/directions/DirectionsRepository.kt` | 내장 데이터로 망을 만들고(요일별 캐시) 엔진을 부름, 지도용 선 |
| `ui/screens/TripPlannerContent.kt` | 도착지 고르기, 경로 후보, 단계별 안내, 첫 버스 실시간 |
| `ui/components/TripMap.kt` | 카카오맵에 경로 선 (걷기 회색, 버스 파랑, 지하철 초록) |
| `assets/directions.json` | 역 좌표, 소요 시간, 환승 도보 시간, 버스 실제 주행 경로 |

## 계산 방식과 정확도

| 구간 | 방식 | 정확도 |
| --- | --- | --- |
| 지하철 | 공사 시간표의 실제 출발 시각. 역 사이 시간은 시간표에서 구한 중앙값 | 높음 |
| 버스 기다림 | 첫차~막차 사이에는 배차 간격의 절반을 기다린다고 봄 | 추정 (첫 버스는 화면에서 실시간으로 보여 줌) |
| 버스 탑승 | 노선 평균 운행시간(RUN_TM)을 정류장 누적거리 비율로 나눔 | 추정 (정체 반영 안 함) |
| 갈아탈 때 걷기 | OpenStreetMap 실제 보행로 최단거리, 400m 이내, 분속 72m | 높음 |
| 출발지·도착지 걷기 | 직선거리 × 1.3 | 추정 |

- 최대 탈것 4번(환승 3번). 환승마다 30초 여유.
- 환승 횟수마다 가장 빠른 경로를 구하고, 환승이 많은데 더 늦은 것은 뺀다. 2.5km 안이면 걷기만 하는 경로도 후보.
- 대전 시내만. 보행로 데이터 범위 밖 정류장(세종·계룡 등 410곳)은 환승 걷기가 없다.

## 데이터 다시 만들기

원본은 git에 올리지 않는다 (`data/bus/raw/`, `data/osm/raw/`).

1. 버스 노선·정류장: `powershell -ExecutionPolicy Bypass -File tools\fetch_bus_network.ps1` (인증키 필요)
2. 버스 실제 주행 경로: 공공데이터포털 [대전광역시_시내버스 노선별 경로 좌표](https://www.data.go.kr/data/15178240/fileData.do) CSV 를 `data/bus/raw/route_paths.csv` 로 저장 (CP949)
3. OpenStreetMap: Overpass API 로 대전 범위(36.18~36.50, 127.24~127.56)의 보행 가능 도로(`highway=footway|pedestrian|path|steps|residential|…`)를 조각내 받아 `data/osm/raw/walk_*.json`, 지하철역(`station=subway`)을 `data/osm/raw/stations.json` 으로 저장
4. `python tools/bus_network_to_json.py data/bus/raw --version YYYY-MM-DD > app/src/main/assets/bus_network.json`
5. `python tools/build_directions_data.py --version YYYY-MM-DD` (→ `app/src/main/assets/directions.json`)

`build_directions_data.py` 가 확인하는 것: 지하철역 좌표가 같은 이름 버스 정류장("○○역")과 300m 안인지.
알려진 한계: 경로 파일의 선과 맞추지 못한 정류장 약 1,600곳은 정류장 사이를 직선으로 그린다. 경로 좌표가 없는 노선 15개도 직선.

## 출처

- 보행로·지하철역 위치: © OpenStreetMap 기여자 (ODbL). 앱 길찾기 화면과 설정에 표기
- 버스 노선·정류장·경로: 대전광역시 (공공데이터포털)
- 지하철 시간표: 대전교통공사

공식 지하철역 좌표(국가철도공단 「전국도시철도역사정보표준데이터」)를 받으면 OSM 좌표 대신 쓸 수 있다.
