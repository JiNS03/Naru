import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(__file__))
import bus_vehicles_to_json as conv  # noqa: E402


def page(*rows):
    items = "".join(
        f"<itemList><BUS_TYPE>{t}</BUS_TYPE><CAR_REG_NO>{p}</CAR_REG_NO><CHARACTER>{c}</CHARACTER>"
        f"<COMP_CD>1</COMP_CD><ROUTE_CD>{r}</ROUTE_CD></itemList>"
        for p, t, c, r in rows
    )
    return f"<ServiceResult><msgHeader><headerCd>0</headerCd></msgHeader><msgBody>{items}</msgBody></ServiceResult>"


class BusVehiclesTest(unittest.TestCase):
    def build(self, *pages):
        with tempfile.TemporaryDirectory() as d:
            for i, xml in enumerate(pages, 1):
                open(os.path.join(d, f"getBusRegInfoAll-{i:03d}.xml"), "w", encoding="utf-8").write(xml)
            return conv.build(d, "2026-12-14")

    def test_같은_차량은_노선이_여러개여도_한_대(self):
        r = self.build(
            page(("대전75자1001", "2", "1", "30300001"), ("대전75자1001", "2", "1", "30300002")),
            page(("대전75자1002", "1", "1", "30300001")),
        )
        self.assertEqual(r["total"], 2)
        self.assertEqual(r["lowFloor"], ["대전75자1001"])
        self.assertEqual(r["character"], [])

    def test_종류가_노선마다_다르면_표시하지_않는다(self):
        r = self.build(page(("대전75자2001", "2", "1", "A"), ("대전75자2001", "1", "1", "B")))
        self.assertEqual(r["lowFloor"], [])

    def test_캐릭터_버스(self):
        r = self.build(page(("대전75자3001", "1", "2", "A")))
        self.assertEqual(r["character"], ["대전75자3001"])

    def test_인증키가_남은_파일은_거부(self):
        with self.assertRaises(SystemExit):
            self.build("<x>serviceKey=abc</x>")


if __name__ == "__main__":
    unittest.main()
