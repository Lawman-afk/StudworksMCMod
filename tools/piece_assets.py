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


# Moulds whose bodies are not one box (as MouldShapes.java): their names, and their item models' boxes in LDU (the
# piece's frame: x across, y up, z toward the front) with their studs as (x, y, z, axis) where axis is "y" (on top)
# or "z" (facing the front). Slopes are drawn as steps in the icon.
def slope_boxes(hw, hd, run, angle=45.0, inverted=False, top=24.0, lip=4.0):
    """A slope for its icon: the back block, a slab tilted to the slope's face (item models tilt only in steps of 22.5
    degrees, so a 33 degree slope shows at 22.5), and steps under the slab to fill the wedge. Each box is
    (x0, y0, z0, x1, y1, z1) or, tilted, (x0, y0, z0, x1, y1, z1, (angle, origin))."""
    back = hd - run
    t = math.radians(angle)
    drop = run * math.tan(t)                         # how far the face falls over its run
    if not inverted and top != 24:
        # A tall slope (65, 75 degrees): the back block, then steps falling to the lip (too steep for a tilted slab).
        boxes = [(-hw, 0, -hd, hw, top, back)]
        for k in range(6):
            z0, z1 = back + run * k / 6, back + run * (k + 1) / 6
            boxes.append((-hw, 0, z0, hw, top - (top - lip) * (k + 0.5) / 6, z1))
        return boxes
    slab = 3.0
    length = run / math.cos(t)
    if not inverted:
        boxes = [(-hw, 0, -hd, hw, 24, back)]
        # The slab: lying along the top line from (z=back, y=24), tilted down toward the front about its top back edge.
        boxes.append((-hw, 24 - slab, back, hw, 24, back + length, (angle, (0, 24, back))))
        for k in range(4):
            z0, z1 = back + run * k / 4, back + run * (k + 1) / 4
            top = 24 - drop * (k + 1) / 4 - 0.5
            if top > 0:
                boxes.append((-hw, 0, z0, hw, top, z1))
        return boxes
    # Inverted: the top block whole, the slab under it tilted up toward the front, steps above the slab.
    boxes = [(-hw, 0, -hd, hw, 24, back), (-hw, 24 - 4, back, hw, 24, hd)]
    boxes.append((-hw, 0, back, hw, slab, back + length, (-angle, (0, 0, back))))
    for k in range(4):
        z0, z1 = back + run * k / 4, back + run * (k + 1) / 4
        bottom = drop * (k + 1) / 4 + 0.5
        if bottom < 20:
            boxes.append((-hw, bottom, z0, hw, 20, z1))
    return boxes


def corner_boxes(h):
    return [(-20, 0, 0, 20, h, 20), (-20, 0, -20, 0, h, 0)]


def plate_box(w, d, h=8):
    return [(-w * 10, 0, -d * 10, w * 10, h, d * 10)]


SPECIAL = {
    "slope_45_2x3": ("2x3 Slope 45", slope_boxes(30, 20, 20), [(x, 24, -10, "y") for x in (-20, 0, 20)]),
    "slope_45_2x4": ("2x4 Slope 45", slope_boxes(40, 20, 20), [(x, 24, -10, "y") for x in (-30, -10, 10, 30)]),
    "slope_33_3x1": ("3x1 Slope 33", slope_boxes(10, 30, 40, 22.5), [(0, 24, -20, "y")]),
    "slope_65_2x1x2": ("2x1x2 Slope 65", slope_boxes(10, 20, 20, top=48), [(0, 48, -10, "y")]),
    "slope_65_2x2x2": ("2x2x2 Slope 65", slope_boxes(20, 20, 20, top=48), [(-10, 48, -10, "y"), (10, 48, -10, "y")]),
    "slope_75_2x1x3": ("2x1x3 Slope 75", slope_boxes(10, 20, 20, top=72, lip=0), [(0, 72, -10, "y")]),
    "slope_inv_33_3x2": ("3x2 Inverted Slope 33", [(-20, 0, -30, 20, 24, -10), (-20, 8, -10, 20, 24, 10), (-20, 16, 10, 20, 24, 30)],
                         [(x, 24, z, "y") for x in (-10, 10) for z in (-20, 0, 20)]),
    "slope_30_1x2": ("1x2 Slope 30", [(-20, 0, -10, 20, 16, -8), (-20, 13.5, -8, 20, 16.5, -8 + 18 / math.cos(math.radians(22.5)), (22.5, (0, 16.5, -8))),
                                     (-20, 0, -8, 20, 12, -2), (-20, 0, -2, 20, 9.5, 4), (-20, 0, 4, 20, 7, 10)], []),
    "plate_2x2_corner": ("2x2 Corner Plate", corner_boxes(8), [(-10, 8, 10, "y"), (10, 8, 10, "y"), (-10, 8, -10, "y")]),
    "brick_2x2_corner": ("2x2 Corner Brick", corner_boxes(24), [(-10, 24, 10, "y"), (10, 24, 10, "y"), (-10, 24, -10, "y")]),
    "tile_2x2_corner": ("2x2 Corner Tile", corner_boxes(8), []),
    "plate_2x2_two_studs": ("2x2 Plate with 2 Studs", plate_box(2, 2), [(-10, 8, -10, "y"), (10, 8, -10, "y")]),
    "plate_1x4_two_studs": ("1x4 Plate with 2 Studs", plate_box(4, 1), [(-30, 8, 0, "y"), (30, 8, 0, "y")]),
    "jumper_1x3": ("1x3 Jumper Plate", plate_box(3, 1), [(-10, 8, 0, "y"), (10, 8, 0, "y")]),
    "grille_tile_1x2": ("1x2 Grille Tile", plate_box(2, 1), []),
    "brick_1x1x3": ("1x1x3 Brick", plate_box(1, 1, 72), [(0, 72, 0, "y")]),
    "brick_1x2x2": ("1x2x2 Brick", plate_box(2, 1, 48), [(-10, 48, 0, "y"), (10, 48, 0, "y")]),
    "bracket_1x2_2x2_up": ("1x2 - 2x2 Bracket (Up)", [(-20, 0, -10, 20, 8, 10), (-20, 0, 10, 20, 40, 14)],
                           [(-10, 8, 0, "y"), (10, 8, 0, "y")] + [(x, y, 14, "z") for x in (-10, 10) for y in (10, 30)]),
    "bracket_1x1_1x1_down": ("1x1 - 1x1 Bracket (Down)", [(-10, 0, -10, 10, 8, 10), (-10, -12, 10, 10, 8, 14)], [(0, 8, 0, "y"), (0, -2, 14, "z")]),
    "bracket_1x1_1x1_up": ("1x1 - 1x1 Bracket (Up)", [(-10, 0, -10, 10, 8, 10), (-10, 0, 10, 10, 20, 14)], [(0, 8, 0, "y"), (0, 10, 14, "z")]),
    "bracket_1x1_2x1_up": ("1x1 - 2x1 Bracket (Up)", [(-10, 0, -10, 10, 8, 10), (-10, 0, 10, 10, 40, 14)],
                           [(0, 8, 0, "y"), (0, 10, 14, "z"), (0, 30, 14, "z")]),
    "brick_1x1_studs_2_sides": ("1x1 Brick with Studs on 2 Sides", plate_box(1, 1, 24), [(0, 24, 0, "y"), (0, 14, 10, "z"), (0, 14, -10, "-z")]),
    "brick_1x1_studs_4_sides": ("1x1 Brick with Studs on 4 Sides", plate_box(1, 1, 24),
                                [(0, 24, 0, "y"), (0, 14, 10, "z"), (0, 14, -10, "-z"), (10, 14, 0, "x"), (-10, 14, 0, "-x")]),
    "brick_1x2_studs_2_sides": ("1x2 Brick with Studs on 2 Sides", plate_box(2, 1, 24),
                                [(-10, 24, 0, "y"), (10, 24, 0, "y")] + [(x, 14, z, d) for x in (-10, 10) for z, d in ((10, "z"), (-10, "-z"))]),
    "brick_1x1x5_side_studs": ("1x1x1 2/3 Brick with Side Studs", plate_box(1, 1, 40), [(0, 40, 0, "y"), (0, 30, 10, "z"), (0, 10, 10, "z")]),
    "brick_1x2x5_side_studs": ("1x2x1 2/3 Brick with 4 Side Studs", plate_box(2, 1, 40),
                               [(-10, 40, 0, "y"), (10, 40, 0, "y")] + [(x, y, 10, "z") for x in (-10, 10) for y in (10, 30)]),
    "slope_45_2x2": ("2x2 Slope 45", slope_boxes(20, 20, 20), [(-10, 24, -10, "y"), (10, 24, -10, "y")]),
    "slope_45_2x1": ("2x1 Slope 45", slope_boxes(10, 20, 20), [(0, 24, -10, "y")]),
    "slope_33_3x2": ("3x2 Slope 33", slope_boxes(20, 30, 40, 22.5), [(-10, 24, -20, "y"), (10, 24, -20, "y")]),
    "slope_inv_45_2x2": ("2x2 Inverted Slope 45", slope_boxes(20, 20, 20, 45, True),
                         [(x, 24, z, "y") for x in (-10, 10) for z in (-10, 10)]),
    "slope_inv_45_2x1": ("2x1 Inverted Slope 45", slope_boxes(10, 20, 20, 45, True),
                         [(0, 24, z, "y") for z in (-10, 10)]),
    "cheese_slope": ("1x1 Cheese Slope", [(-10, 0, -10, 10, 16, -8), (-10, 13.5, -8, 10, 16.5, -8 + 18 / math.cos(math.radians(22.5)), (22.5, (0, 16.5, -8))),
                                          (-10, 0, -8, 10, 12, -2), (-10, 0, -2, 10, 9.5, 4), (-10, 0, 4, 10, 7, 10)], []),
    "bracket_1x2_1x2_down": ("1x2 - 1x2 Bracket (Down)", [(-20, 0, -10, 20, 8, 10), (-20, -32, 10, 20, 8, 14)],
                             [(-10, 8, 0, "y"), (10, 8, 0, "y"), (-10, -2, 14, "z"), (10, -2, 14, "z")]),
    "bracket_1x2_1x2_up": ("1x2 - 1x2 Bracket (Up)", [(-20, 0, -10, 20, 8, 10), (-20, 0, 10, 20, 20, 14)],
                           [(-10, 8, 0, "y"), (10, 8, 0, "y"), (-10, 10, 14, "z"), (10, 10, 14, "z")]),
    "bracket_1x2_2x2_down": ("1x2 - 2x2 Bracket (Down)", [(-20, 0, -10, 20, 8, 10), (-20, -32, 10, 20, 8, 14)],
                             [(-10, 8, 0, "y"), (10, 8, 0, "y"), (-10, -2, 14, "z"), (10, -2, 14, "z"), (-10, -22, 14, "z"), (10, -22, 14, "z")]),
}


def special_model(m):
    """An item model from SPECIAL: its boxes and studs, scaled to fit the 16 px frame."""
    _, boxes, studs = SPECIAL[m["key"]]
    lo = [min(b[i] for b in boxes if len(b) == 6) for i in range(3)]
    hi = [max(b[i + 3] for b in boxes if len(b) == 6) for i in range(3)]
    size = max(hi[0] - lo[0], hi[2] - lo[2], hi[1] - lo[1] + 4)
    k = 14.0 / size                                  # LDU to px
    off = [8 - (lo[0] + hi[0]) / 2 * k, (16 - (hi[1] - lo[1] + 4) * k) / 2 - lo[1] * k, 8 - (lo[2] + hi[2]) / 2 * k]
    face = {"texture": "#plastic", "tintindex": 0}
    els = []
    for b in boxes:
        el = {"from": [r(b[0] * k + off[0]), r(b[1] * k + off[1]), r(b[2] * k + off[2])],
              "to": [r(b[3] * k + off[0]), r(b[4] * k + off[1]), r(b[5] * k + off[2])],
              "faces": {f: dict(face) for f in ("north", "south", "east", "west", "up", "down")}}
        if len(b) > 6:
            ang, (oxx, oy, oz) = b[6]
            # Tilted about x (the sign checked in game, after facing_viewer mirrors it: the slab's front falls).
            el["rotation"] = {"origin": [r(oxx * k + off[0]), r(oy * k + off[1]), r(oz * k + off[2])], "axis": "x", "angle": ang}
        els.append(el)
    for (x, y, z, axis) in studs:
        cx, cy, cz = x * k + off[0], y * k + off[1], z * k + off[2]
        rad, h = 6 * k, 4 * k
        if axis == "y":
            els += octagon(cx, cz, rad, cy, cy + h, ("north", "south", "east", "west", "up"), face)
        elif axis in ("-z", "x", "-x"):
            sd = rad * 2 * math.tan(math.pi / 8)
            for turned in (False, True):
                for a, bb in ((rad, sd / 2), (sd / 2, rad)):
                    if axis == "-z":
                        e = {"from": [r(cx - a), r(cy - bb), r(cz - h)], "to": [r(cx + a), r(cy + bb), r(cz)]}
                        rot_axis = "z"
                    else:
                        x0, x1 = (cx, cx + h) if axis == "x" else (cx - h, cx)
                        e = {"from": [r(x0), r(cy - bb), r(cz - a)], "to": [r(x1), r(cy + bb), r(cz + a)]}
                        rot_axis = "x"
                    e["faces"] = {f: dict(face) for f in ("north", "south", "east", "west", "up", "down")}
                    if turned:
                        e["rotation"] = {"origin": [r(cx), r(cy), r(cz)], "axis": rot_axis, "angle": 45}
                    els.append(e)
        else:
            sd = rad * 2 * math.tan(math.pi / 8)
            for turned in (False, True):
                for a, bb in ((rad, sd / 2), (sd / 2, rad)):
                    e = {"from": [r(cx - a), r(cy - bb), r(cz)], "to": [r(cx + a), r(cy + bb), r(cz + h)],
                         "faces": {f: dict(face) for f in ("east", "west", "up", "down", "south")}}
                    if turned:
                        e["rotation"] = {"origin": [r(cx), r(cy), r(cz)], "axis": "z", "angle": 45}
                    els.append(e)
    return {"parent": "minecraft:block/block", "textures": {"plastic": "studworks:block/plastic", "particle": "studworks:block/plastic"},
            "elements": els}


def facing_viewer(model):
    """Mirrors a model front to back: a piece's front (+z, south) then shows in the inventory, which shows a model's
    north side (after the user's look: the slopes faced away)."""
    for e in model["elements"]:
        z0, z1 = e["from"][2], e["to"][2]
        e["from"][2], e["to"][2] = r(16 - z1), r(16 - z0)
        f = e["faces"]
        if "north" in f or "south" in f:
            n, s_ = f.pop("north", None), f.pop("south", None)
            if s_ is not None:
                f["north"] = s_
            if n is not None:
                f["south"] = n
        rot = e.get("rotation")
        if rot:
            rot["origin"][2] = r(16 - rot["origin"][2])
            if rot["axis"] in ("x", "y"):
                rot["angle"] = -rot["angle"]
    return model


def mould_name(m):
    if m["key"] in SPECIAL:
        return SPECIAL[m["key"]][0]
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
    if m["key"] in SPECIAL:
        return special_model(m)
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
        write(ASSETS / "models/item" / (m["key"] + ".json"), facing_viewer(item_model(m)))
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
        "studworks.bin.none_near": "No Brick Bin in reach: a Brick Bin reaches its own chunk and the eight around it.",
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
