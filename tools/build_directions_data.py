#!/usr/bin/env python3
"""앱 안 길찾기용 데이터(app/src/main/assets/directions.json)를 만든다. 표준 라이브러리만 쓴다.

입력 (원본은 git에 올리지 않는다. 받는 방법은 docs/directions.md)
  data/bus/raw/getRouteInfoAll-*.xml        노선 목록 (RUN_TM 평균 운행시간)
  data/bus/raw/getStaionByRouteAll-*.xml    노선별 경유 정류장 (TOTAL_DIST 누적거리)
  data/bus/raw/route_paths.csv              대전광역시_시내버스 노선별 경로 좌표 (공공데이터포털 15178240, CP949)
  data/osm/raw/walk_*.json                  OpenStreetMap 보행 가능 도로 (Overpass, ODbL)
  data/osm/raw/stations.json                OpenStreetMap 대전 1호선 역 위치
  app/src/main/assets/bus_network.json      앱 내장 정류장·노선 (정류장 번호 순서의 기준)
  app/src/main/assets/subway_line1.json     지하철 시간표 (역 사이 소요 시간 계산)

출력
{
  "version", "attribution",
  "stations": [{"name", "lat", "lng"}],                       # 시간표 역 순서(반석→판암)
  "subwayRunSec": {"PANAM": [...], "BANSEOK": [...]},         # 반석 기준 누적 초. BANSEOK 는 판암 기준
  "routeTimes": {"노선ID": [정류장마다 기점 기준 누적 초]},     # bus_network.routeStops 순서와 같음
  "transfers": [[a, b, 초], ...],                             # 노드 a↔b 걸어서. 노드: 정류장 i (bus_network.stops 순서), 역은 정류장 수 + 역 순서
  "paths": {"노선ID": {"pts": [위도, 경도, 위도, 경도, ...], "stopAt": [정류장마다 pts 점 번호, 못 맞추면 -1]}}
}

사용법:
    python3 tools/build_directions_data.py --version 2026-12-08   # app/src/main/assets/directions.json 에 저장
"""
import argparse
import csv
import glob
import heapq
import io
import json
import math
import os
import re
import statistics
import sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
WALK_MPS = 1.2            # 걷는 속도 (m/s, 분속 72m)
TRANSFER_MAX_M = 400      # 환승으로 걸어갈 최대 실제 거리
TRANSFER_MAX_PER_NODE = 14
SNAP_MAX_M = 120          # 정류장을 보행로에 붙일 때 허용 거리
PATH_MATCH_MAX_M = 150    # 정류장을 버스 경로 선에 맞출 때 허용 거리
SIMPLIFY_M = 6.0          # 경로 선 간추리기 허용 오차
ROUTE_TYPES = {"급행", "간선", "지선", "외곽", "마을", "첨단"}


def haversine(lat1, lng1, lat2, lng2):
    r = 6371000.0
    p = math.radians
    a = math.sin(p(lat2 - lat1) / 2) ** 2 + math.cos(p(lat1)) * math.cos(p(lat2)) * math.sin(p(lng2 - lng1) / 2) ** 2
    return 2 * r * math.asin(math.sqrt(min(1.0, a)))


def xml_items(path):
    xml = open(path, encoding="utf-8").read()
    for block in re.findall(r"<itemList>(.*?)</itemList>", xml, re.S):
        yield {k: (v.strip() or None) for k, v in re.findall(r"<([A-Za-z_]+)>(.*?)</\1>", block, re.S)}


def to_int(v):
    try:
        return int(float(v))
    except (TypeError, ValueError):
        return None


# ---------------------------------------------------------------- 지하철

def subway_stations(net_stops, timetable):
    """OSM 역 좌표를 시간표 역 이름에 맞추고, 같은 이름 버스 정류장과 거리로 검증한다."""
    osm = json.load(open(os.path.join(ROOT, "data/osm/raw/stations.json"), encoding="utf-8"))
    by_name = {}
    for e in osm["elements"]:
        t = e.get("tags", {})
        if t.get("station") == "subway" or t.get("subway") == "yes":
            by_name.setdefault(t.get("name", "").removesuffix("역"), (e["lat"], e["lon"]))
    out = []
    for name in timetable["stations"]:
        key = name.removesuffix("역")
        if key not in by_name:
            raise ValueError(f"OSM 에 {name} 역이 없음")
        lat, lng = by_name[key]
        near = [haversine(lat, lng, s["lat"], s["lng"]) for s in net_stops
                if key in s["name"] and "역" in s["name"] and s["lat"] is not None]
        if not near or min(near) > 300:
            raise ValueError(f"{name} 역 좌표가 같은 이름 정류장과 300m 넘게 떨어짐 ({min(near) if near else '정류장 없음'})")
        out.append({"name": name, "lat": round(lat, 6), "lng": round(lng, 6)})
    return out


def subway_run_seconds(timetable):
    """시간표에서 이웃한 역 사이 소요 시간(분)의 중앙값을 구해 누적 초로 만든다."""
    names = timetable["stations"]

    def minute(t):
        h, m = map(int, t.split(":"))
        v = h * 60 + m
        return v + 1440 if v < 180 else v

    def deps(station, direction):
        return [minute(t) for t in timetable["timetables"].get(station, {}).get("weekday", {}).get(direction, [])]

    def pair_minutes(a, b, direction):
        """a 에서 출발한 열차가 b 를 출발하기까지 걸린 분의 중앙값. b 가 그 방향 종착역이면 None."""
        ta, tb = deps(a, direction), deps(b, direction)
        if not ta or not tb:
            return None
        diffs = []
        for t in ta:
            nxt = next((x for x in tb if x > t), None)
            if nxt is not None and nxt - t <= 6:
                diffs.append(nxt - t)
        return statistics.median(diffs) if diffs else None

    other = {"PANAM": "BANSEOK", "BANSEOK": "PANAM"}
    out = {}
    for direction, order in (("PANAM", names), ("BANSEOK", list(reversed(names)))):
        cum = [0]
        for a, b in zip(order, order[1:]):
            # 종착역 직전 구간은 그 방향 출발 시각이 없어 반대 방향 같은 구간 값을 쓴다.
            step = pair_minutes(a, b, direction) or pair_minutes(b, a, other[direction]) or 2
            cum.append(cum[-1] + int(step * 60))
        out[direction] = cum
    return out


# ---------------------------------------------------------------- 버스 소요 시간

def bus_route_times(net):
    """노선별로 정류장마다 기점 기준 누적 초. 평균 운행시간(RUN_TM, 분)을 누적거리(TOTAL_DIST) 비율로 나눈다."""
    run_tm = {}
    for f in glob.glob(os.path.join(ROOT, "data/bus/raw/getRouteInfoAll-*.xml")):
        for it in xml_items(f):
            if it.get("ROUTE_CD"):
                run_tm[it["ROUTE_CD"]] = to_int(it.get("RUN_TM"))
    dist = {}  # (노선, 순번) → 누적거리
    for f in glob.glob(os.path.join(ROOT, "data/bus/raw/getStaionByRouteAll-*.xml")):
        for it in xml_items(f):
            rid, seq = it.get("ROUTE_CD"), to_int(it.get("BUSSTOP_SEQ"))
            if rid and seq is not None:
                dist[(rid, seq)] = to_int(it.get("TOTAL_DIST"))
    stop_pos = {s["node"]: (s["lat"], s["lng"]) for s in net["stops"]}
    out = {}
    for rid, nodes in net["routeStops"].items():
        seqs = sorted(k[1] for k in dist if k[0] == rid)
        d = [dist.get((rid, s)) for s in seqs][: len(nodes)]
        # 누적거리가 없거나 줄어들면 좌표 직선거리로 메운다.
        if len(d) != len(nodes) or any(x is None for x in d) or any(b < a for a, b in zip(d, d[1:])):
            d = [0]
            for a, b in zip(nodes, nodes[1:]):
                d.append(d[-1] + haversine(*stop_pos[a], *stop_pos[b]) * 1.25)
        total = max(d[-1] - d[0], 1)
        minutes = run_tm.get(rid)
        # 평균 운행시간이 없으면 시속 18km 로 본다.
        total_sec = minutes * 60 if minutes and minutes > 0 else total / (18000 / 3600)
        out[rid] = [int(round((x - d[0]) / total * total_sec)) for x in d]
    return out


# ---------------------------------------------------------------- 보행로 환승

def load_walk_graph():
    coords, adj = {}, {}
    for f in sorted(glob.glob(os.path.join(ROOT, "data/osm/raw/walk_*.json"))):
        data = json.load(open(f, encoding="utf-8"))
        for e in data["elements"]:
            if e["type"] == "node":
                coords[e["id"]] = (e["lat"], e["lon"])
        for e in data["elements"]:
            if e["type"] == "way":
                ns = [n for n in e.get("nodes", []) if n in coords]
                for a, b in zip(ns, ns[1:]):
                    w = haversine(*coords[a], *coords[b])
                    adj.setdefault(a, {})[b] = w
                    adj.setdefault(b, {})[a] = w
    coords = {k: v for k, v in coords.items() if k in adj}
    return coords, adj


class Grid:
    """가까운 보행로 점 찾기용 격자 (약 110m 칸)."""

    def __init__(self, coords, cell=0.001):
        self.cell, self.cells, self.coords = cell, {}, coords
        for nid, (lat, lng) in coords.items():
            self.cells.setdefault((int(lat / cell), int(lng / cell)), []).append(nid)

    def nearest(self, lat, lng, max_m):
        cx, cy = int(lat / self.cell), int(lng / self.cell)
        best = (None, max_m)
        for dx in (-1, 0, 1):
            for dy in (-1, 0, 1):
                for nid in self.cells.get((cx + dx, cy + dy), ()):
                    d = haversine(lat, lng, *self.coords[nid])
                    if d < best[1]:
                        best = (nid, d)
        return best


def walk_transfers(points, coords, adj):
    """points: [(lat, lng)] 노드 순서. 실제 보행로 최단거리 TRANSFER_MAX_M 이내 쌍을 [a, b, 초] 로."""
    grid = Grid(coords)
    snapped = [grid.nearest(lat, lng, SNAP_MAX_M) for lat, lng in points]
    at_node = {}
    for i, (nid, _) in enumerate(snapped):
        if nid is not None:
            at_node.setdefault(nid, []).append(i)
    pairs = {}
    for i, (src, snap_d) in enumerate(snapped):
        if src is None:
            continue
        found = []
        dist = {src: 0.0}
        heap = [(0.0, src)]
        while heap:
            d, u = heapq.heappop(heap)
            if d > dist.get(u, 1e18):
                continue
            for j in at_node.get(u, ()):
                if j != i:
                    total = snap_d + d + snapped[j][1]
                    if total <= TRANSFER_MAX_M:
                        found.append((total, j))
            for v, w in adj.get(u, {}).items():
                nd = d + w
                if nd + snap_d <= TRANSFER_MAX_M and nd < dist.get(v, 1e18):
                    dist[v] = nd
                    heapq.heappush(heap, (nd, v))
        for total, j in sorted(found)[:TRANSFER_MAX_PER_NODE]:
            key = (min(i, j), max(i, j))
            sec = int(math.ceil(total / WALK_MPS))
            if key not in pairs or sec < pairs[key]:
                pairs[key] = sec
    unsnapped = sum(1 for nid, _ in snapped if nid is None)
    return [[a, b, s] for (a, b), s in sorted(pairs.items())], unsnapped


# ---------------------------------------------------------------- 버스 실제 경로 선

def parse_linestring(s):
    inner = s[s.index("(") + 1: s.rindex(")")]
    out = []
    for p in inner.split(","):
        lng, lat = map(float, p.split())
        out.append((lat, lng))
    return out


def simplify(points, tol_m):
    """Douglas-Peucker. 위경도를 미터 평면으로 근사한다."""
    if len(points) < 3:
        return list(range(len(points)))
    lat0 = math.radians(points[0][0])
    xy = [(p[1] * 111320 * math.cos(lat0), p[0] * 110540) for p in points]
    keep = [False] * len(points)
    keep[0] = keep[-1] = True
    stack = [(0, len(points) - 1)]
    while stack:
        a, b = stack.pop()
        ax, ay = xy[a]
        bx, by = xy[b]
        dx, dy = bx - ax, by - ay
        norm = math.hypot(dx, dy) or 1e-9
        best, idx = -1.0, None
        for i in range(a + 1, b):
            px, py = xy[i]
            d = abs(dy * (px - ax) - dx * (py - ay)) / norm
            if d > best:
                best, idx = d, i
        if idx is not None and best > tol_m:
            keep[idx] = True
            stack += [(a, idx), (idx, b)]
    return [i for i, k in enumerate(keep) if k]


def parse_path_name(name):
    """'급행1번(낭월차고지~비래동)' → ('1', '급행'), '1번(마을,충대농대종점~청벽산공원)' → ('1', '마을')"""
    m = re.match(r"\s*(급행|첨단|마을|외곽|지선|간선)?\s*([^(번]+)", name)
    prefix, no = m.group(1), m.group(2).strip()
    inside = re.search(r"\((.*)\)", name)
    parts = inside.group(1).split(",") if inside else []
    tag = prefix or (parts[0].strip() if parts and parts[0].strip() in ROUTE_TYPES else None)
    return no, tag


def match_route(path_name, candidates):
    """'1번(마을,충대농대종점~청벽산공원)' 같은 이름으로 같은 번호 노선 중 하나를 고른다."""
    if len(candidates) == 1:
        return candidates[0]
    inside = re.search(r"\((.*)\)", path_name)
    parts = inside.group(1).split(",") if inside else []
    tag = parse_path_name(path_name)[1]
    ends = parts[-1] if parts else ""
    start = ends.split("~")[0].strip() if "~" in ends else ""

    def score(r):
        s = 0
        if tag and r.get("type") == tag:
            s += 2
        if not tag and r.get("type") not in ("급행", "마을", "첨단"):
            s += 1
        if start and r.get("start") and (start in r["start"] or r["start"] in start):
            s += 2
        return s

    return max(candidates, key=score)


def route_paths(net):
    path_csv = os.path.join(ROOT, "data/bus/raw/route_paths.csv")
    rows = list(csv.reader(io.StringIO(open(path_csv, encoding="cp949").read())))[1:]
    links = {}
    for name, pid, seq, _link, geom in rows:
        links.setdefault((name, pid), []).append((int(seq), geom))
    by_no = {}
    for r in net["routes"]:
        by_no.setdefault(r["no"], []).append(r)
    stop_pos = {s["node"]: (s["lat"], s["lng"]) for s in net["stops"]}
    out, unmatched_names = {}, []
    for (name, _pid), segs in links.items():
        no, tag = parse_path_name(name)
        cands = [r for r in by_no.get(no, []) if r["id"] not in out]
        # 급행·첨단처럼 종류가 이름 앞에 붙은 노선은 같은 종류 노선만 후보로 본다.
        if tag in ("급행", "첨단"):
            cands = [r for r in cands if r.get("type") == tag]
        if not cands:
            unmatched_names.append(name)
            continue
        route = match_route(name, cands)
        pts = []
        for _, geom in sorted(segs):
            line = parse_linestring(geom)
            if pts and line and haversine(*pts[-1], *line[0]) < 1:
                line = line[1:]
            pts.extend(line)
        # 정류장은 간추리기 전의 촘촘한 선에서 맞춘다. 앞에서부터 차례로 찾아 같은 길을 되돌아오는 노선도 맞춘다.
        # 경로 파일의 선이 정류장 순서와 반대 방향인 노선이 있어(예: 301번) 두 방향을 다 해 보고 더 많이 맞는 쪽을 쓴다.
        def match(line):
            # 가장 가까운 점이 아니라 "앞에서부터 처음 가까워지는 지점"을 고른다.
            # 기점=종점인 순환 노선에서 첫 정류장이 선의 맨 끝에 붙어 뒤 정류장을 모두 놓치는 것을 막는다.
            at, cursor = [], 0
            for node in net["routeStops"].get(route["id"], []):
                lat, lng = stop_pos[node]
                found = -1
                i = cursor
                while i < len(line):
                    if haversine(lat, lng, *line[i]) <= PATH_MATCH_MAX_M:
                        # 거리 안에 들어온 뒤 가장 가까워질 때까지 따라간다.
                        while i + 1 < len(line) and haversine(lat, lng, *line[i + 1]) <= haversine(lat, lng, *line[i]):
                            i += 1
                        found = i
                        break
                    i += 1
                at.append(found)
                if found >= 0:
                    cursor = found
            return at

        forward = match(pts)
        backward = match(pts[::-1])
        if sum(i >= 0 for i in backward) > sum(i >= 0 for i in forward):
            pts = pts[::-1]
            dense_at = backward
        else:
            dense_at = forward
        # 정류장에 맞춘 점은 간추릴 때 지우지 않는다.
        keep = sorted(set(simplify(pts, SIMPLIFY_M)) | {i for i in dense_at if i >= 0})
        index_of = {d: k for k, d in enumerate(keep)}
        spts = [pts[i] for i in keep]
        stop_at = [index_of[i] if i >= 0 else -1 for i in dense_at]
        flat = [round(c, 5) for p in spts for c in p]
        out[route["id"]] = {"pts": flat, "stopAt": stop_at}
    return out, unmatched_names


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    sys.stderr.reconfigure(encoding="utf-8")
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--version", required=True)
    ap.add_argument("--out", default=os.path.join(ROOT, "app/src/main/assets/directions.json"))
    args = ap.parse_args()
    net = json.load(open(os.path.join(ROOT, "app/src/main/assets/bus_network.json"), encoding="utf-8"))
    tt = json.load(open(os.path.join(ROOT, "app/src/main/assets/subway_line1.json"), encoding="utf-8"))

    stations = subway_stations(net["stops"], tt)
    run = subway_run_seconds(tt)
    times = bus_route_times(net)
    coords, adj = load_walk_graph()
    points = [(s["lat"], s["lng"]) for s in net["stops"]] + [(s["lat"], s["lng"]) for s in stations]
    transfers, unsnapped = walk_transfers(points, coords, adj)
    paths, unmatched = route_paths(net)

    log = sys.stderr
    print(f"역 {len(stations)}개, 노선 소요시간 {len(times)}개, 보행로 점 {len(coords)}개", file=log)
    print(f"환승 {len(transfers)}쌍 (보행로에 못 붙인 정류장·역 {unsnapped}개)", file=log)
    no_path = [r["no"] for r in net["routes"] if r["id"] not in paths]
    print(f"실제 경로 선 {len(paths)}개 노선, 없음 {len(no_path)}개: {', '.join(no_path)}", file=log)
    if unmatched:
        print(f"경로 파일에만 있는 노선 {len(unmatched)}개: {', '.join(unmatched[:8])}", file=log)
    missing = sum(1 for p in paths.values() for x in p["stopAt"] if x < 0)
    print(f"경로 선에 못 맞춘 정류장 {missing}곳 (직선으로 이음)", file=log)

    data = {
        "version": args.version,
        "attribution": "보행로·역 위치 © OpenStreetMap 기여자 (ODbL), 버스 경로 대전광역시",
        "stations": stations,
        "subwayRunSec": run,
        "routeTimes": times,
        "transfers": transfers,
        "paths": paths,
    }
    # 실패하면 기존 파일을 망가뜨리지 않도록 다 만든 뒤에 한 번에 쓴다.
    text = json.dumps(data, ensure_ascii=False, separators=(",", ":"))
    with open(args.out, "w", encoding="utf-8", newline="") as f:
        f.write(text)
    print(f"{args.out} 저장 ({len(text) // 1024}KB)", file=log)


if __name__ == "__main__":
    main()
