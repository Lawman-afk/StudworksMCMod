package dev.studworks.brick;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.AABB;

/**
 * Connectors (DESIGN §7): studs into holes, any way up. Where a held piece can go on a piece's studs (on top or on its
 * side: the held piece then lies with its underside to them) or under it (its top studs in the piece's holes), any turn
 * about the joint; the angle rule (a piece held by one stud clicks onto a second it comes near); and the stud rule a
 * placement must keep: every stud that meets a piece's underside sits in one of its holes.
 *
 * <p>Everything here is in world LDU (blocks times the scale's LDU per block).
 */
public final class Connect {
    /** How near a stud must be to a hole to sit in it (LDU): real bricks have play. */
    private static final double TOL = 1.0;
    /** How near a point must be to a plane to lie on it (LDU). */
    private static final double LEVEL = 0.1;
    /** How far the angle rule reaches to click a piece onto a second stud (radians). */
    public static final double CLICK = Math.toRadians(8);
    /** How far from the aim (LDU) a snapped place may lie: about a stud and a half. */
    private static final double REACH = 30;

    private Connect() {}

    /**
     * A place for the held piece: its underside's middle (world LDU) and its turn; {@code rank} orders the places (how far
     * from the aim), and {@code pin} is where its anchor sits (the stud or hole it joins at, world LDU).
     */
    public record Spot(double x, double y, double z, Quaternionf turn, double rank, Vector3d pin) {
        /** Its turn about the vertical (radians), for upright pieces. */
        public double yaw() {
            org.joml.Vector3f ax = turn.transform(new org.joml.Vector3f(1, 0, 0));
            return Math.atan2(-ax.z, ax.x);
        }
    }

    /** A connector in the world: where (LDU) and which way it points (unit). */
    private record Point(Vector3d at, Vector3d n) {}

    /** A placed piece's origin in world LDU. */
    private static Vector3d origin(BrickWorld.Placed p) {
        int l = p.piece().lduPerBlock();
        return new Vector3d(p.cell().getX() * (double) l + p.piece().x(), p.cell().getY() * (double) l + p.piece().y(),
                p.cell().getZ() * (double) l + p.piece().z());
    }

    private static Quaterniond turn(Piece p) {
        return new Quaterniond(p.qx(), p.qy(), p.qz(), p.qw());
    }

    /** A placed piece's studs in the world. */
    private static List<Point> studs(BrickWorld.Placed p) {
        Vector3d o = origin(p);
        Quaterniond q = turn(p.piece());
        List<Point> out = new ArrayList<>();
        for (Mould.Stud s : p.piece().shape().allStuds()) {
            out.add(new Point(q.transform(new Vector3d(s.x(), s.y(), s.z())).add(o), q.transform(new Vector3d(s.nx(), s.ny(), s.nz()))));
        }
        return out;
    }

    /** A Technic joint in the world: its middle (LDU), its axis (unit) and whether it is an axle's (cross). */
    record Axis(Vector3d at, Vector3d axis, boolean cross) {}

    /** A placed piece's Technic joints (its pin holes, or its shaft segments) in the world. */
    static List<Axis> joints(BrickWorld.Placed p, List<Mould.Joint> js) {
        Vector3d o = origin(p);
        Quaterniond q = turn(p.piece());
        List<Axis> out = new ArrayList<>(js.size());
        for (Mould.Joint j : js) {
            out.add(new Axis(q.transform(new Vector3d(j.x(), j.y(), j.z())).add(o), q.transform(new Vector3d(j.ax(), j.ay(), j.az())), j.cross()));
        }
        return out;
    }

    /** Whether a shaft segment fits a hole: on its axis, at its middle; a pin's needs a round hole. */
    static boolean fits(Axis shaft, Axis hole) {
        return Math.abs(shaft.axis.dot(hole.axis)) > 0.999 && shaft.at.distance(hole.at) < TOL && (shaft.cross || !hole.cross);
    }

    /**
     * Whether shaft segment {@code seg} of a placed piece sits in one of another piece's holes (BrickWorld.blocked
     * lets them overlap there).
     */
    public static boolean seated(BrickWorld.Placed shaftPiece, int seg, BrickWorld.Placed holePiece) {
        List<Mould.Joint> js = shaftPiece.piece().shape().shafts();
        if (seg >= js.size() || holePiece.piece().shape().pinHoles().isEmpty()) {
            return false;
        }
        Axis s = joints(shaftPiece, List.of(js.get(seg))).getFirst();
        for (Axis h : joints(holePiece, holePiece.piece().shape().pinHoles())) {
            if (fits(s, h)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Technic places (DESIGN §7): a held pin or axle into a target's hole that opens on the aimed face (a segment in
     * the hole, the rest standing out of the face; the anchor picks which segment), or a held piece with holes onto a
     * target pin's or axle's free segment (the anchor picks which hole). A pin turns freely in a round hole, so the
     * angle ({@code rel}) turns the held piece about the axis.
     */
    private static void technic(BlockGetter level, BrickWorld.Placed target, Direction face, Mould held, double rel, Vector3d aim, int anchor,
                                List<Spot> out) {
        Mould tm = target.piece().shape();
        List<Vector3d> seen = new ArrayList<>();
        Vector3d faceN = new Vector3d(face.getStepX(), face.getStepY(), face.getStepZ());
        List<Mould.Joint> shafts = held.shafts();
        if (!shafts.isEmpty() && !tm.pinHoles().isEmpty()) {
            for (Axis h : joints(target, tm.pinHoles())) {
                if (Math.abs(h.axis.dot(faceN)) < 0.999) {
                    continue;
                }
                // Segment j at the hole's middle, the shaft either way round (its x out of the face, or into it), so
                // either end can go in: the anchor key steps through every segment both ways (after the user's look:
                // an axle pin's round end could not go in). Unanchored, the most standing out comes first.
                List<int[]> ways = shaftWays(shafts.size());
                for (int w = 0; w < ways.size(); w++) {
                    if (anchor >= 0 && w != Math.floorMod(anchor, ways.size())) {
                        continue;
                    }
                    int j = ways.get(w)[0], dir = ways.get(w)[1];
                    Mould.Joint sj = shafts.get(j);
                    if (!sj.cross() && h.cross) {
                        continue;                               // (a pin's segment in an axle hole)
                    }
                    Vector3d way = new Vector3d(faceN).mul(dir);
                    Quaterniond q = new Quaterniond().rotateAxis(rel, faceN.x, faceN.y, faceN.z).mul(new Quaterniond().rotationTo(1, 0, 0, way.x, way.y, way.z));
                    Vector3d at = new Vector3d(h.at).sub(q.transform(new Vector3d(sj.x(), sj.y(), sj.z())));
                    put(out, seen, at, q, across(new Vector3d(h.at).sub(aim), faceN) + w * 0.01, h.at);
                }
            }
        }
        List<Mould.Joint> holes = held.pinHoles();
        if (!holes.isEmpty() && !tm.shafts().isEmpty()) {
            List<Axis> segs = joints(target, tm.shafts());
            for (Axis s : segs) {
                if (taken(level, target, s)) {
                    continue;
                }
                Vector3d a = s.axis;
                for (int i = 0; i < holes.size(); i++) {
                    if (anchor >= 0 && i != Math.floorMod(anchor, holes.size())) {
                        continue;
                    }
                    Mould.Joint hj = holes.get(i);
                    if (hj.cross() && !s.cross) {
                        continue;                               // (an axle hole on a pin)
                    }
                    Quaterniond q = new Quaterniond().rotateAxis(rel, a.x, a.y, a.z).mul(new Quaterniond().rotationTo(hj.ax(), hj.ay(), hj.az(), a.x, a.y, a.z));
                    Vector3d at = new Vector3d(s.at).sub(q.transform(new Vector3d(hj.x(), hj.y(), hj.z())));
                    put(out, seen, at, q, new Vector3d(s.at).distance(aim) + at.distance(aim) * 0.01, s.at);   // (the body toward the aim)
                }
            }
        }
    }

    /**
     * The ways a shaft of {@code n} segments goes into a hole: {segment, 1} with its x out of the face (the segments
     * after it stand out), {segment, -1} the other way round; the most standing out first, then segment order.
     */
    public static List<int[]> shaftWays(int n) {
        List<int[]> ways = new ArrayList<>();
        for (int j = 0; j < n; j++) {
            ways.add(new int[] {j, 1});
            ways.add(new int[] {j, -1});
        }
        ways.sort(Comparator.comparingInt((int[] w) -> -(w[1] > 0 ? n - 1 - w[0] : w[0])).thenComparingInt(w -> w[1] > 0 ? 0 : 1).thenComparingInt(w -> w[0]));
        return ways;
    }

    /** Whether a shaft segment already sits in some other piece's hole. */
    private static boolean taken(BlockGetter level, BrickWorld.Placed shaftPiece, Axis seg) {
        int l = shaftPiece.piece().lduPerBlock();
        AABB area = new AABB(seg.at.x / l - 0.3, seg.at.y / l - 0.3, seg.at.z / l - 0.3, seg.at.x / l + 0.3, seg.at.y / l + 0.3, seg.at.z / l + 0.3);
        java.util.Set<Piece> done = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (BlockPos pos : BrickWorld.cells(area)) {
            for (BrickWorld.Placed p : BrickWorld.piecesIn(level, pos)) {
                if (p.piece() == shaftPiece.piece() || !done.add(p.piece()) || p.piece().shape().pinHoles().isEmpty()) {
                    continue;
                }
                for (Axis h : joints(p, p.piece().shape().pinHoles())) {
                    if (fits(seg, h)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** A Technic spot, once. */
    private static void put(List<Spot> out, List<Vector3d> seen, Vector3d at, Quaterniond q, double rank, Vector3d pin) {
        if (rank > REACH * 3) {
            return;
        }
        for (Vector3d v : seen) {
            if (v.distance(at) < 0.01) {
                return;
            }
        }
        seen.add(at);
        out.add(new Spot(at.x, at.y, at.z, new Quaternionf((float) q.x, (float) q.y, (float) q.z, (float) q.w), rank, new Vector3d(pin)));
    }

    /** A placed piece's holes in the world (they point down out of its underside). */
    private static List<Point> holes(BrickWorld.Placed p) {
        Vector3d o = origin(p);
        Quaterniond q = turn(p.piece());
        Vector3d down = q.transform(new Vector3d(0, -1, 0));
        List<Point> out = new ArrayList<>();
        for (float[] h : p.piece().shape().holePoints()) {
            out.add(new Point(q.transform(new Vector3d(h[0], Mould.holeY(h), h[1])).add(o), down));
        }
        return out;
    }

    /** The turn taking the piece frame's up (0, 1, 0) to a stud's own direction (n, in the piece's frame). */
    private static Quaterniond upTo(double nx, double ny, double nz) {
        return new Quaterniond().rotationTo(0, 1, 0, nx, ny, nz);
    }

    /**
     * The places a held mould can go against a target piece's face {@code face}, turned {@code rel} about the joint,
     * nearest the aim first: on the target's studs that point out of that face (the held piece's holes on them), or,
     * on its underside, under its holes (the held piece's top studs in them). Off the quarter turns the angle rule may
     * click the piece onto a second stud.
     */
    public static List<Spot> onto(BlockGetter level, BrickWorld.Placed target, Direction face, Mould held, double rel, Vector3d aim) {
        return onto(level, target, face, held, rel, aim, -1);
    }

    /**
     * As {@link #onto(BlockGetter, BrickWorld.Placed, Direction, Mould, double, Vector3d)}, with the held piece's anchor
     * chosen: {@code anchor} picks which of its holes (or, under a piece, its top studs) joins, and that joint goes to the
     * target's stud (or hole) nearest the aim; -1 lets the piece's middle go nearest the aim instead.
     */
    public static List<Spot> onto(BlockGetter level, BrickWorld.Placed target, Direction face, Mould held, double rel, Vector3d aim, int anchor) {
        List<Spot> out = new ArrayList<>();
        technic(level, target, face, held, rel, aim, anchor, out);
        Piece t = target.piece();
        Quaterniond qt = turn(t);
        Vector3d faceN = new Vector3d(face.getStepX(), face.getStepY(), face.getStepZ());
        Vector3d tDown = qt.transform(new Vector3d(0, -1, 0));
        List<Vector3d> seen = new ArrayList<>();
        if (tDown.dot(faceN) > 0.999) {
            // Under the target: the held piece upright as the target is, its top studs in the target's holes.
            Quaterniond q = new Quaterniond(qt).rotateY(rel);
            List<Mould.Stud> tops = held.allStuds().stream().filter(Mould.Stud::onTop).toList();
            for (Point hole : holes(target)) {
                for (int i = 0; i < tops.size(); i++) {
                    if (anchor >= 0 && i != Math.floorMod(anchor, tops.size())) {
                        continue;
                    }
                    Mould.Stud s = tops.get(i);
                    Vector3d at = new Vector3d(hole.at).sub(q.transform(new Vector3d(s.x(), s.y(), s.z())));
                    add(out, seen, at, q, faceN, aim, anchor >= 0 ? hole.at : null);
                }
            }
        } else {
            for (Mould.Stud s : t.shape().allStuds()) {
                Vector3d n = qt.transform(new Vector3d(s.nx(), s.ny(), s.nz()));
                if (n.dot(faceN) < 0.999) {
                    continue;
                }
                // The held piece lies with its up along the stud: the target's turn, up to the stud, then turned about it.
                Quaterniond q = new Quaterniond(qt).mul(upTo(s.nx(), s.ny(), s.nz())).rotateY(rel);
                Vector3d sAt = qt.transform(new Vector3d(s.x(), s.y(), s.z())).add(origin(target));
                if (sAt.distance(aim) > REACH + (held.width() + held.depth()) * Mould.STUD) {
                    continue;
                }
                List<float[]> holes = held.holePoints();
                for (int i = 0; i < holes.size(); i++) {
                    if (anchor >= 0 && i != Math.floorMod(anchor, holes.size())) {
                        continue;
                    }
                    float[] h = holes.get(i);
                    Vector3d at = new Vector3d(sAt).sub(q.transform(new Vector3d(h[0], Mould.holeY(h), h[1])));
                    Quaterniond qq = q;
                    if (!quarter(rel)) {
                        double turnBy = click(level, held, sAt, h, q, n);
                        if (turnBy != 0) {
                            qq = new Quaterniond(q).rotateY(turnBy);    // (about the stud it sits on)
                            at = new Vector3d(sAt).sub(qq.transform(new Vector3d(h[0], Mould.holeY(h), h[1])));
                        }
                    }
                    add(out, seen, at, qq, n, aim, anchor >= 0 ? sAt : null);
                }
            }
        }
        out.sort(Comparator.comparingDouble(Spot::rank));
        return out;
    }

    /**
     * A spot, once (several stud-hole pairs give the same place), if it lies near the aim across the joint: its middle,
     * or with an anchor chosen ({@code pin} not null), the joint.
     */
    private static void add(List<Spot> out, List<Vector3d> seen, Vector3d at, Quaterniond q, Vector3d n, Vector3d aim, @Nullable Vector3d pin) {
        double rank = across(new Vector3d(pin != null ? pin : at).sub(aim), n);
        if (rank > REACH) {
            return;
        }
        for (Vector3d v : seen) {
            if (v.distance(at) < 0.01) {
                return;
            }
        }
        seen.add(at);
        out.add(new Spot(at.x, at.y, at.z, new Quaternionf((float) q.x, (float) q.y, (float) q.z, (float) q.w), rank,
                pin != null ? new Vector3d(pin) : new Vector3d(at)));
    }

    /** The length of a vector's part across a direction (in the plane it is the normal of). */
    private static double across(Vector3d v, Vector3d n) {
        double along = v.dot(n);
        return Math.sqrt(Math.max(0, v.lengthSquared() - along * along));
    }

    /** Whether an angle is a whole number of quarter turns. */
    public static boolean quarter(double a) {
        double q = a / (Math.PI / 2);
        return Math.abs(q - Math.round(q)) < 1e-4;
    }

    /**
     * The angle rule: a held piece sitting on one stud ({@code pivot}, by its hole {@code hole}) turned {@code q}; if
     * another of its holes comes within {@link #CLICK} of another stud pointing the same way on the same plane, the
     * further turn about the stud that seats it there (radians), else 0.
     */
    private static double click(BlockGetter level, Mould held, Vector3d pivot, float[] hole, Quaterniond q, Vector3d n) {
        double reach = (held.width() + held.depth()) * Mould.STUD;
        List<Point> near = studsNear(level, pivot, reach);
        double best = 0, bestDiff = CLICK;
        for (float[] other : held.holePoints()) {
            Vector3d w = q.transform(new Vector3d(other[0] - hole[0], 0, other[1] - hole[1]));
            double rise = Mould.holeY(other) - Mould.holeY(hole);         // (a hole higher up meets a stud higher up)
            double r = w.length();
            if (r < 1) {
                continue;
            }
            for (Point s : near) {
                if (s.n.dot(n) < 0.999 || Math.abs(new Vector3d(s.at).sub(pivot).dot(n) - rise) > LEVEL) {
                    continue;
                }
                Vector3d u = new Vector3d(s.at).sub(pivot);
                u.sub(new Vector3d(n).mul(u.dot(n)));
                if (Math.abs(u.length() - r) > TOL) {
                    continue;
                }
                double d = Math.atan2(n.dot(new Vector3d(w).cross(u)), w.dot(u));     // from w to u, about n
                if (Math.abs(d) < bestDiff) {
                    bestDiff = Math.abs(d);
                    best = d;
                }
            }
        }
        return best;
    }

    /** Every stud within {@code reach} LDU of a point. */
    private static List<Point> studsNear(BlockGetter level, Vector3d at, double reach) {
        List<Point> out = new ArrayList<>();
        int l = Mould.STUD * Piece.DEFAULT_SCALE;
        AABB area = new AABB((at.x - reach) / l, (at.y - reach) / l, (at.z - reach) / l, (at.x + reach) / l, (at.y + reach) / l, (at.z + reach) / l);
        java.util.Set<Piece> done = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (BlockPos pos : BrickWorld.cells(area)) {
            for (BrickWorld.Placed p : BrickWorld.piecesIn(level, pos)) {
                if (done.add(p.piece())) {
                    out.addAll(studs(p));
                }
            }
        }
        return out;
    }

    /**
     * The stud rule: null when every stud meeting the piece's underside sits in one of its holes, and every one of its
     * own studs that meets another piece's underside sits in a hole there; else why not.
     */
    public static @Nullable String clash(BlockGetter level, BrickWorld.Placed h) {
        Piece hp = h.piece();
        int l = hp.lduPerBlock();
        AABB around = h.piece().fullBox().move(h.cell().getX(), h.cell().getY(), h.cell().getZ()).inflate(Mould.STUD_HEIGHT / (double) l);
        List<Point> mine = null;
        java.util.Set<Piece> done = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (BlockPos pos : BrickWorld.cells(around)) {
            for (BrickWorld.Placed p : BrickWorld.piecesIn(level, pos)) {
                Piece pp = p.piece();
                if (!done.add(pp) || pp == hp) {
                    continue;
                }
                // Its studs on our underside must sit in our holes.
                for (Point s : studs(p)) {
                    if (!seated(s, h)) {
                        return "studs";
                    }
                }
                // Our studs on its underside must sit in its holes.
                if (mine == null) {
                    mine = studs(h);
                }
                for (Point s : mine) {
                    if (!seated(s, p)) {
                        return "studs";
                    }
                }
            }
        }
        return null;
    }

    /**
     * Studs are solid: null when none of the piece's studs goes into another piece's body or stud, and no other
     * piece's stud goes into its body, except a stud sitting in a hole of the underside it meets; else why not.
     * (Found by the user: a 1x1 brick with studs on 4 sides went right next to another, their studs in each other.)
     */
    public static @Nullable String studsHit(BlockGetter level, BrickWorld.Placed h) {
        Piece hp = h.piece();
        int l = hp.lduPerBlock();
        AABB around = hp.fullBox().move(h.cell().getX(), h.cell().getY(), h.cell().getZ()).inflate(Mould.STUD_HEIGHT / (double) l);
        List<Obb> hBody = null;
        List<Point> hStuds = studs(h);
        List<Obb> hStudBoxes = studBoxes(hStuds, l);
        java.util.Set<Piece> done = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (BlockPos pos : BrickWorld.cells(around)) {
            for (BrickWorld.Placed p : BrickWorld.piecesIn(level, pos)) {
                Piece pp = p.piece();
                if (!done.add(pp) || pp == hp) {
                    continue;
                }
                AABB pBox = pp.fullBox().move(p.cell().getX(), p.cell().getY(), p.cell().getZ());
                if (!pBox.intersects(around)) {
                    continue;
                }
                List<Obb> pBody = Obb.of(p);
                for (int i = 0; i < hStuds.size(); i++) {
                    if (Obb.any(List.of(hStudBoxes.get(i)), pBody, PLAY) && !inHole(hStuds.get(i), p)) {
                        return "studs";
                    }
                }
                List<Point> pStuds = studs(p);
                List<Obb> pStudBoxes = studBoxes(pStuds, l);
                if (hBody == null) {
                    hBody = Obb.of(h);
                }
                for (int i = 0; i < pStuds.size(); i++) {
                    if (Obb.any(List.of(pStudBoxes.get(i)), hBody, PLAY) && !inHole(pStuds.get(i), h)) {
                        return "studs";
                    }
                }
                if (!hStudBoxes.isEmpty() && !pStudBoxes.isEmpty() && Obb.any(hStudBoxes, pStudBoxes, PLAY)) {
                    return "studs";
                }
            }
        }
        return null;
    }

    /** How much two solids may overlap (blocks): 0.5 LDU, as for bodies. */
    private static final double PLAY = 0.5 / 80.0;

    /** Each stud's solid: a box round its round post (12 across, 4 out from its base), in blocks. */
    private static List<Obb> studBoxes(List<Point> studs, int l) {
        List<Obb> out = new ArrayList<>(studs.size());
        double s = 1.0 / l;
        for (Point st : studs) {
            Vector3d n = st.n;
            Vector3d a = Math.abs(n.y) < 0.9 ? new Vector3d(n).cross(0, 1, 0).normalize() : new Vector3d(1, 0, 0);
            Vector3d b = new Vector3d(n).cross(a).normalize();
            Vector3d c = new Vector3d(n).mul(Mould.STUD_HEIGHT / 2.0).add(st.at);
            out.add(Obb.of(c.x * s, c.y * s, c.z * s, new double[][] {{a.x, a.y, a.z}, {n.x, n.y, n.z}, {b.x, b.y, b.z}},
                    new double[] {Mould.STUD_DIAMETER / 2.0 * s, Mould.STUD_HEIGHT / 2.0 * s, Mould.STUD_DIAMETER / 2.0 * s}));
        }
        return out;
    }

    /** Whether a stud sits in one of a piece's holes (pointing into its underside, on its plane, at a hole). */
    private static boolean inHole(Point stud, BrickWorld.Placed p) {
        Quaterniond q = turn(p.piece());
        Vector3d up = q.transform(new Vector3d(0, 1, 0));
        if (stud.n.dot(up) < 0.999) {
            return false;
        }
        Vector3d local = new Quaterniond(q).conjugate().transform(new Vector3d(stud.at).sub(origin(p)));
        for (float[] hole : p.piece().shape().holePoints()) {
            if (Math.abs(local.y - Mould.holeY(hole)) < LEVEL && Math.hypot(hole[0] - local.x, hole[1] - local.z) < TOL) {
                return true;
            }
        }
        return false;
    }

    /** Whether a stud is clear of a piece's underside (pointing another way, off its plane or beside it), or in a hole. */
    private static boolean seated(Point stud, BrickWorld.Placed p) {
        Quaterniond q = turn(p.piece());
        Vector3d up = q.transform(new Vector3d(0, 1, 0));
        if (stud.n.dot(up) < 0.999) {
            return true;
        }
        Vector3d local = new Quaterniond(q).conjugate().transform(new Vector3d(stud.at).sub(origin(p)));
        Mould m = p.piece().shape();
        double reach = Mould.STUD_DIAMETER / 2.0 - TOL;             // (a stud just touching the edge is clear)
        double hw = m.width() * Mould.STUD / 2.0;
        boolean under = false;
        if (m.round()) {
            under = Math.abs(local.y) < LEVEL && Math.hypot(local.x, local.z) < hw + reach;
        } else {
            for (float[] b : m.boxes()) {                           // (the boxes the underside is made of: a corner's L)
                if (Math.abs(b[1] - local.y) < LEVEL && local.x > b[0] - reach && local.x < b[3] + reach && local.z > b[2] - reach && local.z < b[5] + reach) {
                    under = true;
                    break;
                }
            }
        }
        if (!under) {
            return true;
        }
        for (float[] hole : m.holePoints()) {
            if (Math.abs(local.y - Mould.holeY(hole)) < LEVEL && Math.hypot(hole[0] - local.x, hole[1] - local.z) < TOL) {
                return true;
            }
        }
        return false;
    }
}
