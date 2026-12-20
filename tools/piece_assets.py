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

MOULD = re.compile(r'new Mould\("([^"]+)", "([^"]+)", Kind\.(\w+), (\d+), (\d+), (\d+)(?:, Top\.(\w+), Body\.(\w+)(?:, (\d+))?)?')
COLOUR = re.compile(r'new Colour\("([^"]+)", (\d+), 0x([0-9A-Fa-f]{6})(?:, (true|false))?\)')

KIND_NAMES = {"BRICK": "Brick", "PLATE": "Plate", "TILE": "Tile"}


def moulds():
    text = (JAVA / "Moulds.java").read_text(encoding="utf-8")
    return [dict(part=m[0], key=m[1], kind=m[2], w=int(m[3]), d=int(m[4]), plates=int(m[5]),
                 top=m[6] or ("NONE" if m[2] == "TILE" else "GRID"), body=m[7] or "BOX",
                 side=int(m[8] or 0)) for m in MOULD.findall(text)]


def mould_name(m):
    """The mould's English name: "2x4 Plate", "1x2 Jumper Plate", "1x1 Round Brick"."""
    if m["key"] == "headlight_brick":
        return "1x1 Headlight Brick"
    if m["side"]:
        n = m["side"]
        return "%dx%d %s with %s" % (m["d"], m["w"], KIND_NAMES[m["kind"]], "Side Stud" if n == 1 else "%d Side Studs" % n)
    kind = KIND_NAMES[m["kind"]]
    if m["top"] == "CENTRE":
        kind = "Jumper " + kind
    if m["body"] == "ROUND":
        kind = "Round " + kind
    return "%dx%d %s" % (m["d"], m["w"], kind)


def colours():
    text = (JAVA / "Palette.java").read_text(encoding="utf-8")
    return [dict(key=c[0], ldraw=int(c[1]), rgb=c[2], trans=c[3] == "true") for c in COLOUR.findall(text)]


def r(v):
    return round(v, 4)


def octagon(cx, cz, rad, y0, y1, sides, face):
    """An upright octagon (inner radius rad) as four boxes: two crossed, and the same two turned 45 degrees."""
    side = rad * 2 * math.tan(math.pi / 8)
    out = []
    for turned in (False, True):
        for a, b in ((rad, side / 2), (side / 2, rad)):
            e = {"from": [r(cx - a), r(y0), r(cz - b)], "to": [r(cx + a), r(y1), r(cz + b)],
                 "faces": {f: dict(face) for f in sides}}
            if turned:
                e["rotation"] = {"origin": [r(cx), r(y0), r(cz)], "axis": "y", "angle": 45}
            out.append(e)
    return out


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
    inset = 4 * pitch / 20 if m["body"] == "HEADLIGHT" else 0     # a headlight brick's set-back front (LDU to px)
    if m["body"] == "HEADLIGHT":
        lip = 4 * pitch / 20
        elements = [{"from": [r(x0), r(y0), r(z0)], "to": [r(x0 + w * pitch), r(y0 + h), r(z0 + d * pitch - inset)], "faces": faces},
                    {"from": [r(x0), r(y0), r(z0 + d * pitch - inset)], "to": [r(x0 + w * pitch), r(y0 + lip), r(z0 + d * pitch)],
                     "faces": {f: dict(face) for f in ("north", "south", "east", "west", "up", "down")}}]
    elif m["body"] == "ROUND":
        # A round body: an octagon of four boxes, as the studs are.
        elements = octagon(8, 8, w * pitch / 2, y0, y0 + h, ("north", "south", "east", "west", "up", "down"), face)
    else:
        elements = [{"from": [r(x0), r(y0), r(z0)], "to": [r(x0 + w * pitch), r(y0 + h), r(z0 + d * pitch)], "faces": faces}]
    if stud_h > 0:
        rad = 0.3 * pitch                           # a stud is 12 LDU across
        side = rad * 2 * math.tan(math.pi / 8)      # an octagon's side from its inner radius
        spots = [(x0 + (i + 0.5) * pitch, z0 + (j + 0.5) * pitch) for i in range(w) for j in range(d)]
        if m["top"] == "CENTRE":
            spots = [(8.0, 8.0)]                    # a jumper: one stud in the middle
        for cx, cz in spots:
            if True:
                for turned in (False, True):
                    el = {"from": [r(cx - rad), r(y0 + h), r(cz - side / 2)], "to": [r(cx + rad), r(y0 + h + stud_h), r(cz + side / 2)],
                          "faces": {f: dict(face) for f in ("north", "south", "east", "west", "up")}}
                    el2 = {"from": [r(cx - side / 2), r(y0 + h), r(cz - rad)], "to": [r(cx + side / 2), r(y0 + h + stud_h), r(cz + rad)],
                           "faces": {f: dict(face) for f in ("north", "south", "east", "west", "up")}}
                    for e in (el, el2):
                        if turned:
                            e["rotation"] = {"origin": [r(cx), r(y0 + h), r(cz)], "axis": "y", "angle": 45}
                        elements.append(e)
    for i in range(m["side"]):
        # A side stud on the front (+z, south): an octagon of boxes standing out of the face, turned about z.
        cx, cy = x0 + (i + 0.5) * pitch, y0 + (m["plates"] * 8 - 10) * pitch / 20     # 10 LDU below the top
        rad = 0.3 * pitch
        sd = rad * 2 * math.tan(math.pi / 8)
        z1 = z0 + d * pitch - inset
        for turned in (False, True):
            for a, b in ((rad, sd / 2), (sd / 2, rad)):
                e = {"from": [r(cx - a), r(cy - b), r(z1)], "to": [r(cx + a), r(cy + b), r(z1 + 0.2 * pitch)],
                     "faces": {f: dict(face) for f in ("east", "west", "up", "down", "south")}}
                if turned:
                    e["rotation"] = {"origin": [r(cx), r(cy), r(z1)], "axis": "z", "angle": 45}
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
    write(ASSETS / "items/instruction_book.json", {"model": {"type": "minecraft:model", "model": "studworks:item/instruction_book"}})
    write(ASSETS / "models/item/instruction_book.json", {"parent": "minecraft:item/generated", "layer0": None} if False else
          {"parent": "minecraft:item/generated", "textures": {"layer0": "studworks:item/instruction_book"}})
    write(ASSETS / "blockstates/brick_cell.json", {"variants": {"": {"type": "studworks:brick_cell"}}})
    # Plain white plastic: the colour comes from the tint, the shading from the light.
    png(ASSETS / "textures/block/plastic.png", 16, (255, 255, 255, 255))
    # Transparent plastic: the same white, see-through (the tint gives the colour).
    png(ASSETS / "textures/block/plastic_trans.png", 16, (255, 255, 255, 150))
    lang = {
        "itemGroup.studworks": "Studworks",
        "item.studworks.piece": "%1$s %2$s",
        "block.studworks.brick_cell": "Bricks",
        "key.studworks.turn": "Turn piece",
        "key.studworks.anchor": "Choose anchor stud",
        "studworks.anchor.none": "Anchor: none (the piece's middle goes where you aim). V chooses one.",
        "studworks.anchor.hole": "Anchor %s of %s: this hole goes on the stud you aim at (marked yellow). V for the next.",
        "key.category.studworks.studworks": "Studworks",
        "key.studworks.next_step": "Next step",
        "key.studworks.previous_step": "Previous step",
        "item.studworks.instruction_book": "Instruction Book",
        "item.studworks.instruction_book.named": "Instruction Book: %s",
        "studworks.book.title": "Instruction Book",
        "studworks.book.choose": "Choose a set's building file (LDraw .ldr or .mpd, or a Studio .io):",
        "studworks.book.empty": "No building files yet. Put LDraw (.ldr, .mpd) or Studio (.io) files in the game folder's \"%s\" folder (Copy folder path gives its place), then open the book again.",
        "studworks.book.copy_folder": "Copy folder path",
        "studworks.book.copied": "Copied: %s",
        "studworks.book.no_folder": "The instructions folder couldn't be made.",
        "studworks.book.unreadable": "%s couldn't be read: %s",
        "studworks.book.imported": "Imported %s: %s steps, %s pieces. Right-click a block to place its base (R turns it).",
        "studworks.book.missing": "%s pieces are parts the mod doesn't have yet (shown as grey stand-ins; any piece you put there fills one): %s",
        "studworks.book.bad_file": "The server couldn't read the set from %s.",
        "studworks.book.too_big": "%s is too big a set for this server.",
        "studworks.book.place_base": "%s: right-click a block to place the base",
        "studworks.book.place_base_hint": "R turns the model. Sneak and right-click to choose another file.",
        "studworks.book.step": "%s: step %s of %s",
        "studworks.book.step_done": "Step done! Press ] for the next.",
        "studworks.book.finished": "Finished building %s!",
        "key.studworks.get_step": "Get the step's pieces",
        "item.studworks.plastic": "Plastic",
        "block.studworks.brick_press": "Brick Press",
        "block.studworks.brick_bin": "Brick Bin",
        "studworks.screen.search": "Search",
        "studworks.screen.search_moulds": "Part number or name",
        "studworks.screen.search_pieces": "Part, name or colour",
        "studworks.screen.no_match": "Nothing matches.",
        "studworks.screen.part": "Part %s",
        "studworks.screen.plastic": "Plastic: %s",
        "studworks.press.batch": "10 for %s plastic and %s dye",
        "studworks.press.meter": "%s of %s",
        "studworks.press.meter_batches": "Enough for %s batches of the chosen piece",
        "studworks.press.meter_units": "A dye is 4 units; a batch takes 1 of each dye in its colour",
        "studworks.press.dye": "%s dye",
        "studworks.press.make_one": "Make 10 (shift: as many as the output holds)",
        "studworks.press.make_all": "Make as many as the output holds",
        "studworks.press.short": "Not enough to make it: %s",
        "studworks.bin.kept": "%s pieces, %s plastic",
        "studworks.bin.creative": "Creative: take anything",
        "studworks.bin.empty": "Empty. Put pieces, Plastic or dyes in the slot (hoppers work too).",
        "studworks.bin.sort": "Sort by piece (P) or colour (C)",
        "studworks.bin.get_step": "Get this step's pieces",
        "studworks.bin.take_hint": "Click: a stack. Right-click: one.",
        "studworks.bin.no_book": "No Instruction Book with a placed model in your inventory.",
        "studworks.bin.none_near": "No Brick Bin within %s blocks.",
        "studworks.bin.have_all": "You already have this step's pieces.",
        "studworks.bin.given": "Got %s pieces for this step.",
        "studworks.bin.short": "The bin couldn't make everything. Missing: %s",
    }
    for c in cs:
        name = c["key"].replace("trans_", "trans ").replace("_classic", " (classic)").replace("_", " ").title()
        lang["colour.studworks." + c["key"]] = name.replace("Trans ", "Trans-")
    for m in ms:
        lang["mould.studworks." + m["key"]] = mould_name(m)
        lang["item.studworks." + m["key"]] = mould_name(m)
    write(ASSETS / "lang/en_us.json", lang)
    print("%d moulds, %d colours" % (len(ms), len(cs)))


if __name__ == "__main__":
    main()
