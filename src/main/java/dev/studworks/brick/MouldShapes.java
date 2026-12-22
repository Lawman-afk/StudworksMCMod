package dev.studworks.brick;

import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import dev.studworks.brick.Mould.Grip;
import dev.studworks.brick.Mould.GripKind;
import dev.studworks.brick.Mould.Joint;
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
    public record Shape(@Nullable List<Solid> solids, @Nullable List<Stud> studs, @Nullable List<float[]> holes, float @Nullable [] ldrawOrigin,
                        @Nullable List<Joint> pinHoles, @Nullable List<Joint> shafts, boolean ldrawAlongZ, @Nullable List<Grip> grips,
                        @Nullable List<Mould.Pivot> pivots) {
        public Shape(@Nullable List<Solid> solids, @Nullable List<Stud> studs, @Nullable List<float[]> holes, float @Nullable [] ldrawOrigin,
                     @Nullable List<Joint> pinHoles, @Nullable List<Joint> shafts, boolean ldrawAlongZ, @Nullable List<Grip> grips) {
            this(solids, studs, holes, ldrawOrigin, pinHoles, shafts, ldrawAlongZ, grips, null);
        }

        public Shape(@Nullable List<Solid> solids, @Nullable List<Stud> studs, @Nullable List<float[]> holes, float @Nullable [] ldrawOrigin) {
            this(solids, studs, holes, ldrawOrigin, null, null, false, null, null);
        }

        public Shape(@Nullable List<Solid> solids, @Nullable List<Stud> studs, @Nullable List<float[]> holes, float @Nullable [] ldrawOrigin,
                     @Nullable List<Joint> pinHoles, @Nullable List<Joint> shafts, boolean ldrawAlongZ) {
            this(solids, studs, holes, ldrawOrigin, pinHoles, shafts, ldrawAlongZ, null, null);
        }
    }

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
                    new float[] {-10, 10, 10, 0, 0, 1}, new float[] {10, 10, 10, 0, 0, 1}), 2)),
            // Curved slopes (profiles sampled from their LDraw cylinders; low end at the front)
            Map.entry("curved_2x1", curve(10, 0, new float[] {20, 4, 14.4f, 7.5f, 8.3f, 10.5f, 1.6f, 12.9f, -5.4f, 14.6f, -12.6f, 15.7f, -20, 16}, 20, -20, 0, 8)),
            Map.entry("curved_2x2", curve(20, 0, new float[] {20, 4, 14.4f, 7.5f, 8.3f, 10.5f, 1.6f, 12.9f, -5.4f, 14.6f, -12.6f, 15.7f, -20, 16}, 20, -20, 0, 8)),
            Map.entry("curved_3x1", curve(10, 24, new float[] {30, 4, 21.7f, 9.9f, 12.4f, 14.9f, 2.5f, 18.8f, -8, 21.7f, -18.9f, 23.4f, -30, 24}, 30, -30, -10, 8)),
            Map.entry("curved_4x1", curve(10, 24, new float[] {40, 4, 21.2f, 12.6f, 1.4f, 18.9f, -19.1f, 22.7f, -40, 24}, 40, -20, 0, 8, -40, -20, 16)),
            Map.entry("curved_4x1_double", curve(10, 0, new float[] {40, 4, 28.3f, 10.5f, 14.6f, 14.6f, 0, 16, -14.6f, 14.6f, -28.3f, 10.5f, -40, 4}, 40, -20, 20, 8)),
            Map.entry("curved_top_1x2", curve(20, 24, new float[] {10, 4, 8.5f, 11.7f, 4.1f, 18.1f, -2.3f, 22.5f, -10, 24}, 10)),
            // 18 degree slopes (and the 33 3x4, 75 2x2x3) on the usual slope pattern
            Map.entry("slope_18_4x1", slope(10, 40, 60)),
            Map.entry("slope_18_4x2", slope(20, 40, 60)),
            Map.entry("slope_33_3x4", slope(40, 30, 40)),
            Map.entry("slope_75_2x2x3", slope(20, 20, 20, 72, 0)),
            Map.entry("slope_18_2x1", new Shape(List.of(new Solid(-10, 10, new float[] {-20, 0, 20, 0, 20, 4, -11, 13.3f, -20, 16})), List.of(),
                    null, new float[] {0, 0, 0})),
            // Wedge plates: outlines seen from above (LDraw x, z), studs and holes where the grid fits inside
            Map.entry("wedge_3x2_right", wedge(2, 3, new float[] {-20, 30, 0, -30, 20, -30, 20, 30}, 0, 0, new float[] {10, -20, 10, 0, 10, 20})),
            Map.entry("wedge_3x2_left", wedge(2, 3, new float[] {20, 30, -20, 30, -20, -30, 0, -30}, 0, 0, new float[] {-10, -20, -10, 0, -10, 20})),
            Map.entry("wedge_4x2_right", wedge(2, 4, new float[] {20, 40, 20, -40, 0, -40, -20, 40}, 0, 0, new float[] {10, -30, 10, -10, 10, 10, 10, 30})),
            Map.entry("wedge_4x2_left", wedge(2, 4, new float[] {-20, 40, -20, -40, 0, -40, 20, 40}, 0, 0, new float[] {-10, -30, -10, -10, -10, 10, -10, 30})),
            Map.entry("wedge_2x4", wedge(4, 2, new float[] {38.5f, 20, -38.5f, 20, -38.5f, 17, -20, -20, 20, -20, 38.5f, 17}, 0, 0, new float[] {-10, -10, 10, -10, -10, 10, 10, 10})),
            Map.entry("wedge_2x2_right", wedge(2, 2, new float[] {0, -20, 20, -20, 20, 20, -18.5f, 20, -18.5f, 17}, 0, 0, new float[] {10, -10, 10, 10})),
            Map.entry("wedge_2x2_left", wedge(2, 2, new float[] {0, -20, -20, -20, -20, 20, 18.5f, 20, 18.5f, 17}, 0, 0, new float[] {-10, -10, -10, 10})),
            Map.entry("plate_2x2_cut_corner", wedge(2, 2, new float[] {-20, -20, 0, -20, 20, 0, 20, 20, -20, 20}, 0, 0, new float[] {10, 10, -10, 10, -10, -10})),
            Map.entry("plate_3x3_cut_corner", wedge(3, 3, new float[] {-30, -30, -10, -30, 30, 10, 30, 30, -30, 30}, 0, 0, new float[] {20, 20, -20, -20, -20, 0, 0, 0, -20, 20, 0, 20})),
            Map.entry("plate_3x6_cut_corners", wedge(6, 3, new float[] {-60, 10, -20, -30, 20, -30, 60, 10, 60, 30, -60, 30}, 0, 0, new float[] {50, 20, -50, 20, -10, -20, 10, -20, 10, 0, 30, 0, 10, 20, 30, 20, -10, 0, -30, 0, -10, 20, -30, 20})),
            // Round shapes seen from above: quarter and half tiles, round corner plates, half round plates
            Map.entry("tile_round_1x1_quarter", wedge(1, 1, join(new float[] {-10, 10}, arc(-10, 10, 20, 0, -90, 8)), 0, 0, false)),
            Map.entry("tile_round_1x1_half", wedge(1, 1, join(new float[] {-10, 10, 10, 10}, arc(0, 0, 9.5f, 0, -180, 10)), 0, 0, false)),
            Map.entry("tile_round_1x2_half", wedge(2, 1, arc(0, 10, 20, 0, -180, 14), 0, 0, false)),
            Map.entry("plate_round_corner_3x3", wedge(3, 3, join(new float[] {-10, -10, 50, -10, 50, 10}, arc(10, 10, 40, 0, 90, 10), new float[] {10, 50, -10, 50}), 20, 20)),
            Map.entry("plate_round_corner_4x4", wedge(4, 4, join(new float[] {-40, 40}, arc(-40, 40, 80, -90, 0, 14)), 0, 0)),
            Map.entry("plate_round_half_4x8", wedge(8, 4, arc(0, 40, 80, 0, -180, 18), 0, 0)),
            // Round plates, bricks and tiles bigger than 2x2, and cones
            Map.entry("plate_round_4x4", round(40, 8, true)),
            Map.entry("plate_round_6x6", round(60, 8, true)),
            Map.entry("brick_round_4x4", round(40, 24, true)),
            Map.entry("tile_round_3x3", round(30, 8, false)),
            Map.entry("cone_1x1", new Shape(List.of(Solid.cone(0, 24, 10, 6)), List.of(new Stud(0, 24, 0, 0, 1, 0)), List.of(new float[] {0, 0}), null)),
            Map.entry("cone_2x2x2", new Shape(List.of(Solid.cone(0, 4, 20, 20), Solid.cone(4, 36, 16, 8), Solid.cone(36, 48, 8, 8)),
                    List.of(new Stud(0, 48, 0, 0, 1, 0)), null, null)),
            Map.entry("cone_3x3x2", new Shape(List.of(Solid.cone(0, 8, 30, 30), Solid.cone(8, 48, 30, 20)),
                    List.of(new Stud(-10, 48, -10, 0, 1, 0), new Stud(10, 48, -10, 0, 1, 0), new Stud(-10, 48, 10, 0, 1, 0), new Stud(10, 48, 10, 0, 1, 0)), null, null)),
            // More brackets
            Map.entry("bracket_1x1_2x1_down", bracket1(-32, 8, List.of(-2f, -22f))),
            Map.entry("bracket_1x2_1x4", wideBracket(40, 2, -12, 8, List.of(-2f), 40)),
            Map.entry("bracket_1x2_2x4", wideBracket(20, 2, -28, 8, List.of(-2f, -22f), 40)),
            Map.entry("bracket_2x2_2x2_up", new Shape(List.of(Solid.box(-20, 0, -20, 20, 8, 20), Solid.box(-20, 0, 20, 20, 48, 28)),
                    List.of(new Stud(-10, 8, -10, 0, 1, 0), new Stud(10, 8, -10, 0, 1, 0), new Stud(-10, 8, 10, 0, 1, 0), new Stud(10, 8, 10, 0, 1, 0),
                            new Stud(-10, 18, 28, 0, 0, 1), new Stud(10, 18, 28, 0, 0, 1), new Stud(-10, 38, 28, 0, 0, 1), new Stud(10, 38, 28, 0, 0, 1)),
                    null, null)),
            // Technic (LDraw files read 2026-12-20): bricks with pin holes through their sides (holes 14 up, between the
            // studs; the 1x2 with two holes under its studs), studless beams lying flat (holes upright), pins and axles
            // (segments 20 long along x, from the middle), and the joiners and bush (holes along x).
            Map.entry("technic_1x1", technic(1, 0)),
            Map.entry("technic_1x2", technic(2, 0)),
            Map.entry("technic_1x2_two_holes", technic(2, -10, 10)),
            Map.entry("technic_1x4", technic(4, -20, 0, 20)),
            Map.entry("technic_1x6", technic(6, -40, -20, 0, 20, 40)),
            Map.entry("technic_1x8", technic(8, -60, -40, -20, 0, 20, 40, 60)),
            Map.entry("technic_1x10", technic(10, -80, -60, -40, -20, 0, 20, 40, 60, 80)),
            Map.entry("technic_1x12", technic(12, -100, -80, -60, -40, -20, 0, 20, 40, 60, 80, 100)),
            Map.entry("technic_1x16", technic(16, -140, -120, -100, -80, -60, -40, -20, 0, 20, 40, 60, 80, 100, 120, 140)),
            Map.entry("beam_1", beam(1)),
            Map.entry("beam_3", beam(3)),
            Map.entry("beam_5", beam(5)),
            Map.entry("beam_7", beam(7)),
            Map.entry("beam_9", beam(9)),
            Map.entry("beam_11", beam(11)),
            Map.entry("beam_13", beam(13)),
            Map.entry("beam_15", beam(15)),
            Map.entry("pin", shaft("PP")),
            Map.entry("pin_long", shaft("PPP")),
            Map.entry("axle_pin", shaft("AP")),
            Map.entry("axle_2", shaft("AA")),
            Map.entry("axle_3", shaft("AAA")),
            Map.entry("axle_4", shaft("AAAA")),
            Map.entry("axle_5", shaft("AAAAA")),
            Map.entry("axle_6", shaft("AAAAAA")),
            Map.entry("axle_7", shaft("AAAAAAA")),
            Map.entry("axle_8", shaft("AAAAAAAA")),
            Map.entry("axle_10", shaft("AAAAAAAAAA")),
            Map.entry("axle_12", shaft("AAAAAAAAAAAA")),
            Map.entry("bush", joiner(1, true, 6.5f, 9, true)),
            Map.entry("axle_joiner", joiner(2, true, 8, 0, true)),
            Map.entry("pin_joiner", joiner(2, false, 8, 0, false)),
            // Bars and clips (LDraw files read 2026-12-20; a bar is 8 across, a clip 8 wide, its ring 4 in and about 7.4
            // out). Bars stand up from their lower end; clips and handles on a plate's side stand off its front (+z).
            Map.entry("round_plate_1x1", new Shape(null, null, null, null, null, null, false,
                    List.of(new Grip(0, 0, 0, 0, -1, 0, GripKind.HOLE, 8, false)))),
            Map.entry("bar_3", bar(60, 0, 0)),
            Map.entry("bar_4", bar(80, 0, 0)),
            Map.entry("bar_6_stop", bar(120.5f, 18, 25.5f)),
            Map.entry("plate_1x1_clip", clipped(1, 1, false, List.of(ringX(0, 6, 18, 7.4f, 0)), 0)),
            Map.entry("plate_1x2_two_clips", clipped(2, 1, false, List.of(ringX(-10, 6, 18, 7.4f, 0), ringX(10, 6, 18, 7.4f, 0)), 0)),
            Map.entry("plate_1x2_clip_side", clipped(2, 1, false, List.of(ringX(0, 6, 18, 7.4f, 0)), 0)),
            Map.entry("plate_1x1_clip_vertical", clipped(1, 1, false, List.of(ringY(0, 4, 18, 7.4f)), 0)),
            Map.entry("plate_1x2_clip_end", clipped(1, 2, true, List.of(ringX(0, 6, -30, 7.4f, 180)), 0)),
            Map.entry("plate_1x2_top_clip", clipped(1, 2, true, List.of(ringX(0, 14, -10, 7.5f, 90)), 1)),
            Map.entry("tile_1x1_clip", clipped(1, 1, true, List.of(ringX(0, 14, 0, 7.5f, 90)), 2)),
            Map.entry("plate_1x1_clip_ring", clipped(1, 1, false, List.of(ringX(0, 6, 20, 8, -1)), 0)),
            Map.entry("plate_1x2_handle", handled(2, 1, false, 0, 6, 20, -14, 14, new float[] {-20, -14, 14, 20}, false)),
            Map.entry("plate_1x2_handle_free", handled(2, 1, false, 0, 6, 20, -20, 20, new float[] {-12, -6, 6, 12}, false)),
            Map.entry("plate_1x1_round_handle", handled(1, 1, false, 0, 6, 20, -4, 4, new float[] {-10, -4, 4, 10}, true)),
            Map.entry("plate_1x2_handle_end", handled(1, 2, true, 0, 6, -30, -4, 4, new float[] {-10, -4, 4, 10}, false)),
            Map.entry("round_plate_1x1_bar", roundBar()),
            Map.entry("plate_1x2_bar_up", barUp()),
            // Hollow-stud pieces (2026-12-20): the rounded 1x2 plate, the 1x1 brick with a vertical clip, the round tile with
            // a bar (their open studs from HollowStuds).
            Map.entry("plate_1x2_rounded", new Shape(List.of(Solid.upright(0, 8, stadiumX(20, 10))), null, null, null)),
            Map.entry("brick_1x1_clip_vertical", clipped(1, 1, 24, false, List.of(ringY(0, 12, 18, 7.4f)), 0)),
            Map.entry("tile_round_1x1_bar", new Shape(List.of(Solid.cone(0, 8, 10, 10), Solid.cone(8, 16, 4, 4)), List.of(), null, null, null, null, false,
                    List.of(new Grip(0, 12, 0, 0, 1, 0, GripKind.BAR, 8, false), new Grip(0, 0, 0, 0, -1, 0, GripKind.HOLE, 8, false)))),
            // Hinges and turntables (LDraw files read 2026-12-21): a pivot each half of a pair shares. The click hinges'
            // fingers turn about an axis across them (one finger goes between two); end and top hinges are modelled along
            // z (LDraw has them along x: ldrawAlongZ).
            Map.entry("hinge_plate_finger_end", fingerHinge(false, 0)),
            Map.entry("hinge_plate_fingers_end", fingerHinge(true, 0)),
            Map.entry("hinge_plate_finger_side", fingerHinge(false, 1)),
            Map.entry("hinge_plate_fingers_side", fingerHinge(true, 1)),
            Map.entry("hinge_plate_finger_top", fingerHinge(false, 2)),
            Map.entry("hinge_brick_base", hingeBrickBase()),
            Map.entry("hinge_brick_top", hingeBrickTop(false)),
            Map.entry("hinge_brick_top_2x2", hingeBrickTop(true)),
            Map.entry("turntable_base", turntableBase()),
            Map.entry("turntable_top", turntableTop()),
            // Next most used (LDraw files read 2026-12-21; shapes from their drawings).
            Map.entry("plate_round_2x2_boat", new Shape(List.of(Solid.cone(0, 6, 10, 20), Solid.cone(6, 8, 20, 20)), null,
                    List.of(new float[] {0, 0}), null)),
            Map.entry("pin_half", pinHalf()),
            Map.entry("dish_2x2_inverted", new Shape(List.of(Solid.cone(0, 1.5f, 20, 20), Solid.cone(1.5f, 8, 20, 8.5f)),
                    List.of(new Stud(0, 8, 0, 0, 1, 0)), null, null)),
            Map.entry("plate_1x2_door_rail", new Shape(List.of(Solid.box(-20, 0, -10, 20, 8, 10), Solid.box(-20, 2, 10, 20, 5, 16),
                    Solid.box(-20, 0, 16, 20, 8, 19)), null, null, null)),
            Map.entry("bush_half", bushHalf()),
            Map.entry("brick_1x2_log", logBrick()),
            Map.entry("tile_1x2_handle", tileHandle()),
            // The round 2x2 plate and brick and the 1x2 with an axle hole, drawn from their LDraw files (a true cross for a
            // hole): the axle goes right through (the brick's lower 4 LDU are its tube's round bore).
            Map.entry("round_plate_2x2", mesh(studs(8, -10, -10, 10, -10, -10, 10, 10, 10), under(-10, -10, 10, -10, -10, 10, 10, 10), new float[] {0, 8, 0}, null,
                    List.of(new Joint(0, 4, 0, 0, 1, 0, true, 8)))),
            Map.entry("round_brick_2x2", mesh(studs(24, -10, -10, 10, -10, -10, 10, 10, 10), under(-10, -10, 10, -10, -10, 10, 10, 10), new float[] {0, 24, 0}, null,
                    List.of(new Joint(0, 14, 0, 0, 1, 0, true, 20), new Joint(0, 2, 0, 0, 1, 0, false, 4)))),
            Map.entry("technic_1x2_axle_hole", mesh(studs(24, -10, 0, 10, 0), under(-10, 0, 10, 0), new float[] {0, 24, 0}, null,
                    List.of(new Joint(0, 14, 0, 0, 0, 1, true)))),
            Map.entry("plate_round_1x1_flower", flower()),
            Map.entry("slope_18_2x1_grille", new Shape(List.of(new Solid(-10, 10, new float[] {-20, 0, 20, 0, 20, 1.5f, -20, 15.5f})), List.of(),
                    null, new float[] {0, 0, 0})),
            Map.entry("slope_plate_45_2x1", new Shape(List.of(Solid.box(-10, 0, -20, 10, 8, 20), new Solid(-10, 10, new float[] {0, 8, 20, 8, 20, 24})),
                    List.of(new Stud(0, 8, -10, 0, 1, 0)), null, null)),
            Map.entry("panel_1x2x1", new Shape(List.of(Solid.box(-20, 0, -10, 20, 8, 10), Solid.box(-20, 8, -10, 20, 24, -8)), List.of(), null, null)),
            Map.entry("brick_1x2_grille", grilleBrick()),
            Map.entry("tile_round_2x2_hole", new Shape(List.of(Solid.cone(0, 8, 20, 20)), List.of(), null, null,
                    List.of(new Joint(0, 4, 0, 0, 1, 0, false, 8)), null, false,
                    List.of(new Grip(0, 8, 0, 0, 1, 0, GripKind.THROUGH, 8, false), new Grip(0, 0, 0, 0, -1, 0, GripKind.THROUGH, 8, false)))),
            Map.entry("tile_1x2_ingot", new Shape(List.of(new Solid(-20, 20, new float[] {-10, 0, 10, 0, 7, 8, -7, 8})), List.of(), null, null)),
            Map.entry("plate_3x2_round_end", roundEndPlate()),
            Map.entry("axle_3_stud", axleWith("AAA", true)),
            Map.entry("axle_4_stop", axleWith("AAAA", false)),
            Map.entry("tile_2x2_round_corner", wedge(2, 2, join(new float[] {-10, 10, 30, 10}, arc(-10, 10, 40, 0, -90, 12)), 10, -10, false)),
            Map.entry("plate_3x4_centre_studs", studsOnly(List.of(new float[] {-30, 0}, new float[] {-10, 0}, new float[] {10, 0}, new float[] {30, 0}), 8)),
            Map.entry("slope_45_2x1_cutout", new Shape(List.of(Solid.box(-10, 16, -20, 10, 24, 0), new Solid(-10, 10, new float[] {0, 0, 20, 0, 20, 4, 0, 24})),
                    List.of(), List.of(new float[] {0, 10}), new float[] {0, 24, -10})),
            Map.entry("plate_1x2_pin_hole_top", new Shape(List.of(Solid.box(-20, 0, -10, 20, 8, 10), Solid.box(2, 8, -10, 18, 23.5f, 10)),
                    List.of(new Stud(-10, 8, 0, 0, 1, 0)), null, null, List.of(new Joint(10, 15.5f, 0, 0, 0, 1, false)), null, false)),
            Map.entry("arch_1x4", arch()),
            Map.entry("plate_1x1_tooth", new Shape(List.of(Solid.box(-10, 0, -10, 10, 8, 10),
                    Solid.upright(0, 5, new float[] {-10, 10, 10, 10, 6, 22, 0, 30, -6, 22})), null, null, null)),
            Map.entry("beam_2_thin", thinBeam()),
            // Decorative parts (2026-12-21), drawn from their own LDraw geometry (Meshes): only their joints here. Pegs
            // (a bar's end, r 4) as long as the file has them thin (a longer one sank its collar into an open stud).
            Map.entry("plant_leaves_1x1", mesh(List.of(new Stud(0f, 8f, 0f, 0, 1, 0)), List.of(new float[] {0, 0}), new float[] {0f, 8f, 0f}, null, null)),
            Map.entry("flower_4_petals", mesh(List.of(new Stud(0f, 8f, 0f, 0, 1, 0)), List.of(new float[] {0, 0}), new float[] {0f, 8f, 0f}, null, null)),
            Map.entry("leaves_4x3", mesh(List.of(new Stud(0f, 8f, 0f, 0, 1, 0), new Stud(-20f, 8f, 20f, 0, 1, 0), new Stud(20f, 8f, 20f, 0, 1, 0), new Stud(-20f, 8f, 40f, 0, 1, 0), new Stud(20f, 8f, 40f, 0, 1, 0), new Stud(0f, 8f, 60f, 0, 1, 0)), List.of(new float[] {0, 0}), new float[] {0f, 8f, 0f}, null, null)),
            Map.entry("leaves_6x5", mesh(List.of(new Stud(40f, 8f, -40f, 0, 1, 0), new Stud(20f, 8f, -40f, 0, 1, 0), new Stud(-20f, 8f, -40f, 0, 1, 0), new Stud(-40f, 8f, -40f, 0, 1, 0), new Stud(40f, 8f, -20f, 0, 1, 0), new Stud(-40f, 8f, -20f, 0, 1, 0), new Stud(40f, 8f, 0f, 0, 1, 0), new Stud(0f, 8f, 0f, 0, 1, 0), new Stud(-40f, 8f, 0f, 0, 1, 0), new Stud(20f, 8f, 20f, 0, 1, 0), new Stud(-20f, 8f, 20f, 0, 1, 0), new Stud(20f, 8f, 40f, 0, 1, 0), new Stud(-20f, 8f, 40f, 0, 1, 0), new Stud(0f, 8f, 60f, 0, 1, 0)), List.of(new float[] {40, -40}, new float[] {-40, -40}, new float[] {40, 0}, new float[] {0, 0}, new float[] {-40, 0}, new float[] {0, 60}), new float[] {0f, 8f, 0f}, null, null)),
            Map.entry("bamboo_leaves", mesh(List.of(new Stud(0f, 24f, 0f, 0, 1, 0)), List.of(new float[] {0, 0}), new float[] {0f, 24f, 0f}, null, null)),
            Map.entry("flag_4x1_wavy", mesh(List.of(new Stud(0f, 24f, 0f, 0, 1, 0)), List.of(new float[] {0, 0}), new float[] {0f, 24f, 0f}, null, null)),
            Map.entry("gem_1x1", mesh(List.of(), List.of(), new float[] {0f, 6f, 0f}, List.of(new Grip(0f, 3f, 0f, 0, 1, 0, GripKind.BAR, 6f, false)), null)),
            Map.entry("crystal", mesh(List.of(), List.of(new float[] {0, 0}), new float[] {0f, 0f, 0f}, null, null)),
            Map.entry("frog", mesh(List.of(), List.of(new float[] {0, 0}), new float[] {0f, 0f, 0f}, null, null)),
            Map.entry("apple", mesh(List.of(), List.of(new float[] {0, 0}), new float[] {0f, -0.1f, 0f}, null, null)),
            Map.entry("bucket", mesh(List.of(), List.of(new float[] {0, 0}), new float[] {0f, 0f, 0f}, null, null)),
            Map.entry("barrel_2x2x2", mesh(List.of(), List.of(new float[] {-10, -10}, new float[] {10, -10}, new float[] {-10, 10}, new float[] {10, 10}), new float[] {0f, 40f, 0f}, null, List.of(new Joint(0, 4, 0, 0, 1, 0, true, 8)))),
            Map.entry("steering_stand", mesh(List.of(), List.of(new float[] {-10, 0}, new float[] {10, 0}), new float[] {0f, 8f, 0f}, null, null)),
            Map.entry("antenna_1x4", mesh(List.of(), List.of(new float[] {0, 0}), new float[] {0f, 8f, 0f}, List.of(new Grip(0f, 52f, 0f, 0, 1, 0, GripKind.BAR, 80f, false)), null)),
            Map.entry("claw_small", mesh(List.of(), List.of(), new float[] {0f, 5f, 0f}, List.of(new Grip(0f, 5f, 4f, 0, 0, 1, GripKind.BAR, 8f, false)), null)),
            Map.entry("claw_medium", mesh(List.of(), List.of(), new float[] {0f, 10f, 0f}, List.of(new Grip(0f, 5f, 0f, 0, 1, 0, GripKind.BAR, 10f, false)), null)),
            Map.entry("flame", mesh(List.of(), List.of(), new float[] {0f, 6f, 0f}, List.of(new Grip(0f, 6f, 5f, 0, 0, 1, GripKind.BAR, 6f, false)), null)),
            Map.entry("flame_small_pin", mesh(List.of(), List.of(), new float[] {0f, 5f, 0f}, List.of(new Grip(0f, 5f, 0f, 0, 1, 0, GripKind.BAR, 10f, false)), null)),
            Map.entry("carrot_top", mesh(List.of(), List.of(), new float[] {0f, 0f, 0f}, List.of(new Grip(0f, 12.5f, 0f, 0, 1, 0, GripKind.BAR, 25f, false)), null)),
            Map.entry("carrot", mesh(List.of(), List.of(), new float[] {0f, 48f, 0f}, List.of(new Grip(0f, 6f, 0f, 0, 1, 0, GripKind.BAR, 12f, false), new Grip(0f, 48f, 0f, 0, 1, 0, GripKind.HOLE, 6f, false)), null)),
            Map.entry("cherries", mesh(List.of(), List.of(), new float[] {0f, 11f, 0f}, List.of(new Grip(0f, 6f, 0f, 0, 1, 0, GripKind.BAR, 9f, false)), null)),   // (a ring clips grip, no peg: its ends short of the part's)
            Map.entry("stem_3_leaves", mesh(List.of(), List.of(), new float[] {0f, 0f, 0f}, List.of(new Grip(0f, 11f, 0f, 0, 1, 0, GripKind.BAR, 22f, false)), null)),
            Map.entry("flower_stem", mesh(List.of(), List.of(), new float[] {0f, 20f, 0f}, List.of(new Grip(0f, 4f, 0f, 0, 1, 0, GripKind.BAR, 8f, false)), null)),
            Map.entry("dog_bone", mesh(List.of(), List.of(), new float[] {0f, 19.3f, 0f}, List.of(new Grip(0f, 19.3f, 0f, 0, 1, 0, GripKind.BAR, 16f, false)), null)),
            Map.entry("unicorn_horn", mesh(List.of(), List.of(), new float[] {0f, 5.5f, 0f}, List.of(new Grip(4f, 5.5f, 0f, 1, 0, 0, GripKind.BAR, 8f, false)), null)),
            Map.entry("banana", mesh(List.of(), List.of(), new float[] {0f, 6.7f, 0f}, List.of(new Grip(-4f, 6.7f, 0f, 1, 0, 0, GripKind.BAR, 8f, false)), null)),
            Map.entry("fish", mesh(List.of(new Stud(0f, 11.1f, 0f, 0, 0, 1)), List.of(), new float[] {0f, 11.1f, 0f}, null, null)),
            Map.entry("flag_2x2", mesh(List.of(), List.of(), new float[] {0f, 40f, 0f}, List.of(new Grip(0f, 36f, 0f, 0, 1, 0, GripKind.CLIP, 8f, false), new Grip(0f, 4f, 0f, 0, 1, 0, GripKind.CLIP, 8f, false)), null)),
            // Read from their LDraw primitives (Meshes.Joints) but what the files don't mark: the bar holder's tube (a bar
            // goes through it), the Technic plate's three upright holes.
            Map.entry("bar_holder_clip", mesh(List.of(), List.of(), new float[] {0f, 30f, 0f}, List.of(new Grip(0f, 30f, 0f, 0, 0, 1, GripKind.CLIP, 8f, false),
                    new Grip(0f, 20f, 0f, 0, 1, 0, GripKind.THROUGH, 20f, false), new Grip(0f, 0f, 0f, 0, -1, 0, GripKind.THROUGH, 20f, false)), null)),
            Map.entry("technic_plate_2x4", technicPlate()),
            // Beams: their holes by hand (the files' channel primitives read as holes 10 apart).
            Map.entry("beam_l_2x4", new Shape(List.of(), List.of(), List.of(), new float[] {0, 10, 0}, List.of(new Joint(0, 10, 0, 0, 1, 0, true),
                    new Joint(0, 10, -20, 0, 1, 0, false), new Joint(0, 10, -40, 0, 1, 0, false), new Joint(0, 10, -60, 0, 1, 0, false),
                    new Joint(20, 10, -60, 0, 1, 0, false)), null, false)),
            Map.entry("beam_3_thin", new Shape(List.of(), List.of(), List.of(), new float[] {0, 5, 0}, List.of(new Joint(0, 5, 0, 0, 1, 0, true, 10),
                    new Joint(0, 5, -20, 0, 1, 0, false, 10), new Joint(0, 5, -40, 0, 1, 0, true, 10)), null, false)),
            Map.entry("flag_2x2_trapezoid", mesh(List.of(), List.of(), new float[] {0f, 40f, 0f}, List.of(new Grip(0f, 36f, 0f, 0, 1, 0, GripKind.CLIP, 8f, false), new Grip(0f, 4f, 0f, 0, 1, 0, GripKind.CLIP, 8f, false)), null)));

    private MouldShapes() {}

    /** The Technic plate 2x4 (3709b): its read joints, and the three holes upright through its tubes (unmarked). */
    private static Shape technicPlate() {
        Meshes.Mesh m = Meshes.of("technic_plate_2x4");
        Meshes.Joints j = m == null ? null : m.joints();
        List<Stud> studs = j == null ? List.of() : j.studs().stream().map(f -> new Stud(f[0], f[1], f[2], f[3], f[4], f[5])).toList();
        List<float[]> holes = j == null ? List.of() : j.holes().stream().map(f -> new float[] {f[0], f[1]}).toList();
        List<Joint> pins = List.of(new Joint(-20, 4, 0, 0, 1, 0, false, 8), new Joint(0, 4, 0, 0, 1, 0, false, 8), new Joint(20, 4, 0, 0, 1, 0, false, 8));
        return new Shape(List.of(), studs, holes, new float[] {0, 8, 0}, pins, null, false);
    }

    /** A piece drawn from its LDraw geometry (Meshes): no solids, only its studs, holes, origin and joints. */
    private static Shape mesh(List<Stud> studs, List<float[]> holes, float[] origin, @Nullable List<Grip> grips, @Nullable List<Joint> pinHoles) {
        return new Shape(List.of(), studs, holes, origin, pinHoles, null, false, grips);
    }

    /** Upright studs at a height, from (x, z) pairs. */
    private static List<Stud> studs(float y, float... xz) {
        List<Stud> out = new java.util.ArrayList<>();
        for (int i = 0; i < xz.length; i += 2) {
            out.add(new Stud(xz[i], y, xz[i + 1], 0, 1, 0));
        }
        return List.copyOf(out);
    }

    /** Stud holes in a flat underside, from (x, z) pairs. */
    private static List<float[]> under(float... xz) {
        List<float[]> out = new java.util.ArrayList<>();
        for (int i = 0; i < xz.length; i += 2) {
            out.add(new float[] {xz[i], xz[i + 1]});
        }
        return List.copyOf(out);
    }

    /** A pin's radius: a hair under a Technic hole's, so its side never lies exactly on the hole's wall (flicker). */
    private static final float PIN_IN_HOLE = Mould.PIN_RADIUS - 0.2f;

    /** A circle's outline seen from above ((x, z) pairs) about (cx, cz). */
    private static float[] disc(float cx, float cz, float r, int n) {
        float[] o = new float[n * 2];
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * (i + 0.5) / n;
            o[2 * i] = cx + (float) (r * Math.cos(a));
            o[2 * i + 1] = cz + (float) (r * Math.sin(a));
        }
        return o;
    }

    /** The Technic half pin (4274): one pin segment, a flange, and a stud on its end (it takes a plate). */
    private static Shape pinHalf() {
        // The collar just outside the hole's face and the pin a hair thinner than the hole: faces exactly on the brick's
        // flickered (after the user's look).
        List<Solid> solids = List.of(new Solid(-20, 0.2f, circle(PIN_IN_HOLE, 16)), new Solid(0.2f, 0.9f, circle(8, 16)));
        return new Shape(solids, List.of(new Stud(0.9f, 0, 0, 1, 0, 0)), List.of(), new float[] {0, 0, 0}, null,
                List.of(new Joint(-10, 0, 0, 1, 0, 0, false)), false);
    }

    /** The half bush (32123): 10 long round its axle hole, rims at its ends; LDraw has it along z. */
    private static Shape bushHalf() {
        List<Solid> solids = List.of(new Solid(-5, -3.5f, circle(9, 16)), new Solid(-3.5f, 3.5f, circle(7.5f, 16)), new Solid(3.5f, 5, circle(9, 16)));
        return new Shape(solids, List.of(), List.of(), new float[] {0, 0, 0}, List.of(new Joint(0, 0, 0, 1, 0, 0, true, 10)), null, true);
    }

    /** The 1x2 log brick (30136): a core and five upright half logs down each face. */
    private static Shape logBrick() {
        List<Solid> solids = new java.util.ArrayList<>(List.of(Solid.box(-20, 0, -6, 20, 24, 6)));
        for (float x = -16; x <= 16; x += 8) {
            solids.add(Solid.upright(0, 24, disc(x, -6, 3.9f, 12)));
            solids.add(Solid.upright(0, 24, disc(x, 6, 3.9f, 12)));
        }
        return new Shape(solids, null, null, null);
    }

    /** The 1x2 tile with a handle (2432): the tile, two posts, a bar along x over it (a clip takes it). */
    private static Shape tileHandle() {
        List<Solid> solids = new java.util.ArrayList<>(List.of(Solid.box(-20, 0, -10, 20, 8, 10), Solid.box(-20, 8, -3, -16, 30, 3), Solid.box(16, 8, -3, 20, 30, 3)));
        solids.addAll(barX(-16, 16, 27, 0));
        return new Shape(solids, List.of(), null, new float[] {0, 32, 0}, null, null, false,
                List.of(new Grip(0, 27, 0, 1, 0, 0, GripKind.BAR, 32, false)));
    }

    /** The flower plate (24866): a round middle and five petals round it, thinner. */
    private static Shape flower() {
        List<Solid> solids = new java.util.ArrayList<>(List.of(Solid.upright(0, 8, disc(0, 0, 6, 16))));
        for (int i = 0; i < 5; i++) {
            double a = Math.PI * 2 * i / 5 - Math.PI / 2;
            solids.add(Solid.upright(1.5f, 6, disc((float) (5.6 * Math.cos(a)), (float) (5.6 * Math.sin(a)), 4.4f, 12)));
        }
        return new Shape(solids, null, null, null);
    }

    /** The 1x2 brick with a grille (2877): the brick and six ridges across its front. */
    private static Shape grilleBrick() {
        List<Solid> solids = new java.util.ArrayList<>(List.of(Solid.box(-20, 0, -10, 20, 24, 10)));
        for (float y = 2; y < 24; y += 4) {
            solids.add(Solid.box(-18, y, 10, 18, y + 2, 11.5f));
        }
        return new Shape(solids, null, null, null);
    }

    /** The 3x2 plate with a round end and a hole (3176): four studs, the round end, a hole through it. */
    private static Shape roundEndPlate() {
        float[] outline = join(new float[] {-20, -30, 20, -30, 20, 10}, arc(0, 10, 20, 0, 180, 12), new float[] {-20, 10});
        List<Stud> studs = new java.util.ArrayList<>();
        List<float[]> holes = new java.util.ArrayList<>();
        for (float x : new float[] {-10, 10}) {
            for (float z : new float[] {-20, 0}) {
                studs.add(new Stud(x, 8, z, 0, 1, 0));
                holes.add(new float[] {x, z});
            }
        }
        return new Shape(List.of(Solid.upright(0, 8, outline)), studs, holes, new float[] {0, 8, -10},
                List.of(new Joint(0, 4, 20, 0, 1, 0, false, 8)), null, false);
    }

    /** An axle with a stud on its end (6587: a flange and a stud) or a stop (87083: a disc at its end). */
    private static Shape axleWith(String segs, boolean stud) {
        Shape a = shaft(segs);
        float end = segs.length() * 10f;
        List<Solid> solids = new java.util.ArrayList<>(a.solids());
        List<Stud> studs = List.of();
        if (stud) {
            solids.add(new Solid(end + 0.2f, end + 0.9f, circle(8, 16)));          // (outside the hole's face: no flicker)
            studs = List.of(new Stud(end + 0.9f, 0, 0, 1, 0, 0));
        } else {
            solids.add(new Solid(end + 0.2f, end + 2.2f, circle(8, 16)));          // (the stop outside the hole's face)
        }
        return new Shape(solids, studs, List.of(), new float[] {0, 0, 0}, null, a.shafts(), false);
    }

    /** The 1x4 arch (3659), along z (LDraw has it along x): two legs, and over the span the arch in slices. */
    private static Shape arch() {
        List<Solid> solids = new java.util.ArrayList<>(List.of(Solid.box(-10, 0, -40, 10, 24, -20), Solid.box(-10, 0, 20, 10, 24, 40)));
        int n = 8;
        for (int i = 0; i < n; i++) {
            float za = -20 + 40f * i / n, zb = -20 + 40f * (i + 1) / n;
            float ya = (float) (12 * Math.sqrt(Math.max(0, 1 - za * za / 400.0))), yb = (float) (12 * Math.sqrt(Math.max(0, 1 - zb * zb / 400.0)));
            solids.add(new Solid(-10, 10, new float[] {za, ya, zb, yb, zb, 24, za, 24}));
        }
        return new Shape(solids, null, List.of(new float[] {0, -30}, new float[] {0, 30}), null, null, null, true);
    }

    /** The thin 1x2 beam (41677): half as thick (10), round ends, two axle holes upright. */
    private static Shape thinBeam() {
        float r = 9;
        List<Float> xz = new java.util.ArrayList<>();
        for (int i = 0; i <= 8; i++) {
            double a = Math.PI * i / 8;
            xz.add((float) (r * Math.cos(a)));
            xz.add((float) (10 + r * Math.sin(a)));
        }
        for (int i = 0; i <= 8; i++) {
            double a = Math.PI + Math.PI * i / 8;
            xz.add((float) (r * Math.cos(a)));
            xz.add((float) (-10 + r * Math.sin(a)));
        }
        float[] o = new float[xz.size()];
        for (int i = 0; i < o.length; i++) {
            o[i] = xz.get(i);
        }
        return new Shape(List.of(Solid.upright(0, 10, o)), List.of(), List.of(), new float[] {0, 5, 10},
                List.of(new Joint(0, 5, -10, 0, 1, 0, true, 10), new Joint(0, 5, 10, 0, 1, 0, true, 10)), null, false);
    }

    /** A round knuckle along x from x0 to x1 about (y, z), radius r. */
    private static Solid knuckle(float x0, float x1, float y, float z, float r) {
        float[] c = circle(r, 16);
        for (int i = 0; i < c.length; i += 2) {
            c[i] += z;
            c[i + 1] += y;
        }
        return new Solid(x0, x1, c);
    }

    /**
     * A 1x2 click hinge plate: one finger (between |x| 4.4) or two ({@code two}: |x| 4.6 to 10), turning about x.
     * {@code where} 0: on its end (plate along z, the knuckle 28.5 past its middle, 6 up); 1: on its side (the knuckle
     * 19 out from its middle, 6 up); 2: one finger standing on top over one stud (13 up), one stud left.
     */
    private static Shape fingerHinge(boolean two, int where) {
        List<Solid> solids = new java.util.ArrayList<>();
        float py, pz, armY = 0, armZ = 0;
        float hz = where == 1 ? 10 : 20;
        solids.add(Solid.box(where == 1 ? -20 : -10, 0, -hz, where == 1 ? 20 : 10, 8, hz));
        if (where == 0) {
            py = 6;
            pz = -28.5f;
            armZ = 1;
        } else if (where == 1) {
            py = 6;
            pz = 19;
            armZ = -1;
        } else {
            py = 13;
            pz = -10;
            armY = -1;
        }
        float[][] spans = two ? new float[][] {{-10, -4.6f}, {4.6f, 10}} : new float[][] {{-4.4f, 4.4f}};
        for (float[] sp : spans) {
            solids.add(knuckle(sp[0], sp[1], py, pz, 6));
            if (where == 0) {
                solids.add(Solid.box(sp[0], 1, pz + 4, sp[1], 8, -20));
            } else if (where == 1) {
                solids.add(Solid.box(sp[0], 1, 10, sp[1], 8, pz - 4));
            } else {
                solids.add(Solid.box(sp[0], 8, pz - 4, sp[1], py, pz + 4));
            }
        }
        List<Stud> studs = where == 2 ? List.of(new Stud(0, 8, 10, 0, 1, 0)) : null;
        String kind = two ? "f2" : "f1";
        List<Mould.Pivot> pivots = List.of(new Mould.Pivot(0, py, pz, 1, 0, 0, 0, armY, armZ, kind, two ? "f1" : "f2", 8, 11));
        return new Shape(solids, studs, null, null, null, null, where != 1, null, pivots);
    }

    /**
     * The hinge brick base (3937), as its part file has it (sliced 2026-12-21, after the user's look: the first drawing
     * clipped into its top): a slab 8 high, a wall along its back up to 22, and at each end a cheek holding the top's
     * pin in a socket 14.25 up. With its top it is one brick high. No studs.
     */
    private static Shape hingeBrickBase() {
        List<Solid> solids = List.of(Solid.box(-20, 0, -10, 20, 8, 10), Solid.box(-20, 8, -10, 20, 22, -7),
                Solid.box(-20, 8, -7, -15, 14.25f, 5), Solid.box(15, 8, -7, 20, 14.25f, 5));
        List<Mould.Pivot> pivots = List.of(new Mould.Pivot(0, 14.25f, 0, 1, 0, 0, 0, -1, 0, "brick_base", "brick_top", 6, 21));
        return new Shape(solids, List.of(), null, null, null, null, false, null, pivots);
    }

    /**
     * A hinge brick top (3938; 6134 the 2x2): a plate 2 thick (it lies flush on the base's wall, the pair one brick
     * high), a pin at each end in the base's sockets 7.75 below its underside, on arms, and a tongue down the middle.
     */
    private static Shape hingeBrickTop(boolean wide) {
        float kz = wide ? 10 : 0, py = -7.75f;
        List<Solid> solids = new java.util.ArrayList<>(List.of(Solid.box(-20, 0, wide ? -20 : -10, 20, 2, wide ? 20 : 10),
                Solid.box(-12, -6, kz - 2, 12, 0, kz + 2),
                Solid.box(-19.8f, py, kz - 3, -15.2f, 0, kz + 3), Solid.box(15.2f, py, kz - 3, 19.8f, 0, kz + 3),
                knuckle(-19.8f, -15.2f, py, kz, 3.75f), knuckle(15.2f, 19.8f, py, kz, 3.75f)));
        // (the arms and pins a hair inside the base's cheeks: faces exactly on one another flickered, after the user's look)
        List<Stud> studs = new java.util.ArrayList<>();
        for (float x : new float[] {-10, 10}) {
            for (float z : wide ? new float[] {-10, 10} : new float[] {0}) {
                studs.add(new Stud(x, 2, z, 0, 1, 0));
            }
        }
        List<Mould.Pivot> pivots = List.of(new Mould.Pivot(0, py, kz, 1, 0, 0, 0, 1, 0, "brick_top", "brick_base", 6, 21));
        return new Shape(solids, studs, List.of(), new float[] {0, 2, wide ? 10 : 0}, null, null, false, null, pivots);
    }

    /**
     * The 2x2 turntable base (3680): a plate 4 thick, then a rim round a round recess (radius 17.6) the top turns in; 4
     * up. The rim is square outside and round inside, as sectors (each convex).
     */
    private static Shape turntableBase() {
        List<Solid> solids = new java.util.ArrayList<>(List.of(Solid.box(-20, 0, -20, 20, 4, 20)));
        float r = 17.6f;
        int n = 16;
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
            float[] in0 = {(float) (r * Math.cos(a0)), (float) (r * Math.sin(a0))}, in1 = {(float) (r * Math.cos(a1)), (float) (r * Math.sin(a1))};
            float[] out0 = squareHit(a0, 20), out1 = squareHit(a1, 20);
            List<Float> xz = new java.util.ArrayList<>(List.of(in0[0], in0[1], out0[0], out0[1]));
            // a square's corner between the two rays
            double am = (a0 + a1) / 2;
            float cx = Math.signum((float) Math.cos(am)) * 20, cz = Math.signum((float) Math.sin(am)) * 20;
            double ac = Math.atan2(cz, cx);
            if (ac < 0) {
                ac += Math.PI * 2;
            }
            if (ac > a0 + 1e-6 && ac < a1 - 1e-6) {
                xz.add(cx);
                xz.add(cz);
            }
            xz.addAll(List.of(out1[0], out1[1], in1[0], in1[1]));
            float[] o = new float[xz.size()];
            for (int k = 0; k < o.length; k++) {
                o[k] = xz.get(k);
            }
            solids.add(Solid.upright(4, 8, o));
        }
        List<Mould.Pivot> pivots = List.of(new Mould.Pivot(0, 4, 0, 0, 1, 0, 1, 0, 0, "table_base", "table_top", 5, 5));
        return new Shape(solids, List.of(), null, null, null, null, false, null, pivots);
    }

    /** Where a ray from the middle at angle a leaves a square of half size h ((x, z)). */
    private static float[] squareHit(double a, float h) {
        double c = Math.cos(a), sn = Math.sin(a), t = h / Math.max(Math.abs(c), Math.abs(sn));
        return new float[] {(float) (c * t), (float) (sn * t)};
    }

    /** The 2x2 turntable top (3679): a round disc (radius 17.5) 4 thick in the base's recess, four studs, a pin under it. */
    private static Shape turntableTop() {
        List<Solid> solids = List.of(Solid.cone(0, 4, 17.5f, 17.5f), Solid.cone(-3.8f, 0, 3.5f, 3.5f));   // (the pin short of the base's underside: no flicker)
        List<Stud> studs = new java.util.ArrayList<>();
        for (float x : new float[] {-10, 10}) {
            for (float z : new float[] {-10, 10}) {
                studs.add(new Stud(x, 4, z, 0, 1, 0));
            }
        }
        List<Mould.Pivot> pivots = List.of(new Mould.Pivot(0, 0, 0, 0, 1, 0, -1, 0, 0, "table_top", "table_base", 5, 5));
        return new Shape(solids, studs, List.of(), new float[] {0, 4, 0}, null, null, false, null, pivots);
    }


    /** An outline seen from above ((x, z) pairs) {@code hw} half long along x with round ends of radius {@code r}. */
    private static float[] stadiumX(float hw, float r) {
        List<Float> xz = new java.util.ArrayList<>();
        float c = hw - r;
        for (int i = 0; i <= 8; i++) {                           // the +x end, from -z round to +z
            double a = -Math.PI / 2 + Math.PI * i / 8;
            xz.add((float) (c + r * Math.cos(a)));
            xz.add((float) (r * Math.sin(a)));
        }
        for (int i = 0; i <= 8; i++) {                           // the -x end, from +z round to -z
            double a = Math.PI / 2 + Math.PI * i / 8;
            xz.add((float) (-c + r * Math.cos(a)));
            xz.add((float) (r * Math.sin(a)));
        }
        float[] o = new float[xz.size()];
        for (int i = 0; i < o.length; i++) {
            o[i] = xz.get(i);
        }
        return o;
    }

    /** One clip ring: its middle, its axis ('x' or 'y'), its outer radius, and which way it opens (degrees; -1: closed). */
    private record Ring(float x, float y, float z, char axis, float rOut, float open) {}

    /** A ring along x: open toward {@code open} degrees in the (z, y) plane (0: front, 90: up, 180: back). */
    private static Ring ringX(float x, float y, float z, float rOut, float open) {
        return new Ring(x, y, z, 'x', rOut, open);
    }

    /** A ring standing up (along y), open to the front. */
    private static Ring ringY(float x, float y, float z, float rOut) {
        return new Ring(x, y, z, 'y', rOut, 90);
    }

    /**
     * A plate (or a tile, {@code top} 2; a plate with one stud at its +z end, {@code top} 1) {@code w} by {@code d} with
     * clips: each ring as sectors (convex pieces) round its axis, the opening left out, and a neck to the body.
     */
    private static Shape clipped(int w, int d, boolean alongZ, List<Ring> rings, int top) {
        return clipped(w, d, 8, alongZ, rings, top);
    }

    /** As {@link #clipped(int, int, boolean, List, int)}, the body {@code h} high (a brick: 24). */
    private static Shape clipped(int w, int d, float h, boolean alongZ, List<Ring> rings, int top) {
        float hw = w * 10f, hd = d * 10f;
        List<Solid> solids = new java.util.ArrayList<>();
        solids.add(Solid.box(-hw, 0, -hd, hw, h, hd));
        List<Grip> grips = new java.util.ArrayList<>();
        for (Ring r : rings) {
            solids.addAll(ring(r));
            float rIn = Mould.BAR_RADIUS;
            if (r.axis == 'x') {
                float zc = r.z, yc = r.y;
                if (Math.abs(zc) > hd) {                         // a neck from the body's edge to the ring
                    float edge = Math.signum(zc) * hd, near = zc - Math.signum(zc) * (r.rOut - 1);
                    solids.add(Solid.box(r.x - 4, Math.max(0, yc - 4), Math.min(edge, near), r.x + 4, Math.min(8, yc + 4), Math.max(edge, near)));
                } else if (yc > 8) {
                    solids.add(Solid.box(r.x - 4, 8, zc - 3, r.x + 4, yc - rIn + 0.5f, zc + 3));
                }
                grips.add(new Grip(r.x, r.y, r.z, 1, 0, 0, GripKind.CLIP, Mould.CLIP_WIDTH, false));
            } else {
                float near = r.z - (r.rOut - 1);
                solids.add(Solid.box(r.x - 4, r.y - 4, hd, r.x + 4, r.y + 4, near));
                grips.add(new Grip(r.x, r.y, r.z, 0, 1, 0, GripKind.CLIP, Mould.CLIP_WIDTH, false));
            }
        }
        List<Stud> studs = null;
        if (top == 1) {
            studs = List.of(new Stud(0, 8, 10, 0, 1, 0));
        } else if (top == 2) {
            studs = List.of();
        }
        return new Shape(solids, studs, null, null, null, null, alongZ, grips);
    }

    /** A clip ring's solids: 16 sectors round its axis, those in its opening (about 100 degrees) left out. */
    private static List<Solid> ring(Ring r) {
        List<Solid> out = new java.util.ArrayList<>();
        int n = 16;
        float rIn = Mould.BAR_RADIUS + 0.2f, h = Mould.CLIP_WIDTH / 2;
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n, am = Math.toDegrees((a0 + a1) / 2);
            if (r.open >= 0) {
                double off = Math.abs(((am - r.open) % 360 + 540) % 360 - 180);
                if (off < 50) {
                    continue;
                }
            }
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            if (r.axis == 'x') {
                // outline (z, y) about the ring's middle: 0 degrees toward +z, 90 up
                out.add(new Solid(r.x - h, r.x + h, new float[] {r.z + rIn * c0, r.y + rIn * s0, r.z + r.rOut * c0, r.y + r.rOut * s0,
                        r.z + r.rOut * c1, r.y + r.rOut * s1, r.z + rIn * c1, r.y + rIn * s1}));
            } else {
                // outline (x, z) about the ring's middle: 0 degrees toward +x, 90 toward +z
                out.add(Solid.upright(r.y - h, r.y + h, new float[] {r.x + rIn * c0, r.z + rIn * s0, r.x + r.rOut * c0, r.z + r.rOut * s0,
                        r.x + r.rOut * c1, r.z + r.rOut * s1, r.x + rIn * c1, r.z + rIn * s1}));
            }
        }
        return out;
    }

    /**
     * A plate {@code w} by {@code d} (round 1x1 if {@code round}) with a handle: a bar along x at (bx, by, bz) from
     * {@code x0} to {@code x1}, held by blocks from the plate's edge between each pair of {@code supports} (x ranges).
     */
    private static Shape handled(int w, int d, boolean alongZ, float bx, float by, float bz, float x0, float x1, float[] supports, boolean round) {
        float hw = w * 10f, hd = d * 10f;
        List<Solid> solids = new java.util.ArrayList<>();
        if (!round) {
            solids.add(Solid.box(-hw, 0, -hd, hw, 8, hd));
        } else {
            solids.add(Solid.cone(0, 8, 10, 10));
        }
        float edge = Math.signum(bz) * hd;
        for (int i = 0; i + 1 < supports.length; i += 2) {
            solids.add(Solid.box(supports[i], 0, Math.min(edge, bz + Math.signum(bz) * 6), supports[i + 1], 12, Math.max(edge, bz + Math.signum(bz) * 6)));
        }
        solids.addAll(barX(x0, x1, by, bz));
        // The bar's stretches between the supports are what a clip can hold.
        List<Grip> grips = new java.util.ArrayList<>();
        float from = x0;
        List<float[]> cuts = new java.util.ArrayList<>();
        for (int i = 0; i + 1 < supports.length; i += 2) {
            cuts.add(new float[] {supports[i], supports[i + 1]});
        }
        cuts.sort((p, q) -> Float.compare(p[0], q[0]));
        for (float[] c : cuts) {
            if (c[0] - from >= Mould.CLIP_WIDTH - 0.01f) {
                grips.add(new Grip(bx + (from + c[0]) / 2, by, bz, 1, 0, 0, GripKind.BAR, c[0] - from, false));
            }
            from = Math.max(from, c[1]);
        }
        if (x1 - from >= Mould.CLIP_WIDTH - 0.01f) {
            grips.add(new Grip(bx + (from + x1) / 2, by, bz, 1, 0, 0, GripKind.BAR, x1 - from, false));
        }
        return new Shape(solids, null, null, null, null, null, alongZ, grips);
    }

    /** A bar along x from x0 to x1 at (y, z): 5 long round pieces (so a clipped stretch can be told apart). */
    private static List<Solid> barX(float x0, float x1, float y, float z) {
        List<Solid> out = new java.util.ArrayList<>();
        float[] c = circle(Mould.BAR_RADIUS, 16);
        for (int i = 0; i < c.length; i += 2) {
            c[i] += z;
            c[i + 1] += y;
        }
        int n = Math.max(1, Math.round((x1 - x0) / 5));
        for (int i = 0; i < n; i++) {
            out.add(new Solid(x0 + (x1 - x0) * i / n, x0 + (x1 - x0) * (i + 1) / n, c));
        }
        return out;
    }

    /** A bar standing up from 0 to {@code len}, 10 long round pieces; with a stop (radius 6) from s0 to s1 if s1 > s0. */
    private static Shape bar(float len, float s0, float s1) {
        List<Solid> solids = new java.util.ArrayList<>();
        List<Float> cuts = new java.util.ArrayList<>(List.of(0f, len));
        for (float y = 10; y < len - 0.5f; y += 10) {
            cuts.add(y);
        }
        if (s1 > s0) {
            cuts.add(s0);
            cuts.add(s1);
        }
        java.util.Collections.sort(cuts);
        for (int i = 0; i + 1 < cuts.size(); i++) {
            float a = cuts.get(i), b = cuts.get(i + 1);
            if (b - a < 0.01f) {
                continue;
            }
            float r = s1 > s0 && a >= s0 - 0.01f && b <= s1 + 0.01f ? 6 : Mould.BAR_RADIUS;
            solids.add(Solid.cone(a, b, r, r));
        }
        List<Grip> grips = new java.util.ArrayList<>();
        if (s1 > s0) {
            grips.add(new Grip(0, s0 / 2, 0, 0, 1, 0, GripKind.BAR, s0, true));
            grips.add(new Grip(0, (s1 + len) / 2, 0, 0, 1, 0, GripKind.BAR, len - s1, true));
        } else {
            grips.add(new Grip(0, len / 2, 0, 0, 1, 0, GripKind.BAR, len, false));
        }
        return new Shape(solids, List.of(), List.of(), new float[] {0, s1 > s0 ? s0 : len, 0}, null, null, false, grips);
    }


    /** The round 1x1 plate with a bar out of its side (32828): the plate, a hollow stud, the bar along x from 10 to 30. */
    private static Shape roundBar() {
        List<Solid> solids = new java.util.ArrayList<>(List.of(Solid.cone(0, 8, 10, 10)));
        solids.addAll(barX(8, 30, 6, 0));
        List<Grip> grips = new java.util.ArrayList<>(List.of(new Grip(0, 0, 0, 0, -1, 0, GripKind.HOLE, 8, false)));
        grips.add(new Grip(21, 6, 0, 1, 0, 0, GripKind.BAR, 18, false));
        return new Shape(solids, null, null, null, null, null, false, grips);
    }

    /** The 1x2 plate with a bar up on a short arm off its front (88072): the bar stands at z 20 from 0 to 24. */
    private static Shape barUp() {
        List<Solid> solids = new java.util.ArrayList<>(List.of(Solid.box(-20, 0, -10, 20, 8, 10), Solid.box(-4, 0, 10, 4, 8, 17)));
        float[] c = circle(Mould.BAR_RADIUS, 16);
        for (int i = 1; i < c.length; i += 2) {
            c[i] += 20;                                         // (x, z) about the bar: moved to z 20
        }
        for (float y = 0; y < 24; y += 8) {
            solids.add(Solid.upright(y, y + 8, c));
        }
        List<Grip> grips = List.of(new Grip(0, 16, 20, 0, 1, 0, GripKind.BAR, 16, false));
        return new Shape(solids, null, null, null, null, null, false, grips);
    }

    /** A Technic brick {@code n} studs long (1 deep, a brick high): pin holes along z, 14 up, at these x. */
    private static Shape technic(int n, float... xs) {
        List<Joint> holes = new java.util.ArrayList<>();
        for (float x : xs) {
            holes.add(new Joint(x, 14, 0, 0, 0, 1, false));
        }
        return new Shape(null, null, null, null, holes, null, false);
    }

    /** A studless beam {@code n} holes long, lying flat along z: 20 high, 18 wide, round ends; holes upright. */
    private static Shape beam(int n) {
        float r = 9, end = (n - 1) * 10f;
        List<Float> xz = new java.util.ArrayList<>();
        int k = 8;
        for (int i = 0; i <= k; i++) {                           // the front end (+z), from +x round to -x
            double a = Math.PI * i / k;
            xz.add((float) (r * Math.cos(a)));
            xz.add((float) (end + r * Math.sin(a)));
        }
        for (int i = 0; i <= k; i++) {                           // the back end (-z), from -x round to +x
            double a = Math.PI + Math.PI * i / k;
            xz.add((float) (r * Math.cos(a)));
            xz.add((float) (-end + r * Math.sin(a)));
        }
        float[] o = new float[xz.size()];
        for (int i = 0; i < o.length; i++) {
            o[i] = xz.get(i);
        }
        List<Joint> holes = new java.util.ArrayList<>();
        for (int i = 0; i < n; i++) {
            holes.add(new Joint(0, 10, -end + i * 20, 0, 1, 0, false));
        }
        return new Shape(List.of(Solid.upright(0, 20, o)), List.of(), List.of(), new float[] {0, 10, 0}, holes, null, false);
    }

    /** A pin or axle along x from its middle: one letter per 20 long segment, P a pin's (round), A an axle's (a cross). */
    private static Shape shaft(String segs) {
        int n = segs.length();
        List<Joint> joints = new java.util.ArrayList<>();
        List<Solid> solids = new java.util.ArrayList<>();
        float x0 = -n * 10f;
        for (int i = 0; i < n; ) {
            char c = segs.charAt(i);
            int j = i;
            while (j < n && segs.charAt(j) == c) {
                j++;
            }
            float a = x0 + i * 20, b = x0 + j * 20;
            if (c == 'P') {
                solids.add(new Solid(a, b, circle(PIN_IN_HOLE, 16)));
            } else {
                solids.add(Solid.box(a, -2, -6, b, 2, 6));
                solids.add(Solid.box(a, -6, -2, b, 6, 2));
            }
            i = j;
        }
        for (int i = 0; i < n; i++) {
            joints.add(new Joint(x0 + 10 + i * 20, 0, 0, 1, 0, 0, segs.charAt(i) == 'A'));
        }
        return new Shape(solids, List.of(), List.of(), new float[] {0, 0, 0}, null, joints, false);
    }

    /**
     * A round joiner along x, {@code n} holes long, its holes along its axis ({@code cross}: axle holes), radius {@code r};
     * with flanges (radius {@code flange}) at its ends if above 0 (the bush). {@code alongZ}: LDraw has it along z.
     */
    private static Shape joiner(int n, boolean cross, float r, float flange, boolean alongZ) {
        float h = n * 10f;
        List<Solid> solids = new java.util.ArrayList<>();
        if (flange > 0) {
            solids.add(new Solid(-h, -h + 2, circle(flange, 16)));
            solids.add(new Solid(-h + 2, h - 2, circle(r, 16)));
            solids.add(new Solid(h - 2, h, circle(flange, 16)));
        } else {
            solids.add(new Solid(-h, h, circle(r, 16)));
        }
        List<Joint> holes = new java.util.ArrayList<>();
        for (int i = 0; i < n; i++) {
            holes.add(new Joint(-h + 10 + i * 20, 0, 0, 1, 0, 0, cross));
        }
        return new Shape(solids, List.of(), List.of(), new float[] {0, 0, 0}, holes, null, alongZ);
    }

    /** A circle's outline ((z, y) pairs about the axis), {@code n} sides, a side flat at the bottom. */
    private static float[] circle(float r, int n) {
        float[] o = new float[n * 2];
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * (i + 0.5) / n;
            o[2 * i] = (float) (r * Math.cos(a));
            o[2 * i + 1] = (float) (r * Math.sin(a));
        }
        return o;
    }

    /** Whether a piece's joints are given here by hand (the others' are read from its LDraw file). */
    public static boolean byHand(String key) {
        return SHAPES.containsKey(key);
    }

    public static @Nullable Shape of(String key) {
        Shape sh = SHAPES.get(key);
        return sh != null ? sh : AUTO.computeIfAbsent(key, MouldShapes::auto).orElse(null);
    }

    private static final Map<String, java.util.Optional<Shape>> AUTO = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * A part drawn from its LDraw geometry with no shape given here: its joints as the tool read them from the part's
     * LDraw primitives (studs, stud holes round its tubes or under its flat underside, Technic holes, clips).
     */
    private static java.util.Optional<Shape> auto(String key) {
        Meshes.Mesh m = Meshes.of(key);
        if (m == null || m.joints() == null) {
            return java.util.Optional.empty();
        }
        Meshes.Joints j = m.joints();
        List<Stud> studs = j.studs().stream().map(f -> new Stud(f[0], f[1], f[2], f[3], f[4], f[5])).toList();
        List<float[]> holes = j.holes().stream().map(f -> f[2] > 0.5f ? new float[] {f[0], f[1], f[2]} : new float[] {f[0], f[1]}).toList();
        List<Joint> technic = j.technic().stream().map(f -> new Joint(f[0], f[1], f[2], f[3], f[4], f[5], f[7] > 0.5f, f[6])).toList();
        List<Grip> clips = j.clips().stream().map(f -> new Grip(f[0], f[1], f[2], f[3], f[4], f[5], GripKind.CLIP, Mould.CLIP_WIDTH, false)).toList();
        // Pins and axles, bars and handles, bar holes, pivots (measured on the part's solid)
        List<Joint> shafts = j.shafts().stream().map(f -> new Joint(f[0], f[1], f[2], f[3], f[4], f[5], f[7] > 0.5f, f[6])).toList();
        List<Grip> grips = new java.util.ArrayList<>(clips);
        boolean plain = studs.isEmpty() && holes.isEmpty() && technic.isEmpty() && clips.isEmpty() && shafts.isEmpty() && j.bars().size() == 1 && dev.studworks.legacy.J21.first(j.bars())[7] > 2.5f;
        for (float[] f : j.bars()) {
            grips.add(new Grip(f[0], f[1], f[2], f[3], f[4], f[5], GripKind.BAR, f[6], !plain, Math.round(f[7])));
        }
        for (float[] f : j.barHoles()) {
            grips.add(new Grip(f[0], f[1], f[2], f[3], f[4], f[5], f[7] > 0.5f ? GripKind.THROUGH : GripKind.HOLE, f[6], false));
        }
        return java.util.Optional.of(new Shape(List.of(), studs, holes, new float[] {0, j.originY(), 0}, technic, shafts, false, grips, j.pivots()));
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

    /**
     * A curved slope {@code hw} half-wide and {@code hd} half-deep: its top outline ((z, y) pairs, front to back), and
     * its underside's cut-outs ({z0, z1, y} each: from z0 to z1 the underside is y up), as the real parts have under
     * their high ends so they sit over a step (from the LDraw files, after the user's question 2026-12-20). The solid
     * is cut where the underside steps, so each piece stays convex; a hole under each stud at its own height.
     */
    private static Shape curve(float hw, float originY, float[] top, float hd, float... cuts) {
        java.util.TreeSet<Float> edges = new java.util.TreeSet<>(List.of(-hd, hd));
        for (int i = 0; i < cuts.length; i += 3) {
            edges.add(cuts[i]);
            edges.add(cuts[i + 1]);
        }
        Float[] zs = edges.toArray(new Float[0]);
        List<Solid> solids = new java.util.ArrayList<>();
        for (int k = 0; k + 1 < zs.length; k++) {
            float za = zs[k], zb = zs[k + 1], bottom = bottomAt(cuts, (za + zb) / 2);
            List<Float> pr = new java.util.ArrayList<>(List.of(za, bottom, zb, bottom, zb, topAt(top, zb)));
            for (int i = 0; i < top.length; i += 2) {
                if (top[i] < zb - 0.01f && top[i] > za + 0.01f) {
                    pr.add(top[i]);
                    pr.add(top[i + 1]);
                }
            }
            pr.add(za);
            pr.add(topAt(top, za));
            float[] p = new float[pr.size()];
            for (int i = 0; i < p.length; i++) {
                p[i] = pr.get(i);
            }
            solids.add(new Solid(-hw, hw, p));
        }
        List<float[]> holes = new java.util.ArrayList<>();
        for (float x = -hw + 10; x < hw; x += 20) {
            for (float z = -hd + 10; z < hd; z += 20) {
                holes.add(new float[] {x, z, bottomAt(cuts, z)});
            }
        }
        return new Shape(solids, null, holes, new float[] {0, originY, 0});
    }

    /** How far up the underside is at z, by the cut-outs ({z0, z1, y} each). */
    private static float bottomAt(float[] cuts, float z) {
        for (int i = 0; i < cuts.length; i += 3) {
            if (z > Math.min(cuts[i], cuts[i + 1]) && z < Math.max(cuts[i], cuts[i + 1])) {
                return cuts[i + 2];
            }
        }
        return 0;
    }

    /** The top outline's height at z (its (z, y) pairs run front to back, z falling). */
    private static float topAt(float[] top, float z) {
        for (int i = 0; i + 3 < top.length; i += 2) {
            float z0 = top[i], z1 = top[i + 2];
            if (z <= z0 + 0.001f && z >= z1 - 0.001f) {
                return z0 == z1 ? top[i + 1] : top[i + 1] + (top[i + 3] - top[i + 1]) * (z - z0) / (z1 - z0);
            }
        }
        return z >= top[0] ? top[1] : top[top.length - 1];
    }

    /**
     * A plate-thick piece with an outline seen from above, given in LDraw's x, z about the footprint's middle
     * ({@code cx}, {@code cz}): studs where a stud fits inside, holes where the grid is inside.
     */
    private static Shape wedge(int w, int d, float[] ldrawXz, float cx, float cz) {
        return wedge(w, d, ldrawXz, cx, cz, true);
    }

    /** As {@link #wedge(int, int, float[], float, float)}, with the part's own studs (LDraw x, z pairs about the middle). */
    private static Shape wedge(int w, int d, float[] ldrawXz, float cx, float cz, float[] ldrawStuds) {
        Shape base = wedge(w, d, ldrawXz, cx, cz, false);
        List<Stud> studs = new java.util.ArrayList<>();
        for (int i = 0; i < ldrawStuds.length; i += 2) {
            studs.add(new Stud(ldrawStuds[i] - cx, 8, -(ldrawStuds[i + 1] - cz), 0, 1, 0));
        }
        return new Shape(base.solids(), studs, base.holes(), base.ldrawOrigin());
    }

    private static Shape wedge(int w, int d, float[] ldrawXz, float cx, float cz, boolean studded) {
        float[] xz = new float[ldrawXz.length];
        for (int i = 0; i < ldrawXz.length; i += 2) {
            xz[i] = ldrawXz[i] - cx;
            xz[i + 1] = -(ldrawXz[i + 1] - cz);                 // (LDraw's z is our -z)
        }
        List<Stud> studs = new java.util.ArrayList<>();
        List<float[]> holes = new java.util.ArrayList<>();
        for (int i = 0; i < w; i++) {
            for (int j = 0; j < d; j++) {
                float x = -w * 10 + 10 + i * 20, z = -d * 10 + 10 + j * 20;
                if (studded && inside(xz, x, z, 6)) {
                    studs.add(new Stud(x, 8, z, 0, 1, 0));
                }
                if (inside(xz, x, z, 2)) {
                    holes.add(new float[] {x, z});
                }
            }
        }
        return new Shape(List.of(Solid.upright(0, 8, xz)), studs, holes, new float[] {cx, 8, cz});
    }

    /** Whether (x, z) lies inside a convex outline at least {@code margin} from every edge. */
    private static boolean inside(float[] xz, float x, float z, float margin) {
        int n = xz.length / 2;
        float cx = 0, cz = 0;
        for (int i = 0; i < n; i++) {
            cx += xz[2 * i] / n;
            cz += xz[2 * i + 1] / n;
        }
        for (int i = 0; i < n; i++) {
            float ax = xz[2 * i], az = xz[2 * i + 1], bx = xz[(2 * i + 2) % (2 * n)], bz = xz[(2 * i + 3) % (2 * n)];
            float ex = bx - ax, ez = bz - az, len = (float) Math.hypot(ex, ez);
            if (len < 1e-4f) {
                continue;
            }
            float nx = ez / len, nz = -ex / len;                // a normal to the edge, turned to face the middle
            if ((cx - ax) * nx + (cz - az) * nz < 0) {
                nx = -nx;
                nz = -nz;
            }
            if ((x - ax) * nx + (z - az) * nz < margin) {
                return false;
            }
        }
        return true;
    }

    /** Points along a circle (LDraw x, z): centre, radius, from angle a0 to a1 (degrees, from +x toward +z), n steps. */
    private static float[] arc(float cx, float cz, float r, float a0, float a1, int n) {
        float[] out = new float[2 * (n + 1)];
        for (int k = 0; k <= n; k++) {
            double a = Math.toRadians(a0 + (a1 - a0) * k / n);
            out[2 * k] = cx + (float) (r * Math.cos(a));
            out[2 * k + 1] = cz + (float) (r * Math.sin(a));
        }
        return out;
    }

    private static float[] join(float[]... parts) {
        int n = 0;
        for (float[] p : parts) {
            n += p.length;
        }
        float[] out = new float[n];
        int at = 0;
        for (float[] p : parts) {
            System.arraycopy(p, 0, out, at, p.length);
            at += p.length;
        }
        return out;
    }

    /** A round plate, brick or tile of radius {@code r}, {@code h} high: studs where they fit inside the circle. */
    private static Shape round(float r, float h, boolean studded) {
        List<Stud> studs = new java.util.ArrayList<>();
        List<float[]> holes = new java.util.ArrayList<>();
        int n = Math.round(r / 10);
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                float x = -r + 10 + i * 20, z = -r + 10 + j * 20;
                if (studded && Math.hypot(x, z) <= r - 6) {
                    studs.add(new Stud(x, h, z, 0, 1, 0));
                }
                if (Math.hypot(x, z) <= r - 2) {
                    holes.add(new float[] {x, z});
                }
            }
        }
        return new Shape(List.of(Solid.cone(0, h, r, r)), studs, holes, null);
    }

    /** A bracket whose plate is {@code phw} half-wide with {@code plateStuds} studs, its flap {@code fhw} half-wide with a stud every 20. */
    private static Shape wideBracket(float phw, int plateStuds, float y0, float y1, List<Float> rows, float fhw) {
        List<Stud> studs = new java.util.ArrayList<>();
        for (int i = 0; i < plateStuds; i++) {
            studs.add(new Stud(-plateStuds * 10 + 10 + i * 20, 8, 0, 0, 1, 0));
        }
        for (float y : rows) {
            for (float x = -fhw + 10; x < fhw; x += 20) {
                studs.add(new Stud(x, y, 14, 0, 0, 1));
            }
        }
        List<float[]> holes = new java.util.ArrayList<>();
        for (float x = -phw + 10; x < phw; x += 20) {
            holes.add(new float[] {x, 0});
        }
        return new Shape(List.of(Solid.box(-phw, 0, -10, phw, 8, 10), Solid.box(-fhw, y0, 10, fhw, y1, 14)), studs, holes, null);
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
