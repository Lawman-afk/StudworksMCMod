"""Looks at LDraw parts: fetches a part and every file it uses from the LDraw library (cached), flattens it to
triangles in the part's own frame, prints its bounds, and draws it from the front, the side and above (PNG), so a
part's shape can be read before modelling it.

    python tools/ldraw_peek.py CACHE_DIR OUT_DIR PART [PART ...]

Frame: LDraw's (x right, y down, z toward the viewer of the front view is -z). Views: front (looking along +z),
side (looking along -x), top (looking along +y, down).
"""
import math
import os
import sys
import time
import urllib.error
import urllib.request
import zipfile

from PIL import Image, ImageDraw

BASE = "https://library.ldraw.org/library/official/"


class Unreachable(Exception):
    """The library did not answer for a file (not: it has no such file)."""


def fetch(cache, name):
    """A file's text; "" only if the library truly has no such file (a refused or dropped request is tried again, then
    raised: kept as empty, it would leave faces out of a part unnoticed)."""
    name = name.lower().replace("\\", "/")
    if cache.endswith(".zip"):                                  # (the library's own complete.zip: every file at once)
        return from_zip(cache, name)
    path = os.path.join(cache, name.replace("/", "__"))
    if os.path.exists(path):
        return open(path, encoding="utf-8", errors="replace").read()
    text = ""
    for prefix in ("parts/", "p/"):
        for attempt in range(5):
            try:
                req = urllib.request.Request(BASE + prefix + name.replace(" ", "%20"), headers={"User-Agent": "ldraw-peek/1.0"})
                with urllib.request.urlopen(req, timeout=20) as r:
                    text = r.read().decode("utf-8", errors="replace")
                break
            except urllib.error.HTTPError as e:
                if e.code == 404:
                    break
                time.sleep(1.5 * (attempt + 1))
            except OSError:
                time.sleep(1.5 * (attempt + 1))
        else:
            raise Unreachable(name)
        if text:
            break
    with open(path, "w", encoding="utf-8") as f:
        f.write(text)
    return text


_ZIPS = {}


def from_zip(cache, name):
    if cache not in _ZIPS:
        z = zipfile.ZipFile(cache)
        _ZIPS[cache] = (z, {n.lower(): n for n in z.namelist() if n.lower().endswith(".dat")}, {})
    z, names, texts = _ZIPS[cache]
    if name not in texts:
        n = names.get("ldraw/parts/" + name) or names.get("ldraw/p/" + name)
        texts[name] = z.read(n).decode("utf-8", errors="replace") if n else ""
    return texts[name]


def mul(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)] for i in range(3)]


def apply(m, t, p):
    return tuple(t[i] + sum(m[i][k] * p[k] for k in range(3)) for i in range(3))


def flatten(cache, name, m, t, out, depth=0):
    if depth > 12:
        return
    for line in fetch(cache, name).splitlines():
        f = line.split()
        if not f:
            continue
        if f[0] == "1" and len(f) >= 15:
            x, y, z = map(float, f[2:5])
            a, b, c, d, e, g, h, i, j = map(float, f[5:14])
            sub = " ".join(f[14:])
            mm = mul(m, [[a, b, c], [d, e, g], [h, i, j]])
            tt = apply(m, t, (x, y, z))
            flatten(cache, sub, mm, tt, out, depth + 1)
        elif f[0] in ("3", "4"):
            n = int(f[0])
            v = [apply(m, t, tuple(map(float, f[2 + 3 * k:5 + 3 * k]))) for k in range(n)]
            out.append(v[:3])
            if n == 4:
                out.append([v[0], v[2], v[3]])


def render(tris, view, size=360):
    # project: front (x, y) depth z; side (z, y) depth -x; top (x, z) depth y
    def proj(p):
        x, y, z = p
        if view == "front":
            return x, y, z
        if view == "side":
            return -z, y, -x
        return x, z, y
    pts = [proj(p) for t in tris for p in t]
    xs = [p[0] for p in pts]
    ys = [p[1] for p in pts]
    lo, hi = min(min(xs), min(ys)), max(max(xs), max(ys))
    span = max(max(xs) - min(xs), max(ys) - min(ys)) or 1
    k = (size - 20) / span
    ox, oy = 10 - min(xs) * k, 10 - min(ys) * k
    img = Image.new("RGB", (size, size), (255, 255, 255))
    zbuf = {}
    draw = ImageDraw.Draw(img)
    order = sorted(tris, key=lambda t: -sum(proj(p)[2] for p in t) / 3)
    for t in order:
        a, b, c = (proj(p) for p in t)
        ux, uy, uz = b[0] - a[0], b[1] - a[1], b[2] - a[2]
        vx, vy, vz = c[0] - a[0], c[1] - a[1], c[2] - a[2]
        nx, ny, nz = uy * vz - uz * vy, uz * vx - ux * vz, ux * vy - uy * vx
        ln = math.sqrt(nx * nx + ny * ny + nz * nz) or 1
        shade = int(90 + 150 * abs(nz) / ln)
        draw.polygon([(p[0] * k + ox, p[1] * k + oy) for p in (a, b, c)], fill=(shade, shade, shade), outline=(60, 60, 60))
    # a 10 LDU grid tick scale
    draw.text((5, size - 14), "%.0f LDU wide" % span, fill=(200, 0, 0))
    return img


def main():
    cache, outdir, parts = sys.argv[1], sys.argv[2], sys.argv[3:]
    os.makedirs(cache, exist_ok=True)
    os.makedirs(outdir, exist_ok=True)
    ident = [[1, 0, 0], [0, 1, 0], [0, 0, 1]]
    for part in parts:
        tris = []
        for one in part.split("+"):                     # "a+b": parts drawn together at the same origin (a pair as assembled)
            flatten(cache, one + ".dat", ident, (0, 0, 0), tris)
        if not tris:
            print(part, "no geometry")
            continue
        ps = [p for t in tris for p in t]
        lo = [min(p[i] for p in ps) for i in range(3)]
        hi = [max(p[i] for p in ps) for i in range(3)]
        title = " + ".join(fetch(cache, one + ".dat").splitlines()[0][2:].strip() for one in part.split("+"))
        print(part, title, "x %.1f..%.1f y %.1f..%.1f z %.1f..%.1f" % (lo[0], hi[0], lo[1], hi[1], lo[2], hi[2]))
        sheet = Image.new("RGB", (1080, 380), (255, 255, 255))
        for i, view in enumerate(("front", "side", "top")):
            sheet.paste(render(tris, view), (i * 360, 0))
        ImageDraw.Draw(sheet).text((5, 365), part + " " + title + "  (front | side | top)", fill=(0, 0, 0))
        sheet.save(os.path.join(outdir, part + ".png"))


if __name__ == "__main__":
    main()
