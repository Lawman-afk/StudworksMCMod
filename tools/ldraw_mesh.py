"""Meshes for parts drawn from their own LDraw geometry (decorative and organic parts: a fish, a banana, a flame).

For each part: every triangle of the part and the files it uses (the LDraw library, cached), less its studs (the mod
draws studs itself, as on every piece), turned into the mod's frame (x the same, y up from the part's lowest point, z
toward the front: LDraw's -z), written as a small binary the mod reads on both sides:
  "SWM5", int faces seen from one side (wound counter-clockwise from outside), 12 floats each (four corners; a
  triangle's third corner twice; LDU); int faces seen from both sides (files without LDraw's back-face marks);
  int boxes, then 6 floats a box (x0 y0 z0 x1 y1 z1): the body for walking, aiming and overlap, as layers 4 LDU high,
  each the bounds of the part within it (layers alike are merged).
It also prints, for each part, its bounds and the connector primitives it uses (studs, clips, bars, holes), with their
places in the mod's frame, so the connectors can be set by hand.

The LDraw library is CC BY 4.0: the mod credits it.

    python tools/ldraw_mesh.py CACHE_DIR PART=key [PART=key ...]
"""
import numpy as np
import json
import math
import re
import os
import struct
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import seen as gaps
import ldraw_peek as lp  # noqa: E402

OUT = os.environ.get("STUDWORKS_MESH_OUT") or os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources", "studworks", "meshes")
STUDS = ("stud.dat", "stud2.dat", "stud2a.dat", "stud6.dat", "stud6a.dat", "stud10.dat", "stud13.dat", "stud15.dat", "stud17a.dat",
         "studp01.dat", "studel.dat", "studline.dat", "stud12.dat", "stud16.dat", "stud18a.dat", "stud20.dat", "stud22.dat", "stud22a.dat",
         "studa.dat", "studh.dat", "studhl.dat", "studhr.dat")
SKIP_TUBES = True
HIDDEN = []
TUBE_RUNS = []     # (each hidden tube: its first and last face in HIDDEN, its base's middle, the way on into the part, its scale)
NOTE = ("stud", "clip", "clh", "joint", "wpin", "axl",  "bar", "axle", "peghole", "connect", "confric", "beamhole", "npeghol", "axlehol", "handle", "finger", "axl2hol", "axl2ho", "axl3hol", "connhol")


def det(m):
    return (m[0][0] * (m[1][1] * m[2][2] - m[1][2] * m[2][1]) - m[0][1] * (m[1][0] * m[2][2] - m[1][2] * m[2][0])
            + m[0][2] * (m[1][0] * m[2][1] - m[1][1] * m[2][0]))


def walk(cache, name, m, t, tris, notes, depth=0, invert=False, certified=True):
    """Every triangle under a file, with LDraw's back-face rules (BFC): in a certified file each face is wound
    counter-clockwise seen from outside (a triangle {corners, False}); faces of uncertified files are seen from both
    sides (a triangle {corners, True})."""
    if depth > 14:
        return
    text = lp.fetch(cache, name)
    lines = text.splitlines()
    cert = certified and any(" ".join(l.split()[:3]).upper().startswith("0 BFC CERTIFY") for l in lines[:40])
    ccw = True
    invert_next = False
    for line in lines:
        f = line.split()
        if not f:
            continue
        if f[0] == "0" and len(f) >= 2 and f[1].upper() == "BFC":
            words = [w.upper() for w in f[2:]]
            if "INVERTNEXT" in words:
                invert_next = True
            if "CW" in words:
                ccw = False
            if "CCW" in words:
                ccw = True
            continue
        if f[0] == "1" and len(f) >= 15:
            sub = " ".join(f[14:]).lower().replace("\\", "/")
            x, y, z = map(float, f[2:5])
            a = list(map(float, f[5:14]))
            mm = lp.mul(m, [a[0:3], a[3:6], a[6:9]])
            tt = lp.apply(m, t, (x, y, z))
            base = sub.split("/")[-1]
            if tris is not HIDDEN:
                note_cylinder(base, mm, tt)
                note_pivot(base, mm, tt)
            if any(base.startswith(k) for k in NOTE) and depth < 6:
                at_ = tt
                if base in ("clip2.dat", "clip9.dat"):
                    # (these clips hold their bar 10 out along their own -z, not at their origin)
                    at_ = tuple(tt[k] - 10 * mm[k][2] for k in range(3))
                if base in ("clip3.dat", "clip6.dat"):
                    # (side clips: the bar lies along their own x, 2 up their own y from their origin)
                    notes.append((base, tuple(tt[k] + 2 * mm[k][1] for k in range(3)), (mm[0][0], mm[1][0], mm[2][0])))
                elif base in ("clip8.dat", "clip11.dat"):
                    # (top clips: the bar lies along their own z, 6 down their own y from their origin)
                    notes.append((base, tuple(tt[k] - 6 * mm[k][1] for k in range(3)), (mm[0][2], mm[1][2], mm[2][2])))
                else:
                    notes.append((base, at_, (mm[0][1], mm[1][1], mm[2][1])))
            inv = invert ^ invert_next ^ (det([a[0:3], a[3:6], a[6:9]]) < 0)
            invert_next = False
            if base in STUDS:
                continue
            upright = abs(mm[1][1]) > 0.9 * math.sqrt(mm[0][1] ** 2 + mm[1][1] ** 2 + mm[2][1] ** 2)
            if SKIP_TUBES and tris is not HIDDEN and upright and (base.startswith("stud4") or base.startswith("stud3")):
                # (upright only: a stud3 lying down is a peg, as a horn's)
                # the underside's tubes: kept apart, not drawn (most of a big plate's faces), but counted for the part's
                # bottom, its stud holes and its true solid
                first = len(HIDDEN)
                walk(cache, sub, mm, tt, HIDDEN, [], depth + 1, inv, cert)
                TUBE_RUNS.append((first, len(HIDDEN), tt, (mm[0][1], mm[1][1], mm[2][1]), base))
                continue
            walk(cache, sub, mm, tt, tris, notes, depth + 1, inv, cert)
        elif f[0] in ("3", "4") and len(f) >= 11:
            invert_next = False
            n = int(f[0])
            v = [lp.apply(m, t, tuple(map(float, f[2 + 3 * k:5 + 3 * k]))) for k in range(n)]
            flip = (not ccw) ^ invert
            # a four-sided face kept whole (drawn as one: its middle, by which see-through faces are sorted, true)
            poly = [v[0]] + v[1:][::-1] if flip else v
            tris.append((poly, not cert))


def layers(tris, step=4.0):
    """Boxes round the body: the surface marked on a grid of 4 LDU cells, each row (along z) filled between its ends,
    rows alike merged across x, then layers alike merged up; each box kept within the part's bounds."""
    lo = [min(p[i] for t in tris for p in t) for i in range(3)]
    hi = [max(p[i] for t in tris for p in t) for i in range(3)]
    cells = {}
    for t in tris:
        # (a point is put in the cell just inside the face, so a face on a cell's edge, as a clip's top, counts for the
        # cell under it, not the one over it)
        u0 = [t[1][k] - t[0][k] for k in range(3)]
        v0 = [t[2][k] - t[0][k] for k in range(3)]
        nv = [u0[1] * v0[2] - u0[2] * v0[1], u0[2] * v0[0] - u0[0] * v0[2], u0[0] * v0[1] - u0[1] * v0[0]]
        nl = math.sqrt(sum(c * c for c in nv)) or 1
        inward = [-c / nl * 0.05 for c in nv]
        cen = [(t[0][k] + t[1][k] + t[2][k]) / 3 for k in range(3)]
        e = max(math.dist(t[0], t[1]), math.dist(t[1], t[2]), math.dist(t[2], t[0]))
        n = max(1, int(math.ceil(e / 1.5)))
        for a in range(n + 1):
            for b in range(n + 1 - a):
                u, v = a / n, b / n
                w = 1 - u - v
                p = [t[0][k] * w + t[1][k] * u + t[2][k] * v for k in range(3)]
                # (and a hair toward the face's middle: the top edge of an upright face, as a clip's bore, stays in its
                # own layer)
                c = tuple(min(int(math.floor((p[k] + inward[k] + (cen[k] - p[k]) * 0.01) / step)), int(math.floor((hi[k] - 1e-4) / step)))
                          for k in range(3))
                # each cell keeps the real extent of the surface in it (a bar 8 wide stays 8 wide)
                r = cells.get(c)
                if r is None:
                    cells[c] = [p[0], p[1], p[2], p[0], p[1], p[2]]
                else:
                    for k in range(3):
                        r[k] = min(r[k], p[k])
                        r[k + 3] = max(r[k + 3], p[k])
    # each row (a layer, an x) in runs along z: cells next to one another, or one cell apart, make one run (a hollow a
    # cell wide is filled; a wider one, as inside a barrel, stays open)
    cols = {}
    for (cx, cy, cz) in cells:
        cols.setdefault((cy, cx), []).append(cz)
    rows = {}
    for key, zs in cols.items():
        zs.sort()
        runs, cur = [], [zs[0], zs[0]]
        for z in zs[1:]:
            if z - cur[1] <= 2:
                cur[1] = z
            else:
                runs.append(cur)
                cur = [z, z]
        runs.append(cur)
        out_runs = []
        for z0, z1 in runs:
            e = None
            for z in range(z0, z1 + 1):
                c = cells.get((key[1], key[0], z))
                if c:
                    e = list(c) if e is None else [min(e[k], c[k]) for k in range(3)] + [max(e[k + 3], c[k + 3]) for k in range(3)]
            out_runs.append(e)
        rows[key] = out_runs
    boxes = []
    for cy in sorted(set(k[0] for k in rows)):
        open_runs = []                                          # [last x, extent]
        for cx in sorted(k[1] for k in rows if k[0] == cy):
            nxt = []
            for e in rows[(cy, cx)]:
                for r in open_runs:
                    if r[0] == cx - 1 and abs(r[1][2] - e[2]) < 1 and abs(r[1][5] - e[5]) < 1:
                        open_runs.remove(r)
                        nxt.append([cx, [min(r[1][k], e[k]) for k in range(3)] + [max(r[1][k + 3], e[k + 3]) for k in range(3)]])
                        break
                else:
                    nxt.append([cx, list(e)])
            boxes.extend(r[1] for r in open_runs)
            open_runs = nxt
        boxes.extend(r[1] for r in open_runs)
    # up: a box over one with the same x and z
    out = []
    for b in sorted(boxes, key=lambda b: b[1]):
        for o in out:
            if all(abs(o[k] - b[k]) < 1 for k in (0, 2, 3, 5)) and abs(o[4] - b[1]) < step:
                o[4] = max(o[4], b[4])
                break
        else:
            out.append(list(b))
    for o in out:
        if o[4] - o[1] < 0.5:                                    # (a flat layer: give it some thickness)
            o[4] = o[1] + 0.5
    return out


STUD_TOPS = ("stud.dat", "stud2.dat", "stud2a.dat", "studp01.dat", "stud6.dat", "stud6a.dat",
             # (cut at a round part's rim, without base edges, with a window's bump hole, for octagonal parts: studs all the same)
             "stud10.dat", "stud13.dat", "stud15.dat", "stud17a.dat", "studa.dat", "studh.dat", "studhl.dat", "studhr.dat")
TUBES_WIDE = ("stud4.dat", "stud4a.dat", "stud4s.dat", "stud4o.dat", "stud4h.dat")
TUBES_POST = ("stud3.dat", "stud3a.dat")
HOLE_RINGS = ("peghole.dat", "npeghole.dat", "beamhole.dat", "peghole2.dat")   # (connhole marks a hole's middle: not a ring)


def inside_solid(q, tris):
    """Whether a point is inside the part's solid: rays along three ways each cross its faces an odd number of times
    if inside; the most of three decides (an LDraw mesh is not quite sealed: a ray through a hairline gap miscounts)."""
    votes = sum(_odd(q, tris, d) for d in ((1.0, 1.3e-3, 2.7e-3), (2.1e-3, 1.0, 1.7e-3), (1.1e-3, 2.3e-3, 1.0)))
    return votes >= 2


_RAYS = {}


def _odd(q, tris, d):
    """The crossings of one ray, all faces at once (the parts of it that hold for every point are kept per part)."""
    key = (id(tris), len(tris), d)
    r = _RAYS.get(key)
    if r is None:
        if len(_RAYS) > 12:
            _RAYS.clear()
        t = np.asarray(tris, dtype=float).reshape(-1, 3, 3)
        a, e1, e2 = t[:, 0], t[:, 1] - t[:, 0], t[:, 2] - t[:, 0]
        dv = np.array(d)
        p = np.cross(dv, e2)
        dt = np.einsum("ij,ij->i", e1, p)
        ok = np.abs(dt) >= 1e-12
        r = _RAYS[key] = (tris, a[ok], e1[ok], e2[ok], p[ok], 1 / dt[ok], dv)
    _, a, e1, e2, p, inv, dv = r
    s = np.asarray(q, dtype=float) - a
    u = np.einsum("ij,ij->i", s, p) * inv
    k = (u >= 0) & (u <= 1)
    s, e1, e2, u, inv = s[k], e1[k], e2[k], u[k], inv[k]
    c = np.cross(s, e1)
    v = c @ dv * inv
    return int(np.count_nonzero((v >= 0) & (u + v <= 1) & (np.einsum("ij,ij->i", e2, c) * inv > 0))) % 2 == 1


# ---- Pins, axles, bars, bar holes: found along the lines of the part's own cylinders and measured on its true solid ----

_CYL = re.compile(r"^\d+-\d+cyl[ioc]2?\.dat$")
AXLES = ("axle.dat", "axlehol8.dat", "axlehol9.dat", "axleend.dat", "axleend2.dat", "axleend20.dat", "axlesphe.dat", "axleho10.dat", "axleho12.dat")
PINS = ("connect", "confric")
CYLS_CONV = []
PIN_TITLE = [False]
WHEEL = [False]
KEEP_HOLES = set()
CYLS = []           # (kind "bar" | "pin" | "axle", a point on the line, its direction), LDraw frame


def note_cylinder(base, mm, tt):
    ax = (mm[0][1], mm[1][1], mm[2][1])
    if _CYL.match(base):
        rx, rz = math.sqrt(sum(mm[i][0] ** 2 for i in range(3))), math.sqrt(sum(mm[i][2] ** 2 for i in range(3)))
        if abs(rx - rz) < 0.05 and abs(rx - 4) < 0.3:
            CYLS.append(("bar", tt, ax))
        elif abs(rx - rz) < 0.05 and abs(rx - 6) < 0.3:
            CYLS.append(("six", tt, ax))
    elif base in AXLES:
        CYLS.append(("axle", tt, ax if not base.startswith("axleend") else tuple(2.5 * a for a in ax)))
    elif base.startswith(PINS) and not base.startswith(("connhol", "confricrib")):
        CYLS.append(("pin", tt, ax))


def unit(v):
    n = math.sqrt(sum(c * c for c in v)) or 1
    return tuple(c / n for c in v)


def crossings(q, d, T, stops):
    """Where the line through q along d is inside the part, as its ends in turn (in, out, in, out). A face crossed says by
    its winding whether the line goes in or out there, so a part not quite sealed (a pin's open foot on a brick's
    face, an axle's on a collar) still reads right: a way out or in that is missing is found by going along the
    connectors' own cylinders from there ({@code stops}: the stretch each fills) as far as they join on."""
    a, e1, e2 = T
    p = np.cross(d, e2)
    dt = np.einsum("ij,ij->i", e1, p)
    ok = np.abs(dt) > 1e-9
    a, e1, e2, p, dt = a[ok], e1[ok], e2[ok], p[ok], dt[ok]
    inv = 1 / dt
    s = q - a
    u = np.einsum("ij,ij->i", s, p) * inv
    c = np.cross(s, e1)
    v = c @ d * inv
    k = (u >= 0) & (v >= 0) & (u + v <= 1)
    t = (np.einsum("ij,ij->i", e2, c) * inv)[k]
    into = dt[k] > 0

    def reach(x, way):
        going = True
        while going:
            going = False
            for lo, hi in stops:
                if way < 0 and lo < x - 0.05 and hi > x - 1.2 or way > 0 and hi > x + 0.05 and lo < x + 1.2:
                    x, going = lo if way < 0 else hi, True
        return x
    out, start, last = [], None, -1e9
    for i in np.lexsort((into, t)):                              # (out before in at one place)
        at = float(t[i])
        if into[i]:
            if start is None:
                start = at
        elif start is not None:
            if at - start > 0.01:
                out += [start, at]
            start = None
        elif not out or at - last > 0.05:
            x = max(reach(at, -1), last)
            if x < at - 0.05:
                out += [x, at]
        last = at
    if start is not None:
        x = reach(start, 1)
        if x > start + 0.05:
            out += [start, x]
    return np.array(out)


def line_solid(c, u, p1, p2, offs, T, stops=()):
    """For each offset (a, b) from a line: where the ray beside it is inside the part."""
    return [crossings(c + p1 * (a + 0.013) + p2 * (b + 0.021), u, T, stops) for a, b in offs]


def rod_skin(m, ways, T):
    """Whether m is inside a bar by its skin: looking out from it, each way the first face is 4 off and faces out."""
    a, e1, e2 = T
    for d in ways:
        d = d + np.array([0.011, 0.007, 0.013])
        p = np.cross(d, e2)
        dt = np.einsum("ij,ij->i", e1, p)
        ok = np.abs(dt) > 1e-9
        s = m - a[ok]
        inv = 1 / dt[ok]
        x = np.einsum("ij,ij->i", s, p[ok]) * inv
        c = np.cross(s, e1[ok])
        v = c @ d * inv
        t = np.einsum("ij,ij->i", e2[ok], c) * inv
        k = (x >= 0) & (v >= 0) & (x + v <= 1) & (t > 0.05)
        if not k.any():
            return False
        j = np.argmin(np.where(k, t, 1e9))
        if dt[ok][j] > 0 or not 3.5 < t[j] < 4.2:
            return False
    return True


bores = []          # (round Technic holes drawn of plain cylinders, found by lines_of)


def lines_of(tris, tops, taken):
    """Shaft runs, bar runs and bar holes along the noted cylinders' lines (mod frame).
    tops: the part's studs; taken: its Technic holes. Gives shafts {x, y, z, axis, length, cross}, bars {middle, axis,
    length, free ends (1: +, 2: -)} and bar holes {mouth, way out, depth, through}, and what looks like a joint and
    was not taken."""
    P = np.asarray(tris, dtype=float).reshape(-1, 3, 3)
    T = (P[:, 0], P[:, 1] - P[:, 0], P[:, 2] - P[:, 0])
    ring = [(math.cos(math.pi * (k + 0.21) / 4), math.sin(math.pi * (k + 0.21) / 4)) for k in range(8)]
    lines = []
    for kind, c, full in CYLS_CONV:
        u = np.array(unit(full))
        c = np.array(c, dtype=float)
        ends = (c, c + (np.array(full) if kind != "pin" else u * -20.0))
        for l in lines:
            if abs(l[1] @ u) > 0.9995:
                rel = c - l[0]
                if np.linalg.norm(rel - l[1] * (rel @ l[1])) < 0.15:
                    l[2].add(kind)
                    l[3].append(sorted(float((e - l[0]) @ l[1]) for e in ends))
                    break
        else:
            lines.append([c, u, {kind}, [sorted(float((e - c) @ u) for e in ends)]])
    shafts, bars, holes, grips = [], [], [], []
    bores.clear()
    for c, u, kinds, stops in lines:
        p1 = np.array([1.0, 0, 0]) if abs(u[0]) < 0.9 else np.array([0, 1.0, 0])
        p1 = p1 - u * (p1 @ u)
        p1 /= np.linalg.norm(p1)
        p2 = np.cross(u, p1)
        if "axle" in kinds:
            # the cross's own turn about its line: the way its arms lie (tried at quarter and eighth turns)
            best, bt = -1, 0
            for k in range(8):
                a = math.pi / 16 * k
                q = [np.array([math.cos(a + math.pi / 2 * j), math.sin(a + math.pi / 2 * j)]) * 5.2 for j in range(4)]
                ts = line_solid(c, u, p1, p2, q, T, stops)
                ln = min(sum(t[1::2] - t[::2]) if len(t) else 0 for t in ts)
                d = line_solid(c, u, p1, p2, [tuple(np.array([math.cos(a + math.pi / 4 + math.pi / 2 * j), math.sin(a + math.pi / 4 + math.pi / 2 * j)]) * 5.2) for j in range(4)], T, stops)
                ln -= max(sum(t[1::2] - t[::2]) if len(t) else 0 for t in d)
                if ln > best + 0.5:
                    best, bt = ln, a
            p1, p2 = p1 * math.cos(bt) + p2 * math.sin(bt), p2 * math.cos(bt) - p1 * math.sin(bt)
        groups = {"c": [(0, 0)], "r2.6": [(2.6 * a, 2.6 * b) for a, b in ring], "r3.4": [(3.4 * a, 3.4 * b) for a, b in ring], "r4.9": [(4.9 * a, 4.9 * b) for a, b in ring],
                  "r7": [(7.1 * a, 7.1 * b) for a, b in ring], "r5.2": [(5.2 * a, 5.2 * b) for a, b in ring],
                  "x": [(5.2, 0), (-5.2, 0), (0, 5.2), (0, -5.2)], "d": [(3.9, 3.9), (-3.9, 3.9), (3.9, -3.9), (-3.9, -3.9)]}
        ray = {g: line_solid(c, u, p1, p2, o, T, stops) for g, o in groups.items()}
        cuts = np.unique(np.round(np.concatenate([t for ts in ray.values() for t in ts] + [np.zeros(1)]), 2))
        if len(cuts) < 2:
            continue
        mids = (cuts[:-1] + cuts[1:]) / 2

        def count(g):
            return sum((np.searchsorted(t, mids) % 2).astype(int) for t in ray[g])
        n = {g: count(g) for g in ray}
        if "bar" in kinds:                                      # (a rod between two closed blocks: only its skin tells)
            for i in np.nonzero((cuts[1:] - cuts[:-1] > 3) & (n["c"] + n["r3.4"] + n["r4.9"] == 0))[0]:
                if rod_skin(c + u * mids[i], (p1, p2, -p1, -p2), T):
                    n["c"][i], n["r2.6"][i], n["r3.4"][i] = 1, 8, 8

        def runs(ok, gap=0.0):
            out = []
            for i in np.nonzero(ok)[0]:
                a, b = cuts[i], cuts[i + 1]
                if out and a - out[-1][1] <= gap + 1e-6:
                    out[-1][1] = b
                else:
                    out.append([a, b])
            return out
        clear = n["c"] + n["r2.6"] + n["r3.4"] == 0

        def open_at(t):
            i = np.searchsorted(cuts, t) - 1
            return i < 0 or i >= len(mids) or n["c"][i] + n["r2.6"][i] + n["r3.4"][i] + n["r5.2"][i] == 0
        shaft_run = []
        if "axle" in kinds:
            slim = (n["d"] == 0) & (n["r7"] == 0)
            whole_x = slim & (n["x"] == 4)
            for a, b in runs(whole_x, 0.6):
                k = (mids > (shaft_run[-1][1] if shaft_run else a)) & (mids < a)
                if shaft_run and a - shaft_run[-1][1] < 4 and np.all(slim[k] & (n["c"][k] == 1)):
                    shaft_run[-1] = (shaft_run[-1][0], b, True)      # (a notch between: one axle, its middle whole there)
                else:
                    shaft_run.append((a, b, True))
        if "pin" in kinds or "six" in kinds and PIN_TITLE[0]:   # (a pin drawn of plain cylinders: told by the part's name)
            for a, b in runs((n["r5.2"] >= 4) & (n["r7"] == 0) & (n["d"] > 0), 1.6):
                shaft_run.append((a, b, False))
        for a, b, cross in shaft_run:
            if b - a < 5:
                continue
            if cross:                                            # (its rounded tips: 0.5 short of the full length)
                for x, y in runs(n["c"] == 1, 0.05):
                    if x <= b and b < y < b + 1.5 and open_at(y + 0.6):
                        b = y + 0.5
                    if y >= a and a - 1.5 < x < a and open_at(x - 0.6):
                        a = x - 0.5
            fa, fb = open_at(a - 0.6), open_at(b + 0.6)          # (a free tip: nothing on the line past it)
            if not fa and not fb and b - a < 14:
                continue
            ln = b - a
            # (a run ends short of its length at its base: the collar, or the rounded foot of an axle)
            whole = math.ceil((ln - 1.0) / 10) * 10 if ln % 10 > 5 else round(ln / 10) * 10
            whole = max(10, whole)
            if fa and fb:
                start, way = a + (ln - whole) / 2, 1
            elif fb:
                start, way = b, -1
            else:
                start, way = a, 1
            left, at = whole, start
            while left > 0:
                seg = 20 if left >= 20 else 10
                m = c + u * (at + way * seg / 2)
                shafts.append((*m, *u, float(seg), 1.0 if cross else 0.0))
                at += way * seg
                left -= seg
        # a round hole drawn of plain cylinders (a wheel's, a panel's): right through, or in a wheel open to one side
        if "six" in kinds and not shaft_run:
            for a, b in runs((n["c"] + n["r2.6"] + n["r3.4"] + n["r5.2"] == 0) & (n["r7"] >= 6), 1.2):
                if b - a < 7 or any(abs(np.array(h[3:6]) @ u) > 0.999 and np.linalg.norm((np.array(h[:3]) - c) - u * ((np.array(h[:3]) - c) @ u)) < 1 for h in taken):
                    continue
                if any(abs(np.array(st[3:]) @ u) > 0.999 and np.linalg.norm((np.array(st[:3]) - c) - u * ((np.array(st[:3]) - c) @ u)) < 1 for st in tops):
                    continue

                def far(t, way):
                    return all(open_at(t + way * d) for d in (0.7, 3, 9))
                if (far(a, -1) and far(b, 1)) or WHEEL[0] and (far(a, -1) or far(b, 1)):
                    m = c + u * (a + b) / 2
                    bores.append((*m, *u, round(float(b - a), 1), 0.0))
        on_shaft = [(a - 1, b + 1) for a, b, _ in shaft_run]
        on_line = []                                            # (a bar on this line: what is round it is no clip)
        if "bar" in kinds:
            for a, b in runs((n["r2.6"] == 8) & (n["r3.4"] == 8) & (n["r4.9"] <= 2), 0.3):
                if b - a < 5.5 or any(a > x and b < y for x, y in on_shaft):
                    continue
                ends = (1 if open_at(b + 4) and open_at(b + 6) else 0) + (2 if open_at(a - 4) and open_at(a - 6) else 0)
                # (a rounded tip: the bar goes on to where its middle ends)
                core = runs(n["c"] + (n["r2.6"] >= 4) > 0, 0.05)
                for x, y in core:
                    if ends & 1 and x <= b and b < y < b + 4:
                        b = y
                    if ends & 2 and y >= a and a - 4 < x < a:
                        a = x
                on_line.append((a, b))
                if b - a < 7.5 and not ends:
                    continue
                bars.append((*(c + u * (a + b) / 2), *u, round(float(b - a), 2), float(ends)))
            # a clip: round most of the bar, open to the outside on one side
            side = np.array([(np.searchsorted(t, mids) % 2) for t in ray["r4.9"]]) + np.array([(np.searchsorted(t, mids) % 2) for t in ray["r7"]])
            gap = np.zeros(len(mids), dtype=bool)
            for k in range(8):
                gap |= (side[k] == 0) & (side[(k + 1) % 8] == 0)
            loose = (n["c"] + n["r2.6"] == 0) & (n["r3.4"] <= 3)   # (a clip's lips stand a little into the bar's room)
            for a, b in runs(loose & gap & (n["r4.9"] >= 3), 0.6):
                if 5 < b - a < 10.5 and not shaft_run and not any(a < y - 0.5 and b > x + 0.5 for x, y in on_line):
                    grips.append((*(c + u * (a + b) / 2), *u))
            for a, b in runs(clear & ~gap & (n["r4.9"] >= 6), 0.6):
                if b - a < 5.5 or shaft_run:                    # (a pin's own bore is no place for a bar here)
                    continue
                at_stud = False
                for st in tops:
                    rel = np.array(st[:3]) - c
                    if abs(np.array(st[3:]) @ u) > 0.999 and np.linalg.norm(rel - u * (rel @ u)) < 1 and a - 6 < rel @ u < b + 6:
                        at_stud = True                          # (an open stud's: HollowStuds has it)
                if at_stud or any(abs(np.array(h[3:6]) @ u) > 0.999 and np.linalg.norm((np.array(h[:3]) - c) - u * ((np.array(h[:3]) - c) @ u)) < 1 for h in taken):
                    continue

                def mouth(t):
                    i = np.searchsorted(cuts, t) - 1
                    return i < 0 or i >= len(mids) or bool(clear[i])
                oa, ob = mouth(a - 0.3) and mouth(a - 3), mouth(b + 0.3) and mouth(b + 3)
                thr = 1.0 if oa and ob else 0.0
                if oa:
                    holes.append((*(c + u * a), *(-u), round(float(b - a), 2), thr))
                if ob:
                    holes.append((*(c + u * b), *u, round(float(b - a), 2), thr))
    return shafts, bars, holes, grips


# ---- Pivots: click hinges, ball joints, wheel pins, wheels in tyres ----

# a finger's own pivot in its primitive's frame, the way back to the body, and its kind (the nubs a finger turns on)
FINGERS = {**{k: ((0, 0, -10), (0, 0, 1), "f1") for k in ("clh1", "clh3", "clh6", "clh6d", "clh6u", "clh15")},
           **{k: ((0, -7, 0), (0, 1, 0), "f1") for k in ("clh2", "clh9", "clh12", "clh13")},
           "clh8": ((0, 0, -7), (0, 0, 1), "f1"),
           **{k: ((0, 0, 4), (0, 0, -1), "f2") for k in ("clh4", "clh7", "clh10", "clh11")},
           **{k: ((0, 0, 10), (0, 0, -1), "f2") for k in ("clh5", "clh14")}}      # (for arms: six longer)
MATE = {"f1": "f2", "f2": "f1", "ball8": "socket8", "socket8": "ball8", "wpin": "whub", "whub": "wpin", "stub": "fork", "fork": "stub", "cap": "face", "face": "cap", "ball10": "socket10", "socket10": "ball10",
        "swivel_base": "swivel_top", "swivel_top": "swivel_base", "lever_base": "lever_stick", "lever_stick": "lever_base"}
PAIRS = [l for l in open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "pivots.txt"), encoding="utf-8").read().splitlines() if l and l[0] != "#"]
PIVS = []           # (kind, point, axis, arm, reach, half), LDraw frame


def note_pivot(base, mm, tt):
    b = base[:-4]
    if b == "8-8sphe" and 7.8 < math.dist((0, 0, 0), [mm[i][0] for i in range(3)]) < 8.2:
        for ax in ((0, 1, 0), (1, 0, 0)):                       # (a towball drawn as a plain ball; its arm: see main)
            PIVS.append(("ball8", tuple(tt), ax, None, 11, 11))
        return

    def pt(p):
        return lp.apply(mm, tt, p)

    def way(v):
        return tuple(sum(mm[i][k] * v[k] for k in range(3)) for i in range(3))
    if b in FINGERS:
        at, arm, kind = FINGERS[b]
        PIVS.append((kind, pt(at), way((1, 0, 0)), way(arm), 8, 11))
    elif b == "joint8ball" or b.startswith("joint8socket") and b != "joint8socket3":
        k = "ball8" if b == "joint8ball" else "socket8"
        for ax in ((0, 1, 0), (1, 0, 0)):                       # (a ball turns every way: about either, by the anchor key)
            PIVS.append((k, pt((0, 0, 0)), way(ax), way((0, 0, 1)), 11, 11))
    elif b in ("wpin", "wpin2a", "wpin5a"):
        PIVS.append(("wpin", pt((0, 0, 0)), way((0, -1, 0)), way((1, 0, 0)), 5.5, 14))
    elif b in ("wpinhol2", "wpinhole"):
        PIVS.append(("whub", pt((0, -1, 0)), way((0, -1, 0)), way((-1, 0, 0)), 5.5, 14))
        if b == "wpinhole":
            PIVS.append(("whub", pt((0, 0, 0)), way((0, 1, 0)), way((-1, 0, 0)), 5.5, 14))


def pivots_of(ybot):
    out = []
    for kind, p, ax, arm, reach, half in PIVS:
        q = (p[0], ybot - p[1], -p[2])
        u, r = unit((ax[0], -ax[1], -ax[2])), unit((arm[0], -arm[1], -arm[2]))
        if any(o[0] == kind and math.dist(o[1], q) < 0.5 and abs(sum(o[2][k] * u[k] for k in range(3))) > 0.99 for o in out):
            continue                                            # (a two-finger hinge is two halves on one pivot)
        out.append((kind, q, u, r, reach, half))
    return out


def stud_seat(x, z, tris, lo, top, firm=False, origin=None):
    """The height a stud goes in at under (x, z), or None: from below, its round room (radius 5.4, 3 high) is empty all the
    way up to there, and it is held there: something beside it (radius 6.7 to 8) on at least two sides across from one
    another, or round it. origin: the part's top plane; a seat within 1.6 of a whole number of plates down from it is
    there (a wall that dips past the plane, a curve running into it, reads a little low)."""
    P = np.asarray(tris, dtype=float).reshape(-1, 3, 3)
    near = (P[:, :, 0].min(1) < x + 13) & (P[:, :, 0].max(1) > x - 13) & (P[:, :, 2].min(1) < z + 13) & (P[:, :, 2].max(1) > z - 13)
    P = P[near]
    if not len(P):
        return None
    T = (P[:, 0], P[:, 1] - P[:, 0], P[:, 2] - P[:, 0])
    up = np.array([0.0, 1.0, 0.0])
    room = [(0, 0)] + [(r * math.cos(a), r * math.sin(a)) for r in (3, 5.4) for a in [math.pi * (k + 0.21) / 4 for k in range(8)]]
    rays = [crossings(np.array([x + a + 0.013, lo - 5, z + b + 0.021]), up, T, ()) for a, b in room]
    ceil = min([float(r[0]) + lo - 5 for r in rays if len(r)] or [top])     # (how high the stud's room is open)
    walls = [[crossings(np.array([x + r * math.cos(a) + 0.013, lo - 5, z + r * math.sin(a) + 0.021]), up, T, ()) for r in (6.7, 8.3)]
             for a in [math.pi * k / 8 for k in range(16)]]
    levels = sorted({round(float(v), 2) for v in P[:, :, 1].ravel() if lo - 0.01 <= v <= ceil - 2.9})
    def grip(y):
        return [any((np.searchsorted(r, y + 1.5 - lo + 5) % 2) for r in pair) for pair in walls]
    for y in levels:
        held = grip(y)
        if firm and not (sum(held) >= 7 and all(any(held[(q + d) % 16] for d in (-1, 0, 1)) for q in (0, 4, 8, 12))):
            continue                                            # (found by looking, not by a tube: held on all four sides)
        if any(held[k] and any(held[(k + 8 + d) % 16] for d in (-1, 0, 1)) for k in range(8)):
            if origin is not None:
                whole = origin - 8 * round((origin - y) / 8)
                if abs(whole - y) <= 1.6 and whole <= ceil - 2.4 and sum(grip(whole)) >= 4:
                    return whole
            return y
    return None


def tube_seen(base, up, radius, foot, drawn, solid):
    """Whether an underside's tube must be drawn: its bore runs on open past its base (a hole through the part goes down
    it: left out, the hole's lower wall is missing), or it can be seen from the side (it stands out below the part)."""
    if all(not inside_solid((base[0], base[1] + up * k, base[2]), solid) for k in (1, 2, 3)):
        return True
    y = foot + 0.5
    for k in range(8):
        a = math.pi * 2 * (k + 0.37) / 8
        dx, dz = math.cos(a), math.sin(a)
        if not _hit((base[0] + dx * (radius + 0.2), y, base[2] + dz * (radius + 0.2)), (dx, 1e-4, dz), drawn):
            return True
    return False


def _hit(q, d, tris):
    """Whether a ray meets any of the faces."""
    for a, b, c in tris:
        e1 = [b[k] - a[k] for k in range(3)]
        e2 = [c[k] - a[k] for k in range(3)]
        px, py, pz = d[1] * e2[2] - d[2] * e2[1], d[2] * e2[0] - d[0] * e2[2], d[0] * e2[1] - d[1] * e2[0]
        dt = e1[0] * px + e1[1] * py + e1[2] * pz
        if abs(dt) < 1e-12:
            continue
        s = [q[k] - a[k] for k in range(3)]
        u = (s[0] * px + s[1] * py + s[2] * pz) / dt
        if u < 0 or u > 1:
            continue
        qx, qy, qz = s[1] * e1[2] - s[2] * e1[1], s[2] * e1[0] - s[0] * e1[2], s[0] * e1[1] - s[1] * e1[0]
        v = (d[0] * qx + d[1] * qy + d[2] * qz) / dt
        if v >= 0 and u + v <= 1 and (e2[0] * qx + e2[1] * qy + e2[2] * qz) / dt > 0:
            return True
    return False


def room(x, z, tris):
    """Whether a stud fits up into the underside at (x, z): no face crosses the stud's space there (from 0.5 up to 4)."""
    for t in tris:
        (ax, ay, az), (bx, by, bz), (cx, cy, cz) = t
        d = (bz - cz) * (ax - cx) + (cx - bx) * (az - cz)
        if abs(d) < 1e-9:
            continue
        w1 = ((bz - cz) * (x - cx) + (cx - bx) * (z - cz)) / d
        w2 = ((cz - az) * (x - cx) + (ax - cx) * (z - cz)) / d
        w3 = 1 - w1 - w2
        if w1 < 0 or w2 < 0 or w3 < 0:
            continue
        y = w1 * ay + w2 * by + w3 * cy
        if 0.5 < y < 4:
            return False
    return True


def joints(notes, ybot, lo, hi, bottom=None, bottom_all=None):
    """The part's joints from its LDraw primitives, in the mod's frame: studs {x, y, z, nx, ny, nz}; stud holes
    {x, z, y} (around each underside tube: a wide one has four, a 1-wide post two along the part's length; none found
    and no Technic hole or clip, the footprint's grid); Technic holes {x, y, z, ax, ay, az, len, cross} (a hole's two
    rings, or a sized hole primitive); clips {x, y, z, ax, ay, az} (the bar's axis)."""
    def conv(p, d):
        return (p[0], ybot - p[1], -p[2]), (d[0], -d[1], -d[2])

    def norm(v):
        n = math.sqrt(sum(c * c for c in v)) or 1
        return tuple(c / n for c in v), n

    studs, holes, tech, clips, rings = [], [], [], [], []
    tubes = []                                                   # (upright tubes: (centre, foot, wide))
    for base, p, d in notes:
        q, v = conv(p, d)
        u, n = norm(v)
        if base in STUD_TOPS and abs(n - 1) < 0.05:
            studs.append((q[0], q[1], q[2], -u[0], -u[1], -u[2]))
        elif (base in TUBES_WIDE or base in TUBES_POST) and abs(u[1]) > 0.9:   # (upright tubes only: one lying in a slope is no stud hole)
            y = max(0.0, q[1] - 4 * abs(v[1]))                  # (a first guess; the underside there decides, below)
            tubes.append((q, y, base in TUBES_WIDE))
            if base in TUBES_WIDE:
                cand = [(q[0] + dx, q[2] + dz) for dx in (-10, 10) for dz in (-10, 10)]
            elif hi[0] - lo[0] >= hi[2] - lo[2]:
                cand = [(q[0] - 10, q[2]), (q[0] + 10, q[2])]
            else:
                cand = [(q[0], q[2] - 10), (q[0], q[2] + 10)]
            for x, z in cand:
                if lo[0] - 0.5 < x < hi[0] + 0.5 and lo[2] - 0.5 < z < hi[2] + 0.5:
                    holes.append((x, z, y))
        elif base in HOLE_RINGS or (base.startswith("npeghol") and n < 9):
            rings.append((q, u))
        elif base.startswith(("axlehol", "axl2hol", "axl2ho", "axl3hol")) and n >= 2:      # (a sized npeghol is a beam's channel, not a hole)
            c = tuple(q[k] + v[k] / 2 for k in range(3))
            tech.append([c, u, n, base.startswith("ax"), False])
        elif base.startswith("clip"):
            clips.append((q[0], q[1], q[2], u[0], u[1], u[2]))
    # rings on one line make a hole from the first to the last (a beam's middle ring lies inside its hole), rings more
    # than 40 apart being two holes; a lone ring, a hole 20 deep from it
    used = set()
    for i, (qa, ua) in enumerate(rings):
        if i in used:
            continue
        line = [0.0]
        used.add(i)
        for j, (qb, ub) in enumerate(rings):
            if j in used:
                continue
            rel = [qb[k] - qa[k] for k in range(3)]
            along = sum(rel[k] * ua[k] for k in range(3))
            off = math.sqrt(max(0, sum(c * c for c in rel) - along * along))
            if off < 0.5 and abs(sum(ua[k] * ub[k] for k in range(3))) > 0.99:
                line.append(along)
                used.add(j)
        line.sort()
        runs = [[line[0]]]
        for a in line[1:]:
            if a - runs[-1][-1] > 40:
                runs.append([a])
            elif a - runs[-1][-1] > 0.5:
                runs[-1].append(a)
        for run in runs:
            if len(run) > 1:
                mid = (run[0] + run[-1]) / 2
                tech.append([tuple(qa[k] + ua[k] * mid for k in range(3)), ua, run[-1] - run[0], False, False])
            else:
                # (the ring faces into its hole: on the side where the part is, as its own facing says)
                tech.append([tuple(qa[k] + ua[k] * (run[0] + 10) for k in range(3)), ua, 20.0, False, True])
    merged = []
    for t in tech:
        for m in merged:
            if math.dist(m[0], t[0]) < 1 and abs(sum(m[1][k] * t[1][k] for k in range(3))) > 0.99:
                m[3] = m[3] or t[3]
                if m[4] and not t[4] or m[4] == t[4] and t[2] > m[2]:
                    m[0], m[2], m[4] = t[0], t[2], t[4]      # (a measured hole over a guess; then the longer)
                break
        else:
            merged.append(t)
    tubes_found = bool(holes)
    raised = any(h[2] > 0.5 for h in holes)
    if (not merged and not clips or holes) and bottom:
        # (with tubes too: an arch's legs have flat undersides, its tubes are under its raised middle)
        # No tube to go by: the stud grid of the underside's flat part, from its edge (a 1x2 brick without its tube;
        # an inverted curve's flat end only).
        # cells on the stud grid (lined up with the part's studs, or its underside's edge), each with the underside
        # inside it (not only on its border: the raised end of a curved brick)
        blo = [min(p[0] for p in bottom), min(p[2] for p in bottom)]
        bhi = [max(p[0] for p in bottom), max(p[2] for p in bottom)]
        ox = studs[0][0] % 20 if studs else (lo[0] + 10) % 20
        oz = studs[0][2] % 20 if studs else (lo[2] + 10) % 20
        for x in [ox + 20 * k for k in range(-12, 13)]:
            for z in [oz + 20 * k for k in range(-12, 13)]:
                if not (blo[0] - 10 < x < bhi[0] + 10 and blo[1] - 10 < z < bhi[1] + 10):
                    continue
                if tubes_found and not room(x, z, joints.tris):
                    continue                                    # (no room for a stud there: a dish's rim, a solid end)
                if not tubes_found:
                    if any(abs(p[0] - x) < 9.5 and abs(p[2] - z) < 10.5 or abs(p[0] - x) < 10.5 and abs(p[2] - z) < 9.5 for p in bottom):
                        holes.append((round(x, 2), round(z, 2), 0.0))
                else:
                    # beside tubes, a cell walled round on three sides at least (an arch's leg, a brick's end), not a
                    # thin rim crossing it (an inverted dish's)
                    sides = 0
                    for ax, sg in ((0, -1), (0, 1), (2, -1), (2, 1)):
                        other = 2 if ax == 0 else 0
                        c = x if ax == 0 else z
                        oc = z if ax == 0 else x
                        if any(abs(p[ax] - (c + sg * 10)) < 2 and abs(p[other] - oc) < 8 for p in bottom):
                            sides += 1
                    if sides >= (4 if raised else 3):   # (beside raised tubes, as a dish's or an arch's: walled round, an arch's leg)
                        holes.append((round(x, 2), round(z, 2), 0.0))
    if len(tubes) == 1 and tubes[0][2] and len(holes) == 4:
        # a part whose one fixing is a single tube (a spider, a small animal): a stud fits inside the tube itself (its
        # bore is a stud's width), the way such a part sits on one stud
        q0, y0, _ = tubes[0]
        holes.append((round(q0[0], 2), round(q0[2], 2), y0))
    if bottom_all is not None:
        # each hole at the underside's height in its cell (a 2/3 plate's tubes start high; studs still come in from
        # below), and only where the underside is (round a tube at a dome's tip, the tube itself)
        fixed = []
        for x, z, y0 in holes:
            near = [p[1] for p in bottom_all if abs(p[0] - x) <= 10.5 and abs(p[2] - z) <= 10.5]
            fixed.append((x, z, round(min(near), 2) if near else y0))   # (none low near: a raised underside, the tube's foot)
        holes = fixed
    seen = []
    out_holes = []
    for h in holes:
        if all(math.dist(h, o) > 0.5 for o in seen):
            seen.append(h)
            out_holes.append(h)
    out_studs = []
    for st in studs:
        if all(math.dist(st[:3], o[:3]) > 0.5 for o in out_studs):
            out_studs.append(st)
    # each Technic hole checked against the part's true solid: its middle line empty right through, material round it
    # (a beam's ribs between holes use the same ring primitives); axle or round by a point on its diagonal near the rim
    if merged and getattr(joints, "tris", None):
        # (a hole longer than a segment checked a segment at a time: a 2x2 plate's tube is two holes, split between)
        segs = []
        for c, u, ln, cross, guess in merged:
            n = max(1, int(round(ln / 20)))
            for k in range(n):
                off = -ln / 2 + ln / n * (k + 0.5)
                segs.append([tuple(c[i] + u[i] * off for i in range(3)), u, ln / n, cross, guess, n > 1])
        merged = segs
        kept = []
        for c, u, ln, cross, guess, split in merged:
            p1 = [0.0, 0.0, 0.0]
            p1[0 if abs(u[0]) < 0.9 else 1] = 1.0
            p1 = [p1[k] - u[k] * sum(p1[i] * u[i] for i in range(3)) for k in range(3)]
            n1 = math.sqrt(sum(v * v for v in p1))
            p1 = [v / n1 for v in p1]
            p2 = [u[1] * p1[2] - u[2] * p1[1], u[2] * p1[0] - u[0] * p1[2], u[0] * p1[1] - u[1] * p1[0]]
            def at(t, a, b):
                return [c[k] + u[k] * t + p1[k] * a + p2[k] * b for k in range(3)]
            half = ln / 2 - 1.5
            empty = all(not inside_solid(at(t, 0, 0), joints.tris) for t in [-half + half * 2 * i / 4 for i in range(5)])
            around = sum(inside_solid(at(0, a, b), joints.tris) for a, b in ((7, 0), (-7, 0), (0, 7), (0, -7)))   # (in its wall: a Technic brick's hole is a tube across its hollow)
            if not cross and (not empty or around < 2):   # (two sides at least: an axle hole open at its sides, a split tube;
                continue                                    # a sized axle hole primitive is the hole as drawn)
            axle = cross or inside_solid(at(0, 3.4, 3.4), joints.tris) or inside_solid(at(0, -3.4, 3.4), joints.tris)
            if ln < 19.5 and not guess and not split:     # (a long hole's segments stay as split)
                # a hole shorter than a segment, read from its primitives: followed out along its line while it stays a hole
                # (middle empty, wall round it), to its true depth: a tooth's axle hole runs through between its rims
                def holeat(t):
                    return not inside_solid(at(t, 0, 0), joints.tris) and \
                        sum(inside_solid(at(t, a, b), joints.tris) for a, b in ((7, 0), (-7, 0), (0, 7), (0, -7))) >= 2
                lo_t, hi_t = -ln / 2, ln / 2
                while hi_t - lo_t < 19.75 and holeat(hi_t + 0.25):
                    hi_t += 0.5
                while hi_t - lo_t < 19.75 and holeat(lo_t - 0.25):
                    lo_t -= 0.5
                if hi_t - lo_t > ln + 0.4:                     # (a half beam's 10 stays: past it is open air)
                    mid = (lo_t + hi_t) / 2
                    c = tuple(c[k] + u[k] * mid for k in range(3))
                    ln = round(hi_t - lo_t, 1)
            kept.append([c, u, ln, axle, guess])
        # one hole on one line, overlapping along it, is one hole: the longest (a thick beam's are read whole and half)
        kept.sort(key=lambda h: (h[4], -h[2]))           # (measured holes first, then the longer)
        merged = []
        for h in kept:
            same = False
            for m in merged:
                if abs(sum(h[1][k] * m[1][k] for k in range(3))) > 0.99:
                    rel = [h[0][k] - m[0][k] for k in range(3)]
                    al = sum(rel[k] * m[1][k] for k in range(3))
                    off = math.sqrt(max(0, sum(r * r for r in rel) - al * al))
                    if off < 1 and abs(al) < (h[2] + m[2]) / 2 - 1:
                        same = True
                        m[3] = m[3] or h[3]
                        break
            if not same:
                merged.append(h)
    if tubes and getattr(joints, "tris", None):
        # a tube whose bore runs open right through the part (a Technic plate's holes): a round Technic hole, from the
        # tube's foot to the last height its bore is still walled
        for q, y, wide in tubes:
            if not wide:
                continue
            def solid(x, yy, z):
                return inside_solid((x, yy, z), joints.tris)
            yy, top, through = y + 0.25, None, False
            while yy < hi[1] + 1:
                if solid(q[0], yy, q[2]):
                    break
                if sum(solid(q[0] + a, yy, q[2] + b) for a, b in ((7, 0), (-7, 0), (0, 7), (0, -7))) >= 2:   # (in the wall: a bore is a stud's width, 6)
                    top = yy
                yy += 0.5
            else:
                through = True
            if through and top is not None and top - y > 3:
                c = (q[0], (y + top + 0.25) / 2, q[2])
                if all(abs(m[1][1]) < 0.9 or math.hypot(c[0] - m[0][0], c[2] - m[0][2]) > 1 for m in merged):   # (not on a drawn hole's line)
                    merged.append([c, (0.0, 1.0, 0.0), round(top + 0.25 - y, 1), False, False])
    if len(tubes) == 1 and any(abs(m[1][1]) > 0.9 and math.hypot(m[0][0] - tubes[0][0][0], m[0][2] - tubes[0][0][2]) < 1 and m[3] for m in merged):
        # (the tube's bore is an axle hole: no stud goes in it)
        out_holes = [h for h in out_holes if math.hypot(h[0] - tubes[0][0][0], h[1] - tubes[0][0][2]) > 1]
    tech_out = []
    for c, u, ln, cross, *_ in merged:
        # a hole longer than a segment (a 2x2 plate's tube): a hole each 20, so a pin goes in at either end
        n = max(1, int(round(ln / 20)))
        seg = ln / n
        for k in range(n):
            off = -ln / 2 + seg * (k + 0.5)
            tech_out.append((c[0] + u[0] * off, c[1] + u[1] * off, c[2] + u[2] * off, u[0], u[1], u[2], seg, 1.0 if cross else 0.0))
    return out_studs, out_holes, tech_out, clips


def cut_studs(part, tris, notes):
    """Studs a file draws by hand (pivots.txt, "cutstud"): their faces left out and a stud noted there, as for LDraw's own."""
    for line in PAIRS:
        w = line.split()
        if w[0] != "cutstud" or w[1] != part:
            continue
        x, y, z = map(float, w[2:5])

        def of_stud(t):
            return (all(math.hypot(p[0] - x, p[2] - z) <= 6.2 and y - 4.1 <= p[1] <= y + 4.1 for p in t)
                    and min(p[1] for p in t) < y - 0.1)
        kept = [t for t in tris if not of_stud(t[0])]
        print("   cut stud at %s: %d faces left out" % ((x, y, z), len(tris) - len(kept)))
        tris[:] = kept
        notes.append(("stud.dat", (x, y, z), (0.0, 1.0, 0.0)))


def main():
    cache = sys.argv[1]
    os.makedirs(OUT, exist_ok=True)
    ident = [[1, 0, 0], [0, 1, 0], [0, 0, 1]]
    for arg in sys.argv[2:]:
        part, key = arg.split("=")
        tris, notes = [], []
        HIDDEN.clear()
        TUBE_RUNS.clear()
        CYLS.clear()
        PIVS.clear()
        walk(cache, part + ".dat", ident, (0, 0, 0), tris, notes)
        cut_studs(part, tris, notes)
        hidden_raw = list(HIDDEN)
        if not tris:
            print(part, "no geometry")
            continue
        ybot = max(p[1] for t, _ in tris + hidden_raw for p in t)
        # LDraw (x, y down, z) to the mod's frame: x, bottom - y, -z
        # (LDraw's y points down: turning it up and z about is a turn, so the winding holds; which way "counter-
        # clockwise from outside" faces in this frame is found once, by the sign of the volume the faces enclose)
        def split(p):
            return [p] if len(p) == 3 else [[p[0], p[1], p[2]], [p[0], p[2], p[3]]]

        def rev(p):
            return [p[0]] + p[1:][::-1]

        conv = [([(p[0], ybot - p[1], -p[2]) for p in t], two) for t, two in tris]
        vol = 0.0
        for poly, two in conv:
            if not two:
                for a, b, c in split(poly):
                    vol += a[0] * (b[1] * c[2] - b[2] * c[1]) - a[1] * (b[0] * c[2] - b[2] * c[0]) + a[2] * (b[0] * c[1] - b[1] * c[0])
        if vol < 0:
            conv = [(rev(t), two) for t, two in conv]
        hid = [t for poly, two in hidden_raw if not two for t in split([(p[0], ybot - p[1], -p[2]) for p in poly])]
        if vol < 0:
            hid = [[t[0], t[2], t[1]] for t in hid]
        one_polys = [t for t, two in conv if not two]
        both_polys = [t for t, two in conv if two]
        one = [t for p in one_polys for t in split(p)]
        both = [t for p in both_polys for t in split(p)]
        flat = one + both
        boxes = layers(one + [t for tri in both for t in (tri, [tri[0], tri[2], tri[1]])])
        lo = [min(p[i] for t in flat for p in t) for i in range(3)]
        hi = [max(p[i] for t in flat for p in t) for i in range(3)]
        # the underside's points (the corners of faces lying on it), for stud holes where no tube says
        bottom = [p for t in flat + hid for p in t if p[1] < 1.5]
        # along the underside's edges every 2 LDU (a leg's underside is one face: its corners alone miss its sides)
        for t in flat + hid:
            for i in range(3):
                pa, pb = t[i], t[(i + 1) % 3]
                if pa[1] < 1.5 and pb[1] < 1.5:
                    n = int(math.dist(pa, pb) // 2)
                    for k in range(1, n):
                        f = k / n
                        bottom.append(tuple(pa[c] + (pb[c] - pa[c]) * f for c in range(3)))
        joints.tris = flat + hid
        # every corner low in the part (below its middle), for each hole's height
        low = [p for t in flat + hid for p in t if p[1] < (lo[1] + hi[1]) / 2]
        studs_, holes_, tech_, clips_ = joints(notes, ybot, lo, hi, bottom, low)
        head = lp.fetch(cache, part + ".dat").splitlines()[0]
        moved = re.match(r"0 ~moved to (\S+)", head, re.I)
        real = moved.group(1).lower() if moved else part         # (the part's own number, for the tables)
        WHEEL[0] = bool(re.search(r"\bWheel\b", lp.fetch(cache, real + ".dat").splitlines()[0]))
        PIN_TITLE[0] = bool(re.search(r"\bPin\b", lp.fetch(cache, part + ".dat").splitlines()[0])) 
        CYLS_CONV[:] = [(k, (c[0], ybot - c[1], -c[2]), (d[0], -d[1], -d[2])) for k, c, d in CYLS]
        shafts_, bars_, barholes_, grips_ = lines_of(joints.tris, studs_, tech_)
        tech_ = tech_ + bores
        # a wheel's hub drawn of a plain cylinder (4 round, open to one face): a wheel pin goes in there
        if WHEEL[0] and not tech_ and not any(p[0] == "whub" for p in PIVS):
            for kind, c, d in CYLS:
                if kind == "bar" and abs(c[0]) + abs(c[1]) < 0.1 and abs(d[2]) > 7.5:
                    z = max(c[2], c[2] + d[2], key=abs)
                    PIVS.append(("whub", (0, 0, z), (0, 0, 1), (1, 0, 0), 5.5, 14))
                    break
        # pivots the files don't mark: tyres on their rims, and those of tools/pivots.txt
        for line in PAIRS:
            f = line.split()
            if f[0] == "tyre" and real in f[1:3]:
                w = f[1] == real
                PIVS.append((("r" if w else "t") + f[1] + ":" + f[2], (0, 0, float(f[3 if w else 4])), (0, 0, 1), (0, 1, 0), 130, 60))
            elif f[0] == "fit" and real in f[1:3]:              # (B in A: where, B's turn there, the axis, reach and half)
                v = list(map(float, f[3:23]))
                at = v[17:20] if len(v) > 17 else [0.0, 0.0, 0.0]        # (where the axis goes through B, in B's own frame)
                pair = f[1] + ":" + f[2] + ":%g:%g:%g" % tuple(v[:3]) + (":still" if "still " + f[1] + " " + f[2] in PAIRS else ":out" if "out " + f[1] + " " + f[2] in PAIRS else "")
                o, R, ax = v[:3], v[3:12], v[12:15]
                arm = (0, 1, 0) if abs(ax[1]) < 0.5 else (0, 0, 1)
                if f[1] == real:
                    PIVS.append(("r" + pair, tuple(o[i] + sum(R[3 * i + k] * at[k] for k in range(3)) for i in range(3)), tuple(ax), arm, v[15], v[16]))
                if f[2] == real:
                    back = lambda q: tuple(sum(R[3 * i + k] * q[i] for i in range(3)) for k in range(3))
                    PIVS.append(("t" + pair, tuple(at), back(ax), back([-q for q in arm]), v[15], v[16]))
            elif f[0] == "hole" and f[1] == real:               # (middle, way, length, 1: for an axle)
                v = list(map(float, f[2:10]))
                tech_ = tech_ + [(v[0], ybot - v[1], -v[2], v[3], -v[4], -v[5], v[6], v[7])]
            elif f[0] == "pivot" and f[1] == real:
                v = list(map(float, f[3:14]))
                PIVS.append((f[2], tuple(v[:3]), tuple(v[3:6]), tuple(v[6:9]), v[9], v[10]))
        gone = [tuple(map(float, l.split()[2:5])) for l in PAIRS if l.startswith("nohole " + real + " ")]     # (looked at: no hole a shaft can use; in the piece's own frame)
        off = lambda t: any(math.dist(t[:3], g) < 3 for g in gone)
        tech_, barholes_ = [t for t in tech_ if not off(t)], [t for t in barholes_ if not off(t)]
        for i, v in enumerate(PIVS):
            if v[3] is None:                                    # the way back to the body's middle, square to the axis
                w = [0.0 if abs(v[2][k]) > 0.5 else (lo[k] + hi[k]) / 2 - (v[1][0], ybot - v[1][1], -v[1][2])[k] for k in range(3)]
                k = max(range(3), key=lambda k: abs(w[k]))
                a = [0.0, 0.0, 0.0]
                a[k if abs(w[k]) > 1 else 2] = math.copysign(1.0, w[k] or 1)
                PIVS[i] = (*v[:3], (a[0], -a[1], -a[2]), *v[4:])
        pivots_ = pivots_of(ybot)

        def on(a, ua, b, ub, near=1.0):
            """Whether two joints lie on one line."""
            rel = [a[k] - b[k] for k in range(3)]
            al = sum(rel[k] * ub[k] for k in range(3))
            return abs(sum(ua[k] * ub[k] for k in range(3))) > 0.999 and math.sqrt(max(0, sum(r * r for r in rel) - al * al)) < near
        # an axle is not an axle hole (they share primitives); a wheel's pin hole is not a bar's
        tech_ = [t for t in tech_ if not any(on(t, t[3:6], h, h[3:6]) and abs(sum((t[k] - h[k]) * h[3 + k] for k in range(3))) < (t[6] + h[6]) / 2 - 2 for h in shafts_)]
        barholes_ = [h for h in barholes_ if not any(p[0] == "whub" and on(h, h[3:6], p[1], p[2]) for p in pivots_)]
        # stud holes: only where a stud truly goes in and is held (a pin, a bar, a tyre has none), at its own height
        loose_holes, found = [], []
        if key not in KEEP_HOLES:
            seated = []
            for x_, z_, y_ in holes_:
                y2 = stud_seat(x_, z_, joints.tris, min(p[1] for t in joints.tris for p in t), hi[1], origin=ybot)
                if y2 is None:
                    loose_holes.append((x_, z_, y_))
                else:
                    seated.append((x_, z_, y2))
            # beside holes a whole number of plates down, one that isn't is a curve's face (under an arch)
            level = [abs((ybot - h[2]) / 8 - round((ybot - h[2]) / 8)) < 0.04 for h in seated]
            if any(level):
                loose_holes += [h for h, ok in zip(seated, level) if not ok]
                seated = [h for h, ok in zip(seated, level) if ok]
            holes_ = seated
            # and where a stud goes in though nothing said so: on the stud grid of the holes there are, or of the part's
            # studs, or (with neither) on the grid that takes the most
            x0, z0 = [int(math.floor(v / 10)) * 10 for v in (lo[0], lo[2])]
            grid = lambda q: (int(round(q[0])) % 20, int(round(q[1])) % 20)
            sure = {grid(h) for h in holes_ if all(abs(h[k] / 10 - round(h[k] / 10)) < 0.02 for k in (0, 1))}
            sure = sure or ({grid((q[0], q[2])) for q in studs_ if q[4] > 0.9 and abs(q[0] / 10 - round(q[0] / 10)) + abs(q[2] / 10 - round(q[2] / 10)) < 0.02} if not holes_ else set())
            tries = {}
            if hi[0] - lo[0] < 330 and hi[2] - lo[2] < 330 and (sure or not holes_):
                for gx in range(x0, int(hi[0]) + 1, 10):
                    for gz in range(z0, int(hi[2]) + 1, 10):
                        g = grid((gx, gz))
                        if (sure and g not in sure) or gx - 5 < lo[0] - 1 or gx + 5 > hi[0] + 1 or gz - 5 < lo[2] - 1 or gz + 5 > hi[2] + 1:
                            continue
                        if any(math.hypot(gx - h[0], gz - h[1]) < 19 for h in holes_) or any(abs(t_[4]) > 0.99 and math.hypot(gx - t_[0], gz - t_[2]) < 3 for t_ in tech_):
                            continue
                        y2 = stud_seat(gx, gz, joints.tris, min(p[1] for t in joints.tris for p in t), hi[1], True, ybot)
                        plates = (y2 - ybot) / 8 if y2 is not None else 0.5
                        if abs(plates - round(plates)) < 0.08:   # (a whole number of plates down from its top: a real seat)
                            y2 = ybot + 8 * round(plates)
                            tries.setdefault(g, []).append((gx, gz, y2))
            found = [h for g in tries if g in sure for h in tries[g]] if sure else max(tries.values(), key=len, default=[])
            holes_ = holes_ + found
        for fw, fd, fh in [map(float, l.split()[2:5]) for l in PAIRS if l.startswith("flat " + real + " ")]:                            # (its rods' ends stand a hair over the plate's corners in the file: no bar to a plate on top)
            cut = []
            for x0, y0, z0, x1, y1, z1 in boxes:
                if y1 <= fh or x0 >= fw or x1 <= -fw or z0 >= fd or z1 <= -fd:
                    cut.append((x0, y0, z0, x1, y1, z1))
                    continue
                if y0 < fh:
                    cut.append((x0, y0, z0, x1, fh, z1))
                xs, zs, t = (max(x0, -fw), min(x1, fw)), (max(z0, -fd), min(z1, fd)), max(y0, fh)
                cut += [c for c in ((x0, t, z0, xs[0], y1, z1), (xs[1], t, z0, x1, y1, z1), (xs[0], t, z0, xs[1], y1, zs[0]), (xs[0], t, zs[1], xs[1], y1, z1))
                        if c[3] - c[0] > 0.05 and c[5] - c[2] > 0.05]
            boxes = cut
        if "noseat " + real in PAIRS:                          # (looked at: a cone's hollow, no stud's seat)
            holes_ = []
        # clips by their shape, measured; one the primitives name where no clip's shape is, is told of
        odd_clips = [c_ for c_ in clips_ if not any(math.dist(c_[:3], g[:3]) < 1.5 and abs(sum(c_[3 + k] * g[3 + k] for k in range(3))) > 0.99 for g in grips_)]
        new_clips = [g for g in grips_ if not any(math.dist(c_[:3], g[:3]) < 1.5 and abs(sum(c_[3 + k] * g[3 + k] for k in range(3))) > 0.99 for c_ in clips_)]
        if "noclip " + real in PAIRS:                          # (looked at: a ring, a groove, no clip)
            new_clips = []
        clips_ = [c_ for c_ in clips_ if c_ not in odd_clips or not new_clips] + new_clips
        # the tubes that show: drawn with the part (the joints and boxes above are the same either way)
        shown = set()
        for first, last, at, d, _ in TUBE_RUNS:
            pts = [(p[0], ybot - p[1], -p[2]) for poly, _ in hidden_raw[first:last] for p in poly]
            if not pts:
                continue
            base = (at[0], ybot - at[1], -at[2])
            radius = max(math.hypot(p[0] - base[0], p[2] - base[2]) for p in pts)
            if tube_seen(base, 1 if -d[1] > 0 else -1, radius, min(p[1] for p in pts), flat, joints.tris):
                shown.update(range(first, last))
        tubes_drawn = sum(1 for r in TUBE_RUNS if r[0] in shown)
        if shown:
            for k in sorted(shown):
                poly, two = hidden_raw[k]
                if not two:
                    poly = [(p[0], ybot - p[1], -p[2]) for p in poly]
                    one_polys.append(rev(poly) if vol < 0 else poly)
            hid = [t for k, (poly, two) in enumerate(hidden_raw) if not two and k not in shown
                   for t in split([(p[0], ybot - p[1], -p[2]) for p in poly])]
            if vol < 0:
                hid = [[t[0], t[2], t[1]] for t in hid]
        # no gaps: a face whose back can be seen gets a back, for drawing only (the solid stays closed as it is); a hidden tube wall seen there is drawn after all
        hid_ = [list(map(list, t)) for t in hid]
        turn, show, feet = gaps.close(one_polys, both_polys, hid_, studs_)
        if show:
            one_polys = one_polys + [hid_[k] for k in sorted(show)]
            hid = [t for k, t in enumerate(hid_) if k not in show]
        backs = [rev(one_polys[k]) for k in sorted(turn)] + [q for k in sorted(feet) for q in gaps.foot(*studs_[k][:6])]
        closed = (len(turn), len(show), len(feet))
        with open(os.path.join(OUT, key + ".bin"), "wb") as f:
            f.write(b"SWM5")
            for group in (one_polys, both_polys):           # (faces of four corners: a triangle's third twice)
                f.write(struct.pack(">i", len(group)))
                for t in group:
                    q = t if len(t) == 4 else t + [t[2]]
                    f.write(struct.pack(">12f", *(c for p in q for c in p)))
            f.write(struct.pack(">i", len(boxes)))
            for b in boxes:
                f.write(struct.pack(">6f", *b))
            # its joints (Meshes reads them where MouldShapes gives none) and its LDraw origin's height
            studs, holes, tech, clips = studs_, holes_, tech_, clips_
            f.write(struct.pack(">f", ybot))
            for group, n in ((studs, 6), (holes, 3), (tech, 8), (clips, 6)):
                f.write(struct.pack(">i", len(group)))
                for g in group:
                    f.write(struct.pack(">%df" % n, *g))
            # the hidden faces (the underside's tubes): for the true solid only
            f.write(struct.pack(">i", len(hid)))
            for t in hid:
                f.write(struct.pack(">9f", *(c for p in t for c in p)))
            for group, n in ((shafts_, 8), (bars_, 8), (barholes_, 8)):
                f.write(struct.pack(">i", len(group)))
                for g in group:
                    f.write(struct.pack(">%df" % n, *map(float, g)))
            f.write(struct.pack(">i", len(pivots_)))
            for kind, q, u, r, reach, half in pivots_:
                mate = MATE.get(kind) or (("t" if kind[0] == "r" else "r") + kind[1:])
                f.write(struct.pack(">b", len(kind)) + kind.encode() + struct.pack(">b", len(mate)) + mate.encode() + struct.pack(">11f", *q, *u, *r, reach, half))
            f.write(struct.pack(">i", len(backs)))
            for t in backs:
                q = list(t) if len(t) == 4 else list(t) + [t[2]]
                f.write(struct.pack(">12f", *(c for p in q for c in p)))
        title = lp.fetch(cache, part + ".dat").splitlines()[0][2:].strip()
        print("== %s %s -> %s: %d one-sided + %d two-sided faces (volume %s), %d boxes; bounds x %.1f..%.1f y %.1f..%.1f z %.1f..%.1f; LDraw origin y %.1f"
              % (part, title, key, len(one_polys), len(both_polys), "flipped" if vol < 0 else "ok", len(boxes), lo[0], hi[0], lo[1], hi[1], lo[2], hi[2], ybot))
        if TUBE_RUNS:
            print("   tubes: %d of %d drawn" % (tubes_drawn, len(TUBE_RUNS)))
        print("   joints: %d studs, holes %s, technic %s, clips %s" % (len(studs_), [tuple(round(c, 1) for c in h) for h in holes_],
              [tuple(round(c, 1) for c in t) for t in tech_], [tuple(round(c, 1) for c in c_) for c_ in clips_]))
        def short(gs):
            return [tuple(round(float(c), 1) for c in g) for g in gs]
        print("   lines: shafts %s, bars %s, bar holes %s; pivots %s; stud holes dropped %s; clips told only by name %s, only by shape %s" % (short(shafts_), short(bars_), short(barholes_), [(k, *short([q, u])) for k, q, u, *_ in pivots_], short(loose_holes), short(odd_clips), short(new_clips)))
        # what looks like a joint and is none: connectors' own lines no joint lies on
        lost = []
        all_ = [(g[:3], g[3:6]) for g in (*studs_, *tech_, *clips_, *shafts_, *bars_, *barholes_)] + [(q, u) for _, q, u, *_ in pivots_]
        for kind, c, d in CYLS_CONV:
            ln, u = math.sqrt(sum(x * x for x in d)), unit(d)
            if (kind in ("pin", "axle") or ln > 5.5) and not any(on(c, u, a, b, 1.5) for a, b in all_) and not any(on(c, u, l[1], l[2], 1.5) and l[0] == kind for l in lost):
                lost.append((kind, tuple(round(x, 1) for x in c), tuple(round(x, 2) for x in u), round(ln, 1)))
        for base, p, d in notes:
            if re.match(r"clh\d|clip|joint|wpin|connhol|peghole|axlehol|axl", base) and not re.match(r"axlehol[89]|axleh?end", base):
                c, u = (p[0], ybot - p[1], -p[2]), unit((d[0], -d[1], -d[2]))
                if not any(on(c, u, a, b, 1.5) or math.dist(c, a) < (12 if base.startswith("clh") else 4) for a, b in all_) and not any(l[0] == base for l in lost):
                    lost.append((base, tuple(round(x, 1) for x in c), tuple(round(x, 2) for x in u), 0))
        print("   AUDIT " + json.dumps({"part": part, "key": key, "title": title, "faces": len(one_polys) + len(both_polys), "boxes": len(boxes), "closed": closed, "b": [*map(lambda v: round(float(v), 1), (*lo, *hi))],
              "studs": len(studs_), "holes": len(holes_), "dropped": len(loose_holes), "found": short(found), "tech": short(tech_), "clips": short(clips_), "shafts": short(shafts_), "bars": short(bars_), "barholes": short(barholes_),
              "pivots": [(k, *short([q, u, r])) for k, q, u, r, *_ in pivots_], "oddclips": short(odd_clips), "newclips": short(new_clips), "lost": lost}))
        seen = set()
        for base, p, d in notes:
            mp = (round(p[0], 1), round(ybot - p[1], 1), round(-p[2], 1))
            md = (round(d[0], 2), round(-d[1], 2), round(-d[2], 2))
            k = (base, mp, md)
            if k not in seen:
                seen.add(k)
                print("   %-14s at %s dir %s" % (base, mp, md))


def many(cache, args, workers=15):
    """Draws many parts at once, each worker its own share (each part writes only its own file)."""
    import subprocess
    here = os.path.abspath(__file__)
    procs = [subprocess.Popen([sys.executable, here, cache] + args[k::workers], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True,
                              encoding="utf-8", env={**os.environ, "PYTHONIOENCODING": "utf-8"}) for k in range(min(workers, len(args)))]
    import threading
    outs = [None] * len(procs)
    def read(k):
        outs[k] = procs[k].communicate()[0]
    ts = [threading.Thread(target=read, args=(k,)) for k in range(len(procs))]
    [t.start() for t in ts]
    [t.join() for t in ts]
    print("".join(outs))
    return max(p.returncode for p in procs)


if __name__ == "__main__":
    if len(sys.argv) == 3 and sys.argv[2].startswith("@"):      # (@file: every part=key in it, ten at a time)
        sys.exit(many(sys.argv[1], open(sys.argv[2][1:], encoding="utf-8").read().split()))
    main()
