"""Rebuild the offline road prototype using only Python's standard library."""
import base64
import csv
import json
import struct
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
OUT = HERE.parents[1] / "方块与王冠_山路走查.html"


def assemble():
    heights = bytearray()
    for h, kind, _ in struct.iter_unpack(">hBB", (HERE / "view0.dat").read_bytes()):
        heights.extend((h, kind))
    if len(heights) != 257 * 257 * 2:
        raise ValueError("Unexpected surface dimensions")
    with (HERE / "walk0-1.csv").open(encoding="utf-8", newline="") as src:
        route = [[float(a), int(b), int(c), int(d)] for a, b, c, d, *_ in csv.reader(src)]
    if len(route) < 2 or route[-1][0] < 2409:
        raise ValueError("Route does not cover the demo")
    shell = (HERE / "shell.html").read_bytes().decode("utf-8")
    for token, value in (
        ("__DATA__", json.dumps(base64.b64encode(heights).decode("ascii"))),
        ("__PATH__", json.dumps(route)),
        ("__SCENE__", (HERE / "scene.js").read_bytes().decode("utf-8").replace("\r\n", "\n")),
        ("__DEMO__", (HERE / "road.js").read_bytes().decode("utf-8").replace("\r\n", "\n")),
    ):
        if shell.count(token) != 1:
            raise ValueError("Missing or duplicate placeholder " + token)
        shell = shell.replace(token, value)
    return shell.encode("utf-8")


if __name__ == "__main__":
    if sys.argv[1:] not in ([], ["--check"]):
        raise SystemExit("Usage: python build.py [--check]")
    data = assemble()
    if "--check" in sys.argv:
        if OUT.read_bytes() != data:
            raise SystemExit("The generated page is out of date")
        print("Road prototype verified", len(data))
    else:
        OUT.write_bytes(data)
        print(OUT)
