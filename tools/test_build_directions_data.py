"""tools/build_directions_data.py 와 그 결과(app/src/main/assets/directions.json) 검사. 표준 라이브러리만 쓴다.

    python -I -m unittest discover -s tools -p "test_*.py"
"""
import importlib.util
import json
import os
import unittest

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.join(HERE, "..")
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")

_spec = importlib.util.spec_from_file_location("build_directions_data", os.path.join(HERE, "build_directions_data.py"))
bdd = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(bdd)


def load_asset(name):
    with open(os.path.join(ASSETS, name), encoding="utf-8") as f:
        return json.load(f)


class ParsePathNameTest(unittest.TestCase):
    def test_prefix_type(self):
        self.assertEqual(bdd.parse_path_name("급행1번(낭월차고지~비래동)"), ("1", "급행"))

    def test_type_inside_parentheses(self):
        self.assertEqual(bdd.parse_path_name("1번(마을,충대농대종점~청벽산공원)"), ("1", "마을"))

    def test_plain(self):
        self.assertEqual(bdd.parse_path_name("301번(유성복합터미널~대전역)"), ("301", None))


class SimplifyTest(unittest.TestCase):
    def test_keeps_endpoints_of_straight_line(self):
        pts = [(36.0 + i * 0.0001, 127.0) for i in range(20)]
        self.assertEqual(bdd.simplify(pts, 6.0), [0, 19])

    def test_keeps_corner(self):
        pts = [(36.0, 127.0), (36.0005, 127.0), (36.001, 127.0), (36.001, 127.0005), (36.001, 127.001)]
        kept = bdd.simplify(pts, 6.0)
        self.assertEqual(kept[0], 0)
        self.assertEqual(kept[-1], len(pts) - 1)
        self.assertIn(2, kept)

    def test_short(self):
        self.assertEqual(bdd.simplify([], 6.0), [])
        self.assertEqual(bdd.simplify([(36.0, 127.0)], 6.0), [0])
        self.assertEqual(bdd.simplify([(36.0, 127.0), (36.1, 127.0)], 6.0), [0, 1])


class SubwayRunSecondsTest(unittest.TestCase):
    def test_terminal_segment_uses_opposite_direction(self):
        # A-B-C. 판암 방향(A→C)은 C 출발이 없고, 반석 방향(C→A)은 A 출발이 없다.
        tt = {
            "stations": ["A", "B", "C"],
            "timetables": {
                "A": {"weekday": {"PANAM": ["08:00", "08:10"]}},
                "B": {"weekday": {"PANAM": ["08:02", "08:12"], "BANSEOK": ["09:03", "09:13"]}},
                "C": {"weekday": {"BANSEOK": ["09:00", "09:10"]}},
            },
        }
        run = bdd.subway_run_seconds(tt)
        # PANAM: A→B 2분, B→C 는 반대 방향 C→B 3분
        self.assertEqual(run["PANAM"], [0, 120, 300])
        # BANSEOK: C→B 3분, B→A 는 반대 방향 A→B 2분
        self.assertEqual(run["BANSEOK"], [0, 180, 300])

    def test_after_midnight(self):
        tt = {
            "stations": ["A", "B"],
            "timetables": {
                "A": {"weekday": {"PANAM": ["23:59"]}},
                "B": {"weekday": {"PANAM": ["00:01"], "BANSEOK": ["00:30"]}},
            },
        }
        self.assertEqual(bdd.subway_run_seconds(tt)["PANAM"], [0, 120])


class DirectionsAssetTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.d = load_asset("directions.json")
        cls.net = load_asset("bus_network.json")
        cls.tt = load_asset("subway_line1.json")

    def test_stations(self):
        self.assertEqual(len(self.d["stations"]), 22)
        self.assertEqual([s["name"] for s in self.d["stations"]], self.tt["stations"])

    def test_subway_run(self):
        for k in ("PANAM", "BANSEOK"):
            run = self.d["subwayRunSec"][k]
            self.assertEqual(len(run), 22)
            self.assertEqual(run[0], 0)
            self.assertTrue(all(b > a for a, b in zip(run, run[1:])), k)

    def test_transfer_nodes_in_range(self):
        n = len(self.net["stops"]) + len(self.d["stations"])
        self.assertTrue(self.d["transfers"])
        for a, b, s in self.d["transfers"]:
            self.assertTrue(0 <= a < n and 0 <= b < n and a != b, (a, b))
            self.assertGreater(s, 0)
            self.assertLessEqual(s, bdd.TRANSFER_MAX_M / bdd.WALK_MPS + 1)

    def test_route_times_match_route_stops(self):
        for rid, times in self.d["routeTimes"].items():
            self.assertEqual(len(times), len(self.net["routeStops"][rid]), rid)
            self.assertEqual(times[0], 0, rid)
            self.assertTrue(all(b >= a for a, b in zip(times, times[1:])), rid)

    def test_paths_stop_at_length(self):
        for rid, p in self.d["paths"].items():
            self.assertEqual(len(p["stopAt"]), len(self.net["routeStops"][rid]), rid)
            self.assertEqual(len(p["pts"]) % 2, 0, rid)
            npts = len(p["pts"]) // 2
            self.assertTrue(all(-1 <= x < npts for x in p["stopAt"]), rid)
            matched = [x for x in p["stopAt"] if x >= 0]
            self.assertEqual(matched, sorted(matched), f"{rid} 정류장 점 번호가 뒤로 감")


if __name__ == "__main__":
    unittest.main()
