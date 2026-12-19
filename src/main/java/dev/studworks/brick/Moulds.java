package dev.studworks.brick;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dev.studworks.brick.Mould.Kind;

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
            new Mould("87079", "tile_2x4", Kind.TILE, 4, 2, 1));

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
