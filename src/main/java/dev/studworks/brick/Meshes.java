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
    public record Mesh(float[] tris, float[] twoSided, List<float[]> boxes, @Nullable Joints joints, float[] hidden) {}

    /**
     * The joints the tool read from the part's LDraw primitives (piece frame, LDU): its LDraw origin's height; studs
     * {x, y, z, nx, ny, nz}; stud holes {x, z, y}; Technic holes {x, y, z, ax, ay, az, length, cross (1)}; clips {x, y, z,
     * the bar's axis}.
     */
    public record Joints(float originY, List<float[]> studs, List<float[]> holes, List<float[]> technic, List<float[]> clips) {}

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
        if (d.getInt() != 0x53574D32) {                         // "SWM2"
            return Optional.empty();
        }
        float[] one = floats(d, d.getInt() * 9), two = floats(d, d.getInt() * 9);
        int n = d.getInt();
        List<float[]> boxes = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            boxes.add(floats(d, 6));
        }
        Joints joints = null;
        float[] hidden = new float[0];
        if (d.remaining() >= 4) {
            float oy = d.getFloat();
            joints = new Joints(oy, list(d, 6), list(d, 3), list(d, 8), list(d, 6));
        }
        if (d.remaining() >= 4) {
            hidden = floats(d, d.getInt() * 9);               // (the underside's tubes: not drawn, part of its true solid)
        }
        return Optional.of(new Mesh(one, two, List.copyOf(boxes), joints, hidden));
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
