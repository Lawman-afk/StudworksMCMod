"""Measures the open studs of parts (their stud2, stud2a, stud6 and stud17a studs) and adds them to the mod's table.

python tools/hollow_studs.py CACHE part ...   or   CACHE @tools/mesh_parts.txt (every part there not in the table yet)
"""
import os, re, sys
from multiprocessing import Pool
import numpy as np
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import ldraw_peek as lp

TABLE = "src/main/resources/studworks/hollow_studs.txt"
HOLLOW = {"stud2.dat", "stud2a.dat", "stud6.dat", "stud6a.dat", "stud17a.dat"}
SKIP = re.compile(r"(48/|8/)?(\d+-\d+|stud(?!s)|box|rect|ring|tri|axl|peg|clip|beam|conn|bush)")


def walk(cache, name, m, t, out, d=0):
    if d > 6:
        return
    for line in lp.fetch(cache, name).splitlines():
        f = line.split()
        if len(f) >= 15 and f[0] == "1":
            sub = " ".join(f[14:]).lower().replace("\\", "/")
            a = list(map(float, f[5:14]))
            mm, tt = lp.mul(m, [a[0:3], a[3:6], a[6:9]]), lp.apply(m, t, tuple(map(float, f[2:5])))
            if sub in HOLLOW:
                out.append((tt, (mm[0][1], mm[1][1], mm[2][1])))
            elif sub.startswith(("stug", "s/")) or not SKIP.match(sub):
                walk(cache, sub, mm, tt, out, d + 1)


def measure(job):
    cache, part = job
    eye, studs, tris = [[1, 0, 0], [0, 1, 0], [0, 0, 1]], [], []
    walk(cache, part + ".dat", eye, (0, 0, 0), studs)
    # (studs drawn by hand in the file: pivots.txt gives their bore)
    own = [float(v) for l in open("tools/pivots.txt", encoding="utf-8") if l.startswith("cutstud " + part + " ") and float(l.split()[5]) > 0
           for v in l.split()[2:6]]
    if not studs:
        return part, own
    lp.flatten(cache, part + ".dat", eye, (0, 0, 0), tris)
    P = np.array(tris, dtype=float).reshape(-1, 3, 3)
    a, e1, e2 = P[:, 0], P[:, 1] - P[:, 0], P[:, 2] - P[:, 0]
    out = []
    for pos, way in studs:
        d = np.array(way) / np.linalg.norm(way)                 # (a stud's own +y points into the part)
        top = np.array(pos) - d * 4
        p = np.cross(d, e2)
        det = np.einsum("ij,ij->i", e1, p)
        with np.errstate(divide="ignore", invalid="ignore"):
            s = top - a
            u = np.einsum("ij,ij->i", s, p) / det
            q = np.cross(s, e1)
            v = q @ d / det
            t = np.einsum("ij,ij->i", e2, q) / det
            hits = t[(np.abs(det) > 1e-9) & (u >= 0) & (v >= 0) & (u + v <= 1) & (t > 1e-4)]
        reach = float(((P - top) @ d).max())
        first = float(hits.min()) if len(hits) else 1e9
        depth = -reach if first > reach - 0.5 else first
        out += [*pos, round(depth, 1)]
    return part, out + own


def main():
    cache, args = sys.argv[1], sys.argv[2:]
    lines = open(TABLE, encoding="utf-8").read().splitlines()
    done = {l.split()[0] for l in lines}
    if args and args[0].startswith("@"):
        args = [l.split("=")[0].strip() for l in open(args[0][1:], encoding="utf-8") if "=" in l]
        args = [p for p in args if p not in done]
    lines = [l for l in lines if l.split()[0] not in args]
    with Pool(10) as pool:
        rows = pool.map(measure, [(cache, p) for p in args], chunksize=8)
    new = [p + " " + " ".join("%g" % round(v, 2) for v in vals) for p, vals in rows if vals]
    open(TABLE, "w", encoding="utf-8", newline="\n").write("\n".join(lines + new) + "\n")
    print(len(args), "parts measured,", len(new), "with open studs")


if __name__ == "__main__":
    main()
