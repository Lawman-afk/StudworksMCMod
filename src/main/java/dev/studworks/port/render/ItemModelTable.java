package dev.studworks.port.render;

import java.util.List;
import java.util.Map;

/**
 * Written by tools/backport/port.py from main's item model definitions (assets/&lt;ns&gt;/items): what this branch's
 * item models need from code ({@link ItemModels}). Not edited by hand.
 */
final class ItemModelTable {
    private ItemModelTable() {}

    /** Items tinted a constant colour, ARGB per tint index. */
    static final Map<String, int[]> TINTS = Map.ofEntries(
);

    /** The item properties the models' overrides read, and the items that have them. */
    static final Map<String, List<String>> PROPERTIES = Map.ofEntries(
);

    /** Fluid containers (buckets): their fluid tinted as the fluid is. */
    static final List<String> FLUID_CONTAINERS = List.of(
);
}
