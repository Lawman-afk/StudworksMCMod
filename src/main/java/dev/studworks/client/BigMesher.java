package dev.studworks.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.joml.Vector3f;

import dev.studworks.brick.BigPiece;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

/** A big piece's faces cut along the blocks it passes through, each block's share by itself (see {@link BigPiece}). */
public final class BigMesher {
    private BigMesher() {}

    /** The faces of {@code big} in the block {@code at} (measured from the piece's cell), given in that block's own frame. */
    public static void draw(BigPiece big, BlockPos at, PieceMesher.Sink sink) {
        List<float[]> faces = faces(big).get(at);
        if (faces == null) {
            return;
        }
        Vector3f a = new Vector3f(), b = new Vector3f(), c = new Vector3f(), d = new Vector3f(), n = new Vector3f();
        for (float[] f : faces) {
            a.set(f[0] - at.getX(), f[1] - at.getY(), f[2] - at.getZ());
            b.set(f[3] - at.getX(), f[4] - at.getY(), f[5] - at.getZ());
            c.set(f[6] - at.getX(), f[7] - at.getY(), f[8] - at.getZ());
            d.set(f[9] - at.getX(), f[10] - at.getY(), f[11] - at.getZ());
            n.set(f[12], f[13], f[14]);
            sink.quad(a, b, c, d, n, Direction.getNearest(n.x, n.y, n.z), (int) f[15]);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<BlockPos, List<float[]>> faces(BigPiece big) {
        Object known = big.faces();
        if (known == null) {
            synchronized (big) {
                known = big.faces();
                if (known == null) {
                    known = cut(big);
                    big.faces(known);
                }
            }
        }
        return (Map<BlockPos, List<float[]>>) known;
    }

    private static Map<BlockPos, List<float[]>> cut(BigPiece big) {
        Map<BlockPos, List<float[]>> out = new HashMap<>();
        AABB box = big.box();
        // (only its body's blocks draw: a stud standing out of the last of them stays whole in it)
        int[] lo = {(int) Math.floor(box.minX + 1e-4), (int) Math.floor(box.minY + 1e-4), (int) Math.floor(box.minZ + 1e-4)};
        int[] hi = {(int) Math.floor(box.maxX - 1e-4), (int) Math.floor(box.maxY - 1e-4), (int) Math.floor(box.maxZ - 1e-4)};
        PieceMesher.piece(big.piece, big.covers, (a, b, c, d, n, facing, colour) -> {
            List<float[]> polys = new ArrayList<>();
            polys.add(d.equals(c) ? new float[] {a.x, a.y, a.z, b.x, b.y, b.z, c.x, c.y, c.z}
                    : new float[] {a.x, a.y, a.z, b.x, b.y, b.z, c.x, c.y, c.z, d.x, d.y, d.z});
            for (int axis = 0; axis < 3; axis++) {
                List<float[]> next = new ArrayList<>();
                for (float[] p : polys) {
                    split(p, axis, lo[axis], hi[axis], next);
                }
                polys = next;
            }
            for (float[] p : polys) {
                int k = p.length / 3;
                float x = 0, y = 0, z = 0;
                for (int i = 0; i < k; i++) {
                    x += p[3 * i] / k;
                    y += p[3 * i + 1] / k;
                    z += p[3 * i + 2] / k;
                }
                // (a face lying between two blocks belongs to the one its piece fills)
                BlockPos at = new BlockPos(dev.studworks.legacy.J21.clamp((int) Math.floor(x - n.x * 1e-3f), lo[0], hi[0]), dev.studworks.legacy.J21.clamp((int) Math.floor(y - n.y * 1e-3f), lo[1], hi[1]),
                        dev.studworks.legacy.J21.clamp((int) Math.floor(z - n.z * 1e-3f), lo[2], hi[2]));
                List<float[]> list = out.computeIfAbsent(at, q -> new ArrayList<>());
                for (int i = 1; i + 1 < k; i += 2) {
                    int j = Math.min(i + 2, k - 1);
                    list.add(new float[] {p[0], p[1], p[2], p[3 * i], p[3 * i + 1], p[3 * i + 2], p[3 * i + 3], p[3 * i + 4], p[3 * i + 5],
                            p[3 * j], p[3 * j + 1], p[3 * j + 2], n.x, n.y, n.z, colour});
                }
            }
        });
        return out;
    }

    /** Cuts a flat many-sided face at every whole number between lo and hi along an axis. */
    private static void split(float[] p, int axis, int lo, int hi, List<float[]> out) {
        float min = Float.MAX_VALUE, max = -Float.MAX_VALUE;
        for (int i = axis; i < p.length; i += 3) {
            min = Math.min(min, p[i]);
            max = Math.max(max, p[i]);
        }
        for (int at = Math.max(lo + 1, (int) Math.floor(min)); at <= hi && at < max - 1e-4f; at++) {
            if (at <= min + 1e-4f) {
                continue;
            }
            float[] below = side(p, axis, at, false);
            p = side(p, axis, at, true);
            if (below.length >= 9) {
                out.add(below);
            }
        }
        if (p.length >= 9) {
            out.add(p);
        }
    }

    /** The part of a face on one side of a cut. */
    private static float[] side(float[] p, int axis, float at, boolean above) {
        int n = p.length / 3, k = 0;
        float[] out = new float[p.length + 6];
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            float a = p[3 * i + axis] - at, b = p[3 * j + axis] - at;
            if (!above) {
                a = -a;
                b = -b;
            }
            if (a >= 0) {
                System.arraycopy(p, 3 * i, out, k, 3);
                k += 3;
            }
            if (a > 0 && b < 0 || a < 0 && b > 0) {
                // (worked out from the same end whichever face asks, so two faces' shared edge is cut at one point)
                boolean swap = p[3 * i + axis] > p[3 * j + axis];
                int s = swap ? j : i, e = swap ? i : j;
                float t = (at - p[3 * s + axis]) / (p[3 * e + axis] - p[3 * s + axis]);
                for (int q = 0; q < 3; q++) {
                    out[k + q] = q == axis ? at : p[3 * s + q] + t * (p[3 * e + q] - p[3 * s + q]);
                }
                k += 3;
            }
        }
        return java.util.Arrays.copyOf(out, k);
    }
}
