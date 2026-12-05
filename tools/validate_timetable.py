#!/usr/bin/env python3
"""앱에 넣을 지하철 시간표 JSON(app/src/main/assets/subway_line1.json)을 검사한다.

오류(종료 코드 1):
- 22개 역 × 3개 요일 종류 × 2개 방향이 모두 있는지 (종착역의 그 방향은 출발이 없어야 정상)
- 각 목록이 운행일 기준(03:00 전은 다음 날)으로 오름차순이고 중복이 없는지
- 시각 형식이 HH:MM 인지
경고(종료 코드 0, 표준 오류로 출력):
- 첫차가 04:30~07:00, 막차가 22:00~01:30 범위 밖
- 인접 역 사이에서 앞 역 열차가 다음 역에 10분 안에 나타나지 않음 (중간 종착·출발 열차일 수 있음)

사용법:
    python3 tools/validate_timetable.py app/src/main/assets/subway_line1.json
"""
import json
import re
import sys

DAY_TYPES = ["weekday", "saturday", "holiday"]
DIRECTIONS = ["BANSEOK", "PANAM"]
TIME_RE = re.compile(r"^([01]\d|2[0-3]):[0-5]\d$")
SERVICE_DAY_START = 3 * 60
MAX_HOP_MIN = 10


def minute(t: str) -> int:
    h, m = map(int, t.split(":"))
    v = h * 60 + m
    return v + 24 * 60 if v < SERVICE_DAY_START else v


def validate(data: dict):
    errors, warnings = [], []
    stations = data.get("stations", [])
    tables = data.get("timetables", {})
    if len(stations) != 22:
        errors.append(f"역 수가 22개가 아님: {len(stations)}")
    if data.get("isSample"):
        warnings.append("isSample 이 true 다 (예시 시간표)")
    # 방향별 종착역: 반석 방향은 반석, 판암 방향은 판암
    terminus = {"BANSEOK": stations[0], "PANAM": stations[-1]} if stations else {}

    for station in stations:
        for day in DAY_TYPES:
            for d in DIRECTIONS:
                times = tables.get(station, {}).get(day, {}).get(d)
                where = f"{station} {day} {d}"
                if station == terminus.get(d):
                    if times:
                        errors.append(f"{where}: 종착역인데 출발 시각이 있음")
                    continue
                if not times:
                    errors.append(f"{where}: 시각이 없음")
                    continue
                bad = [t for t in times if not TIME_RE.match(t)]
                if bad:
                    errors.append(f"{where}: 형식이 잘못된 시각 {bad[:3]}")
                    continue
                mins = [minute(t) for t in times]
                for a, b, ta, tb in zip(mins, mins[1:], times, times[1:]):
                    if b <= a:
                        errors.append(f"{where}: 순서가 어긋남 {ta} → {tb}")
                        break
                if not 4 * 60 + 30 <= mins[0] <= 7 * 60:
                    warnings.append(f"{where}: 첫차 {times[0]} 가 04:30~07:00 밖")
                if not 22 * 60 <= mins[-1] <= 25 * 60 + 30:
                    warnings.append(f"{where}: 막차 {times[-1]} 가 22:00~01:30 밖")

    # 인접 역 연속성: 방향 순서대로 앞 역 열차가 다음 역에 MAX_HOP_MIN 안에 나타나는지
    for d in DIRECTIONS:
        order = stations if d == "PANAM" else list(reversed(stations))
        for day in DAY_TYPES:
            for a, b in zip(order, order[1:]):
                ta = tables.get(a, {}).get(day, {}).get(d) or []
                tb = tables.get(b, {}).get(day, {}).get(d) or []
                if not ta or not tb:
                    continue
                mb = [minute(t) for t in tb]
                lost = [t for t in ta if not any(0 < x - minute(t) <= MAX_HOP_MIN for x in mb)]
                if lost:
                    warnings.append(f"{day} {d} {a}→{b}: 다음 역에서 이어지지 않는 열차 {len(lost)}개 {lost[:3]}")
    return errors, warnings


def main() -> int:
    sys.stdout.reconfigure(encoding="utf-8")
    sys.stderr.reconfigure(encoding="utf-8")
    if len(sys.argv) != 2:
        print(__doc__, file=sys.stderr)
        return 2
    with open(sys.argv[1], encoding="utf-8") as f:
        data = json.load(f)
    errors, warnings = validate(data)
    for w in warnings:
        print(f"경고: {w}", file=sys.stderr)
    for e in errors:
        print(f"오류: {e}", file=sys.stderr)
    print(f"버전 {data.get('version')}: 오류 {len(errors)}개, 경고 {len(warnings)}개")
    return 1 if errors else 0


if __name__ == "__main__":
    raise SystemExit(main())
