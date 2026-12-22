"""Contact sheets of the meshes in the jar, from above and from below, to look for gaps and wrong faces.

python tools/mesh_sheet.py OUT_FOLDER [@file with part=key lines | key ...]
Drawn as the game draws them: a one-sided face seen from behind is not drawn; where only such a face lies in front of
nothing, the hole shows RED (a gap one looks into the piece through).
"""
import os, struct, sys
from multiprocessing import Pool
import numpy as np
from PIL import Image, ImageDraw

DIR = os.environ.get("STUDWORKS_MESH_OUT", "src/main/resources/studworks/meshes").rstrip("/") + "/"
S, COLS, ROWS = 150, 12, 10


def load(key):
    d = open(DIR + key + ".bin", "rb").read()
    at = [4]

    def ints():
        at[0] += 4
        return struct.unpack(">i", d[at[0] - 4:at[0]])[0]

    def fl(n):
        at[0] += 4 * n
        return np.frombuffer(d[at[0] - 4 * n:at[0]], ">f4").astype(float)
    one, two = fl(ints() * 12).reshape(-1, 4, 3), fl(ints() * 12).reshape(-1, 4, 3)
    fl(ints() * 6)
    fl(1)
    studs = fl(ints() * 6).reshape(-1, 6)
    for n in (3, 8, 6, 9, 8, 8, 8):
        fl(ints() * n)
    for _ in range(ints()):
        for _ in range(2):
            at[0] += 1 + d[at[0]]
        fl(11)
    one = np.concatenate([one, fl(ints() * 12).reshape(-1, 4, 3)])
    return np.concatenate([one, *[stud(*x) for x in studs]]) if len(studs) else one, two


def stud(x, y, z, nx, ny, nz):
    """A stud as the game adds it (6 round, 4 high), a cylinder of 16 sides."""
    n = np.array([nx, ny, nz])
    u = np.cross(n, [1, 0, 0] if abs(nx) < 0.9 else [0, 1, 0])
    u /= np.linalg.norm(u)
    v = np.cross(n, u)
    a = np.linspace(0, 2 * np.pi, 17)
    ring = np.array([x, y, z]) + 6 * (np.cos(a)[:, None] * u + np.sin(a)[:, None] * v)
    top = ring + 4 * n
    sides = [[ring[i], ring[i + 1], top[i + 1], top[i]] for i in range(16)]
    cap = [[top[16] * 0 + np.array([x, y, z]) + 4 * n, top[i], top[i + 1], top[i + 1]] for i in range(16)]
    return np.array(sides + cap)


def tris(q):
    return np.concatenate([q[:, [0, 1, 2]], q[:, [0, 2, 3]]]) if len(q) else np.zeros((0, 3, 3))


def view(one, two, below):
    A, B = tris(one), tris(two)
    T = np.concatenate([A, B])
    sided = np.arange(len(T)) < len(A)
    a, b = np.radians(35), np.radians(-28 if not below else 35)
    R = np.array([[1, 0, 0], [0, np.cos(b), np.sin(b)], [0, -np.sin(b), np.cos(b)]]) @ np.array([[np.cos(a), 0, np.sin(a)], [0, 1, 0], [-np.sin(a), 0, np.cos(a)]])
    P = T @ R.T
    lo, hi = P.reshape(-1, 3).min(0), P.reshape(-1, 3).max(0)
    k = (S - 14) / max(hi[0] - lo[0], hi[1] - lo[1])
    P = (P - (lo + hi) / 2) * k
    P[..., 0] += S / 2
    P[..., 1] = S / 2 - P[..., 1]
    n = np.cross(T[:, 1] - T[:, 0], T[:, 2] - T[:, 0])
    ln = np.linalg.norm(n, axis=1)
    ok = ln > 1e-9
    P, n, sided = P[ok], n[ok] / ln[ok, None], sided[ok]
    face = (n @ R.T)[:, 2]
    light = 0.55 + 0.45 * np.abs(n @ np.array([0.35, 0.85, 0.4]))
    zb, zr = np.full((S, S), -1e9), np.full((S, S), -1e9)
    img = np.zeros((S, S))
    for t, f, l, o in zip(P, face, light, sided):
        x0, x1 = max(0, int(t[:, 0].min())), min(S - 1, int(t[:, 0].max()) + 1)
        y0, y1 = max(0, int(t[:, 1].min())), min(S - 1, int(t[:, 1].max()) + 1)
        den = (t[1, 1] - t[2, 1]) * (t[0, 0] - t[2, 0]) + (t[2, 0] - t[1, 0]) * (t[0, 1] - t[2, 1])
        if abs(den) < 1e-9 or x1 < x0 or y1 < y0:
            continue
        Y, X = np.mgrid[y0:y1 + 1, x0:x1 + 1]
        u = ((t[1, 1] - t[2, 1]) * (X - t[2, 0]) + (t[2, 0] - t[1, 0]) * (Y - t[2, 1])) / den
        v = ((t[2, 1] - t[0, 1]) * (X - t[2, 0]) + (t[0, 0] - t[2, 0]) * (Y - t[2, 1])) / den
        w = 1 - u - v
        z = u * t[0, 2] + v * t[1, 2] + w * t[2, 2]
        back = o and f < 0
        buf = zr if back else zb
        m = (u >= -1e-6) & (v >= -1e-6) & (w >= -1e-6) & (z > buf[y0:y1 + 1, x0:x1 + 1])
        buf[y0:y1 + 1, x0:x1 + 1][m] = z[m]
        if not back:
            img[y0:y1 + 1, x0:x1 + 1][m] = l
    out = np.full((S, S, 3), 235, np.uint8)
    m = zb > -1e8
    out[m] = (img[m][:, None] * np.array([245, 190, 60])).clip(0, 255).astype(np.uint8)
    gap = zr > zb + 0.8 * k                                     # a face turned away is the nearest thing here: seen into
    out[gap] = (225, 30, 30)
    return out, int(gap.sum())


def cell(job):
    part, key = job
    one, two = load(key)
    (a, ga), (b, gb) = view(one, two, False), view(one, two, True)
    return part, np.concatenate([a, b], 0), ga, gb


def main():
    out, args = sys.argv[1], sys.argv[2:]
    if args[0].startswith("@"):
        jobs = [tuple(l.strip().split("=")[:2]) for l in open(args[0][1:], encoding="utf-8") if "=" in l]
    else:
        jobs = [(a, a) for a in args]
    jobs = [j for j in jobs if os.path.exists(DIR + j[1] + ".bin")]
    os.makedirs(out, exist_ok=True)
    with Pool(8) as pool:
        cells = pool.map(cell, jobs, chunksize=4)
    per = COLS * ROWS // 2
    for s in range(0, len(cells), per):
        im = Image.new("RGB", (COLS * S, (ROWS // 2) * (2 * S + 14)), "white")
        dr = ImageDraw.Draw(im)
        for i, (part, px, ga, gb) in enumerate(cells[s:s + per]):
            x, y = i % COLS * S, i // COLS * (2 * S + 14)
            im.paste(Image.fromarray(px), (x, y + 14))
            dr.text((x + 3, y + 1), part, fill="black")
        im.save(os.path.join(out, "sheet%02d.png" % (s // per)))
    print(len(cells), "pieces; most red:", sorted(((c[2] + c[3], c[0]) for c in cells), reverse=True)[:40])
    open(os.path.join(out, "red.txt"), "w").write("\n".join(c[0] for c in cells if c[2] + c[3] > 0))


if __name__ == "__main__":
    main()
