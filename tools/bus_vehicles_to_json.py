"""대전 버스 차량 등록정보 원본(XML)을 앱 내장 JSON 으로 바꾼다.

    python tools/bus_vehicles_to_json.py data/bus/vehicles --version YYYY-MM-DD > app/src/main/assets/bus_vehicles.json

원본: tools/fetch_bus_vehicles.ps1 (공공데이터포털 15157898 getBusRegInfoAll)
  BUS_TYPE 버스종류 0 정보없음 1 일반 2 저상, CHARACTER 0 정보없음 1 일반 2 캐릭터
원본은 한 차량이 노선마다 한 줄씩 나온다(같은 차가 여러 노선에 등록). 차량번호로 묶는다.

출력: {"version", "source", "total", "lowFloor": [차량번호…], "character": [차량번호…]}
  저상·캐릭터 차량만 담는다. 목록에 없는 차는 '일반이거나 모름'이라 앱은 아무 표시도 하지 않는다.
  같은 차량이 노선에 따라 다른 종류로 나오면(원본 오류) 표시하지 않도록 뺀다.
"""
import argparse
import glob
import json
import os
import re
import sys


def items(xml: str):
    for block in re.findall(r"<itemList>(.*?)</itemList>", xml, re.S):
        out = {}
        for tag in ("CAR_REG_NO", "BUS_TYPE", "CHARACTER"):
            m = re.search(rf"<{tag}>(.*?)</{tag}>", block, re.S)
            out[tag] = m.group(1).strip() if m else ""
        yield out


def build(raw_dir: str, version: str) -> dict:
    files = sorted(glob.glob(os.path.join(raw_dir, "*.xml")))
    if not files:
        raise SystemExit(f"{raw_dir} 에 XML 이 없어요. 먼저 tools/fetch_bus_vehicles.ps1 을 실행하세요.")
    types: dict[str, set] = {}
    chars: dict[str, set] = {}
    for path in files:
        xml = open(path, encoding="utf-8", errors="replace").read()
        if "serviceKey=" in xml:
            raise SystemExit(f"{path} 에 인증키가 남아 있어요. 지우고 다시 받으세요.")
        for it in items(xml):
            plate = it["CAR_REG_NO"]
            if not plate:
                continue
            types.setdefault(plate, set()).add(it["BUS_TYPE"])
            chars.setdefault(plate, set()).add(it["CHARACTER"])
    conflicted = sorted(p for p, t in types.items() if len(t) > 1)
    if conflicted:
        print(f"버스 종류가 노선마다 다른 차량 {len(conflicted)}대는 뺐어요", file=sys.stderr)
    low = sorted(p for p, t in types.items() if t == {"2"})
    character = sorted(p for p, c in chars.items() if c == {"2"})
    print(f"차량 {len(types)}대, 저상 {len(low)}대, 캐릭터 {len(character)}대", file=sys.stderr)
    return {
        "version": version,
        "source": "대전광역시_차량등록정보 조회 (공공데이터포털 15157898)",
        "total": len(types),
        "lowFloor": low,
        "character": character,
    }


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("raw_dir")
    ap.add_argument("--version", required=True)
    args = ap.parse_args()
    data = build(args.raw_dir, args.version)
    sys.stdout.reconfigure(encoding="utf-8")
    json.dump(data, sys.stdout, ensure_ascii=False, separators=(",", ":"))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
