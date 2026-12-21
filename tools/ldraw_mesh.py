"""Meshes for parts drawn from their own LDraw geometry (decorative and organic parts: a fish, a banana, a flame).

For each part: every triangle of the part and the files it uses (the LDraw library, cached), less its studs (the mod
draws studs itself, as on every piece), turned into the mod's frame (x the same, y up from the part's lowest point, z
toward the front: LDraw's -z), written as a small binary the mod reads on both sides:
  "SWM3", int faces seen from one side (wound counter-clockwise from outside), 12 floats each (four corners; a
  triangle's third corner twice; LDU); int faces seen from both sides (files without LDraw's back-face marks);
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
SKIP_TUBES = True
HIDDEN = []
NOTE = ("stud", "clip", "bar", "axle", "peghole", "connect", "confric", "beamhole", "npeghol", "axlehol", "handle", "finger", "axl2hol", "axl2ho", "axl3hol", "connhol")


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
                walk(cache, sub, mm, tt, HIDDEN, [], depth + 1, inv, cert)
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


STUD_TOPS = ("stud.dat", "stud2.dat", "stud2a.dat", "studp01.dat", "stud6.dat", "stud6a.dat")
TUBES_WIDE = ("stud4.dat", "stud4a.dat", "stud4s.dat", "stud4o.dat", "stud4h.dat")
TUBES_POST = ("stud3.dat", "stud3a.dat")
HOLE_RINGS = ("peghole.dat", "npeghole.dat", "beamhole.dat", "peghole2.dat")   # (connhole marks a hole's middle: not a ring)


def inside_solid(q, tris):
    """Whether a point is inside the part's solid: rays along three ways each cross its faces an odd number of times
    if inside; the most of three decides (an LDraw mesh is not quite sealed: a ray through a hairline gap miscounts)."""
    votes = sum(_odd(q, tris, d) for d in ((1.0, 1.3e-3, 2.7e-3), (2.1e-3, 1.0, 1.7e-3), (1.1e-3, 2.3e-3, 1.0)))
    return votes >= 2


def _odd(q, tris, d):
    dx, dy, dz = d
    hits = 0
    for t in tris:
        a, b, c = t
        e1 = (b[0] - a[0], b[1] - a[1], b[2] - a[2])
        e2 = (c[0] - a[0], c[1] - a[1], c[2] - a[2])
        px, py, pz = dy * e2[2] - dz * e2[1], dz * e2[0] - dx * e2[2], dx * e2[1] - dy * e2[0]
        det = e1[0] * px + e1[1] * py + e1[2] * pz
        if abs(det) < 1e-12:
            continue
        inv = 1 / det
        sx, sy, sz = q[0] - a[0], q[1] - a[1], q[2] - a[2]
        uu = (sx * px + sy * py + sz * pz) * inv
        if uu < 0 or uu > 1:
            continue
        qx, qy, qz = sy * e1[2] - sz * e1[1], sz * e1[0] - sx * e1[2], sx * e1[1] - sy * e1[0]
        vv = (dx * qx + dy * qy + dz * qz) * inv
        if vv < 0 or uu + vv > 1:
            continue
        if (e2[0] * qx + e2[1] * qy + e2[2] * qz) * inv > 0:
            hits += 1
    return hits % 2 == 1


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
    for base, p, d in notes:
        q, v = conv(p, d)
        u, n = norm(v)
        if base in STUD_TOPS and abs(n - 1) < 0.05:
            studs.append((q[0], q[1], q[2], -u[0], -u[1], -u[2]))
        elif (base in TUBES_WIDE or base in TUBES_POST) and abs(u[1]) > 0.9:   # (upright tubes only: one lying in a slope is no stud hole)
            y = max(0.0, q[1] - 4 * abs(v[1]))                  # (a first guess; the underside there decides, below)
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
    tech_out = []
    for c, u, ln, cross, *_ in merged:
        # a hole longer than a segment (a 2x2 plate's tube): a hole each 20, so a pin goes in at either end
        n = max(1, int(round(ln / 20)))
        seg = ln / n
        for k in range(n):
            off = -ln / 2 + seg * (k + 0.5)
            tech_out.append((c[0] + u[0] * off, c[1] + u[1] * off, c[2] + u[2] * off, u[0], u[1], u[2], seg, 1.0 if cross else 0.0))
    return out_studs, out_holes, tech_out, clips


def main():
    cache = sys.argv[1]
    os.makedirs(OUT, exist_ok=True)
    ident = [[1, 0, 0], [0, 1, 0], [0, 0, 1]]
    for arg in sys.argv[2:]:
        part, key = arg.split("=")
        tris, notes = [], []
        HIDDEN.clear()
        walk(cache, part + ".dat", ident, (0, 0, 0), tris, notes)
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
        with open(os.path.join(OUT, key + ".bin"), "wb") as f:
            f.write(b"SWM3")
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
        title = lp.fetch(cache, part + ".dat").splitlines()[0][2:].strip()
        print("== %s %s -> %s: %d one-sided + %d two-sided faces (volume %s), %d boxes; bounds x %.1f..%.1f y %.1f..%.1f z %.1f..%.1f; LDraw origin y %.1f"
              % (part, title, key, len(one_polys), len(both_polys), "flipped" if vol < 0 else "ok", len(boxes), lo[0], hi[0], lo[1], hi[1], lo[2], hi[2], ybot))
        print("   joints: %d studs, holes %s, technic %s, clips %s" % (len(studs_), [tuple(round(c, 1) for c in h) for h in holes_],
              [tuple(round(c, 1) for c in t) for t in tech_], [tuple(round(c, 1) for c in c_) for c_ in clips_]))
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
