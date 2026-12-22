package dev.studworks.legacy.component;

/**
 * Minecraft 1.21's block entity data kept in its item (a capacitor bank's charge, a bomb's fuze): handed to the item as
 * the block drops (the loot function studworks:copy_components, dev.studworks.legacy.loot) and back to the block
 * entity as its item is placed (dev.studworks.legacy.mixin.BlockItemMixin). The port gives the mod's block entities that
 * have these methods this interface.
 */
public interface ImplicitComponents {
    void collectImplicitComponents(DataComponentMap.Builder components);

    void applyImplicitComponents(DataComponentInput components);
}
