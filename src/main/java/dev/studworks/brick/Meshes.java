package dev.studworks.brick;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

/**
 * Pieces drawn from their own LDraw geometry (plants, flags, flames, food, animals: shapes too free to build from
 * solids). Each is a file in the jar, {@code studworks/meshes/<key>.bin}, made by {@code tools/ldraw_mesh.py} from the
 * LDraw library (CC BY 4.0): its triangles less its studs (the mod draws studs, as on every piece), in the piece's
 * frame (LDU), and boxes round its body (for walking, aiming and overlap). Read on both sides, once, whole.
 */
public final class Meshes {
    /**
     * Triangles (9 floats each: three corners) seen from one side, wound counter-clockwise from outside; triangles seen
     * from both sides (from files without LDraw's back-face marks); boxes {x0, y0, z0, x1, y1, z1}. LDU, the piece's frame.
     */
    public record Mesh(float[] tris, float[] twoSided, List<float[]> boxes, @Nullable Joints joints, float[] hidden, float[] faces, float[] twoSidedFaces) {}

    /**
     * The joints the tool read from the part's LDraw primitives (piece frame, LDU): its LDraw origin's height; studs
     * {x, y, z, nx, ny, nz}; stud holes {x, z, y}; Technic holes {x, y, z, ax, ay, az, length, cross (1)}; clips {x, y, z,
     * the bar's axis}. Then those measured on the part's solid: pin and axle segments {middle, axis, length, cross (1)};
     * bars {middle, axis, length, free ends (1 the axis' way, 2 the other)}; bar holes {mouth, way out, depth, through
     * (1)}; pivots.
     */
    public record Joints(float originY, List<float[]> studs, List<float[]> holes, List<float[]> technic, List<float[]> clips,
                         List<float[]> shafts, List<float[]> bars, List<float[]> barHoles, List<Mould.Pivot> pivots) {}

    private static final Map<String, Optional<Mesh>> CACHE = new ConcurrentHashMap<>();

    private Meshes() {}

    /** The mesh of a mould's key, or null if it is built from solids. */
    public static @Nullable Mesh of(String key) {
        return CACHE.computeIfAbsent(key, Meshes::load).orElse(null);
    }

    private static Optional<Mesh> load(String key) {
        byte[] bytes;
        try (InputStream in = Meshes.class.getResourceAsStream("/studworks/meshes/" + key + ".bin")) {
            if (in == null) {
                return Optional.empty();
            }
            bytes = in.readAllBytes();                          // (one read: byte by byte from a jar was slow)
        } catch (IOException e) {
            return Optional.empty();
        }
        ByteBuffer d = ByteBuffer.wrap(bytes);
        if (d.getInt() != 0x53574D35) {                         // "SWM5"
            return Optional.empty();
        }
        // faces of four corners (a triangle's third twice), and the same as triangles (for the true solid)
        float[] oneF = floats(d, d.getInt() * 12), twoF = floats(d, d.getInt() * 12);
        float[] one = triangles(oneF), two = triangles(twoF);
        int n = d.getInt();
        List<float[]> boxes = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            boxes.add(floats(d, 6));
        }
        float oy = d.getFloat();
        List<float[]> studs = list(d, 6), holes = list(d, 3), technic = list(d, 8), clips = list(d, 6);
        float[] hidden = floats(d, d.getInt() * 9);           // (the underside's tubes: not drawn, part of its true solid)
        List<float[]> shafts = list(d, 8), bars = list(d, 8), barHoles = list(d, 8);
        List<Mould.Pivot> pivots = new ArrayList<>();
        for (int i = d.getInt(); i > 0; i--) {
            String kind = word(d), mate = word(d);
            float[] v = floats(d, 11);
            pivots.add(new Mould.Pivot(v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8], kind, mate, v[9], v[10]));
        }
        float[] backs = floats(d, d.getInt() * 12);             // (faces seen from behind through a gap: drawn, no part of the solid)
        float[] drawn = java.util.Arrays.copyOf(oneF, oneF.length + backs.length);
        System.arraycopy(backs, 0, drawn, oneF.length, backs.length);
        Joints joints = new Joints(oy, studs, holes, technic, clips, shafts, bars, barHoles, List.copyOf(pivots));
        return Optional.of(new Mesh(one, two, List.copyOf(boxes), joints, hidden, drawn, twoF));
    }

    private static String word(ByteBuffer d) {
        byte[] b = new byte[d.get()];
        d.get(b);
        return new String(b, java.nio.charset.StandardCharsets.US_ASCII);
    }

    /** Faces of four corners as triangles (two each, or one where the third corner is twice). */
    private static float[] triangles(float[] q) {
        java.util.List<float[]> out = new ArrayList<>();
        for (int i = 0; i + 11 < q.length; i += 12) {
            out.add(new float[] {q[i], q[i + 1], q[i + 2], q[i + 3], q[i + 4], q[i + 5], q[i + 6], q[i + 7], q[i + 8]});
            boolean tri = q[i + 9] == q[i + 6] && q[i + 10] == q[i + 7] && q[i + 11] == q[i + 8];
            if (!tri) {
                out.add(new float[] {q[i], q[i + 1], q[i + 2], q[i + 6], q[i + 7], q[i + 8], q[i + 9], q[i + 10], q[i + 11]});
            }
        }
        float[] f = new float[out.size() * 9];
        for (int k = 0; k < out.size(); k++) {
            System.arraycopy(out.get(k), 0, f, k * 9, 9);
        }
        return f;
    }

    private static List<float[]> list(ByteBuffer d, int each) {
        int n = d.getInt();
        List<float[]> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            out.add(floats(d, each));
        }
        return List.copyOf(out);
    }

    private static float[] floats(ByteBuffer d, int n) {
        float[] f = new float[n];
        for (int i = 0; i < n; i++) {
            f[i] = d.getFloat();
        }
        return f;
    }
}
