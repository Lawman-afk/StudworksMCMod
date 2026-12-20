"""The Brick Press's and Brick Bin's screen textures, in Minecraft's own container style (its panel colours, slot
bevels, recessed areas). What vanilla already has the screens draw by name (buttons, the stonecutter's scroller, items).

    textures/gui/brick_press.png   176 x 232
    textures/gui/brick_bin.png     176 x 234

Every position here is mirrored in the Java screens and menus (BrickPressScreen/Menu, BrickBinScreen/Menu).

    python tools/gui.py
"""
from __future__ import annotations

from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
GUI = ROOT / "src/main/resources/assets/studworks/textures/gui"


def hexc(h: str, a: int = 255):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


CLEAR = (0, 0, 0, 0)
BLACK = hexc("#000000")
PANEL = hexc("#c6c6c6")
WHITE = hexc("#ffffff")
SHADE = hexc("#555555")
SLOT = hexc("#8b8b8b")
SLOT_DARK = hexc("#373737")


class Tex:
    def __init__(self, w, h):
        self.img = Image.new("RGBA", (w, h), CLEAR)
        self.p = self.img.load()

    def px(self, x, y, c):
        self.p[x, y] = c

    def rect(self, x, y, w, h, c):
        for yy in range(y, y + h):
            for xx in range(x, x + w):
                self.p[xx, yy] = c

    def hline(self, x, y, w, c):
        self.rect(x, y, w, 1, c)

    def vline(self, x, y, h, c):
        self.rect(x, y, 1, h, c)


def panel(t, x, y, w, h):
    """Minecraft's container panel: a black outline with cut corners, white top-left, grey bottom-right."""
    t.rect(x + 1, y + 1, w - 2, h - 2, PANEL)
    t.hline(x + 2, y, w - 4, BLACK)
    t.hline(x + 2, y + h - 1, w - 4, BLACK)
    t.vline(x, y + 2, h - 4, BLACK)
    t.vline(x + w - 1, y + 2, h - 4, BLACK)
    for cx, cy in ((x + 1, y + 1), (x + w - 2, y + 1), (x + 1, y + h - 2), (x + w - 2, y + h - 2)):
        t.px(cx, cy, BLACK)
    t.hline(x + 2, y + 1, w - 5, WHITE)
    t.hline(x + 2, y + 2, w - 6, WHITE)
    t.vline(x + 1, y + 2, h - 5, WHITE)
    t.vline(x + 2, y + 2, h - 6, WHITE)
    t.hline(x + 3, y + h - 2, w - 5, SHADE)
    t.hline(x + 4, y + h - 3, w - 6, SHADE)
    t.vline(x + w - 2, y + 3, h - 5, SHADE)
    t.vline(x + w - 3, y + 4, h - 6, SHADE)
    t.px(x + w - 3, y + 2, PANEL)
    t.px(x + 2, y + h - 3, PANEL)


def slot(t, x, y, w=18, h=18):
    """A slot or recessed area (an item sits at x+1, y+1): dark top-left edge, white bottom-right, grey inside."""
    t.rect(x, y, w, h, SLOT)
    t.hline(x, y, w - 1, SLOT_DARK)
    t.vline(x, y, h - 1, SLOT_DARK)
    t.hline(x + 1, y + h - 1, w - 1, WHITE)
    t.vline(x + w - 1, y + 1, h - 1, WHITE)


def inventory(t, x, y):
    for row in range(3):
        for col in range(9):
            slot(t, x + col * 18, y + row * 18)
    for col in range(9):
        slot(t, x + col * 18, y + 58)


# --- The Brick Press (mirrored in BrickPressMenu / BrickPressScreen) ---------------------------------------------------
PRESS_W, PRESS_H = 176, 232
# One input; a Plastic meter and 16 dye meters (frames: the fill sits 1 px in); the palette; the search; the moulds.
PRESS = dict(input=(7, 16), plastic=(28, 16, 10, 34), dyes=(41, 16, 7, 34, 8), palette=(7, 53, 16, 4, 9),
             search=(7, 94, 140, 12), grid=(7, 108, 7, 2), scroll=(135, 108, 10, 36), output=(151, 108), inventory=(7, 150))

# --- The Brick Bin (mirrored in BrickBinMenu / BrickBinScreen) ---------------------------------------------------------
BIN_W, BIN_H = 176, 234
BIN = dict(input=(7, 16), search=(7, 38, 140, 12), grid=(7, 54, 8, 4), scroll=(153, 54, 10, 72), inventory=(7, 151))


def press():
    t = Tex(PRESS_W, PRESS_H)
    panel(t, 0, 0, PRESS_W, PRESS_H)
    slot(t, *PRESS["input"])
    slot(t, *PRESS["plastic"])
    dx, dy, dw, dh, step = PRESS["dyes"]
    for i in range(16):
        slot(t, dx + i * step, dy, dw, dh)
    px, py, cols, rows, cell = PRESS["palette"]
    slot(t, px, py, cols * cell + 2, rows * cell + 2)
    sx, sy, sw, sh = PRESS["search"]
    slot(t, sx, sy, sw, sh)
    gx, gy, gc, gr = PRESS["grid"]
    slot(t, gx, gy, gc * 18 + 2, gr * 18 + 2)
    cx, cy, cw, ch = PRESS["scroll"]
    slot(t, cx, cy, cw, ch + 2)
    slot(t, *PRESS["output"])
    inventory(t, *PRESS["inventory"])
    return t


def bin_():
    t = Tex(BIN_W, BIN_H)
    panel(t, 0, 0, BIN_W, BIN_H)
    slot(t, *BIN["input"])
    sx, sy, sw, sh = BIN["search"]
    slot(t, sx, sy, sw, sh)
    gx, gy, gc, gr = BIN["grid"]
    slot(t, gx, gy, gc * 18 + 2, gr * 18 + 2)
    cx, cy, cw, ch = BIN["scroll"]
    slot(t, cx, cy, cw, ch + 2)
    inventory(t, *BIN["inventory"])
    return t


def main():
    GUI.mkdir(parents=True, exist_ok=True)
    for name, tex in (("brick_press", press()), ("brick_bin", bin_())):
        img = Image.new("RGBA", (256, 256), CLEAR)
        img.paste(tex.img, (0, 0))
        img.save(GUI / (name + ".png"))
    print("written", GUI)


if __name__ == "__main__":
    main()
