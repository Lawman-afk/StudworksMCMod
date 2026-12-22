package dev.studworks.brick;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;

import com.mojang.serialization.Codec;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.AABB;

/**
 * A lifted build (the Build Lifter, DESIGN §5): pieces joined to one another, each kept in the frame of the piece it was
 * lifted by (the first, at the origin, unturned), so the build can be set down again by any of its pieces.
 */
public record Assembly(List<Piece> parts) {
    /** The most pieces one lift takes (a whole model: the biggest sets are under 10,000; after the user's word). */
    public static final int MAX = 100_000;

    public static final Codec<Assembly> CODEC = Piece.CODEC.listOf().xmap(Assembly::new, Assembly::parts);
    public static final StreamCodec<ByteBuf, Assembly> STREAM_CODEC = Piece.STREAM_CODEC.apply(ByteBufCodecs.list(MAX)).map(Assembly::new, Assembly::parts);

    public Assembly {
        parts = List.copyOf(parts);
    }

    public boolean isEmpty() {
        return parts.isEmpty();
    }

    /** The build at another size (DESIGN §3): every part keeps its place in LDU, so nothing is lost however often. */
    public Assembly scaled(int scale) {
        return isEmpty() || scale() == scale ? this : new Assembly(parts.stream().map(p -> p.scaled(scale)).toList());
    }

    /** The build's size, studs to a block (its parts are joined, so all of one size). */
    public int scale() {
        return isEmpty() ? Piece.DEFAULT_SCALE : parts.getFirst().scale();
    }

    /** A placed piece's origin (world LDU) and turn. */
    private static Vector3d origin(BrickWorld.Placed p) {
        int l = p.piece().lduPerBlock();
        return new Vector3d(p.cell().getX() * (double) l + p.piece().x(), p.cell().getY() * (double) l + p.piece().y(),
                p.cell().getZ() * (double) l + p.piece().z());
    }

    private static Quaterniond turn(Piece p) {
        return new Quaterniond(p.qx(), p.qy(), p.qz(), p.qw());
    }

    /**
     * Every piece joined to {@code start}, through any chain of joints (a stud in a hole, a pin or axle in a hole, a bar
     * in a clip or hole), {@code start} first; at most {@link #MAX}.
     */
    public static List<BrickWorld.Placed> connected(BlockGetter level, BrickWorld.Placed start) {
        return connected(level, start, MAX);
    }

    /** As {@link #connected(BlockGetter, BrickWorld.Placed)}, at most {@code max} (a preview stops early). */
    public static List<BrickWorld.Placed> connected(BlockGetter level, BrickWorld.Placed start, int max) {
        return connected(level, start, max, Set.of());
    }

    /** As {@link #connected(BlockGetter, BrickWorld.Placed, int)}, never through the pieces in {@code stop}. */
    public static List<BrickWorld.Placed> connected(BlockGetter level, BrickWorld.Placed start, int max, Set<Piece> stop) {
        List<BrickWorld.Placed> out = new ArrayList<>();
        Set<Piece> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        ArrayDeque<BrickWorld.Placed> queue = new ArrayDeque<>();
        queue.add(start);
        seen.add(start.piece());
        while (!queue.isEmpty() && out.size() < max) {
            BrickWorld.Placed p = queue.poll();
            out.add(p);
            AABB around = p.box().inflate(2.0 / p.piece().lduPerBlock());
            for (BlockPos pos : BrickWorld.cells(around)) {
                for (BrickCellBlockEntity.Held held : BrickWorld.heldIn(level, pos)) {
                    BrickWorld.Placed q = held.placed;
                    if (!held.box.intersects(around) || seen.contains(q.piece()) || stop.contains(q.piece())) {
                        continue;
                    }
                    if (Connect.joined(p, q)) {
                        seen.add(q.piece());
                        queue.add(q);
                    }
                }
            }
        }
        return out;
    }

    /**
     * The build of these placed pieces, in the frame of the first, its parts lowest first and then up by height (so its
     * first part, the one that joins by default, can always go on the ground; after the user's word).
     */
    public static Assembly of(List<BrickWorld.Placed> group) {
        List<BrickWorld.Placed> sorted = new ArrayList<>(group);
        sorted.sort(java.util.Comparator.comparingDouble(p -> p.box().minY));
        return of(group.getFirst(), sorted);
    }

    private static Assembly of(BrickWorld.Placed ref, List<BrickWorld.Placed> group) {
        Vector3d o = origin(ref);
        Quaterniond inv = turn(ref.piece()).conjugate();
        List<Piece> parts = new ArrayList<>();
        for (BrickWorld.Placed p : group) {
            Vector3d rel = inv.transform(origin(p).sub(o));
            Quaterniond q = new Quaterniond(inv).mul(turn(p.piece())).normalize();
            parts.add(new Piece(p.piece().mould(), p.piece().colour(), (float) rel.x, (float) rel.y, (float) rel.z,
                    (float) q.x, (float) q.y, (float) q.z, (float) q.w, p.piece().scale()));
        }
        return new Assembly(parts);
    }

    /**
     * The whole build in the world when its part {@code k} stands at {@code at} (a piece of that part's mould and colour,
     * placed where it would go): every part, part {@code k} as {@code at}.
     */
    public List<BrickWorld.Placed> place(int k, BrickWorld.Placed at) {
        Piece pk = parts.get(k);
        // The build's frame in the world: at's transform after the inverse of part k's place in the build.
        Quaterniond qk = turn(pk);
        Quaterniond qWorld = new Quaterniond(turn(at.piece())).mul(new Quaterniond(qk).conjugate());
        Vector3d oWorld = origin(at).sub(qWorld.transform(new Vector3d(pk.x(), pk.y(), pk.z())));
        List<BrickWorld.Placed> out = new ArrayList<>(parts.size());
        for (Piece p : parts) {
            Vector3d o = qWorld.transform(new Vector3d(p.x(), p.y(), p.z())).add(oWorld);
            Quaterniond q = new Quaterniond(qWorld).mul(turn(p)).normalize();
            out.add(BrickWorld.at(p.mould(), p.colour(), o.x, o.y, o.z, new Quaternionf((float) q.x, (float) q.y, (float) q.z, (float) q.w), p.scale()));
        }
        return out;
    }
}
