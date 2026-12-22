package dev.studworks.brick;

import java.util.List;

/**
 * The colours pieces come in (DESIGN §4), each with its LDraw colour code for imports: the solid colours of current and
 * classic sets, and the transparent ones (drawn see-through). A colour's index is what pieces store, so new colours are
 * only ever added at the end.
 */
public final class Palette {
    /** Every amount {@link Colour#opacity} gives a transparent colour: each has its texture, plastic_trans_(amount). */
    public static final List<Integer> OPACITIES = List.of(85, 115, 140, 150, 160, 175, 190);

    public record Colour(String key, int ldraw, int rgb, boolean transparent) {
        Colour(String key, int ldraw, int rgb) {
            this(key, ldraw, rgb, false);
        }

        /**
         * How much light the plastic stops (0..255): solid colours all of it; see-through ones as the real plastic,
         * from trans-clear's glass to trans-dark-blue's and smoke's deep tint (after the user's look, 2026-12-21: one
         * milky amount for every colour).
         */
        public int opacity() {                                  // (one of OPACITIES)
            if (!transparent) {
                return 255;
            }
            return switch (ldraw) {
                case 47 -> 85;                                  // clear
                case 41 -> 115;                                 // light blue
                case 46, 35 -> 140;                             // yellow, bright green
                case 57 -> 160;                                 // orange
                case 36, 34 -> 175;                             // red, green
                case 33, 40 -> 190;                             // dark blue, smoke (black)
                default -> 150;
            };
        }
    }

    public static final List<Colour> ALL = List.of(
            // The first ten (their indices are stored in worlds: never reorder).
            new Colour("white", 15, 0xF4F4F4),
            new Colour("black", 0, 0x1B2A34),
            new Colour("red", 4, 0xC91A09),
            new Colour("blue", 1, 0x0055BF),
            new Colour("yellow", 14, 0xF2CD37),
            new Colour("green", 2, 0x237841),
            new Colour("light_grey", 71, 0xA0A5A9),
            new Colour("dark_grey", 72, 0x6C6E68),
            new Colour("tan", 19, 0xE4CD9E),
            new Colour("reddish_brown", 70, 0x582A12),
            // The rest of the solid palette.
            new Colour("orange", 25, 0xFE8A18),
            new Colour("lime", 27, 0xBBE90B),
            new Colour("dark_tan", 28, 0x958A73),
            new Colour("dark_red", 320, 0x720E0F),
            new Colour("dark_blue", 272, 0x0A3463),
            new Colour("dark_green", 288, 0x184632),
            new Colour("dark_brown", 308, 0x352100),
            new Colour("medium_blue", 73, 0x5A93DB),
            new Colour("bright_green", 10, 0x4B9F4A),
            new Colour("dark_azure", 321, 0x078BC9),
            new Colour("medium_azure", 322, 0x36AEBF),
            new Colour("light_aqua", 323, 0xADC3C0),
            new Colour("sand_green", 378, 0xA0BCAC),
            new Colour("sand_blue", 379, 0x6074A1),
            new Colour("olive_green", 330, 0x9B9A5A),
            new Colour("yellowish_green", 326, 0xDFEEA5),
            new Colour("bright_light_orange", 191, 0xF8BB3D),
            new Colour("bright_light_yellow", 226, 0xFFF03A),
            new Colour("bright_light_blue", 212, 0x9FC3E9),
            new Colour("medium_orange", 462, 0xFFA70B),
            new Colour("dark_orange", 484, 0xA95500),
            new Colour("nougat", 92, 0xD09168),
            new Colour("medium_nougat", 84, 0xAA7D55),
            new Colour("light_nougat", 78, 0xF6D7B3),
            new Colour("dark_pink", 5, 0xC870A0),
            new Colour("bright_pink", 29, 0xE4ADC8),
            new Colour("coral", 353, 0xFF6D77),
            new Colour("magenta", 26, 0x923978),
            new Colour("dark_purple", 85, 0x3F3691),
            new Colour("medium_lavender", 30, 0xAC78BA),
            new Colour("lavender", 31, 0xE1D5ED),
            new Colour("sand_red", 335, 0xD67572),
            new Colour("dark_turquoise", 3, 0x008F9B),
            new Colour("light_grey_classic", 7, 0x9BA19D),
            new Colour("dark_grey_classic", 8, 0x6D6E5C),
            new Colour("brown", 6, 0x583927),
            new Colour("very_light_grey", 503, 0xE6E3DA),
            new Colour("earth_orange", 366, 0xFA9C1C),
            new Colour("light_brown", 86, 0x7C503A),
            new Colour("royal_blue", 89, 0x4C61DB),
            new Colour("light_blue", 9, 0xB4D2E3),
            new Colour("medium_green", 74, 0x73DCA1),
            new Colour("light_pink", 77, 0xFECCCF),
            new Colour("salmon", 12, 0xF2705E),
            new Colour("purple", 22, 0x81007B),
            // Transparent.
            new Colour("trans_clear", 47, 0xFCFCFC, true),
            new Colour("trans_red", 36, 0xC91A09, true),
            new Colour("trans_dark_blue", 33, 0x0020A0, true),
            new Colour("trans_light_blue", 43, 0xAEEFEC, true),
            new Colour("trans_green", 34, 0x237841, true),
            new Colour("trans_bright_green", 35, 0x56E646, true),
            new Colour("trans_yellow", 46, 0xF5CD2F, true),
            new Colour("trans_orange", 57, 0xF08F1C, true),
            new Colour("trans_black", 40, 0x635F52, true));

    private Palette() {}

    public static Colour get(int index) {
        return ALL.get(valid(index) ? index : 0);
    }

    public static boolean valid(int index) {
        return index >= 0 && index < ALL.size();
    }

    /** The colour for an LDraw code, or -1. */
    public static int byLdraw(int code) {
        for (int i = 0; i < ALL.size(); i++) {
            if (ALL.get(i).ldraw() == code) {
                return i;
            }
        }
        return -1;
    }

    /** The palette colour nearest to an RGB colour (for colours a file names that the palette lacks). */
    public static int nearest(int rgb, boolean transparent) {
        int best = 0;
        long bestD = Long.MAX_VALUE;
        for (int i = 0; i < ALL.size(); i++) {
            Colour c = ALL.get(i);
            if (c.transparent() != transparent) {
                continue;
            }
            int dr = ((c.rgb() >> 16) & 0xFF) - ((rgb >> 16) & 0xFF), dg = ((c.rgb() >> 8) & 0xFF) - ((rgb >> 8) & 0xFF), db = (c.rgb() & 0xFF) - (rgb & 0xFF);
            long d = 2L * dr * dr + 4L * dg * dg + 3L * db * db;
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return best;
    }
}
