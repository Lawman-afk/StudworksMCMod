"""Studworks' logo, made as the user's other mods' are: a clear picture on the dark slate ground, the stripe across the
bottom-right corner in the mod's own colours (style.BRICKS). A mod that adds blocks shows the real thing, so the picture
is toy bricks in their true proportions (a stud 20 wide, a brick 24 high, a plate 8), seen from a corner as an item is.

Examples:
- grass:   Minecraft's grass block built from bricks: 4 by 4 studs, three brown bricks high and a green plate, which is
           a true cube (80 wide, 80 high);
- placing: the same with a see-through red brick about to click on;
- brick:   one red 2x2 brick;
- stack:   three 2x4 bricks, yellow on blue on red, turned across each other.

    python tools/branding/logos.py [--choose <name>]

Writes the examples and a sheet at 400, 128 and 48 px to build/branding; --choose also writes docs/branding/logo.png,
icon.png and the jar's pictures.
"""
import argparse
import math

import numpy as np
from PIL import Image, ImageDraw

import style as S

N, SS = 1024, 4
M = N * SS
TAPE_AT = 0.77
GREEN, BROWN, RED, YELLOW, BLUE = (75, 159, 74), (124, 74, 46), (201, 26, 9), (242, 205, 55), (0, 85, 191)
STUD, BRICK, PLATE = 20, 24, 8
C30, S30 = math.cos(math.pi / 6), 0.5


def shade(c, f):
    """Lighter (f over 1: toward white) or darker."""
    return tuple(round(v * f) if f <= 1 else round(v + (255 - v) * (f - 1)) for v in c)


class Scene:
    """Bricks seen from above a corner, drawn back to front; x to the lower right, z to the lower left, y up (LDU)."""

    def __init__(self, scale, cx, cy):
        self.k, self.cx, self.cy, self.ops = scale * M, cx * M, cy * M, []
        self.img = Image.new("RGBA", (M, M), (0, 0, 0, 0))

    def at(self, x, y, z):
        return self.cx + (x - z) * C30 * self.k, self.cy + ((x + z) * S30 - y) * self.k

    def poly(self, layer, pts, col, a=255):
        ImageDraw.Draw(layer).polygon([self.at(*p) for p in pts], fill=col + (a,))

    def line(self, layer, pts, col, w):
        ImageDraw.Draw(layer).line([self.at(*p) for p in pts], fill=col + (255,), width=max(1, round(w * self.k)), joint="curve")

    def stud(self, layer, x, y, z, col, r=6.0, h=4.0):
        n = 48
        ring = [(x + r * math.cos(2 * math.pi * i / n), z + r * math.sin(2 * math.pi * i / n)) for i in range(n)]
        for i in range(n):                                       # the side, lit from the left
            (xa, za), (xb, zb) = ring[i], ring[(i + 1) % n]
            nx, nz = (xa + xb) / 2 - x, (za + zb) / 2 - z
            if nx + nz > 0:
                lit = 0.62 + 0.26 * (nz - nx) / (r * 1.4142) + 0.04
                self.poly(layer, [(xa, y, za), (xb, y, zb), (xb, y + h, zb), (xa, y + h, za)], shade(col, lit))
        self.poly(layer, [(a, y + h, b) for a, b in ring], shade(col, 1.16))

    def brick(self, x, y, z, w, d, h, col, studs=True, alpha=255, hide=()):
        """A brick w by d studs, its near corner's far end at (x, y, z) in studs, LDU, studs."""
        layer = Image.new("RGBA", (M, M), (0, 0, 0, 0))
        x0, z0, x1, z1 = x * STUD, z * STUD, (x + w) * STUD, (z + d) * STUD
        self.poly(layer, [(x0, y + h, z0), (x1, y + h, z0), (x1, y + h, z1), (x0, y + h, z1)], shade(col, 1.04))
        self.poly(layer, [(x0, y, z1), (x1, y, z1), (x1, y + h, z1), (x0, y + h, z1)], shade(col, 0.84))
        self.poly(layer, [(x1, y, z0), (x1, y, z1), (x1, y + h, z1), (x1, y + h, z0)], shade(col, 0.62))
        # The edges' rounding: a light line along the top, dark seams below and at the ends.
        e = 0.7
        self.line(layer, [(x0, y + h - e / 2, z1), (x1, y + h - e / 2, z1), (x1, y + h - e / 2, z0)], shade(col, 1.28), e)
        self.line(layer, [(x0, y, z1), (x1, y, z1), (x1, y, z0)], shade(col, 0.42), e)
        self.line(layer, [(x0, y, z1), (x0, y + h, z1)], shade(col, 0.5), e)
        self.line(layer, [(x1, y, z0), (x1, y + h, z0)], shade(col, 0.42), e)
        if studs:
            for i in range(w):
                for j in range(d):
                    if (x + i, z + j) not in hide:
                        self.stud(layer, x0 + STUD * (i + 0.5), y + h, z0 + STUD * (j + 0.5), col)
        if alpha < 255:
            layer.putalpha(layer.getchannel("A").point(lambda a: a * alpha // 255))
        self.img.alpha_composite(layer)


def block(sc, hide=()):
    """The grass block: brown rows in running bond, a green plate."""
    for row in range(3):
        y = row * BRICK
        cuts = [(0, 2), (2, 2)] if row % 2 == 0 else [(0, 1), (1, 2), (3, 1)]
        # Behind first; only the two near walls are seen, so whole rows of depth 4 are drawn as bricks along each wall.
        for z, d in cuts[::1]:
            sc.brick(2, y, z, 2, d, BRICK, BROWN, studs=False)
        for x, w in [(0, 1), (1, 2)] if row % 2 else [(0, 2)]:
            sc.brick(x, y, 2, w, 2, BRICK, BROWN, studs=False)
        if row % 2:
            sc.brick(3, y, 2, 1, 2, BRICK, BROWN, studs=False)
        else:
            sc.brick(2, y, 2, 2, 2, BRICK, BROWN, studs=False)
    sc.brick(0, 72, 0, 4, 4, PLATE, GREEN, hide=hide)


def grass():
    sc = Scene(0.00455, 0.47, 0.455)
    block(sc)
    return sc.img


def placing():
    sc = Scene(0.0040, 0.47, 0.545)
    block(sc)
    sc.brick(1, 80 + 17, 1, 2, 2, BRICK, RED, alpha=225)
    return sc.img


def brick():
    sc = Scene(0.0090, 0.47, 0.375)
    sc.brick(0, 0, 0, 2, 2, BRICK, RED)
    return sc.img


def stack():
    sc = Scene(0.00475, 0.47, 0.42)
    sc.brick(0, 0, 1, 4, 2, BRICK, RED)
    sc.brick(1, BRICK, 0, 2, 4, BRICK, BLUE)
    sc.brick(0, 2 * BRICK, 1, 4, 2, BRICK, YELLOW)
    return sc.img


SYMBOLS = {"grass": grass, "placing": placing, "brick": brick, "stack": stack}


def ground(top=(27, 30, 40), bottom=(14, 16, 22)):
    t = np.linspace(0, 1, N)[:, None, None]
    a = np.array(top, float) * (1 - t) + np.array(bottom, float) * t
    a = np.broadcast_to(a, (N, N, 3)) + np.random.default_rng(5).normal(0, 0.6, (N, N, 1))
    return Image.fromarray(np.uint8(np.clip(a, 0, 255) + 0.5), "RGB").convert("RGBA")


def corner_tape(img, at=TAPE_AT, steps=8):
    img = img.copy()
    seen = (2 * N - 2 * N * at) * math.sqrt(2)
    h = round(N * 0.05)
    w = round(seen + N * 0.07 + 2.4 * h)
    tape = S.stripe(w, h, steps=steps, gap=h * 0.32, slant=1.0).rotate(45, resample=Image.BICUBIC, expand=True)
    c = N * at
    layer = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    layer.alpha_composite(tape, (round(c - tape.width / 2), round(c - tape.height / 2)))
    img.alpha_composite(S.shadow_of(layer, 8, 0.6, (0, 5)))
    img.alpha_composite(layer)
    return img


def compose(symbol, shadow=0.45):
    img = corner_tape(ground())
    sym = symbol.resize((N, N), Image.LANCZOS)
    img.alpha_composite(S.shadow_of(sym, 14, shadow, (0, 8)))
    img.alpha_composite(sym)
    return img


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--choose")
    args = ap.parse_args()
    out = S.ROOT / "build" / "branding"
    out.mkdir(parents=True, exist_ok=True)
    pics = {k: compose(f()) for k, f in SYMBOLS.items() if not args.choose or k == args.choose}
    for k, p in pics.items():
        p.save(out / f"logo_{k}.png")
    if not args.choose:
        sheet = Image.new("RGB", (20 + len(pics) * 420, 620), (43, 43, 46))
        d = ImageDraw.Draw(sheet)
        for i, (k, p) in enumerate(pics.items()):
            x = 20 + i * 420
            d.text((x, 12), k, font=S.tag_font(18), fill=(235, 235, 235))
            sheet.paste(p.convert("RGB").resize((400, 400), Image.LANCZOS), (x, 50))
            sheet.paste(p.convert("RGB").resize((128, 128), Image.LANCZOS), (x, 470))
            sheet.paste(p.convert("RGB").resize((48, 48), Image.LANCZOS), (x + 148, 470))
        sheet.save(out / "logos_sheet.png")
    else:
        p = pics[args.choose]
        p.resize((400, 400), Image.LANCZOS).convert("RGB").save(S.ROOT / "docs/branding/logo.png")
        p.resize((128, 128), Image.LANCZOS).convert("RGB").save(S.ROOT / "docs/branding/icon.png")
        p.resize((400, 400), Image.LANCZOS).convert("RGB").save(S.ROOT / "src/main/resources/studworks_logo.png")
        p.resize((128, 128), Image.LANCZOS).convert("RGB").save(S.ROOT / "src/main/resources/studworks_icon.png")


if __name__ == "__main__":
    main()
