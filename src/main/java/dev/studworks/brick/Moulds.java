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
            new Mould("22885", "brick_1x2x5_side_studs", Kind.BRICK, 2, 1, 5),
            // Curved slopes, wedge plates, round shapes, cones, and more of the plain kinds (after the user's word)
            new Mould("11477", "curved_2x1", Kind.TILE, 1, 2, 2),
            new Mould("15068", "curved_2x2", Kind.TILE, 2, 2, 2),
            new Mould("50950", "curved_3x1", Kind.TILE, 1, 3, 3),
            new Mould("61678", "curved_4x1", Kind.TILE, 1, 4, 3, "11153"),
            new Mould("93273", "curved_4x1_double", Kind.TILE, 1, 4, 2),
            new Mould("37352", "curved_top_1x2", Kind.TILE, 2, 1, 3),
            new Mould("60477", "slope_18_4x1", Kind.BRICK, 1, 4, 3),
            new Mould("30363", "slope_18_4x2", Kind.BRICK, 2, 4, 3),
            new Mould("3297", "slope_33_3x4", Kind.BRICK, 4, 3, 3),
            new Mould("98560", "slope_75_2x2x3", Kind.BRICK, 2, 2, 9),
            new Mould("5404", "slope_18_2x1", Kind.TILE, 1, 2, 2),
            new Mould("43722", "wedge_3x2_right", Kind.PLATE, 2, 3, 1, "43722a"),
            new Mould("43723", "wedge_3x2_left", Kind.PLATE, 2, 3, 1, "43723a"),
            new Mould("41769", "wedge_4x2_right", Kind.PLATE, 2, 4, 1, "41769a"),
            new Mould("41770", "wedge_4x2_left", Kind.PLATE, 2, 4, 1, "41770a"),
            new Mould("51739", "wedge_2x4", Kind.PLATE, 4, 2, 1),
            new Mould("24307", "wedge_2x2_right", Kind.PLATE, 2, 2, 1),
            new Mould("24299", "wedge_2x2_left", Kind.PLATE, 2, 2, 1),
            new Mould("26601", "plate_2x2_cut_corner", Kind.PLATE, 2, 2, 1),
            new Mould("2450", "plate_3x3_cut_corner", Kind.PLATE, 3, 3, 1),
            new Mould("2419", "plate_3x6_cut_corners", Kind.PLATE, 6, 3, 1),
            new Mould("25269", "tile_round_1x1_quarter", Kind.TILE, 1, 1, 1),
            new Mould("24246", "tile_round_1x1_half", Kind.TILE, 1, 1, 1),
            new Mould("1748", "tile_round_1x2_half", Kind.TILE, 2, 1, 1),
            new Mould("30357", "plate_round_corner_3x3", Kind.PLATE, 3, 3, 1),
            new Mould("30565", "plate_round_corner_4x4", Kind.PLATE, 4, 4, 1),
            new Mould("22888", "plate_round_half_4x8", Kind.PLATE, 8, 4, 1),
            new Mould("60474", "plate_round_4x4", Kind.PLATE, 4, 4, 1),
            new Mould("11213", "plate_round_6x6", Kind.PLATE, 6, 6, 1),
            new Mould("87081", "brick_round_4x4", Kind.BRICK, 4, 4, 3),
            new Mould("67095", "tile_round_3x3", Kind.TILE, 3, 3, 1),
            new Mould("4589", "cone_1x1", Kind.BRICK, 1, 1, 3, "59900", "4589b"),
            new Mould("3942c", "cone_2x2x2", Kind.BRICK, 2, 2, 6, "3942a", "3942b", "3942"),
            new Mould("6233", "cone_3x3x2", Kind.BRICK, 3, 3, 6),
            new Mould("79389", "bracket_1x1_2x1_down", Kind.PLATE, 1, 1, 1),
            new Mould("2436", "bracket_1x2_1x4", Kind.PLATE, 4, 1, 1, "2436a", "2436b", "10201", "28802"),
            new Mould("93274", "bracket_1x2_2x4", Kind.PLATE, 2, 1, 1),
            new Mould("3956", "bracket_2x2_2x2_up", Kind.PLATE, 2, 2, 1),
            new Mould("91988", "plate_2x14", Kind.PLATE, 14, 2, 1),
            new Mould("3028", "plate_6x12", Kind.PLATE, 12, 6, 1),
            new Mould("3456", "plate_6x14", Kind.PLATE, 14, 6, 1),
            new Mould("3027", "plate_6x16", Kind.PLATE, 16, 6, 1),
            new Mould("92438", "plate_8x16", Kind.PLATE, 16, 8, 1),
            new Mould("2465", "brick_1x16", Kind.BRICK, 16, 1, 3),
            new Mould("3006", "brick_2x10", Kind.BRICK, 10, 2, 3),
            new Mould("2453b", "brick_1x1x5", Kind.BRICK, 1, 1, 15, "2453a", "2453"),
            new Mould("2454b", "brick_1x2x5", Kind.BRICK, 2, 1, 15, "2454a", "2454", "46212"),
            new Mould("30145", "brick_2x2x3", Kind.BRICK, 2, 2, 9),
            new Mould("22886", "brick_1x2x3", Kind.BRICK, 2, 1, 9),
            // Technic (2026-12-20): bricks with pin holes, studless beams, pins, axles, joiners (shapes in MouldShapes)
            new Mould("6541", "technic_1x1", Kind.BRICK, 1, 1, 3),
            new Mould("3700", "technic_1x2", Kind.BRICK, 2, 1, 3),
            new Mould("32000", "technic_1x2_two_holes", Kind.BRICK, 2, 1, 3),
            new Mould("3701", "technic_1x4", Kind.BRICK, 4, 1, 3),
            new Mould("3894", "technic_1x6", Kind.BRICK, 6, 1, 3),
            new Mould("3702", "technic_1x8", Kind.BRICK, 8, 1, 3),
            new Mould("2730", "technic_1x10", Kind.BRICK, 10, 1, 3),
            new Mould("3895", "technic_1x12", Kind.BRICK, 12, 1, 3),
            new Mould("3703", "technic_1x16", Kind.BRICK, 16, 1, 3),
            new Mould("18654", "beam_1", Kind.TILE, 1, 1, 3),
            new Mould("32523", "beam_3", Kind.TILE, 1, 3, 3),
            new Mould("32316", "beam_5", Kind.TILE, 1, 5, 3),
            new Mould("32524", "beam_7", Kind.TILE, 1, 7, 3),
            new Mould("40490", "beam_9", Kind.TILE, 1, 9, 3),
            new Mould("32525", "beam_11", Kind.TILE, 1, 11, 3),
            new Mould("41239", "beam_13", Kind.TILE, 1, 13, 3),
            new Mould("32278", "beam_15", Kind.TILE, 1, 15, 3),
            new Mould("2780", "pin", Kind.TILE, 2, 1, 1, "3673", "61332", "4459"),
            new Mould("6558", "pin_long", Kind.TILE, 3, 1, 1, "32556"),
            new Mould("43093", "axle_pin", Kind.TILE, 2, 1, 1, "3749"),
            new Mould("3704", "axle_2", Kind.TILE, 2, 1, 1, "32062"),
            new Mould("4519", "axle_3", Kind.TILE, 3, 1, 1),
            new Mould("3705", "axle_4", Kind.TILE, 4, 1, 1),
            new Mould("32073", "axle_5", Kind.TILE, 5, 1, 1),
            new Mould("3706", "axle_6", Kind.TILE, 6, 1, 1),
            new Mould("44294", "axle_7", Kind.TILE, 7, 1, 1),
            new Mould("3707", "axle_8", Kind.TILE, 8, 1, 1),
            new Mould("3737", "axle_10", Kind.TILE, 10, 1, 1),
            new Mould("3708", "axle_12", Kind.TILE, 12, 1, 1),
            new Mould("3713", "bush", Kind.TILE, 1, 1, 1),
            new Mould("59443", "axle_joiner", Kind.TILE, 2, 1, 1, "6538c", "6538b", "6538"),
            new Mould("62462", "pin_joiner", Kind.TILE, 2, 1, 1),
            // Bars and clips (2026-12-20): bars, plates with clips, plates with handles (shapes in MouldShapes)
            new Mould("87994", "bar_3", Kind.TILE, 1, 1, 1),
            new Mould("30374", "bar_4", Kind.TILE, 1, 1, 1),
            new Mould("63965", "bar_6_stop", Kind.TILE, 1, 1, 1),
            new Mould("61252", "plate_1x1_clip", Kind.PLATE, 1, 1, 1),
            new Mould("60470b", "plate_1x2_two_clips", Kind.PLATE, 2, 1, 1, "60470a", "60470"),
            new Mould("11476", "plate_1x2_clip_side", Kind.PLATE, 2, 1, 1),
            new Mould("60897", "plate_1x1_clip_vertical", Kind.PLATE, 1, 1, 1),
            new Mould("63868", "plate_1x2_clip_end", Kind.PLATE, 1, 2, 1),
            new Mould("44861", "plate_1x2_top_clip", Kind.PLATE, 1, 2, 1, "92280"),
            new Mould("15712", "tile_1x1_clip", Kind.TILE, 1, 1, 1),
            new Mould("4081b", "plate_1x1_clip_ring", Kind.PLATE, 1, 1, 1, "4081a", "4081"),
            new Mould("48336", "plate_1x2_handle", Kind.PLATE, 2, 1, 1),
            new Mould("2540", "plate_1x2_handle_free", Kind.PLATE, 2, 1, 1),
            new Mould("26047", "plate_1x1_round_handle", Kind.PLATE, 1, 1, 1),
            new Mould("60478", "plate_1x2_handle_end", Kind.PLATE, 1, 2, 1),
            new Mould("32828", "round_plate_1x1_bar", Kind.PLATE, 1, 1, 1),
            new Mould("88072", "plate_1x2_bar_up", Kind.PLATE, 2, 1, 1),
            // Hollow-stud pieces (2026-12-20)
            new Mould("35480", "plate_1x2_rounded", Kind.PLATE, 2, 1, 1),
            new Mould("86996", "plate_1x1x2", Kind.PLATE, 1, 1, 2),
            new Mould("60475b", "brick_1x1_clip_vertical", Kind.BRICK, 1, 1, 3, "60475a", "60475"),
            new Mould("20482", "tile_round_1x1_bar", Kind.TILE, 1, 1, 1),
            // Hinges and turntables (2026-12-21; shapes in MouldShapes)
            new Mould("44301b", "hinge_plate_finger_end", Kind.PLATE, 1, 2, 1, "44301a", "44301"),
            new Mould("44302a", "hinge_plate_fingers_end", Kind.PLATE, 1, 2, 1, "44302b", "44302", "54657"),
            new Mould("44567a", "hinge_plate_finger_side", Kind.PLATE, 2, 1, 1, "44567b", "44567"),
            new Mould("60471", "hinge_plate_fingers_side", Kind.PLATE, 2, 1, 1, "50340"),
            new Mould("30383", "hinge_plate_finger_top", Kind.PLATE, 1, 2, 1),
            new Mould("3937", "hinge_brick_base", Kind.BRICK, 2, 1, 3),
            new Mould("3938", "hinge_brick_top", Kind.PLATE, 2, 1, 1),
            new Mould("6134", "hinge_brick_top_2x2", Kind.PLATE, 2, 2, 1),
            new Mould("3680", "turntable_base", Kind.PLATE, 2, 2, 1),
            new Mould("3679", "turntable_top", Kind.PLATE, 2, 2, 1),
            // Next most used (2026-12-21)
            new Mould("2654a", "plate_round_2x2_boat", Kind.PLATE, 2, 2, 1, "2654", "2654b", "2654c"),
            new Mould("4274", "pin_half", Kind.TILE, 1, 1, 1),
            new Mould("4740", "dish_2x2_inverted", Kind.PLATE, 2, 2, 1),
            new Mould("32028", "plate_1x2_door_rail", Kind.PLATE, 2, 1, 1),
            new Mould("32123b", "bush_half", Kind.TILE, 1, 1, 1, "32123a", "32123", "4265c"),
            new Mould("30136", "brick_1x2_log", Kind.BRICK, 2, 1, 3),
            new Mould("2432", "tile_1x2_handle", Kind.TILE, 2, 1, 4),
            new Mould("32064a", "technic_1x2_axle_hole", Kind.BRICK, 2, 1, 3, "32064b", "32064"),
            new Mould("24866", "plate_round_1x1_flower", Kind.PLATE, 1, 1, 1),
            new Mould("61409", "slope_18_2x1_grille", Kind.TILE, 1, 2, 2),
            new Mould("15672", "slope_plate_45_2x1", Kind.PLATE, 1, 2, 1),
            new Mould("4865b", "panel_1x2x1", Kind.TILE, 2, 1, 3, "4865a", "4865"),
            new Mould("2877", "brick_1x2_grille", Kind.BRICK, 2, 1, 3),
            new Mould("15535", "tile_round_2x2_hole", Kind.TILE, 2, 2, 1),
            new Mould("99563", "tile_1x2_ingot", Kind.TILE, 2, 1, 1),
            new Mould("3176", "plate_3x2_round_end", Kind.PLATE, 2, 3, 1),
            new Mould("6587", "axle_3_stud", Kind.TILE, 3, 1, 1),
            new Mould("87083", "axle_4_stop", Kind.TILE, 4, 1, 1),
            new Mould("27925", "tile_2x2_round_corner", Kind.TILE, 2, 2, 1),
            new Mould("88646", "plate_3x4_centre_studs", Kind.PLATE, 4, 3, 1),
            new Mould("28192", "slope_45_2x1_cutout", Kind.BRICK, 1, 2, 3),
            new Mould("11458", "plate_1x2_pin_hole_top", Kind.PLATE, 2, 1, 1),
            new Mould("3659", "arch_1x4", Kind.BRICK, 1, 4, 3),
            new Mould("49668", "plate_1x1_tooth", Kind.PLATE, 1, 1, 1),
            new Mould("41677", "beam_2_thin", Kind.TILE, 1, 2, 1),
            // Decorative (2026-12-21), drawn from their LDraw geometry
            new Mould("32607", "plant_leaves_1x1", Kind.PLATE, 1, 1, 1),
            new Mould("33291", "flower_4_petals", Kind.PLATE, 1, 1, 1),
            new Mould("2423", "leaves_4x3", Kind.PLATE, 1, 1, 1),
            new Mould("2417", "leaves_6x5", Kind.PLATE, 1, 1, 1),
            new Mould("30176", "bamboo_leaves", Kind.BRICK, 1, 1, 3),
            new Mould("4495b", "flag_4x1_wavy", Kind.BRICK, 1, 1, 3, "4495a", "4495"),
            new Mould("30153", "gem_1x1", Kind.TILE, 1, 1, 2),
            new Mould("30385", "crystal", Kind.TILE, 1, 1, 5),
            new Mould("33320", "frog", Kind.TILE, 1, 1, 3),
            new Mould("33051", "apple", Kind.TILE, 1, 1, 5),
            new Mould("95343", "bucket", Kind.TILE, 1, 1, 3),
            new Mould("2489", "barrel_2x2x2", Kind.TILE, 2, 2, 5),
            new Mould("3829c01", "steering_stand", Kind.TILE, 2, 1, 1, "3829c01a"),
            new Mould("3957b", "antenna_1x4", Kind.TILE, 1, 1, 12, "3957a", "3957"),
            new Mould("53451", "claw_small", Kind.TILE, 1, 1, 1),
            new Mould("87747", "claw_medium", Kind.TILE, 1, 1, 6),
            new Mould("6126b", "flame", Kind.TILE, 1, 1, 1),
            new Mould("37775", "flame_small_pin", Kind.TILE, 1, 1, 4),
            new Mould("33183", "carrot_top", Kind.TILE, 1, 1, 5),
            new Mould("33172", "carrot", Kind.TILE, 1, 1, 6),
            new Mould("22667", "cherries", Kind.TILE, 1, 1, 1),
            new Mould("37695", "stem_3_leaves", Kind.TILE, 1, 1, 4),
            new Mould("24855", "flower_stem", Kind.TILE, 1, 1, 6),
            new Mould("93160", "dog_bone", Kind.TILE, 1, 1, 5),
            new Mould("89522", "unicorn_horn", Kind.TILE, 1, 1, 1),
            new Mould("33085", "banana", Kind.TILE, 1, 1, 2),
            new Mould("64648", "fish", Kind.TILE, 1, 1, 3),
            new Mould("11055", "flag_2x2", Kind.TILE, 1, 1, 5),
            new Mould("44676", "flag_2x2_trapezoid", Kind.TILE, 1, 1, 5, "44676a"),
            // Next most used (2026-12-22), drawn from their LDraw geometry, joints read from it
            new Mould("6091", "brick_1x2_curved_top", Kind.BRICK, 1, 2, 4),
            new Mould("32013", "technic_angle_1", Kind.TILE, 1, 1, 2),
            new Mould("24201", "slope_curved_inv_2x1", Kind.BRICK, 1, 2, 2),
            new Mould("99206", "plate_2x2_raised_side_studs", Kind.PLATE, 2, 2, 2),
            new Mould("29120", "wedge_curved_2x1_left", Kind.BRICK, 1, 2, 1),
            new Mould("29119", "wedge_curved_2x1_right", Kind.BRICK, 1, 2, 1),
            new Mould("47457", "slope_curved_2x2_two_studs", Kind.BRICK, 2, 2, 2),
            new Mould("11090", "bar_holder_clip", Kind.TILE, 1, 1, 4),
            new Mould("32803", "slope_curved_inv_2x2", Kind.BRICK, 2, 2, 2),
            new Mould("6536", "technic_cross_block", Kind.TILE, 1, 2, 4),
            new Mould("49307", "brick_1x1_curved_top", Kind.BRICK, 1, 1, 2),
            new Mould("32034", "technic_angle_2", Kind.TILE, 1, 1, 2),
            new Mould("18980", "plate_2x6_round_corners", Kind.PLATE, 6, 2, 1),
            new Mould("3065", "brick_1x2_no_tube", Kind.BRICK, 2, 1, 3),
            new Mould("3709b", "technic_plate_2x4", Kind.PLATE, 4, 2, 1, "3709"),
            new Mould("98283", "brick_1x2_masonry", Kind.BRICK, 2, 1, 3),
            new Mould("4871", "slope_inv_4x2_double_open", Kind.BRICK, 2, 4, 3),
            new Mould("32140", "beam_l_2x4", Kind.TILE, 1, 4, 2),
            new Mould("6632", "beam_3_thin", Kind.TILE, 1, 3, 1),
            new Mould("87552", "panel_1x2x2", Kind.TILE, 2, 1, 6),
            new Mould("6231", "panel_1x1_corner", Kind.TILE, 1, 1, 3),
            new Mould("92593", "plate_1x4_two_studs_tubes", Kind.PLATE, 4, 1, 1),
            new Mould("18677", "plate_1x2_pin_hole_under", Kind.PLATE, 2, 1, 2),
            new Mould("2817", "plate_2x2_pin_holes", Kind.PLATE, 2, 2, 2),
            new Mould("26604", "brick_1x1_two_side_studs", Kind.BRICK, 1, 1, 3),
            new Mould("35787", "tile_2x2_triangle", Kind.TILE, 2, 2, 1),
            new Mould("27263", "tile_2x2_corner_cut", Kind.TILE, 2, 2, 1),
            new Mould("22385", "tile_3x2_pentagon", Kind.TILE, 2, 3, 1));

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
    /** The index of the mould with this key (its item's name), or -1. */
    public static int byKey(String key) {
        for (int i = 0; i < ALL.size(); i++) {
            if (ALL.get(i).key().equals(key)) {
                return i;
            }
        }
        return -1;
    }

    public static int byPart(String part) {
        return BY_PART.getOrDefault(part, -1);
    }

    public static boolean valid(int index) {
        return index >= 0 && index < ALL.size();
    }
}
