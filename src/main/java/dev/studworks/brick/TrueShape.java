package dev.studworks.brick;

import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * The true shape of a piece drawn from its LDraw file, for when its boxes say it meets another. Its boxes are steps
 * round its faces, and on a curve the steps stand proud of it: two curved pieces fitted along one arc (a macaroni tile
 * nested in another) met by their boxes though not by their faces (after the user's look, 2026-12-22). Where the boxes
 * meet, points there are tested against the true solids: a piece's own corners, and a small grid through the meeting.
 */
public final class TrueShape {
    private TrueShape() {}

    /** Whether a piece is drawn from its LDraw file (closed, one-sided faces: inside and outside are known). */
    public static boolean of(BrickWorld.Placed p) {
        Meshes.Mesh m = Meshes.of(p.piece().shape().key());
        return m != null && m.twoSided().length == 0;
    }

    /**
     * Whether two pieces truly meet where two of their boxes do (world blocks): a point of the meeting, shrunk by
     * {@code play}, inside both pieces' solids.
     */
    public static boolean meet(BrickWorld.Placed a, BrickWorld.Placed b, Obb boxA, Obb boxB, double play) {
        double[] pa = boxA.bounds(), pb = boxB.bounds();
        double[] lo = new double[3], hi = new double[3];
        for (int k = 0; k < 3; k++) {
            lo[k] = Math.max(pa[k], pb[k]) + play;
            hi[k] = Math.min(pa[k + 3], pb[k + 3]) - play;
            if (hi[k] <= lo[k]) {
                return false;
            }
        }
        // each piece's own corners and face middles in the meeting, inside the other
        if (cornersInside(a, b, lo, hi) || cornersInside(b, a, lo, hi)) {
            return true;
        }
        // a grid through the meeting, inside both (two flat faces crossing there, no corner in it)
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                for (int k = 0; k < 3; k++) {
                    double x = lo[0] + (hi[0] - lo[0]) * (i + 0.5) / 3, y = lo[1] + (hi[1] - lo[1]) * (j + 0.5) / 3,
                            z = lo[2] + (hi[2] - lo[2]) * (k + 0.5) / 3;
                    if (inside(a, x, y, z, play) && inside(b, x, y, z, play)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Whether a stud's post (its middle and four points round it, halfway up) reaches into a piece's true solid. */
    public static boolean studInside(BrickWorld.Placed p, Vector3d base, Vector3d n, double play) {
        double l = p.piece().lduPerBlock();
        Vector3d a = Math.abs(n.y) < 0.9 ? new Vector3d(n).cross(0, 1, 0).normalize() : new Vector3d(1, 0, 0);
        Vector3d b = new Vector3d(n).cross(a).normalize();
        Vector3d mid = new Vector3d(n).mul(Mould.STUD_HEIGHT / 2.0).add(base);
        double r = Mould.STUD_DIAMETER / 2.0 - 1;
        double[][] offs = {{0, 0}, {r, 0}, {-r, 0}, {0, r}, {0, -r}};
        for (double[] o : offs) {
            Vector3d q = new Vector3d(a).mul(o[0]).add(new Vector3d(b).mul(o[1])).add(mid);
            if (inside(p, q.x / l, q.y / l, q.z / l, play)) {
                return true;
            }
        }
        return false;
    }

    private static boolean cornersInside(BrickWorld.Placed from, BrickWorld.Placed into, double[] lo, double[] hi) {
        if (!of(from)) {
            return false;
        }
        Meshes.Mesh m = Meshes.of(from.piece().shape().key());
        float[] t = m.tris();
        double l = from.piece().lduPerBlock();
        Vector3f v = new Vector3f();
        for (int i = 0; i + 8 < t.length; i += 9) {
            for (int c = 0; c < 4; c++) {
                float x = c < 3 ? t[i + 3 * c] : (t[i] + t[i + 3] + t[i + 6]) / 3, y = c < 3 ? t[i + 3 * c + 1] : (t[i + 1] + t[i + 4] + t[i + 7]) / 3,
                        z = c < 3 ? t[i + 3 * c + 2] : (t[i + 2] + t[i + 5] + t[i + 8]) / 3;
                from.piece().toCell(x, y, z, v);
                double wx = from.cell().getX() + v.x / l, wy = from.cell().getY() + v.y / l, wz = from.cell().getZ() + v.z / l;
                if (wx > lo[0] && wx < hi[0] && wy > lo[1] && wy < hi[1] && wz > lo[2] && wz < hi[2] && inside(into, wx, wy, wz, 0)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether a world point (blocks) is inside a piece: its true solid, or for a piece of boxes, a box shrunk by play. */
    static boolean inside(BrickWorld.Placed p, double wx, double wy, double wz, double play) {
        double l = p.piece().lduPerBlock();
        if (!of(p)) {
            // a round plate, brick or tile is round, though its box is square (a ring's rim refused one, 2026-12-22)
            if (p.piece().shape().body() == Mould.Body.ROUND) {
                Vector3f q = local(p, wx, wy, wz, l);
                double r = p.piece().shape().width() * 10 - play * l;
                if (q.x * q.x + q.z * q.z > r * r) {
                    return false;
                }
            }
            Obb pt = Obb.of(wx, wy, wz, new double[][] {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}}, new double[] {1e-6, 1e-6, 1e-6});
            for (Obb o : Obb.of(p)) {
                if (o.intersects(pt, play)) {
                    return true;
                }
            }
            return false;
        }
        // into the piece's own frame (LDU), then a ray along x: inside if it crosses its faces an odd number of times. Some
        // files leave a hinge's teeth or a ring's end open, so a ray past them miscounts (a plate would not go on a stud
        // beside one, 2026-12-22): a second ray, up, must agree, or a third, along z, decides.
        Vector3f q = local(p, wx, wy, wz, l);
        // (what reaches into its own stud, as a rod's end, is the stud: what sits on the stud has room for it)
        for (Mould.Stud s : p.piece().shape().allStuds()) {
            float dx = q.x - s.x(), dy = q.y - s.y(), dz = q.z - s.z(), up = dx * s.nx() + dy * s.ny() + dz * s.nz();
            double r = Mould.STUD_DIAMETER / 2.0;
            if (up > 0 && up <= Mould.STUD_HEIGHT && dx * dx + dy * dy + dz * dz - up * up <= r * r) {
                return false;
            }
        }
        Meshes.Mesh mesh = Meshes.of(p.piece().shape().key());
        boolean x = odd(mesh, q, 1, 1.3e-3f, 2.7e-3f), y = odd(mesh, q, 2.3e-3f, 1, 1.7e-3f);
        return x == y ? x : odd(mesh, q, 1.9e-3f, 3.1e-3f, 1);
    }

    /** A world point (blocks) in a piece's own frame (LDU). */
    private static Vector3f local(BrickWorld.Placed p, double wx, double wy, double wz, double l) {
        Vector3f q = new Vector3f((float) ((wx - p.cell().getX()) * l - p.piece().x()), (float) ((wy - p.cell().getY()) * l - p.piece().y()),
                (float) ((wz - p.cell().getZ()) * l - p.piece().z()));
        return new Quaternionf(p.piece().rotation()).conjugate().transform(q);
    }

    private static boolean odd(Meshes.Mesh mesh, Vector3f q, float dx, float dy, float dz) {
        return (crossings(mesh.tris(), q, dx, dy, dz) + crossings(mesh.hidden(), q, dx, dy, dz) & 1) == 1;
    }

    /** How many of these faces a ray from q crosses (its way a hair off the axes: never along an edge). */
    private static int crossings(float[] t, Vector3f q, float dx, float dy, float dz) {
        int hits = 0;
        for (int i = 0; i + 8 < t.length; i += 9) {
            float e1x = t[i + 3] - t[i], e1y = t[i + 4] - t[i + 1], e1z = t[i + 5] - t[i + 2];
            float e2x = t[i + 6] - t[i], e2y = t[i + 7] - t[i + 1], e2z = t[i + 8] - t[i + 2];
            float px = dy * e2z - dz * e2y, py = dz * e2x - dx * e2z, pz = dx * e2y - dy * e2x;
            float det = e1x * px + e1y * py + e1z * pz;
            if (Math.abs(det) < 1e-9f) {
                continue;
            }
            float inv = 1 / det;
            float sx = q.x - t[i], sy = q.y - t[i + 1], sz = q.z - t[i + 2];
            float u = (sx * px + sy * py + sz * pz) * inv;
            if (u < 0 || u > 1) {
                continue;
            }
            float qx = sy * e1z - sz * e1y, qy = sz * e1x - sx * e1z, qz = sx * e1y - sy * e1x;
            float v = (dx * qx + dy * qy + dz * qz) * inv;
            if (v < 0 || u + v > 1) {
                continue;
            }
            float tt = (e2x * qx + e2y * qy + e2z * qz) * inv;
            if (tt > 0) {
                hits++;
            }
        }
        return hits;
    }
}
