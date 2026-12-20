package dev.studworks.brick;

import java.util.ArrayList;
import java.util.List;

/**
 * A mould: one shape of piece, made in every colour (DESIGN §4). Sizes are in studs across ({@code width} along x,
 * {@code depth} along z, before turning) and plates high (a brick is 3 plates). {@code part} is the part number builders
 * know and imported files use; {@code aliases} are other numbers files use for the same shape.
 *
 * <p>Its connectors (DESIGN §7), in the piece's own frame (LDU, x and z from the middle of its underside):
 * <ul>
 * <li>{@link #studPoints()}: the studs on top, from {@link Top}: every stud of the grid, one in the middle (a jumper:
 * half a stud off the grid), or none (a tile).</li>
 * <li>{@link #holePoints()}: where a stud can go in underneath: under every grid stud, and, on pieces two or more studs
 * both ways, also between four of them (the tubes), so a piece can sit half a stud over on a jumper.</li>
 * </ul>
 */
public record Mould(String part, String key, Kind kind, int width, int depth, int plates, Top top, Body body, int sideStuds, String... aliases) {
    /** How tall it is and whether its top is studded: a brick, a plate, or a smooth tile. */
    public enum Kind { BRICK, PLATE, TILE }

    /** The studs on top: the full grid, one in the middle (jumpers), or none. */
    public enum Top { GRID, CENTRE, NONE }

    /**
     * The body: square-cornered, round (round plates, bricks and tiles), or a headlight brick's (its front set back
     * {@link #HEADLIGHT_INSET} above a lip at the bottom, its side stud standing on the set-back face; from LDraw's 4070).
     */
    public enum Body { BOX, ROUND, HEADLIGHT }

    /** How far a headlight brick's front is set back (LDU), and how tall the lip under it is. */
    public static final int HEADLIGHT_INSET = 4, HEADLIGHT_LIP = 4;
    /** Side studs stand this far below the top of the body (LDU; LDraw's side-stud bricks). */
    public static final int SIDE_STUD_DROP = 10;

    /** One stud's pitch, a plate's height and a stud's own size, in LDraw units (LDU, 0.4 mm). */
    public static final int STUD = 20, PLATE = 8, STUD_DIAMETER = 12, STUD_HEIGHT = 4;

    /** The plain mould of its kind: the full grid of studs (none for a tile), square body. */
    public Mould(String part, String key, Kind kind, int width, int depth, int plates, String... aliases) {
        this(part, key, kind, width, depth, plates, kind == Kind.TILE ? Top.NONE : Top.GRID, Body.BOX, 0, aliases);
    }

    /** A mould with no side studs. */
    public Mould(String part, String key, Kind kind, int width, int depth, int plates, Top top, Body body, String... aliases) {
        this(part, key, kind, width, depth, plates, top, body, 0, aliases);
    }

    /** A stud: where its base's middle is and which way it points, in the piece's own frame (LDU; a unit normal). */
    public record Stud(float x, float y, float z, float nx, float ny, float nz) {
        public boolean onTop() {
            return ny > 0.5f;
        }
    }

    public boolean studs() {
        return top != Top.NONE;
    }

    public boolean round() {
        return body == Body.ROUND;
    }

    /** How far the front (+z) face is set back from the footprint's edge, in LDU (a headlight brick's). */
    public float frontInset() {
        return body == Body.HEADLIGHT ? HEADLIGHT_INSET : 0;
    }

    /** Height of the body in LDU (studs not counted). */
    public int height() {
        return plates * PLATE;
    }

    /** The studs on top, as {x, z} pairs in LDU (cached). */
    public List<float[]> studPoints() {
        return Points.of(this).studs;
    }

    /**
     * Every stud, on top and on the side, with its direction (cached). Side studs stand on the +z face (the front of a
     * piece with studs on one side; LDraw's -z), in a row along x, {@link #SIDE_STUD_DROP} below the top.
     */
    public List<Stud> allStuds() {
        return Points.of(this).all;
    }

    /** Where studs go in underneath, as {x, z} pairs in LDU (cached). */
    public List<float[]> holePoints() {
        return Points.of(this).holes;
    }

    /** The connector points of each mould, worked out once. */
    private record Points(List<float[]> studs, List<float[]> holes, List<Stud> all) {
        private static final java.util.Map<String, Points> CACHE = new java.util.concurrent.ConcurrentHashMap<>();

        static Points of(Mould m) {
            return CACHE.computeIfAbsent(m.key, k -> make(m));
        }

        private static Points make(Mould m) {
            float hw = m.width * STUD / 2f, hd = m.depth * STUD / 2f;
            List<float[]> grid = new ArrayList<>();
            for (int i = 0; i < m.width; i++) {
                for (int j = 0; j < m.depth; j++) {
                    grid.add(new float[] {-hw + STUD / 2f + i * STUD, -hd + STUD / 2f + j * STUD});
                }
            }
            List<float[]> studs = switch (m.top) {
                case GRID -> grid;
                case CENTRE -> List.of(new float[] {0, 0});
                case NONE -> List.of();
            };
            List<float[]> holes = new ArrayList<>(grid);
            if (m.width >= 2 && m.depth >= 2) {
                for (int i = 1; i < m.width; i++) {
                    for (int j = 1; j < m.depth; j++) {
                        holes.add(new float[] {-hw + i * STUD, -hd + j * STUD});
                    }
                }
            }
            List<Stud> all = new ArrayList<>();
            for (float[] st : studs) {
                all.add(new Stud(st[0], m.height(), st[1], 0, 1, 0));
            }
            for (int i = 0; i < m.sideStuds; i++) {
                all.add(new Stud(-hw + STUD / 2f + i * STUD, m.height() - SIDE_STUD_DROP, hd - m.frontInset(), 0, 0, 1));
            }
            return new Points(List.copyOf(studs), List.copyOf(holes), List.copyOf(all));
        }
    }
}
