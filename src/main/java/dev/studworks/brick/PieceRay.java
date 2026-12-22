package dev.studworks.brick;

import java.util.List;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Which piece a player looks at, and which face of it (the same on client and server). */
public final class PieceRay {
    private PieceRay() {}

    /**
     * A piece looked at: its owner cell, its index there, the piece, the face hit, the point, and the face's true outward
     * direction ({@code normal}: a turned piece's faces lie between the world's six).
     */
    public record Hit(BlockPos owner, int index, Piece piece, Direction face, Vec3 point, org.joml.Vector3d normal) {
        public AABB box() {
            return new BrickWorld.Placed(owner, piece).box();
        }
    }

    /** What a player looks at within reach: a piece, or null (a block or nothing). */
    public static @Nullable Hit look(Player player) {
        Vec3 from = player.getEyePosition();
        Vec3 to = from.add(player.getViewVector(1f).scale(player.blockInteractionRange()));
        return along(player.level(), from, to, player);
    }

    /**
     * The nearest piece the ray from {@code from} to {@code to} meets, in every cell it passes before a solid block
     * (not only the first cell the game's own ray stops at: a thin piece there, missed, hid the pieces behind it, and a
     * bar beside another could not be taken; after the user's look).
     */
    public static @Nullable Hit along(BlockGetter level, Vec3 from, Vec3 to, net.minecraft.world.entity.@Nullable Entity who) {
        double len = from.distanceTo(to);
        if (who != null) {
            BlockHitResult block = past(who, from, to, ClipContext.Block.COLLIDER);
            if (block.getType() == HitResult.Type.BLOCK) {
                len = Math.min(len, from.distanceTo(block.getLocation()) + 0.01);
            }
        }
        Vec3 dir = to.subtract(from).normalize();
        java.util.Set<BlockPos> cells = new java.util.LinkedHashSet<>();
        for (double t = 0; t <= len; t += 0.1) {
            BlockPos p = BlockPos.containing(from.add(dir.scale(t)));
            if (level.getBlockState(p).is(dev.studworks.registry.SWRegistry.CELL.get())) {
                cells.add(p);
            }
        }
        Hit best = null;
        double bestDist = Double.MAX_VALUE;
        for (BlockPos p : cells) {
            Hit h = find(level, p, from, to);
            if (h != null && h.point().distanceToSqr(from) < bestDist && h.point().distanceTo(from) <= len + 0.01) {
                bestDist = h.point().distanceToSqr(from);
                best = h;
            }
        }
        return best;
    }

    /**
     * What a ray meets with every brick cell let through: the ground beside a piece. A cell's own shape is rounded out to
     * sixteenths of a block, twice as wide as a 1x1 at 32 studs a block, so the ground right next to one could not be
     * aimed at (after the user's word, 2026-12-22); the pieces themselves are met by {@link #along}.
     */
    public static BlockHitResult past(net.minecraft.world.entity.Entity who, Vec3 from, Vec3 to, ClipContext.Block shape) {
        return who.level().clip(new ClipContext(from, to, shape, ClipContext.Fluid.NONE, who) {
            @Override
            public net.minecraft.world.phys.shapes.VoxelShape getBlockShape(net.minecraft.world.level.block.state.BlockState state, BlockGetter level, BlockPos pos) {
                return state.is(dev.studworks.registry.SWRegistry.CELL.get()) ? net.minecraft.world.phys.shapes.Shapes.empty() : super.getBlockShape(state, level, pos);
            }
        });
    }

    /** The nearest piece in the cell at {@code pos} that the ray from {@code from} to {@code to} meets, or null. */
    public static @Nullable Hit find(BlockGetter level, BlockPos pos, Vec3 from, Vec3 to) {
        Hit best = null;
        double bestDist = Double.MAX_VALUE;
        for (BrickCellBlockEntity.Held held : BrickWorld.heldAlong(level, pos, from, to)) {
            BrickWorld.Placed placed = held.placed;
            int ldu = placed.piece().lduPerBlock();
            AABB near = held.box.inflate(6.0 / ldu);
            if (!near.contains(from) && near.clip(from, to).isEmpty()) {
                continue;                                       // (nowhere near it: a miniature's cell holds thousands)
            }
            if (placed.piece().scale() <= 2) {
                // A big stud is a thing to aim at: the top of it, or its side, means the stud.
                Hit s = stud(level, placed, from, to);
                if (s != null && s.point().distanceToSqr(from) < bestDist) {
                    bestDist = s.point().distanceToSqr(from);
                    best = s;
                }
            }
            if (!placed.piece().square() || placed.piece().shape().boxes().size() > 1) {
                // Turned to an angle, or more than one box: the ray against its true body, box by box.
                Obb.Hit hit = null;
                for (Obb o : held.obbs()) {
                    Obb.Hit h = (placed.piece().shape().holePoints().isEmpty() ? o.grown(5.0 / placed.piece().lduPerBlock()) : o).clip(from, to);   // (a bar or pin is thin: aim near it)
                    if (h != null && (hit == null || h.point().distanceToSqr(from) < hit.point().distanceToSqr(from))) {
                        hit = h;
                    }
                }
                if (hit != null) {
                    double d = hit.point().distanceToSqr(from);
                    if (d < bestDist) {
                        bestDist = d;
                        int index = indexOf(level, placed);
                        if (index >= 0) {
                            best = new Hit(placed.cell(), index, placed.piece(), hit.face(), hit.point(), hit.normal());
                        }
                    }
                }
                continue;
            }
            AABB box = held.box;
            // The face the ray crossed (on a joint, the nearest-face guess would pick the neighbour's end).
            BlockHitResult crossed = AABB.clip(List.of(box), from, to, BlockPos.ZERO);
            Vec3 at = crossed != null ? crossed.getLocation() : box.contains(from) ? from : null;
            if (at != null) {
                double d = at.distanceToSqr(from);
                if (d < bestDist) {
                    bestDist = d;
                    int index = indexOf(level, placed);
                    if (index >= 0) {
                        Direction hitFace = crossed != null ? crossed.getDirection() : face(box, at);
                        best = new Hit(placed.cell(), index, placed.piece(), hitFace, at,
                                new org.joml.Vector3d(hitFace.getStepX(), hitFace.getStepY(), hitFace.getStepZ()));
                    }
                }
            }
        }
        return best;
    }

    /** The nearest stud of a placed piece the ray meets, as a hit on the face it stands on. */
    private static @Nullable Hit stud(BlockGetter level, BrickWorld.Placed placed, Vec3 from, Vec3 to) {
        Hit best = null;
        for (Connect.StudBox s : Connect.studBoxes(placed)) {
            Obb.Hit h = s.box().clip(from, to);
            if (h != null && (best == null || h.point().distanceToSqr(from) < best.point().distanceToSqr(from))) {
                int index = indexOf(level, placed);
                if (index >= 0) {
                    best = new Hit(placed.cell(), index, placed.piece(), Direction.getApproximateNearest(s.n().x, s.n().y, s.n().z), h.point(), s.n());
                }
            }
        }
        return best;
    }

    private static int indexOf(BlockGetter level, BrickWorld.Placed placed) {
        if (level.getBlockEntity(placed.cell()) instanceof BrickCellBlockEntity owner) {
            List<Piece> list = owner.pieces();
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i) == placed.piece()) {
                    return i;
                }
            }
        }
        return -1;
    }

    /** The face of a box a point on it lies on. */
    public static Direction face(AABB box, Vec3 p) {
        double[] d = {
                Math.abs(p.x - box.minX), Math.abs(p.x - box.maxX),
                Math.abs(p.y - box.minY), Math.abs(p.y - box.maxY),
                Math.abs(p.z - box.minZ), Math.abs(p.z - box.maxZ)};
        Direction[] faces = {Direction.WEST, Direction.EAST, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH};
        int best = 0;
        for (int i = 1; i < 6; i++) {
            if (d[i] < d[best]) {
                best = i;
            }
        }
        return faces[best];
    }
}
