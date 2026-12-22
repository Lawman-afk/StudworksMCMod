"""Studworks' branding style: its colours, type and stripe, made as Culprit's, Particle Muter's and Automated Chiseling's
are: the same dark slate ground, the same type (Russo One for titles, Rajdhani Bold for words), and the user's stripe
across the corner. Its colours are toy bricks': plain red, yellow, green, blue and white side by side, no scale between
them (the other mods' stripes run along a scale). Both fonts are under the SIL Open Font License (their licences beside
them in fonts/).
"""
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent
FONTS = HERE / "fonts"
TITLE_FONT = FONTS / "RussoOne-Regular.ttf"
TAG_FONT = FONTS / "Rajdhani-Bold.ttf"

# The mod's colours, in the stripe's order: the palette's own (Palette.java) red, yellow, green, blue, white.
BRICKS = [(0xF4, 0xF4, 0xF4), (0xF2, 0xCD, 0x37), (0xC9, 0x1A, 0x09), (0x4B, 0x9F, 0x4A), (0x00, 0x55, 0xBF)]
GLOW = BRICKS
WHITE = (242, 244, 248)
SLATE = (16, 18, 22)             # Culprit's panel (the gaps in the stripe)
NIGHT = (11, 12, 17)

CREAM = (232, 226, 210)          # the tagline (Culprit's)
TAGLINE = "Toy bricks that click together, and sets to build."
# Ground Burst's measured proportions, 400 px high (as Culprit's): the stripe 240 x 10 px.
STRIPE_W, STRIPE_H = 240, 10


def glow(t: float, stops=GLOW) -> tuple:
    """The scale's colour at t (0 to 1)."""
    x = min(max(t, 0.0), 1.0) * (len(stops) - 1)
    i = min(int(x), len(stops) - 2)
    f = x - i
    a, b = stops[i], stops[i + 1]
    return tuple(round(a[k] * (1 - f) + b[k] * f) for k in range(3))


def glow_array(t: np.ndarray, stops=GLOW) -> np.ndarray:
    """The scale over an array of t (0 to 1): an array of RGB."""
    t = np.clip(t, 0.0, 1.0)
    rgb = np.zeros(t.shape + (3,))
    for i in range(3):
        rgb[..., i] = np.interp(t * (len(stops) - 1), np.arange(len(stops)), np.array([c[i] for c in stops], float))
    return rgb


def stripe(width: int, height: int, steps: int = 8, gap: float = 0.0, slant: float = 1.0, supersample: int = 4,
           stops=GLOW) -> Image.Image:
    """The user's stripe, exactly as Culprit's (its heat_stripe): `steps` blocks, the colours in turn, each cut on a slant with
    a thin gap between them; the stripe's own ends cut the same way."""
    s = supersample
    w, h = width * s, height * s
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    lean = h * slant
    g = gap * s
    step = (w - lean) / steps
    for i in range(steps):
        x0 = i * step + (g / 2 if i else 0)
        x1 = (i + 1) * step - (g / 2 if i < steps - 1 else 0)
        col = stops[i % len(stops)]
        d.polygon([(x0 + lean, 0), (x1 + lean, 0), (x1, h), (x0, h)], fill=col + (255,))
    return img.resize((width, height), Image.LANCZOS)


def shadow_of(layer: Image.Image, radius: float, opacity: float, offset=(0, 0)) -> Image.Image:
    """A soft dark shadow of a layer's opaque parts."""
    alpha = layer.getchannel("A").point(lambda a: int(a * opacity))
    sh = Image.new("RGBA", layer.size, (0, 0, 0, 0))
    sh.putalpha(alpha)
    sh = sh.filter(ImageFilter.GaussianBlur(radius))
    out = Image.new("RGBA", layer.size, (0, 0, 0, 0))
    out.alpha_composite(sh, offset)
    return out


def title_font(cap: float) -> ImageFont.FreeTypeFont:
    """Russo One at the size whose capitals are `cap` pixels tall (its H is 0.70 of the size)."""
    return ImageFont.truetype(str(TITLE_FONT), round(cap / 0.70))


def tag_font(cap: float) -> ImageFont.FreeTypeFont:
    """Rajdhani Bold at the size whose capitals are `cap` pixels tall (its A is 0.65 of the size)."""
    return ImageFont.truetype(str(TAG_FONT), round(cap / 0.65))


def title_width(cap: float, word: str = "STUDWORKS") -> float:
    return title_font(cap).getlength(word)


def draw_title(layer: Image.Image, x: float, cap_top: float, cap: float, word: str = "STUDWORKS") -> tuple[float, float]:
    """The title in white, its capitals' top at cap_top. Returns its right edge and its baseline."""
    f = title_font(cap)
    ImageDraw.Draw(layer).text((x, cap_top - f.getbbox("H")[1]), word, font=f, fill=WHITE + (255,))
    return x + f.getlength(word), cap_top + cap


def draw_tagline(layer: Image.Image, x: float, cap_top: float, cap: float, text: str = TAGLINE, colour=CREAM) -> float:
    f = tag_font(cap)
    ImageDraw.Draw(layer).text((x, cap_top - f.getbbox("A")[1]), text, font=f, fill=colour + (255,))
    return x + f.getlength(text)


def tagline_width(cap: float, text: str = TAGLINE) -> float:
    return tag_font(cap).getlength(text)


def glow_of(layer: Image.Image, radius: float, strength: float) -> Image.Image:
    """A soft glow in a layer's own colours (its opaque parts blurred and brightened)."""
    g = layer.filter(ImageFilter.GaussianBlur(radius))
    a = np.asarray(g, dtype=np.float64)
    a[..., 3] = np.clip(a[..., 3] * strength, 0, 255)
    return Image.fromarray(np.uint8(a + 0.5), "RGBA")


def smoothstep(e0, e1, x):
    """0 below e0, 1 above e1, a smooth S between (numbers or numpy arrays)."""
    t = np.clip((np.asarray(x, dtype=np.float64) - e0) / (e1 - e0), 0.0, 1.0)
    return t * t * (3 - 2 * t)


def mask(a) -> Image.Image:
    """A greyscale mask from an array of 0..1."""
    return Image.fromarray(np.uint8(np.clip(a, 0, 1) * 255 + 0.5), "L")


def grid(w: int, h: int):
    """Pixel centres' coordinates: (xs, ys), each h x w."""
    return np.meshgrid(np.arange(w) + 0.5, np.arange(h) + 0.5)


def tint(img: Image.Image, colour, amount: float) -> Image.Image:
    """Mixes a picture toward a flat colour."""
    flat = Image.new(img.mode, img.size, colour + ((255,) if img.mode == "RGBA" else ()))
    return Image.blend(img, flat, amount)


def darken(img: Image.Image, colour, alpha: Image.Image) -> Image.Image:
    """Lays a colour over a picture through a mask (255: all colour)."""
    over = Image.new("RGBA", img.size, colour + (255,))
    over.putalpha(alpha)
    out = img.convert("RGBA")
    out.alpha_composite(over)
    return out
