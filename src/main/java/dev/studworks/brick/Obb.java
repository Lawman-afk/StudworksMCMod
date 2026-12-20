package dev.studworks.brick;

import org.joml.Quaternionfc;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * A piece's body as a turned box in world blocks (DESIGN §7): exact where the boxes square to the world are not, for
 * pieces turned to an angle. Overlap by separating axes; rays by turning them into the box's own frame.
 */
public final class Obb {
    /** The middle, the box's own axes (unit, in the world), and its half sizes along them, all in blocks. */
    private final double cx, cy, cz;
    private final double[][] axis = new double[3][3];
    private final double[] half = new double[3];

    private Obb(double cx, double cy, double cz) {
        this.cx = cx;
        this.cy = cy;
        this.cz = cz;
    }

    /** A placed piece's body (studs left out). */
    public static Obb of(BrickWorld.Placed placed) {
        Piece p = placed.piece();
        Mould m = p.shape();
        double s = 1.0 / p.lduPerBlock();
        Vector3f c = p.toCell(0, m.height() / 2f, -m.frontInset() / 2f, new Vector3f());
        Obb o = new Obb(placed.cell().getX() + c.x * s, placed.cell().getY() + c.y * s, placed.cell().getZ() + c.z * s);
        Quaternionfc q = p.rotation();
        Vector3f v = new Vector3f();
        for (int a = 0; a < 3; a++) {
            v.set(a == 0 ? 1 : 0, a == 1 ? 1 : 0, a == 2 ? 1 : 0);
            q.transform(v);
            o.axis[a][0] = v.x;
            o.axis[a][1] = v.y;
            o.axis[a][2] = v.z;
        }
        o.half[0] = m.width() * Mould.STUD / 2.0 * s;
        o.half[1] = m.height() / 2.0 * s;
        o.half[2] = (m.depth() * Mould.STUD - m.frontInset()) / 2.0 * s;
        return o;
    }

    /** Whether the two bodies overlap by more than {@code play} blocks (each is shrunk by it on every side). */
    public boolean intersects(Obb o, double play) {
        double[] t = {o.cx - cx, o.cy - cy, o.cz - cz};
        double[][] axes = new double[15][];
        int n = 0;
        for (int i = 0; i < 3; i++) {
            axes[n++] = axis[i];
            axes[n++] = o.axis[i];
        }
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                double[] c = cross(axis[i], o.axis[j]);
                if (dot(c, c) > 1e-10) {
                    axes[n++] = c;
                }
            }
        }
        for (int k = 0; k < n; k++) {
            double[] l = axes[k];
            double len = Math.sqrt(dot(l, l));
            double dist = Math.abs(dot(t, l)) / len;
            double ra = 0, rb = 0;
            for (int i = 0; i < 3; i++) {
                ra += Math.max(0, half[i] - play) * Math.abs(dot(axis[i], l)) / len;
                rb += Math.max(0, o.half[i] - play) * Math.abs(dot(o.axis[i], l)) / len;
            }
            if (dist >= ra + rb) {
                return false;
            }
        }
        return true;
    }

    /** Where a ray from {@code from} to {@code to} first meets the box: the point and the face's direction; or null. */
    public @Nullable Hit clip(Vec3 from, Vec3 to) {
        double[] f = local(from), g = local(to);
        double t0 = 0, t1 = 1;
        int face = -1;
        boolean negative = false;
        for (int a = 0; a < 3; a++) {
            double d = g[a] - f[a];
            if (Math.abs(d) < 1e-12) {
                if (Math.abs(f[a]) > half[a]) {
                    return null;
                }
                continue;
            }
            double ta = (-half[a] - f[a]) / d, tb = (half[a] - f[a]) / d;
            boolean neg = true;
            if (ta > tb) {
                double x = ta;
                ta = tb;
                tb = x;
                neg = false;
            }
            if (ta > t0) {
                t0 = ta;
                face = a;
                negative = neg;
            }
            t1 = Math.min(t1, tb);
            if (t0 > t1) {
                return null;
            }
        }
        if (face < 0) {
            return null;                                        // (starting inside)
        }
        Vec3 at = from.add(to.subtract(from).scale(t0));
        double sign = negative ? -1 : 1;
        Direction dir = Direction.getApproximateNearest(axis[face][0] * sign, axis[face][1] * sign, axis[face][2] * sign);
        return new Hit(at, dir);
    }

    /** A ray's meeting with a box: the point, and the world direction nearest the face's outward normal. */
    public record Hit(Vec3 point, Direction face) {}

    private double[] local(Vec3 p) {
        double[] d = {p.x - cx, p.y - cy, p.z - cz};
        return new double[] {dot(d, axis[0]), dot(d, axis[1]), dot(d, axis[2])};
    }

    private static double dot(double[] a, double[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    private static double[] cross(double[] a, double[] b) {
        return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }
}
