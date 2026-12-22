package dev.studworks.instructions;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.jspecify.annotations.Nullable;

import dev.studworks.brick.BrickWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Whether a piece goes where the book's set puts it. Real sets press parts together closer than the checks for loose
 * building allow (about one piece in twenty-five of ten sets tried was refused, for hundreds of small reasons), so a
 * piece at its very place in the set may touch the set's other pieces; blocks and anyone else's pieces still stop it.
 */
public final class SetFit {
    /** A set standing somewhere: its pieces' moulds and middles, and the room its stand-ins take. */
    private record Places(String set, BlockPos base, int turns, int scale, int[] moulds, Vec3[] middles, List<AABB> standIns) {
        boolean of(BookData d) {
            return set.equals(d.set()) && scale == d.scale() && turns == d.turns() && d.base().equals(Optional.of(base));
        }
    }

    /** The last set asked about (client and server ask about the same one; a set's id is made from its contents). */
    private static volatile @Nullable Places last;

    private SetFit() {}

    /** Why the piece can't go there while building the book's set, or null when it can. */
    public static @Nullable String blocked(Level level, Instructions set, BookData d, BrickWorld.Placed placed) {
        String why = BrickWorld.blocked(level, placed);
        if (why == null || why.equals("block") || why.equals("out_of_world") || d.base().isEmpty() || placed.piece().scale() != d.scale()) {
            return why;
        }
        Places places = last;
        if (places == null || !places.of(d)) {
            places = places(set, d);
            last = places;
        }
        double near = 0.02 * 4 / d.scale();                      // (under half an LDU)
        Vec3 c = placed.box().getCenter();
        if (!planned(places, placed.piece().mould(), c, near)) {
            return why;
        }
        for (BrickWorld.Placed other : BrickWorld.piecesNear(level, placed.box().inflate(0.2 * 4 / d.scale()))) {
            Vec3 o = other.box().getCenter();
            if (other.piece().mould() == placed.piece().mould() && o.distanceToSqr(c) < near * near) {
                return why;                                     // (it stands there already)
            }
            if (!planned(places, other.piece().mould(), o, near) && places.standIns.stream().noneMatch(b -> b.intersects(other.box()))) {
                return why;
            }
        }
        return null;
    }

    private static boolean planned(Places places, int mould, Vec3 middle, double near) {
        for (int i = 0; i < places.moulds.length; i++) {
            if (places.moulds[i] == mould && places.middles[i].distanceToSqr(middle) < near * near) {
                return true;
            }
        }
        return false;
    }

    private static Places places(Instructions set, BookData d) {
        BlockPos base = d.base().orElseThrow();
        List<Planned> known = new ArrayList<>();
        List<AABB> standIns = new ArrayList<>();
        for (List<Planned> step : set.steps()) {
            for (Planned p : step) {
                if (p.known()) {
                    known.add(p);
                } else {
                    standIns.add(Model.place(p, base, d.turns(), d.scale()).box());
                }
            }
        }
        int[] moulds = new int[known.size()];
        Vec3[] middles = new Vec3[known.size()];
        for (int i = 0; i < moulds.length; i++) {
            moulds[i] = known.get(i).mould();
            middles[i] = Model.place(known.get(i), base, d.turns(), d.scale()).box().getCenter();
        }
        return new Places(d.set(), base, d.turns(), d.scale(), moulds, middles, standIns);
    }
}
