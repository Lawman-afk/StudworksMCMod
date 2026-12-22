package dev.studworks.make;

import dev.studworks.registry.SWRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The Brick Bin's menu: the slot things go in by, the player's inventory, the synced materials. The stock itself comes
 * with the block's own updates. Taking pieces and getting a step's pieces arrive as menu button ids.
 */
public class BrickBinMenu extends AbstractContainerMenu {
    /** Taking a piece: this and what {@link #take} adds to it. */
    public static final int BUTTON_STEP = 1, TAKE = 1 << 20;
    public static final int INPUT_X = 7, INPUT_Y = 16, INVENTORY_X = 7, INVENTORY_Y = 151;

    /** The button that takes a stack of a piece, or {@code one}. */
    public static int take(int mould, int colour, boolean one) {
        return TAKE + (BrickBinBlockEntity.key(mould, colour) << 1 | (one ? 1 : 0));
    }

    private final BrickBinBlockEntity bin;
    private final ContainerData data;

    public BrickBinMenu(int containerId, Inventory playerInventory, BrickBinBlockEntity bin, ContainerData data) {
        super(SWRegistry.BIN_MENU.get(), containerId);
        this.bin = bin;
        this.data = data;
        addSlot(new BrickPressMenu.Rule(bin.inventory(), BrickBinBlockEntity.INPUT, INPUT_X + 1, INPUT_Y + 1));
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, INVENTORY_X + 1 + col * 18, INVENTORY_Y + 1 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, INVENTORY_X + 1 + col * 18, INVENTORY_Y + 59));
        }
        addDataSlots(data);
    }

    public static BrickBinMenu client(int containerId, Inventory playerInventory, FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        if (!(((Object) playerInventory.player.level().getBlockEntity(pos)) instanceof BrickBinBlockEntity bin)) {
            throw new IllegalStateException("No Brick Bin at " + pos);
        }
        return new BrickBinMenu(containerId, playerInventory, bin, new SimpleContainerData(Materials.SYNCED));
    }

    public BrickBinBlockEntity bin() {
        return bin;
    }

    public int plastic() {
        return data.get(0);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (!(((Object) player) instanceof ServerPlayer sp)) {
            return true;
        }
        if (id == BUTTON_STEP) {
            bin.giveStep(sp);
            return true;
        }
        if (id >= TAKE) {
            int key = id - TAKE >> 1;
            bin.take(sp, key >> 8, key & 0xFF, (id - TAKE & 1) == 1 ? 1 : 64);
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
        if (index == 0) {
            if (!moveItemStackTo(stack, 1, 37, true)) {
                return ItemStack.EMPTY;
            }
        } else if (!moveItemStackTo(stack, 0, 1, false)) {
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
        return Container.stillValidBlockEntity(bin, player);
    }
}
