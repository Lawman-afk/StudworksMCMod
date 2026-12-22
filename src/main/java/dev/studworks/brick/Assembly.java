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
import dev.studworks.legacy.net.ByteBufCodecs;
import dev.studworks.legacy.net.StreamCodec;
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
        return isEmpty() ? Piece.DEFAULT_SCALE : dev.studworks.legacy.J21.first(parts).scale();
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
        Walk walk = new Walk(start, max, stop);
        walk.run(level, Long.MAX_VALUE);
        return walk.out;
    }

    /** Finding the pieces joined to one, a while at a time (a preview must not hold up the frame). */
    public static final class Walk {
        private final List<BrickWorld.Placed> out = new ArrayList<>();
        private final Set<Piece> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        private final ArrayDeque<BrickWorld.Placed> queue = new ArrayDeque<>();
        private final int max;
        private final Set<Piece> stop;

        public Walk(BrickWorld.Placed start, int max, Set<Piece> stop) {
            this.max = max;
            this.stop = stop;
            queue.add(start);
            seen.add(start.piece());
        }

        /** The pieces found so far, the first the one started from. */
        public List<BrickWorld.Placed> found() {
            return out;
        }

        public boolean has(Piece p) {
            return seen.contains(p);
        }

        /** Goes on until all are found (true) or {@code System.nanoTime()} passes {@code until}. */
        public boolean run(BlockGetter level, long until) {
            while (!queue.isEmpty() && out.size() < max) {
                if (until != Long.MAX_VALUE && System.nanoTime() > until) {
                    return false;
                }
                BrickWorld.Placed p = queue.poll();
                out.add(p);
                AABB around = p.box().inflate(2.0 / p.piece().lduPerBlock());
                for (BrickCellBlockEntity.Held held : BrickWorld.near(level, around, null)) {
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
            return true;
        }
    }

    /**
     * The build of these placed pieces, in the frame of the first, its parts lowest first and then up by height (so its
     * first part, the one that joins by default, can always go on the ground; after the user's word).
     */
    public static Assembly of(List<BrickWorld.Placed> group) {
        List<BrickWorld.Placed> sorted = new ArrayList<>(group);
        sorted.sort(java.util.Comparator.comparingDouble(p -> p.box().minY));
        return of(dev.studworks.legacy.J21.first(group), sorted);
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
        Frame f = frame(k, at);
        List<BrickWorld.Placed> out = new ArrayList<>(parts.size());
        for (Piece p : parts) {
            out.add(f.place(p));
        }
        return out;
    }

    /** Where the whole build stands when its part {@code k} stands at {@code at}. */
    public Frame frame(int k, BrickWorld.Placed at) {
        Piece pk = parts.get(k);
        // The build's frame in the world: at's transform after the inverse of part k's place in the build.
        Quaterniond qWorld = new Quaterniond(turn(at.piece())).mul(turn(pk).conjugate());
        return new Frame(qWorld, origin(at).sub(qWorld.transform(new Vector3d(pk.x(), pk.y(), pk.z()))));
    }

    /** A build's place in the world: its turn, and its origin (world LDU). */
    public record Frame(Quaterniond turn, Vector3d origin) {
        BrickWorld.Placed place(Piece p) {
            Vector3d o = turn.transform(new Vector3d(p.x(), p.y(), p.z())).add(origin);
            Quaterniond q = new Quaterniond(turn).mul(Assembly.turn(p)).normalize();
            return BrickWorld.at(p.mould(), p.colour(), o.x, o.y, o.z, new Quaternionf((float) q.x, (float) q.y, (float) q.z, (float) q.w), p.scale());
        }
    }

    /**
     * Whether the build fits in the world at a place, worked out a while at a time: thousands of pieces in one frame
     * were the lag the user met holding a 3,072-brick miniature against its copy (2026-12-22).
     */
    public final class Fit {
        private final Frame frame;
        private final int first;
        private int next = -2;
        private @org.jspecify.annotations.Nullable Boolean fits;

        /** With its part {@code k} at {@code at}. */
        public Fit(int k, BrickWorld.Placed at) {
            this.frame = frame(k, at);
            this.first = k;
        }

        /** Goes on until {@code System.nanoTime()} passes {@code until} (always a little way); null if not known yet. */
        public @org.jspecify.annotations.Nullable Boolean run(net.minecraft.world.level.Level level, long until) {
            int done = 0;
            while (fits == null) {
                if ((++done & 15) == 0 && until != Long.MAX_VALUE && System.nanoTime() > until) {
                    return null;
                }
                // The joining part first, then the one in the way last time: a place that fails mostly fails at once.
                int i = next == -2 ? first : next == -1 ? Math.min(blocker, parts.size() - 1) : next;
                next++;
                BrickWorld.Placed o = frame.place(parts.get(i)).owned();
                if (!BrickWorld.inAir(level, o) && BrickWorld.blocked(level, o) != null) {
                    blocker = i;
                    fits = false;
                } else if (next >= parts.size()) {
                    fits = true;
                }
            }
            return fits;
        }
    }

    /** The part last found in the way (a hint only). */
    private static int blocker;
}
