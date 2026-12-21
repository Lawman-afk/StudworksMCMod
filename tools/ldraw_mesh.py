"""Meshes for parts drawn from their own LDraw geometry (decorative and organic parts: a fish, a banana, a flame).

For each part: every triangle of the part and the files it uses (the LDraw library, cached), less its studs (the mod
draws studs itself, as on every piece), turned into the mod's frame (x the same, y up from the part's lowest point, z
toward the front: LDraw's -z), written as a small binary the mod reads on both sides:
  "SWM2", int triangles seen from one side (wound counter-clockwise from outside), 9 floats each (LDU); int
  triangles seen from both sides (from files without LDraw's back-face marks), 9 floats each;
  int boxes, then 6 floats a box (x0 y0 z0 x1 y1 z1): the body for walking, aiming and overlap, as layers 4 LDU high,
  each the bounds of the part within it (layers alike are merged).
It also prints, for each part, its bounds and the connector primitives it uses (studs, clips, bars, holes), with their
places in the mod's frame, so the connectors can be set by hand.

The LDraw library is CC BY 4.0: the mod credits it.

    python tools/ldraw_mesh.py CACHE_DIR PART=key [PART=key ...]
"""
import math
import os
import struct
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import ldraw_peek as lp  # noqa: E402

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources", "studworks", "meshes")
STUDS = ("stud.dat", "stud2.dat", "stud2a.dat", "stud6.dat", "stud6a.dat", "stud10.dat", "stud13.dat", "stud15.dat", "stud17a.dat",
         "studp01.dat", "studel.dat", "studline.dat", "stud12.dat", "stud16.dat", "stud18a.dat", "stud20.dat", "stud22.dat", "stud22a.dat")
NOTE = ("stud", "clip", "bar", "axle", "peghole", "connect", "confric", "beamhole", "npeghol", "axlehol", "handle", "finger")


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
            if any(base.startswith(k) for k in NOTE) and depth < 6:
                notes.append((base, tt, (mm[0][1], mm[1][1], mm[2][1])))
            inv = invert ^ invert_next ^ (det([a[0:3], a[3:6], a[6:9]]) < 0)
            invert_next = False
            if base in STUDS:
                continue
            walk(cache, sub, mm, tt, tris, notes, depth + 1, inv, cert)
        elif f[0] in ("3", "4") and len(f) >= 11:
            invert_next = False
            n = int(f[0])
            v = [lp.apply(m, t, tuple(map(float, f[2 + 3 * k:5 + 3 * k]))) for k in range(n)]
            flip = (not ccw) ^ invert
            polys = [v[:3]] if n == 3 else [[v[0], v[1], v[2]], [v[0], v[2], v[3]]]
            for tri in polys:
                if flip:
                    tri = [tri[0], tri[2], tri[1]]
                tris.append((tri, not cert))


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


def main():
    cache = sys.argv[1]
    os.makedirs(OUT, exist_ok=True)
    ident = [[1, 0, 0], [0, 1, 0], [0, 0, 1]]
    for arg in sys.argv[2:]:
        part, key = arg.split("=")
        tris, notes = [], []
        walk(cache, part + ".dat", ident, (0, 0, 0), tris, notes)
        if not tris:
            print(part, "no geometry")
            continue
        ybot = max(p[1] for t, _ in tris for p in t)
        # LDraw (x, y down, z) to the mod's frame: x, bottom - y, -z
        # (LDraw's y points down: turning it up and z about is a turn, so the winding holds; which way "counter-
        # clockwise from outside" faces in this frame is found once, by the sign of the volume the faces enclose)
        conv = [([(p[0], ybot - p[1], -p[2]) for p in t], two) for t, two in tris]
        vol = 0.0
        for t, two in conv:
            if not two:
                a, b, c = t
                vol += a[0] * (b[1] * c[2] - b[2] * c[1]) - a[1] * (b[0] * c[2] - b[2] * c[0]) + a[2] * (b[0] * c[1] - b[1] * c[0])
        if vol < 0:
            conv = [([t[0], t[2], t[1]], two) for t, two in conv]
        one = [t for t, two in conv if not two]
        both = [t for t, two in conv if two]
        flat = one + both
        boxes = layers(one + [t for tri in both for t in (tri, [tri[0], tri[2], tri[1]])])
        lo = [min(p[i] for t in flat for p in t) for i in range(3)]
        hi = [max(p[i] for t in flat for p in t) for i in range(3)]
        with open(os.path.join(OUT, key + ".bin"), "wb") as f:
            f.write(b"SWM2")
            for group in (one, both):
                f.write(struct.pack(">i", len(group)))
                for t in group:
                    f.write(struct.pack(">9f", *(c for p in t for c in p)))
            f.write(struct.pack(">i", len(boxes)))
            for b in boxes:
                f.write(struct.pack(">6f", *b))
        title = lp.fetch(cache, part + ".dat").splitlines()[0][2:].strip()
        print("== %s %s -> %s: %d one-sided + %d two-sided triangles (volume %s), %d boxes; bounds x %.1f..%.1f y %.1f..%.1f z %.1f..%.1f; LDraw origin y %.1f"
              % (part, title, key, len(one), len(both), "flipped" if vol < 0 else "ok", len(boxes), lo[0], hi[0], lo[1], hi[1], lo[2], hi[2], ybot))
        seen = set()
        for base, p, d in notes:
            mp = (round(p[0], 1), round(ybot - p[1], 1), round(-p[2], 1))
            md = (round(d[0], 2), round(-d[1], 2), round(-d[2], 2))
            k = (base, mp, md)
            if k not in seen:
                seen.add(k)
                print("   %-14s at %s dir %s" % (base, mp, md))


if __name__ == "__main__":
    main()
