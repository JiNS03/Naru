#!/usr/bin/env python3
"""대전교통공사 '열차운행시각표' 엑셀(.xlsx)을 timetable_to_json.py 가 읽는 CSV로 바꾼다.

원본: https://www.djtc.kr → 역 정보 → 열차시각 → "전체 열차시각표 Excel Download"
      (예: /kor/resources/hwp/열차운행시각표(2026.3.30.).xlsx)

엑셀 형태 (2026.03.30. 기준):
- 시트 4개: 판암행_평일, 반석행_평일, 판암행_휴일, 반석행_휴일
- 시트마다 역별 블록. A열에 출발역 이름, B열에 시(0~23), C열부터 그 시의 분.
  0시 행은 자정을 넘긴 막차다.
- 종착역(판암행의 판암, 반석행의 반석)은 그 방향 출발이 없어서 블록이 없다.
- 토요일 시간표가 따로 없다. 공사 누리집 탭 이름이 "주말, 휴일"이라 토요일에는 휴일 시간표를 쓴다.

외부 라이브러리 없이 표준 라이브러리만 쓴다.

사용법:
    python3 tools/djtc_xlsx_to_csv.py 열차운행시각표.xlsx > data/timetable.csv
    python3 tools/timetable_to_json.py data/timetable.csv --version 2026-03-30 > app/src/main/assets/subway_line1.json
"""
import csv
import re
import sys
import xml.etree.ElementTree as ET
import zipfile

NS = {
    "m": "http://schemas.openxmlformats.org/spreadsheetml/2006/main",
    "r": "http://schemas.openxmlformats.org/officeDocument/2006/relationships",
}
# 엑셀의 역 이름 → 앱의 역 이름
STATION_ALIASES = {"대전": "대전역"}
DIRECTION_BY_SHEET = {"판암행": "PANAM", "반석행": "BANSEOK"}
# 엑셀 시트의 요일 구분 → 앱 day_type 목록
DAY_TYPES_BY_SHEET = {"평일": ["weekday"], "휴일": ["saturday", "holiday"]}


def _col_index(col: str) -> int:
    n = 0
    for ch in col:
        n = n * 26 + ord(ch) - 64
    return n


def read_sheets(path: str):
    """[(시트 이름, {행 번호: {열 문자: 값}})]"""
    z = zipfile.ZipFile(path)
    shared = []
    if "xl/sharedStrings.xml" in z.namelist():
        for si in ET.fromstring(z.read("xl/sharedStrings.xml")).findall("m:si", NS):
            shared.append("".join(t.text or "" for t in si.iter(f"{{{NS['m']}}}t")))
    workbook = ET.fromstring(z.read("xl/workbook.xml"))
    rels = ET.fromstring(z.read("xl/_rels/workbook.xml.rels"))
    targets = {r.get("Id"): r.get("Target") for r in rels}
    sheets = []
    for s in workbook.find("m:sheets", NS):
        target = targets[s.get(f"{{{NS['r']}}}id")].lstrip("/")
        if not target.startswith("xl/"):
            target = "xl/" + target
        rows: dict = {}
        for c in ET.fromstring(z.read(target)).iter(f"{{{NS['m']}}}c"):
            col, row = re.match(r"([A-Z]+)(\d+)", c.get("r")).groups()
            v = c.find("m:v", NS)
            if v is not None:
                val = shared[int(v.text)] if c.get("t") == "s" else v.text
            else:
                inline = c.find("m:is", NS)
                val = "".join(t.text or "" for t in inline.iter(f"{{{NS['m']}}}t")) if inline is not None else None
            if val not in (None, ""):
                rows.setdefault(int(row), {})[col] = val.strip()
        sheets.append((s.get("name"), rows))
    return sheets


def _int(value: str, where: str) -> int:
    try:
        f = float(value)
    except ValueError:
        raise ValueError(f"{where}: 숫자가 아님 ('{value}')") from None
    if f != int(f):
        raise ValueError(f"{where}: 정수가 아님 ('{value}')")
    return int(f)


def convert(path: str):
    """CSV 행 (station, direction, day_type, time) 목록과 시트별 기준일."""
    out = []
    base_dates = set()
    for name, rows in read_sheets(path):
        direction = next((d for k, d in DIRECTION_BY_SHEET.items() if k in name), None)
        day_types = next((t for k, t in DAY_TYPES_BY_SHEET.items() if k in name), None)
        if direction is None or day_types is None:
            raise ValueError(f"시트 이름을 해석할 수 없음: '{name}'")
        for r in rows.values():
            for v in r.values():
                m = re.search(r"기준일\s*:\s*([\d.]+)", v)
                if m:
                    base_dates.add(m.group(1).strip("."))
        station = None
        for rn in sorted(rows):
            row = rows[rn]
            if rn <= 3:
                continue
            if "A" in row:
                station = STATION_ALIASES.get(row["A"], row["A"])
                if row.get("B") != "시간":
                    raise ValueError(f"{name} {rn}행: 역 머리 행의 B열이 '시간'이 아님")
                continue
            if station is None or "B" not in row:
                continue
            hour = _int(row["B"], f"{name} {rn}행 B열")
            if not 0 <= hour <= 23:
                raise ValueError(f"{name} {rn}행: 시각 범위 밖 ({hour})")
            for col in sorted((c for c in row if _col_index(c) >= 3), key=_col_index):
                minute = _int(row[col], f"{name} {rn}행 {col}열")
                if not 0 <= minute <= 59:
                    raise ValueError(f"{name} {rn}행 {col}열: 분 범위 밖 ({minute})")
                for day_type in day_types:
                    out.append((station, direction, day_type, f"{hour:02d}:{minute:02d}"))
    return out, base_dates


def main() -> int:
    if len(sys.argv) != 2:
        print(__doc__, file=sys.stderr)
        return 2
    rows, base_dates = convert(sys.argv[1])
    if base_dates:
        print(f"기준일: {', '.join(sorted(base_dates))}", file=sys.stderr)
    w = csv.writer(sys.stdout, lineterminator="\n")
    w.writerow(["station", "direction", "day_type", "time"])
    w.writerows(rows)
    print(f"{len(rows)}행 변환", file=sys.stderr)
    return 0


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    sys.stderr.reconfigure(encoding="utf-8")
    raise SystemExit(main())
