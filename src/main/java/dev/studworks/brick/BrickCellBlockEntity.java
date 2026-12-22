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
import dev.studworks.port.ValueInput;
import dev.studworks.port.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;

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

    /** The big pieces reaching into this cell: each block draws its own share of them. */
    public static final ModelProperty<List<BigPart>> BIG = new ModelProperty<>();
    /** Room for the client to keep the faces it made of all these (client.KeptFaces). */
    public static final ModelProperty<java.util.concurrent.atomic.AtomicReference<Object>> DRAWN = new ModelProperty<>();

    /** A big piece's share in a cell: the piece, and the cell measured from the piece's own. */
    public record BigPart(BigPiece piece, BlockPos offset) {}

    /** A piece of this cell with its box in the world and, once asked for, its true boxes. */
    static final class Held {
        final BrickWorld.Placed placed;
        final AABB box;
        /** All the room it takes: its body and its studs. */
        final AABB reach;
        private @Nullable List<Obb> obbs;

        Held(BrickWorld.Placed placed) {
            this.placed = placed;
            this.box = placed.box();
            this.reach = placed.piece().fullBox().move(placed.cell().getX(), placed.cell().getY(), placed.cell().getZ()).minmax(box);
        }

        List<Obb> obbs() {
            if (obbs == null) {
                obbs = Obb.of(placed);
            }
            return obbs;
        }
    }

    private final List<Piece> pieces = new ArrayList<>();
    private @Nullable List<Held> held;
    /** Which of {@link #held} reach into each slab of this block, along x, y and z; null in a cell of few pieces. */
    private java.util.BitSet @Nullable [] slabs;
    private static final int SLABS = 16, FEW = 24;
    /** LDU a block of its biggest-scaled piece. */
    private int leastLdu;
    private @Nullable List<BigPiece> big;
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

    /** This cell's own pieces with their boxes, kept until one changes. */
    List<Held> held() {
        if (held == null) {
            List<Held> list = new ArrayList<>(pieces.size());
            for (Piece p : pieces) {
                list.add(new Held(new BrickWorld.Placed(worldPosition, p)));
            }
            held = list;
            slabs = null;
            if (list.size() > FEW) {
                slabs = new java.util.BitSet[3 * SLABS];
                leastLdu = Integer.MAX_VALUE;
                for (int i = 0; i < slabs.length; i++) {
                    slabs[i] = new java.util.BitSet(list.size());
                }
                for (int i = 0; i < list.size(); i++) {
                    index(i, list.get(i).reach);
                }
            }
        }
        return held;
    }

    /** The slab a coordinate falls in; what reaches past this block counts in the outermost (so does a question out there). */
    private static int slab(double v) {
        return (int) dev.studworks.legacy.J21.clamp(Math.floor(v * SLABS), 0, SLABS - 1);
    }

    private void index(int i, AABB b) {
        leastLdu = Math.min(leastLdu, held.get(i).placed.piece().lduPerBlock());
        double[] lo = {b.minX - worldPosition.getX(), b.minY - worldPosition.getY(), b.minZ - worldPosition.getZ()};
        double[] hi = {b.maxX - worldPosition.getX(), b.maxY - worldPosition.getY(), b.maxZ - worldPosition.getZ()};
        for (int a = 0; a < 3; a++) {
            for (int s = slab(lo[a]); s <= slab(hi[a]); s++) {
                slabs[a * SLABS + s].set(i);
            }
        }
    }

    /** Marks this cell's own pieces that may reach into a box (none missed; a few more may be marked). */
    private void mark(AABB b, java.util.BitSet out) {
        double[] lo = {b.minX - worldPosition.getX(), b.minY - worldPosition.getY(), b.minZ - worldPosition.getZ()};
        double[] hi = {b.maxX - worldPosition.getX(), b.maxY - worldPosition.getY(), b.maxZ - worldPosition.getZ()};
        java.util.BitSet all = null;
        for (int a = 0; a < 3; a++) {
            java.util.BitSet on = new java.util.BitSet();
            for (int s = slab(lo[a]); s <= slab(hi[a]); s++) {
                on.or(slabs[a * SLABS + s]);
            }
            if (all == null) {
                all = on;
            } else {
                all.and(on);
            }
        }
        out.or(all);
    }

    /** Adds this cell's own pieces whose room meets a box, in their order (a miniature's cell holds thousands: only those near it are looked at). */
    void near(AABB box, List<Held> out) {
        List<Held> list = held();
        if (slabs == null) {
            for (Held h : list) {
                if (h.reach.intersects(box)) {
                    out.add(h);
                }
            }
            return;
        }
        java.util.BitSet on = new java.util.BitSet();
        mark(box, on);
        for (int i = on.nextSetBit(0); i >= 0; i = on.nextSetBit(i + 1)) {
            if (list.get(i).reach.intersects(box)) {
                out.add(list.get(i));
            }
        }
    }

    /** Adds this cell's own pieces a ray may meet, aimed at within {@code grow} LDU of them. */
    void along(net.minecraft.world.phys.Vec3 from, net.minecraft.world.phys.Vec3 to, double grow, List<Held> out) {
        List<Held> list = held();
        if (slabs == null) {
            out.addAll(list);
            return;
        }
        java.util.BitSet on = new java.util.BitSet();
        int steps = (int) Math.ceil(from.distanceTo(to) * 8);
        for (int i = 0; i < steps; i++) {
            AABB part = new AABB(from.lerp(to, i / (double) steps), from.lerp(to, (i + 1) / (double) steps)).inflate(grow / leastLdu);
            mark(part, on);
        }
        for (int i = on.nextSetBit(0); i >= 0; i = on.nextSetBit(i + 1)) {
            out.add(list.get(i));
        }
    }

    /** Calls for each cell owning a piece that reaches in here. */
    void eachOwner(java.util.function.Consumer<BlockPos> to) {
        for (BlockPos o : owners) {
            to.accept(worldPosition.offset(o));
        }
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
        List<Held> kept = held;
        pieces.add(piece);
        changed();
        if (kept != null && slabs == null && kept.size() < FEW || kept != null && slabs != null) {
            // (building a miniature by hand: one more piece, the rest as they were)
            kept.add(new Held(new BrickWorld.Placed(worldPosition, piece)));
            held = kept;
            if (slabs != null) {
                index(kept.size() - 1, dev.studworks.legacy.J21.last(kept).reach);
            }
        }
    }

    /** Takes these very pieces out, all at once. */
    void removePieces(Set<Piece> gone) {
        pieces.removeIf(gone::contains);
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
        held = null;
        big = null;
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
        java.util.BitSet mini = new java.util.BitSet();
        for (BlockPos o : owners) {
            List<Piece> list = o.equals(BlockPos.ZERO) ? pieces
                    : ((Object) level.getBlockEntity(worldPosition.offset(o))) instanceof BrickCellBlockEntity owner ? owner.pieces : List.of();
            for (Piece p : list) {
                if (p.mini()) {
                    fill(mini, p, o, across);                   // (a miniature: one simple shape, on a grid)
                    anyMesh[0] = true;
                    continue;
                }
                if (p.scale() <= 2) {
                    studs(parts, p, o);
                }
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
        merge(mini, across, parts);
        if (parts.isEmpty()) {
            return Shapes.empty();
        }
        VoxelShape joined = union(parts);
        return parts.size() == 1 ? joined : union(joined.toAabbs());    // (a second time: only the edges still needed)
    }

    /**
     * Many boxes as one shape, made in one go on the grid of their own edges. (Joined one by one, each join walks the
     * whole shape again: a block full of small parts in a real set took 20 ms at every piece placed; 2026-12-22.)
     */
    private static VoxelShape union(java.util.Collection<AABB> boxes) {
        if (boxes.size() == 1) {
            return Shapes.create(boxes.iterator().next());
        }
        double[] xs = edges(boxes, net.minecraft.core.Direction.Axis.X), ys = edges(boxes, net.minecraft.core.Direction.Axis.Y),
                zs = edges(boxes, net.minecraft.core.Direction.Axis.Z);
        if (xs.length < 2 || ys.length < 2 || zs.length < 2) {
            return Shapes.empty();
        }
        var grid = new net.minecraft.world.phys.shapes.BitSetDiscreteVoxelShape(xs.length - 1, ys.length - 1, zs.length - 1);
        for (AABB b : boxes) {
            int x1 = edge(xs, b.maxX), y1 = edge(ys, b.maxY), z1 = edge(zs, b.maxZ);
            for (int x = edge(xs, b.minX); x < x1; x++) {
                for (int y = edge(ys, b.minY); y < y1; y++) {
                    for (int z = edge(zs, b.minZ); z < z1; z++) {
                        if (!grid.isFull(x, y, z)) {
                            grid.fill(x, y, z);
                        }
                    }
                }
            }
        }
        return dev.studworks.mixin.ArrayVoxelShapeInvoker.studworks$of(grid, xs, ys, zs);
    }

    /** The boxes' edges along an axis, in order, those closer than a ten-millionth of a block taken as one. */
    private static double[] edges(java.util.Collection<AABB> boxes, net.minecraft.core.Direction.Axis axis) {
        double[] all = new double[boxes.size() * 2];
        int n = 0;
        for (AABB b : boxes) {
            all[n++] = b.min(axis);
            all[n++] = b.max(axis);
        }
        java.util.Arrays.sort(all);
        int kept = 0;
        for (double v : all) {
            if (kept == 0 || v - all[kept - 1] > 1e-7) {
                all[kept++] = v;
            }
        }
        return java.util.Arrays.copyOf(all, kept);
    }

    /** Which of the edges a box's edge became: the last at or below it. */
    private static int edge(double[] edges, double v) {
        int i = java.util.Arrays.binarySearch(edges, v);
        return i >= 0 ? i : Math.max(0, -i - 2);
    }

    /** A big piece's studs, solid too (at the normal size they are too low to matter): each in the cell it stands on. */
    private static void studs(java.util.Set<AABB> parts, Piece p, BlockPos o) {
        double l = p.lduPerBlock();
        org.joml.Vector3f a = new org.joml.Vector3f(), b = new org.joml.Vector3f(), n = new org.joml.Vector3f();
        for (Mould.Stud s : p.shape().allStuds()) {
            p.toCell(s.x(), s.y(), s.z(), a);
            p.rotation().transform(n.set(s.nx(), s.ny(), s.nz()));
            double x = a.x / l + o.getX(), y = a.y / l + o.getY(), z = a.z / l + o.getZ(), e = 0.02;
            if (Math.floor(x - n.x * e) != 0 || Math.floor(y - n.y * e) != 0 || Math.floor(z - n.z * e) != 0) {
                continue;
            }
            b.set(n).mul(Mould.STUD_HEIGHT).add(a);
            double r = 5.0 / l, rx = r * Math.sqrt(1 - Math.min(1, n.x * n.x)), ry = r * Math.sqrt(1 - Math.min(1, n.y * n.y)), rz = r * Math.sqrt(1 - Math.min(1, n.z * n.z));
            double x1 = b.x / l + o.getX(), y1 = b.y / l + o.getY(), z1 = b.z / l + o.getZ();
            parts.add(new AABB(Math.min(x, x1) - rx, Math.min(y, y1) - ry, Math.min(z, z1) - rz, Math.max(x, x1) + rx, Math.max(y, y1) + ry, Math.max(z, z1) + rz));
        }
    }

    /** Marks where a miniature's piece is on a grid of {@code n} to the block. */
    private static void fill(java.util.BitSet grid, Piece p, BlockPos o, int n) {
        for (AABB b0 : p.bodyBoxes()) {
            AABB b = b0.move(o.getX(), o.getY(), o.getZ());
            int[] lo = {grid(b.minX, n, false), grid(b.minY, n, false), grid(b.minZ, n, false)}, hi = {grid(b.maxX, n, true), grid(b.maxY, n, true), grid(b.maxZ, n, true)};
            for (int y = lo[1]; y < hi[1]; y++) {
                for (int z = lo[2]; z < hi[2]; z++) {
                    if (lo[0] < hi[0]) {
                        grid.set((y * n + z) * n + lo[0], (y * n + z) * n + hi[0]);
                    }
                }
            }
        }
    }

    private static int grid(double v, int n, boolean up) {
        return (int) dev.studworks.legacy.J21.clamp(up ? Math.ceil(v * n - 1e-3) : Math.floor(v * n + 1e-3), 0, n);
    }

    /** The marked grid as a few boxes: runs along x, grown along z, then up. */
    private static void merge(java.util.BitSet g, int n, java.util.Set<AABB> out) {
        for (int i = g.nextSetBit(0); i >= 0; i = g.nextSetBit(0)) {
            int x0 = i % n, z0 = i / n % n, y0 = i / n / n, x1 = x0, z1 = z0 + 1, y1 = y0 + 1;
            while (x1 < n && g.get((y0 * n + z0) * n + x1)) {
                x1++;
            }
            while (z1 < n && row(g, n, x0, x1, y0, z1)) {
                z1++;
            }
            grow:
            while (y1 < n) {
                for (int z = z0; z < z1; z++) {
                    if (!row(g, n, x0, x1, y1, z)) {
                        break grow;
                    }
                }
                y1++;
            }
            for (int y = y0; y < y1; y++) {
                for (int z = z0; z < z1; z++) {
                    g.clear((y * n + z) * n + x0, (y * n + z) * n + x1);
                }
            }
            double s = 1.0 / n;
            out.add(new AABB(x0 * s, y0 * s, z0 * s, x1 * s, y1 * s, z1 * s));
        }
    }

    private static boolean row(java.util.BitSet g, int n, int x0, int x1, int y, int z) {
        int at = (y * n + z) * n;
        return g.nextClearBit(at + x0) >= at + x1;
    }

    /** This cell's own big pieces, each with what may sit on its studs. */
    private List<BigPiece> big() {
        List<BigPiece> list = big;
        if (list == null) {
            list = new ArrayList<>();
            List<AABB> covers = null;
            for (Piece p : pieces) {
                if (!BigPiece.is(p)) {
                    continue;
                }
                if (covers == null) {
                    covers = new ArrayList<>(covers());
                    for (Piece q : pieces) {
                        if (!Palette.get(q.colour()).transparent() && !q.shape().holePoints().isEmpty()) {
                            covers.addAll(q.bodyBoxes());
                        }
                    }
                }
                list.add(new BigPiece(p, covers));
            }
            big = list;
        }
        return list;
    }

    @Override
    public ModelData getModelData() {
        if (modelData == ModelData.EMPTY && !isEmpty() && level != null) {
            List<Piece> small = pieces.stream().filter(p -> !BigPiece.is(p)).toList();
            List<AABB> covers = List.of();
            if (!small.isEmpty()) {
                covers = covers();
                if (small.size() < pieces.size()) {
                    covers = new ArrayList<>(covers);
                    for (Piece p : pieces) {
                        if (BigPiece.is(p) && !Palette.get(p.colour()).transparent()) {
                            covers.addAll(p.bodyBoxes());
                        }
                    }
                }
            }
            List<BigPart> parts = new ArrayList<>();
            for (BlockPos o : owners) {
                if (((Object) level.getBlockEntity(worldPosition.offset(o))) instanceof BrickCellBlockEntity owner) {
                    BlockPos here = new BlockPos(-o.getX(), -o.getY(), -o.getZ());
                    for (BigPiece b : owner.big()) {
                        if (b.reaches(here)) {
                            parts.add(new BigPart(b, here));
                        }
                    }
                }
            }
            modelData = ModelData.builder().with(PIECES, small).with(COVERS, covers).with(BIG, List.copyOf(parts))
                    .with(DRAWN, new java.util.concurrent.atomic.AtomicReference<>()).build();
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
            AABB near = p.bodyBox().move(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ()).inflate((Mould.STUD_HEIGHT + 1) / (double) p.lduPerBlock());
            for (Held h : BrickWorld.near(level, near, worldPosition)) {
                BrickWorld.Placed other = h.placed;
                if (!Palette.get(other.piece().colour()).transparent() && !other.piece().shape().holePoints().isEmpty()
                        && seen.add(other.piece())) {           // (a bar or pin in a stud hides none)
                    for (AABB b : other.piece().bodyBoxes()) {
                        out.add(b.move(other.cell().getX() - worldPosition.getX(), other.cell().getY() - worldPosition.getY(),
                                other.cell().getZ() - worldPosition.getZ()));
                    }
                }
            }
        }
        return List.copyOf(out);
    }

    /** On a client: a neighbour changed what sits on this cell's studs within {@code near}; redraw, with the big pieces' blocks there. */
    void refreshModel(AABB near) {
        if (level == null || !level.isClientSide()) {
            return;
        }
        big = null;
        for (Piece p : pieces) {
            if (BigPiece.is(p)) {
                AABB box = new BrickWorld.Placed(worldPosition, p).box().inflate(1e-3);
                if (box.intersects(near)) {
                    for (BlockPos pos : BrickWorld.cells(box.intersect(near))) {
                        if (!pos.equals(worldPosition) && ((Object) level.getBlockEntity(pos)) instanceof BrickCellBlockEntity cell) {
                            cell.redraw();
                        }
                    }
                }
            }
        }
        redraw();
    }

    /** On a client: draws this cell again (off the frame: with UPDATE_IMMEDIATE the Fancy preset would do it within one). */
    void redraw() {
        if (level != null && level.isClientSide()) {
            modelData = ModelData.EMPTY;
            requestModelDataUpdate();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
        }
    }

    /**
     * Destroyed some other way than taking its pieces (an explosion, a command): its own pieces drop as items, and
     * every piece reaching into it goes too, so nothing is left floating half in a missing block.
     */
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
    public CompoundTag getUpdateTag() { net.minecraft.core.HolderLookup.Provider registries = dev.studworks.legacy.Regs.access();
        return saveWithoutMetadata();
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    // --- saving ----------------------------------------------------------------------------------------------------

    @Override
    protected void saveAdditional(net.minecraft.nbt.CompoundTag tag_) { net.minecraft.core.HolderLookup.Provider registries_ = dev.studworks.legacy.Regs.access(); ValueOutput output = new ValueOutput(tag_, registries_);
        super.saveAdditional(output.tag());
        output.putIntArray("packed", Piece.pack(pieces));
        output.store("owners", com.mojang.serialization.Codec.LONG.listOf(), owners.stream().map(BlockPos::asLong).toList());
    }

    @Override
    public void load(net.minecraft.nbt.CompoundTag tag_) { net.minecraft.core.HolderLookup.Provider registries_ = dev.studworks.legacy.Regs.access(); ValueInput input = new ValueInput(tag_, registries_);
        super.load(input.tag());
        List<Piece> before = level != null && level.isClientSide() ? List.copyOf(pieces) : List.of();
        pieces.clear();
        java.util.function.Consumer<Piece> add = p -> {
            if (Moulds.valid(p.mould()) && Piece.validScale(p.scale())) {
                pieces.add(p);
            }
        };
        Piece.unpack(input.getIntArray("packed").orElse(new int[0])).forEach(add);
        input.listOrEmpty("pieces", Piece.CODEC).forEach(add);  // (as cells were saved before 2026-12-22)
        held = null;
        big = null;
        owners.clear();
        for (long o : input.read("owners", com.mojang.serialization.Codec.LONG.listOf()).orElse(List.of())) {
            owners.add(BlockPos.of(o));
        }
        shape = null;
        modelData = ModelData.EMPTY;
        if (level != null && level.isClientSide()) {
            // The cells these pieces cover (before and now) have new shapes; this cell's model is redrawn.
            BrickWorld.changed();
            List<Piece> all = new ArrayList<>(before);
            all.addAll(pieces);
            BrickWorld.invalidateFootprints(level, worldPosition, all);
            BrickWorld.refreshBelow(level, worldPosition, all);
            requestModelDataUpdate();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
        }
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
        if (level != null && level.isClientSide()) {
            BrickWorld.changed();
        }
    }
}
