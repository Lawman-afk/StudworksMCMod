package dev.studworks.make;

import org.jspecify.annotations.Nullable;

import dev.studworks.brick.Moulds;
import dev.studworks.brick.Palette;
import dev.studworks.brick.PieceItem;
import dev.studworks.registry.SWRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import dev.studworks.port.ValueInput;
import dev.studworks.port.ValueOutput;
import dev.studworks.port.transfer.ResourceHandler;
import dev.studworks.port.transfer.item.ItemResource;

/**
 * The Brick Press (DESIGN §9): Plastic and dyes in (taken in as amounts at once), a mould and a colour chosen in its
 * screen, batches of 10 pieces out. Hoppers and pipes put Plastic and dyes in and take pieces out.
 */
public class BrickPressBlockEntity extends BlockEntity implements MenuProvider {
    /** One input (Plastic or any dye, taken in at once and shown as meters: after the user's look), the output. */
    public static final int INPUT = 0, OUTPUT = 1, SLOTS = 2;
    /** Synced values: the materials, then the chosen mould and colour. */
    public static final int DATA_MOULD = Materials.SYNCED, DATA_COLOUR = Materials.SYNCED + 1, DATA_COUNT = Materials.SYNCED + 2;

    private final Materials materials = new Materials(this::setChanged);
    private final MachineInventory inventory = new MachineInventory(SLOTS, this::valid, this::changed);
    private final AutomationView automation = new AutomationView(inventory, new int[] {INPUT}, new int[] {OUTPUT});
    private int mould = Moulds.byPart("3001");
    private int colour = 2;

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return index == DATA_MOULD ? mould : index == DATA_COLOUR ? colour : materials.get(index);
        }

        @Override
        public void set(int index, int value) {
            if (index == DATA_MOULD) {
                mould = value;
            } else if (index == DATA_COLOUR) {
                colour = value;
            } else {
                materials.set(index, value);
            }
        }

        @Override
        public int getCount() {
            return DATA_COUNT;
        }
    };

    public BrickPressBlockEntity(BlockPos pos, BlockState state) {
        super(SWRegistry.PRESS_ENTITY.get(), pos, state);
    }

    private boolean valid(int slot, ItemStack stack) {
        return slot == INPUT && materials.accepts(stack);
    }

    /** Plastic and dye put in the input are taken in at once (as far as the meters have room). */
    private void changed(int slot) {
        if (level != null && !level.isClientSide() && slot == INPUT) {
            ItemStack in = inventory.getItem(slot);
            if (!in.isEmpty()) {
                ItemStack rest = materials.absorb(in);
                if (rest.getCount() != in.getCount()) {
                    inventory.setItem(slot, rest);
                }
            }
        }
        setChanged();
    }

    public MachineInventory inventory() {
        return inventory;
    }

    public Materials materials() {
        return materials;
    }

    public @Nullable ResourceHandler<ItemResource> itemsFor(@Nullable Direction side) {
        return side == null ? inventory : automation;
    }

    public int mould() {
        return mould;
    }

    public int colour() {
        return colour;
    }

    void choose(int mould, int colour) {
        if (Moulds.valid(mould) && Palette.valid(colour)) {
            this.mould = mould;
            this.colour = colour;
            setChanged();
        }
    }

    /**
     * Makes up to {@code batches} batches of the chosen piece into the output, as far as the materials and the output's
     * room go (a creative player's are free). Returns how many were made.
     */
    int make(Player player, int batches) {
        ItemStack out = inventory.getItem(OUTPUT);
        ItemStack piece = PieceItem.stack(mould, colour, 1);
        if (!out.isEmpty() && !ItemStack.isSameItemSameTags(out, piece)) {
            return 0;
        }
        int room = (piece.getMaxStackSize() - out.getCount()) / Making.BATCH;
        boolean free = player.getAbilities().instabuild;
        int n = Math.min(batches, room);
        if (!free) {
            n = Math.min(n, materials.batches(mould, colour));
        }
        if (n <= 0) {
            if (!free && materials.batches(mould, colour) == 0) {
                player.displayClientMessage(Component.translatable("studworks.press.short", materials.missing(mould, colour, 1)), true);
            }
            return 0;
        }
        if (!free) {
            materials.use(mould, colour, n);
        }
        inventory.setItem(OUTPUT, piece.copyWithCount(out.getCount() + n * Making.BATCH));
        return n;
    }

    public void dropContents() {
        if (level != null) {
            Containers.dropContents(level, worldPosition, inventory);
            materials.drop(level, worldPosition);
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.studworks.brick_press");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new BrickPressMenu(containerId, playerInventory, this, data);
    }

    @Override
    protected void saveAdditional(net.minecraft.nbt.CompoundTag tag_) { net.minecraft.core.HolderLookup.Provider registries_ = dev.studworks.legacy.Regs.access(); ValueOutput output = new ValueOutput(tag_, registries_);
        super.saveAdditional(output.tag());
        inventory.serialize(output.child("items"));
        materials.save(output.child("materials"));
        output.putInt("mould", mould);
        output.putInt("colour", colour);
    }

    @Override
    public void load(net.minecraft.nbt.CompoundTag tag_) { net.minecraft.core.HolderLookup.Provider registries_ = dev.studworks.legacy.Regs.access(); ValueInput input = new ValueInput(tag_, registries_);
        super.load(input.tag());
        inventory.deserialize(input.childOrEmpty("items"));
        materials.load(input.childOrEmpty("materials"));
        mould = dev.studworks.legacy.J21.clamp(input.getIntOr("mould", mould), 0, Moulds.ALL.size() - 1);
        colour = dev.studworks.legacy.J21.clamp(input.getIntOr("colour", colour), 0, Palette.ALL.size() - 1);
    }

        public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        dropContents();
    }

    private boolean unloading_;

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        this.unloading_ = true;
    }

    @Override
    public void setRemoved() {
        if (!this.unloading_ && this.level != null && !this.level.isClientSide()
                && !this.level.getBlockState(this.worldPosition).is(this.getBlockState().getBlock())) {
            preRemoveSideEffects(this.worldPosition, this.getBlockState());
        }
        super.setRemoved();
    }
}
