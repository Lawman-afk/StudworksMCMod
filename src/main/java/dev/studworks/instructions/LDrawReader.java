package dev.studworks.instructions;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3d;

import dev.studworks.brick.Mould;
import dev.studworks.brick.Moulds;
import dev.studworks.brick.Palette;

/**
 * Reads a set's building file (DESIGN §6): LDraw {@code .ldr} / {@code .mpd} (several models in one file, {@code 0 FILE}
 * ... {@code 0 NOFILE}), and BrickLink Studio's {@code .io} (a zip holding an LDraw model: {@link StudioFile}).
 *
 * <ul>
 * <li>Steps end at {@code 0 STEP} (or {@code 0 ROTSTEP}). A sub-model's steps come before the step that puts it in
 * place, as a booklet builds a sub-assembly first; each use of a sub-model builds it again.</li>
 * <li>Coordinates: LDraw's y points down and a part's origin is the middle of its top; the mod's y points up and a
 * piece's origin is the middle of its underside. The frames meet by a half turn about x ({@code F = diag(1, -1, -1)}):
 * a part placed by matrix {@code M} at {@code p} becomes a piece turned {@code F M F} at {@code F (p + M (0, h, 0))}.</li>
 * <li>Colour 16 is the colour of the reference that placed the model; colours missing from the palette take its
 * nearest colour.</li>
 * </ul>
 */
public final class LDrawReader {
    private static final int MAX_DEPTH = 32;

    private final Map<String, List<String>> files = new HashMap<>();
    private final List<List<Planned>> steps = new ArrayList<>();

    private LDrawReader() {}

    /** Reads a file by its name's extension: .io (Studio), or LDraw text. */
    public static Instructions read(String fileName, byte[] data) throws IOException {
        String lower = fileName.toLowerCase(Locale.ROOT);
        String text = lower.endsWith(".io") ? StudioFile.model(data) : new String(data, StandardCharsets.UTF_8);
        String name = fileName.replaceAll("\\.[^.]*$", "");
        return parse(name, text);
    }

    /** Reads LDraw text: the first model in it is the one built. */
    public static Instructions parse(String name, String text) throws IOException {
        LDrawReader r = new LDrawReader();
        String main = r.split(text);
        r.flatten(main, new Matrix3f(), new Vector3d(), 16, 0);
        return r.finish(name);
    }

    /** Splits an MPD into its models; returns the first model's name. */
    private String split(String text) {
        String current = "<main>";
        String first = null;
        List<String> lines = new ArrayList<>();
        files.put(current, lines);
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.strip();
            if (line.isEmpty()) {
                continue;
            }
            String[] t = line.split("\\s+", 3);
            if (t.length >= 3 && t[0].equals("0") && t[1].equalsIgnoreCase("FILE")) {
                current = key(t[2]);
                lines = new ArrayList<>();
                files.put(current, lines);
                if (first == null) {
                    first = current;
                }
                continue;
            }
            if (t.length >= 2 && t[0].equals("0") && t[1].equalsIgnoreCase("NOFILE")) {
                continue;
            }
            lines.add(line);
        }
        if (first != null && files.get("<main>").stream().noneMatch(l -> l.startsWith("1 "))) {
            return first;
        }
        return "<main>";
    }

    private static String key(String fileName) {
        return fileName.strip().toLowerCase(Locale.ROOT).replace('\\', '/');
    }

    /** Builds a model (and its sub-models, first) into {@link #steps}, placed by {@code rot} at {@code at} (LDraw frame). */
    private void flatten(String model, Matrix3f rot, Vector3d at, int colour, int depth) throws IOException {
        List<String> lines = files.get(model);
        if (lines == null || depth > MAX_DEPTH) {
            return;
        }
        List<Planned> step = new ArrayList<>();
        for (String line : lines) {
            String[] t = line.split("\\s+");
            if (t[0].equals("0")) {
                if (t.length >= 2 && (t[1].equalsIgnoreCase("STEP") || t[1].equalsIgnoreCase("ROTSTEP"))) {
                    emit(step);
                    step = new ArrayList<>();
                }
                continue;
            }
            if (!t[0].equals("1") || t.length < 15) {
                continue;                                   // lines, triangles and quads: a model file has none that matter
            }
            int c;
            float[] v = new float[12];
            try {
                c = Integer.parseInt(t[1]);
                for (int i = 0; i < 12; i++) {
                    v[i] = Float.parseFloat(t[2 + i]);
                }
            } catch (NumberFormatException e) {
                continue;
            }
            if (c == 16) {
                c = colour;
            }
            String ref = key(String.join(" ", java.util.Arrays.copyOfRange(t, 14, t.length)));
            // This reference's place in the model: at + rot * (x, y, z), turned rot * m.
            Matrix3f m = new Matrix3f(v[3], v[6], v[9], v[4], v[7], v[10], v[5], v[8], v[11]);   // (column-major: a d g / b e h / c f i)
            org.joml.Vector3f moved = rot.transform(new org.joml.Vector3f(v[0], v[1], v[2]));
            Vector3d where = new Vector3d(at).add(moved.x, moved.y, moved.z);
            Matrix3f turn = new Matrix3f(rot).mul(m);
            if (files.containsKey(ref) && !drawnPart(ref)) {
                flatten(ref, turn, where, c, depth + 1);
                continue;
            }
            if (!leftOut(ref)) {
                step.add(part(ref, c, turn, where));
            }
        }
        emit(step);
    }

    /**
     * Whether a model inside the file is a part's own drawing (files carry the parts LDraw's library lacks or that were
     * bent for the model: hoses, stickered slopes): it is that one part, not the discs and tubes it is drawn from. A
     * shortcut is a few parts put together, and is taken apart as a model is.
     */
    private boolean drawnPart(String ref) {
        return ref.endsWith(".dat") && files.get(ref).stream().limit(12).noneMatch(l -> l.contains("!LDRAW_ORG") && l.contains("Shortcut"));
    }

    /**
     * What a set's file holds that is no piece to build with: a figure's head, body, arms and legs (the mod has no
     * figures), and the drawn stretches of a bent hose (a hundred to a hose, no part number of their own).
     */
    private boolean leftOut(String ref) {
        String part = number(ref);
        return part.matches("(973|3626|381[4-9]|3820)([a-z].*)?") || files.containsKey(ref) && !Character.isDigit(part.isEmpty() ? 'x' : part.charAt(0));
    }

    /** A part's number from its file's name ("5770 - 3039d01.dat", a part inside set 5770's file: 3039d01). */
    private static String number(String ref) {
        String part = ref.endsWith(".dat") ? ref.substring(0, ref.length() - 4) : ref;
        int dash = part.lastIndexOf(" - ");
        return dash < 0 ? part : part.substring(dash + 3);
    }

    /** The mould for a part number: itself, the plain part of a printed or put-together one, or another make of the same part (3001a, 3665b). */
    private static int mould(String part) {
        String plain = part.replaceAll("(p[0-9a-z]+|c[0-9]+|d[0-9]+)$", "");
        for (String n : new String[] {part, plain}) {
            int mould = Moulds.byPart(n);
            if (mould >= 0) {
                return mould;
            }
        }
        String make = plain.replaceAll("(?<=[0-9])[a-f]$", "");
        for (String letter : new String[] {"", "a", "b", "c", "d"}) {
            int mould = Moulds.byPart(make + letter);
            if (mould >= 0) {
                return mould;
            }
        }
        return -1;
    }

    private void emit(List<Planned> step) {
        if (!step.isEmpty()) {
            steps.add(List.copyOf(step));
        }
    }

    /** A part placed in the model (LDraw frame) as a planned piece (the mod's frame). */
    private static Planned part(String ref, int ldrawColour, Matrix3f turn, Vector3d where) {
        String part = number(ref);
        int mould = mould(part);
        int colour = colour(ldrawColour);
        // A part the mod lacks: taken as brick-high (slopes and most others are), so its stand-in stands on what's below.
        // The underside's middle: where the mould says it lies in the part's own frame (most parts: h down its y).
        float[] o = mould >= 0 ? Moulds.get(mould).ldrawOrigin() : new float[] {0, 3 * Mould.PLATE, 0};
        org.joml.Vector3f down = turn.transform(new org.joml.Vector3f(o[0], o[1], o[2]));
        double bx = where.x + down.x, by = where.y + down.y, bz = where.z + down.z;
        // Into the mod's frame: F = diag(1, -1, -1).
        Matrix3f f = new Matrix3f().scaling(1, -1, -1);
        Matrix3f t = mould >= 0 && Moulds.get(mould).ldrawAlongZ() ? new Matrix3f(turn).mul(new Matrix3f().rotationY((float) (Math.PI / 2))) : turn;
        Matrix3f r = new Matrix3f(f).mul(t).mul(f);
        Quaternionf q = r.determinant() > 0 ? new Quaternionf().setFromNormalized(r) : new Quaternionf();
        return new Planned(mould, part, colour, (float) bx, (float) -by, (float) -bz, q.x, q.y, q.z, q.w);
    }

    /** The palette colour for an LDraw colour code (direct colours, 0x2RRGGBB, by nearest). */
    private static int colour(int code) {
        int c = Palette.byLdraw(code);
        if (c >= 0) {
            return c;
        }
        if ((code & 0xFF000000) == 0x02000000) {
            return Palette.nearest(code & 0xFFFFFF, false);
        }
        int[] known = COLOURS.get(code);
        return known != null ? Palette.nearest(known[0], known[1] == 1) : 6;   // (a code LDraw doesn't know: light grey)
    }

    /** Every colour LDraw knows (studworks/ldraw_colours.txt, from its LDConfig.ldr): code to {rgb, 1 when see-through}. */
    private static final java.util.Map<Integer, int[]> COLOURS = colours();

    private static java.util.Map<Integer, int[]> colours() {
        java.util.Map<Integer, int[]> out = new java.util.HashMap<>();
        try (java.io.InputStream in = LDrawReader.class.getResourceAsStream("/studworks/ldraw_colours.txt")) {
            if (in == null) {
                throw new IllegalStateException("studworks/ldraw_colours.txt is missing");
            }
            for (String line : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
                String[] f = line.split(" ");
                if (f.length == 3) {
                    out.put(Integer.parseInt(f[0]), new int[] {Integer.parseInt(f[1], 16), f[2].equals("t") ? 1 : 0});
                }
            }
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return out;
    }

    /** The model set on the ground: lowest point at y = 0, its middle moved to x = z = 0 by whole studs. */
    private Instructions finish(String name) throws IOException {
        if (steps.isEmpty()) {
            throw new IOException("no parts in the file");
        }
        float minY = Float.MAX_VALUE, minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, minZ = Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;
        for (List<Planned> s : steps) {
            for (Planned p : s) {
                minY = Math.min(minY, p.y());
                minX = Math.min(minX, p.x());
                maxX = Math.max(maxX, p.x());
                minZ = Math.min(minZ, p.z());
                maxZ = Math.max(maxZ, p.z());
            }
        }
        float dx = Math.round((minX + maxX) / 2 / Mould.STUD) * (float) Mould.STUD, dz = Math.round((minZ + maxZ) / 2 / Mould.STUD) * (float) Mould.STUD;
        List<List<Planned>> out = new ArrayList<>(steps.size());
        for (List<Planned> s : steps) {
            List<Planned> moved = new ArrayList<>(s.size());
            for (Planned p : s) {
                moved.add(new Planned(p.mould(), p.part(), p.colour(), p.x() - dx, p.y() - minY, p.z() - dz, p.qx(), p.qy(), p.qz(), p.qw()));
            }
            out.add(List.copyOf(moved));
        }
        return new Instructions(name, List.copyOf(out));
    }
}
