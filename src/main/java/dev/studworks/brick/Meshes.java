package dev.studworks.brick;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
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
 * frame (LDU), and boxes round its body (for walking, aiming and overlap). Read on both sides, once.
 */
public final class Meshes {
    /** Triangles (9 floats each: three corners) and boxes {x0, y0, z0, x1, y1, z1}, LDU in the piece's frame. */
    public record Mesh(float[] tris, List<float[]> boxes) {}

    private static final Map<String, Optional<Mesh>> CACHE = new ConcurrentHashMap<>();

    private Meshes() {}

    /** The mesh of a mould's key, or null if it is built from solids. */
    public static @Nullable Mesh of(String key) {
        return CACHE.computeIfAbsent(key, Meshes::load).orElse(null);
    }

    private static Optional<Mesh> load(String key) {
        try (InputStream in = Meshes.class.getResourceAsStream("/studworks/meshes/" + key + ".bin")) {
            if (in == null) {
                return Optional.empty();
            }
            DataInputStream d = new DataInputStream(in);
            if (d.readInt() != 0x53574D31) {                    // "SWM1"
                return Optional.empty();
            }
            float[] tris = new float[d.readInt() * 9];
            for (int i = 0; i < tris.length; i++) {
                tris[i] = d.readFloat();
            }
            int n = d.readInt();
            List<float[]> boxes = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                float[] b = new float[6];
                for (int k = 0; k < 6; k++) {
                    b[k] = d.readFloat();
                }
                boxes.add(b);
            }
            return Optional.of(new Mesh(tris, List.copyOf(boxes)));
        } catch (IOException e) {
            return Optional.empty();
        }
    }
}
