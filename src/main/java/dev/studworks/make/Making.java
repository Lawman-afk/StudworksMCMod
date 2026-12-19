package dev.studworks.make;

import java.util.ArrayList;
import java.util.List;

import dev.studworks.Studworks;
import dev.studworks.brick.Mould;
import dev.studworks.brick.Moulds;
import dev.studworks.brick.Palette;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * What making pieces costs (DESIGN §9), the same for the Brick Press and the Brick Bin:
 * <ul>
 * <li>A batch is 10 pieces of one mould in one colour.</li>
 * <li>Plastic: 1 for a batch of anything up to a 2x4 brick's size, more for bigger moulds, by their size (a 2x4 brick
 * is 24 stud-plates: a mould costs its stud-plates / 24, rounded up).</li>
 * <li>Colour: each palette colour is a mix of one to three dyes (worked out once from the dyes' own colours: the mix
 * whose average is nearest the colour); a batch takes one dye unit of each dye in its mix, and one dye item gives
 * {@link #UNITS_PER_DYE} units.</li>
 * </ul>
 */
public final class Making {
    public static final int BATCH = 10;
    public static final int UNITS_PER_DYE = 4;
    /** What counts as Plastic: the mod's own and other mods' plastics (data/studworks/tags/item/plastic.json). */
    public static final TagKey<Item> PLASTIC = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(Studworks.MODID, "plastic"));

    /** Each palette colour's dyes (one entry per dye unit a batch takes). */
    private static final List<List<DyeColor>> MIXES = new ArrayList<>();

    static {
        DyeColor[] dyes = DyeColor.values();
        for (Palette.Colour c : Palette.ALL) {
            List<DyeColor> best = List.of(DyeColor.WHITE);
            double bestD = Double.MAX_VALUE;
            // One dye, two, or three (with repeats): the mix nearest the colour, fewer dyes winning near-ties.
            for (int a = 0; a < dyes.length; a++) {
                for (int b = a; b <= dyes.length; b++) {
                    for (int d = b; d <= dyes.length; d++) {
                        List<DyeColor> mix = new ArrayList<>(3);
                        mix.add(dyes[a]);
                        if (b < dyes.length) {
                            mix.add(dyes[b]);
                        }
                        if (d < dyes.length && b < dyes.length) {
                            mix.add(dyes[d]);
                        }
                        if (b == dyes.length && d != dyes.length) {
                            continue;
                        }
                        double dist = distance(average(mix), c.rgb()) * (1 + 0.04 * (mix.size() - 1));
                        if (dist < bestD) {
                            bestD = dist;
                            best = List.copyOf(mix);
                        }
                    }
                }
            }
            MIXES.add(best);
        }
    }

    private Making() {}

    /** The dyes a batch of this colour takes (one unit each). */
    public static List<DyeColor> mix(int colour) {
        return MIXES.get(Palette.valid(colour) ? colour : 0);
    }

    /** Plastic for a batch of this mould. */
    public static int plastic(int mould) {
        Mould m = Moulds.get(mould);
        return Math.max(1, (m.width() * m.depth() * m.plates() + 23) / 24);
    }

    public static boolean isPlastic(ItemStack stack) {
        return stack.is(PLASTIC);
    }

    /** The dye an item is, or null. */
    public static DyeColor dye(ItemStack stack) {
        return stack.isEmpty() ? null : DyeColor.getColor(stack);
    }

    private static int average(List<DyeColor> mix) {
        int r = 0, g = 0, b = 0;
        for (DyeColor d : mix) {
            int c = d.getTextureDiffuseColor();
            r += (c >> 16) & 0xFF;
            g += (c >> 8) & 0xFF;
            b += c & 0xFF;
        }
        int n = mix.size();
        return (r / n) << 16 | (g / n) << 8 | (b / n);
    }

    private static double distance(int a, int b) {
        int dr = ((a >> 16) & 0xFF) - ((b >> 16) & 0xFF), dg = ((a >> 8) & 0xFF) - ((b >> 8) & 0xFF), db = (a & 0xFF) - (b & 0xFF);
        double rm = (((a >> 16) & 0xFF) + ((b >> 16) & 0xFF)) / 2.0;
        return Math.sqrt((2 + rm / 256) * dr * dr + 4 * dg * dg + (2 + (255 - rm) / 256) * db * db);
    }
}
