package dev.studworks.brick;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import dev.studworks.registry.SWRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.model.data.ModelData;
import net.neoforged.neoforge.model.data.ModelProperty;

/**
 * A brick cell (DESIGN §8): the pieces that start in this block, and the cells whose pieces reach into it (its
 * "owners", this cell among them when it owns any). Its shape, for walking and aiming, is the pieces' bodies within
 * the block, worked out once and kept until a piece here changes.
 */
public class BrickCellBlockEntity extends BlockEntity {
    /** The pieces this cell draws, for its model. */
    public static final ModelProperty<List<Piece>> PIECES = new ModelProperty<>();
    /** Bodies of other cells' pieces just over this cell's pieces (in blocks from this cell), whose studs they hide. */
    public static final ModelProperty<List<AABB>> COVERS = new ModelProperty<>();

    private final List<Piece> pieces = new ArrayList<>();
    /** Offsets from this cell to each cell owning a piece that reaches in here. */
    private final Set<BlockPos> owners = new LinkedHashSet<>();
    private @Nullable VoxelShape shape;
    private ModelData modelData = ModelData.EMPTY;

    public BrickCellBlockEntity(BlockPos pos, BlockState state) {
        super(SWRegistry.CELL_ENTITY.get(), pos, state);
    }

    public List<Piece> pieces() {
        return pieces;
    }

    /** The cells (absolute) whose pieces reach into this one. */
    public List<BlockPos> owners() {
        List<BlockPos> out = new ArrayList<>(owners.size());
        for (BlockPos o : owners) {
            out.add(worldPosition.offset(o));
        }
        return out;
    }

    public boolean isEmpty() {
        return pieces.isEmpty() && owners.isEmpty();
    }

    void addPiece(Piece piece) {
        pieces.add(piece);
        changed();
    }

    Piece removePiece(int index) {
        Piece p = pieces.remove(index);
        changed();
        return p;
    }

    void addOwner(BlockPos owner) {
        if (owners.add(owner.subtract(worldPosition).immutable())) {
            invalidateShape();
            setChanged();
        }
    }

    void removeOwner(BlockPos owner) {
        if (owners.remove(owner.subtract(worldPosition))) {
            invalidateShape();
            setChanged();
        }
    }

    private void changed() {
        invalidateShape();
        modelData = ModelData.EMPTY;
        setChanged();
    }

    public void invalidateShape() {
        shape = null;
    }

    /** The pieces' bodies within this block, from every owner's pieces. */
    public VoxelShape shape(BlockGetter level) {
        VoxelShape s = shape;
        if (s == null) {
            // A cell of a large curved piece (a half cone's side) can still be many boxes on the fine grid: then built
            // again on a coarser one (an eighth of a block across, four LDU up), so flying near it stays smooth.
            boolean[] mesh = new boolean[1];
            s = build(level, 16, 2, mesh);
            if (mesh[0] && s.toAabbs().size() > 64) {
                s = build(level, 8, 4, mesh);
            }
            shape = s;
        }
        return s;
    }

    private VoxelShape build(BlockGetter level, int across, int upLdu, boolean[] anyMesh) {
        AABB cell = new AABB(0, 0, 0, 1, 1, 1);
        java.util.Set<AABB> parts = new java.util.LinkedHashSet<>();
        for (BlockPos o : owners) {
            List<Piece> list = o.equals(BlockPos.ZERO) ? pieces
                    : level.getBlockEntity(worldPosition.offset(o)) instanceof BrickCellBlockEntity owner ? owner.pieces : List.of();
            for (Piece p : list) {
                boolean square = p.square();
                // A piece drawn from its LDraw file has boxes edged anywhere: snapped like a turned piece's, and its
                // heights to two LDU, the cell's shape stays a few boxes (236 had made flying near them lag; 2026-12-22).
                boolean mesh = Meshes.of(p.shape().key()) != null;
                anyMesh[0] |= mesh;
                for (AABB b : p.bodyBoxes()) {
                    AABB box = b.move(o.getX(), o.getY(), o.getZ());
                    if (box.intersects(cell)) {
                        AABB in = box.intersect(cell);
                        if (mesh) {
                            double hy = (double) upLdu / p.lduPerBlock();
                            in = new AABB(Math.floor(in.minX * across) / across, Math.floor(in.minY / hy) * hy, Math.floor(in.minZ * across) / across,
                                    Math.ceil(in.maxX * across) / across, Math.ceil(in.maxY / hy) * hy, Math.ceil(in.maxZ * across) / across);
                            in = in.intersect(cell);
                        } else if (!square) {
                            // A turned piece's slices, on a sixteenth-of-a-block grid across: few distinct edges, so
                            // the joined shape stays small and quick to build and to collide with.
                            in = new AABB(Math.floor(in.minX * 16) / 16, in.minY, Math.floor(in.minZ * 16) / 16,
                                    Math.ceil(in.maxX * 16) / 16, in.maxY, Math.ceil(in.maxZ * 16) / 16);
                        }
                        if (in.getXsize() > 1e-6 && in.getYsize() > 1e-6 && in.getZsize() > 1e-6) {
                            parts.add(in);
                        }
                    }
                }
            }
        }
        if (parts.isEmpty()) {
            return Shapes.empty();
        }
        // Joined unoptimised and tidied once (joining one by one tidies every step: slow with many slices).
        VoxelShape joined = Shapes.empty();
        for (AABB part : parts) {
            joined = Shapes.joinUnoptimized(joined, Shapes.create(part), net.minecraft.world.phys.shapes.BooleanOp.OR);
        }
        return joined.optimize();
    }

    @Override
    public ModelData getModelData() {
        if (modelData == ModelData.EMPTY && !pieces.isEmpty()) {
            modelData = ModelData.builder().with(PIECES, List.copyOf(pieces)).with(COVERS, covers()).build();
        }
        return modelData;
    }

    /**
     * Other cells' pieces that sit on this cell's studs or touch its pieces (on the client, as the model is asked for):
     * they hide studs and show seams.
     */
    private List<AABB> covers() {
        if (level == null) {
            return List.of();
        }
        List<AABB> out = new ArrayList<>();
        java.util.Set<Piece> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (Piece p : pieces) {
            AABB body = p.bodyBox().move(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ());
            AABB studs = body.inflate(1.0 / p.lduPerBlock()).expandTowards(0, Mould.STUD_HEIGHT / (double) p.lduPerBlock(), 0);
            for (BlockPos pos : BrickWorld.cells(studs)) {
                for (BrickWorld.Placed other : BrickWorld.piecesIn(level, pos)) {
                    if (!other.cell().equals(worldPosition) && !Palette.get(other.piece().colour()).transparent() && !other.piece().shape().holePoints().isEmpty()
                            && seen.add(other.piece())) {   // (a bar or pin in a stud hides none)
                        for (AABB b : other.piece().bodyBoxes()) {
                            out.add(b.move(other.cell().getX() - worldPosition.getX(), other.cell().getY() - worldPosition.getY(),
                                    other.cell().getZ() - worldPosition.getZ()));
                        }
                    }
                }
            }
        }
        return List.copyOf(out);
    }

    /** On a client: a neighbour changed what sits on this cell's studs; redraw. */
    void refreshModel() {
        if (level != null && level.isClientSide()) {
            modelData = ModelData.EMPTY;
            requestModelDataUpdate();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL_IMMEDIATE);
        }
    }

    /**
     * Destroyed some other way than taking its pieces (an explosion, a command): its own pieces drop as items, and
     * every piece reaching into it goes too, so nothing is left floating half in a missing block.
     */
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level != null && !level.isClientSide() && !BrickWorld.isClearing(worldPosition)) {
            BrickWorld.destroyed(level, worldPosition, this);
        }
    }

    // --- syncing ---------------------------------------------------------------------------------------------------

    /** Sends this cell to the players who see it. */
    void sync() {
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    // --- saving ----------------------------------------------------------------------------------------------------

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ValueOutput.TypedOutputList<Piece> list = output.list("pieces", Piece.CODEC);
        pieces.forEach(list::add);
        output.store("owners", com.mojang.serialization.Codec.LONG.listOf(), owners.stream().map(BlockPos::asLong).toList());
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        List<Piece> before = level != null && level.isClientSide() ? List.copyOf(pieces) : List.of();
        pieces.clear();
        input.listOrEmpty("pieces", Piece.CODEC).forEach(p -> {
            if (Moulds.valid(p.mould())) {
                pieces.add(p);
            }
        });
        owners.clear();
        for (long o : input.read("owners", com.mojang.serialization.Codec.LONG.listOf()).orElse(List.of())) {
            owners.add(BlockPos.of(o));
        }
        shape = null;
        modelData = ModelData.EMPTY;
        if (level != null && level.isClientSide()) {
            // The cells these pieces cover (before and now) have new shapes; this cell's model is redrawn.
            BrickWorld.invalidateFootprints(level, worldPosition, before);
            BrickWorld.invalidateFootprints(level, worldPosition, pieces);
            BrickWorld.refreshBelow(level, worldPosition, before);
            BrickWorld.refreshBelow(level, worldPosition, pieces);
            requestModelDataUpdate();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL_IMMEDIATE);
        }
    }
}
