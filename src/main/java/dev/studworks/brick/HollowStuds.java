package dev.studworks.brick;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Which studs are hollow (open studs: a bar's end goes in), by part, from the LDraw files (their stud2, stud2a, stud6
 * and stud17a studs): each as its base in the part's own LDraw frame and how deep a bar goes in from the stud's top,
 * measured down its axis in the part's geometry (x, y, z, depth); a negative depth is a hole right through the part,
 * that long. The table is studworks/hollow_studs.txt in the jar.
 */
final class HollowStuds {
    static final Map<String, float[]> BY_PART = read();

    private static Map<String, float[]> read() {
        Map<String, float[]> out = new HashMap<>();
        try (InputStream in = HollowStuds.class.getResourceAsStream("/studworks/hollow_studs.txt")) {
            if (in == null) {
                throw new IllegalStateException("studworks/hollow_studs.txt is missing");
            }
            for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                String[] f = line.split(" ");
                if (f.length < 5 || f[0].equals("#")) {
                    continue;
                }
                float[] v = new float[f.length - 1];
                for (int i = 0; i < v.length; i++) {
                    v[i] = Float.parseFloat(f[i + 1]);
                }
                out.put(f[0], v);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out;
    }

    private HollowStuds() {}
}
