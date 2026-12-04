#!/usr/bin/env python3
"""개발용 '예시' 시간표 CSV를 만든다. 실제 시간표가 아니다.

양 끝역 첫차 05:30, 막차 23:30 출발, 역 사이 2분, 배차는
출퇴근 시간 6분 / 낮 8분 / 저녁 이후 10분으로 가정한다.
"""
import csv
import sys

from timetable_to_json import STATIONS

HOP = 2  # 역 사이 이동 시간(분), 가정값


def headway(minute_of_day: int, day_type: str) -> int:
    h = minute_of_day // 60
    if day_type == "weekday" and (7 <= h < 9 or 18 <= h < 20):
        return 6
    if h >= 21:
        return 10
    return 8 if day_type == "weekday" else 10


def departures(day_type: str):
    t, end = 5 * 60 + 30, 23 * 60 + 30
    while t <= end:
        yield t
        t += headway(t, day_type)


def fmt(m: int) -> str:
    m %= 24 * 60
    return f"{m // 60:02d}:{m % 60:02d}"


def main() -> None:
    w = csv.writer(sys.stdout)
    w.writerow(["station", "direction", "day_type", "time"])
    n = len(STATIONS)
    for day_type in ("weekday", "saturday", "holiday"):
        for start in departures(day_type):
            for i, st in enumerate(STATIONS):
                # 판암 방향: 반석(0번)에서 출발
                w.writerow([st, "PANAM", day_type, fmt(start + i * HOP)])
                # 반석 방향: 판암(마지막)에서 출발
                w.writerow([st, "BANSEOK", day_type, fmt(start + (n - 1 - i) * HOP)])


if __name__ == "__main__":
    main()
