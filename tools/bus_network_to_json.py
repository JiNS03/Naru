#!/usr/bin/env python3
"""대전 버스 노선·정류장 원본 XML을 앱 내장용 JSON(app/src/main/assets/bus_network.json)으로 바꾼다.

입력: tools/fetch_bus_network.ps1 이 받은 data/bus/raw/
  - getRouteInfoAll-*.xml       노선 목록 (노선ID, 번호, 종류, 기점·반환점·종점, 배차, 첫차·막차)
  - getStaionByRouteAll-*.xml   노선별 경유 정류장 (순번, 정류소ID 7자리, 표지판 번호 5자리, 이름, 좌표)

출력 형태:
{
  "version": "2026-12-06",
  "routes": [{"id", "no", "type", "start", "turn", "end", "turnIndex", "interval", "first", "last",
              "schedule": {"weekday"|"saturday"|"holiday": {"first", "last", "interval", "turnFirst"?, "turnLast"?}}}],
  "stops":  [{"node", "ars", "name", "lat", "lng", "routes": [노선ID...]}],   # 이름순
  "routeStops": {"노선ID": ["정류소ID(7자리)", ...]}                           # 경유 순서
}
- turnIndex: routeStops 안에서 반환 정류장의 위치. 그 앞은 기점→반환점, 뒤는 반환점→종점 방향.
- 좌표는 기기 안에서 가까운 정류장을 계산하는 데만 쓴다 (T07).

표준 라이브러리만 쓴다.

사용법:
    python3 tools/bus_network_to_json.py data/bus/raw --version 2026-12-06 > app/src/main/assets/bus_network.json
"""
import argparse
import glob
import json
import os
import re
import sys

ROUTE_TYPE = {1: "급행", 2: "간선", 3: "지선", 4: "외곽", 5: "마을", 6: "첨단"}


def items(xml: str):
    header = re.search(r"<headerCd>\s*(\d+)\s*</headerCd>", xml)
    if not header or header.group(1) not in ("0", "4"):
        raise ValueError("정상 응답이 아님 (headerCd)")
    for block in re.findall(r"<itemList>(.*?)</itemList>", xml, re.S):
        yield {k: _clean(v) for k, v in re.findall(r"<([A-Za-z_]+)>(.*?)</\1>", block, re.S)}


def _clean(v: str):
    v = (v.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", '"')
          .replace("&#39;", "'").replace("&amp;", "&")).strip()
    return v or None


def _int(v):
    try:
        return int(v)
    except (TypeError, ValueError):
        return None


def _hhmm(v):
    """'0600' → '06:00'. 형식이 다르면 None."""
    if v and re.fullmatch(r"\d{4}", v):
        return f"{v[:2]}:{v[2:]}"
    return None


def _day(it, suffix):
    """요일 하나의 기점 첫차·막차·배차 간격(+ 있으면 회차지 첫차·막차). 기점 값이 하나라도 없으면 None."""
    first, last = _hhmm(it.get("ORIGIN_START" + suffix)), _hhmm(it.get("ORIGIN_END" + suffix))
    interval = _int(it.get("ALLO_INTERVAL" + suffix))
    if not first or not last or not interval or interval <= 0:
        return None
    day = {"first": first, "last": last, "interval": interval}
    # 회차지(반환점) 출발 첫차·막차. 공식 값이라 시간표 화면에서 그대로 보여 준다.
    tf, tl = _hhmm(it.get("TURN_START" + suffix)), _hhmm(it.get("TURN_END" + suffix))
    if tf and tl:
        day["turnFirst"], day["turnLast"] = tf, tl
    return day


def _coord(v, lo, hi):
    try:
        f = float(v)
    except (TypeError, ValueError):
        return None
    return round(f, 6) if lo <= f <= hi else None


def build(raw_dir: str, version: str) -> dict:
    route_files = sorted(glob.glob(os.path.join(raw_dir, "getRouteInfoAll*.xml")))
    stop_files = sorted(glob.glob(os.path.join(raw_dir, "getStaionByRouteAll*.xml")))
    if not route_files or not stop_files:
        raise ValueError(f"{raw_dir} 에 getRouteInfoAll*.xml 과 getStaionByRouteAll*.xml 이 모두 있어야 함")

    routes = {}
    for f in route_files:
        for it in items(open(f, encoding="utf-8").read()):
            rid = it.get("ROUTE_CD")
            if not rid:
                continue
            routes[rid] = {
                "id": rid,
                "no": it.get("ROUTE_NO") or rid,
                "type": ROUTE_TYPE.get(_int(it.get("ROUTE_TP"))),
                "startNode": it.get("START_NODE_ID"),
                "turnNode": it.get("TURN_NODE_ID"),
                "endNode": it.get("END_NODE_ID"),
                "interval": _int(it.get("ALLO_INTERVAL")),
                "first": _hhmm(it.get("ORIGIN_START")),
                "last": _hhmm(it.get("ORIGIN_END")),
                # 기점 출발 시간표 요약. 명세: ALLO_INTERVAL(평일)·_SAT(휴일)·_SUN(공휴일) 배차, ORIGIN_START/END(평일)·_SAT(토)·_SUN(일)
                "schedule": {k: v for k, v in {
                    "weekday": _day(it, ""),
                    "saturday": _day(it, "_SAT"),
                    "holiday": _day(it, "_SUN"),
                }.items() if v},
            }

    seqs = {}  # 노선ID → [(순번, 정류소ID)]
    stops = {}  # 정류소ID → 정보
    for f in stop_files:
        for it in items(open(f, encoding="utf-8").read()):
            rid, node = it.get("ROUTE_CD"), it.get("BUS_NODE_ID")
            seq = _int(it.get("BUSSTOP_SEQ"))
            if not rid or not node or seq is None:
                continue
            seqs.setdefault(rid, []).append((seq, node))
            s = stops.setdefault(node, {
                "node": node,
                "ars": it.get("BUS_STOP_ID"),
                "name": it.get("BUSSTOP_NM") or node,
                "lat": _coord(it.get("GPS_LATI"), 33.0, 39.0),
                "lng": _coord(it.get("GPS_LONG"), 124.0, 132.0),
                "routes": set(),
            })
            s["routes"].add(rid)

    # 노선 목록(getRouteInfoAll)에 없는 노선은 번호·종류를 몰라 화면에 보여 줄 수 없어 뺀다 (폐선 등).
    dropped = sorted(set(seqs) - set(routes))
    route_stops = {rid: [node for _, node in sorted(pairs)] for rid, pairs in seqs.items() if rid in routes}
    for st in stops.values():
        st["routes"] = {r for r in st["routes"] if r in routes}

    name_of = {n: s["name"] for n, s in stops.items()}
    out_routes = []
    for rid in sorted(routes, key=lambda r: _route_sort_key(routes[r]["no"])):
        r = routes[rid]
        seq = route_stops.get(rid, [])
        turn = seq.index(r["turnNode"]) if r["turnNode"] in seq else None
        out_routes.append({
            "id": rid,
            "no": r["no"],
            "type": r["type"],
            "start": name_of.get(r["startNode"]),
            "turn": name_of.get(r["turnNode"]),
            "end": name_of.get(r["endNode"]),
            "turnIndex": turn,
            "interval": r["interval"],
            "first": r["first"],
            "last": r["last"],
            "schedule": r["schedule"],
        })

    out_stops = []
    for s in sorted(stops.values(), key=lambda s: (s["name"], s["ars"] or "", s["node"])):
        out_stops.append({**s, "routes": sorted(s["routes"], key=lambda r: _route_sort_key(routes.get(r, {}).get("no", r)))})

    if dropped:
        print(f"노선 목록에 없어 뺀 노선 {len(dropped)}개: {', '.join(dropped[:10])}{' …' if len(dropped) > 10 else ''}", file=sys.stderr)
    return {
        "version": version,
        "routes": out_routes,
        "stops": out_stops,
        "routeStops": {rid: route_stops[rid] for rid in sorted(route_stops)},
    }


def _route_sort_key(no: str):
    """'102' < '1001' < '급행1' 처럼 숫자는 숫자 크기로, 글자가 섞이면 뒤로."""
    m = re.match(r"(\d+)(.*)", no or "")
    return (0, int(m.group(1)), m.group(2)) if m else (1, 0, no or "")


def main() -> int:
    sys.stdout.reconfigure(encoding="utf-8")
    sys.stderr.reconfigure(encoding="utf-8")
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("raw_dir")
    p.add_argument("--version", required=True, help="데이터 기준일 (예: 2026-12-06)")
    args = p.parse_args()
    data = build(args.raw_dir, args.version)
    no_coord = sum(1 for s in data["stops"] if s["lat"] is None or s["lng"] is None)
    no_seq = sum(1 for r in data["routes"] if r["id"] not in data["routeStops"])
    print(f"노선 {len(data['routes'])}개, 정류장 {len(data['stops'])}개, 좌표 없는 정류장 {no_coord}개, "
          f"경유 정류장 없는 노선 {no_seq}개", file=sys.stderr)
    json.dump(data, sys.stdout, ensure_ascii=False, separators=(",", ":"))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
