package dev.studworks.client;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.IntUnaryOperator;

import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import com.mojang.blaze3d.vertex.VertexConsumer;

import dev.studworks.Studworks;
import dev.studworks.brick.Piece;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.Util;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The see-through ghost of many pieces (a lifted build, a set's step or whole model): its faces worked out once, then
 * only moved. Drawn piece by piece from nothing every frame, a few hundred pieces were most of the frame (the user's
 * 3,072-brick miniature, 2026-12-22). The more pieces, the plainer: each piece whole; then only the faces that can be
 * seen from outside; then those of the pieces' bodies, without studs.
 */
final class GhostMesh {
    /** The most faces of a ghost: with each piece whole, and at all (each is written again every frame). */
    static final int WHOLE = 12_000, MOST = 16_000;
    /** Up to this many pieces are worked out at once; more, off the frame. */
    private static final int AT_ONCE = 40;

    /** Four corners a face, in blocks from the build's origin; its way out; its piece's colour. */
    private final float[] at;
    private final float[] out;
    private final int[] rgb;
    /** Around all its pieces, blocks from the origin, unturned. */
    final AABB bounds;
    /** Whether faces were left out for want of room. */
    final boolean cut;

    private GhostMesh(Faces f, AABB bounds) {
        this.at = Arrays.copyOf(f.at, f.n * 12);
        this.out = Arrays.copyOf(f.out, f.n * 3);
        this.rgb = Arrays.copyOf(f.rgb, f.n);
        this.bounds = bounds;
        this.cut = f.full;
    }

    int faces() {
        return rgb.length;
    }

    /** The ghost of these pieces (each measured in LDU from one origin); {@code colour}: a piece's, by its place in the list. */
    static CompletableFuture<GhostMesh> of(List<Piece> parts, IntUnaryOperator colour) {
        if (parts.size() <= AT_ONCE) {
            return CompletableFuture.completedFuture(make(parts, colour));
        }
        return CompletableFuture.supplyAsync(() -> make(parts, colour), Util.backgroundExecutor()).exceptionally(e -> {
            Studworks.LOGGER.warn("A ghost of {} pieces couldn't be drawn", parts.size(), e);
            return new GhostMesh(new Faces(0), new AABB(0, 0, 0, 0, 0, 0));
        });
    }

    static GhostMesh make(List<Piece> parts, IntUnaryOperator colour) {
        AABB all = null;
        for (Piece p : parts) {
            all = all == null ? p.fullBox() : all.minmax(p.fullBox());
        }
        AABB bounds = all == null ? new AABB(0, 0, 0, 0, 0, 0) : all;
        // Each piece whole, drawn in a little, as a single piece's ghost is.
        Faces f = new Faces(WHOLE);
        for (int i = 0; i < parts.size() && !f.full; i++) {
            Piece p = parts.get(i);
            f.colour = colour.applyAsInt(i) & 0xFFFFFF;
            PieceMesher.piece(p, List.of(), inset(p), f);
        }
        if (!f.full) {
            return new GhostMesh(f, bounds);
        }
        // The outside of the whole, drawn in as one (its faces lying on the ground's would flicker).
        Hidden hidden = new Hidden(parts, List.of(), Math.max(1, dev.studworks.legacy.J21.first(parts).scale() * 3 / 8));
        double in = inset(dev.studworks.legacy.J21.first(parts)) / dev.studworks.legacy.J21.first(parts).lduPerBlock();
        for (boolean studs : new boolean[] {true, false}) {
            f = new Faces(MOST);
            f.shrink(bounds, in);
            for (int i = 0; i < parts.size() && !f.full; i++) {
                Piece p = parts.get(i);
                f.colour = colour.applyAsInt(i) & 0xFFFFFF;
                PieceMesher.Sink seen = hidden.visible(p, f);
                if (studs) {
                    PieceMesher.piece(p, List.of(), 0, seen);
                } else {
                    body(p, seen);
                }
            }
            if (!f.full) {
                break;
            }
        }
        return new GhostMesh(f, bounds);
    }

    /** How far in a ghost is drawn, LDU. */
    static float inset(Piece p) {
        return PieceMesher.GHOST_INSET * dev.studworks.legacy.J21.clamp(p.scale() / 4f, 0.5f, 2.5f);
    }

    /** A piece as one plain box, turned as it is. */
    private static void body(Piece p, PieceMesher.Sink to) {
        float[] lo = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE}, hi = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        for (float[] b : p.shape().boxes()) {
            for (int k = 0; k < 3; k++) {
                lo[k] = Math.min(lo[k], b[k]);
                hi[k] = Math.max(hi[k], b[k + 3]);
            }
        }
        for (Direction d : Direction.values()) {
            int a = d.getAxis().ordinal(), u = (a + 1) % 3, v = (a + 2) % 3;
            boolean up = d.getAxisDirection() == Direction.AxisDirection.POSITIVE;
            Vector3f[] c = new Vector3f[4];
            for (int i = 0; i < 4; i++) {
                float[] q = new float[3];
                q[a] = up ? hi[a] : lo[a];
                q[u] = i == 1 || i == 2 ? hi[u] : lo[u];
                q[v] = i >= 2 ? hi[v] : lo[v];
                c[up ? i : 3 - i] = p.toCell(q[0], q[1], q[2], new Vector3f()).mul(1f / p.lduPerBlock());
            }
            Vector3f n = p.rotation().transform(new Vector3f(d.getStepX(), d.getStepY(), d.getStepZ()));
            to.quad(c[0], c[1], c[2], c[3], n, d, p.colour());
        }
    }

    /** Faces being gathered, up to so many. */
    private static final class Faces implements PieceMesher.Sink {
        private final int most;
        private float[] at = new float[12 * 256], out = new float[3 * 256];
        private int[] rgb = new int[256];
        private int n;
        private boolean full;
        private int colour;
        private final double[] mid = new double[3], by = {1, 1, 1};

        Faces(int most) {
            this.most = most;
        }

        void shrink(AABB b, double in) {
            Vec3 c = b.getCenter();
            double[] size = {b.getXsize(), b.getYsize(), b.getZsize()}, m = {c.x, c.y, c.z};
            for (int k = 0; k < 3; k++) {
                mid[k] = m[k];
                by[k] = size[k] > 4 * in ? (size[k] - 2 * in) / size[k] : 1;
            }
        }

        @Override
        public void quad(Vector3f a, Vector3f b, Vector3f c, Vector3f d, Vector3f normal, Direction facing, int ignored) {
            if (n >= most) {
                full = true;
                return;
            }
            if (n == rgb.length) {
                at = Arrays.copyOf(at, at.length * 2);
                out = Arrays.copyOf(out, out.length * 2);
                rgb = Arrays.copyOf(rgb, n * 2);
            }
            int i = n * 12;
            for (Vector3f v : new Vector3f[] {a, b, c, d}) {
                at[i++] = (float) (mid[0] + (v.x - mid[0]) * by[0]);
                at[i++] = (float) (mid[1] + (v.y - mid[1]) * by[1]);
                at[i++] = (float) (mid[2] + (v.z - mid[2]) * by[2]);
            }
            out[n * 3] = normal.x;
            out[n * 3 + 1] = normal.y;
            out[n * 3 + 2] = normal.z;
            rgb[n++] = colour;
        }
    }

    /** The ghost standing somewhere in the world: its corners there, ready to draw. */
    static final class Stood {
        final BlockPos base;
        private final float[] at;
        private final int[] rgb;
        private final byte[] shade;
        /** Around it, in the world. */
        final AABB box;
        final boolean cut;

        /** Turned by {@code turn} about its origin, which is at {@code origin} (blocks). */
        Stood(GhostMesh m, @Nullable Quaterniond turn, Vector3d origin) {
            base = BlockPos.containing(origin.x, origin.y, origin.z);
            float ox = (float) (origin.x - base.getX()), oy = (float) (origin.y - base.getY()), oz = (float) (origin.z - base.getZ());
            org.joml.Matrix3f r = new org.joml.Matrix3f().set(turn == null ? new Quaterniond() : turn);
            at = new float[m.at.length];
            Vector3f v = new Vector3f();
            for (int i = 0; i < at.length; i += 3) {
                r.transform(v.set(m.at[i], m.at[i + 1], m.at[i + 2]));
                at[i] = v.x + ox;
                at[i + 1] = v.y + oy;
                at[i + 2] = v.z + oz;
            }
            rgb = m.rgb;
            shade = new byte[rgb.length];
            for (int i = 0; i < shade.length; i++) {
                r.transform(v.set(m.out[3 * i], m.out[3 * i + 1], m.out[3 * i + 2]));
                shade[i] = (byte) (switch (Direction.getNearest(v.x, v.y, v.z)) {
                    case UP -> 127;
                    case DOWN -> 64;
                    case NORTH, SOUTH -> 102;
                    default -> 83;
                });
            }
            float[] lo = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE}, hi = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
            for (int c = 0; c < 8; c++) {
                r.transform(v.set((float) ((c & 1) == 0 ? m.bounds.minX : m.bounds.maxX), (float) ((c & 2) == 0 ? m.bounds.minY : m.bounds.maxY),
                        (float) ((c & 4) == 0 ? m.bounds.minZ : m.bounds.maxZ)));
                for (int k = 0; k < 3; k++) {
                    lo[k] = Math.min(lo[k], v.get(k));
                    hi[k] = Math.max(hi[k], v.get(k));
                }
            }
            box = new AABB(lo[0], lo[1], lo[2], hi[0], hi[1], hi[2]).move(origin.x, origin.y, origin.z);
            cut = m.cut;
        }

        int faces() {
            return rgb.length;
        }

        /** Its faces, {@code alpha} see-through, in the pieces' colours or all of one ({@code -1}: theirs). */
        void draw(VertexConsumer to, Vec3 cam, int alpha, int one) {
            float ox = (float) (base.getX() - cam.x), oy = (float) (base.getY() - cam.y), oz = (float) (base.getZ() - cam.z);
            for (int q = 0, i = 0; q < rgb.length; q++) {
                int c = one >= 0 ? one : rgb[q], s = shade[q];
                int argb = alpha << 24 | (c >> 16 & 0xFF) * s / 127 << 16 | (c >> 8 & 0xFF) * s / 127 << 8 | (c & 0xFF) * s / 127;
                for (int k = 0; k < 4; k++, i += 3) {
                    to.vertex(at[i] + ox, at[i + 1] + oy, at[i + 2] + oz).color(argb).endVertex();
                }
            }
        }
    }
}
