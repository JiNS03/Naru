# 데이터 출처와 라이선스

앱에 들어 있는 데이터 파일(`app/src/main/assets/`)의 출처와 이용 조건이다. 코드의 라이선스와는 따로 적용된다.

| 파일 | 내용 | 출처 | 이용 조건 |
| --- | --- | --- | --- |
| `subway_line1.json` | 대전 도시철도 1호선 시간표 | 대전교통공사 | 공공데이터포털 해당 데이터의 이용허락범위 |
| `holidays.json` | 공휴일 목록 | 공개된 공휴일 정보 | — |
| `bus_network.json` | 버스 노선·정류장·경유 순서·운행 시간 요약 | 대전광역시 버스정보시스템 (공공데이터포털 15157896, 15157895) | 공공데이터포털 해당 데이터의 이용허락범위 |
| `bus_vehicles.json` | 저상버스·캐릭터 버스 차량번호 목록 | 대전광역시 차량등록정보 조회 (공공데이터포털 15157898) | 이용허락범위 제한 없음 |
| `directions.json` | 길찾기용 데이터: 지하철역 좌표, 환승 보행 시간, 버스 경로 좌표, 노선별 소요 시간 | 아래 참고 | 아래 참고 |

## `directions.json`

이 파일은 여러 출처를 합친 것이다.

- **지하철역 좌표와 환승 보행 시간**: [OpenStreetMap](https://www.openstreetmap.org/copyright) 데이터에서 계산했다.
  © OpenStreetMap 기여자. 이 부분은 **[Open Database License (ODbL) 1.0](https://opendatacommons.org/licenses/odbl/1-0/)** 을 따른다.
  ODbL에 따라, 이 부분을 고치거나 다시 배포하면 같은 ODbL로 공개해야 하고 출처를 밝혀야 한다.
  만드는 방법은 [길찾기 문서](directions.md)와 `tools/build_directions_data.py` 에 있다.
- **버스 경로 좌표**: 대전광역시 시내버스 노선별 경로 좌표 (공공데이터포털 15178240)
- **지하철 역간 소요 시간**: 위 1호선 시간표(`subway_line1.json`)에서 계산
- **버스 노선별 소요 시간**: 대전광역시 버스정보시스템 데이터에서 계산

앱은 길찾기 화면과 설정 탭에 "© OpenStreetMap 기여자"를 표시한다.
