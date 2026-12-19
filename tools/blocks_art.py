"""The Brick Press's, the Brick Bin's and Plastic's textures, models and blockstates (first pass).

Minecraft's style: 16 px a face, light from the top left, ramps of a few hue-shifted shades, detail from the texture
and shape from the model. Seeds are fixed so every run draws the same.

    python tools/blocks_art.py
"""
import json
import random
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src/main/resources/assets/studworks"
TEX = ASSETS / "textures"


def hexc(h):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)


# Ramps, dark to light.
IRON = [hexc(c) for c in ("#2e3238", "#454b53", "#5e656e", "#7a818a", "#979ea6", "#b8bec4")]
YELLOW = [hexc(c) for c in ("#7a5a08", "#a87c0c", "#d0a018", "#e8bc2a", "#f5d24a", "#fbe47e")]
DARK = [hexc(c) for c in ("#141414", "#1f1f22", "#2a2a2f")]
BRICK_COLOURS = ["#c91a09", "#0055bf", "#f2cd37", "#237841", "#f4f4f4", "#1b2a34", "#a0a5a9", "#fe8a18", "#e4cd9e"]


def img():
    return Image.new("RGBA", (16, 16), (0, 0, 0, 0))


def bevel_panel(p, ramp, x0, y0, x1, y1, rnd, noise=1):
    """A metal or plastic panel: lit top-left edge, dark bottom-right edge, a gently varied face."""
    for y in range(y0, y1):
        for x in range(x0, x1):
            k = 3 + (rnd.random() < 0.18) * rnd.choice((-1, 1)) * noise
            if x == x0 or y == y0:
                k = 5
            elif x == x1 - 1 or y == y1 - 1:
                k = 1
            p[x, y] = ramp[max(0, min(len(ramp) - 1, k))]


def press_side():
    rnd = random.Random(11)
    im = img()
    p = im.load()
    bevel_panel(p, IRON, 0, 0, 16, 16, rnd)
    # A yellow plastic band across the middle (the press's own colour), and rivets in the corners.
    for x in range(16):
        p[x, 7] = YELLOW[4]
        p[x, 8] = YELLOW[3]
        p[x, 9] = YELLOW[1]
    for (x, y) in ((2, 2), (13, 2), (2, 13), (13, 13)):
        p[x, y] = IRON[5]
        p[x + 1, y + 1] = IRON[1]
    return im


def press_front():
    rnd = random.Random(12)
    im = press_side()
    p = im.load()
    # The mould window: a dark recess with a red brick in it (two studs), lit from the top left.
    for y in range(4, 13):
        for x in range(3, 13):
            p[x, y] = DARK[1]
    for x in range(3, 13):
        p[x, 4] = DARK[0]
    for y in range(4, 13):
        p[3, y] = DARK[0]
    red = [hexc(c) for c in ("#5c0d06", "#8e1408", "#c91a09", "#e2412c", "#f27a63")]
    for y in range(8, 12):
        for x in range(4, 12):
            p[x, y] = red[2] if 4 < x < 11 and y < 11 else red[1]
    for x in range(4, 12):
        p[x, 8] = red[3]
    for sx in (5, 9):
        p[sx, 7] = red[3]
        p[sx + 1, 7] = red[2]
        p[sx, 6] = red[4]
        p[sx + 1, 6] = red[3]
    return im


def press_top():
    rnd = random.Random(13)
    im = img()
    p = im.load()
    bevel_panel(p, IRON, 0, 0, 16, 16, rnd)
    # The hopper mouth Plastic goes in by.
    for y in range(4, 12):
        for x in range(4, 12):
            p[x, y] = DARK[0] if 5 <= x <= 10 and 5 <= y <= 10 else IRON[1]
    for x in range(4, 12):
        p[x, 4] = IRON[0]
    return im


def press_bottom():
    rnd = random.Random(14)
    im = img()
    p = im.load()
    bevel_panel(p, IRON[:4], 0, 0, 16, 16, rnd)
    return im


def bin_side():
    rnd = random.Random(21)
    im = img()
    p = im.load()
    for y in range(16):
        for x in range(16):
            p[x, y] = YELLOW[3]
    # Moulded ribs every 4 px, lit on their left; a rolled rim at the top, a darker foot.
    for x in (1, 5, 9, 13):
        for y in range(3, 14):
            p[x, y] = YELLOW[5]
            p[x + 1, y] = YELLOW[2]
    for x in range(16):
        p[x, 0] = YELLOW[5]
        p[x, 1] = YELLOW[4]
        p[x, 2] = YELLOW[1]
        p[x, 14] = YELLOW[2]
        p[x, 15] = YELLOW[0]
    return im


def bin_top():
    rnd = random.Random(22)
    im = img()
    p = im.load()
    # The rim, then a heap of bricks seen from above: 2 px studs on 4 px pieces, each lit from the top left.
    for y in range(16):
        for x in range(16):
            p[x, y] = YELLOW[4] if x in (0, 15) or y in (0, 15) else DARK[2]
    for by in range(1, 15, 4):
        for bx in range(1, 15, 4):
            if rnd.random() < 0.15:
                continue
            c = hexc(rnd.choice(BRICK_COLOURS))
            dark = tuple(int(v * 0.7) for v in c[:3]) + (255,)
            light = tuple(min(255, int(v * 1.25) + 18) for v in c[:3]) + (255,)
            for y in range(by, min(by + 4, 15)):
                for x in range(bx, min(bx + 4, 15)):
                    p[x, y] = c
            for x in range(bx, min(bx + 4, 15)):
                p[x, min(by + 3, 14)] = dark
            if bx + 1 < 15 and by + 1 < 15:
                p[bx + 1, by + 1] = light
    return im


def plastic_item():
    im = img()
    p = im.load()
    # Three stacked pellets of off-white plastic.
    ramp = [hexc(c) for c in ("#8d8a80", "#b9b5a9", "#dcd8cb", "#eeebe0", "#ffffff")]
    for cx, cy in ((5, 10), (11, 10), (8, 5)):
        for y in range(16):
            for x in range(16):
                d = ((x + 0.5 - cx) ** 2 + (y + 0.5 - cy) ** 2) ** 0.5
                if d <= 3.6:
                    k = 4 if (x - cx) + (y - cy) < -2.5 else 3 if (x - cx) + (y - cy) < 0 else 2 if d < 2.8 else 1
                    p[x, y] = ramp[k]
                elif d <= 4.4 and p[x, y][3] == 0:
                    p[x, y] = ramp[0]
    return im


def write_json(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def main():
    (TEX / "block").mkdir(parents=True, exist_ok=True)
    (TEX / "item").mkdir(parents=True, exist_ok=True)
    for name, fn in (("brick_press_side", press_side), ("brick_press_front", press_front), ("brick_press_top", press_top),
                     ("brick_press_bottom", press_bottom), ("brick_bin_side", bin_side), ("brick_bin_top", bin_top)):
        fn().save(TEX / "block" / (name + ".png"))
    plastic_item().save(TEX / "item" / "plastic.png")
    for block, faces in (("brick_press", dict(front="brick_press_front", side="brick_press_side", top="brick_press_top", bottom="brick_press_bottom")),
                         ("brick_bin", dict(front="brick_bin_side", side="brick_bin_side", top="brick_bin_top", bottom="brick_bin_side"))):
        write_json(ASSETS / "models/block" / (block + ".json"), {"parent": "minecraft:block/orientable_with_bottom", "textures": {
            k: "studworks:block/" + v for k, v in faces.items()}})
        write_json(ASSETS / "blockstates" / (block + ".json"), {"variants": {
            "facing=" + f: ({"model": "studworks:block/" + block, "y": r} if r else {"model": "studworks:block/" + block})
            for f, r in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}})
        write_json(ASSETS / "items" / (block + ".json"), {"model": {"type": "minecraft:model", "model": "studworks:block/" + block}})
    write_json(ASSETS / "models/item/plastic.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "studworks:item/plastic"}})
    write_json(ASSETS / "items/plastic.json", {"model": {"type": "minecraft:model", "model": "studworks:item/plastic"}})
    print("written")


if __name__ == "__main__":
    main()
