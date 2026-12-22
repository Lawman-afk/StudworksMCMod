package dev.studworks.make;

import java.util.ArrayList;
import java.util.List;

import dev.studworks.Studworks;
import dev.studworks.brick.Mould;
import dev.studworks.brick.Moulds;
import dev.studworks.brick.Palette;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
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
 * <li>Colour: each palette colour is a mix of one to three dyes, the ones a player would reach for
 * ({@link #RECIPES}); a batch takes one dye unit of each dye in its mix, and one dye item gives
 * {@link #UNITS_PER_DYE} units.</li>
 * </ul>
 */
public final class Making {
    public static final int BATCH = 10;
    public static final int UNITS_PER_DYE = 4;
    /** What counts as Plastic: the mod's own and other mods' plastics (data/studworks/tags/item/plastic.json). */
    public static final TagKey<Item> PLASTIC = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(Studworks.MODID, "plastic"));

    /** Each palette colour's dyes (one entry per dye unit a batch takes). */
    private static final List<List<DyeColor>> MIXES = new ArrayList<>();

    /**
     * Each palette colour's recipe, by name: the dyes a player would reach for (a colour's own dye, darkened with black,
     * lightened with white or light grey, nudged with a neighbouring dye), never dyes that only happen to average out to
     * it (the user, 2026-12-20: why does dark grey need greens?). The bricks keep their own colours either way.
     */
    private static final java.util.Map<String, String> RECIPES = java.util.Map.ofEntries(
            java.util.Map.entry("white", "white"), java.util.Map.entry("black", "black"), java.util.Map.entry("red", "red"),
            java.util.Map.entry("blue", "blue"), java.util.Map.entry("yellow", "yellow"), java.util.Map.entry("green", "green"),
            java.util.Map.entry("light_grey", "light_gray"), java.util.Map.entry("dark_grey", "gray"),
            java.util.Map.entry("tan", "yellow brown white"), java.util.Map.entry("reddish_brown", "brown red"),
            java.util.Map.entry("orange", "orange"), java.util.Map.entry("lime", "lime"),
            java.util.Map.entry("dark_tan", "brown light_gray"), java.util.Map.entry("dark_red", "red black"),
            java.util.Map.entry("dark_blue", "blue black"), java.util.Map.entry("dark_green", "green black"),
            java.util.Map.entry("dark_brown", "brown black"), java.util.Map.entry("medium_blue", "blue light_blue"),
            java.util.Map.entry("bright_green", "green lime"), java.util.Map.entry("dark_azure", "light_blue cyan"),
            java.util.Map.entry("medium_azure", "cyan light_blue white"), java.util.Map.entry("light_aqua", "cyan white white"),
            java.util.Map.entry("sand_green", "green light_gray"), java.util.Map.entry("sand_blue", "blue light_gray"),
            java.util.Map.entry("olive_green", "green yellow gray"), java.util.Map.entry("yellowish_green", "lime yellow white"),
            java.util.Map.entry("bright_light_orange", "orange yellow yellow"), java.util.Map.entry("bright_light_yellow", "yellow white"),
            java.util.Map.entry("bright_light_blue", "light_blue white"), java.util.Map.entry("medium_orange", "orange orange yellow"),
            java.util.Map.entry("dark_orange", "orange brown"), java.util.Map.entry("nougat", "orange pink brown"),
            java.util.Map.entry("medium_nougat", "brown orange white"), java.util.Map.entry("light_nougat", "orange white white"),
            java.util.Map.entry("dark_pink", "pink magenta"), java.util.Map.entry("bright_pink", "pink white"),
            java.util.Map.entry("coral", "red pink orange"), java.util.Map.entry("magenta", "magenta"),
            java.util.Map.entry("dark_purple", "purple blue"), java.util.Map.entry("medium_lavender", "purple white"),
            java.util.Map.entry("lavender", "purple white white"), java.util.Map.entry("sand_red", "red light_gray"),
            java.util.Map.entry("dark_turquoise", "cyan"), java.util.Map.entry("light_grey_classic", "light_gray"),
            java.util.Map.entry("dark_grey_classic", "gray"), java.util.Map.entry("brown", "brown"),
            java.util.Map.entry("very_light_grey", "white light_gray"), java.util.Map.entry("earth_orange", "orange yellow brown"),
            java.util.Map.entry("light_brown", "brown orange"), java.util.Map.entry("royal_blue", "blue blue purple"),
            java.util.Map.entry("light_blue", "light_blue white white"), java.util.Map.entry("medium_green", "lime cyan white"),
            java.util.Map.entry("light_pink", "pink white white"), java.util.Map.entry("salmon", "pink orange"),
            java.util.Map.entry("purple", "purple"), java.util.Map.entry("trans_clear", "white"), java.util.Map.entry("trans_red", "red"),
            java.util.Map.entry("trans_dark_blue", "blue"), java.util.Map.entry("trans_light_blue", "cyan white"),
            java.util.Map.entry("trans_green", "green"), java.util.Map.entry("trans_bright_green", "lime"),
            java.util.Map.entry("trans_yellow", "yellow"), java.util.Map.entry("trans_orange", "orange"),
            java.util.Map.entry("trans_black", "gray black"));

    static {
        for (Palette.Colour c : Palette.ALL) {
            String recipe = RECIPES.get(c.key());
            if (recipe == null) {
                throw new IllegalStateException("No dye recipe for palette colour " + c.key());
            }
            List<DyeColor> mix = new ArrayList<>(3);
            for (String dye : recipe.split(" ")) {
                DyeColor d = DyeColor.byName(dye, null);
                if (d == null) {
                    throw new IllegalStateException("Unknown dye " + dye + " in the recipe for " + c.key());
                }
                mix.add(d);
            }
            MIXES.add(List.copyOf(mix));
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
}
