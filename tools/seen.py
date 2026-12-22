"""Finds the faces of a mesh whose back a player can see (a gap one looks into the piece through), from ten sides.

close(one, both, hidden, studs) -> (faces of `one` to draw from both sides, faces of `hidden` to draw after all, studs
whose foot shows from below: `foot` gives the faces that close it), as index sets. Faces are lists of 3 or 4 points, wound counter-clockwise from outside; studs (base, way) as the game adds them.
"""
import numpy as np

VIEWS = [(a, b) for b in (40, -40) for a in (35, 125, 215, 305)] + [(0, 89), (0, -89)]
S = 170
FOOT = 1 << 30      # (ids from here on are studs')
MOST = 300          # the most hidden triangles drawn after all in one piece


def stud(x, y, z, nx, ny, nz):
    n = np.array([nx, ny, nz], float)
    u = np.cross(n, [1, 0, 0] if abs(nx) < 0.9 else [0, 1, 0])
    u /= np.linalg.norm(u)
    v = np.cross(n, u)
    a = np.linspace(0, 2 * np.pi, 13)
    base = np.array([x, y, z], float)
    ring = base + 6 * (np.cos(a)[:, None] * u + np.sin(a)[:, None] * v)
    top = ring + 4 * n
    out = []
    for i in range(12):
        out += [[ring[i], ring[i + 1], top[i + 1]], [ring[i], top[i + 1], top[i]], [base + 4 * n, top[i], top[i + 1]]]
    return out


def close(one, both, hidden, studs):
    """A hidden tube is drawn whole or not at all; then the faces still seen from behind are looked for again."""
    turn, show, feet = look(one, both, hidden, studs)
    if not show:
        return turn, show, feet
    root = list(range(len(hidden)))

    def find(i):
        while root[i] != i:
            root[i] = root[root[i]]
            i = root[i]
        return i
    at = {}
    for i, t in enumerate(hidden):
        for q in t:
            k = tuple(round(c * 4) for c in q)
            root[find(i)] = find(at.setdefault(k, i))
    seen = {find(i) for i in show}
    show = {i for i in range(len(hidden)) if find(i) in seen}
    if len(show) > MOST:                                        # (a big slope's two dozen tubes: too dear to draw for a sliver)
        turn, _, feet = look(one, both, [], studs)
        return turn, set(), feet
    turn, _, feet = look(one, both, [], studs, [hidden[i] for i in sorted(show)])
    return turn, show, feet


def look(one, both, hidden, studs, more=()):
    T, ids = [], []                                             # (triangles; ids: >= 0 a one-sided face, -1 others, <= -2 hidden)
    for k, p in enumerate(one):
        T.append(p[:3]); ids.append(k)
        if len(p) == 4:
            T.append([p[0], p[2], p[3]]); ids.append(k)
    for p in both:
        T.append(p[:3]); ids.append(-1)
        if len(p) == 4:
            T.append([p[0], p[2], p[3]]); ids.append(-1)
    for k, p in enumerate(more):                                # (tube walls now drawn: their backs count too)
        T.append(p[:3]); ids.append(len(one) + k)
    first_stud = len(T)
    for s in studs:
        for t in stud(*s[:6]):
            T.append(t); ids.append(FOOT + (len(T) - 1 - first_stud) // 36)
    last_stud = len(T)
    for k, p in enumerate(hidden):
        T.append(p[:3]); ids.append(-2 - k)
        if len(p) == 4:
            T.append([p[0], p[2], p[3]]); ids.append(-2 - k)
    T, ids = np.array(T, float).reshape(-1, 3, 3), np.array(ids)
    if not len(T):
        return set(), set(), set()
    kind = np.where(ids >= 0, 0, np.where(ids == -1, 1, 2))      # 0 one-sided, 1 both-sided, 2 hidden (one-sided)
    kind[first_stud:last_stud] = 3                              # a stud: one-sided, nothing to be done about it
    n = np.cross(T[:, 1] - T[:, 0], T[:, 2] - T[:, 0])
    ok = np.linalg.norm(n, axis=1) > 1e-7
    T, ids, kind, n = T[ok], ids[ok], kind[ok], n[ok]
    turn, show = {}, {}
    for a, b in VIEWS:
        a, b = np.radians(a), np.radians(b)
        R = np.array([[1, 0, 0], [0, np.cos(b), -np.sin(b)], [0, np.sin(b), np.cos(b)]]) @ np.array([[np.cos(a), 0, np.sin(a)], [0, 1, 0], [-np.sin(a), 0, np.cos(a)]])
        P = T @ R.T
        lo, hi = P.reshape(-1, 3).min(0), P.reshape(-1, 3).max(0)
        k = min((S - 4) / max(hi[0] - lo[0], hi[1] - lo[1], 1), 4.0)
        XY = (P[..., :2] - lo[:2]) * k + 2
        face = n @ R[2]
        front, back, hid = (np.full((S, S), -1e9) for _ in range(3))
        bid, hidk = np.full((S, S), -1), np.full((S, S), -1)
        x0, x1 = np.ceil(XY[..., 0].min(1)).astype(int), np.floor(XY[..., 0].max(1)).astype(int)
        y0, y1 = np.ceil(XY[..., 1].min(1)).astype(int), np.floor(XY[..., 1].max(1)).astype(int)
        e = (XY[:, 1, 1] - XY[:, 2, 1]) * (XY[:, 0, 0] - XY[:, 2, 0]) + (XY[:, 2, 0] - XY[:, 1, 0]) * (XY[:, 0, 1] - XY[:, 2, 1])
        for i in np.nonzero((x1 >= x0) & (y1 >= y0) & (np.abs(e) > 1e-7))[0]:
            kd, f = kind[i], face[i]
            if kd == 2 and f < 0:
                continue
            t, z = XY[i], P[i, :, 2]
            Y, X = np.ogrid[y0[i]:y1[i] + 1, x0[i]:x1[i] + 1]
            u = ((t[1, 1] - t[2, 1]) * (X - t[2, 0]) + (t[2, 0] - t[1, 0]) * (Y - t[2, 1])) / e[i]
            v = ((t[2, 1] - t[0, 1]) * (X - t[2, 0]) + (t[0, 0] - t[2, 0]) * (Y - t[2, 1])) / e[i]
            w = 1 - u - v
            zz = u * z[0] + v * z[1] + w * z[2]
            if kd == 2:
                buf, idb = hid, hidk
            elif kd in (0, 3) and f < 0:
                buf, idb = back, bid
            else:
                buf, idb = front, None
            sl = (slice(y0[i], y1[i] + 1), slice(x0[i], x1[i] + 1))
            m = (u >= -1e-6) & (v >= -1e-6) & (w >= -1e-6) & (zz > buf[sl])
            buf[sl][m] = zz[m]
            if idb is not None:
                idb[sl][m] = ids[i] if kd != 2 else -2 - ids[i]
        gap = back > front + 0.6
        useh = gap & (hid > back - 0.05)                        # (a hidden face stands there: that one, drawn, fills it)
        for buf, store in ((bid[gap & ~useh], turn), (hidk[useh], show)):
            for q, c in zip(*np.unique(buf, return_counts=True)):
                store[int(q)] = store.get(int(q), 0) + int(c)
    return ({q for q, c in turn.items() if c >= 3 and 0 <= q < FOOT}, {q for q, c in show.items() if c >= 3 and q >= 0},
            {q - FOOT for q, c in turn.items() if c >= 3 and q >= FOOT})


def foot(x, y, z, nx, ny, nz):
    """The underside of a stud, facing away from it: three faces of four corners and more, an eight-sided disc."""
    n = np.array([nx, ny, nz], float)
    u = np.cross(n, [1, 0, 0] if abs(nx) < 0.9 else [0, 1, 0])
    u /= np.linalg.norm(u)
    v = np.cross(n, u)
    a = np.radians(np.arange(8) * 45 + 22.5)
    r = np.array([x, y, z], float) + 6 * (np.cos(a)[:, None] * u + np.sin(a)[:, None] * v)
    return [[list(map(float, r[k])) for k in q] for q in ((3, 2, 1, 0), (4, 3, 0, 7), (7, 6, 5, 4))]
