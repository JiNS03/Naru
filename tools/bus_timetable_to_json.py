"""대전 시내버스 회차별 시간표(xlsx)를 앱 내장 JSON 으로 바꾼다.

    python tools/bus_timetable_to_json.py 버스시간표.xlsx --network app/src/main/assets/bus_network.json \
        --version 2026-12-04 > app/src/main/assets/bus_timetable.json

입력: 대전광역시 시내버스 운행시간표 (시트 '시간표'). 노선·요일마다 한 블록:
  0행  노선명(예: 급행1번) | … | 노선유형(도시/외곽/급행) | … | 기점 | ~ | 회차지 | … | 요일(평일/토요일/휴일/휴,토/ALL)
       25열 평균 간격(하루 비율)
  1행  21·22열: 기점·회차지 첫차      3행  21·22열: 기점·회차지 막차
  2행  운행사 | 회사(☎ 번호) | 차량 메모(예: 저상 9대 순환) | … | 평균간격
  4행  구분 | 1 | | 2 | …        (회차 번호, 두 칸씩. 그 뒤 열은 통계)
  5행    | 기점쪽 | 회차쪽 | 기점쪽 | …
  6행~ 차량 순번('1', '1 협진') | 기점 출발 | 회차 출발 | …   시각은 하루 비율(0.25 = 06:00)
       '가수원5:25' 같은 글자 칸(첫차가 중간 정류장에서 출발)도 그 시각으로 넣는다.
  끝행 시행일 | | 2026.04.25
표준 라이브러리만 쓴다 (xlsx = XML 묶음).

출력: {"version", "source", "routes": {노선ID: {"name", "category"(급행/도시형/외곽), "operator", "origin", "turn",
        "note"(차량 메모), "effective"(시행일), "days": {"weekday"|"saturday"|"holiday":
        {"first", "last", "interval", "turnFirst", "turnLast", "origin": [하루 분…], "turn": [하루 분…]}}}},
       "unmatched": [노선명…]}
  하루 분은 자정을 넘으면 24*60 이상. 기점·회차 출발을 각각 오름차순으로, 같은 시간표의 공식 첫차~막차 안만 담는다
  (자정 넘어 차고지로 들어가는 시각은 뺀다).
노선 이름이 같은 노선이 여럿이면(예: 1번 마을·첨단) 기점·회차지 이름으로 고른다. 못 맞춘 노선(앱 노선 목록에 없는 노선)은
unmatched 에 남긴다.
"""
import argparse
import json
import re
import sys
import zipfile
import xml.etree.ElementTree as ET

NS = {"m": "http://schemas.openxmlformats.org/spreadsheetml/2006/main",
      "r": "http://schemas.openxmlformats.org/officeDocument/2006/relationships"}
DAY_KEYS = {
    "평일": ["weekday"], "토요일": ["saturday"], "휴일": ["holiday"],
    "휴,토": ["saturday", "holiday"], "휴.토": ["saturday", "holiday"], "토,휴": ["saturday", "holiday"],
    "ALL": ["weekday", "saturday", "holiday"],
}


def _col(ref):
    n = 0
    for ch in re.match(r"[A-Z]+", ref).group(0):
        n = n * 26 + ord(ch) - 64
    return n - 1


def read_sheet(path, name="시간표"):
    z = zipfile.ZipFile(path)
    shared = []
    if "xl/sharedStrings.xml" in z.namelist():
        for si in ET.fromstring(z.read("xl/sharedStrings.xml")).findall("m:si", NS):
            shared.append("".join(t.text or "" for t in si.iter("{%s}t" % NS["m"])))
    wb = ET.fromstring(z.read("xl/workbook.xml"))
    rels = {r.get("Id"): r.get("Target") for r in ET.fromstring(z.read("xl/_rels/workbook.xml.rels"))}
    part = None
    for s in wb.find("m:sheets", NS):
        if s.get("name") == name:
            t = rels[s.get("{%s}id" % NS["r"])]
            part = t if t.startswith("xl/") else "xl/" + t.lstrip("/")
    if part is None:
        raise SystemExit(f"'{name}' 시트가 없어요")
    rows = []
    for row in ET.fromstring(z.read(part)).iter("{%s}row" % NS["m"]):
        cells = {}
        for c in row.findall("m:c", NS):
            v = c.find("m:v", NS)
            if c.get("t") == "s" and v is not None:
                val = shared[int(v.text)]
            elif c.get("t") == "inlineStr":
                val = "".join(x.text or "" for x in c.iter("{%s}t" % NS["m"]))
            else:
                val = v.text if v is not None else ""
            cells[_col(c.get("r"))] = (val or "").strip()
        rows.append([cells.get(i, "") for i in range(max(cells) + 1)] if cells else [])
    return rows


def to_minute(cell):
    """하루 비율 숫자(0.25 = 06:00) 또는 '가수원5:25' 처럼 시각이 적힌 글자를 하루 분으로. 아니면 None.
    글자 칸은 첫차가 중간 정류장에서 출발하는 경우인데, 공식 첫차 시각도 이 값이라 그대로 넣는다."""
    c = (cell or "").strip()
    m = re.search(r"(\d{1,2}):(\d{2})", c)
    if m and not re.fullmatch(r"\d*\.\d+|\d+", c):
        h, mi = int(m.group(1)), int(m.group(2))
        return h * 60 + mi if h < 30 and mi < 60 else None
    if not re.fullmatch(r"\d*\.\d+|\d+", c):
        return None
    f = float(c)
    if f <= 0 or f >= 1.5:
        return None
    return round(f * 24 * 60)


def to_interval(cell):
    """평균 간격 칸: 하루 비율(0.00556) 또는 분(8). 분으로."""
    c = (cell or "").strip()
    if not re.fullmatch(r"\d*\.\d+|\d+", c):
        return None
    f = float(c)
    m = round(f * 24 * 60) if f < 1 else round(f)
    return m if 1 <= m <= 180 else None


def _cell(rows, i, c):
    return rows[i][c] if 0 <= i < len(rows) and c < len(rows[i]) else ""


def is_header(r):
    return bool(r) and bool(re.search(r"번$", r[0])) and len(r) >= 20 and r[19] != ""


def parse(rows):
    blocks = []
    starts = [i for i, r in enumerate(rows) if is_header(r)]
    for bi, start in enumerate(starts):
        end = starts[bi + 1] if bi + 1 < len(starts) else len(rows)
        h = rows[start]
        info = rows[start + 2] if start + 2 < end else []
        operator = re.sub(r"\s+", " ", info[2]).strip() if len(info) > 2 else ""
        # '구분' 행과 그 아래 방향 이름 행
        gi = next((i for i in range(start, min(end, start + 8)) if rows[i] and rows[i][0] == "구분"), None)
        if gi is None:
            continue
        sides = rows[gi + 1] if gi + 1 < end else []
        # 회차 칸: '구분' 행의 회차 번호(1, 2, …)가 있는 마지막 열 + 1 까지. 그 뒤는 통계(편도전체, 왕복횟수).
        trip_cols = [c for c, v in enumerate(rows[gi]) if c > 0 and re.fullmatch(r"\d+", v or "")]
        last_col = (max(trip_cols) + 1) if trip_cols else 0
        origin, turn = [], []
        for r in rows[gi + 2:end]:
            if not r or not re.match(r"\d+", r[0] or ""):
                continue  # 차량 순번 행만 ('1', '1 협진'). 시행일·메모 행 제외
            for c in range(1, min(len(r), last_col + 1)):
                m = to_minute(r[c])
                if m is None:
                    continue
                # 홀수 열은 기점 쪽, 짝수 열은 회차 쪽 (구분 행이 두 칸씩)
                (origin if c % 2 == 1 else turn).append(m)
        # 머리 영역 요약: 21열 기점, 22열 회차 / 1행 아래 첫차, 3행 아래 막차 / 0행 25열 평균 간격
        summary = {
            "first": to_minute(_cell(rows, start + 1, 21)), "turnFirst": to_minute(_cell(rows, start + 1, 22)),
            "last": to_minute(_cell(rows, start + 3, 21)), "turnLast": to_minute(_cell(rows, start + 3, 22)),
            "interval": to_interval(_cell(rows, start, 25)) or to_interval(_cell(rows, start + 2, 15)),
        }
        note = re.sub(r"\s+", " ", _cell(rows, start + 2, 5)).strip()
        effective = _cell(rows, end - 1, 2) if _cell(rows, end - 1, 0) == "시행일" else ""
        days = DAY_KEYS.get(h[19].replace(" ", ""), [])
        blocks.append({
            "name": h[0], "class": h[5], "origin": h[7], "turn": h[11], "days": days,
            "operator": operator, "note": note, "effective": effective.rstrip("."),
            "originSide": sides[1] if len(sides) > 1 else "",
            "origin_times": sorted(set(origin)), "turn_times": sorted(set(turn)), "summary": summary,
        })
    return blocks


def _norm(s):
    return re.sub(r"[\s()·.,]|차고지|종점|기점지|기점|공영", "", s or "")


def match_route(name, origin, turn, routes):
    """시간표 노선명 → bus_network 노선ID 목록. 같은 이름 후보가 여럿이면 기점·회차지 이름이 맞는 것.
    기점·회차지까지 똑같은 노선이 여럿이면(같은 번호의 다른 ID) 모두에 적용한다."""
    n = name.removesuffix("번").strip()
    m = re.fullmatch(r"(급행|첨단|마을)?\s*([A-Za-z]?\d+(?:-\d+)?)", n)
    if not m:
        return []
    kind, no = m.group(1), m.group(2)
    cands = [r for r in routes if r["no"] == no and (kind is None or r.get("type") == kind)]
    if kind is None:
        # 숫자만 있으면 급행·첨단이 아닌 노선을 먼저
        plain = [r for r in cands if r.get("type") not in ("급행", "첨단")]
        cands = plain or cands
    if len(cands) == 1:
        return [cands[0]["id"]]
    o, t = _norm(origin), _norm(turn)

    def score(r):
        s = 0
        for a, b in ((o, _norm(r.get("start"))), (t, _norm(r.get("turn")))):
            if a and b and (a in b or b in a):
                s += 1
        return s

    best = sorted(cands, key=score, reverse=True)
    if not best:
        return []
    top = score(best[0])
    tied = [r for r in best if score(r) == top]
    if top > 0 and len(tied) == 1:
        return [tied[0]["id"]]
    # 점수가 같아도 기점·회차지가 모두 똑같은 노선들이면 같은 노선의 다른 ID 로 본다
    if len({(_norm(r.get("start")), _norm(r.get("turn"))) for r in tied}) == 1:
        return [r["id"] for r in tied]
    return []


def clip(times, first, last):
    """새벽(03시 전)은 전날 운행의 연장(+24시간)으로 보고, 같은 시간표의 공식 첫차~막차 밖
    (자정 넘어 차고지로 들어가는 시각 등)은 뺀다. 첫차·막차가 없으면 그대로."""
    adj = sorted({t + 24 * 60 if t < 3 * 60 else t for t in times})
    if first is None or last is None:
        return adj
    if last < 3 * 60:
        last += 24 * 60
    return [t for t in adj if first <= t <= last]


def with_official(times, first, last):
    """공식 첫차·막차(머리 요약)는 시간표에 꼭 넣는다. 첫차가 중간 정류장 출발이거나 막차가 메모 칸에 있으면 목록에 빠져 있다."""
    out = set(times)
    if first is not None:
        out.add(first)
    if last is not None:
        out.add(last + 24 * 60 if last < 3 * 60 else last)
    return sorted(out)


def clock(minute):
    return "%02d:%02d" % (minute // 60 % 24, minute % 60)


CATEGORY = {"급행": "급행", "도시": "도시형", "도시형": "도시형", "외곽": "외곽", "BRT": "BRT"}


def _median_gap(times):
    gaps = sorted(b - a for a, b in zip(times, times[1:]) if b > a)
    return gaps[len(gaps) // 2] if gaps else 0


def build(xlsx, network, version):
    blocks = parse(read_sheet(xlsx))
    routes = json.load(open(network, encoding="utf-8"))["routes"]
    out, unmatched = {}, []
    for b in blocks:
        ids = match_route(b["name"], b["origin"], b["turn"], routes)
        if not ids:
            if b["name"] not in unmatched:
                unmatched.append(b["name"])
            continue
        sm = b["summary"]
        o = with_official(clip(b["origin_times"], sm["first"], sm["last"]), sm["first"], sm["last"])
        t = with_official(clip(b["turn_times"], sm["turnFirst"], sm["turnLast"]), sm["turnFirst"], sm["turnLast"])
        if not o:
            continue
        day = {
            "first": clock(o[0]), "last": clock(o[-1]),
            "interval": sm["interval"] or _median_gap(o),
            # 공식 첫차·막차만 있고 회차별 시각을 못 읽은 시간표(순환형 등)는 빈 목록. 앱은 간격으로 계산한다.
            "origin": o if b["origin_times"] else [],
            "turn": t if b["turn_times"] else [],
        }
        if t:
            day["turnFirst"], day["turnLast"] = clock(t[0]), clock(t[-1])
        for rid in ids:
            e = out.setdefault(rid, {"name": b["name"], "category": CATEGORY.get(b["class"]),
                                     "operator": b["operator"], "origin": b["origin"], "turn": b["turn"],
                                     "note": b["note"] or None, "effective": b["effective"] or None, "days": {}})
            if b["note"] and not e["note"]:
                e["note"] = b["note"]
            for d in b["days"]:
                e["days"][d] = day
    for rid in list(out):
        if not out[rid]["days"]:
            del out[rid]
    print(f"블록 {len(blocks)}개, 노선 {len(out)}개 맞춤, 못 맞춘 노선 {len(unmatched)}개: {', '.join(unmatched)}", file=sys.stderr)
    return {"version": version, "source": "대전광역시 시내버스 운행시간표", "routes": out, "unmatched": unmatched}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("xlsx")
    ap.add_argument("--network", required=True)
    ap.add_argument("--version", required=True)
    a = ap.parse_args()
    data = build(a.xlsx, a.network, a.version)
    sys.stdout.reconfigure(encoding="utf-8")
    json.dump(data, sys.stdout, ensure_ascii=False, separators=(",", ":"))


if __name__ == "__main__":
    main()
