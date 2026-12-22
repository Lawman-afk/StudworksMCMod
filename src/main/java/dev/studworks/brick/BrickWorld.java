package dev.studworks.brick;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import dev.studworks.registry.SWRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Placing and taking pieces in the world (DESIGN §8). A piece belongs to the cell its lowest corner is in; every block
 * its body reaches into becomes a brick cell that names that owner, so the block knows its shape.
 */
public final class BrickWorld {
    private BrickWorld() {}

    /** A piece somewhere in the world: the cell it is measured from, and the piece. */
    public record Placed(BlockPos cell, Piece piece) {
        /** Its body's box in world blocks. */
        public AABB box() {
            return piece.bodyBox().move(cell.getX(), cell.getY(), cell.getZ());
        }

        /** The same piece measured from the cell that owns it (the one its lowest corner is in). */
        public Placed owned() {
            AABB b = box();
            BlockPos owner = BlockPos.containing(b.minX + 1e-4, b.minY + 1e-4, b.minZ + 1e-4);
            if (owner.equals(cell)) {
                return this;
            }
            int l = piece.lduPerBlock();
            return new Placed(owner, piece.moved((cell.getX() - owner.getX()) * l, (cell.getY() - owner.getY()) * l, (cell.getZ() - owner.getZ()) * l));
        }
    }

    /** The blocks a box reaches into. */
    public static List<BlockPos> cells(AABB box) {
        List<BlockPos> out = new ArrayList<>();
        int x0 = Mth.floor(box.minX + 1e-4), y0 = Mth.floor(box.minY + 1e-4), z0 = Mth.floor(box.minZ + 1e-4);
        int x1 = Mth.floor(box.maxX - 1e-4), y1 = Mth.floor(box.maxY - 1e-4), z1 = Mth.floor(box.maxZ - 1e-4);
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    out.add(new BlockPos(x, y, z));
                }
            }
        }
        return out;
    }

    /** Every piece reaching into a block, with the cell it is measured from. */
    public static List<Placed> piecesIn(BlockGetter level, BlockPos pos) {
        List<Placed> out = new ArrayList<>();
        for (BrickCellBlockEntity.Held h : heldIn(level, pos)) {
            out.add(h.placed);
        }
        return out;
    }

    /** As {@link #piecesIn}, with each piece's box and true boxes kept by its cell (a miniature's cell holds thousands). */
    static List<BrickCellBlockEntity.Held> heldIn(BlockGetter level, BlockPos pos) {
        if (!(((Object) level.getBlockEntity(pos)) instanceof BrickCellBlockEntity cell)) {
            return List.of();
        }
        List<BlockPos> owners = cell.owners();
        if (owners.size() == 1) {
            return ((Object) level.getBlockEntity(dev.studworks.legacy.J21.first(owners))) instanceof BrickCellBlockEntity owner ? owner.held() : List.of();
        }
        List<BrickCellBlockEntity.Held> out = new ArrayList<>();
        for (BlockPos o : owners) {
            if (((Object) level.getBlockEntity(o)) instanceof BrickCellBlockEntity owner) {
                out.addAll(owner.held());
            }
        }
        return out;
    }

    /** Every piece whose room (studs too) meets a box, once each; those of the cell {@code except} left out. */
    static List<BrickCellBlockEntity.Held> near(BlockGetter level, AABB box, @Nullable BlockPos except) {
        List<BlockPos> owners = owners(level, box);
        if (owners.isEmpty()) {
            return List.of();
        }
        List<BrickCellBlockEntity.Held> out = new ArrayList<>();
        for (BlockPos o : owners) {
            if (!o.equals(except) && ((Object) level.getBlockEntity(o)) instanceof BrickCellBlockEntity owner) {
                owner.near(box, out);
            }
        }
        return out;
    }

    /** As {@link #near(BlockGetter, AABB, BlockPos)}, the pieces only. */
    public static List<Placed> piecesNear(BlockGetter level, AABB box) {
        List<Placed> out = new ArrayList<>();
        for (BrickCellBlockEntity.Held h : near(level, box, null)) {
            out.add(h.placed);
        }
        return out;
    }

    /** The cells owning the pieces that reach into the blocks a box is in, once each. */
    private static List<BlockPos> owners(BlockGetter level, AABB box) {
        List<BlockPos> out = new ArrayList<>(4);
        for (BlockPos pos : cells(box)) {
            if (level.getBlockState(pos).is(SWRegistry.CELL.get()) && ((Object) level.getBlockEntity(pos)) instanceof BrickCellBlockEntity cell) {
                cell.eachOwner(o -> {
                    if (!out.contains(o)) {
                        out.add(o);
                    }
                });
            }
        }
        return out;
    }

    /** The pieces reaching into a block that a ray may meet. */
    static List<BrickCellBlockEntity.Held> heldAlong(BlockGetter level, BlockPos pos, net.minecraft.world.phys.Vec3 from, net.minecraft.world.phys.Vec3 to) {
        List<BrickCellBlockEntity.Held> out = new ArrayList<>();
        if (((Object) level.getBlockEntity(pos)) instanceof BrickCellBlockEntity cell) {
            cell.eachOwner(o -> {
                if (((Object) level.getBlockEntity(o)) instanceof BrickCellBlockEntity owner) {
                    owner.along(from, to, 6, out);
                }
            });
        }
        return out;
    }

    /** On a client: how often its bricks have changed (what was worked out from them is worked out again then). */
    private static int changes;

    public static int changes() {
        return changes;
    }

    static void changed() {
        changes++;
    }

    /** Why a piece can't go where it was aimed, or null when it can. */
    public static @Nullable String blocked(Level level, Placed placed) {
        AABB box = placed.box();
        if (box.minY < level.getMinBuildHeight() || box.maxY > (level.getMaxBuildHeight() - 1) + 1) {
            return "out_of_world";
        }
        boolean cells = false;
        for (BlockPos pos : cells(box)) {
            BlockState state = level.getBlockState(pos);
            if (state.is(SWRegistry.CELL.get())) {
                cells = true;
            } else if (!state.isAir() && !(state.canBeReplaced() && state.getFluidState().isEmpty())) {
                return "block";
            }
        }
        if (cells && inTheWay(level, placed) != null) {
            return "piece";
        }
        String clash = Connect.clash(level, placed);
        return clash != null ? clash : Connect.studsHit(level, placed);
    }

    /** The first piece whose body a placed piece's body would overlap, or null. */
    public static @Nullable Placed inTheWay(Level level, Placed placed) {
        AABB tight = placed.box().deflate(0.5 / placed.piece().lduPerBlock());   // (real bricks have play: half an LDU)
        boolean square = plainBox(placed);
        List<Obb> body = null;
        for (BrickCellBlockEntity.Held held : near(level, tight, null)) {
            Placed other = held.placed;
            if (!held.box.intersects(tight)) {
                continue;
            }
            if (square && plainBox(other)) {
                return other;                                   // (one square box each: the boxes are the bodies)
            }
            if (body == null) {
                body = Obb.of(placed);
            }
            if (overlap(placed, body, other, held.obbs())) {
                return other;
            }
        }
        return null;
    }

    /**
     * Whether two pieces' bodies overlap, a pin's or axle's segment sitting in the other's Technic hole left out (the
     * body boxes of a shaft piece are its segments, in order).
     */
    private static boolean overlap(Placed a, List<Obb> aBoxes, Placed b, List<Obb> bBoxes) {
        Boolean hinge = Connect.hingeMeets(a, b);
        if (hinge != null) {
            return hinge;
        }
        double play = Connect.play(a, b);
        boolean aShaft = segmentBoxes(a), bShaft = segmentBoxes(b);
        List<org.joml.Vector3d[]> joins = new ArrayList<>(Connect.barJoins(a, b));
        joins.addAll(Connect.shaftJoins(a, b));
        boolean trueShape = TrueShape.of(a) || TrueShape.of(b);
        if (!aShaft && !bShaft && joins.isEmpty() && !trueShape) {
            return Obb.any(aBoxes, bBoxes, play);
        }
        double l = a.piece().lduPerBlock();
        for (int i = 0; i < aBoxes.size(); i++) {
            if (aShaft && Connect.seated(a, i, b) || inJoin(aBoxes.get(i), joins, l)) {
                continue;
            }
            for (int j = 0; j < bBoxes.size(); j++) {
                if (bShaft && Connect.seated(b, j, a) || inJoin(bBoxes.get(j), joins, l)) {
                    continue;
                }
                if (aBoxes.get(i).intersects(bBoxes.get(j), play) && !overlapInJoin(aBoxes.get(i), bBoxes.get(j), joins, l)
                        && (!trueShape || TrueShape.meet(a, b, aBoxes.get(i), bBoxes.get(j), play))) {
                    return true;                                // (a piece drawn from its file: its true shape there decides)
                }
            }
        }
        return false;
    }

    /** Whether a piece's body boxes are its pin or axle segments, in order (a pin or axle drawn from its file has its own). */
    private static boolean segmentBoxes(Placed p) {
        return !p.piece().shape().shafts().isEmpty() && Meshes.of(p.piece().shape().key()) == null;
    }

    /**
     * Whether where two boxes overlap lies wholly where the pieces join by a bar: a peg in the open stud of a piece
     * whose body is one big box (leaves, a long brick), whose middle is far from the stud (after the user's look,
     * 2026-12-21: a flame or a horn went into no stud of those).
     */
    private static boolean overlapInJoin(Obb a, Obb b, List<org.joml.Vector3d[]> joins, double l) {
        if (joins.isEmpty()) {
            return false;
        }
        double[] p = a.bounds(), q = b.bounds();
        double[] lo = new double[3], hi = new double[3];
        for (int k = 0; k < 3; k++) {
            lo[k] = Math.max(p[k], q[k]) * l;
            hi[k] = Math.min(p[k + 3], q[k + 3]) * l;
        }
        for (org.joml.Vector3d[] j : joins) {
            double r = j[2].z > 0 ? j[2].z : 9;
            boolean all = true;
            for (int c = 0; c < 8 && all; c++) {
                org.joml.Vector3d corner = new org.joml.Vector3d((c & 1) == 0 ? lo[0] : hi[0], (c & 2) == 0 ? lo[1] : hi[1], (c & 4) == 0 ? lo[2] : hi[2]);
                org.joml.Vector3d rel = corner.sub(j[0]);
                double along = rel.dot(j[1]);
                double off = Math.sqrt(Math.max(0, rel.lengthSquared() - along * along));
                all = along >= j[2].x - 1 && along <= j[2].y + 1 && off <= r;
            }
            if (all) {
                return true;
            }
        }
        return false;
    }

    /** Whether a body box's middle lies where two pieces join by a bar (within 9 LDU of the bar's axis there). */
    private static boolean inJoin(Obb box, List<org.joml.Vector3d[]> joins, double l) {
        if (joins.isEmpty()) {
            return false;
        }
        org.joml.Vector3d c = box.centre().mul(l);
        for (org.joml.Vector3d[] j : joins) {
            org.joml.Vector3d rel = new org.joml.Vector3d(c).sub(j[0]);
            double along = rel.dot(j[1]);
            double off = Math.sqrt(Math.max(0, rel.lengthSquared() - along * along));
            if (along >= j[2].x && along <= j[2].y && off < (j[2].z > 0 ? j[2].z : 9)) {
                return true;
            }
        }
        return false;
    }

    /** A piece of this mould and colour with its underside's middle at (x, y, z) world LDU, turned {@code q}. */
    public static Placed at(int mould, int colour, double x, double y, double z, org.joml.Quaternionf q, int scale) {
        int l = Mould.STUD * scale;
        BlockPos cell = BlockPos.containing(x / l, y / l, z / l);
        return new Placed(cell, new Piece(mould, colour, (float) (x - cell.getX() * (double) l), (float) (y - cell.getY() * (double) l),
                (float) (z - cell.getZ() * (double) l), q.x, q.y, q.z, q.w, scale));
    }

    /**
     * Puts a whole build in the world (server), or none of it: every piece must fit before any is put (each is checked
     * against the world as it was, so the build's own pieces never block one another).
     */
    public static boolean placeAll(Level level, List<Placed> build) {
        List<Placed> owned = new ArrayList<>(build.size());
        for (Placed p : build) {
            Placed o = p.owned();
            if (!inAir(level, o) && blocked(level, o) != null) {
                return false;
            }
            owned.add(o);
        }
        java.util.Set<BlockPos> touched = new java.util.LinkedHashSet<>();
        for (Placed o : owned) {
            put(level, o, touched);
        }
        sync(level, touched);
        return true;
    }

    private static void sync(Level level, java.util.Set<BlockPos> touched) {
        for (BlockPos pos : touched) {
            if (((Object) level.getBlockEntity(pos)) instanceof BrickCellBlockEntity cell) {
                cell.sync();
            }
        }
    }

    /**
     * Whether every cell a piece reaches into is plain air (no block, no other pieces): then nothing can block it (a big
     * build's pieces are mostly in the air; checking only the rest keeps setting it down quick).
     */
    public static boolean inAir(BlockGetter level, Placed placed) {
        AABB box = placed.box();
        for (BlockPos pos : cells(box)) {
            if (!level.getBlockState(pos).isAir()) {
                return false;
            }
        }
        return true;
    }

    /**
     * Whether a piece's body is one box square to the world with nothing that may share room with another piece (a pin
     * or bar in a hole, a hinge half): then two such pieces overlap just when their boxes do (a one-segment half pin
     * took this short way and was never let into its hole).
     */
    private static boolean plainBox(Placed p) {
        Mould m = p.piece().shape();
        return p.piece().square() && m.boxes().size() == 1 && m.shafts().isEmpty() && m.pinHoles().isEmpty() && m.grips().isEmpty() && m.pivots().isEmpty();
    }

    /** Puts a piece in the world (server). Returns false if it doesn't fit. */
    public static boolean place(Level level, Placed aimed) {
        Placed placed = aimed.owned();
        return blocked(level, placed) == null && placeFitted(level, placed);
    }

    /** Puts an owned piece that was already found to fit in the world (server). */
    public static boolean placeFitted(Level level, Placed placed) {
        java.util.Set<BlockPos> touched = new java.util.LinkedHashSet<>();
        boolean done = put(level, placed, touched);
        sync(level, touched);
        return done;
    }

    /** Puts an owned piece into its cells, unchecked; the cells to send are added to {@code touched}. */
    private static boolean put(Level level, Placed placed, java.util.Set<BlockPos> touched) {
        List<BlockPos> cells = cells(placed.box());
        for (BlockPos pos : cells) {
            if (!level.getBlockState(pos).is(SWRegistry.CELL.get())) {
                level.setBlock(pos, SWRegistry.CELL.get().defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        if (!(((Object) level.getBlockEntity(placed.cell())) instanceof BrickCellBlockEntity owner)) {
            return false;
        }
        owner.addPiece(placed.piece());
        for (BlockPos pos : cells) {
            if (((Object) level.getBlockEntity(pos)) instanceof BrickCellBlockEntity cell) {
                cell.addOwner(placed.cell());
            }
        }
        touched.addAll(cells);
        touched.add(placed.cell());
        return true;
    }

    /** Takes the piece at {@code index} of the cell at {@code ownerPos} out of the world (server); returns it, or null. */
    public static @Nullable Piece remove(Level level, BlockPos ownerPos, int index) {
        if (!(((Object) level.getBlockEntity(ownerPos)) instanceof BrickCellBlockEntity owner) || index < 0 || index >= owner.pieces().size()) {
            return null;
        }
        Piece piece = owner.removePiece(index);
        java.util.Set<BlockPos> cells = new java.util.LinkedHashSet<>(cells(new Placed(ownerPos, piece).box()));
        cells.add(ownerPos);
        tidy(level, owner, cells);
        return piece;
    }

    /** Takes placed pieces out of the world (server), all at once. */
    public static void removeAll(Level level, List<Placed> group) {
        java.util.Map<BlockPos, java.util.Set<Piece>> byOwner = new java.util.LinkedHashMap<>();
        for (Placed g : group) {
            byOwner.computeIfAbsent(g.cell(), k -> java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>())).add(g.piece());
        }
        byOwner.forEach((ownerPos, gone) -> {
            if (((Object) level.getBlockEntity(ownerPos)) instanceof BrickCellBlockEntity owner) {
                java.util.Set<BlockPos> cells = new java.util.LinkedHashSet<>();
                for (Piece p : gone) {
                    cells.addAll(cells(new Placed(ownerPos, p).box()));
                }
                cells.add(ownerPos);
                owner.removePieces(gone);
                tidy(level, owner, cells);
            }
        });
    }

    /** After pieces of a cell went: the blocks they reached into forget it if none of its others is there, and empty ones are air again. */
    private static void tidy(Level level, BrickCellBlockEntity owner, java.util.Set<BlockPos> cells) {
        BlockPos ownerPos = owner.getBlockPos();
        for (BlockPos pos : cells) {
            if (!(((Object) level.getBlockEntity(pos)) instanceof BrickCellBlockEntity cell)) {
                continue;
            }
            // Does any other piece of this owner still reach in here?
            AABB block = new AABB(pos);
            List<BrickCellBlockEntity.Held> there = new ArrayList<>();
            owner.near(block, there);
            if (there.stream().noneMatch(h -> h.box.deflate(1e-4).intersects(block))) {
                cell.removeOwner(ownerPos);
            }
            cell.invalidateShape();
            if (cell.isEmpty() && !isClearing(pos)) {
                level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            } else {
                cell.sync();
            }
        }
    }

    /** Cells being cleared by {@link #destroyed} (their own removal must not start another). */
    private static final java.util.Set<BlockPos> CLEARING = new java.util.HashSet<>();

    static boolean isClearing(BlockPos pos) {
        return CLEARING.contains(pos);
    }

    /** A cell is going (an explosion, a command): its pieces and every piece reaching into it drop as items. */
    static void destroyed(Level level, BlockPos pos, BrickCellBlockEntity cell) {
        CLEARING.add(pos.immutable());
        try {
            List<Placed> doomed = new ArrayList<>();
            for (Piece p : cell.pieces()) {
                doomed.add(new Placed(pos, p));
            }
            for (BlockPos o : cell.owners()) {
                if (!o.equals(pos) && ((Object) level.getBlockEntity(o)) instanceof BrickCellBlockEntity owner) {
                    for (Piece p : owner.pieces()) {
                        if (new Placed(o, p).box().deflate(1e-4).intersects(new AABB(pos))) {
                            doomed.add(new Placed(o, p));
                        }
                    }
                }
            }
            for (Placed d : doomed) {
                if (((Object) level.getBlockEntity(d.cell())) instanceof BrickCellBlockEntity owner) {
                    int index = owner.pieces().indexOf(d.piece());
                    if (index >= 0) {
                        remove(level, d.cell(), index);
                    }
                }
                net.minecraft.world.phys.Vec3 c = d.box().getCenter();
                net.minecraft.world.Containers.dropItemStack(level, c.x, c.y, c.z, PieceItem.stack(d.piece().mould(), d.piece().colour(), 1));
            }
        } finally {
            CLEARING.remove(pos);
        }
    }

    /**
     * On a client: the cells of the pieces a cell's pieces touch or sit on are redrawn (studs under a piece are left out,
     * and seams show where pieces meet).
     */
    static void refreshBelow(Level level, BlockPos ownerPos, List<Piece> pieces) {
        java.util.Map<BlockPos, AABB> below = new java.util.LinkedHashMap<>();
        for (Piece p : pieces) {
            AABB b = new Placed(ownerPos, p).box();
            double e = 1.0 / p.lduPerBlock();
            AABB under = b.inflate(e).expandTowards(0, -Mould.STUD_HEIGHT / (double) p.lduPerBlock(), 0);
            for (BlockPos o : owners(level, under)) {
                if (!o.equals(ownerPos)) {
                    below.merge(o, under, AABB::minmax);
                }
            }
        }
        below.forEach((o, under) -> {                           // (each cell once, however many pieces are on it)
            if (((Object) level.getBlockEntity(o)) instanceof BrickCellBlockEntity cell) {
                cell.refreshModel(under);
            }
        });
    }

    /**
     * On a client: the cells a cell's pieces cover have new shapes and are drawn again (a cell draws the parts of its
     * owners' pieces that reach it: had it been drawn before the owner's news came, it kept a piece that was gone,
     * floating and untakeable, found by the user 2026-12-21).
     */
    static void invalidateFootprints(Level level, BlockPos ownerPos, List<Piece> pieces) {
        java.util.Set<BlockPos> covered = new java.util.LinkedHashSet<>();
        for (Piece p : pieces) {
            covered.addAll(cells(new Placed(ownerPos, p).box()));
        }
        for (BlockPos pos : covered) {
            if (((Object) level.getBlockEntity(pos)) instanceof BrickCellBlockEntity cell) {
                cell.invalidateShape();
                if (!pos.equals(ownerPos)) {
                    cell.redraw();
                }
            }
        }
    }
}
