package dev.studworks.make;

import dev.studworks.brick.Moulds;
import dev.studworks.brick.Palette;
import dev.studworks.registry.SWRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;

/**
 * The Brick Press's menu: the Plastic and dye inputs, the output, the player's inventory, and the synced materials and
 * choice. Choosing and making arrive as menu button ids.
 */
public class BrickPressMenu extends AbstractContainerMenu {
    public static final int BUTTON_MAKE = 0, BUTTON_MAKE_ALL = 1, BUTTON_COLOUR = 1000, BUTTON_MOULD = 2000;   // (the moulds last: there are ever more)
    // Slot frames (the item sits 1 px in), mirrored in tools/gui.py and client.BrickPressScreen.
    public static final int INPUT_X = 7, INPUT_Y = 16, OUTPUT_X = 151, OUTPUT_Y = 108, INVENTORY_X = 7, INVENTORY_Y = 150;

    private final BrickPressBlockEntity press;
    private final ContainerData data;

    public BrickPressMenu(int containerId, Inventory playerInventory, BrickPressBlockEntity press, ContainerData data) {
        super(SWRegistry.PRESS_MENU.get(), containerId);
        this.press = press;
        this.data = data;
        Container c = press.inventory();
        addSlot(new Rule(c, BrickPressBlockEntity.INPUT, INPUT_X + 1, INPUT_Y + 1));
        addSlot(new Rule(c, BrickPressBlockEntity.OUTPUT, OUTPUT_X + 1, OUTPUT_Y + 1));
        addPlayerSlots(playerInventory);
        addDataSlots(data);
    }

    private void addPlayerSlots(Inventory inv) {
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, col + row * 9 + 9, INVENTORY_X + 1 + col * 18, INVENTORY_Y + 1 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inv, col, INVENTORY_X + 1 + col * 18, INVENTORY_Y + 59));
        }
    }

    public static BrickPressMenu client(int containerId, Inventory playerInventory, FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        if (!(((Object) playerInventory.player.level().getBlockEntity(pos)) instanceof BrickPressBlockEntity press)) {
            throw new IllegalStateException("No Brick Press at " + pos);
        }
        return new BrickPressMenu(containerId, playerInventory, press, new SimpleContainerData(BrickPressBlockEntity.DATA_COUNT));
    }

    public int mould() {
        return dev.studworks.legacy.J21.clamp(data.get(BrickPressBlockEntity.DATA_MOULD), 0, Moulds.ALL.size() - 1);
    }

    public int colour() {
        return dev.studworks.legacy.J21.clamp(data.get(BrickPressBlockEntity.DATA_COLOUR), 0, Palette.ALL.size() - 1);
    }

    public int plastic() {
        return data.get(0);
    }

    public int dye(DyeColor d) {
        return data.get(1 + d.ordinal());
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == BUTTON_MAKE || id == BUTTON_MAKE_ALL) {
            return press.make(player, id == BUTTON_MAKE ? 1 : 64) > 0;
        }
        if (id >= BUTTON_MOULD && id < BUTTON_MOULD + Moulds.ALL.size()) {
            press.choose(id - BUTTON_MOULD, press.colour());
            return true;
        }
        if (id >= BUTTON_COLOUR && id < BUTTON_COLOUR + Palette.ALL.size()) {
            press.choose(press.mould(), id - BUTTON_COLOUR);
            return true;
        }
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        int own = BrickPressBlockEntity.SLOTS;
        if (index < own) {
            if (!moveItemStackTo(stack, own, own + 36, true)) {
                return ItemStack.EMPTY;
            }
        } else if (Making.isPlastic(stack) || Making.dye(stack) != null) {
            if (!moveItemStackTo(stack, BrickPressBlockEntity.INPUT, BrickPressBlockEntity.INPUT + 1, false)) {
                return ItemStack.EMPTY;
            }
        } else {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        return Container.stillValidBlockEntity(press, player);
    }

    /** A slot that keeps the block's rules (Plastic in one, dye in the other, nothing into the output). */
    static class Rule extends Slot {
        Rule(Container container, int index, int x, int y) {
            super(container, index, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return this.container.canPlaceItem(getContainerSlot(), stack);
        }
    }
}
