package dev.studworks.brick;

import dev.studworks.registry.SWRegistry;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * A piece in hand: one item per mould, its colour on the stack (DESIGN §4: a piece is a mould and a colour). Placing
 * and taking are done by the client's aim and a packet (client.Placing), not by the item's own use.
 */
public class PieceItem extends Item {
    private final int mould;

    public PieceItem(int mould, Properties properties) {
        super(properties);
        this.mould = mould;
    }

    public int mould() {
        return mould;
    }

    public static int colour(ItemStack stack) {
        Integer c = dev.studworks.legacy.component.Comps.get(stack, SWRegistry.COLOUR.get());
        return c != null && Palette.valid(c) ? c : 0;
    }

    public static ItemStack stack(int mould, int colour, int count) {
        ItemStack stack = new ItemStack(SWRegistry.PIECES.get(mould).get(), count);
        dev.studworks.legacy.component.Comps.set(stack, SWRegistry.COLOUR.get(), colour);
        return stack;
    }

    @Override
    public Component getName(ItemStack stack) {
        Mould m = Moulds.get(mould);
        return Component.translatable("item.studworks.piece", Component.translatable("colour.studworks." + Palette.get(colour(stack)).key()),
                Component.translatable("mould.studworks." + m.key()));
    }
}
