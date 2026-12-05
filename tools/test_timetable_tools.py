"""djtc_xlsx_to_csv.py 와 validate_timetable.py 테스트. 표준 라이브러리만 쓴다.

실행: python -I -m unittest discover -s tools -p "test_*.py"
"""
import copy
import json
import os
import sys
import unittest

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
if HERE not in sys.path:
    sys.path.insert(0, HERE)

import djtc_xlsx_to_csv  # noqa: E402
import validate_timetable  # noqa: E402

XLSX = os.path.join(ROOT, "data", "열차운행시각표(2026.3.30.).xlsx")
ASSET = os.path.join(ROOT, "app", "src", "main", "assets", "subway_line1.json")


class DjtcXlsxToCsvTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.rows, cls.base_dates = djtc_xlsx_to_csv.convert(XLSX)

    def test_row_count_and_base_date(self):
        self.assertEqual(len(self.rows), 14111)
        self.assertEqual(self.base_dates, {"2026.03.30"})

    def test_saturday_equals_holiday(self):
        sat = sorted((s, d, t) for s, d, day, t in self.rows if day == "saturday")
        hol = sorted((s, d, t) for s, d, day, t in self.rows if day == "holiday")
        self.assertTrue(sat)
        self.assertEqual(sat, hol)

    def test_known_first_and_last_trains(self):
        def times(station, direction, day):
            return [t for s, d, dt, t in self.rows if (s, d, dt) == (station, direction, day)]

        siche = times("시청", "BANSEOK", "weekday")
        self.assertEqual((siche[0], siche[-1]), ("05:38", "23:59"))
        jung = times("중앙로", "PANAM", "weekday")
        self.assertEqual((jung[0], jung[-1]), ("05:44", "00:04"))
        # 종착역은 그 방향 출발이 없다
        self.assertEqual(times("반석", "BANSEOK", "weekday"), [])
        self.assertEqual(times("판암", "PANAM", "weekday"), [])
        # 엑셀의 '대전' 은 앱 이름 '대전역' 으로 바뀐다
        self.assertTrue(times("대전역", "PANAM", "weekday"))
        self.assertEqual(times("대전", "PANAM", "weekday"), [])

    def test_matches_committed_csv(self):
        import csv
        with open(os.path.join(ROOT, "data", "timetable.csv"), encoding="utf-8", newline="") as f:
            committed = [tuple(r) for r in csv.reader(f)][1:]
        self.assertEqual(committed, [tuple(r) for r in self.rows])


class ValidateTimetableTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        with open(ASSET, encoding="utf-8") as f:
            cls.data = json.load(f)

    def test_real_asset_has_no_errors(self):
        errors, _ = validate_timetable.validate(self.data)
        self.assertEqual(errors, [])

    def test_out_of_order_times_are_errors(self):
        data = copy.deepcopy(self.data)
        times = data["timetables"]["시청"]["weekday"]["BANSEOK"]
        times[1], times[2] = times[2], times[1]
        errors, _ = validate_timetable.validate(data)
        self.assertTrue(any("시청 weekday BANSEOK" in e and "순서" in e for e in errors), errors)

    def test_duplicate_time_is_error(self):
        data = copy.deepcopy(self.data)
        times = data["timetables"]["시청"]["weekday"]["PANAM"]
        times.insert(1, times[0])
        errors, _ = validate_timetable.validate(data)
        self.assertTrue(any("시청 weekday PANAM" in e for e in errors), errors)

    def test_missing_station_timetable_is_error(self):
        data = copy.deepcopy(self.data)
        del data["timetables"]["중앙로"]
        errors, _ = validate_timetable.validate(data)
        self.assertTrue(any(e.startswith("중앙로 ") and "시각이 없음" in e for e in errors), errors)

    def test_missing_station_in_list_is_error(self):
        data = copy.deepcopy(self.data)
        data["stations"].remove("중앙로")
        errors, _ = validate_timetable.validate(data)
        self.assertTrue(any("역 수" in e for e in errors), errors)

    def test_departure_at_terminus_is_error(self):
        data = copy.deepcopy(self.data)
        data["timetables"]["반석"]["weekday"]["BANSEOK"] = ["06:00"]
        errors, _ = validate_timetable.validate(data)
        self.assertTrue(any("종착역" in e for e in errors), errors)

    def test_bad_time_format_is_error(self):
        data = copy.deepcopy(self.data)
        data["timetables"]["시청"]["holiday"]["PANAM"][0] = "5:38"
        errors, _ = validate_timetable.validate(data)
        self.assertTrue(any("형식" in e for e in errors), errors)


if __name__ == "__main__":
    unittest.main()
