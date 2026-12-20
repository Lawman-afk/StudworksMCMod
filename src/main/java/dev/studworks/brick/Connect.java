package dev.studworks.brick;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.AABB;

/**
 * Connectors (DESIGN §7): studs into holes. Where a held piece can go on a piece's top or under it (every stud of one
 * on a hole of the other, any turn), the angle rule (a piece held by one stud clicks onto a second stud it comes near),
 * and the stud rule a placement must keep: every stud that meets a piece's underside sits in one of its holes.
 *
 * <p>Everything here is in world LDU (blocks times the scale's LDU per block), x and z only where pieces stand upright.
 */
public final class Connect {
    /** How near a stud must be to a hole to sit in it (LDU): real bricks have play. */
    private static final double TOL = 1.0;
    /** How near two heights must be to be the same level (LDU). */
    private static final double LEVEL = 0.1;
    /** How far the angle rule reaches to click a piece onto a second stud (radians). */
    public static final double CLICK = Math.toRadians(8);
    /** How far from the aim (LDU) a snapped place may lie: about a stud and a half. */
    private static final double REACH = 30;

    private Connect() {}

    /** A place for the held piece: its underside's middle (world LDU) and its turn (radians). */
    public record Spot(double x, double y, double z, double yaw) {}

    /** A placed piece's origin in world LDU. */
    private static double[] origin(BrickWorld.Placed p) {
        int l = p.piece().lduPerBlock();
        return new double[] {p.cell().getX() * (double) l + p.piece().x(), p.cell().getY() * (double) l + p.piece().y(),
                p.cell().getZ() * (double) l + p.piece().z()};
    }

    /** A point of a piece's own frame (x, z), turned by {@code yaw} as {@code rotationY} turns: x' = x cos + z sin. */
    private static double[] turn(double x, double z, double yaw) {
        double c = Math.cos(yaw), s = Math.sin(yaw);
        return new double[] {x * c + z * s, -x * s + z * c};
    }

    /** The world (x, z) of a list of a placed upright piece's points. */
    private static List<double[]> world(BrickWorld.Placed p, List<float[]> points) {
        double[] o = origin(p);
        double yaw = p.piece().yaw();
        List<double[]> out = new ArrayList<>(points.size());
        for (float[] pt : points) {
            double[] t = turn(pt[0], pt[1], yaw);
            out.add(new double[] {o[0] + t[0], o[2] + t[1]});
        }
        return out;
    }

    /**
     * The places a held mould can go on a target piece's top ({@code onTop}) or under it, turned {@code relYaw} from the
     * target, nearest the aim first: each a stud of one in a hole of the other. Turned off the target's quarter turns,
     * the angle rule may click the piece onto a second stud nearby.
     */
    public static List<Spot> onto(BlockGetter level, BrickWorld.Placed target, boolean onTop, Mould held, double relYaw, double aimX, double aimZ) {
        List<Spot> out = new ArrayList<>();
        Piece t = target.piece();
        if (!t.upright()) {
            return out;
        }
        double yaw = t.yaw() + relYaw;
        double[] o = origin(target);
        List<double[]> fixed = world(target, onTop ? t.shape().studPoints() : t.shape().holePoints());
        List<float[]> mine = onTop ? held.holePoints() : held.studPoints();
        double y = onTop ? o[1] + t.shape().height() : o[1] - held.height();
        List<double[]> seen = new ArrayList<>();
        for (double[] f : fixed) {
            if (Math.hypot(f[0] - aimX, f[1] - aimZ) > REACH + held.width() * Mould.STUD + held.depth() * Mould.STUD) {
                continue;
            }
            for (float[] m : mine) {
                double[] r = turn(m[0], m[1], yaw);
                double x = f[0] - r[0], z = f[1] - r[1];
                if (Math.hypot(x - aimX, z - aimZ) > REACH) {
                    continue;
                }
                boolean dup = false;
                for (double[] s : seen) {
                    if (Math.abs(s[0] - x) < 0.01 && Math.abs(s[1] - z) < 0.01) {
                        dup = true;
                        break;
                    }
                }
                if (dup) {
                    continue;
                }
                seen.add(new double[] {x, z});
                double spotYaw = yaw;
                if (onTop && !quarter(relYaw)) {
                    spotYaw = click(level, held, f, m, yaw, y, x, z);
                    if (spotYaw != yaw) {
                        double[] r2 = turn(m[0], m[1], spotYaw);    // (turned about the stud it sits on)
                        x = f[0] - r2[0];
                        z = f[1] - r2[1];
                    }
                }
                out.add(new Spot(x, y, z, spotYaw));
            }
        }
        out.sort(Comparator.comparingDouble(s -> Math.hypot(s.x - aimX, s.z - aimZ)));
        return out;
    }

    /** Whether an angle is a whole number of quarter turns. */
    public static boolean quarter(double a) {
        double q = a / (Math.PI / 2);
        return Math.abs(q - Math.round(q)) < 1e-4;
    }

    /**
     * The angle rule: a held piece sitting on one stud ({@code pivot}, by its hole {@code hole}) at {@code yaw}; if
     * another of its holes comes within {@link #CLICK} of another stud at its level, the turn that seats it there.
     */
    private static double click(BlockGetter level, Mould held, double[] pivot, float[] hole, double yaw, double y, double x, double z) {
        double reach = (held.width() + held.depth()) * Mould.STUD;
        List<double[]> studs = studsAt(level, x, y, z, reach);
        double best = yaw, bestDiff = CLICK;
        for (float[] other : held.holePoints()) {
            double hx = other[0] - hole[0], hz = other[1] - hole[1];
            double r = Math.hypot(hx, hz);
            if (r < 1) {
                continue;
            }
            double own = Math.atan2(-hz, hx);                    // its angle in the piece's frame (rotationY's sense)
            for (double[] s : studs) {
                double sx = s[0] - pivot[0], sz = s[1] - pivot[1];
                if (Math.abs(Math.hypot(sx, sz) - r) > TOL) {
                    continue;
                }
                double need = Math.atan2(-sz, sx) - own;
                double diff = Math.abs(wrap(need - yaw));
                if (diff < bestDiff) {
                    bestDiff = diff;
                    best = yaw + wrap(need - yaw);
                }
            }
        }
        return best;
    }

    private static double wrap(double a) {
        return Math.atan2(Math.sin(a), Math.cos(a));
    }

    /** The studs of upright pieces whose tops are at height {@code y}, within {@code reach} of (x, z). */
    private static List<double[]> studsAt(BlockGetter level, double x, double y, double z, double reach) {
        List<double[]> out = new ArrayList<>();
        int l = Mould.STUD * Piece.DEFAULT_SCALE;
        AABB area = new AABB((x - reach) / l, (y - 1) / l, (z - reach) / l, (x + reach) / l, (y + 1) / l, (z + reach) / l);
        java.util.Set<Piece> done = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (BlockPos pos : BrickWorld.cells(area)) {
            for (BrickWorld.Placed p : BrickWorld.piecesIn(level, pos)) {
                if (!done.add(p.piece()) || !p.piece().upright()) {
                    continue;
                }
                if (Math.abs(origin(p)[1] + p.piece().shape().height() - y) < LEVEL) {
                    out.addAll(world(p, p.piece().shape().studPoints()));
                }
            }
        }
        return out;
    }

    /**
     * The stud rule: null when every stud meeting the piece's underside sits in one of its holes, and every one of its
     * own studs that meets something above sits in a hole there; else why not.
     */
    public static @Nullable String clash(BlockGetter level, BrickWorld.Placed h) {
        Piece hp = h.piece();
        if (!hp.upright()) {
            return null;                                        // (sideways connections come with side studs)
        }
        Mould hm = hp.shape();
        double[] ho = origin(h);
        double bottom = ho[1], top = ho[1] + hm.height();
        int l = hp.lduPerBlock();
        AABB box = h.box();
        AABB around = new AABB(box.minX, box.minY - Mould.STUD_HEIGHT / (double) l, box.minZ, box.maxX, box.maxY + Mould.STUD_HEIGHT / (double) l, box.maxZ);
        List<double[]> mine = null;
        java.util.Set<Piece> done = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (BlockPos pos : BrickWorld.cells(around)) {
            for (BrickWorld.Placed p : BrickWorld.piecesIn(level, pos)) {
                Piece pp = p.piece();
                if (!done.add(pp) || pp == hp || !pp.upright()) {
                    continue;
                }
                double[] po = origin(p);
                if (Math.abs(po[1] + pp.shape().height() - bottom) < LEVEL) {
                    // Its studs under our underside must sit in our holes.
                    for (double[] s : world(p, pp.shape().studPoints())) {
                        if (!seated(s, ho, hp.yaw(), hm)) {
                            return "studs";
                        }
                    }
                } else if (Math.abs(po[1] - top) < LEVEL) {
                    // Our studs under its underside must sit in its holes.
                    if (mine == null) {
                        mine = world(h, hm.studPoints());
                    }
                    for (double[] s : mine) {
                        if (!seated(s, po, pp.yaw(), pp.shape())) {
                            return "studs";
                        }
                    }
                }
            }
        }
        return null;
    }

    /** Whether a stud at world (x, z) is clear of a piece's underside, or sits in one of its holes. */
    private static boolean seated(double[] stud, double[] origin, double yaw, Mould m) {
        double[] lp = turn(stud[0] - origin[0], stud[1] - origin[2], -yaw);
        double reach = Mould.STUD_DIAMETER / 2.0 - TOL;             // (a stud just touching the edge is clear)
        double hw = m.width() * Mould.STUD / 2.0, hd = m.depth() * Mould.STUD / 2.0;
        boolean under = m.round() ? Math.hypot(lp[0], lp[1]) < hw + reach : Math.abs(lp[0]) < hw + reach && Math.abs(lp[1]) < hd + reach;
        if (!under) {
            return true;
        }
        for (float[] hole : m.holePoints()) {
            if (Math.hypot(hole[0] - lp[0], hole[1] - lp[1]) < TOL) {
                return true;
            }
        }
        return false;
    }
}
