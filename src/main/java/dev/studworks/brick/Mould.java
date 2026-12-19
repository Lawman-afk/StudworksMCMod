package dev.studworks.brick;

/**
 * A mould: one shape of piece, made in every colour (DESIGN §4). Sizes are in studs across ({@code width} along x,
 * {@code depth} along z, before turning) and plates high (a brick is 3 plates). {@code part} is the part number builders
 * know and imported files use; {@code aliases} are other numbers files use for the same shape.
 */
public record Mould(String part, String key, Kind kind, int width, int depth, int plates, String... aliases) {
    /** What the top looks like: studs on top, or smooth. */
    public enum Kind { BRICK, PLATE, TILE }

    /** One stud's pitch, a plate's height and a stud's own size, in LDraw units (LDU, 0.4 mm). */
    public static final int STUD = 20, PLATE = 8, STUD_DIAMETER = 12, STUD_HEIGHT = 4;

    public boolean studs() {
        return kind != Kind.TILE;
    }

    /** Height of the body in LDU (studs not counted). */
    public int height() {
        return plates * PLATE;
    }
}
