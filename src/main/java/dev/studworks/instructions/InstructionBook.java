package dev.studworks.instructions;

import org.jspecify.annotations.Nullable;

import dev.studworks.registry.SWRegistry;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * The Instruction Book (DESIGN §6): holds one imported set and the step being built. Picking the file, placing the
 * base and turning the steps are done on the client (client.BookClient) and asked of the server by packet.
 */
public class InstructionBook extends Item {
    public InstructionBook(Properties properties) {
        super(properties);
    }

    public static BookData data(ItemStack stack) {
        BookData d = dev.studworks.legacy.component.Comps.get(stack, SWRegistry.BOOK.get());
        return d == null ? BookData.EMPTY : d;
    }

    @Override
    public Component getName(ItemStack stack) {
        BookData d = data(stack);
        return d.hasSet() ? Component.translatable("item.studworks.instruction_book.named", d.name()) : super.getName(stack);
    }

    /**
     * The book a player builds from: the first one with a placed base (off hand, then the hotbar, then the rest of the
     * inventory), or -1.
     */
    public static int activeSlot(Player player) {
        Inventory inv = player.getInventory();
        if (isActive(inv.getItem(Inventory.SLOT_OFFHAND))) {
            return Inventory.SLOT_OFFHAND;
        }
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (isActive(inv.getItem(i))) {
                return i;
            }
        }
        return -1;
    }

    public static @Nullable ItemStack active(Player player) {
        int slot = activeSlot(player);
        return slot < 0 ? null : player.getInventory().getItem(slot);
    }

    private static boolean isActive(ItemStack stack) {
        return stack.getItem() instanceof InstructionBook && data(stack).hasSet() && data(stack).base().isPresent();
    }
}
