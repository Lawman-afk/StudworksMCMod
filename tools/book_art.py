"""The Instruction Book's item sprite: vanilla's book shape, as a building-instructions booklet.

Ground Burst's Field Manual is the model (after the user's word): vanilla's book recoloured, with art laid along the
slanted cover as small parallelograms that follow the cover's own edges (2:1 up to the right, 1:1 down to the right).
Here: a blue cover, a red 2x2 brick with its two studs, a yellow stripe along the edge by the pages, white pages.

    python tools/book_art.py
"""
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/studworks/textures/item/instruction_book.png"


def hexc(h):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)


# Ramps, dark to light (hue-shifted: shadows cooler, lights warmer).
BLUE = [hexc(c) for c in ("#0d1640", "#16255e", "#1f3a8a", "#2a52b4", "#3a6cd4", "#5a8ce6")]
PAPER = [hexc(c) for c in ("#8e9096", "#b9bcc2", "#d6d8dc", "#e9eaec", "#f5f5f4", "#ffffff")]
RED = [hexc(c) for c in ("#6e0f08", "#9a160b", "#c91a09", "#e2402a", "#f26a50")]
YELLOW = [hexc(c) for c in ("#a87c0c", "#e0b020", "#f2cd37", "#fbe27a")]

# Vanilla's book seen lying flat, one letter per pixel (as Ground Burst's map):
#   a outline   b/d cover rim   c cover face   e cover edge   i dark underside   f/g/h/j page block
BOOK_ROWS = [
    "................",
    "........aaa.....",
    "......aabcda....",
    "....aabccccca...",
    "..aabcccecccca..",
    "aabdcccccecccda.",
    "abdcceccccecccea",
    "aabccceccccceef.",
    "aagbcccccceehgh.",
    "ibjgbdcceehgghae",
    ".ibjgbeehgghaeii",
    "..ibjghgghaeii..",
    "...ibjgheeii....",
    "....ibeeii......",
    ".....iii........",
    "................",
]
# Vanilla's embossed cover lines: ours is a plain printed cover, so these are cover face.
EMBOSSED = {(8, 4), (9, 5), (10, 6), (5, 6), (6, 7)}
# The cover's art (parallelograms on the slanted cover): a red 2x2 brick's top with two studs, and a yellow stripe
# along the edge by the pages, as real instruction booklets have.
BRICK = [(6.0, 5.6), (10.2, 3.5), (12.4, 5.7), (8.2, 7.8)]
BRICK_SIDE = [(8.2, 7.8), (12.4, 5.7), (12.4, 6.7), (8.2, 8.8)]
STUDS = [(8, 5), (10, 4)]
STRIPE = [(2.0, 6.4), (4.0, 5.4), (8.4, 9.8), (6.4, 10.8)]


def inside(poly, x, y):
    hit = False
    for (x0, y0), (x1, y1) in zip(poly, poly[1:] + poly[:1]):
        if (y0 > y) != (y1 > y) and x < x0 + (y - y0) * (x1 - x0) / (y1 - y0):
            hit = not hit
    return hit


def sprite():
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(BOOK_ROWS):
        for x, ch in enumerate(row):
            if ch == ".":
                continue
            if ch == "c" or (ch == "e" and (x, y) in EMBOSSED):
                colour = BLUE[4] if x + 2 * y < 15 else BLUE[3]           # lit toward the top corner
                cx, cy = x + 0.5, y + 0.5
                if (x, y) in STUDS:
                    colour = RED[4]
                elif inside(BRICK, cx, cy):
                    colour = RED[3] if x + 2 * y < 17 else RED[2]
                elif inside(BRICK_SIDE, cx, cy):
                    colour = RED[1]
                elif inside(STRIPE, cx, cy):
                    colour = YELLOW[2] if x + 2 * y < 20 else YELLOW[1]
            else:
                colour = {"a": BLUE[1], "b": BLUE[2], "d": BLUE[2], "e": BLUE[1], "i": BLUE[0],
                          "f": PAPER[2], "g": PAPER[5], "h": PAPER[3], "j": PAPER[4]}[ch]
            im.putpixel((x, y), colour)
    return im


if __name__ == "__main__":
    OUT.parent.mkdir(parents=True, exist_ok=True)
    sprite().save(OUT)
    print("written", OUT)
