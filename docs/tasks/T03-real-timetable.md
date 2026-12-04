# T03 실제 지하철 시간표 반영

## 목표
예시 시간표(`isSample: true`)를 대전교통공사 실제 시간표로 바꾸고, 잘못된 데이터가 들어오면 테스트가 잡게 한다.

## 선행 조건
- T01 완료
- **H5**: 사람이 정리한 `data/timetable.csv` (형식은 `tools/timetable_to_json.py` 상단 설명)
  - 이 파일이 없으면 작업하지 말고 "H5 필요"라고 보고하고 멈춘다.

## 할 일
1. `python3 tools/timetable_to_json.py data/timetable.csv --version <시간표 시행 연월> > app/src/main/assets/subway_line1.json`
   (`--sample` 플래그 없이 → `isSample: false`)
2. `tools/validate_timetable.py` 를 새로 만들어 JSON을 검사한다.
   - 22개 역 × 3개 요일 종류 × 2개 방향이 모두 있는지
   - 각 목록이 운행일 기준(03:00 전은 다음 날로 취급)으로 오름차순인지
   - 같은 열차가 인접 역 사이에서 시간이 거꾸로 가지 않는지 (방향별 역 순서 기준, 허용 오차 0분)
   - 첫차가 04:30~07:00, 막차가 22:00~01:30 범위인지 (벗어나면 경고)
3. 검사 스크립트를 T02의 CI에 추가한다 (T02가 아직이면 PR 설명에 추가 방법만 적는다).
4. `app/src/test` 에 실제 JSON을 읽어 "시청역 평일 반석 방향 첫차·막차"를 확인하는 테스트를 하나 추가한다. 기대값은 CSV에서 가져온다.
5. 앱의 "예시 시간표" 안내가 사라지는지 확인한다.

## 하지 말 것
- CSV에 없는 시각을 추정해서 채우는 것. 빠진 칸이 있으면 검사가 실패하게 두고 보고한다.

## 완료 기준
- [ ] `subway_line1.json` 의 `isSample` 이 `false`, `version` 이 시행 연월
- [ ] `python3 tools/validate_timetable.py app/src/main/assets/subway_line1.json` 통과
- [ ] 단위 테스트 통과
- [ ] PR에 시간표 출처(페이지 주소, 시행일) 기록
