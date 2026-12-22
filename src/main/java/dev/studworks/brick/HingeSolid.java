package dev.studworks.brick;

import java.util.BitSet;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.joml.Quaterniond;
import org.joml.Vector3d;

/**
 * A piece as solid points one LDU apart in its own frame, for two pieces that turn on one another (a hinge's halves, a
 * door and its frame): they stop where they truly meet, not where their boxes brush (after the user's look, 2026-12-22:
 * hinges stopped short of how far they can move, and a mailbox's door swung into the box). Only the points a unit
 * inside a piece count, so faces that touch or cross by a hair, as they do in the part files, are no meeting.
 */
final class HingeSolid {
    /** Points that must lie deep in both before they meet (a few stray ones come of files with open edges). */
    private static final int MEET = 12;

    private static final Map<Integer, HingeSolid> SOLIDS = new ConcurrentHashMap<>();
    private static final Map<String, Boolean> MET = new ConcurrentHashMap<>();

    private final int x0, y0, z0, nx, ny, nz;
    private final BitSet core;

    private HingeSolid(Mould m) {
        float[] b = m.bounds();
        x0 = (int) Math.floor(b[0]) - 2;
        y0 = (int) Math.floor(b[1]) - 2;
        z0 = (int) Math.floor(b[2]) - 2;
        nx = (int) Math.ceil(b[3]) + 2 - x0;
        ny = (int) Math.ceil(b[4]) + 2 - y0;
        nz = (int) Math.ceil(b[5]) + 2 - z0;
        BitSet solid = new BitSet(nx * ny * nz);
        Meshes.Mesh mesh = Meshes.of(m.key());
        if (mesh != null) {
            // inside if at least two of the rays along x, y and z say so
            BitSet[] ways = new BitSet[3];
            for (int axis = 0; axis < 3; axis++) {
                ways[axis] = new BitSet(nx * ny * nz);
                parity(mesh.tris(), axis, ways[axis]);
                parity(mesh.hidden(), axis, ways[axis]);
            }
            BitSet xy = (BitSet) ways[0].clone(), any = (BitSet) ways[0].clone();
            xy.and(ways[1]);
            any.or(ways[1]);
            any.and(ways[2]);
            solid.or(xy);
            solid.or(any);
        } else {
            for (float[] box : m.boxes()) {
                double r = (box[3] - box[0]) / 2;
                fill(solid, box, m.round() ? r * r : -1);
            }
        }
        for (Mould.Stud s : m.allStuds()) {
            double r = Mould.STUD_DIAMETER / 2.0;
            for (int i = 0; i < nx * ny * nz; i++) {
                double dx = x0 + i % nx + 0.5 - s.x(), dy = y0 + i / nx % ny + 0.5 - s.y(), dz = z0 + i / (nx * ny) + 0.5 - s.z();
                double up = dx * s.nx() + dy * s.ny() + dz * s.nz();
                if (up > -1 && up < Mould.STUD_HEIGHT && dx * dx + dy * dy + dz * dz - up * up < r * r) {
                    solid.set(i);
                }
            }
        }
        core = new BitSet(nx * ny * nz);
        for (int i = solid.nextSetBit(0); i >= 0; i = solid.nextSetBit(i + 1)) {
            if (i >= nx * ny && solid.get(i - 1) && solid.get(i + 1) && solid.get(i - nx) && solid.get(i + nx) && solid.get(i - nx * ny) && solid.get(i + nx * ny)) {
                core.set(i);
            }
        }
    }

    private void fill(BitSet solid, float[] b, double round) {
        for (int z = 0; z < nz; z++) {
            for (int y = 0; y < ny; y++) {
                for (int x = 0; x < nx; x++) {
                    double px = x0 + x + 0.5, py = y0 + y + 0.5, pz = z0 + z + 0.5;
                    if (px > b[0] && px < b[3] && py > b[1] && py < b[4] && pz > b[2] && pz < b[5] && (round < 0 || px * px + pz * pz < round)) {
                        solid.set(x + nx * (y + ny * z));
                    }
                }
            }
        }
    }

    /** Flips every point past each face a ray along {@code axis} crosses: those left set are inside. */
    private void parity(float[] t, int axis, BitSet out) {
        int u = (axis + 1) % 3, v = (axis + 2) % 3;
        int[] lo = {x0, y0, z0}, n = {nx, ny, nz}, step = {1, nx, nx * ny};
        for (int i = 0; i + 8 < t.length; i += 9) {
            double au = t[i + u], av = t[i + v], bu = t[i + 3 + u], bv = t[i + 3 + v], cu = t[i + 6 + u], cv = t[i + 6 + v];
            double det = (bu - au) * (cv - av) - (cu - au) * (bv - av);
            if (Math.abs(det) < 1e-9) {
                continue;
            }
            // (each ray a hair off the middle: never along an edge)
            int ua = Math.max(0, (int) Math.floor(Math.min(au, Math.min(bu, cu)) - lo[u] - 1)), ub = Math.min(n[u] - 1, (int) Math.ceil(Math.max(au, Math.max(bu, cu)) - lo[u]));
            int va = Math.max(0, (int) Math.floor(Math.min(av, Math.min(bv, cv)) - lo[v] - 1)), vb = Math.min(n[v] - 1, (int) Math.ceil(Math.max(av, Math.max(bv, cv)) - lo[v]));
            for (int j = ua; j <= ub; j++) {
                double pu = lo[u] + j + 0.5013;
                for (int k = va; k <= vb; k++) {
                    double pv = lo[v] + k + 0.4979;
                    double s = ((pu - au) * (cv - av) - (cu - au) * (pv - av)) / det, w = ((bu - au) * (pv - av) - (pu - au) * (bv - av)) / det;
                    if (s < 0 || w < 0 || s + w > 1) {
                        continue;
                    }
                    double at = t[i + axis] + s * (t[i + 3 + axis] - t[i + axis]) + w * (t[i + 6 + axis] - t[i + axis]);
                    int base = j * step[u] + k * step[v];
                    for (int d = Math.max(0, (int) Math.ceil(at - lo[axis] - 0.5)); d < n[axis]; d++) {
                        out.flip(base + d * step[axis]);
                    }
                }
            }
        }
    }

    private static HingeSolid of(int mould) {
        return SOLIDS.computeIfAbsent(mould, k -> new HingeSolid(Moulds.get(k)));
    }

    /**
     * Whether two pieces of one scale lie deep in one another, their joint's own room (within {@code room} LDU of the
     * line through {@code at} along {@code axis}, world LDU) left out.
     */
    static boolean meet(BrickWorld.Placed a, BrickWorld.Placed b, Vector3d at, Vector3d axis, double room) {
        Vector3d oa = Connect.origin(a), ob = Connect.origin(b);
        Quaterniond qa = Connect.turn(a.piece()).conjugate();
        Quaterniond rel = new Quaterniond(qa).mul(Connect.turn(b.piece())).normalize();
        Vector3d off = qa.transform(new Vector3d(ob).sub(oa)), pin = qa.transform(new Vector3d(at).sub(oa)), way = qa.transform(new Vector3d(axis));
        if (rel.w < 0) {
            rel.set(-rel.x, -rel.y, -rel.z, -rel.w);
        }
        String key = a.piece().mould() + "," + b.piece().mould() + "," + room + "," + Math.round(off.x * 8) + "," + Math.round(off.y * 8) + "," + Math.round(off.z * 8) + ","
                + Math.round(rel.x * 512) + "," + Math.round(rel.y * 512) + "," + Math.round(rel.z * 512) + "," + Math.round(rel.w * 512);
        Boolean known = MET.get(key);
        if (known != null) {
            return known;
        }
        HingeSolid sa = of(a.piece().mould()), sb = of(b.piece().mould());
        int deep = 0;
        Vector3d p = new Vector3d(), r = new Vector3d();
        for (int i = sb.core.nextSetBit(0); i >= 0 && deep < MEET; i = sb.core.nextSetBit(i + 1)) {
            rel.transform(p.set(sb.x0 + i % sb.nx + 0.5, sb.y0 + i / sb.nx % sb.ny + 0.5, sb.z0 + i / (sb.nx * sb.ny) + 0.5)).add(off);
            int x = (int) Math.floor(p.x) - sa.x0, y = (int) Math.floor(p.y) - sa.y0, z = (int) Math.floor(p.z) - sa.z0;
            if (x < 0 || y < 0 || z < 0 || x >= sa.nx || y >= sa.ny || z >= sa.nz || !sa.core.get(x + sa.nx * (y + sa.ny * z))) {
                continue;
            }
            r.set(p).sub(pin);
            double along = r.dot(way);
            if (r.lengthSquared() - along * along > room * room) {
                deep++;
            }
        }
        if (MET.size() > 8192) {
            MET.clear();
        }
        MET.put(key, deep >= MEET);
        return deep >= MEET;
    }
}
