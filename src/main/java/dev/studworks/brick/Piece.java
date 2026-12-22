package dev.studworks.brick;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.AABB;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

/**
 * One placed piece: a mould in a colour, where and how it sits (DESIGN §7: an exact position and turn, not a grid
 * cell), and the build's scale.
 *
 * <ul>
 * <li>Position: the middle of the piece's underside, in LDU from the lowest corner of the cell that owns it.</li>
 * <li>Turn: a quaternion ({@code qx..qw}); placing by hand turns it in quarter turns about the vertical for now.</li>
 * <li>Scale: studs to a block (4 by default; DESIGN §3), so one block is {@code 20 * scale} LDU.</li>
 * </ul>
 * The piece's own frame: x across its width, z across its depth, y up, origin in the middle of its underside.
 */
public record Piece(int mould, int colour, float x, float y, float z, float qx, float qy, float qz, float qw, int scale) {
    public static final int DEFAULT_SCALE = 4;
    /** The sizes a piece can stand at (studs to a block), biggest pieces first; each doubles the last, so studs keep to block edges. */
    public static final java.util.List<Integer> SCALES = java.util.List.of(1, 2, 4, 8, 16, 32);

    public static boolean validScale(int scale) {
        return SCALES.contains(scale);
    }

    /** The next size after {@code scale} ({@code by} 1: smaller pieces, -1: bigger), round from one end to the other. */
    public static int nextScale(int scale, int by) {
        return SCALES.get(Math.floorMod(SCALES.indexOf(scale) + by, SCALES.size()));
    }

    /** A miniature (16 or 32 studs a block): drawn without its hidden faces, one simple shape to walk on. */
    public boolean mini() {
        return scale >= 16;
    }

    /** The same piece at another size, its place in LDU unchanged (a build's parts, measured from one another). */
    public Piece scaled(int to) {
        return to == scale ? this : new Piece(mould, colour, x, y, z, qx, qy, qz, qw, to);
    }

    /** Ints one piece takes in {@link #pack}. */
    private static final int INTS = 9;

    /** Pieces as plain numbers: a cell of a miniature can hold thousands, too many to send as named fields. */
    public static int[] pack(java.util.List<Piece> pieces) {
        int[] out = new int[pieces.size() * INTS];
        int i = 0;
        for (Piece p : pieces) {
            out[i++] = p.mould;
            out[i++] = p.colour | p.scale << 16;
            for (float f : new float[] {p.x, p.y, p.z, p.qx, p.qy, p.qz, p.qw}) {
                out[i++] = Float.floatToRawIntBits(f);
            }
        }
        return out;
    }

    public static java.util.List<Piece> unpack(int[] in) {
        java.util.List<Piece> out = new java.util.ArrayList<>(in.length / INTS);
        for (int i = 0; i + INTS <= in.length; i += INTS) {
            out.add(new Piece(in[i], in[i + 1] & 0xFFFF, Float.intBitsToFloat(in[i + 2]), Float.intBitsToFloat(in[i + 3]), Float.intBitsToFloat(in[i + 4]),
                    Float.intBitsToFloat(in[i + 5]), Float.intBitsToFloat(in[i + 6]), Float.intBitsToFloat(in[i + 7]), Float.intBitsToFloat(in[i + 8]), in[i + 1] >> 16));
        }
        return out;
    }

    public static final Codec<Piece> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("mould").forGetter(Piece::mould),
            Codec.INT.fieldOf("colour").forGetter(Piece::colour),
            Codec.FLOAT.fieldOf("x").forGetter(Piece::x),
            Codec.FLOAT.fieldOf("y").forGetter(Piece::y),
            Codec.FLOAT.fieldOf("z").forGetter(Piece::z),
            Codec.FLOAT.optionalFieldOf("qx", 0f).forGetter(Piece::qx),
            Codec.FLOAT.optionalFieldOf("qy", 0f).forGetter(Piece::qy),
            Codec.FLOAT.optionalFieldOf("qz", 0f).forGetter(Piece::qz),
            Codec.FLOAT.optionalFieldOf("qw", 1f).forGetter(Piece::qw),
            Codec.INT.optionalFieldOf("scale", DEFAULT_SCALE).forGetter(Piece::scale)).apply(i, Piece::new));

    public static final StreamCodec<ByteBuf, Piece> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        buf.writeShort(p.mould);
        buf.writeShort(p.colour);
        buf.writeFloat(p.x);
        buf.writeFloat(p.y);
        buf.writeFloat(p.z);
        buf.writeFloat(p.qx);
        buf.writeFloat(p.qy);
        buf.writeFloat(p.qz);
        buf.writeFloat(p.qw);
        buf.writeByte(p.scale);
    }, buf -> new Piece(buf.readShort(), buf.readShort(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
            buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readByte()));

    /** A piece turned {@code turns} quarter turns about the vertical. */
    public static Piece of(int mould, int colour, float x, float y, float z, int turns, int scale) {
        Quaternionf q = new Quaternionf().rotationY((float) (Math.PI / 2 * Math.floorMod(turns, 4)));
        return new Piece(mould, colour, x, y, z, q.x, q.y, q.z, q.w, scale);
    }

    /** A piece turned {@code yaw} radians about the vertical (any angle: DESIGN §7's turning on one stud). */
    public static Piece ofYaw(int mould, int colour, float x, float y, float z, double yaw, int scale) {
        Quaternionf q = new Quaternionf().rotationY((float) yaw);
        return new Piece(mould, colour, x, y, z, q.x, q.y, q.z, q.w, scale);
    }

    /** Whether it stands the right way up (turned about the vertical only). */
    public boolean upright() {
        return rotation().transform(new Vector3f(0, 1, 0)).y > 0.999f;
    }

    /** Its turn about the vertical, in radians (the angle its own x axis makes, as {@code rotationY} counts it). */
    public double yaw() {
        Vector3f ax = rotation().transform(new Vector3f(1, 0, 0));
        return Math.atan2(-ax.z, ax.x);
    }

    /** Whether its sides line up with the world's (any number of quarter turns, any way): its boxes are then exact. */
    public boolean square() {
        Quaternionfc q = rotation();
        Vector3f v = new Vector3f();
        for (int a = 0; a < 3; a++) {
            v.set(a == 0 ? 1 : 0, a == 1 ? 1 : 0, a == 2 ? 1 : 0);
            q.transform(v);
            float m = Math.max(Math.abs(v.x), Math.max(Math.abs(v.y), Math.abs(v.z)));
            if (m < 0.9999f) {
                return false;
            }
        }
        return true;
    }

    /**
     * Its body as boxes in blocks from its cell's lowest corner: the one exact box when it is square to the world;
     * when turned to an angle, thin slices that follow its outline (for walking, aiming at cells and stud covers).
     */
    public java.util.List<AABB> bodyBoxes() {
        Mould m = shape();
        boolean sq = square();
        java.util.List<AABB> out = new java.util.ArrayList<>();
        for (float[] b : m.boxes()) {
            if (sq) {
                out.add(box(b[0], b[1], b[2], b[3], b[4], b[5]));
                continue;
            }
            float w = b[3] - b[0], d = b[5] - b[2];
            int nx = Math.max(1, Math.round(w / 5f)), nz = Math.max(1, Math.round(d / 5f));
            while (nx * nz > 256) {                             // (a big plate at an angle: coarser slices)
                nx = Math.max(1, nx / 2);
                nz = Math.max(1, nz / 2);
            }
            for (int i = 0; i < nx; i++) {
                for (int j = 0; j < nz; j++) {
                    float x0 = b[0] + w * i / nx, x1 = b[0] + w * (i + 1) / nx, z0 = b[2] + d * j / nz, z1 = b[2] + d * (j + 1) / nz;
                    if (m.round() && !insideCircle(x0, x1, z0, z1, w / 2)) {
                        continue;
                    }
                    out.add(box(x0, b[1], z0, x1, b[4], z1));
                }
            }
        }
        return out;
    }

    private static boolean insideCircle(float x0, float x1, float z0, float z1, float r) {
        float cx = (x0 + x1) / 2, cz = (z0 + z1) / 2;
        return cx * cx + cz * cz <= r * r;
    }

    public Mould shape() {
        return Moulds.get(mould);
    }

    public Quaternionfc rotation() {
        return new Quaternionf(qx, qy, qz, qw);
    }

    /** LDU in one block at this piece's scale. */
    public int lduPerBlock() {
        return Mould.STUD * scale;
    }

    /** The same piece moved by (dx, dy, dz) LDU (to another owning cell, say). */
    public Piece moved(float dx, float dy, float dz) {
        return new Piece(mould, colour, x + dx, y + dy, z + dz, qx, qy, qz, qw, scale);
    }

    /** A point of the piece's own frame (LDU) in its cell's frame (LDU). */
    public Vector3f toCell(float lx, float ly, float lz, Vector3f out) {
        out.set(lx, ly, lz);
        rotation().transform(out);
        return out.add(x, y, z);
    }

    /**
     * The box around the piece's body (studs left out), in blocks from its cell's lowest corner. Exact for quarter
     * turns; around a turned piece it is the box around its corners.
     */
    public AABB bodyBox() {
        float[] lo = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE}, hi = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        for (float[] b : shape().boxes()) {
            for (int k = 0; k < 3; k++) {
                lo[k] = Math.min(lo[k], b[k]);
                hi[k] = Math.max(hi[k], b[k + 3]);
            }
        }
        return box(lo[0], lo[1], lo[2], hi[0], hi[1], hi[2]);
    }

    /** As {@link #bodyBox()}, studs included. */
    public AABB fullBox() {
        float[] b = shape().bounds();
        return box(b[0], b[1], b[2], b[3], b[4], b[5]);
    }

    private AABB box(float x0, float y0, float z0, float x1, float y1, float z1) {
        Quaternionfc q = rotation();
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, minZ = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;
        Vector3f v = new Vector3f();
        for (int c = 0; c < 8; c++) {
            v.set((c & 1) == 0 ? x0 : x1, (c & 2) == 0 ? y0 : y1, (c & 4) == 0 ? z0 : z1);
            q.transform(v);
            minX = Math.min(minX, v.x);
            minY = Math.min(minY, v.y);
            minZ = Math.min(minZ, v.z);
            maxX = Math.max(maxX, v.x);
            maxY = Math.max(maxY, v.y);
            maxZ = Math.max(maxZ, v.z);
        }
        double s = 1.0 / lduPerBlock();
        return new AABB((x + snap(minX)) * s, (y + snap(minY)) * s, (z + snap(minZ)) * s,
                (x + snap(maxX)) * s, (y + snap(maxY)) * s, (z + snap(maxZ)) * s);
    }

    /** Rounds away float noise from turning (a quarter turn leaves 1e-6 crumbs). */
    private static float snap(float v) {
        float r = Math.round(v * 64f) / 64f;
        return Math.abs(r - v) < 1e-3f ? r : v;
    }
}
