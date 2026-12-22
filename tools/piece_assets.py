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
    text = (JAVA / "Moulds.java").read_text(encoding="utf-8") + (JAVA / "MoreMoulds.java").read_text(encoding="utf-8")
    return [dict(part=m[0], key=m[1], kind=m[2], w=int(m[3]), d=int(m[4]), plates=int(m[5]),
                 top=m[6] or ("NONE" if m[2] == "TILE" else "GRID"), body=m[7] or "BOX",
                 side=int(m[8] or 0)) for m in MOULD.findall(text)]


def hollow_flags():
    """From hollow_studs.txt: per part, whether its top studs and its side studs are open (LDraw y 0 is the top)."""
    out = {}
    for line in (ROOT / "src/main/resources/studworks/hollow_studs.txt").read_text(encoding="utf-8").splitlines():
        part, *nums = line.split()
        if part == "#":
            continue
        v = [float(x) for x in nums]
        ys = v[1::4]
        out[part] = (any(abs(y) < 0.5 for y in ys), any(y > 0.5 for y in ys))
    return out


HOLLOW = None


def hollow(part):
    global HOLLOW
    if HOLLOW is None:
        HOLLOW = hollow_flags()
    return HOLLOW.get(part, (False, False))


def dark_disc(cx, cy, cz, ax, rad, t=0.08):
    """A dark octagon (the second tint) on a face: a hole's or an open stud's inside, seen from outside."""
    dark = {"texture": "#plastic", "tintindex": 1}
    side = rad * 2 * math.tan(math.pi / 8)
    els = []
    for turned in (False, True):
        for a2, b2 in ((rad, side / 2), (side / 2, rad)):
            if ax == "y":
                e = {"from": [r(cx - a2), r(cy), r(cz - b2)], "to": [r(cx + a2), r(cy + t), r(cz + b2)]}
                rot = "y"
            elif ax in ("z", "-z"):
                z0, z1 = (cz, cz + t) if ax == "z" else (cz - t, cz)
                e = {"from": [r(cx - a2), r(cy - b2), r(z0)], "to": [r(cx + a2), r(cy + b2), r(z1)]}
                rot = "z"
            else:
                x0, x1 = (cx, cx + t) if ax == "x" else (cx - t, cx)
                e = {"from": [r(x0), r(cy - b2), r(cz - a2)], "to": [r(x1), r(cy + b2), r(cz + a2)]}
                rot = "x"
            e["faces"] = {f: dict(dark) for f in ("north", "south", "east", "west", "up", "down")}
            if turned:
                e["rotation"] = {"origin": [r(cx), r(cy), r(cz)], "axis": rot, "angle": 45}
            els.append(e)
    return els


# Moulds whose bodies are not one box (as MouldShapes.java): their names, and their item models' boxes in LDU (the
# piece's frame: x across, y up, z toward the front) with their studs as (x, y, z, axis) where axis is "y" (on top)
# or "z" (facing the front). Slanted and round faces are drawn at their true angles (never as steps).
def slope_boxes(hw, hd, run, angle=None, inverted=False, top=24.0, lip=4.0):
    """A slope for its icon: the back block, a slab lying on the slope's face at its true angle (item models take any
    angle in 26.3), and steps tucked under the slab to fill the wedge. Each box is (x0, y0, z0, x1, y1, z1) or, tilted,
    (x0, y0, z0, x1, y1, z1, (angle, origin)). {@code angle} is ignored (kept for old calls)."""
    back = hd - run
    rise = top - lip
    t = math.atan2(rise, run)
    length = math.hypot(run, rise)
    slab = 4.0
    sink = slab / math.cos(t)                        # how far below the face the slab's underside is, straight down
    if not inverted:
        boxes = [(-hw, 0, -hd, hw, top, back)] if back > -hd + 0.01 else []
        boxes.append((-hw, top - slab, back, hw, top, back + length, (math.degrees(t), (0, top, back))))
        steps = 12
        for k in range(steps):
            z0, z1 = back + run * k / steps, back + run * (k + 1) / steps
            y = top - rise * (k + 1) / steps - sink - 0.2
            if y > 0.5:
                boxes.append((-hw, 0, z0, hw, y, z1))
        return boxes
    # Inverted: the top block whole; underneath, flat at the back, then the slab sloping up to the front.
    boxes = ([(-hw, 0, -hd, hw, top, back)] if back > -hd + 0.01 else []) + [(-hw, top - lip, back, hw, top, hd)]
    boxes.append((-hw, 0, back, hw, slab, back + length, (-math.degrees(t), (0, 0, back))))
    steps = 12
    for k in range(steps):
        z0, z1 = back + run * k / steps, back + run * (k + 1) / steps
        y = rise * (k + 1) / steps + sink + 0.2
        if y < top - lip:
            boxes.append((-hw, y, z0, hw, top - lip, z1))
    return boxes


def band_range(poly, a, b):
    """The second coordinate's range of a convex polygon ((p, q) pairs) over p in [a, b]."""
    def clip(pts, v, above):
        out = []
        for i in range(len(pts)):
            p0, p1 = pts[i], pts[(i + 1) % len(pts)]
            in0 = p0[0] >= v - 1e-6 if above else p0[0] <= v + 1e-6
            in1 = p1[0] >= v - 1e-6 if above else p1[0] <= v + 1e-6
            if in0:
                out.append(p0)
            if in0 != in1:
                t = (v - p0[0]) / (p1[0] - p0[0])
                out.append((v, p0[1] + (p1[1] - p0[1]) * t))
        return out
    pts = clip(clip(list(poly), a, True), b, False)
    if not pts:
        return None
    return min(q for _, q in pts), max(q for _, q in pts)


def edge_slabs(poly):
    """A convex polygon's slanted edges ((p, q) pairs): (start p, start q, length, angle) with p increasing along each."""
    out = []
    n = len(poly)
    for i in range(n):
        (p0, q0), (p1, q1) = poly[i], poly[(i + 1) % n]
        if p1 < p0:
            p0, q0, p1, q1 = p1, q1, p0, q0
        dp, dq = p1 - p0, q1 - q0
        length = math.hypot(dp, dq)
        if length < 0.5 or abs(dq) < 1e-3 or abs(dp) < 1e-3:
            continue
        out.append((p0, q0, length, math.degrees(math.atan2(dq, dp))))
    return out


def prism_x(hw, profile, steps=16, cuts=()):
    """Icon boxes for a solid along x with outline profile ((z, y) pairs): bands across z, plus thin slabs on the
    slanted and curved edges at their angles (tilted about x). {@code cuts}: (z0, z1, y) where the underside is y up
    (a curved slope's raised back, as MouldShapes)."""
    zs = [z for z, _ in profile]
    z0, z1 = min(zs), max(zs)
    boxes = []
    for k in range(steps):
        a, b = z0 + (z1 - z0) * k / steps, z0 + (z1 - z0) * (k + 1) / steps
        rng = band_range(profile, a, b)
        if rng:
            m = (a + b) / 2
            lo = max([rng[0]] + [y for (c0, c1, y) in cuts if min(c0, c1) < m < max(c0, c1)])
            boxes.append((-hw, lo, a, hw, rng[1] - 0.8, b))
    for (pz, py, length, ang) in edge_slabs(profile):
        # A thin slab on the edge, tilted about x to its angle (it straddles the edge).
        boxes.append((-hw, py - 1.2, pz, hw, py + 1.2, pz + length, (-ang, (0, py, pz))))
    return boxes


def prism_y(y0, y1, outline, steps=16):
    """Icon boxes for an upright solid with outline seen from above ((x, z) pairs): bands across x, plus thin slabs on the
    slanted and round edges at their angles (turned about y)."""
    xs = [x for x, _ in outline]
    x0, x1 = min(xs), max(xs)
    boxes = []
    for k in range(steps):
        a, b = x0 + (x1 - x0) * k / steps, x0 + (x1 - x0) * (k + 1) / steps
        rng = band_range(outline, a, b)
        if rng and rng[1] - rng[0] > 1.6:
            boxes.append((a, y0, rng[0] + 0.8, b, y1, rng[1] - 0.8))
    for (px, pz, length, ang) in edge_slabs(outline):
        boxes.append((px, y0, pz - 1.2, px + length, y1, pz + 1.2, ("y", -ang, (px, y0, pz))))
    return boxes


def cone_boxes(parts, sides=8, segs=3):
    """Icon solids for round and tapered pieces, each part (y0, y1, r0, r1). A straight part is an octagon; a tapered
    one is a core of octagons with thin slabs lying on its eight slanted sides at their true angle (an Euler turn: about
    x by the slant, then about y to the side), each side cut in {@code segs} along the slant so the slabs follow the
    narrowing (after the user's look: stacked rings showed as steps)."""
    boxes = []
    for (y0, y1, r0, r1) in parts:
        boxes.append(("hull", y0, y1, max(r0, r1)))
        if abs(r0 - r1) < 1e-6:
            boxes.append(("oct", y0, y1, r0))
            continue
        t = 1.6
        h = y1 - y0
        theta = math.atan2(r0 - r1, h)
        # the core: octagons just inside the slabs
        n = 6
        for k in range(n):
            ya, yb = y0 + h * k / n, y0 + h * (k + 1) / n
            rr = r0 + (r1 - r0) * (k + 1) / n - t / math.cos(theta)
            if rr > 0.3:
                boxes.append(("oct", ya, yb, rr))
        tan = math.tan(math.pi / sides)
        for i in range(sides):
            phi = 2 * math.pi * i / sides
            for j in range(segs):
                fa, fb = j / segs, (j + 1) / segs
                fm = (fa + fb) / 2
                rm, ym = r0 + (r1 - r0) * fm, y0 + h * fm
                seg_len = math.hypot(h, r0 - r1) / segs
                width = 2 * rm * tan
                boxes.append(("slab", phi, -theta, rm, ym, width, seg_len, t))
    return boxes


def euler_slab(phi, ax, rm, ym, width, length, t):
    """A slab whose outer face lies on a cone side: its box in the frame before the turn, and the turn (x then y,
    about the axis point (0, 0, 0)). Returns (x0, y0, z0, x1, y1, z1, ("e", ax_deg, phi_deg, (0, 0, 0)))."""
    cx_, sx = math.cos(ax), math.sin(ax)
    cy_, sy = math.cos(phi), math.sin(phi)
    # R = Ry(phi) Rx(ax); its columns are where the box's x, y, z axes go
    Rx = [[1, 0, 0], [0, cx_, -sx], [0, sx, cx_]]
    Ry = [[cy_, 0, sy], [0, 1, 0], [-sy, 0, cy_]]
    R = [[sum(Ry[a][k] * Rx[k][b] for k in range(3)) for b in range(3)] for a in range(3)]
    nrm = [R[a][2] for a in range(3)]
    c = [rm * sy - nrm[0] * t / 2, ym - nrm[1] * t / 2, rm * cy_ - nrm[2] * t / 2]
    loc = [sum(R[k][a] * c[k] for k in range(3)) for a in range(3)]   # R^T c
    return (loc[0] - width / 2, loc[1] - length / 2, loc[2] - t / 2, loc[0] + width / 2, loc[1] + length / 2, loc[2] + t / 2,
            ("e", math.degrees(ax), math.degrees(phi), (0.0, 0.0, 0.0)))


def ld_outline(xz, cx=0.0, cz=0.0):
    """LDraw (x, z) pairs about (cx, cz) into the mod's (x, z) (LDraw's z is our -z)."""
    return [(xz[i] - cx, -(xz[i + 1] - cz)) for i in range(0, len(xz), 2)]


def arc_pts(cx, cz, r, a0, a1, n):
    out = []
    for k in range(n + 1):
        a = math.radians(a0 + (a1 - a0) * k / n)
        out += [cx + r * math.cos(a), cz + r * math.sin(a)]
    return out


def grid_studs(w, d, outline, y, margin=6.0):
    out = []
    for i in range(w):
        for j in range(d):
            x, z = -w * 10 + 10 + i * 20, -d * 10 + 10 + j * 20
            n = len(outline)
            cx = sum(p for p, _ in outline) / n
            cz = sum(q for _, q in outline) / n
            ok = True
            for k in range(n):
                (ax, az), (bx, bz) = outline[k], outline[(k + 1) % n]
                ex, ez = bx - ax, bz - az
                L = math.hypot(ex, ez)
                if L < 1e-4:
                    continue
                nx, nz = ez / L, -ex / L
                if (cx - ax) * nx + (cz - az) * nz < 0:
                    nx, nz = -nx, -nz
                if (x - ax) * nx + (z - az) * nz < margin:
                    ok = False
                    break
            if ok:
                out.append((x, y, z, "y"))
    return out


def corner_boxes(h):
    return [(-20, 0, 0, 20, h, 20), (-20, 0, -20, 0, h, 0)]


def plate_box(w, d, h=8):
    return [(-w * 10, 0, -d * 10, w * 10, h, d * 10)]


def circle_zy(r, n=16):
    """A circle's outline ((z, y) pairs about the axis), as MouldShapes.circle."""
    return [(r * math.cos(2 * math.pi * (i + 0.5) / n), r * math.sin(2 * math.pi * (i + 0.5) / n)) for i in range(n)]


def technic_icon(n, xs):
    """A Technic brick: the brick, and a dark hole on its front for each pin hole (holes run front to back)."""
    return [(-n * 10, 0, -10, n * 10, 24, 10)] + [("hole", x, 14, 10, "z", 6) for x in xs]


def beam_icon(n):
    """A studless beam lying flat along z: its outline seen from above, round ends, dark holes on top."""
    end = (n - 1) * 10.0
    pts = [(9 * math.cos(math.pi * i / 8), end + 9 * math.sin(math.pi * i / 8)) for i in range(9)]
    pts += [(9 * math.cos(math.pi + math.pi * i / 8), -end + 9 * math.sin(math.pi + math.pi * i / 8)) for i in range(9)]
    return prism_y(0, 20, pts, steps=max(8, 4 * n)) + [("hole", 0, 20, -end + 20 * i, "y", 6) for i in range(n)]


def cyl_x(a, b, r, sides=16, cy=0.0, cz=0.0):
    """A cylinder along x from a to b, radius r, about (cy, cz), as a closed ring of thin slabs, one per side, each
    turned about x to its side's true angle (multiples of 22.5 degrees: a quarter turn by swapping axes, the rest a turn
    of at most 45, so the older versions' item models can take it too). No bands, no ribs (after the user's look)."""
    return ring_x(a, b, cy, cz, max(0.0, r - min(2.4, r * 0.6)), r, -1, sides) + [("bbox", a, cy - r, cz - r, b, cy + r, cz + r)]


def cyl_y(y0, y1, r, cx=0.0, cz=0.0, sides=16):
    """A cylinder standing up from y0 to y1, radius r, about (cx, cz): slabs turned about y (as cyl_x)."""
    return ring_y(y0, y1, cx, cz, max(0.0, r - min(2.4, r * 0.6)), r, -1, sides) + [("bbox", cx - r, y0, cz - r, cx + r, y1, cz + r)]


def _quarter(ang):
    k = int(round(ang / 90.0)) % 4
    return k, ang - 90.0 * round(ang / 90.0)


def ring_x(a, b, cy, cz, rin, rout, open_deg=-1, sides=16):
    """A ring along x from a to b about (cy, cz): one slab per 22.5 degrees (0 toward +z, 90 up), those within 50 degrees
    of {@code open_deg} left out (a clip's opening; -1 for none). Each slab turned about x to its true angle."""
    w = 2 * rout * math.tan(math.pi / sides) + 0.05
    out = []
    for i in range(sides):
        ang = 360.0 * i / sides
        if open_deg >= 0 and abs((ang - open_deg + 540) % 360 - 180) < 50:
            continue
        k, rest = _quarter(ang)
        if k == 0:
            box = (a, cy - w / 2, cz + rin, b, cy + w / 2, cz + rout)
        elif k == 1:
            box = (a, cy + rin, cz - w / 2, b, cy + rout, cz + w / 2)
        elif k == 2:
            box = (a, cy - w / 2, cz - rout, b, cy + w / 2, cz - rin)
        else:
            box = (a, cy - rout, cz - w / 2, b, cy - rin, cz + w / 2)
        out.append(box + ((rest, (0, cy, cz)),) if abs(rest) > 1e-6 else box)
    return out


def ring_y(y0, y1, cx, cz, rin, rout, open_deg=-1, sides=16):
    """A ring standing up from y0 to y1 about (cx, cz): 0 degrees toward +x, 90 toward +z (as ring_x, turned about y)."""
    w = 2 * rout * math.tan(math.pi / sides) + 0.05
    out = []
    for i in range(sides):
        ang = 360.0 * i / sides
        if open_deg >= 0 and abs((ang - open_deg + 540) % 360 - 180) < 50:
            continue
        k, rest = _quarter(ang)
        if k == 0:
            box = (cx + rin, y0, cz - w / 2, cx + rout, y1, cz + w / 2)
        elif k == 1:
            box = (cx - w / 2, y0, cz + rin, cx + w / 2, y1, cz + rout)
        elif k == 2:
            box = (cx - rout, y0, cz - w / 2, cx - rin, y1, cz + w / 2)
        else:
            box = (cx - w / 2, y0, cz - rout, cx + w / 2, y1, cz - rin)
        out.append(box + (("y", rest, (cx, y0, cz)),) if abs(rest) > 1e-6 else box)
    return out


def clip_icon(w, d, rings, top="grid", necks=()):
    """A plate (or tile) with clip rings: rings as (axis, x, y, z, rout, open); necks as boxes."""
    hw, hd = w * 10.0, d * 10.0
    out = [(-hw, 0, -hd, hw, 8, hd)] + list(necks)
    for (ax, x, y, z, rout, op) in rings:
        out += ring_x(x - 4, x + 4, y, z, 4.2, rout, op) if ax == "x" else ring_y(y - 4, y + 4, x, z, 4.2, rout, op)
    return out


def plate_studs(w, d, y=8):
    return [(-w * 10 + 10 + 20 * i, y, -d * 10 + 10 + 20 * j, "y") for i in range(w) for j in range(d)]


def shaft_icon(segs):
    """A pin or axle along x: round segments (P) as a cylinder, axle segments (A) as a cross."""
    n = len(segs)
    x0 = -n * 10.0
    out = []
    i = 0
    while i < n:
        j = i
        while j < n and segs[j] == segs[i]:
            j += 1
        a, b = x0 + i * 20, x0 + j * 20
        out += cyl_x(a, b, 6) if segs[i] == "P" else [(a, -2, -6, b, 2, 6), (a, -6, -2, b, 6, 2)]
        i = j
    return out


def joiner_icon(n, r, flange=0.0, cross=False):
    """A round joiner along x with its holes along its axis (dark holes at its ends)."""
    h = n * 10.0
    out = cyl_x(-h, -h + 2, flange) + cyl_x(-h + 2, h - 2, r) + cyl_x(h - 2, h, flange) if flange else cyl_x(-h, h, r)
    return out + [("hole", -h, 0, 0, "-x", 6), ("hole", h, 0, 0, "x", 6)]


SPECIAL = {
    "slope_45_2x3": ("2x3 Slope 45", slope_boxes(30, 20, 20), [(x, 24, -10, "y") for x in (-20, 0, 20)]),
    "slope_45_2x4": ("2x4 Slope 45", slope_boxes(40, 20, 20), [(x, 24, -10, "y") for x in (-30, -10, 10, 30)]),
    "slope_33_3x1": ("3x1 Slope 33", slope_boxes(10, 30, 40, 22.5), [(0, 24, -20, "y")]),
    "slope_65_2x1x2": ("2x1x2 Slope 65", slope_boxes(10, 20, 20, top=48), [(0, 48, -10, "y")]),
    "slope_65_2x2x2": ("2x2x2 Slope 65", slope_boxes(20, 20, 20, top=48), [(-10, 48, -10, "y"), (10, 48, -10, "y")]),
    "slope_75_2x1x3": ("2x1x3 Slope 75", slope_boxes(10, 20, 20, top=72, lip=0), [(0, 72, -10, "y")]),
    "slope_inv_33_3x2": ("3x2 Inverted Slope 33", slope_boxes(20, 30, 40, inverted=True, lip=3),
                         [(x, 24, z, "y") for x in (-10, 10) for z in (-20, 0, 20)]),
    "slope_30_1x2": ("1x2 Slope 30", slope_boxes(20, 10, 20, top=16), []),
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
    "curved_2x1": ("2x1 Curved Slope", prism_x(10, [(-20, 0), (20, 0), (20, 4), (14.4, 7.5), (8.3, 10.5), (1.6, 12.9), (-5.4, 14.6), (-12.6, 15.7), (-20, 16)], cuts=[(-20, 0, 8)]), []),
    "curved_2x2": ("2x2 Curved Slope", prism_x(20, [(-20, 0), (20, 0), (20, 4), (14.4, 7.5), (8.3, 10.5), (1.6, 12.9), (-5.4, 14.6), (-12.6, 15.7), (-20, 16)], cuts=[(-20, 0, 8)]), []),
    "curved_3x1": ("3x1 Curved Slope", prism_x(10, [(-30, 0), (30, 0), (30, 4), (21.7, 9.9), (12.4, 14.9), (2.5, 18.8), (-8, 21.7), (-18.9, 23.4), (-30, 24)], cuts=[(-30, -10, 8)]), []),
    "curved_4x1": ("4x1 Curved Slope", prism_x(10, [(-40, 0), (40, 0), (40, 4), (21.2, 12.6), (1.4, 18.9), (-19.1, 22.7), (-40, 24)], cuts=[(-20, 0, 8), (-40, -20, 16)]), []),
    "curved_4x1_double": ("4x1 Double Curved Slope", prism_x(10, [(-40, 0), (40, 0), (40, 4), (28.3, 10.5), (14.6, 14.6), (0, 16), (-14.6, 14.6), (-28.3, 10.5), (-40, 4)], cuts=[(-20, 20, 8)]), []),
    "curved_top_1x2": ("1x2 Brick with Curved Top", prism_x(20, [(-10, 0), (10, 0), (10, 4), (8.5, 11.7), (4.1, 18.1), (-2.3, 22.5), (-10, 24)]), []),
    "slope_18_4x1": ("4x1 Slope 18", slope_boxes(10, 40, 60), [(0, 24, -30, "y")]),
    "slope_18_4x2": ("4x2 Slope 18", slope_boxes(20, 40, 60), [(-10, 24, -30, "y"), (10, 24, -30, "y")]),
    "slope_33_3x4": ("3x4 Slope 33", slope_boxes(40, 30, 40), [(x, 24, -20, "y") for x in (-30, -10, 10, 30)]),
    "slope_75_2x2x3": ("2x2x3 Slope 75", slope_boxes(20, 20, 20, top=72, lip=0), [(-10, 72, -10, "y"), (10, 72, -10, "y")]),
    "slope_18_2x1": ("2x1 Slope 18", prism_x(10, [(-20, 0), (20, 0), (20, 4), (-11, 13.3), (-20, 16)]), []),
    "wedge_3x2_right": ("3x2 Wedge Plate (Right)", prism_y(0, 8, ld_outline([-20, 30, 0, -30, 20, -30, 20, 30])), [(10.0, 8, 20.0, 'y'), (10.0, 8, -0.0, 'y'), (10.0, 8, -20.0, 'y')]),
    "wedge_3x2_left": ("3x2 Wedge Plate (Left)", prism_y(0, 8, ld_outline([20, 30, -20, 30, -20, -30, 0, -30])), [(-10.0, 8, 20.0, 'y'), (-10.0, 8, -0.0, 'y'), (-10.0, 8, -20.0, 'y')]),
    "wedge_4x2_right": ("4x2 Wedge Plate (Right)", prism_y(0, 8, ld_outline([20, 40, 20, -40, 0, -40, -20, 40])), [(10.0, 8, 30.0, 'y'), (10.0, 8, 10.0, 'y'), (10.0, 8, -10.0, 'y'), (10.0, 8, -30.0, 'y')]),
    "wedge_4x2_left": ("4x2 Wedge Plate (Left)", prism_y(0, 8, ld_outline([-20, 40, -20, -40, 0, -40, 20, 40])), [(-10.0, 8, 30.0, 'y'), (-10.0, 8, 10.0, 'y'), (-10.0, 8, -10.0, 'y'), (-10.0, 8, -30.0, 'y')]),
    "wedge_2x4": ("2x4 Wedge Plate", prism_y(0, 8, ld_outline([38.5, 20, -38.5, 20, -38.5, 17, -20, -20, 20, -20, 38.5, 17])), [(-10.0, 8, 10.0, 'y'), (10.0, 8, 10.0, 'y'), (-10.0, 8, -10.0, 'y'), (10.0, 8, -10.0, 'y')]),
    "wedge_2x2_right": ("2x2 Wedge Plate (Right)", prism_y(0, 8, ld_outline([0, -20, 20, -20, 20, 20, -18.5, 20, -18.5, 17])), [(10.0, 8, 10.0, 'y'), (10.0, 8, -10.0, 'y')]),
    "wedge_2x2_left": ("2x2 Wedge Plate (Left)", prism_y(0, 8, ld_outline([0, -20, -20, -20, -20, 20, 18.5, 20, 18.5, 17])), [(-10.0, 8, 10.0, 'y'), (-10.0, 8, -10.0, 'y')]),
    "plate_2x2_cut_corner": ("2x2 Plate with Cut Corner", prism_y(0, 8, ld_outline([-20, -20, 0, -20, 20, 0, 20, 20, -20, 20])), [(10.0, 8, -10.0, 'y'), (-10.0, 8, -10.0, 'y'), (-10.0, 8, 10.0, 'y')]),
    "plate_3x3_cut_corner": ("3x3 Plate with Cut Corner", prism_y(0, 8, ld_outline([-30, -30, -10, -30, 30, 10, 30, 30, -30, 30])), [(20.0, 8, -20.0, 'y'), (-20.0, 8, 20.0, 'y'), (-20.0, 8, -0.0, 'y'), (0.0, 8, -0.0, 'y'), (-20.0, 8, -20.0, 'y'), (0.0, 8, -20.0, 'y')]),
    "plate_3x6_cut_corners": ("3x6 Plate with Cut Corners", prism_y(0, 8, ld_outline([-60, 10, -20, -30, 20, -30, 60, 10, 60, 30, -60, 30])), [(50.0, 8, -20.0, 'y'), (-50.0, 8, -20.0, 'y'), (-10.0, 8, 20.0, 'y'), (10.0, 8, 20.0, 'y'), (10.0, 8, -0.0, 'y'), (30.0, 8, -0.0, 'y'), (10.0, 8, -20.0, 'y'), (30.0, 8, -20.0, 'y'), (-10.0, 8, -0.0, 'y'), (-30.0, 8, -0.0, 'y'), (-10.0, 8, -20.0, 'y'), (-30.0, 8, -20.0, 'y')]),
    "tile_round_1x1_quarter": ("1x1 Quarter Round Tile", prism_y(0, 8, ld_outline([-10, 10] + arc_pts(-10, 10, 20, 0, -90, 8))), []),
    "tile_round_1x1_half": ("1x1 Half Round Tile", prism_y(0, 8, ld_outline([-10, 10, 10, 10] + arc_pts(0, 0, 9.5, 0, -180, 10))), []),
    "tile_round_1x2_half": ("1x2 Half Round Tile", prism_y(0, 8, ld_outline(arc_pts(0, 10, 20, 0, -180, 14))), []),
    "plate_round_corner_3x3": ("3x3 Round Corner Plate", prism_y(0, 8, ld_outline([-10, -10, 50, -10, 50, 10] + arc_pts(10, 10, 40, 0, 90, 10) + [10, 50, -10, 50], 20, 20)), "grid:3:3"),
    "plate_round_corner_4x4": ("4x4 Round Corner Plate", prism_y(0, 8, ld_outline([-40, 40] + arc_pts(-40, 40, 80, -90, 0, 14))), "grid:4:4"),
    "plate_round_half_4x8": ("4x8 Half Round Plate", prism_y(0, 8, ld_outline(arc_pts(0, 40, 80, 0, -180, 18))), "grid:8:4"),
    "plate_round_4x4": ("4x4 Round Plate", cone_boxes([(0, 8, 40, 40)]), "round:40:8"),
    "plate_round_6x6": ("6x6 Round Plate", cone_boxes([(0, 8, 60, 60)]), "round:60:8"),
    "brick_round_4x4": ("4x4 Round Brick", cone_boxes([(0, 24, 40, 40)]), "round:40:24"),
    "tile_round_3x3": ("3x3 Round Tile", cone_boxes([(0, 8, 30, 30)]), []),
    "cone_1x1": ("1x1 Cone", cone_boxes([(0, 24, 10, 6)]), [(0, 24, 0, "y")]),
    "cone_2x2x2": ("2x2x2 Cone", cone_boxes([(0, 4, 20, 20), (4, 36, 16, 8), (36, 48, 8, 8)]), [(0, 48, 0, "y")]),
    "cone_3x3x2": ("3x3x2 Cone", cone_boxes([(0, 8, 30, 30), (8, 48, 30, 20)]), [(x, 48, z, "y") for x in (-10, 10) for z in (-10, 10)]),
    "bracket_1x1_2x1_down": ("1x1 - 2x1 Bracket (Down)", [(-10, 0, -10, 10, 8, 10), (-10, -32, 10, 10, 8, 14)], [(0, 8, 0, "y"), (0, -2, 14, "z"), (0, -22, 14, "z")]),
    "bracket_1x2_1x4": ("1x2 - 1x4 Bracket", [(-40, 0, -10, 40, 8, 10), (-40, -12, 10, 40, 8, 14)], [(-10, 8, 0, "y"), (10, 8, 0, "y")] + [(x, -2, 14, "z") for x in (-30, -10, 10, 30)]),
    "bracket_1x2_2x4": ("1x2 - 2x4 Bracket", [(-20, 0, -10, 20, 8, 10), (-40, -28, 10, 40, 8, 14)], [(-10, 8, 0, "y"), (10, 8, 0, "y")] + [(x, y, 14, "z") for x in (-30, -10, 10, 30) for y in (-2, -22)]),
    "bracket_2x2_2x2_up": ("2x2 - 2x2 Bracket (Up)", [(-20, 0, -20, 20, 8, 20), (-20, 0, 20, 20, 48, 28)], [(x, 8, z, "y") for x in (-10, 10) for z in (-10, 10)] + [(x, y, 28, "z") for x in (-10, 10) for y in (18, 38)]),
    "brick_1x1x5": ("1x1x5 Brick", plate_box(1, 1, 120), [(0, 120, 0, "y")]),
    "brick_1x2x5": ("1x2x5 Brick", plate_box(2, 1, 120), [(-10, 120, 0, "y"), (10, 120, 0, "y")]),
    "brick_2x2x3": ("2x2x3 Brick", plate_box(2, 2, 72), [(x, 72, z, "y") for x in (-10, 10) for z in (-10, 10)]),
    "brick_1x2x3": ("1x2x3 Brick", plate_box(2, 1, 72), [(-10, 72, 0, "y"), (10, 72, 0, "y")]),
    "brick_1x2x5_side_studs": ("1x2x1 2/3 Brick with 4 Side Studs", plate_box(2, 1, 40),
                               [(-10, 40, 0, "y"), (10, 40, 0, "y")] + [(x, y, 10, "z") for x in (-10, 10) for y in (10, 30)]),
    "slope_45_2x2": ("2x2 Slope 45", slope_boxes(20, 20, 20), [(-10, 24, -10, "y"), (10, 24, -10, "y")]),
    "slope_45_2x1": ("2x1 Slope 45", slope_boxes(10, 20, 20), [(0, 24, -10, "y")]),
    "slope_33_3x2": ("3x2 Slope 33", slope_boxes(20, 30, 40, 22.5), [(-10, 24, -20, "y"), (10, 24, -20, "y")]),
    "slope_inv_45_2x2": ("2x2 Inverted Slope 45", slope_boxes(20, 20, 20, 45, True),
                         [(x, 24, z, "y") for x in (-10, 10) for z in (-10, 10)]),
    "slope_inv_45_2x1": ("2x1 Inverted Slope 45", slope_boxes(10, 20, 20, 45, True),
                         [(0, 24, z, "y") for z in (-10, 10)]),
    "cheese_slope": ("1x1 Cheese Slope", slope_boxes(10, 10, 20, top=16), []),
    "bracket_1x2_1x2_down": ("1x2 - 1x2 Bracket (Down)", [(-20, 0, -10, 20, 8, 10), (-20, -32, 10, 20, 8, 14)],
                             [(-10, 8, 0, "y"), (10, 8, 0, "y"), (-10, -2, 14, "z"), (10, -2, 14, "z")]),
    "bracket_1x2_1x2_up": ("1x2 - 1x2 Bracket (Up)", [(-20, 0, -10, 20, 8, 10), (-20, 0, 10, 20, 20, 14)],
                           [(-10, 8, 0, "y"), (10, 8, 0, "y"), (-10, 10, 14, "z"), (10, 10, 14, "z")]),
    "bracket_1x2_2x2_down": ("1x2 - 2x2 Bracket (Down)", [(-20, 0, -10, 20, 8, 10), (-20, -32, 10, 20, 8, 14)],
                             [(-10, 8, 0, "y"), (10, 8, 0, "y"), (-10, -2, 14, "z"), (10, -2, 14, "z"), (-10, -22, 14, "z"), (10, -22, 14, "z")]),
    "technic_1x1": ("1x1 Technic Brick with Hole", technic_icon(1, [0]), [(x, 24, 0, "y") for x in range(-0, 1, 20)]),
    "technic_1x2": ("1x2 Technic Brick with Hole", technic_icon(2, [0]), [(x, 24, 0, "y") for x in range(-10, 11, 20)]),
    "technic_1x2_two_holes": ("1x2 Technic Brick with 2 Holes", technic_icon(2, [-10, 10]), [(x, 24, 0, "y") for x in range(-10, 11, 20)]),
    "technic_1x4": ("1x4 Technic Brick", technic_icon(4, [-20, 0, 20]), [(x, 24, 0, "y") for x in range(-30, 31, 20)]),
    "technic_1x6": ("1x6 Technic Brick", technic_icon(6, [-40, -20, 0, 20, 40]), [(x, 24, 0, "y") for x in range(-50, 51, 20)]),
    "technic_1x8": ("1x8 Technic Brick", technic_icon(8, [-60, -40, -20, 0, 20, 40, 60]), [(x, 24, 0, "y") for x in range(-70, 71, 20)]),
    "technic_1x10": ("1x10 Technic Brick", technic_icon(10, [-80, -60, -40, -20, 0, 20, 40, 60, 80]), [(x, 24, 0, "y") for x in range(-90, 91, 20)]),
    "technic_1x12": ("1x12 Technic Brick", technic_icon(12, [-100, -80, -60, -40, -20, 0, 20, 40, 60, 80, 100]), [(x, 24, 0, "y") for x in range(-110, 111, 20)]),
    "technic_1x16": ("1x16 Technic Brick", technic_icon(16, [-140, -120, -100, -80, -60, -40, -20, 0, 20, 40, 60, 80, 100, 120, 140]), [(x, 24, 0, "y") for x in range(-150, 151, 20)]),
    "beam_1": ("Technic Beam 1", beam_icon(1), []),
    "beam_3": ("Technic Beam 3", beam_icon(3), []),
    "beam_5": ("Technic Beam 5", beam_icon(5), []),
    "beam_7": ("Technic Beam 7", beam_icon(7), []),
    "beam_9": ("Technic Beam 9", beam_icon(9), []),
    "beam_11": ("Technic Beam 11", beam_icon(11), []),
    "beam_13": ("Technic Beam 13", beam_icon(13), []),
    "beam_15": ("Technic Beam 15", beam_icon(15), []),
    "pin": ("Technic Pin", shaft_icon("PP"), []),
    "pin_long": ("Technic Pin 3L", shaft_icon("PPP"), []),
    "axle_pin": ("Technic Axle Pin", shaft_icon("AP"), []),
    "axle_2": ("Technic Axle 2", shaft_icon("AA"), []),
    "axle_3": ("Technic Axle 3", shaft_icon("AAA"), []),
    "axle_4": ("Technic Axle 4", shaft_icon("AAAA"), []),
    "axle_5": ("Technic Axle 5", shaft_icon("AAAAA"), []),
    "axle_6": ("Technic Axle 6", shaft_icon("AAAAAA"), []),
    "axle_7": ("Technic Axle 7", shaft_icon("AAAAAAA"), []),
    "axle_8": ("Technic Axle 8", shaft_icon("AAAAAAAA"), []),
    "axle_10": ("Technic Axle 10", shaft_icon("AAAAAAAAAA"), []),
    "axle_12": ("Technic Axle 12", shaft_icon("AAAAAAAAAAAA"), []),
    "bush": ("Technic Bush", joiner_icon(1, 6.5, 9, True), []),
    "axle_joiner": ("Technic Axle Joiner", joiner_icon(2, 8, cross=True), []),
    "pin_joiner": ("Technic Pin Joiner", joiner_icon(2, 8), []),
    "bar_3": ("Bar 3L", cyl_y(0, 60, 4), []),
    "bar_4": ("Bar 4L", cyl_y(0, 80, 4), []),
    "bar_6_stop": ("Bar 6L with Stop", cyl_y(0, 18, 4) + cyl_y(18, 25.5, 6) + cyl_y(25.5, 120.5, 4), []),
    "plate_1x1_clip": ("1x1 Plate with Clip", clip_icon(1, 1, [("x", 0, 6, 18, 7.4, 0)], necks=[(-4, 2, 10, 4, 8, 11.6)]), plate_studs(1, 1)),
    "plate_1x2_two_clips": ("1x2 Plate with 2 Clips", clip_icon(2, 1, [("x", -10, 6, 18, 7.4, 0), ("x", 10, 6, 18, 7.4, 0)],
                                                                 necks=[(-14, 2, 10, -6, 8, 11.6), (6, 2, 10, 14, 8, 11.6)]), plate_studs(2, 1)),
    "plate_1x2_clip_side": ("1x2 Plate with Clip on Side", clip_icon(2, 1, [("x", 0, 6, 18, 7.4, 0)], necks=[(-4, 2, 10, 4, 8, 11.6)]), plate_studs(2, 1)),
    "plate_1x1_clip_vertical": ("1x1 Plate with Vertical Clip", clip_icon(1, 1, [("y", 0, 4, 18, 7.4, 90)], necks=[(-4, 0, 10, 4, 8, 11.6)]), plate_studs(1, 1)),
    "plate_1x2_clip_end": ("1x2 Plate with Clip on End", clip_icon(1, 2, [("x", 0, 6, -30, 7.4, 180)], necks=[(-4, 2, -23.6, 4, 8, -20)]), plate_studs(1, 2)),
    "plate_1x2_top_clip": ("1x2 Plate with Clip on Top", clip_icon(1, 2, [("x", 0, 14, -10, 7.5, 90)], necks=[(-4, 8, -13, 4, 10.5, -7)]), [(0, 8, 10, "y")]),
    "tile_1x1_clip": ("1x1 Tile with Clip", clip_icon(1, 1, [("x", 0, 14, 0, 7.5, 90)], necks=[(-4, 8, -3, 4, 10.5, 3)]), []),
    "plate_1x1_clip_ring": ("1x1 Plate with Ring", clip_icon(1, 1, [("x", 0, 6, 20, 8, -1)], necks=[(-4, 2, 10, 4, 8, 13)]), plate_studs(1, 1)),
    "plate_1x2_handle": ("1x2 Plate with Handle", [(-20, 0, -10, 20, 8, 10), (-20, 0, 10, -14, 12, 26), (14, 0, 10, 20, 12, 26)]
                         + cyl_x(-14, 14, 4, cy=6, cz=20), plate_studs(2, 1)),
    "plate_1x2_handle_free": ("1x2 Plate with Free Handle", [(-20, 0, -10, 20, 8, 10), (-12, 0, 10, -6, 12, 26), (6, 0, 10, 12, 12, 26)]
                              + cyl_x(-20, 20, 4, cy=6, cz=20), plate_studs(2, 1)),
    "plate_1x1_round_handle": ("1x1 Round Plate with Handle", cone_boxes([(0, 8, 10, 10)]) + [(-10, 0, 10, -4, 12, 26), (4, 0, 10, 10, 12, 26)]
                               + cyl_x(-4, 4, 4, cy=6, cz=20), [(0, 8, 0, "y")]),
    "plate_1x2_handle_end": ("1x2 Plate with Handle on End", [(-10, 0, -20, 10, 8, 20), (-10, 0, -36, -4, 12, -20), (4, 0, -36, 10, 12, -20)]
                             + cyl_x(-4, 4, 4, cy=6, cz=-30), plate_studs(1, 2)),
    "round_plate_1x1_bar": ("1x1 Round Plate with Bar", cone_boxes([(0, 8, 10, 10)]) + cyl_x(8, 30, 4, cy=6, cz=0), [(0, 8, 0, "y")]),
    "plate_1x2_bar_up": ("1x2 Plate with Bar Up", [(-20, 0, -10, 20, 8, 10), (-4, 0, 10, 4, 8, 17)] + cyl_y(0, 24, 4, cx=0, cz=20), plate_studs(2, 1)),
    "plate_1x2_rounded": ("1x2 Rounded Plate with Open Studs", prism_y(0, 8, [(10 + 10 * math.cos(-math.pi / 2 + math.pi * i / 8), 10 * math.sin(-math.pi / 2 + math.pi * i / 8)) for i in range(9)]
                                                                     + [(-10 + 10 * math.cos(math.pi / 2 + math.pi * i / 8), 10 * math.sin(math.pi / 2 + math.pi * i / 8)) for i in range(9)]),
                          [(-10, 8, 0, "y"), (10, 8, 0, "y")]),
    "brick_1x1_clip_vertical": ("1x1 Brick with Vertical Clip", [(-10, 0, -10, 10, 24, 10), (-4, 8, 10, 4, 16, 11.6)] + ring_y(8, 16, 0, 18, 4.2, 7.4, 90), [(0, 24, 0, "y")]),
    "tile_round_1x1_bar": ("1x1 Round Tile with Bar", cone_boxes([(0, 8, 10, 10)]) + cyl_y(8, 16, 4), []),
}


def special_model(m):
    """An item model from SPECIAL: its boxes and studs, scaled to fit the 16 px frame."""
    _, boxes, studs = SPECIAL[m["key"]]
    if isinstance(studs, str) and studs.startswith("grid:"):
        w, d = map(int, studs.split(":")[1:])
        outline = None
        studs = grid_studs(w, d, SHAPE_OUTLINES[m["key"]], 8)
    elif isinstance(studs, str) and studs.startswith("round:"):
        rr, hh = map(float, studs.split(":")[1:])
        n = round(rr / 10)
        studs = [(-rr + 10 + i * 20, hh, -rr + 10 + j * 20, "y") for i in range(n) for j in range(n)
                 if math.hypot(-rr + 10 + i * 20, -rr + 10 + j * 20) <= rr - 6]
    boxes = [euler_slab(*b[1:]) if b[0] == "slab" else b for b in boxes]
    plain = [b for b in boxes if not isinstance(b[0], str) and len(b) == 6] + [b[1:] for b in boxes if b[0] == "bbox"]
    plain += [(-b[3], b[1], -b[3], b[3], b[2], b[3]) for b in boxes if b[0] in ("oct", "hull")]
    lo = [min(b[i] for b in plain) for i in range(3)]
    hi = [max(b[i + 3] for b in plain) for i in range(3)]
    size = max(hi[0] - lo[0], hi[2] - lo[2], hi[1] - lo[1] + 4)
    k = 14.0 / size                                  # LDU to px
    off = [8 - (lo[0] + hi[0]) / 2 * k, (16 - (hi[1] - lo[1] + 4) * k) / 2 - lo[1] * k, 8 - (lo[2] + hi[2]) / 2 * k]
    face = {"texture": "#plastic", "tintindex": 0}
    els = []
    top_open, side_open = hollow(m["part"])
    if top_open or side_open:
        tip = {"y": (0, 4, 0), "z": (0, 0, 4), "-z": (0, 0, -4), "x": (4, 0, 0), "-x": (-4, 0, 0)}
        boxes = list(boxes) + [("hole", x + tip[ax][0], y + tip[ax][1], z + tip[ax][2], ax, 4) for (x, y, z, ax) in studs
                               if (ax == "y" and top_open) or (ax != "y" and side_open)]
    dark = {"texture": "#plastic", "tintindex": 1}
    for b in boxes:
        if b[0] in ("hull", "bbox"):
            continue
        if b[0] == "hole":
            _, hx, hy, hz, ax, hr = b
            cx, cy, cz, rad = hx * k + off[0], hy * k + off[1], hz * k + off[2], hr * k
            t = 0.08
            side = rad * 2 * math.tan(math.pi / 8)
            for turned in (False, True):
                for a2, b2 in ((rad, side / 2), (side / 2, rad)):
                    if ax == "y":
                        e = {"from": [r(cx - a2), r(cy), r(cz - b2)], "to": [r(cx + a2), r(cy + t), r(cz + b2)]}
                        rot = "y"
                    elif ax in ("z", "-z"):
                        z0, z1 = (cz, cz + t) if ax == "z" else (cz - t, cz)
                        e = {"from": [r(cx - a2), r(cy - b2), r(z0)], "to": [r(cx + a2), r(cy + b2), r(z1)]}
                        rot = "z"
                    else:
                        x0, x1 = (cx, cx + t) if ax == "x" else (cx - t, cx)
                        e = {"from": [r(x0), r(cy - b2), r(cz - a2)], "to": [r(x1), r(cy + b2), r(cz + a2)]}
                        rot = "x"
                    e["faces"] = {f: dict(dark) for f in ("north", "south", "east", "west", "up", "down")}
                    if turned:
                        e["rotation"] = {"origin": [r(cx), r(cy), r(cz)], "axis": rot, "angle": 45}
                    els.append(e)
            continue
        if b[0] == "oct":
            els += octagon(off[0], off[2], b[3] * k, b[1] * k + off[1], b[2] * k + off[1], ("north", "south", "east", "west", "up", "down"), face)
            continue
        el = {"from": [r(b[0] * k + off[0]), r(b[1] * k + off[1]), r(b[2] * k + off[2])],
              "to": [r(b[3] * k + off[0]), r(b[4] * k + off[1]), r(b[5] * k + off[2])],
              "faces": {f: dict(face) for f in ("north", "south", "east", "west", "up", "down")}}
        if len(b) > 6 and b[6][0] == "e":
            _, ex, ey, (oxx, oy, oz) = b[6]
            el["rotation"] = {"origin": [r(oxx * k + off[0]), r(oy * k + off[1]), r(oz * k + off[2])], "x": r(ex), "y": r(ey), "z": 0}
        elif len(b) > 6 and b[6][0] == "y":
            _, ang, (oxx, oy, oz) = b[6]
            el["rotation"] = {"origin": [r(oxx * k + off[0]), r(oy * k + off[1]), r(oz * k + off[2])], "axis": "y", "angle": ang}
        elif len(b) > 6:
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
            if "axis" not in rot:
                rot["x"], rot["y"] = -rot["x"], -rot["y"]      # mirroring z: an Euler turn's x and y change sign
            elif rot["axis"] in ("x", "y"):
                rot["angle"] = -rot["angle"]
    return model


SHAPE_OUTLINES = {
    "wedge_3x2_right": ld_outline([-20, 30, 0, -30, 20, -30, 20, 30]),
    "wedge_3x2_left": ld_outline([20, 30, -20, 30, -20, -30, 0, -30]),
    "wedge_4x2_right": ld_outline([20, 40, 20, -40, 0, -40, -20, 40]),
    "wedge_4x2_left": ld_outline([-20, 40, -20, -40, 0, -40, 20, 40]),
    "wedge_2x4": ld_outline([38.5, 20, -38.5, 20, -38.5, 17, -20, -20, 20, -20, 38.5, 17]),
    "wedge_2x2_right": ld_outline([0, -20, 20, -20, 20, 20, -18.5, 20, -18.5, 17]),
    "wedge_2x2_left": ld_outline([0, -20, -20, -20, -20, 20, 18.5, 20, 18.5, 17]),
    "plate_2x2_cut_corner": ld_outline([-20, -20, 0, -20, 20, 0, 20, 20, -20, 20]),
    "plate_3x3_cut_corner": ld_outline([-30, -30, -10, -30, 30, 10, 30, 30, -30, 30]),
    "plate_3x6_cut_corners": ld_outline([-60, 10, -20, -30, 20, -30, 60, 10, 60, 30, -60, 30]),
    "plate_round_corner_3x3": ld_outline([-10, -10, 50, -10, 50, 10] + arc_pts(10, 10, 40, 0, 90, 10) + [10, 50, -10, 50], 20, 20),
    "plate_round_corner_4x4": ld_outline([-40, 40] + arc_pts(-40, 40, 80, -90, 0, 14)),
    "plate_round_half_4x8": ld_outline(arc_pts(0, 40, 80, 0, -180, 18)),
}


# Names for moulds whose item is drawn from their mesh and need no hand-built model (their base model is a plain box).
NAMES = {
    "hinge_plate_finger_end": "1x2 Hinge Plate, 1 Finger on End",
    "hinge_plate_fingers_end": "1x2 Hinge Plate, 2 Fingers on End",
    "hinge_plate_finger_side": "1x2 Hinge Plate, 1 Finger on Side",
    "hinge_plate_fingers_side": "1x2 Hinge Plate, 2 Fingers on Side",
    "hinge_plate_finger_top": "1x2 Hinge Plate, 1 Finger on Top",
    "hinge_brick_base": "1x2 Hinge Brick Base",
    "hinge_brick_top": "1x2 Hinge Brick Top",
    "hinge_brick_top_2x2": "2x2 Hinge Brick Top",
    "turntable_base": "2x2 Turntable Base",
    "turntable_top": "2x2 Turntable Top",
    "plate_round_2x2_boat": "2x2 Round Plate with Rounded Bottom",
    "pin_half": "Technic Half Pin",
    "dish_2x2_inverted": "2x2 Inverted Dish",
    "plate_1x2_door_rail": "1x2 Plate with Door Rail",
    "bush_half": "Technic Half Bush",
    "brick_1x2_log": "1x2 Log Brick",
    "tile_1x2_handle": "1x2 Tile with Handle",
    "technic_1x2_axle_hole": "1x2 Technic Brick with Axle Hole",
    "plate_round_1x1_flower": "1x1 Flower Plate",
    "slope_18_2x1_grille": "2x1 Slope 18 with Grille",
    "slope_plate_45_2x1": "2x1 Plate with Slope 45",
    "panel_1x2x1": "1x2x1 Panel",
    "brick_1x2_grille": "1x2 Brick with Grille",
    "tile_round_2x2_hole": "2x2 Round Tile with Hole",
    "tile_1x2_ingot": "1x2 Ingot Tile",
    "plate_3x2_round_end": "3x2 Plate with Round End and Hole",
    "axle_3_stud": "Technic Axle 3 with Stud",
    "axle_4_stop": "Technic Axle 4 with Stop",
    "tile_2x2_round_corner": "2x2 Round Corner Tile",
    "plate_3x4_centre_studs": "3x4 Plate with 4 Centre Studs",
    "slope_45_2x1_cutout": "2x1 Slope 45 with Cutout",
    "plate_1x2_pin_hole_top": "1x2 Plate with Pin Hole on Top",
    "arch_1x4": "1x4 Arch",
    "plate_1x1_tooth": "1x1 Plate with Tooth",
    "beam_2_thin": "Technic Beam 2 Thin",
    "plant_leaves_1x1": "1x1 Round Plate with 3 Leaves",
    "flower_4_petals": "1x1 Flower Plate with 4 Petals",
    "leaves_4x3": "Plant Leaves 4x3",
    "leaves_6x5": "Plant Leaves 6x5",
    "bamboo_leaves": "1x1 Round Brick with Bamboo Leaves",
    "flag_4x1_wavy": "Wavy Flag 4x1",
    "gem_1x1": "Faceted Gem",
    "crystal": "5-Point Crystal",
    "frog": "Frog",
    "apple": "Apple",
    "bucket": "1x1 Bucket",
    "barrel_2x2x2": "2x2 Barrel",
    "steering_stand": "Steering Wheel and Stand",
    "antenna_1x4": "Antenna 4H",
    "claw_small": "Small Horn",
    "claw_medium": "Curved Claw",
    "flame": "Flame",
    "flame_small_pin": "Small Flame",
    "carrot_top": "Carrot Top",
    "carrot": "Carrot",
    "cherries": "Cherries",
    "stem_3_leaves": "Plant Stem with 3 Leaves",
    "flower_stem": "Flower Stem",
    "dog_bone": "Bone",
    "unicorn_horn": "Spiral Horn",
    "banana": "Banana",
    "fish": "Fish",
    "flag_2x2": "2x2 Flag",
    "flag_2x2_trapezoid": "2x2 Trapezoid Flag",
    "brick_1x2_curved_top": "1x2x1 1/3 Brick with Curved Top",
    "technic_angle_1": "Technic Angle Connector #1",
    "slope_curved_inv_2x1": "2x1 Inverted Curved Slope",
    "plate_2x2_raised_side_studs": "2x2 Plate with Two Raised Studs and Side Studs",
    "wedge_curved_2x1_left": "2x1 Curved Wedge Brick Left",
    "wedge_curved_2x1_right": "2x1 Curved Wedge Brick Right",
    "slope_curved_2x2_two_studs": "2x2x2/3 Curved Slope with Two Studs",
    "bar_holder_clip": "Bar Holder with Clip",
    "slope_curved_inv_2x2": "2x2 Inverted Curved Slope",
    "technic_cross_block": "Technic Cross Block 1x2",
    "brick_1x1_curved_top": "1x1x2/3 Brick with Curved Top",
    "technic_angle_2": "Technic Angle Connector #2 (180°)",
    "plate_2x6_round_corners": "2x6 Plate with Rounded Corners",
    "brick_1x2_no_tube": "1x2 Brick without Bottom Tube",
    "technic_plate_2x4": "Technic Plate 2x4 with 3 Holes",
    "brick_1x2_masonry": "1x2 Brick with Masonry Profile",
    "slope_inv_4x2_double_open": "4x2 Double Inverted Slope with Recess",
    "beam_l_2x4": "Technic L-Beam 2x4",
    "beam_3_thin": "Technic Beam 3 Thin",
    "panel_1x2x2": "1x2x2 Panel",
    "panel_1x1_corner": "1x1x1 Corner Panel",
    "plate_1x4_two_studs_tubes": "1x4 Plate with Two Studs",
    "plate_1x2_pin_hole_under": "1x2 Plate with Pin Hole Underneath",
    "plate_2x2_pin_holes": "2x2 Plate with Pin Holes",
    "brick_1x1_two_side_studs": "1x1 Brick with Studs on Two Sides",
    "tile_2x2_triangle": "2x2 Triangular Tile",
    "tile_2x2_corner_cut": "2x2 Corner Tile with Cut",
    "tile_3x2_pentagon": "3x2 Pentagonal Tile",
    "w_60596": "Door Frame 1 x 4 x 6 Type 2",
    "w_60483": "Technic Beam 1 x 2 Thick with Pin Hole and Axle Hole",
    "w_32039": "Technic Axle Connector with Axle Hole",
    "w_92947": "Brick Round 2 x 2",
    "w_10247": "Plate 2 x 2 with 1 Pin Hole",
    "w_32526": "Technic Beam 3 x 5 L-Shape Thick",
    "w_60592": "Window 1 x 2 x 2 Flat Front",
    "w_30367c": "Brick Round 2 x 2 Dome Top, Hollow Stud",
    "w_60594": "Window 1 x 4 x 3 without Shutter Tabs",
    "w_73230": "Technic Brick 1 x 1 with Axle Hole",
    "w_32449": "Technic Beam 1 x 4 Thin",
    "w_4085c": "Plate 1 x 1 with Clip Vertical",
    "w_32001": "Technic Plate 2 x 6",
    "w_6019": "Plate 1 x 1 with Clip Horizontal",
    "w_3738": "Technic Plate 2 x 8",
    "w_32124": "Technic Plate 1 x 5 with Smooth Ends, 4 Studs and Centre Axle Hole",
    "w_60601": "Glass for Window 1 x 2 x 2 Flat",
    "w_3960": "Dish 4 x 4 Inverted",
    "w_4345b": "Box 2 x 2 x 2",
    "w_43857": "Technic Beam 1 x 2 Thick",
    "w_60484": "Technic Beam 3 x 3 T-Shape Thick",
    "w_3633": "Fence Lattice 1 x 4 x 1",
    "w_32009": "Technic Beam 1 x 11.5 Double Bent Thick",
    "w_32018": "Technic Brick 1 x 14",
    "w_78256": "Plate 1 x 2 with Clip Vertical on End",
    "w_92410": "Cupboard 2 x 3 x 2 with Hollow Studs",
    "w_4185": "Technic Wedge Belt Wheel",
    "w_73109": "Technic Brick Special 1 x 2 with Pin Hole and 1 x 2 Plate",
    "w_12825": "Tile 1 x 1 with Clip with Rounded Tips",
    "w_30150": "Box / Crate with Handholds 3 x 4 x 1 2/3",
    "w_32348": "Technic Beam 1 x 7 Bent (4 - 4) Thick",
    "w_2444": "Plate 2 x 2 with 1 Pin Hole",
    "w_61780": "Container Box 2 x 2 x 2 - Top Opening",
    "w_60593": "Window 1 x 2 x 3 Flat Front",
    "w_32056": "Technic Beam 3 x 3 L-Shape Thin",
    "w_32271": "Technic Beam 1 x 9 Bent (7 - 3) Thick",
    "w_43888": "Support Round 1 x 1 x 6 Solid Pillar",
    "w_17485": "Brick Round 2 x 2, Pin Holes",
    "w_40379": "Animal Body Part / Plant, Tail / Claw / Horn / Branch / Tentacle, End Section",
    "w_60476": "Brick 1 x 1 with Clip Horizontal",
    "w_85943": "Technic Brick 1 x 2 with Hole and Dual Beam Extensions",
    "w_6629": "Technic Beam 1 x 9 Bent (6 - 4) Thick",
    "w_41669": "Technic Tooth 1 x 3 with Axle Hole",
    "w_2723": "Technic Disc 3 x 3",
    "w_42195": "Technic Driving Ring Connector Smooth",
    "w_4175": "Plate 1 x 2 with Ladder",
    "w_57895": "Glass for Window 1 x 4 x 6",
    "w_71752": "Plate 2 x 2 x 2/3 with Axle Hole and Grill on Sides (Haybale)",
    "w_45590": "Technic Axle Connector Double Flexible",
    "w_30044": "Window 1 x 2 x 2 2/3 with Rounded Top",
    "w_11478": "Technic Beam 1 x 5 Thin with Axle Holes on Ends",
    "w_42135": "Technic Axle Connector with Axle Hole",
    "w_30350b": "Tile 2 x 3 with 2 Clips",
    "w_50943": "Engine / Air Scoop 2 x 2",
    "w_11609": "Tile, Star with Stud Holder, Pin Hole",
    "w_60219": "Brick Sloped Inverted 45° 6 x 4 Double with 4 x 4 Recessed and 3 Holes",
    "w_90258": "Brick 2 x 2 with Grooves and Axle Hole",
    "w_32531": "Technic Brick 4 x 6 with 2 x 4 Opening",
    "w_3823": "Windscreen 2 x 4 x 2",
    "w_76766": "Bracket 5 x 2 x 2 1/3 with Holes, Inside Stud Holder",
    "w_2825": "Technic Beam 1 x 4 Thin with Stud Connector",
    "w_18575": "Technic Gear 20 Tooth Double Bevel with Axle Hole Type 1",
    "w_35459": "Tile 1 x 3 Inverted with Center Hole",
    "w_32072": "Technic Knob Wheel",
    "w_60602": "Glass for Window 1 x 2 x 3 Flat Front",
    "w_32324": "Technic Brick 4 x 4 with 2 x 2 Opening",
    "w_72454": "Brick Sloped Inverted 45° 4 x 4 Double with 4 x 2 Recessed, 2 Holes",
    "w_32532": "Technic Brick 6 x 8 with 4 x 6 Opening",
    "w_6222": "Brick Round 4 x 4 with 4 Side Pin Holes and Center Axle Hole",
    "w_55982": "Wheel 18mm x 14mm with Axle Hole, Fake Bolts and Shallow Spokes",
    "w_3262": "Brick Round 2 x 2 Dome Top, Vented Stud",
    "w_15332": "Fence Spindled 1 x 4 x 2",
    "w_32063": "Technic Beam 1 x 6 Thin",
    "w_85543": "Rubber Belt Small",
    "w_26599": "Plate 2 x 4 with 2 Pin Holes",
    "w_32017": "Technic Beam 1 x 5 Thin",
    "w_11947": "Technic Panel Fairing #22 5L Small Smooth, Side A",
    "w_65886": "Tile 2 x 3 with 2 Clips without Tab Between Clips",
    "w_30046": "Window 1 x 2 x 2 2/3 Pane Lattice Diamond with Rounded Top",
    "w_15210": "Road Sign Clip-on 2 x 2 Square",
    "w_6126a": "Wave / Flame Rounded with Base Pegs",
    "w_11946": "Technic Panel Fairing #21 5L Small Smooth, Side B",
    "w_4176": "Windscreen 2 x 6 x 2, Wide Top",
    "w_3741": "Plant, Flower Stem",
    "w_13564": "Animal Body Part, Horn (Cattle) / Tentacle / Vine / Branch / Tongue - Long",
    "w_60603": "Glass for Window 1 x 4 x 3",
    "w_47847": "Rock Panel 2 x 4 x 6",
    "w_5264": "Plate Round 1 x 1 with Hollow Stud and Underside Clip",
    "w_2437": "Windscreen 3 x 4 x 1 1/3 with 2 Studs on Top",
    "w_4536": "Cupboard 2 x 3 Drawer",
    "w_32250": "Technic Beam 3 x 5 L-Shape with Quarter Ellipse Thin",
    "w_4727": "Plant, Flower 2 x 2 Leaves - Angular",
    "w_60583b": "Brick 1 x 1 x 3 with 2 Clips Vertical",
    "w_2819": "Technic Steering Wheel Small (3 Studs Diameter)",
    "w_90195": "Window 1 x 2 x 2 Castle",
    "w_6239": "Tail Shuttle",
    "w_39789": "Brick 2 x 4 with 3 Axle Holes",
    "w_44661": "Tail Shuttle - Small",
    "w_13971": "Wheel 18 x 8 with Fake Bolts and Deep Spokes with Inner Ring",
    "w_30134": "Stairs 7 x 4 x 6 Straight Open",
    "w_64179": "Technic Beam Frame 5 x 7 with 3 x 5 Opening Thick",
    "w_3172": "Plate 1 x 2 with Pin Hole On Side",
    "w_3943b": "Cone 4 x 4 x 2, Axle Hole",
    "w_60208": "Wheel 31 x 15 Technic, 7 Pin Holes",
    "w_4716": "Technic Worm Gear",
    "w_4738b": "Treasure Chest Bottom with Rear Slots, with Groove",
    "w_2682": "Plant, Fern 2 x 3 x 2",
    "w_4151b": "Plate 8 x 8 with Grille",
    "w_6575": "Technic Cam",
    "w_14720": "Technic Beam 3 x 5 Thick",
    "w_32198": "Technic Gear 20 Tooth Bevel",
    "w_15469": "Plant, Leaves, Round 2 x 2 x 2/3 with + Axle Hole and 4 Leaf Extensions",
    "w_99773": "Technic Beam Triangle Thin",
    "w_30093": "Plant, Sea Grass",
    "w_38320": "Window Pane Latticed 1 x 2 x 2",
    "w_6583": "Plate 1 x 6 with Train Wagon End Fence",
    "w_61903": "Technic Universal Joint 3L",
    "w_3742": "Plant, Flower - Small",
    "w_74698": "Tile Round 2 x 2 - Thick Lifting Ring",
    "w_16770": "Creature Body Part, Barb Large (Claw, Talon) with Clip",
    "w_57783": "Windscreen 3 x 4 x 1 1/3 Large Glass Surface",
    "w_60032": "Window 1 x 2 x 2 Plane, Hollow Studs, Single Hole Top and Bottom for Glass",
    "w_33121": "Animal, Crab",
    "w_92926": "Trash Can with 4 Cover Holders",
    "w_29111": "Insect, Spider with Elongated Tail Section",
    "w_32065": "Technic Beam 1 x 7 Thin",
    "w_64951": "Barrel Half Large with Axle Hole",
    "w_64683": "Technic Panel Fairing # 3 Small Smooth Long, Side A",
    "w_5904": "Plant, Flower, Peony Rose with 2 Layers",
    "w_61408": "Technic Beam 3 x 0.5 Liftarm with Boss and Blocked, Squared Pin Hole",
    "w_87080": "Technic Panel Fairing #1 Small Smooth Short, Side A",
    "w_95347": "Support 2 x 2 x 10 Girder Triangular Vertical - Type 4 - 3 Posts, 3 Sections",
    "w_89523": "Plate 10 x 10 Octagonal with Hole",
    "w_64391": "Technic Panel Fairing # 4 Small Smooth Long, Side B",
    "w_64782": "Technic Panel 5 x 11 x 1",
    "w_11127": "Rock 1 x 1 Crystal 4 Point",
    "w_87086": "Technic Panel Fairing #2 Small Smooth Short, Side B",
    "w_51270": "Plant, Pumpkin",
    "w_48267": "Technic Tooth 1 x 3 with Axle Hole",
    "w_50949": "Grille / Spoiler with 1 x 2 Plate, 2 x 2 Anti-studs (Racers Car)",
    "w_2905": "Technic Beam Triangle Thin",
    "w_60608": "Window 1 x 2 x 3 Pane with Thick Corner Tabs",
    "w_42205": "Door Frame 1 x 6 x 6",
    "w_33303": "Picket Fence 1 x 4 x 2",
    "w_30238": "Insect, Spider",
    "w_2821": "Container Box 2 x 2 x 1 Reinforced Bottom",
    "w_71708": "Technic Beam 2 x 3 L-Shape with Quarter Ellipse Thick",
    "w_79846": "Plate Angled 2 x 2 with Step and Hole in Center",
    "w_30055": "Fence Spindled 1 x 4 x 2",
    "w_2397": "Animal / Creature Accessory, Horse Hitching, 1 x 2 Plate and 2 x 2 Plate",
    "w_32249": "Technic Beam 3 x 3 L-Shape with Quarter Ellipse Thin",
    "w_24116": "Technic Panel Curved and Bent 6 x 3",
    "w_2854": "Technic Engine Crankshaft Center",
    "w_3649": "Technic Gear 40 Tooth",
    "w_30103": "Animal, Bat",
    "w_60607": "Window 1 x 2 x 3 Pane Latticed with Thick Corner Tabs",
    "w_15458": "Technic Panel 3 x 11 x 1",
    "w_30115": "Animal, Snake, Small",
    "w_3185": "Fence Lattice 1 x 4 x 2",
    "w_32555": "Technic Brick 5 x 5 Right Angle (1 x 4 - 1 x 4)",
    "w_15745": "Rock - Heart Jewel with Shaft",
    "w_39793": "Technic Connector Beam 3 x 3",
    "w_65092": "Plate 8-Sided Crystal/Gem 1 x 1 x 2/3",
    "w_60599": "Door Frame 2 x 4 x 6",
    "w_92583": "Windscreen 3 x 6 x 2",
    "w_2852": "Technic Engine Connecting Rod",
    "w_3857": "Baseplate 16 x 32",
    "w_64681": "Technic Panel Fairing #5 Long Smooth, Side A",
    "w_19121": "Fence Ornamented 1 x 4 x 2 with 4 Studs",
    "w_3811": "Baseplate 32 x 32",
    "w_64393": "Technic Panel Fairing #6 Long Smooth, Side B",
    "w_30029": "Vehicle Base 4 x 10 x 2/3 with 4 x 2 Recessed Center with Smooth Underside",
    "w_61345": "Window 1 x 4 x 2 Plane, Hollow Studs, Single Hole Top and Bottom for Glass",
    "w_64448": "Support 1 x 6 x 5 Girder Rectangular",
    "w_56904": "Wheel 30 x 14",
    "w_89679": "Technic Panel Fairing 2 x 1 x 1",
    "w_4868b": "Engine Smooth Large",
    "w_6064": "Plant, Bush 2 x 2 x 4",
    "w_64847": "Animal Body Part, Horn (Cattle)",
    "w_64178": "Technic Beam 5 x 11 with 3 x 5 Opening Frame Thick",
    "w_4728": "Plant, Flower 2 x 2 - Round",
    "w_23444": "Lattice 3 x 6 Module with Studs",
    "w_73111": "Brick Round 3 x 3 x 2 Recessed Center with 2 x 2 Studs and Axle Hole",
    "w_30248": "Helicopter Skid Rails 12 x 6",
    "w_64453": "Windscreen 1 x 6 x 3",
    "w_30294": "Rock Boulder 4 x 4, Bottom",
    "w_6070": "Windscreen 5 x 2 x 1 2/3",
    "w_52036": "Vehicle Base 4 x 12 x 3/4 with 4 x 2 Recessed Center with Smooth Underside",
    "w_60808": "Panel 1 x 4 x 5 with Arched Window",
    "w_2435": "Plant, Pine Tree - Small 2 x 2 x 4",
    "w_71682": "Technic Panel Fairing 2 x 3 x 1",
    "w_80835": "Treasure Chest Lid, Flat with 2 Studs",
    "w_11062": "Lamp Post 2 x 2 x 7 with 4 Base Flutes",
    "w_32498": "Technic Gear 36 Tooth Double Bevel",
    "w_24119": "Technic Panel Curved 7 x 3 with 2 Pin Holes through Panel Surface",
    "w_43892": "Animal Body Part / Plant, Tail / Trunk / Tentacle / Tongue / Vine / Tree Branch (Short Tip)",
    "w_62531": "Technic Panel Curved 11 x 3 with 2 Pin Holes through Panel Surface",
    "w_6585": "Gearbox 4 x 4 x 1 2/3 with 1 x 2 Cutouts, Pin Holes",
    "w_30293": "Rock Boulder 4 x 4, Top",
    "w_73507": "Technic Beam 1 x 11 Thick with Alternating Holes",
    "w_90981": "Insect Accessory, Spider Web, Hanging",
    "w_30285": "Wheel 18 x 14 with Tread Small Hub",
    "w_44224": "Technic Rotation Joint Disk with Pin Hole and 3L Beam Thick",
    "w_30261": "Road Sign Clip-on 2 x 2 Round",
    "w_6901": "Plant, Sunflower 2 x 2 with 16 Petals",
    "w_40234": "Animal, Rodent, Rat / Mouse",
    "w_2389": "Technic Panel Fairing #8 3L Very Small Smooth, Side B",
    "w_11089": "Animal Body Part, Barb / Claw / Tooth / Talon / Horn, Large",
    "w_2387": "Technic Panel Fairing #7 3L Very Small Smooth, Side A",
    "w_21229": "Fence Spindled 4 x 4 x 2 Quarter Round with 3 Studs",
    "w_3668": "Brick 2 x 6 x 1 1/3 with Axle Holes and 2 x 4 Recessed, Ridges at Underside",
    "w_20309": "Window 1 x 4 x 1 2/3 with Spoked Rounded Top",
    "w_35299": "Windscreen 3 x 6 x 1 Curved with Rectangular Stud Holder in Bottom",
    "w_35700": "Container Box 2 x 2 x 1",
    "w_4598": "Bracket 3 x 2 - 2 x 2",
    "w_40527": "Door Frame 1 x 4 x 4, No Holes",
    "w_66727": "Wheel 18 x 12 with Pin Hole and Stud",
    "w_2391": "Technic Beam 1 x 7 Thick with Alternating Holes",
    "w_6255": "Plant, 1 x 1 x 2/3 - 3 Large Leaves",
    "w_71709": "Technic Panel 3 x 7 x 1",
    "w_62360": "Windscreen 3 x 6 x 1 Curved with 2 Circular Stud Holders in Bottom",
    "w_18976": "Wheel 18 x 12 with Axle Hole and Stud",
    "w_3940b": "Support Round 2 x 2 x 2 Stand with Reach-Through Center Hole",
    "w_30259": "Road Sign Clip-on 2.2 x 2.667 Triangular",
    "w_92691": "Animal Body Part, Dog Bone",
    "w_80286": "Technic Beam 2 x 5 L-Shape with Quarter Ellipse Thick",
    "w_87407": "Technic Gear 20 Tooth Bevel with Pin Hole",
    "w_11399": "Plate 4 x 4 with Clips Horizontal",
    "w_32012": "Technic Reel 3 x 2",
    "w_28327": "Door Frame 4 x 4 x 6 Corner",
    "w_39794": "Technic Beam Frame 7 x 11",
    "w_6148": "Plant, Palm Leaf Small",
    "w_41751": "Windscreen 8 x 6 x 2 Curved",
    "w_51239": "Window Frame 1 x 3 x 3",
    "w_65676": "Road Sign Clip-on 2.2 x 2.667 Triangular with Open O Clip",
    "w_42409": "Snowflake / Star 4 x 4",
    "w_30169": "Animal, Scorpion",
    "w_3565": "Plant, Leaf 2 x 6 x 1 with 2 Studs",
    "w_4532": "Cupboard 2 x 3 x 2 with Solid Studs",
    "w_18975": "Brick 2 x 4 x 1 1/3 with Pin Holes and 2 x 2 Recessed",
    "w_2744": "Technic Slope Long 1 x 6 with 3 Pin Holes",
    "w_80674": "Insect, Butterfly",
    "w_5565": "Technic Brick 1 x 3",
    "w_3963": "Brick 1 x 1 with 3 Speakers / Loudspeakers / Space Positioning Rockets",
    "w_56908": "Wheel 43.2 x 26 Technic Racing Small with 6 Pinholes",
    "w_64450": "Roll Cage 6 x 4 x 3 1/3",
    "w_67446": "Brick 2 x 4 x 1 1/3 with Axle Holes and 2 x 2 Recessed and Hole",
    "w_71710": "Technic Beam 1 x 15 Thick with Alternating Holes",
    "w_18970": "Animal Body Part, Clam / Scallop Half Shell with 4 Studs",
    "w_57520": "Technic Tread Sprocket Wheel Small 6 Tooth",
    "w_2376": "Tile Round 2 x 2 - Thin Lifting Ring",
    "w_49577": "Animal / Plant, Coral / Sea Weed",
    "w_2850b": "Technic Engine Cylinder without Side Slots, with Bottom Slots",
    "w_6087": "Bracket 5 x 2 x 2 1/3 with Holes, Smooth Bottom",
    "w_58846": "Brick Round Corner 10 x 10 with Slope 33° Edge, Axle Hole, Facet Cutout",
    "w_60598": "Window 2 x 4 x 3 Frame with Hollow Studs",
    "w_11272": "Technic Axle Connector 2 x 3 Quadruple",
    "w_3865": "Baseplate 8 x 16",
    "w_43121": "Engine, Large",
    "w_3650c": "Technic Gear 24 Tooth Crown with Reinforcements",
    "w_47406": "Brick Wedged, Curved Inverted 10 x 6 x 2 Cockpit",
    "w_64451": "Technic Link 1 x 9 Bent (6 - 4)",
    "w_32527": "Technic Panel Fairing # 5 Small Short, Large Hole, Side A",
    "w_6641": "Technic Changeover Catch - + Opening",
    "w_32905": "Technic Worm Gear Type 2",
    "w_4862": "Glass for Window 1 x 2 x 2 Plane",
    "w_45705": "Windscreen 10 x 6 x 2 Curved",
    "w_64392": "Technic Panel Fairing #17 Large Smooth, Side A",
    "w_64682": "Technic Panel Fairing #18 Large Smooth, Side B",
    "w_32528": "Technic Panel Fairing # 6 Small Short, Large Hole, Side B",
    "w_14518": "Animal Body Part, Shark Body with Three Gill Slits",
    "w_64680": "Technic Panel Fairing #14 Large Short Smooth, Side B",
    "w_87611": "Aircraft Fuselage Curved Forward 6 x 10 Bottom",
    "w_6082": "Rock Panel Rectangular 4 x 10 x 6",
    "w_3043": "Brick Sloped 45° 2 x 2 Double",
    "w_3675": "Brick Sloped 33° 3 x 3 Double Convex",
    "w_76797": "Brick Round Corner, Curved 3 x 3 x 1 Quarter Circle",
    "w_5852": "Brick Round Corner, Curved 2 x 2 x 2/3 Quarter Circle With 1 x 1 Bottom Cutout",
    "w_41768": "Brick Wedged, Angled 4 x 2 Left",
    "w_15209": "Tile 1 x 2 with Two Vertical Teeth / Tooth",
    "w_47759": "Brick Wedged, Sloped 45° 2 x 4 Triple",
    "w_4445": "Brick Sloped 45° 2 x 8",
    "w_41862": "Plate 2 x 2 with Grills",
    "w_13349": "Brick Wedged, Sloped Inverted 4 x 4 Triple",
    "w_73831": "Plate 2 x 3 with 1 x 1 Cutout",
    "w_4515": "Brick Sloped 10° 6 x 8",
    "w_91501": "Panel 2 x 2 x 1 Corner",
    "w_4864b": "Panel 1 x 2 x 2",
    "w_50956": "Brick Wedged, Curved 10 x 3 Right",
    "w_93604": "Brick Round 3 x 4 x 2/3 Triple Curved with 2 Sunk Studs",
    "w_50955": "Brick Wedged, Curved 10 x 3 Left",
    "w_41764": "Brick Wedged, Curved Inverted 6 x 2 Right",
    "w_41765": "Brick Wedged, Curved Inverted 6 x 2 Left",
    "w_4285b": "Dish 6 x 6 Inverted, Radar / Webbed",
    "w_7126": "Brick Curved 1 x 1",
    "w_92946": "Brick Sloped 45° 2 x 1 with 2/3 Cutout",
    "w_3300": "Brick Sloped 33° 2 x 2 Double",
    "w_5095": "Brick Wedged, Curved 2 x 2 Left",
    "w_48933": "Brick Wedged, Sloped 4 x 4 Triple, Stud Notches",
    "w_72132": "Plate 2 x 6 x 2/3 with 4 Studs on Side, 3 Support Walls on Bottom",
    "w_5093": "Brick Wedged, Curved 2 x 2 Right",
    "w_6060": "Brick Arch 1 x 6 x 3 1/3 Curved Top",
    "w_1751": "Tile 4 x 4",
    "w_5907": "Brick Curved 1 x 2 x 1 2/3 with 1 Cutout",
    "w_3308": "Brick Arch 1 x 8 x 2",
    "w_3455": "Brick Arch 1 x 6",
    "w_20952": "Brick Round 1.5 x 1.5 Dome Top",
    "w_3307": "Brick Arch 1 x 6 x 2 - Thick Top with Reinforced Underside",
    "w_48205": "Wedge Plate 6 x 4 Right",
    "w_67810": "Brick Round, Curved 2 x 2 x 1 1/3, Corner",
    "w_6183": "Brick Arch 1 x 6 x 2 Curved Top",
    "w_85941": "Cylinder Half 2 x 4 x 5 with 1 x 2 Cutout",
    "w_48208": "Wedge Plate 6 x 4 Left",
    "w_4854": "Brick Sloped Inverted 45° 4 x 4 Double with 4 x 2 Recessed",
    "w_65617": "Brick Round Corner 3 x 3 x 1 No Studs",
    "w_3685": "Brick Sloped 75° 2 x 2 x 3 Double Convex",
    "w_18759": "Brick Sloped Inverted 45° 3 x 1 Double with 2 Blocked Open Studs",
    "w_39613": "Plate Angled 3 x 3 with Heart Shape",
    "w_4585": "Bracket 1 x 2 with 1 x 2 Vertical Studs",
    "w_50373": "Brick Wedged 3 x 4",
    "w_49311": "Brick 1 x 4 x 3",
    "w_6259": "Cylinder Half 2 x 4 x 4",
    "w_18838": "Brick Arch 1 x 12 x 3 Raised Arch with 5 Cross Supports",
    "w_41749": "Brick Wedged, Curved 8 x 3 x 2 Open Right",
    "w_41750": "Brick Wedged, Curved 8 x 3 x 2 Open Left",
    "w_4215b": "Panel 1 x 4 x 3",
    "w_33492": "Cone 1 1/2 x 1 1/2 x 2/3",
    "w_4287a": "Brick Sloped Inverted 34° 3 x 1 without Internal Stopper",
    "w_4855": "Brick Wedged, Sloped Inverted 4 x 4 Triple",
    "w_66789": "Plate Round Corners 6 x 6 x 2/3 Circle with Reduced Knobs",
    "w_48183": "Wedge Plate 3 x 4 with Stud Notches",
    "w_2339": "Brick Arch 1 x 5 x 4",
    "w_30505": "Brick Wedged 3 x 3 Cut Corner",
    "w_95188": "Brick Round Corner 6 x 6 with 33° Slope and Facet Cutout",
    "w_35470": "Plate 3 x 5 Cloud with 3 Center Studs",
    "w_6908": "Dome 1 x 1 x 2/3",
    "w_6178": "Plate 6 x 12, Studs on 3 Edges",
    "w_42862": "Brick Wedged, Sloped 45° 3 x 3 Left",
    "w_48165": "Brick Wedged, Sloped 45° 3 x 3 Right",
    "w_14413": "Brick Wedged 4 x 4 Facet",
    "w_74611": "Plate Round 8 x 8",
    "w_24593": "Cylinder Half 2 x 4 x 2 with 1 x 2 Cutout",
    "w_43721": "Brick Wedged, Sloped 45° 4 x 2 Left",
    "w_43720": "Brick Wedged, Sloped 45° 4 x 2 Right",
    "w_4742": "Cone 4 x 4 x 2 Hollow No Studs",
    "w_6192b": "Brick Curved 2 x 4 Double, No Studs, with Groove",
    "w_3396": "Tile 2 x 2 with 2 Quarter Round Cutouts",
    "w_45301": "Brick Wedged, Curved 16 x 4 Triple with Inner Ridges",
    "w_14181": "Wedge Plate 4 x 9 with Stud Notches",
    "w_38583": "Brick Arch 1 x 2 Jumper",
    "w_3688": "Brick Sloped 75° 2 x 2 x 2 Quadruple Convex",
    "w_47407": "Wedge Plate 4 x 6",
    "w_40066": "Panel 1 x 6 x 7 with 2 Columns and Arch",
    "w_44675": "Brick Curved 2 x 2 No Studs - 3 Recessed Side Ports",
    "w_6191": "Brick Curved 1 x 4 x 1 1/3 No Studs, Lowered Inside Support",
    "w_2413": "Wedge Plate 4 x 9 without Stud Notches",
    "w_35442": "Plate 2 x 2 Splat Gear, 6 Teeth",
    "w_4569": "Brick Sloped 1 x 6 x 1 with 1 x 2 x 1/3 Cutout",
    "w_24947": "Brick Round 2 x 2 x 1 1/3 Inverted",
    "w_68325": "Brick Round 4 x 4 with Recessed Center",
    "w_64867": "Brick Wedged, Sloped 4 x 4 Fractured Polygon Top",
    "w_3299": "Brick Sloped 33° 2 x 4 Double",
    "w_65138": "Dish 4 x 4 with 4 Studs",
    "w_80543": "Brick Arch 1 x 4 x 3",
    "w_3063b": "Brick Round Corner 2 x 2 Macaroni with Stud Notch",
    "w_80796": "Brick 1 x 2 x 1 2/3 with 8 Studs on 2 Sides",
    "w_3961": "Dish 8 x 8 Inverted, Solid Studs, Rounded Anti-stud Underside",
    "w_79180": "Bracket 5 x 2 x 1 1/3 with Bottom Stud Holder",
    "w_30151a": "Brick Round 2 x 2 x 1 2/3 Dome Top, Blocked Open Stud",
    "w_3041": "Brick Sloped 45° 2 x 4 Double",
    "w_3573": "Brick Curved 1 x 4 x 1 2/3 No Studs",
    "w_98281": "Brick Curved 6 x 4 x 2/3 Quad Curved with 2 x 2 Studs",
    "w_4859": "Wedge Plate 3 x 4 without Stud Notches",
    "w_1871": "Brick Round Curved 1 x 1 x 1 1/3 Quarter Dome",
    "w_22391": "Brick Wedged, Sloped 4 x 4 Pointed",
    "w_5843": "Brick Arch 1 x 3 x 1 2/3 Curved Top",
    "w_7674": "Bracket 1 x 2 - 2 x 2 Centered",
    "w_30987": "Cylinder Quarter 2 x 2 x 5 (Wall)",
    "w_64570": "Bracket 2 x 6 - 1 x 6 Inverted",
    "w_5711": "Brick Wedged, Curved 6 x 2 Right, Smooth Inner Walls",
    "w_42918": "Brick Curved 8 x 2 No Studs",
    "w_35394": "Dish 4 x 4 Inverted with Open Stud",
    "w_66955": "Brick Curved 4 x 3 with 3 Layers, 1 x 3 Cutout on Underside",
    "w_6108": "Brick Arch 1 x 12 x 3",
    "w_2362b": "Panel 1 x 2 x 3",
    "w_4217": "Brick 1 x 14 Grooved",
    "w_7904": "Plate Round Corner 2 x 2",
    "w_30249": "Brick Sloped 55° 1 x 6 x 5",
    "w_15624": "Plate 8 x 9 x 2/3 with 1 x 4 Recessed",
    "w_5906": "Brick Round Corner, Curved 2 x 2 x 1 2/3 Quarter Dome with 1 Cutout",
    "w_87421": "Panel 3 x 3 x 6 Corner Wall without Bottom Indentations",
    "w_2571": "Panel 3 x 4 x 6 Curved Top",
    "w_41855": "Brick Curved 2 x 2 x 2/3 Two Studs and Lip End",
    "w_50303": "Wedge Plate 7 x 6 Boat Bow with Stud Notches",
    "w_79897": "Brick 2 x 5 with Slope, Studs on Side",
    "w_42060": "Brick Wedged, Curved 12 x 3 Right",
    "w_42061": "Brick Wedged, Curved 12 x 3 Left",
    "w_86500": "Dome Hemisphere 4 x 4",
    "w_38585": "Brick Arch 1 1/2 x 1 1/2 Corner",
    "w_5654": "Brick Sloped 1 x 4 with 1 x 2 Cutout",
    "w_4161": "Brick Sloped 33° 3 x 3",
    "w_88393": "Brick 1 x 2 x 5 with Groove",
    "w_35443": "Plate 4 x 4 Splat Gear, 10 Teeth",
    "w_3504": "Brick Wedged, Sloped 2 x 5 Left",
    "w_3505": "Brick Wedged, Sloped 2 x 5 Right",
    "w_4861": "Brick Sloped 45° 3 x 4 Double / 33°",
    "w_11267": "Slide Curved 180°",
    "w_49308": "Brick Round 3 x 3 Dome with Center Stud",
    "w_79757": "Brick Curved 2 x 2 x 2/3 Double, Corner, No Studs",
    "w_30283": "Brick Sloped Inverted 45° 6 x 4 Double with 4 x 4 Recessed",
    "w_5846": "Brick Round, Curved 2 x 2 x 1, Corner",
    "w_5848": "Brick Round Curved 1 x 1 x 1 Quarter Dome",
    "w_44375a": "Dish 6 x 6 Inverted (Radar) with Hollow Studs",
    "w_58181": "Brick Sloped 33° 3 x 6 No Inner Walls",
    "w_5712": "Bracket 5 x 1 x 1 1/3",
    "w_43708": "Brick Wedged, Sloped 18° 4 x 4 Corner",
    "w_68297": "Wedge Plate 4 x 8 Cut Corners",
    "w_4204": "Brick 8 x 16",
    "w_14520": "Brick 2 x 4 - 1 x 4 with 2 Recessed Studs and Thin Side Arches",
    "w_65734": "Brick Curved 1 x 4 x 2 2/3",
    "w_1762": "Brick Sloped 33° 2 x 2 Double / Inverted",
    "w_3567": "Tile Round 2 x 2 Inverted",
    "w_6153b": "Brick Wedged, Sloped 6 x 4 Cutout, Stud Notches",
    "w_6066": "Castle Turret Top 4 x 8 x 2 1/3",
    "w_6063": "Plate 10 x 10 Octagonal Opening",
    "w_20953": "Brick Round 2 x 2 Sphere with Stud",
    "w_65700": "Plate Round 2 x 2 with Melting Drops/Icing on Sides",
    "w_5090": "Bracket 1 x 6 - 2 x 6 Inverted",
    "w_29115": "Brick Wedged, Sloped Inverted 6 x 6 x 1 Triple",
    "w_66790": "Plate Round Corners 8 x 8 x 2/3 Circle with Reduced Knobs",
    "w_2577": "Brick Round Corner 4 x 4 Full Brick",
    "w_32739": "Brick Sloped 4 x 6 x 2/3 Double",
    "w_30360": "Cylinder 3 x 6 x 2 2/3 Horizontal Hollow Studs",
    "w_5850": "Brick Arch 1 x 3 x 2, Straight End",
    "w_30180": "Brick Sloped 45° 10 x 2 x 2 Double",
    "w_28387": "Slide Curved Left 90°",
    "w_4201": "Brick 8 x 8",
    "w_47543": "Cone Half 8 x 4 x 6",
    "w_3131": "Panel 2 x 2 x 1 Corner Posts with Centre Stud",
    "w_5842": "Brick Curved 2 x 4 x 1",
    "w_3933": "Wedge Plate 8 x 4 Wing Left",
    "w_5152": "Brick Round Corner 3 x 3 Macaroni with 2 Studs",
    "w_5518": "Plate 2 x 3 with Cloud Edge",
    "w_87559": "Brick Round Corner 6 x 6 x 2",
    "w_38317": "Cone Half 2 x 4 x 3",
    "w_80031": "Plate 10 x 10 with Rounded End",
    "w_12939": "Brick Arch 1 x 6 x 2 - Very Thin Top without Reinforced Underside",
    "w_3934": "Wedge Plate 8 x 4 Wing Right with Stud Notch",
    "w_18910": "Panel 3 x 4 x 3 Curved",
    "w_5845": "Brick Arch 1 x 5 x 3 1/3 Curved Top",
    "w_52038": "Brick 2 x 4 - 1 x 4 with 2 Recessed Studs and Thick Side Arches",
    "w_4596": "Plate 1 x 2 with Long Stud Receptacle (Space Wing)",
    "w_73832": "Plate Round Corners Double 4 x 8 with 2 x 2 Cutout and 2 x 8 Raised Studs, Reduces Nubs",
    "w_2629": "Plate 8 x 16 x 2/3 with Six Recessed Edges",
    "w_87926": "Cylinder Half 3 x 6 x 6 with 1 x 2 Cutout",
    "w_77180": "Brick Round, Curved 10 x 2 x 2 with Rounded End Left",
    "w_50967": "Brick Arch 8 x 1 x 1 2/3 Curved",
    "w_35565": "Panel 2 x 6 x 6 with Gothic Arch",
    "w_77182": "Brick Round, Curved 10 x 2 x 2 with Rounded End Right",
    "w_4045": "Brick Round, Curved Triple 1 x 4 x 1",
    "w_5540": "Brick Sloped 45° 2 x 4 with 2/3 Inverted Cutout and no Studs",
    "w_76768": "Brick Arch 1 x 5 x 4",
    "w_4858": "Brick Wedged, Sloped 4 x 4 Taper",
    "w_92584": "Wedge Plate 10 x 10 Cut Corner",
    "w_27976": "Slide Straight 4 x 6 x 6",
    "w_80677": "Tile Special, Splat with Rounded Sides",
    "w_7729": "Brick 1 x 1 x 1 2/3 with 6 Studs on 3 Sides",
    "w_7835": "Brick Sloped 30° 1 x 4 x 2/3",
    "w_3581": "Brick 1 x 1 x 2 with Shutter Holder",
    "w_40996": "Brick Curved 1 x 4 with Sloped Ends and Two Top Studs",
    "w_18922": "Plate 9 x 16 x 2/3 with 1 x 4 Recessed",
    "w_35563": "Tower Roof 2 x 4 x 4 Half Cone Shaped with Roof Tiles",
    "w_49309": "Cone 2 x 2 x 2 Inverted",
    "w_68869": "Tile Round Corners 4 x 4 x 2/3",
    "w_4190": "Plate 2 x 2 with Double Inverted Curve, 1 Stud",
    "w_30603": "Brick Sloped 2 x 2 No Studs, with 3 Side Pistons Raised Edges",
    "w_3049c": "Brick Sloped 45° 2 x 1 Double / Inverted with Hollow Bottom",
    "w_6205": "Plate 6 x 16, Studs on 3 Edges",
    "w_22390": "Brick Wedged, Sloped 45° 6 x 8 with Pointed Cutout",
    "w_4202": "Brick 4 x 12",
    "w_2362a": "Panel 1 x 2 x 3 - Solid Studs",
    "w_39611": "Plate 5-Point Star 4 x 4 2/3 with One Stud",
    "w_71771": "Brick Curved 5 x 8 x 2/3 with No Studs on Top",
    "w_5830": "Brick Wedged, Curved 6 x 2 Left, Smooth Inner Walls",
    "w_23949": "Brick Sloped 45° 2 x 6",
    "w_35649": "Tile 1 x 2 Diamond Plain",
    "w_78594": "Panel 2 x 2 x 5 Corner",
    "w_3544": "Wedge Plate 8 x 3, 8° Left",
    "w_4041": "Panel 4 x 4 x 3 Quarter Cylinder",
    "w_2356": "Brick 4 x 6",
    "w_2434": "Brick 2 x 4 x 2 with Studs on Sides",
    "w_49612": "Brick Round Corner 4 x 4 x 2 2/3 Quarter Dome Top",
    "w_3545": "Wedge Plate 8 x 3, 8° Right",
    "w_5847": "Brick Curved Inverted 1 x 2 with 1 x 1 Cutouts",
    "w_98280": "Panel 1 x 6 x 3 with Studs on Sides",
    "w_85970": "Brick Curved 10 x 1",
    "w_6970": "Bracket 1 x 2 - 2 x 6",
    "w_7037": "Brick Wedged, Rounded 2 x 2 with Curved Front, 2 Studs",
    "w_4088": "Brick Curved 1 x 4 x 2 Centre Stud Top",
    "w_33215": "Roof / Tower 6 x 8 x 9",
    "w_30274": "Brick 2 x 3 x 3 with Cutout and Lion Head",
    "w_73304": "Plate Special, Wave / Power Burst / Flame, with Two Studs",
    "w_3535": "Panel 3 x 3 x 2 Quarter Round",
    "w_7826": "Brick Sloped 30° 1 x 1 x 2/3 Double Corner",
    "w_3754": "Brick 1 x 6 x 5",
    "w_15625": "Brick Curved 5 x 8 x 2/3, 4 Studs on Top",
    "w_75539": "Brick Sloped 8 x 5 x 2/3 with 2 x 6 Studs",
    "w_7531": "Plate Round Half 2 x 4 with 1 x 2 Cutout",
    "w_30303": "Plate 6 x 6 x 2/3 Cross with Dome",
    "w_49618": "Brick Sloped 25° 1 x 8 x 3",
    "w_73682": "Brick Curved, Internal Double, 3 x 3 with 1/3 Inverted Cutout, Corner",
    "w_2628": "Plate 8 x 8 x 2/3 with Four 1 x 4 Recessed Edges",
    "w_7828": "Wedge Tile 2 x 2 Left",
    "w_2625": "Wedge Plate 7 x 6 Boat Bow without Stud Notches",
    "w_6212": "Brick 4 x 10",
    "w_89681": "Plate Round Corners Double 4 x 6 with 2 x 2 Cutout and 2 x 6 Raised Studs",
    "w_3395": "Tile 2 x 4 Inverted",
    "w_6806": "Brick Curved 2 x 6 Inverted",
    "w_7829": "Wedge Tile 2 x 2 Right",
    "w_50990b": "Dish 10 x 10 Inverted (Radar) with Solid Studs",
    "w_6192a": "Brick Curved 2 x 4 Double, No Studs, without Groove",
    "w_2341": "Brick Sloped Inverted 45° 3 x 1 Double with 2 Completely Open Studs",
    "w_50948": "Brick Wedged, Curved 4 x 3 Recessed Back with Opening, Two Studs",
    "w_69958": "Plate 16 x 16 x 2/3 with Eight Recessed Edges with 1 x 4 Studs and Four Recessed Centers with 2 x 4 Studs",
    "w_79387": "Plate Round Corners 4 x 4 x 2/3 Circle with 2 x 2 Opening",
    "w_93348": "Brick Wedged, Sloped 4 x 4 Taper, with Stud Notches",
    "w_60373": "Panel 3 x 3 x 5 Quarter Round with 2 1 x 2 Arches (Tree)",
    "w_71772": "Plate 8 x 16 x 2/3 with Six Recessed Edges with 1 x 4 Studs and Recessed Center with 2 x 4 Studs",
    "w_3388": "Brick Wedged, Sloped 1 x 5 x 1 1/3 Left",
    "w_3389": "Brick Wedged, Sloped 1 x 5 x 1 1/3 Right",
    "w_7452": "Bracket 1 x 2 - 2 x 4 Inverted",
    "w_78886": "Brick Wedged, Sloped 65° 2 x 2 x 2 Corner",
    "w_5065": "Panel 6 x 5 x 3 1/3 Curved Top",
    "w_5651": "Brick Round Corner 4 x 4 x 1",
    "w_30183": "Brick Sloped Inverted 45° 6 x 4 Double with Recessed Center",
    "w_30181": "Brick Wedged 4 x 10 with Cut Corner",
    "w_30382": "Brick Wedged, Sloped 2 x 16 Triple",
    "w_30036": "Wedge Plate 8 x 6 x 2/3 with Grille",
    "w_3939": "Brick Sloped 33° 3 x 6",
    "w_14707": "Brick Arch 1 x 12 x 3 Raised Arch",
    "w_28598": "Cone 2 x 2 x 3 Jagged",
    "w_35446": "Plate 6 x 6 Splat Gear, 14 Teeth",
    "w_67440": "Brick Sloped Inverted 60° 1 x 4 x 3",
    "w_65140": "Plate Round Corners 8 x 8",
    "w_75538": "Brick Curved 8 x 8 x 4, Ramp",
    "w_3263": "Plate Round Corners Double 3 x 4 with 1 x 4 Raised Edge Studs",
    "w_5175": "Bracket 2 x 4 - 1 x 4",
    "w_7527": "Brick Curved 2 x 2 x 1 2/3",
    "w_47757": "Brick Wedged, Sloped 4 x 4 Pyramid Center",
    "w_99301": "Brick Sloped 33° 3 x 3 Double Concave",
    "w_3755a": "Brick 1 x 3 x 5 with Side Supports",
    "w_5924": "Brick Round Corner 2 x 2 x 1",
    "w_7825": "Brick Sloped 30° 1 x 3 x 2/3",
    "w_6942": "Dish 5 x 5",
    "w_27928": "Plate 2 x 2 Wedge, Center Stud, 1 x 1/2 Raised Tab",
    "w_83496": "Tile 4 x 8 Inverted",
    "w_30208": "Dome Hemisphere 4 x 4 Multifaceted",
    "w_30144": "Brick 2 x 4 x 3",
    "w_3026": "Plate 6 x 24",
    "w_66787": "Pipe 6 x 6 (Warp Pipe)",
    "w_2937": "Brick Sloped 55° 1 x 6 x 5 with Bottom Stud Holders",
    "w_32084": "Brick Wedged, Sloped 6 x 8 Cutout",
    "w_69906": "Bracket 2 x 3 - 2 x 2, Curved Sides",
    "w_43898": "Dish 3 x 3 Inverted",
    "w_15207": "Panel 1 x 4 x 1 with Rounded Corners",
    "w_11203": "Tile 2 x 2 Inverted",
    "w_4304": "Plate 2 x 2 x 2/3 with Two Studs On Side and Two Raised - Updated Version",
    "w_41682": "Bracket 2 x 2 with 1 x 2 Vertical Studs",
    "w_30503": "Wedge Plate 4 x 4 Cut Corner",
    "w_93606": "Brick Curved 4 x 2 No Studs",
    "w_54383": "Wedge Plate 6 x 3 Right",
    "w_6179": "Plate 4 x 4, Studs on One Edge Plain]",
    "w_92950": "Brick Arch 1 x 6 Raised Arch",
    "w_54384": "Wedge Plate 6 x 3 Left",
    "w_60581": "Panel 1 x 4 x 3",
    "w_23969": "Panel 1 x 2 x 1 with Rounded Corners and 2 Sides",
    "w_85080": "Brick Round Corner 2 x 2 Macaroni with Stud Notch and Reinforced Underside",
    "w_15571": "Brick Sloped 45° 2 x 1 Triple with Inside Stud Holder",
    "w_64799": "Plate 4 x 4 with 2 x 2 Opening",
    "w_87544": "Panel 1 x 2 x 3",
    "w_13547": "Brick Curved Inverted 4 x 1",
    "w_30602": "Brick Curved 2 x 2 with Lip, No Studs",
    "w_65509": "Plate 2 x 4 with Groove and Two Center Studs (Jumper)",
    "w_3045": "Brick Sloped 45° 2 x 2 Double Convex",
    "w_87620": "Brick Wedged 2 x 2 Facet",
    "w_59349": "Panel 1 x 6 x 5",
    "w_27507": "Tile 4 x 4 Curved, Macaroni",
    "w_15395": "Brick Round 2 x 2 Dome Bottom",
    "w_3386": "Plate 1 x 1 x 2/3 Half Round with Side Stud",
    "w_6003": "Plate Round Corner 6 x 6",
    "w_77850": "Plate 1 x 3 Rounded with 3 Open Studs",
    "w_15070": "Plate 1 x 1 with Vertical Tooth",
    "w_22388": "Brick Sloped 45° 1 x 1 x 2/3 Quadruple Convex",
    "w_98100": "Brick Round 2 x 2 Truncated Cone",
    "w_93095": "Panel 1 x 2 x 1 with Rounded Corners and Central Divider",
    "w_2449": "Brick Sloped Inverted 75° 2 x 1 x 3",
    "w_18653": "Brick Curved 1 x 3 x 2 Inverted",
    "w_6180": "Plate 4 x 6, Studs on 3 Edges",
    "w_30165": "Brick Curved 2 x 2, Two Top Studs",
    "w_24309": "Brick Curved 3 x 2 No Studs",
    "w_42022": "Brick Curved 6 x 1",
    "w_48092": "Brick Round Corner 4 x 4 Macaroni Wide with 3 Studs",
    "w_50304": "Wedge Plate 8 x 3, 22° Right",
    "w_2653": "Brick 1 x 4 with Groove",
    "w_6005": "Brick Arch 1 x 3 x 2 Curved Top",
    "w_50305": "Wedge Plate 8 x 3, 22° Left",
    "w_15254": "Brick Arch 1 x 6 x 2 - Thin Top without Reinforced Underside",
    "w_67329": "Brick 1 x 2 x 1 2/3 with 8 Studs on 3 Sides",
    "w_13965": "Brick Arch 1 x 3 x 3",
    "w_13548": "Brick Wedged, Sloped 45° 2 x 2 Corner",
    "w_11833": "Plate Round 4 x 4 with 2 x 2 Round Opening",
    "w_43719": "Wedge Plate 4 x 4 with 2 x 2 Cutout",
    "w_88292": "Brick Arch 1 x 3 x 2",
    "w_4287b": "Brick Sloped Inverted 34° 3 x 1 with Internal Stopper",
    "w_90194": "Wedge Plate 3 x 4 with Stud Notches",
    "w_4287c": "Brick Sloped Inverted 33° 3 x 1 with Internal Stopper and No Front Stud Connection",
    "w_18646": "Plate Round Half 3 x 6 with 1 x 2 Cutout",
    "w_78666": "Brick Curved 2 x 1 with Inverted Cutout",
    "w_86876": "Brick 1 x 2 with 1 Center Stud on 1 Side, Bottom Stud Holder",
    "w_52031": "Brick Wedged, Curved Triple 4 x 6 x 2/3 with 4 Studs",
    "w_15208": "Plate 1 x 2 with Three Teeth",
    "w_47456": "Brick Wedged, Curved 2 x 3 x 2/3 Two Studs, Wing End",
    "w_77844": "Plate 3 x 3 Corner",
    "w_52501": "Brick Sloped Inverted 45° 6 x 1 Double with 1 x 4 Recessed",
    "w_41748": "Brick Wedged, Curved 6 x 2 Left, Inner Ridges",
    "w_4150": "Tile Round 2 x 2 with Bottom Cross",
    "w_43711": "Brick Wedged, Sloped 4 x 2 Triple Right",
    "w_1745": "Plate Round 1 x 2 Half Circle with Stud (Jumper)",
    "w_45677": "Brick Wedged, Curved Triple 4 x 4 x 2/3, 2 Studs",
    "w_70681": "Brick Curved, 3 x 1 with 1/3 Inverted Cutout",
    "w_32059": "Wedge Plate 4 x 6 Cut Corners",
    "w_43710": "Brick Wedged, Sloped 4 x 2 Triple Left",
    "w_6106": "Wedge Plate 6 x 6 Cut Corner",
    "w_30137": "Brick 1 x 4 Palisade",
    "w_5092": "Wedge Tile 1 x 2 Right",
    "w_6215": "Brick Curved 2 x 3",
    "w_42023": "Brick Curved Inverted 6 x 1",
    "w_5091": "Wedge Tile 1 x 2 Notch Left",
    "w_2639": "Plate 4 x 4 Corner",
    "w_41747": "Brick Wedged, Curved 6 x 2 Right, Inner Ridges",
    "w_6182": "Brick Arch 1 x 4 x 2",
    "w_15470": "Plate Round 1 x 1 Swirled Top",
    "w_4490": "Brick Arch 1 x 3",
    "w_68568": "Plate Round Corner 3 x 3 with 2 x 2 Round Cutout",
    "w_77845": "Plate 1 x 4 Rounded with 2 Open Studs",
    "w_43713": "Brick Wedged, Curved Inverted 6 x 4",
    "w_73562": "Bracket 3 x 2 x 1 1/3 with Bottom Stud Holder",
    "w_47397": "Wedge Plate 12 x 3 Left",
    "w_47398": "Wedge Plate 12 x 3 Right",
    "w_14718": "Panel 1 x 4 x 2 with Side Supports - Hollow Studs",
    "w_4595": "Brick 1 x 2 x 2/3 with Studs on Sides",
    "w_6081": "Brick Curved 2 x 4 x 1 1/3",
    "w_85975": "Cone 1.17 x 1.17 x 2/3 (Fez)",
    "w_14395": "Brick Arch 1 x 5 x 4",
    "w_16577": "Brick Arch 1 x 8 x 2 Raised",
    "w_79393": "Tile 3 x 3 Curved, Macaroni",
    "w_5841": "Brick Curved 1 x 2 x 1 with Curved Top",
    "w_47458": "Brick Wedged, Curved 1 x 2 x 2/3 No Studs, Wing End",
    "w_35464": "Brick Sloped Double 45° 1 x 1 x 2/3",
    "w_15706": "Wedge Plate 4 Stud 45° Angle Plate",
    "w_20310": "Brick 1 x 1 with Scroll with Open Stud",
    "w_15533": "Brick 1 x 4 with Masonry Brick Profile",
    "w_68013": "Brick Round, Half 1 x 2",
    "w_79491": "Plate Round Corner 2 x 2 with 1 x 1 Cutout",
    "w_13731": "Brick Curved 10 x 1",
    "w_64225": "Brick Wedged, Curved 4 x 3 No Studs",
    "w_66956": "Brick Wedged, Curved 2 x 2 x 2/3 45°",
    "w_35044": "Plate 4 x 4 with 3 x 3 Quarter Round Cutout",
    "w_43337": "Panel 1 x 4 x 1 with Rounded Corners",
    "w_47753": "Brick Wedged, Curved 4 x 4 No Top Studs",
    "w_1126": "Tile Round 1 x 2",
    "w_87609": "Plate 2 x 6 x 2/3 with 4 Studs on Side, 1 Support Wall on Bottom",
    "w_4216": "Brick 1 x 2 with Groove",
    "w_1750": "Brick Curved Inverted 2 x 2 with 1 x 2 Cutouts",
    "w_2310": "Brick Sloped Inverted 45° 2 x 1 with 2/3 Cutout",
    "w_66857": "Tile Round 2 x 4",
    "w_6564": "Brick Wedged, Angled 3 x 2 Right",
    "w_53119": "Plate Round 1 x 1 Swirled Top / Poo",
    "w_15397": "Plate 3 x 3 Cross",
    "w_23950": "Panel 1 x 3 x 1",
    "w_41948": "Plate 8 x 8 with Rounded End",
    "w_65429": "Wedge Plate 2 x 4 27° Left",
    "w_65426": "Wedge Plate 2 x 4 27° Right",
    "w_30356": "Wedge Plate 6 x 12 Right",
    "w_30355": "Wedge Plate 6 x 12 Left",
    "w_22889": "Brick Sloped Inverted 45° 6 x 2 Double with 2 x 4 Recessed",
    "w_6565": "Brick Wedged, Angled 3 x 2 Left",
    "w_10314": "Brick Curved 1 x 4 x 1 1/3 No Studs",
    "w_27261": "Plate 2 x 3 with Rocks",
    "w_44375b": "Dish 6 x 6 Inverted (Radar) with Solid Studs",
    "w_39739": "Tile 1 x 1 Heart",
    "w_2462": "Brick Wedged 3 x 3 Facet",
    "w_79756": "Brick Curved 1 x 4 x 2/3 Double, No Studs",
    "w_32802": "Brick Sloped Inverted 45° 4 x 1 Double with 1 x 2 Recessed",
    "w_3676": "Brick Sloped Inverted 45° 2 x 2 Double Convex",
    "w_30099": "Brick Curved 1 x 5 x 4 Inverted",
    "w_6223": "Brick 2 x 2 without Inside Ridges",
    "w_44126": "Brick Curved 6 x 2",
    "w_3049d": "Brick Sloped 45° 2 x 1 Double / Inverted with Bottom Stud Holder",
    "w_30504": "Wedge Plate 8 x 8 Cut Corner",
    "w_11291": "Brick Wedged, Curved 3 x 4 x 2/3 Cutout",
    "w_78443": "Wedge Plate 6 x 2 Left",
    "w_43712": "Brick Wedged, Curved 6 x 4 Triple",
    "w_78444": "Wedge Plate 6 x 2 Right",
    "w_33243": "Brick Curved 1 x 3 x 2",
    "w_3044c": "Brick Sloped 45° 2 x 1 Double with Inside Stud Holder",
    "w_30151b": "Brick Round 2 x 2 x 1 2/3 Dome Top, Hollow Stud",
    "w_3684": "Brick Sloped 75° 2 x 2 x 3",
    "w_4588": "Brick Round 1 x 1 with Fins, Open Stud",
    "w_80178": "Brick Wedged, Curved 3 x 2 Right",
    "w_80177": "Brick Wedged, Curved 3 x 2 Left",
    "w_66792": "Plate Round Corners 4 x 4 x 2/3 Circle with Reduced Knobs",
    "w_80015": "Plate Round Corner 5 x 5 with 4 x 4 Round Cutout",
    "w_30562": "Panel 4 x 4 x 6 Quarter Cylinder",
    "w_5520": "Tile Round 2 x 2 Half Circle",
    "w_3563": "Brick Curved 1 x 2 x 2/3 Double Curved Top, No Studs",
    "w_41767": "Brick Wedged, Angled 4 x 2 Right",
    "w_88293": "Brick Round Corner 3 x 3 x 2 Dome Top",
}


NAMES.update(line.split("\t") for line in (ROOT / "tools/piece_names.txt").read_text(encoding="utf-8").splitlines() if "\t" in line and line[0] != "#")


def mould_name(m):
    if m["key"] in NAMES:
        return NAMES[m["key"]]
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
            if hollow(m["part"])[0]:
                elements += dark_disc(cx, y0 + h + stud_h, cz, "y", 0.2 * pitch)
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
        if hollow(m["part"])[1]:
            elements += dark_disc(cx, cy, z1 + 0.2 * pitch, "z", 0.2 * pitch)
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
    if isinstance(obj, dict) and isinstance(obj.get("elements"), list):
        # Minecraft takes model boxes within -16..32 only (a tall part's stand-in went past: its model failed to load)
        for e in obj["elements"]:
            for k in ("from", "to"):
                e[k] = [max(-16.0, min(32.0, c)) for c in e[k]]
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def main():
    ms, cs = moulds(), colours()
    for m in ms:
        write(ASSETS / "models/item" / (m["key"] + ".json"), {"parent": "minecraft:block/block", "textures": {"particle": "studworks:block/plastic"}})
        # The item is drawn from the piece's own mesh (PieceItemRenderer); the model above only gives the base its
        # display (how it's held and turned) and particles.
        write(ASSETS / "items" / (m["key"] + ".json"), {"model": {"type": "minecraft:special", "base": "studworks:item/" + m["key"],
                                                                   "model": {"type": "studworks:piece", "mould": m["key"]}}})
    write(ASSETS / "items/instruction_book.json", {"model": {"type": "minecraft:model", "model": "studworks:item/instruction_book"}})
    write(ASSETS / "models/item/instruction_book.json", {"parent": "minecraft:item/generated", "layer0": None} if False else
          {"parent": "minecraft:item/generated", "textures": {"layer0": "studworks:item/instruction_book"}})
    write(ASSETS / "blockstates/brick_cell.json", {"variants": {"": {"type": "studworks:brick_cell"}}})
    # Pieces hidden from recipe viewers (JEI, EMI, REI read this common tag): 64 colours of every piece would bury them.
    write(ROOT / "src/main/resources/data/c/tags/item/hidden_from_recipe_viewers.json", {"replace": False, "values": ["studworks:" + m["key"] for m in ms]})
    # Plain white plastic: the colour comes from the tint, the shading from the light.
    png(ASSETS / "textures/block/plastic.png", 16, (255, 255, 255, 255))
    # Transparent plastic: the same white, see-through (the tint gives the colour).
    for a in (85, 115, 140, 150, 160, 175, 190):   # Palette.OPACITIES: in the texture, for shader packs leave a tint's alpha out
        png(ASSETS / f"textures/block/plastic_trans_{a}.png", 16, (255, 255, 255, a))
    lang = {
        "itemGroup.studworks": "Studworks",
        "item.studworks.piece": "%1$s %2$s",
        "block.studworks.brick_cell": "Bricks",
        "key.studworks.turn": "Turn piece",
        "key.studworks.anchor": "Choose anchor stud",
        "key.studworks.size": "Change size",
        "studworks.size.1": "Size: 4 times normal (1 stud to a block). B for smaller, Shift+B for bigger.",
        "studworks.size.2": "Size: twice normal (2 studs to a block). B for smaller, Shift+B for bigger.",
        "studworks.size.4": "Size: normal (4 studs to a block). B for smaller, Shift+B for bigger.",
        "studworks.size.8": "Size: a half (8 studs to a block). B for smaller, Shift+B for bigger.",
        "studworks.size.16": "Size: a quarter (16 studs to a block). B for smaller, Shift+B for bigger.",
        "studworks.size.32": "Size: an eighth (32 studs to a block). B for smaller, Shift+B for bigger.",
        "studworks.lifter.far": "It reaches past the land that is loaded: choose a smaller size (B)",
        "studworks.anchor.none": "Anchor: none (the piece's middle goes where you aim). V chooses one.",
        "studworks.anchor.hole": "Anchor %s of %s: this hole goes on the stud you aim at (marked yellow). V for the next.",
        "item.studworks.build_lifter": "Build Lifter",
        "studworks.turn.locked": "It can't turn: it's also held to the other side some other way",
        "studworks.turn.blocked": "It can't turn any further that way",
        "item.studworks.build_copier": "Build Copier",
        "studworks.copier.empty": "Creative: right-click a piece to copy it and every piece joined to it (the build stays)",
        "studworks.copier.place": "Right-click sets down a copy, as many as you like (R turns, V picks which piece joins); Shift+right-click clears it",
        "studworks.lifter.empty": "Right-click a piece: lift it and every piece joined to it",
        "studworks.lifter.holding": "Holding a build of %s pieces",
        "studworks.lifter.place": "Right-click to set it down (R turns it, V picks which piece joins, B shrinks it, Shift+B grows it); Shift+right-click in the air puts the pieces in your inventory",
        "studworks.lifter.part": "Joining piece %s of %s: it goes where you aim, the build follows. V for the next.",
        "studworks.anchor.way": "Way %s of %s: where along the bar, and which way round (marked yellow). V for the next.",
        "studworks.anchor.up": "Way %s of %s: which way up (R turns it about the bar). V for the next.",
        "studworks.anchor.face": "Way %s of %s: which way it faces (R turns it further). V for the next.",
        "studworks.anchor.end": "Way %s of %s: this end goes into the hole you aim at, the rest standing out (marked yellow). V for the next.",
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
        "studworks.book.place_base_hint": "R turns the model, B changes its size. Sneak and right-click to choose another file.",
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
