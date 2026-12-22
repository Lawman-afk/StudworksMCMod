package dev.studworks.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.joml.Vector3f;

import dev.studworks.brick.Mould;
import dev.studworks.brick.Palette;
import dev.studworks.brick.Piece;
import net.minecraft.world.phys.AABB;

/**
 * Which faces of a miniature nobody can see (DESIGN §3): those against another piece, and the hollow under a piece whose
 * underside is covered. A shrunk set has thousands of pieces in a block or two; most of their faces are inside it.
 */
final class Hidden {
    /** Boxes are looked up by a grid of so many to the block. */
    private final int grid;

    private record Box(AABB box, @Nullable Piece of) {}

    private final Map<Long, List<Box>> near = new HashMap<>();
    private final Vector3f v = new Vector3f();

    Hidden(List<Piece> pieces, List<AABB> covers, int grid) {
        this.grid = grid;
        covers.forEach(b -> add(b, null));
        for (Piece p : pieces) {
            if (!Palette.get(p.colour()).transparent() && !p.shape().holePoints().isEmpty()) {
                p.bodyBoxes().forEach(b -> add(b, p));
            }
        }
    }

    private void add(AABB b, @Nullable Piece of) {
        Box box = new Box(b, of);
        for (int x = at(b.minX); x <= at(b.maxX); x++) {
            for (int y = at(b.minY); y <= at(b.maxY); y++) {
                for (int z = at(b.minZ); z <= at(b.maxZ); z++) {
                    near.computeIfAbsent(key(x, y, z), k -> new ArrayList<>()).add(box);
                }
            }
        }
    }

    private int at(double v) {
        return (int) Math.floor(v * grid);
    }

    private static long key(int x, int y, int z) {
        return (x & 0x1FFFFFL) << 42 | (y & 0x1FFFFFL) << 21 | z & 0x1FFFFFL;
    }

    /** Whether a point (blocks, the cell's frame) is inside another piece than {@code self}. */
    boolean inside(double x, double y, double z, @Nullable Piece self) {
        for (Box b : near.getOrDefault(key(at(x), at(y), at(z)), List.of())) {
            if (b.of != self && b.box.contains(x, y, z)) {
                return true;
            }
        }
        return false;
    }

    /** Whether every hole of a piece's underside is against another piece: its hollow can't be seen. */
    boolean closedBelow(Piece p) {
        List<float[]> holes = p.shape().holePoints();
        double s = 1.0 / p.lduPerBlock();
        for (float[] h : holes) {
            p.toCell(h[0], Mould.holeY(h) - 1, h[1], v).mul((float) s);
            if (!inside(v.x, v.y, v.z, p)) {
                return false;
            }
        }
        return !holes.isEmpty();
    }

    /** A sink that lets only the faces of {@code p} through that can be seen. */
    PieceMesher.Sink visible(Piece p, PieceMesher.Sink to) {
        float e = 0.3f / p.lduPerBlock();
        boolean closed = closedBelow(p);
        List<AABB> own = closed ? p.bodyBoxes().stream().map(b -> b.deflate(1.5 / p.lduPerBlock())).toList() : List.of();
        Vector3f mid = new Vector3f(), at = new Vector3f();
        return (a, b, c, d, n, facing, colour) -> {
            mid.set(a).add(b).add(c).add(d).mul(0.25f);
            boolean all = true;
            for (int i = 0; i < 5 && all; i++) {
                at.set(mid);
                if (i > 0) {
                    at.lerp(i == 1 ? a : i == 2 ? b : i == 3 ? c : d, 0.85f);
                }
                at.fma(e, n);
                all = inside(at.x, at.y, at.z, p);
                for (int k = 0; k < own.size() && !all; k++) {
                    all = own.get(k).contains(at.x, at.y, at.z);
                }
            }
            if (!all) {
                to.quad(a, b, c, d, n, facing, colour);
            }
        };
    }
}
