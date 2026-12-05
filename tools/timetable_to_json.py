#!/usr/bin/env python3
"""대전 1호선 시간표 CSV를 앱용 JSON(app/src/main/assets/subway_line1.json)으로 변환한다.

CSV 형식 (헤더 포함, UTF-8):
    station,direction,day_type,time
    시청,BANSEOK,weekday,05:38
    시청,BANSEOK,weekday,05:46
    ...

- direction: BANSEOK(반석 방향) 또는 PANAM(판암 방향)
- day_type: weekday(평일), saturday(토요일), holiday(일요일·공휴일)
- time: HH:MM. 자정 넘어 운행하는 열차는 00:04처럼 그대로 적으면 된다.

사용법:
    python3 tools/timetable_to_json.py 시간표.csv --version 2026-12 > app/src/main/assets/subway_line1.json
"""
import argparse
import csv
import json
import re
import sys

STATIONS = [
    "반석", "지족", "노은", "월드컵경기장", "현충원", "구암", "유성온천", "갑천",
    "월평", "갈마", "정부청사", "시청", "탄방", "용문", "오룡", "서대전네거리",
    "중구청", "중앙로", "대전역", "대동", "신흥", "판암",
]
DIRECTIONS = {"BANSEOK", "PANAM"}
DAY_TYPES = {"weekday", "saturday", "holiday"}
TIME_RE = re.compile(r"^([01]\d|2[0-3]):[0-5]\d$")
SERVICE_DAY_START = 3 * 60  # 03:00 이전 시각은 전날 운행으로 본다


def sort_key(t: str) -> int:
    h, m = map(int, t.split(":"))
    minutes = h * 60 + m
    return minutes + 24 * 60 if minutes < SERVICE_DAY_START else minutes


def convert(rows, version: str, is_sample: bool) -> dict:
    tables: dict = {}
    for i, row in enumerate(rows, start=2):
        station = row["station"].strip()
        direction = row["direction"].strip().upper()
        day_type = row["day_type"].strip().lower()
        time = row["time"].strip()
        if station not in STATIONS:
            raise ValueError(f"{i}행: 모르는 역 이름 '{station}'")
        if direction not in DIRECTIONS:
            raise ValueError(f"{i}행: 방향은 BANSEOK 또는 PANAM 이어야 함 ('{direction}')")
        if day_type not in DAY_TYPES:
            raise ValueError(f"{i}행: day_type 은 weekday/saturday/holiday 중 하나 ('{day_type}')")
        if not TIME_RE.match(time):
            raise ValueError(f"{i}행: 시각 형식은 HH:MM ('{time}')")
        tables.setdefault(station, {}).setdefault(day_type, {}).setdefault(direction, []).append(time)

    for days in tables.values():
        for dirs in days.values():
            for d, times in dirs.items():
                dirs[d] = sorted(set(times), key=sort_key)

    return {
        "version": version,
        "isSample": is_sample,
        "stations": STATIONS,
        "timetables": tables,
    }


def main() -> None:
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("csv_path")
    p.add_argument("--version", required=True, help="시간표 버전 표시 (예: 2026-12)")
    p.add_argument("--sample", action="store_true", help="예시 데이터로 표시")
    args = p.parse_args()
    with open(args.csv_path, encoding="utf-8-sig", newline="") as f:
        data = convert(csv.DictReader(f), args.version, args.sample)
    json.dump(data, sys.stdout, ensure_ascii=False, separators=(",", ":"))


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    main()
