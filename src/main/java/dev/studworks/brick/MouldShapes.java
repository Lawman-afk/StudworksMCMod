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
            Map.entry("bracket_1x2_2x2_down", bracket(-32, 8, List.of(-2f, -22f))));

    private MouldShapes() {}

    public static @Nullable Shape of(String key) {
        return SHAPES.get(key);
    }

    /**
     * A slope brick {@code hw} half-wide, {@code hd} half-deep: the back row of studs on a flat top, then down to a lip
     * 4 high at the front over {@code run} LDU.
     */
    private static Shape slope(float hw, float hd, float run) {
        float top = 24, lip = 4, back = hd - run;               // the slope starts where the studded top ends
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
