"""The Build Lifter's item sprite (and the creative Build Copier's, its brick purple, as creative-only items are): held diagonally as vanilla's tools are (grip bottom left, working end top right): an
orange plastic grip, a steel shaft, and at its end a claw (two prongs and a crossbar) holding a red 1x2 brick by its
sides, the brick's two studs showing. Ramps dark to light, a darker outline in each part's own colour.

    python tools/lifter_art.py [preview.png]
"""
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/studworks/textures/item/build_lifter.png"
OUT_COPIER = ROOT / "src/main/resources/assets/studworks/textures/item/build_copier.png"


def hexc(h):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)


STEEL = [hexc(c) for c in ("#2a2f38", "#4a525e", "#77808c", "#a9b1ba", "#d8dde2")]
ORANGE = [hexc(c) for c in ("#5a2406", "#9c4210", "#d8661a", "#f08c34", "#fbb766")]
RED = [hexc(c) for c in ("#5c0c06", "#9a160b", "#c91a09", "#e2402a", "#f26a50")]
PURPLE = [hexc(c) for c in ("#2c0b4a", "#4e1880", "#7a2bc0", "#a355e0", "#c98ef2")]

# One letter per pixel: o/O/p/P/q grip (dark..light), s/t/u/v/w steel, r/R/x/X/y brick, . empty.
ROWS = [
    "................",
    "................",
    "..........yX.yX.",
    ".........vXXXXXs",
    ".........uRRRRRs",
    ".........uRRRRRs",
    ".........trrrrrs",
    "........tvuuuuus",
    ".......tus......",
    "......tus.......",
    ".....tus........",
    "....tus.........",
    "..oqPs..........",
    ".oqPpo..........",
    ".oPpo...........",
    "..oo............",
]

COLOURS = {
    "o": ORANGE[0], "p": ORANGE[2], "P": ORANGE[3], "q": ORANGE[4],
    "s": STEEL[0], "t": STEEL[2], "u": STEEL[3], "v": STEEL[4], "w": STEEL[4],
    "r": RED[0], "R": RED[2], "x": RED[3], "X": RED[3], "y": RED[4],
}


def draw(brick):
    colours = dict(COLOURS)
    colours.update({"r": brick[0], "R": brick[2], "x": brick[3], "X": brick[3], "y": brick[4]})
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(ROWS):
        assert len(row) == 16, (y, row)
        for x, ch in enumerate(row):
            if ch != ".":
                img.putpixel((x, y), colours[ch])
    return img


def main():
    lifter, copier = draw(RED), draw(PURPLE)
    lifter.save(OUT)
    copier.save(OUT_COPIER)
    if len(sys.argv) > 1:
        both = Image.new("RGBA", (32, 16), (0, 0, 0, 0))
        both.paste(lifter, (0, 0))
        both.paste(copier, (16, 0))
        both.resize((512, 256), Image.NEAREST).save(sys.argv[1])
    print("wrote", OUT, OUT_COPIER)


if __name__ == "__main__":
    main()
