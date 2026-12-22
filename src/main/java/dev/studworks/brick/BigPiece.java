package dev.studworks.brick;

import java.lang.ref.SoftReference;
import java.util.List;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

/**
 * A piece that reaches over many blocks (a baseplate, or nearly any piece at one stud a block). Each block it passes
 * through draws its own share: lit by that block's own light, and gone from sight only when that block is (drawn whole
 * by the one block that owns it, it vanished with that block's part of the world, and a mod that packs the world's
 * meshes tightly has no room for corners so far out).
 */
public final class BigPiece {
    /** The most blocks a piece may be long and still be drawn by its own block alone. */
    private static final double SMALL = 3.01;

    public final Piece piece;
    /** The bodies that may sit on its studs, in blocks from its cell. */
    public final List<AABB> covers;
    private final AABB box;
    /** Its faces by block, once worked out (client.BigMesher's; let go of when memory runs short). */
    private volatile @Nullable SoftReference<Object> faces;

    public BigPiece(Piece piece, List<AABB> covers) {
        this.piece = piece;
        this.covers = List.copyOf(covers);
        this.box = piece.bodyBox();
    }

    public static boolean is(Piece p) {
        if (p.mini()) {
            return false;
        }
        // (its reach first: most pieces are far too small, and need no turning)
        float[] b = p.shape().bounds();
        double dx = b[3] - b[0], dy = b[4] - b[1], dz = b[5] - b[2], l = p.lduPerBlock() * SMALL;
        if (dx * dx + dy * dy + dz * dz < l * l) {
            return false;
        }
        AABB a = p.bodyBox();
        return a.getXsize() > SMALL || a.getYsize() > SMALL || a.getZsize() > SMALL;
    }

    /** Whether its body reaches into a block (measured from its cell). */
    boolean reaches(BlockPos c) {
        return box.maxX > c.getX() + 1e-4 && box.minX < c.getX() + 1 - 1e-4 && box.maxY > c.getY() + 1e-4 && box.minY < c.getY() + 1 - 1e-4
                && box.maxZ > c.getZ() + 1e-4 && box.minZ < c.getZ() + 1 - 1e-4;
    }

    /** Its body's box, in blocks from its cell. */
    public AABB box() {
        return box;
    }

    public @Nullable Object faces() {
        SoftReference<Object> f = faces;
        return f == null ? null : f.get();
    }

    public void faces(Object f) {
        faces = new SoftReference<>(f);
    }
}
