package dev.studworks.brick;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dev.studworks.brick.Mould.Body;
import dev.studworks.brick.Mould.Kind;
import dev.studworks.brick.Mould.Top;

/**
 * The catalogue of moulds. The first set (DESIGN §13 step 1): bricks, plates and tiles in their common sizes, by the
 * part numbers LDraw and the builders' databases use. A mould's index in {@link #ALL} is what pieces store, so new
 * moulds are only ever added at the end.
 */
public final class Moulds {
    public static final List<Mould> ALL = List.of(
            // Bricks
            new Mould("3005", "brick_1x1", Kind.BRICK, 1, 1, 3),
            new Mould("3004", "brick_1x2", Kind.BRICK, 2, 1, 3),
            new Mould("3622", "brick_1x3", Kind.BRICK, 3, 1, 3),
            new Mould("3010", "brick_1x4", Kind.BRICK, 4, 1, 3),
            new Mould("3009", "brick_1x6", Kind.BRICK, 6, 1, 3),
            new Mould("3008", "brick_1x8", Kind.BRICK, 8, 1, 3),
            new Mould("3003", "brick_2x2", Kind.BRICK, 2, 2, 3),
            new Mould("3002", "brick_2x3", Kind.BRICK, 3, 2, 3),
            new Mould("3001", "brick_2x4", Kind.BRICK, 4, 2, 3),
            new Mould("2456", "brick_2x6", Kind.BRICK, 6, 2, 3, "44237"),
            new Mould("3007", "brick_2x8", Kind.BRICK, 8, 2, 3),
            // Plates
            new Mould("3024", "plate_1x1", Kind.PLATE, 1, 1, 1),
            new Mould("3023", "plate_1x2", Kind.PLATE, 2, 1, 1),
            new Mould("3623", "plate_1x3", Kind.PLATE, 3, 1, 1),
            new Mould("3710", "plate_1x4", Kind.PLATE, 4, 1, 1),
            new Mould("3666", "plate_1x6", Kind.PLATE, 6, 1, 1),
            new Mould("3460", "plate_1x8", Kind.PLATE, 8, 1, 1),
            new Mould("3022", "plate_2x2", Kind.PLATE, 2, 2, 1),
            new Mould("3021", "plate_2x3", Kind.PLATE, 3, 2, 1),
            new Mould("3020", "plate_2x4", Kind.PLATE, 4, 2, 1),
            new Mould("3795", "plate_2x6", Kind.PLATE, 6, 2, 1),
            new Mould("3034", "plate_2x8", Kind.PLATE, 8, 2, 1),
            new Mould("3031", "plate_4x4", Kind.PLATE, 4, 4, 1),
            new Mould("3032", "plate_4x6", Kind.PLATE, 6, 4, 1),
            new Mould("3035", "plate_4x8", Kind.PLATE, 8, 4, 1),
            new Mould("3958", "plate_6x6", Kind.PLATE, 6, 6, 1),
            new Mould("41539", "plate_8x8", Kind.PLATE, 8, 8, 1),
            new Mould("91405", "plate_16x16", Kind.PLATE, 16, 16, 1),
            // Tiles
            new Mould("3070b", "tile_1x1", Kind.TILE, 1, 1, 1, "3070"),
            new Mould("3069b", "tile_1x2", Kind.TILE, 2, 1, 1, "3069"),
            new Mould("2431", "tile_1x4", Kind.TILE, 4, 1, 1),
            new Mould("3068b", "tile_2x2", Kind.TILE, 2, 2, 1, "3068"),
            new Mould("87079", "tile_2x4", Kind.TILE, 4, 2, 1),
            // Off the grid (DESIGN §13 step 4): jumpers (one stud in the middle, half a stud off the grid) and round pieces
            // (one stud to turn on)
            new Mould("3794b", "jumper_1x2", Kind.PLATE, 2, 1, 1, Top.CENTRE, Body.BOX, "3794a", "3794", "15573"),
            new Mould("87580", "jumper_2x2", Kind.PLATE, 2, 2, 1, Top.CENTRE, Body.BOX),
            new Mould("4073", "round_plate_1x1", Kind.PLATE, 1, 1, 1, Top.GRID, Body.ROUND, "6141", "30057", "85861"),
            new Mould("4032", "round_plate_2x2", Kind.PLATE, 2, 2, 1, Top.GRID, Body.ROUND, "4032a", "4032b"),
            new Mould("3062b", "round_brick_1x1", Kind.BRICK, 1, 1, 3, Top.GRID, Body.ROUND, "3062a", "3062"),
            new Mould("3941", "round_brick_2x2", Kind.BRICK, 2, 2, 3, Top.GRID, Body.ROUND, "6143"),
            new Mould("98138", "round_tile_1x1", Kind.TILE, 1, 1, 1, Top.NONE, Body.ROUND),
            new Mould("14769", "round_tile_2x2", Kind.TILE, 2, 2, 1, Top.NONE, Body.ROUND),
            // Studs on the side, for building sideways (DESIGN §7)
            new Mould("87087", "brick_1x1_side_stud", Kind.BRICK, 1, 1, 3, Top.GRID, Body.BOX, 1),
            new Mould("4070", "headlight_brick", Kind.BRICK, 1, 1, 3, Top.GRID, Body.HEADLIGHT, 1),
            new Mould("11211", "brick_1x2_side_studs", Kind.BRICK, 2, 1, 3, Top.GRID, Body.BOX, 2),
            new Mould("30414", "brick_1x4_side_studs", Kind.BRICK, 4, 1, 3, Top.GRID, Body.BOX, 4),
            // Slopes and brackets (their shapes: MouldShapes)
            new Mould("3039", "slope_45_2x2", Kind.BRICK, 2, 2, 3),
            new Mould("3040b", "slope_45_2x1", Kind.BRICK, 1, 2, 3, "3040a", "3040"),
            new Mould("3298", "slope_33_3x2", Kind.BRICK, 2, 3, 3),
            new Mould("3660", "slope_inv_45_2x2", Kind.BRICK, 2, 2, 3, "3660a"),
            new Mould("3665", "slope_inv_45_2x1", Kind.BRICK, 1, 2, 3, "3665a"),
            new Mould("54200", "cheese_slope", Kind.TILE, 1, 1, 2, "50746"),
            new Mould("99781", "bracket_1x2_1x2_down", Kind.PLATE, 2, 1, 1),
            new Mould("99780", "bracket_1x2_1x2_up", Kind.PLATE, 2, 1, 1),
            new Mould("44728", "bracket_1x2_2x2_down", Kind.PLATE, 2, 1, 1),
            // The next batch, by how many sets use them (Rebrickable, sets since 2000; DESIGN "Catalogue")
            new Mould("3832", "plate_2x10", Kind.PLATE, 10, 2, 1),
            new Mould("4477", "plate_1x10", Kind.PLATE, 10, 1, 1),
            new Mould("2445", "plate_2x12", Kind.PLATE, 12, 2, 1),
            new Mould("4282", "plate_2x16", Kind.PLATE, 16, 2, 1),
            new Mould("60479", "plate_1x12", Kind.PLATE, 12, 1, 1),
            new Mould("78329", "plate_1x5", Kind.PLATE, 5, 1, 1),
            new Mould("11212", "plate_3x3", Kind.PLATE, 3, 3, 1),
            new Mould("3036", "plate_6x8", Kind.PLATE, 8, 6, 1),
            new Mould("3030", "plate_4x10", Kind.PLATE, 10, 4, 1),
            new Mould("3029", "plate_4x12", Kind.PLATE, 12, 4, 1),
            new Mould("3033", "plate_6x10", Kind.PLATE, 10, 6, 1),
            new Mould("6111", "brick_1x10", Kind.BRICK, 10, 1, 3),
            new Mould("6112", "brick_1x12", Kind.BRICK, 12, 1, 3),
            new Mould("14716", "brick_1x1x3", Kind.BRICK, 1, 1, 9),
            new Mould("3245c", "brick_1x2x2", Kind.BRICK, 2, 1, 6, "3245b", "3245a"),
            new Mould("63864", "tile_1x3", Kind.TILE, 3, 1, 1),
            new Mould("6636", "tile_1x6", Kind.TILE, 6, 1, 1),
            new Mould("4162", "tile_1x8", Kind.TILE, 8, 1, 1),
            new Mould("26603", "tile_2x3", Kind.TILE, 3, 2, 1),
            new Mould("69729", "tile_2x6", Kind.TILE, 6, 2, 1),
            new Mould("2412b", "grille_tile_1x2", Kind.TILE, 2, 1, 1, "2412a"),
            new Mould("3038", "slope_45_2x3", Kind.BRICK, 3, 2, 3),
            new Mould("3037", "slope_45_2x4", Kind.BRICK, 4, 2, 3),
            new Mould("4286", "slope_33_3x1", Kind.BRICK, 1, 3, 3),
            new Mould("60481", "slope_65_2x1x2", Kind.BRICK, 1, 2, 6, "60481a"),
            new Mould("3678b", "slope_65_2x2x2", Kind.BRICK, 2, 2, 6, "3678a", "3678"),
            new Mould("4460b", "slope_75_2x1x3", Kind.BRICK, 1, 2, 9, "4460a", "4460"),
            new Mould("3747b", "slope_inv_33_3x2", Kind.BRICK, 2, 3, 3, "3747a", "3747"),
            new Mould("85984", "slope_30_1x2", Kind.TILE, 2, 1, 2),
            new Mould("2420", "plate_2x2_corner", Kind.PLATE, 2, 2, 1),
            new Mould("2357", "brick_2x2_corner", Kind.BRICK, 2, 2, 3),
            new Mould("14719", "tile_2x2_corner", Kind.TILE, 2, 2, 1),
            new Mould("33909", "plate_2x2_two_studs", Kind.PLATE, 2, 2, 1),
            new Mould("41740", "plate_1x4_two_studs", Kind.PLATE, 4, 1, 1),
            new Mould("34103", "jumper_1x3", Kind.PLATE, 3, 1, 1),
            new Mould("18674", "round_jumper_2x2", Kind.PLATE, 2, 2, 1, Top.CENTRE, Body.ROUND),
            new Mould("99207", "bracket_1x2_2x2_up", Kind.PLATE, 2, 1, 1),
            new Mould("36841", "bracket_1x1_1x1_down", Kind.PLATE, 1, 1, 1),
            new Mould("36840", "bracket_1x1_1x1_up", Kind.PLATE, 1, 1, 1),
            new Mould("73825", "bracket_1x1_2x1_up", Kind.PLATE, 1, 1, 1),
            new Mould("47905", "brick_1x1_studs_2_sides", Kind.BRICK, 1, 1, 3),
            new Mould("4733", "brick_1x1_studs_4_sides", Kind.BRICK, 1, 1, 3),
            new Mould("52107", "brick_1x2_studs_2_sides", Kind.BRICK, 2, 1, 3),
            new Mould("32952", "brick_1x1x5_side_studs", Kind.BRICK, 1, 1, 5),
            new Mould("22885", "brick_1x2x5_side_studs", Kind.BRICK, 2, 1, 5));

    private static final Map<String, Integer> BY_PART = new HashMap<>();

    static {
        for (int i = 0; i < ALL.size(); i++) {
            Mould m = ALL.get(i);
            BY_PART.put(m.part(), i);
            for (String alias : m.aliases()) {
                BY_PART.put(alias, i);
            }
        }
    }

    private Moulds() {}

    public static Mould get(int index) {
        return ALL.get(index);
    }

    /** The mould for a part number, or -1. */
    public static int byPart(String part) {
        return BY_PART.getOrDefault(part, -1);
    }

    public static boolean valid(int index) {
        return index >= 0 && index < ALL.size();
    }
}
