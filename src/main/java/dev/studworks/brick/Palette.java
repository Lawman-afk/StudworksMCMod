package dev.studworks.brick;

import java.util.List;

/**
 * The colours pieces come in (DESIGN §4), each with its LDraw colour code for imports. The first ten; the full palette
 * (about 60, transparent ones too) comes with the Brick Press. A colour's index is what pieces store, so new colours are
 * only ever added at the end.
 */
public final class Palette {
    public record Colour(String key, int ldraw, int rgb) {}

    public static final List<Colour> ALL = List.of(
            new Colour("white", 15, 0xF4F4F4),
            new Colour("black", 0, 0x1B2A34),
            new Colour("red", 4, 0xC91A09),
            new Colour("blue", 1, 0x0055BF),
            new Colour("yellow", 14, 0xF2CD37),
            new Colour("green", 2, 0x237841),
            new Colour("light_grey", 71, 0xA0A5A9),
            new Colour("dark_grey", 72, 0x6C6E68),
            new Colour("tan", 19, 0xE4CD9E),
            new Colour("reddish_brown", 70, 0x582A12));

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
}
