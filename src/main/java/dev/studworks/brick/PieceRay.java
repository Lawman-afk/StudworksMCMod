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

    /** A piece looked at: its owner cell, its index there, the piece, the face hit and the point. */
    public record Hit(BlockPos owner, int index, Piece piece, Direction face, Vec3 point) {
        public AABB box() {
            return new BrickWorld.Placed(owner, piece).box();
        }
    }

    /** What a player looks at within reach: a piece, or null (a block or nothing). */
    public static @Nullable Hit look(Player player) {
        Vec3 from = player.getEyePosition();
        Vec3 to = from.add(player.getViewVector(1f).scale(player.blockInteractionRange()));
        BlockHitResult block = player.level().clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        if (block.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        return find(player.level(), block.getBlockPos(), from, to);
    }

    /** The nearest piece in the cell at {@code pos} that the ray from {@code from} to {@code to} meets, or null. */
    public static @Nullable Hit find(BlockGetter level, BlockPos pos, Vec3 from, Vec3 to) {
        Hit best = null;
        double bestDist = Double.MAX_VALUE;
        List<BrickWorld.Placed> pieces = BrickWorld.piecesIn(level, pos);
        for (BrickWorld.Placed placed : pieces) {
            if (!placed.piece().square() || placed.piece().shape().boxes().size() > 1) {
                // Turned to an angle, or more than one box: the ray against its true body, box by box.
                Obb.Hit hit = null;
                for (Obb o : Obb.of(placed)) {
                    Obb.Hit h = o.clip(from, to);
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
                            best = new Hit(placed.cell(), index, placed.piece(), hit.face(), hit.point());
                        }
                    }
                }
                continue;
            }
            AABB box = placed.box();
            // The face the ray crossed (on a joint, the nearest-face guess would pick the neighbour's end).
            BlockHitResult crossed = AABB.clip(List.of(box), from, to, BlockPos.ZERO);
            Vec3 at = crossed != null ? crossed.getLocation() : box.contains(from) ? from : null;
            if (at != null) {
                double d = at.distanceToSqr(from);
                if (d < bestDist) {
                    bestDist = d;
                    int index = indexOf(level, placed);
                    if (index >= 0) {
                        best = new Hit(placed.cell(), index, placed.piece(), crossed != null ? crossed.getDirection() : face(box, at), at);
                    }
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
