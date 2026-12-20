package dev.studworks.brick;

import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import dev.studworks.brick.Mould.Solid;
import dev.studworks.brick.Mould.Stud;

/**
 * Moulds whose bodies are not one box: slopes and brackets (DESIGN §13 step 4/5). Each lists its solids, its studs, its
 * holes and where its origin lies in its LDraw frame; anything left null is the mould's usual.
 *
 * <p>Taken from the LDraw part files (read 2026-12-20), turned into the mod's frame: y up from the underside, the front
 * (where a slope runs down, where a bracket's flap stands) toward +z, which is LDraw's -z. Slopes: a 4 LDU lip at the
 * low edge, the studs in the back row. Brackets: a 1x2 plate with a 4 LDU thick flap at its front edge, its studs
 * facing forward.
 */
public final class MouldShapes {
    /** A shape: solids, studs, holes ({x, z} pairs) and LDraw origin ({x, y, z}); null for the mould's usual. */
    public record Shape(@Nullable List<Solid> solids, @Nullable List<Stud> studs, @Nullable List<float[]> holes, float @Nullable [] ldrawOrigin) {}

    private static final Map<String, Shape> SHAPES = Map.ofEntries(
            // Slope 45 2x2 (3039): one row of studs at the back, then down 20 over 20 to a 4 high lip.
            Map.entry("slope_45_2x2", slope(20, 20, 20)),
            // Slope 45 2x1 (3040b): the same, one stud wide.
            Map.entry("slope_45_2x1", slope(10, 20, 20)),
            // Slope 33 3x2 (3298): one row of studs, then down 20 over 40.
            Map.entry("slope_33_3x2", slope(20, 30, 40)),
            // Inverted slopes (3660, 3665): full studs on top; underneath, flat at the back, sloping up to a 4 high front.
            Map.entry("slope_inv_45_2x2", inverted(20)),
            Map.entry("slope_inv_45_2x1", inverted(10)),
            // The cheese slope (54200): 1x1, two plates high, no studs, from 16 at the back down to a 4 high front.
            Map.entry("cheese_slope", new Shape(List.of(new Solid(-10, 10, new float[] {-10, 0, 10, 0, 10, 4, -10, 16})), List.of(),
                    List.of(new float[] {0, 0}), new float[] {0, 0, 0})),
            // Brackets: a 1x2 plate (studs on top) and a flap at its front, studs facing forward.
            Map.entry("bracket_1x2_1x2_down", bracket(-32, 8, List.of(-2f))),
            Map.entry("bracket_1x2_1x2_up", bracket(0, 20, List.of(10f))),
            Map.entry("bracket_1x2_2x2_down", bracket(-32, 8, List.of(-2f, -22f))),
            // From the Rebrickable ranking (2026-12-20), shapes from their LDraw files:
            Map.entry("slope_45_2x3", slope(30, 20, 20)),
            Map.entry("slope_45_2x4", slope(40, 20, 20)),
            Map.entry("slope_33_3x1", slope(10, 30, 40)),
            Map.entry("slope_65_2x1x2", slope(10, 20, 20, 48, 4)),
            Map.entry("slope_65_2x2x2", slope(20, 20, 20, 48, 4)),
            Map.entry("slope_75_2x1x3", slope(10, 20, 20, 72, 0)),
            Map.entry("slope_inv_33_3x2", new Shape(List.of(new Solid(-20, 20, new float[] {-30, 0, -10, 0, 30, 21, 30, 24, -30, 24})), null,
                    List.of(new float[] {-10, -20}, new float[] {10, -20}), new float[] {0, 24, -20})),
            Map.entry("slope_30_1x2", new Shape(List.of(new Solid(-20, 20, new float[] {-10, 0, 10, 0, 10, 4, -10, 16})), List.of(), null,
                    new float[] {0, 0, 0})),
            // Corners: an L of three studs, the back right quarter missing.
            Map.entry("plate_2x2_corner", corner(8, true)),
            Map.entry("brick_2x2_corner", corner(24, true)),
            Map.entry("tile_2x2_corner", corner(8, false)),
            // Plates with fewer studs.
            Map.entry("plate_2x2_two_studs", studsOnly(List.of(new float[] {-10, -10}, new float[] {10, -10}), 8)),
            Map.entry("plate_1x4_two_studs", studsOnly(List.of(new float[] {-30, 0}, new float[] {30, 0}), 8)),
            Map.entry("jumper_1x3", studsOnly(List.of(new float[] {-10, 0}, new float[] {10, 0}), 8)),
            // Small brackets (1 wide) and the 2x2 one facing up.
            Map.entry("bracket_1x2_2x2_up", bracket(0, 40, List.of(10f, 30f))),
            Map.entry("bracket_1x1_1x1_down", bracket1(-12, 8, List.of(-2f))),
            Map.entry("bracket_1x1_1x1_up", bracket1(0, 20, List.of(10f))),
            Map.entry("bracket_1x1_2x1_up", bracket1(0, 40, List.of(10f, 30f))),
            // More studs on sides (14 up on a brick: 10 below its top).
            Map.entry("brick_1x1_studs_2_sides", sides(24, List.of(new float[] {0, 14, 10, 0, 0, 1}, new float[] {0, 14, -10, 0, 0, -1}), 1)),
            Map.entry("brick_1x1_studs_4_sides", sides(24, List.of(new float[] {0, 14, 10, 0, 0, 1}, new float[] {0, 14, -10, 0, 0, -1},
                    new float[] {10, 14, 0, 1, 0, 0}, new float[] {-10, 14, 0, -1, 0, 0}), 1)),
            Map.entry("brick_1x2_studs_2_sides", sides(24, List.of(new float[] {-10, 14, 10, 0, 0, 1}, new float[] {10, 14, 10, 0, 0, 1},
                    new float[] {-10, 14, -10, 0, 0, -1}, new float[] {10, 14, -10, 0, 0, -1}), 2)),
            Map.entry("brick_1x1x5_side_studs", sides(40, List.of(new float[] {0, 30, 10, 0, 0, 1}, new float[] {0, 10, 10, 0, 0, 1}), 1)),
            Map.entry("brick_1x2x5_side_studs", sides(40, List.of(new float[] {-10, 30, 10, 0, 0, 1}, new float[] {10, 30, 10, 0, 0, 1},
                    new float[] {-10, 10, 10, 0, 0, 1}, new float[] {10, 10, 10, 0, 0, 1}), 2)));

    private MouldShapes() {}

    public static @Nullable Shape of(String key) {
        return SHAPES.get(key);
    }

    /**
     * A slope brick {@code hw} half-wide, {@code hd} half-deep: the back row of studs on a flat top, then down to a lip
     * 4 high at the front over {@code run} LDU.
     */
    private static Shape slope(float hw, float hd, float run) {
        return slope(hw, hd, run, 24, 4);
    }

    /** A slope brick {@code top} high with a lip {@code lip} high at the front (65 and 75 degree slopes are taller). */
    private static Shape slope(float hw, float hd, float run, float top, float lip) {
        float back = hd - run;                                  // the slope starts where the studded top ends
        List<Stud> studs = new java.util.ArrayList<>();
        for (float x = -hw + 10; x < hw; x += 20) {
            studs.add(new Stud(x, top, -hd + 10, 0, 1, 0));
        }
        return new Shape(List.of(new Solid(-hw, hw, new float[] {-hd, 0, hd, 0, hd, lip, back, top, -hd, top})), studs, null,
                new float[] {0, top, -(hd - 10)});
    }

    /** An inverted slope {@code hw} half-wide and 2 deep: studs all over the top, holes only in the back row. */
    private static Shape inverted(float hw) {
        List<float[]> holes = new java.util.ArrayList<>();
        for (float x = -hw + 10; x < hw; x += 20) {
            holes.add(new float[] {x, -10});
        }
        return new Shape(List.of(new Solid(-hw, hw, new float[] {-20, 0, 0, 0, 20, 20, 20, 24, -20, 24})), null, holes,
                new float[] {0, 24, -10});
    }

    /** A corner: an L of three studs (or none, a tile), {@code h} high, the back right quarter (+x, -z) missing (LDraw's 2420). */
    private static Shape corner(float h, boolean studded) {
        List<Stud> studs = new java.util.ArrayList<>();
        if (studded) {
            for (float[] p : new float[][] {{-10, 10}, {10, 10}, {-10, -10}}) {
                studs.add(new Stud(p[0], h, p[1], 0, 1, 0));
            }
        }
        return new Shape(List.of(Solid.box(-20, 0, 0, 20, h, 20), Solid.box(-20, 0, -20, 0, h, 0)), studs,
                List.of(new float[] {-10, 10}, new float[] {10, 10}, new float[] {-10, -10}), new float[] {10, h, 10});
    }

    /** A plain body with only these top studs ({x, z} pairs), {@code h} high. */
    private static Shape studsOnly(List<float[]> at, float h) {
        List<Stud> studs = new java.util.ArrayList<>();
        for (float[] p : at) {
            studs.add(new Stud(p[0], h, p[1], 0, 1, 0));
        }
        return new Shape(null, studs, null, null);
    }

    /** A brick {@code h} high, {@code wide} studs across, with its top studs and these side studs ({x, y, z, nx, ny, nz}). */
    private static Shape sides(float h, List<float[]> side, int wide) {
        List<Stud> studs = new java.util.ArrayList<>();
        for (int i = 0; i < wide; i++) {
            studs.add(new Stud(-wide * 10 + 10 + i * 20, h, 0, 0, 1, 0));
        }
        for (float[] p : side) {
            studs.add(new Stud(p[0], p[1], p[2], p[3], p[4], p[5]));
        }
        return new Shape(null, studs, null, null);
    }

    /** A 1x1 bracket: a 1x1 plate and a flap at its front from {@code y0} to {@code y1}, one stud at each height in {@code rows}. */
    private static Shape bracket1(float y0, float y1, List<Float> rows) {
        List<Stud> studs = new java.util.ArrayList<>();
        studs.add(new Stud(0, 8, 0, 0, 1, 0));
        for (float y : rows) {
            studs.add(new Stud(0, y, 14, 0, 0, 1));
        }
        return new Shape(List.of(Solid.box(-10, 0, -10, 10, 8, 10), Solid.box(-10, y0, 10, 10, y1, 14)), studs, null, null);
    }

    /** A bracket: a 1x2 plate, and a flap 4 thick at its front from {@code y0} to {@code y1} with studs at heights {@code rows}. */
    private static Shape bracket(float y0, float y1, List<Float> rows) {
        List<Stud> studs = new java.util.ArrayList<>();
        studs.add(new Stud(-10, 8, 0, 0, 1, 0));
        studs.add(new Stud(10, 8, 0, 0, 1, 0));
        for (float y : rows) {
            studs.add(new Stud(-10, y, 14, 0, 0, 1));
            studs.add(new Stud(10, y, 14, 0, 0, 1));
        }
        return new Shape(List.of(Solid.box(-20, 0, -10, 20, 8, 10), Solid.box(-20, y0, 10, 20, y1, 14)), studs, null, null);
    }
}
