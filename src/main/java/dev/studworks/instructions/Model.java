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

/** A set's pieces placed in the world: its base block, quarter turns and size (DESIGN §3, §6). */
public final class Model {
    /** How near two boxes are the same, in blocks at one stud a block (a twelfth of an LDU at any size). */
    private static final double TOL = 0.004;

    private Model() {}

    /**
     * Where a planned piece goes: measured from the cell its origin falls in. A part the mod lacks is drawn as a 1x1
     * brick stand-in on the stud nearest its middle (its size isn't known).
     */
    public static BrickWorld.Placed place(Planned p, BlockPos base, int turns, int scale) {
        int l = Mould.STUD * scale;
        Quaternionf turn = new Quaternionf().rotationY((float) (Math.PI / 2 * Math.floorMod(turns, 4)));
        Vector3f at = turn.transform(new Vector3f(p.x(), p.y(), p.z()));
        Quaternionf q = new Quaternionf(turn).mul(new Quaternionf(p.qx(), p.qy(), p.qz(), p.qw()));
        double wx = base.getX() * (double) l + at.x, wy = base.getY() * (double) l + at.y, wz = base.getZ() * (double) l + at.z;
        if (!p.known()) {
            // On a stud: stud middles lie half a stud off the block edges.
            wx = Math.floor(wx / Mould.STUD) * Mould.STUD + Mould.STUD / 2.0;
            wz = Math.floor(wz / Mould.STUD) * Mould.STUD + Mould.STUD / 2.0;
            q = new Quaternionf();
        }
        BlockPos cell = BlockPos.containing(wx / l, wy / l, wz / l);
        int mould = p.known() ? p.mould() : dev.studworks.brick.Moulds.byPart("3005");
        Piece piece = new Piece(mould, p.colour(), (float) (wx - cell.getX() * (double) l), (float) (wy - cell.getY() * (double) l),
                (float) (wz - cell.getZ() * (double) l), q.x, q.y, q.z, q.w, scale);
        return new BrickWorld.Placed(cell, piece);
    }

    /**
     * Whether a piece of the same mould already stands exactly where a planned piece goes (any colour). A part the mod
     * lacks counts as built once any piece fills its stand-in's place (the player's own substitute).
     */
    public static boolean built(BlockGetter level, Planned p, BlockPos base, int turns, int scale) {
        BrickWorld.Placed want = place(p, base, turns, scale);
        AABB box = want.box();
        if (!p.known()) {
            AABB inside = box.deflate(TOL / scale);
            for (BlockPos pos : BrickWorld.cells(box)) {
                for (BrickWorld.Placed have : BrickWorld.piecesIn(level, pos)) {
                    if (have.box().intersects(inside)) {
                        return true;
                    }
                }
            }
            return false;
        }
        for (BlockPos pos : BrickWorld.cells(box)) {
            for (BrickWorld.Placed have : BrickWorld.piecesIn(level, pos)) {
                if (have.piece().mould() == p.mould() && have.piece().scale() == scale && same(have.box(), box, TOL / scale)) {
                    return true;
                }
            }
            break;                                          // (every piece reaching in is listed by its first cell)
        }
        return false;
    }

    private static boolean same(AABB a, AABB b, double e) {
        return Math.abs(a.minX - b.minX) < e && Math.abs(a.minY - b.minY) < e && Math.abs(a.minZ - b.minZ) < e
                && Math.abs(a.maxX - b.maxX) < e && Math.abs(a.maxY - b.maxY) < e && Math.abs(a.maxZ - b.maxZ) < e;
    }

    /** Whether the whole model stands: every step's pieces built (stand-ins filled). */
    public static boolean finished(BlockGetter level, Instructions set, BlockPos base, int turns, int scale) {
        for (int s = set.steps().size() - 1; s >= 0; s--) {     // (the last steps are the likeliest to be unbuilt)
            if (!left(level, set, s, base, turns, scale).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** The step's pieces not built yet. */
    public static List<Planned> left(BlockGetter level, Instructions set, int step, BlockPos base, int turns, int scale) {
        if (step < 0 || step >= set.steps().size()) {
            return List.of();
        }
        return set.steps().get(step).stream().filter(p -> !built(level, p, base, turns, scale)).toList();
    }
}
