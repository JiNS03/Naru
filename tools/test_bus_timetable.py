"""tools/bus_timetable_to_json.py 단위 테스트. 실행: python -m unittest tools/test_bus_timetable.py"""
import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(__file__))
import bus_timetable_to_json as conv  # noqa: E402


def day(h, m):
    """'HH:MM' → 엑셀 하루 비율 문자열"""
    return repr((h * 60 + m) / (24 * 60))


def block(name="608번", cls="도시", origin="서남부터미널", turn="은어송A", days="평일",
          first=(5, 35), turn_first=(5, 40), last=(22, 35), turn_last=(23, 0), interval=23, note="",
          trips=None):
    """시간표 시트의 노선 블록 하나 (실제 파일과 같은 칸 배치)."""
    def row(cells, width=26):
        r = [""] * width
        for c, v in cells.items():
            r[c] = v
        return r
    rows = [
        row({0: name, 5: cls, 7: origin, 10: "~", 11: turn, 19: days, 25: repr(interval / (24 * 60))}),
        row({21: day(*first), 22: day(*turn_first)}),
        row({0: "운행사", 2: "경익(☎ 581-1511) ", 5: note, 13: "평균간격"}),
        row({21: day(*last), 22: day(*turn_last)}),
        row({0: "구분", 1: "1", 3: "2", 5: "3"}),
        row({1: origin, 2: turn, 3: origin, 4: turn, 21: "편도전체", 22: "대당 왕복횟수"}),
    ]
    for i, cells in enumerate(trips or [], 1):
        rows.append(row({0: str(i), **cells}))
    rows.append(row({0: "시행일", 2: "2026.04.25."}))
    return rows


ROUTES = [
    {"id": "30300608", "no": "608", "type": "간선", "start": "서남부터미널", "turn": "은어송아파트"},
    {"id": "30300001", "no": "1", "type": "마을", "start": "충대농대종점", "turn": "청벽산공원"},
    {"id": "30300103", "no": "1", "type": "첨단", "start": "탑립동", "turn": "관평중학교"},
    {"id": "30300100", "no": "1", "type": "급행", "start": "원내차고지", "turn": "신안동"},
    {"id": "30300158", "no": "302", "type": "간선", "start": "윗사정삼거리", "turn": "신도안아파트"},
    {"id": "69690138", "no": "302", "type": None, "start": "윗사정삼거리", "turn": "신도안아파트"},
]


class ToMinuteTest(unittest.TestCase):
    def test_하루_비율과_글자_시각(self):
        self.assertEqual(conv.to_minute("0.25"), 360)
        self.assertEqual(conv.to_minute(day(5, 35)), 335)
        self.assertEqual(conv.to_minute("가수원5:25"), 325)
        self.assertEqual(conv.to_minute("한마을A\n5:45"), 345)

    def test_시각이_아니면_None(self):
        for c in ["", "왕복횟수", "막차 봉산동 기점지 미진입", "3.09", "167", "0"]:
            self.assertIsNone(conv.to_minute(c), c)

    def test_간격(self):
        self.assertEqual(conv.to_interval(repr(8 / 1440)), 8)
        self.assertEqual(conv.to_interval("8"), 8)
        self.assertIsNone(conv.to_interval("평균간격"))


class ParseTest(unittest.TestCase):
    def test_기점_회차를_나누고_통계_칸은_뺀다(self):
        rows = block(trips=[
            {1: day(5, 35), 2: day(6, 1), 3: day(6, 41), 4: day(7, 3), 21: "1.5", 22: "3.09"},
            {1: "가수원5:57", 2: day(6, 22), 3: day(23, 50)},
        ])
        b = conv.parse(rows)[0]
        self.assertEqual(b["origin_times"], [335, 357, 401, 1430])
        self.assertEqual(b["turn_times"], [361, 382, 423])
        self.assertEqual(b["summary"]["first"], 335)
        self.assertEqual(b["summary"]["interval"], 23)
        self.assertEqual(b["effective"], "2026.04.25")
        self.assertEqual(b["operator"], "경익(☎ 581-1511)")
        self.assertEqual(b["days"], ["weekday"])

    def test_협진_같은_순번_행도_읽는다(self):
        rows = block(trips=[{1: day(6, 0)}])
        rows[6][0] = "1 협진"
        self.assertEqual(conv.parse(rows)[0]["origin_times"], [360])

    def test_요일_묶음(self):
        self.assertEqual(conv.parse(block(days="휴,토"))[0]["days"], ["saturday", "holiday"])
        self.assertEqual(conv.parse(block(days="ALL"))[0]["days"], ["weekday", "saturday", "holiday"])


class ClipTest(unittest.TestCase):
    def test_자정_넘어_차고지로_들어가는_시각은_뺀다(self):
        # 막차 22:35, 00:09 는 입고
        self.assertEqual(conv.clip([335, 1355, 9], 335, 1355), [335, 1355])

    def test_자정_넘는_막차는_다음날로(self):
        self.assertEqual(conv.clip([1430, 10], 335, 10), [1430, 1450])

    def test_공식_첫차_막차는_꼭_넣는다(self):
        self.assertEqual(conv.with_official([361, 382], 345, 1360), [345, 361, 382, 1360])
        self.assertEqual(conv.with_official([1430], 335, 10), [335, 1430, 1450])


class MatchTest(unittest.TestCase):
    def test_번호가_하나면_그대로(self):
        self.assertEqual(conv.match_route("608번", "서남부터미널", "은어송A", ROUTES), ["30300608"])

    def test_급행_첨단은_종류로(self):
        self.assertEqual(conv.match_route("급행1번", "원내차고지", "신안동", ROUTES), ["30300100"])
        self.assertEqual(conv.match_route("첨단1번", "탑립동(관평중)", "탑립동(관평중)", ROUTES), ["30300103"])

    def test_같은_기점_회차지의_다른_ID는_모두(self):
        self.assertEqual(sorted(conv.match_route("302번", "오월드", "신도안", ROUTES)), ["30300158", "69690138"])

    def test_없는_노선은_빈_목록(self):
        self.assertEqual(conv.match_route("33번", "대전역", "구완동", ROUTES), [])


if __name__ == "__main__":
    unittest.main()
