package dev.studworks.instructions;

import java.util.List;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import dev.studworks.brick.BrickWorld;
import dev.studworks.brick.Mould;
import dev.studworks.brick.Piece;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.AABB;

/** A set's pieces placed in the world: its base block and quarter turns (DESIGN §6). */
public final class Model {
    private Model() {}

    /** Where a planned piece goes: measured from the cell its origin falls in. */
    public static BrickWorld.Placed place(Planned p, BlockPos base, int turns) {
        int scale = Piece.DEFAULT_SCALE, l = Mould.STUD * scale;
        Quaternionf turn = new Quaternionf().rotationY((float) (Math.PI / 2 * Math.floorMod(turns, 4)));
        Vector3f at = turn.transform(new Vector3f(p.x(), p.y(), p.z()));
        Quaternionf q = new Quaternionf(turn).mul(new Quaternionf(p.qx(), p.qy(), p.qz(), p.qw()));
        double wx = base.getX() * (double) l + at.x, wy = base.getY() * (double) l + at.y, wz = base.getZ() * (double) l + at.z;
        BlockPos cell = BlockPos.containing(wx / l, wy / l, wz / l);
        Piece piece = new Piece(Math.max(p.mould(), 0), p.colour(), (float) (wx - cell.getX() * (double) l), (float) (wy - cell.getY() * (double) l),
                (float) (wz - cell.getZ() * (double) l), q.x, q.y, q.z, q.w, scale);
        return new BrickWorld.Placed(cell, piece);
    }

    /** Whether a piece of the same mould already stands exactly where a planned piece goes (any colour). */
    public static boolean built(BlockGetter level, Planned p, BlockPos base, int turns) {
        if (!p.known()) {
            return false;
        }
        BrickWorld.Placed want = place(p, base, turns);
        AABB box = want.box();
        for (BlockPos pos : BrickWorld.cells(box)) {
            for (BrickWorld.Placed have : BrickWorld.piecesIn(level, pos)) {
                if (have.piece().mould() == p.mould() && same(have.box(), box)) {
                    return true;
                }
            }
            break;                                          // (every piece reaching in is listed by its first cell)
        }
        return false;
    }

    private static boolean same(AABB a, AABB b) {
        double e = 1e-3;
        return Math.abs(a.minX - b.minX) < e && Math.abs(a.minY - b.minY) < e && Math.abs(a.minZ - b.minZ) < e
                && Math.abs(a.maxX - b.maxX) < e && Math.abs(a.maxY - b.maxY) < e && Math.abs(a.maxZ - b.maxZ) < e;
    }

    /** The step's pieces not built yet. */
    public static List<Planned> left(BlockGetter level, Instructions set, int step, BlockPos base, int turns) {
        if (step < 0 || step >= set.steps().size()) {
            return List.of();
        }
        return set.steps().get(step).stream().filter(p -> !built(level, p, base, turns)).toList();
    }
}
