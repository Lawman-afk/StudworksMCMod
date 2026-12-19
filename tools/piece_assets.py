"""The pieces' item models, item definitions, the cell's blockstate, the plastic texture and the English names.

Reads the moulds and colours from the Java catalogue (Moulds.java, Palette.java) so the two never disagree, and writes
into src/main/resources/assets/studworks. Run from the project folder: python tools/piece_assets.py
"""
import json
import math
import re
import struct
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
JAVA = ROOT / "src/main/java/dev/studworks/brick"
ASSETS = ROOT / "src/main/resources/assets/studworks"

MOULD = re.compile(r'new Mould\("([^"]+)", "([^"]+)", Kind\.(\w+), (\d+), (\d+), (\d+)')
COLOUR = re.compile(r'new Colour\("([^"]+)", (\d+), 0x([0-9A-Fa-f]{6})\)')

KIND_NAMES = {"BRICK": "Brick", "PLATE": "Plate", "TILE": "Tile"}


def moulds():
    text = (JAVA / "Moulds.java").read_text(encoding="utf-8")
    return [dict(part=m[0], key=m[1], kind=m[2], w=int(m[3]), d=int(m[4]), plates=int(m[5])) for m in MOULD.findall(text)]


def colours():
    text = (JAVA / "Palette.java").read_text(encoding="utf-8")
    return [dict(key=c[0], ldraw=int(c[1]), rgb=c[2]) for c in COLOUR.findall(text)]


def r(v):
    return round(v, 4)


def item_model(m):
    """The piece as JSON elements: the body, and each stud as an octagon (two boxes, one turned 45 degrees)."""
    w, d = m["w"], m["d"]
    pitch = min(16.0 / max(w, d), 6.0)              # one stud's pitch in model pixels
    h = m["plates"] * 0.4 * pitch                   # a plate is 8 LDU of a 20 LDU pitch
    stud_h = 0.2 * pitch if m["kind"] != "TILE" else 0
    x0, z0 = 8 - w * pitch / 2, 8 - d * pitch / 2
    y0 = max(0.0, (16 - (h + stud_h)) / 2) if max(w, d) > 2 else 0.0
    face = {"texture": "#plastic", "tintindex": 0}
    faces = {f: dict(face) for f in ("north", "south", "east", "west", "up", "down")}
    elements = [{"from": [r(x0), r(y0), r(z0)], "to": [r(x0 + w * pitch), r(y0 + h), r(z0 + d * pitch)], "faces": faces}]
    if stud_h > 0:
        rad = 0.3 * pitch                           # a stud is 12 LDU across
        side = rad * 2 * math.tan(math.pi / 8)      # an octagon's side from its inner radius
        for i in range(w):
            for j in range(d):
                cx, cz = x0 + (i + 0.5) * pitch, z0 + (j + 0.5) * pitch
                for turned in (False, True):
                    el = {"from": [r(cx - rad), r(y0 + h), r(cz - side / 2)], "to": [r(cx + rad), r(y0 + h + stud_h), r(cz + side / 2)],
                          "faces": {f: dict(face) for f in ("north", "south", "east", "west", "up")}}
                    el2 = {"from": [r(cx - side / 2), r(y0 + h), r(cz - rad)], "to": [r(cx + side / 2), r(y0 + h + stud_h), r(cz + rad)],
                           "faces": {f: dict(face) for f in ("north", "south", "east", "west", "up")}}
                    for e in (el, el2):
                        if turned:
                            e["rotation"] = {"origin": [r(cx), r(y0 + h), r(cz)], "axis": "y", "angle": 45}
                        elements.append(e)
    return {"parent": "minecraft:block/block", "textures": {"plastic": "studworks:block/plastic", "particle": "studworks:block/plastic"},
            "elements": elements}


def png(path, size, rgba):
    raw = b"".join(b"\x00" + bytes(rgba) * size for _ in range(size))
    def chunk(t, data):
        return struct.pack(">I", len(data)) + t + data + struct.pack(">I", zlib.crc32(t + data) & 0xFFFFFFFF)
    data = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0)) \
        + chunk(b"IDAT", zlib.compress(raw)) + chunk(b"IEND", b"")
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(data)


def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def main():
    ms, cs = moulds(), colours()
    for m in ms:
        write(ASSETS / "models/item" / (m["key"] + ".json"), item_model(m))
        write(ASSETS / "items" / (m["key"] + ".json"), {"model": {"type": "minecraft:model", "model": "studworks:item/" + m["key"],
                                                                   "tints": [{"type": "studworks:piece_colour"}]}})
    write(ASSETS / "blockstates/brick_cell.json", {"variants": {"": {"type": "studworks:brick_cell"}}})
    # Plain white plastic: the colour comes from the tint, the shading from the light.
    png(ASSETS / "textures/block/plastic.png", 16, (255, 255, 255, 255))
    lang = {
        "itemGroup.studworks": "Studworks",
        "item.studworks.piece": "%1$s %2$s",
        "block.studworks.brick_cell": "Bricks",
        "key.studworks.turn": "Turn piece",
        "key.category.studworks.studworks": "Studworks",
    }
    for c in cs:
        lang["colour.studworks." + c["key"]] = c["key"].replace("_", " ").title().replace("Grey", "Grey")
    for m in ms:
        lang["mould.studworks." + m["key"]] = "%dx%d %s" % (m["d"], m["w"], KIND_NAMES[m["kind"]])
        lang["item.studworks." + m["key"]] = "%dx%d %s" % (m["d"], m["w"], KIND_NAMES[m["kind"]])
    write(ASSETS / "lang/en_us.json", lang)
    print("%d moulds, %d colours" % (len(ms), len(cs)))


if __name__ == "__main__":
    main()
