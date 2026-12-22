package dev.studworks.make;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.Codec;

import dev.studworks.brick.Moulds;
import dev.studworks.brick.Palette;
import dev.studworks.brick.PieceItem;
import dev.studworks.instructions.BookData;
import dev.studworks.instructions.InstructionBook;
import dev.studworks.instructions.Instructions;
import dev.studworks.instructions.Library;
import dev.studworks.instructions.Model;
import dev.studworks.instructions.Planned;
import dev.studworks.registry.SWRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import dev.studworks.port.ValueInput;
import dev.studworks.port.ValueOutput;
import dev.studworks.port.transfer.ResourceHandler;
import dev.studworks.port.transfer.item.ItemResource;

/**
 * The Brick Bin (DESIGN §10): pieces kept by count (any number of each mould and colour), Plastic and dyes kept as
 * amounts. With an Instruction Book in use nearby, it hands out each step's pieces, making the ones it lacks in batches
 * from its materials (leftovers stay in it). A creative player takes anything from it, free.
 */
public class BrickBinBlockEntity extends BlockEntity implements MenuProvider {
    public static final int INPUT = 0;
    /** How near (blocks) a player must be to get a step's pieces from a bin. */
    /** How many chunks a bin reaches each way from its own: 1, the 3x3 chunks around it. */
    public static final int CHUNKS = 1;

    private final Materials materials = new Materials(this::changed);
    /** Pieces by (mould << 8 | colour). */
    private final Map<Integer, Integer> stock = new TreeMap<>();
    /** On a client: how often the stock has come from the server (a screen lays it out again then). */
    private int news;
    private final MachineInventory inventory = new MachineInventory(1, (slot, stack) -> accepts(stack), this::taken);
    private final AutomationView automation = new AutomationView(inventory, new int[] {INPUT}, new int[0]);

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return materials.get(index);
        }

        @Override
        public void set(int index, int value) {
            materials.set(index, value);
        }

        @Override
        public int getCount() {
            return Materials.SYNCED;
        }
    };

    public BrickBinBlockEntity(BlockPos pos, BlockState state) {
        super(SWRegistry.BIN_ENTITY.get(), pos, state);
    }

    public static int key(int mould, int colour) {
        return mould << 8 | colour;
    }

    private boolean accepts(ItemStack stack) {
        return stack.getItem() instanceof PieceItem || materials.accepts(stack);
    }

    /** Whatever is put in is taken in at once: pieces into the stock, Plastic and dyes as amounts. */
    private void taken(int slot) {
        if (level == null || level.isClientSide()) {
            return;
        }
        ItemStack in = inventory.getItem(INPUT);
        if (in.isEmpty()) {
            return;
        }
        if (((Object) in.getItem()) instanceof PieceItem piece) {
            stock.merge(key(piece.mould(), PieceItem.colour(in)), in.getCount(), Integer::sum);
            inventory.setItem(INPUT, ItemStack.EMPTY);
            changed();
        } else {
            ItemStack rest = materials.absorb(in);
            if (rest.getCount() != in.getCount()) {
                inventory.setItem(INPUT, rest);
            }
        }
    }

    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public int news() {
        return news;
    }

    public Map<Integer, Integer> stock() {
        return stock;
    }

    public Materials materials() {
        return materials;
    }

    public MachineInventory inventory() {
        return inventory;
    }

    public @Nullable ResourceHandler<ItemResource> itemsFor(@Nullable Direction side) {
        return side == null ? inventory : automation;
    }

    /** A player takes pieces: {@code count} of them (a creative player's are free and endless). */
    void take(ServerPlayer player, int mould, int colour, int count) {
        if (!Moulds.valid(mould) || !Palette.valid(colour) || count <= 0) {
            return;
        }
        int n = count;
        if (!player.getAbilities().instabuild) {
            int have = stock.getOrDefault(key(mould, colour), 0);
            n = Math.min(n, have);
            if (n <= 0) {
                return;
            }
            removeStock(mould, colour, n);
        }
        give(player, mould, colour, n);
    }

    private void removeStock(int mould, int colour, int n) {
        int k = key(mould, colour);
        int left = stock.getOrDefault(k, 0) - n;
        if (left > 0) {
            stock.put(k, left);
        } else {
            stock.remove(k);
        }
        changed();
    }

    private static void give(ServerPlayer player, int mould, int colour, int n) {
        while (n > 0) {
            int c = Math.min(n, 64);
            player.getInventory().placeItemBackInInventory(PieceItem.stack(mould, colour, c));
            n -= c;
        }
    }

    /**
     * Hands a player the pieces their Instruction Book's current step still needs (less what they carry already), from
     * the stock, making what's missing in batches from the materials. Says what's short if it can't.
     */
    public void giveStep(ServerPlayer player) {
        giveStep(player, this);
    }

    /** As {@link #giveStep(ServerPlayer)}, from {@code bin} (null: none near; a creative player still gets them). */
    public static void giveStep(ServerPlayer player, @Nullable BrickBinBlockEntity bin) {
        boolean free = player.getAbilities().instabuild;
        if (bin == null && !free) {
            player.displayClientMessage(Component.translatable("studworks.bin.none_near"), true);
            return;
        }
        ItemStack book = InstructionBook.active(player);
        if (book == null) {
            player.displayClientMessage(Component.translatable("studworks.bin.no_book"), true);
            return;
        }
        BookData d = InstructionBook.data(book);
        Instructions set = Library.of(player.level().getServer()).get(d.set());
        if (set == null) {
            return;
        }
        Map<Integer, Integer> need = new LinkedHashMap<>();
        for (Planned p : Model.left(player.level(), set, d.step(), d.base().get(), d.turns(), d.scale())) {
            if (p.known()) {
                need.merge(key(p.mould(), p.colour()), 1, Integer::sum);
            }
        }
        // Less what the player already carries.
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (((Object) s.getItem()) instanceof PieceItem piece) {
                need.computeIfPresent(key(piece.mould(), PieceItem.colour(s)), (k, v) -> v - s.getCount() > 0 ? v - s.getCount() : null);
            }
        }
        if (need.isEmpty()) {
            player.displayClientMessage(Component.translatable("studworks.bin.have_all"), true);
            return;
        }
        List<String> short_ = new ArrayList<>();
        int given = 0;
        for (Map.Entry<Integer, Integer> e : need.entrySet()) {
            int mould = e.getKey() >> 8, colour = e.getKey() & 0xFF, n = e.getValue();
            if (!free) {
                Map<Integer, Integer> stock = bin.stock;
                Materials materials = bin.materials;
                int have = stock.getOrDefault(e.getKey(), 0);
                if (have < n) {
                    int batches = (n - have + Making.BATCH - 1) / Making.BATCH;
                    int can = Math.min(batches, materials.batches(mould, colour));
                    if (can > 0) {
                        materials.use(mould, colour, can);
                        stock.merge(e.getKey(), can * Making.BATCH, Integer::sum);
                    }
                    if (can < batches) {
                        short_.add(materials.missing(mould, colour, batches - can));
                    }
                    have = stock.getOrDefault(e.getKey(), 0);
                }
                n = Math.min(n, have);
                if (n > 0) {
                    bin.removeStock(mould, colour, n);
                }
            }
            if (n > 0) {
                give(player, mould, colour, n);
                given += n;
            }
        }
        if (bin != null) {
            bin.changed();
        }
        if (!short_.isEmpty()) {
            player.sendSystemMessage(Component.translatable("studworks.bin.short", String.join("; ", short_)));
        } else {
            player.displayClientMessage(Component.translatable("studworks.bin.given", given), true);
        }
    }

    /**
     * The nearest bin a player is in reach of, or null: a bin reaches the 3x3 chunks around its own (its chunk the
     * middle; the user's choice), so the bins in reach are those in the player's chunk and the eight around it.
     */
    public static @Nullable BrickBinBlockEntity near(ServerPlayer player) {
        return near(player.level(), player.position());
    }

    /** The nearest bin whose 3x3 chunks hold the point, or null. */
    public static @Nullable BrickBinBlockEntity near(net.minecraft.world.level.Level level, net.minecraft.world.phys.Vec3 at) {
        BrickBinBlockEntity best = null;
        double bestD = Double.MAX_VALUE;
        int cx = net.minecraft.core.SectionPos.blockToSectionCoord(at.x), cz = net.minecraft.core.SectionPos.blockToSectionCoord(at.z);
        for (int dx = -CHUNKS; dx <= CHUNKS; dx++) {
            for (int dz = -CHUNKS; dz <= CHUNKS; dz++) {
                var chunk = level.getChunkSource().getChunkNow(cx + dx, cz + dz);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (((Object) be) instanceof BrickBinBlockEntity bin && !bin.isRemoved()) {
                        double d = bin.getBlockPos().distToCenterSqr(at);
                        if (d < bestD) {
                            bestD = d;
                            best = bin;
                        }
                    }
                }
            }
        }
        return best;
    }

    public void dropContents() {
        if (level == null) {
            return;
        }
        Containers.dropContents(level, worldPosition, inventory);
        for (Map.Entry<Integer, Integer> e : stock.entrySet()) {
            int n = e.getValue();
            while (n > 0) {
                int c = Math.min(n, 64);
                Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(),
                        PieceItem.stack(e.getKey() >> 8, e.getKey() & 0xFF, c));
                n -= c;
            }
        }
        materials.drop(level, worldPosition);
        stock.clear();
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.studworks.brick_bin");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new BrickBinMenu(containerId, playerInventory, this, data);
    }

    @Override
    public CompoundTag getUpdateTag() { net.minecraft.core.HolderLookup.Provider registries = dev.studworks.legacy.Regs.access();
        return saveWithoutMetadata();
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void saveAdditional(net.minecraft.nbt.CompoundTag tag_) { net.minecraft.core.HolderLookup.Provider registries_ = dev.studworks.legacy.Regs.access(); ValueOutput output = new ValueOutput(tag_, registries_);
        super.saveAdditional(output.tag());
        inventory.serialize(output.child("items"));
        materials.save(output.child("materials"));
        output.store("stock", Codec.unboundedMap(Codec.STRING, Codec.INT),
                stock.entrySet().stream().collect(java.util.stream.Collectors.toMap(e -> Integer.toString(e.getKey()), Map.Entry::getValue)));
    }

    @Override
    public void load(net.minecraft.nbt.CompoundTag tag_) { net.minecraft.core.HolderLookup.Provider registries_ = dev.studworks.legacy.Regs.access(); ValueInput input = new ValueInput(tag_, registries_);
        super.load(input.tag());
        inventory.deserialize(input.childOrEmpty("items"));
        materials.load(input.childOrEmpty("materials"));
        stock.clear();
        news++;
        input.read("stock", Codec.unboundedMap(Codec.STRING, Codec.INT)).ifPresent(m -> m.forEach((k, v) -> {
            try {
                int key = Integer.parseInt(k);
                if (Moulds.valid(key >> 8) && Palette.valid(key & 0xFF) && v > 0) {
                    stock.put(key, v);
                }
            } catch (NumberFormatException ignored) {
                // a broken entry: left out
            }
        }));
    }

        public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        dropContents();
    }

    /** (for the dye list on screens) */
    public static DyeColor[] dyes() {
        return DyeColor.values();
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
