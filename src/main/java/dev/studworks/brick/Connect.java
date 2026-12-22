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

    /** Whether two pieces stand at one size: only then do they join (DESIGN §3: a stud of one size fits no hole of another). */
    static boolean sameSize(BrickWorld.Placed a, BrickWorld.Placed b) {
        return a.piece().scale() == b.piece().scale();
    }

    /** How much two solids may overlap (blocks): 0.5 LDU, at the size of the smaller pieces. */
    static double play(BrickWorld.Placed a, BrickWorld.Placed b) {
        return 0.5 / Math.max(a.piece().lduPerBlock(), b.piece().lduPerBlock());
    }

    /** A placed piece's origin in world LDU. */
    static Vector3d origin(BrickWorld.Placed p) {
        int l = p.piece().lduPerBlock();
        return new Vector3d(p.cell().getX() * (double) l + p.piece().x(), p.cell().getY() * (double) l + p.piece().y(),
                p.cell().getZ() * (double) l + p.piece().z());
    }

    static Quaterniond turn(Piece p) {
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
    record Axis(Vector3d at, Vector3d axis, boolean cross, double len) {}

    /** A placed piece's Technic joints (its pin holes, or its shaft segments) in the world. */
    static List<Axis> joints(BrickWorld.Placed p, List<Mould.Joint> js) {
        Vector3d o = origin(p);
        Quaterniond q = turn(p.piece());
        List<Axis> out = new ArrayList<>(js.size());
        for (Mould.Joint j : js) {
            out.add(new Axis(q.transform(new Vector3d(j.x(), j.y(), j.z())).add(o), q.transform(new Vector3d(j.ax(), j.ay(), j.az())), j.cross(), j.len()));
        }
        return out;
    }

    /** Whether a shaft segment fits a hole: on its axis, at its middle; a pin's needs a round hole. */
    static boolean fits(Axis shaft, Axis hole) {
        if (Math.abs(shaft.axis.dot(hole.axis)) < 0.999 || !(shaft.cross || !hole.cross)) {
            return false;
        }
        // On the hole's axis, and (a hole thinner than a segment, as a barrel's floor) anywhere the segment still
        // fills it: from centred to flush with either face.
        Vector3d rel = new Vector3d(shaft.at).sub(hole.at);
        double along = Math.abs(rel.dot(hole.axis)), off = Math.sqrt(Math.max(0, rel.lengthSquared() - along * along));
        return off < TOL && along < Math.abs(shaft.len - hole.len) / 2 + TOL;
    }

    /**
     * Whether shaft segment {@code seg} of a placed piece sits in one of another piece's holes (BrickWorld.blocked
     * lets them overlap there).
     */
    public static boolean seated(BrickWorld.Placed shaftPiece, int seg, BrickWorld.Placed holePiece) {
        List<Mould.Joint> js = shaftPiece.piece().shape().shafts();
        if (seg >= js.size() || !sameSize(shaftPiece, holePiece) || holePiece.piece().shape().pinHoles().isEmpty()) {
            return false;
        }
        Axis s = dev.studworks.legacy.J21.first(joints(shaftPiece, List.of(js.get(seg))));
        for (Axis h : joints(holePiece, holePiece.piece().shape().pinHoles())) {
            if (fits(s, h)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Where a pin or axle drawn from its file sits in the other piece's Technic holes: the stretch of axis each such
     * joint takes, as {@link #barJoins} gives them (BrickWorld.overlap lets bodies overlap there: a pin's lip grips).
     */
    static List<Vector3d[]> shaftJoins(BrickWorld.Placed a, BrickWorld.Placed b) {
        List<Vector3d[]> out = new ArrayList<>();
        if (!sameSize(a, b)) {
            return out;
        }
        for (int pass = 0; pass < 2; pass++) {
            BrickWorld.Placed s = pass == 0 ? a : b, h = pass == 0 ? b : a;
            Mould sm = s.piece().shape();
            boolean drawn = Meshes.of(sm.key()) != null;
            if (sm.shafts().isEmpty() || h.piece().shape().pinHoles().isEmpty() || !drawn && Meshes.of(h.piece().shape().key()) == null) {
                continue;
            }
            List<Mould.Joint> own = h.piece().shape().pinHoles();
            List<Axis> holes = joints(h, own);
            for (Axis seg : joints(s, sm.shafts())) {
                for (int i = 0; i < holes.size(); i++) {
                    Axis hole = holes.get(i);
                    if (!fits(seg, hole)) {
                        continue;
                    }
                    // A hole at an angle in its piece, or shorter than a segment (a ball's, a tail's): the piece's boxes
                    // stand out past its mouth in steps, so the room goes on half a segment further.
                    Mould.Joint j = own.get(i);
                    boolean angled = Math.max(Math.abs(j.ax()), Math.max(Math.abs(j.ay()), Math.abs(j.az()))) < 0.999;
                    if (angled || hole.len < Mould.JOINT_LENGTH - 1) {
                        out.add(new Vector3d[] {new Vector3d(hole.at), new Vector3d(hole.axis), new Vector3d(-hole.len / 2 - 11, hole.len / 2 + 11, angled ? 13 : 10)});
                    } else if (Meshes.of(h.piece().shape().key()) != null) {
                        // (its mouth may lie behind a collar, as a round brick's axle hole behind its stud hole)
                        out.add(new Vector3d[] {new Vector3d(hole.at), new Vector3d(hole.axis), new Vector3d(-hole.len / 2 - 6, hole.len / 2 + 6, 0)});
                    } else if (drawn) {
                        out.add(new Vector3d[] {new Vector3d(hole.at), new Vector3d(hole.axis), new Vector3d(-hole.len / 2 - 1, hole.len / 2 + 1, 0)});
                    }
                }
            }
        }
        return out;
    }

    /**
     * The ways a held pin's or axle's segments go into a hole, as {segment, 1 (its axis out of the face) or -1}: for a
     * piece drawn from its file only those its body leaves room for (nothing but shaft goes in ahead of the segment);
     * the most standing out first.
     */
    public static List<int[]> shaftWays(Mould m) {
        List<Mould.Joint> js = m.shafts();
        if (Meshes.of(m.key()) == null) {
            return shaftWays(js.size());
        }
        return WAYS.computeIfAbsent(m.key(), k -> {
            List<int[]> all = new ArrayList<>();
            List<double[]> out = new ArrayList<>();
            for (int j = 0; j < js.size(); j++) {
                Mould.Joint s = js.get(j);
                for (int dir : new int[] {1, -1}) {
                    all.add(new int[] {j, dir});
                    double stands = 0;
                    boolean room = true;
                    for (float[] b : m.boxes()) {
                        // the box along the shaft's axis (out of the face) from the segment's middle, and how far off it reaches
                        double lo = 1e9, hi = -1e9, off = 0;
                        for (int c = 0; c < 8; c++) {
                            Vector3d p = new Vector3d(b[(c & 1) * 3] - s.x(), b[1 + ((c >> 1) & 1) * 3] - s.y(), b[2 + (c >> 2) * 3] - s.z());
                            double along = (p.x * s.ax() + p.y * s.ay() + p.z * s.az()) * dir;
                            lo = Math.min(lo, along);
                            hi = Math.max(hi, along);
                            off = Math.max(off, Math.sqrt(Math.max(0, p.lengthSquared() - along * along)));
                        }
                        stands = Math.max(stands, hi);
                        room &= !(off > 9.9 && lo < -s.len() / 2 - 1);  // (a shaft's own square box: its corners 8.5 to 9.9 off)
                    }
                    if (room) {
                        out.add(new double[] {j, dir, stands});
                    }
                }
            }
            if (out.isEmpty()) {
                return all;
            }
            out.sort(Comparator.comparingDouble((double[] w) -> -Math.round(w[2])).thenComparingDouble(w -> -w[1]).thenComparingDouble(w -> w[0]));
            return out.stream().map(w -> new int[] {(int) w[0], (int) w[1]}).toList();
        });
    }

    private static final java.util.Map<String, List<int[]>> WAYS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The ways a held piece's Technic holes go onto a pin or axle: {hole, 1 or -1 (turned end for end), how far along}.
     * End for end only where the piece is not the same about the hole's middle (a wheel, a gear with its hub to one side);
     * a hole thinner than a segment also at the segment's two ends.
     */
    static List<double[]> holeWays(Mould m) {
        List<double[]> out = new ArrayList<>();
        float[] b = m.bounds();
        boolean mesh = Meshes.of(m.key()) != null;
        for (int i = 0; i < m.pinHoles().size(); i++) {
            Mould.Joint h = m.pinHoles().get(i);
            int k = Math.abs(h.ax()) > 0.5f ? 0 : Math.abs(h.az()) > 0.5f ? 2 : 1;
            float mid = k == 0 ? h.x() : k == 1 ? h.y() : h.z();
            boolean differs = mesh && Math.abs(b[k] + b[k + 3] - 2 * mid) > 1;
            double thin = mesh && h.len() < Mould.JOINT_LENGTH - 3 ? (Mould.JOINT_LENGTH - h.len()) / 2 : 0;
            for (double off : thin > 0 ? new double[] {0, thin, -thin} : new double[] {0}) {
                out.add(new double[] {i, 1, off});
                if (differs) {
                    out.add(new double[] {i, -1, off});
                }
            }
        }
        return out;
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
        Vector3d faceDir = new Vector3d(face.getStepX(), face.getStepY(), face.getStepZ());
        List<Mould.Joint> shafts = held.shafts();
        if (!shafts.isEmpty() && !tm.pinHoles().isEmpty()) {
            for (Axis h : joints(target, tm.pinHoles())) {
                if (Math.abs(h.axis.dot(faceDir)) < 0.7) {
                    continue;
                }
                Vector3d faceN = new Vector3d(h.axis).mul(Math.signum(h.axis.dot(faceDir)));   // (an angled hole: its own way out)
                // Segment j at the hole's middle, the shaft either way round (its x out of the face, or into it), so
                // either end can go in: the anchor key steps through every segment both ways (after the user's look:
                // an axle pin's round end could not go in). Unanchored, the most standing out comes first.
                List<int[]> ways = shaftWays(held);
                List<Mould.Stud> ends = held.allStuds();
                int all = ways.size() + ends.size();
                // Its studs (an axle with a stud, a half pin: their stud ends) into a round hole, the rest standing out
                // (a stud fits a pin hole, as on the real parts; after the user's look: only the axle end went in).
                for (int k = 0; k < ends.size() && !h.cross; k++) {
                    int w = ways.size() + k;
                    if (anchor >= 0 && w != Math.floorMod(anchor, all)) {
                        continue;
                    }
                    Mould.Stud st = ends.get(k);
                    Vector3d into = new Vector3d(faceN).negate();
                    Quaterniond q = new Quaterniond().rotateAxis(rel, faceN.x, faceN.y, faceN.z).mul(new Quaterniond().rotationTo(st.nx(), st.ny(), st.nz(), into.x, into.y, into.z));
                    Vector3d mouth = new Vector3d(faceN).mul(h.len / 2).add(h.at);
                    if (new Vector3d(mouth).sub(h.at).dot(faceN) < 0) {
                        mouth = new Vector3d(faceN).mul(-h.len / 2).add(h.at);
                    }
                    Vector3d at = new Vector3d(mouth).sub(q.transform(new Vector3d(st.x(), st.y(), st.z())));
                    put(out, seen, at, q, across(new Vector3d(h.at).sub(aim), faceN) + w * 0.01, h.at);
                }
                for (int w = 0; w < ways.size(); w++) {
                    if (anchor >= 0 && w != Math.floorMod(anchor, all)) {
                        continue;
                    }
                    int j = ways.get(w)[0], dir = ways.get(w)[1];
                    Mould.Joint sj = shafts.get(j);
                    if (!sj.cross() && h.cross) {
                        continue;                               // (a pin's segment in an axle hole)
                    }
                    Vector3d way = new Vector3d(faceN).mul(dir);
                    Quaterniond q = new Quaterniond().rotateAxis(rel, faceN.x, faceN.y, faceN.z).mul(new Quaterniond().rotationTo(sj.ax(), sj.ay(), sj.az(), way.x, way.y, way.z));
                    Vector3d at = new Vector3d(h.at).sub(q.transform(new Vector3d(sj.x(), sj.y(), sj.z())));
                    if (h.len > sj.len() + 0.5) {
                        at.add(new Vector3d(faceN).mul((h.len - sj.len()) / 2));   // (a short pin end in a longer hole: at this face)
                    } else if (h.len < sj.len() - 0.5) {
                        // A thin hole (a barrel's floor): the segment flush with its far face, standing out of this one
                        // (centred, it stuck out behind; after the user's look).
                        at.add(new Vector3d(faceN).mul((sj.len() - h.len) / 2));
                    }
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
                List<double[]> hw = holeWays(held);
                for (int i = 0; i < hw.size(); i++) {
                    if (anchor >= 0 && i != Math.floorMod(anchor, hw.size())) {
                        continue;
                    }
                    Mould.Joint hj = holes.get((int) hw.get(i)[0]);
                    double end = hw.get(i)[1];
                    if (hj.cross() && !s.cross) {
                        continue;                               // (an axle hole on a pin)
                    }
                    Quaterniond q = new Quaterniond().rotateAxis(rel, a.x, a.y, a.z).mul(new Quaterniond().rotationTo(hj.ax() * end, hj.ay() * end, hj.az() * end, a.x, a.y, a.z));
                    Vector3d at = new Vector3d(a).mul(hw.get(i)[2] * s.len / Mould.JOINT_LENGTH).add(s.at).sub(q.transform(new Vector3d(hj.x(), hj.y(), hj.z())));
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

    /** A bar joint in the world: its middle (a hole: its mouth), axis, kind, length (a hole: depth). */
    record GripAt(Vector3d at, Vector3d axis, Mould.GripKind kind, double len, boolean flip) {}

    /** Whether one of a piece's bars has a free end to go into a bar hole (a bar piece, or a handle ending free). */
    public static boolean barEnds(Mould m) {
        return barPiece(m) || m.grips().stream().anyMatch(g -> g.kind() == Mould.GripKind.BAR && g.free() > 0);
    }

    static List<GripAt> grips(BrickWorld.Placed p) {
        Vector3d o = origin(p);
        Quaterniond q = turn(p.piece());
        List<GripAt> out = new ArrayList<>();
        for (Mould.Grip g : p.piece().shape().grips()) {
            out.add(new GripAt(q.transform(new Vector3d(g.x(), g.y(), g.z())).add(o), q.transform(new Vector3d(g.ax(), g.ay(), g.az())), g.kind(), g.len(), g.flip()));
        }
        return out;
    }

    /** Whether a mould is a bar alone (its ends free to go into bar holes). */
    public static boolean barPiece(Mould m) {
        return !m.grips().isEmpty() && m.allStuds().isEmpty() && m.grips().stream().allMatch(g -> g.kind() == Mould.GripKind.BAR);
    }

    /** The turn taking direction {@code from} (piece frame) to {@code to} (world), then {@code rel} about {@code to}. */
    private static Quaterniond onto(Vector3d from, Vector3d to, double rel) {
        return new Quaterniond().rotateAxis(rel, to.x, to.y, to.z).mul(new Quaterniond().rotationTo(from.x, from.y, from.z, to.x, to.y, to.z));
    }

    /**
     * Bar places (DESIGN §7): a held clip onto a target's bar, where the aim falls along it (either way round; the
     * angle turns it about the bar); a held bar or handle into a target's clip (the anchor steps along the bar and turns
     * it end for end); a held bar's end into a bar hole opening on the aimed face; a held piece's bar hole onto a target
     * bar's free end.
     */
    private static void bars(BrickWorld.Placed target, Direction face, Mould held, double rel, Vector3d aim, int anchor, List<Spot> out) {
        List<Mould.Grip> hg = held.grips();
        if (hg.isEmpty()) {
            return;
        }
        List<GripAt> tg = grips(target);
        if (tg.isEmpty()) {
            return;
        }
        List<Vector3d> seen = new ArrayList<>();
        Vector3d faceN = new Vector3d(face.getStepX(), face.getStepY(), face.getStepZ());
        double clip = Mould.CLIP_WIDTH;
        // (1) A clip onto a bar. Clips on one line (a flag's two) go on together, the middle of them where the aim falls
        // along the bar, upright or upside down (the anchor); the angle turns the piece about the bar (after the user's
        // look: the anchor once chose which clip went to the aim, and the flag jumped).
        List<double[]> groups = clipGroups(held);
        for (GripAt b : tg) {
            if (b.kind != Mould.GripKind.BAR || groups.isEmpty()) {
                continue;
            }
            for (int gi = 0; gi < groups.size(); gi++) {
                double[] g = groups.get(gi);
                double room = b.len / 2 - clip / 2 - g[6] / 2;
                if (room < -0.5) {
                    continue;                                   // (the bar too short to take them all)
                }
                room = Math.max(0, room);
                double t = Math.max(-room, Math.min(room, new Vector3d(aim).sub(b.at).dot(b.axis)));
                t = Math.round(t);
                Vector3d at0 = new Vector3d(b.axis).mul(t).add(b.at);
                for (int sgn : new int[] {1, -1}) {
                    int w = gi * 2 + (sgn > 0 ? 0 : 1);
                    if (anchor >= 0 && w != Math.floorMod(anchor, groups.size() * 2)) {
                        continue;
                    }
                    Quaterniond q = onto(new Vector3d(g[3], g[4], g[5]), new Vector3d(b.axis).mul(sgn), rel);
                    Vector3d at = new Vector3d(at0).sub(q.transform(new Vector3d(g[0], g[1], g[2])));
                    put(out, seen, at, q, at0.distance(aim) + w * 0.01, at0);
                }
            }
        }
        // (2) A bar (or handle) into a clip: along the bar in steps of 10 from its middle, either way round if it differs.
        List<double[]> barWays = barWays(held);
        for (GripAt c : tg) {
            if (c.kind != Mould.GripKind.CLIP || barWays.isEmpty()) {
                continue;
            }
            for (int w = 0; w < barWays.size(); w++) {
                if (anchor >= 0 && w != Math.floorMod(anchor, barWays.size())) {
                    continue;
                }
                double[] bw = barWays.get(w);
                Mould.Grip g = hg.get((int) bw[0]);
                Vector3d ax = new Vector3d(g.ax(), g.ay(), g.az());
                Quaterniond q = onto(ax, new Vector3d(c.axis).mul(bw[2]), rel);
                Vector3d local = new Vector3d(ax).mul(bw[1]).add(g.x(), g.y(), g.z());
                Vector3d at = new Vector3d(c.at).sub(q.transform(local));
                put(out, seen, at, q, c.at.distance(aim) + w * 0.001, c.at);
            }
        }
        // (3) A bar's end into a bar hole on the aimed face.
        if (barEnds(held)) {
            List<double[]> ends = realEnds(held);
            List<double[]> ways = new ArrayList<>();
            for (GripAt h : tg) {
                boolean hole = h.kind == Mould.GripKind.HOLE || h.kind == Mould.GripKind.THROUGH;
                if (!hole || h.axis.dot(faceN) < 0.7) {
                    continue;
                }
                List<double[]> useEnds = new ArrayList<>(ends);
                if (!hg.stream().anyMatch(Mould.Grip::flip) && useEnds.size() == 2) {
                    // A plain bar is the same either end: the end that keeps it the way it stands (its foot into a hole
                    // facing up), so V shows no repeats.
                    Mould.Grip g = hg.get((int) useEnds.get(0)[0]);
                    double up = new Vector3d(g.ax(), g.ay(), g.az()).dot(new Vector3d(h.axis).negate());
                    double keep = up >= 0 ? 1 : -1;
                    useEnds.removeIf(en -> en[1] != keep);
                }
                // How deep: to the floor; through a hole, flush with its far end first, then less or further (out the far side).
                ways.clear();
                boolean peg = ends.size() == 1;                 // (one end goes in, as a flame's or a horn's: the anchor turns it)
                for (double[] en : useEnds) {
                    for (double d : depths(h, hg.get((int) en[0]).len())) {
                        for (int k = 0; k < (peg ? 4 : 1); k++) {
                            ways.add(new double[] {en[0], en[1], d, k});
                        }
                    }
                }
                for (int w = 0; w < ways.size(); w++) {
                    if (anchor >= 0 && w != Math.floorMod(anchor, ways.size())) {
                        continue;
                    }
                    Mould.Grip g = hg.get((int) ways.get(w)[0]);
                    double e = ways.get(w)[1];
                    Vector3d deep = new Vector3d(h.axis).mul(-ways.get(w)[2]).add(h.at);
                    Vector3d ax = new Vector3d(g.ax(), g.ay(), g.az()).mul(e);
                    Quaterniond q = onto(ax, new Vector3d(h.axis).negate(), rel + ways.get(w)[3] * Math.PI / 2);
                    Vector3d end = new Vector3d(ax).mul(g.len() / 2).add(g.x(), g.y(), g.z());
                    Vector3d at = new Vector3d(deep).sub(q.transform(end));
                    put(out, seen, at, q, across(new Vector3d(h.at).sub(aim), h.axis) + w * 0.01, h.at);
                }
            }
        }
        // (4) A bar hole onto a bar's free end.
        Mould tm = target.piece().shape();
        if (barEnds(tm)) {
            List<double[]> tmEnds = realEnds(tm);
            List<Integer> holes = new ArrayList<>();
            for (int i = 0; i < hg.size(); i++) {
                if (hg.get(i).kind() == Mould.GripKind.HOLE || hg.get(i).kind() == Mould.GripKind.THROUGH) {
                    holes.add(i);
                }
            }
            List<GripAt> bars = grips(target);
            for (int k = 0; k < bars.size(); k++) {
                GripAt b = bars.get(k);
                for (int e : new int[] {1, -1}) {
                    int bar = k;
                    if (tmEnds.stream().noneMatch(en -> en[0] == bar && en[1] == e)) {
                        continue;
                    }
                    Vector3d d = new Vector3d(b.axis).mul(e);
                    Vector3d end = new Vector3d(d).mul(b.len / 2).add(b.at);
                    List<double[]> ways = new ArrayList<>();
                    for (int hi : holes) {
                        Mould.Grip h = hg.get(hi);
                        // to the floor; a hole right through slides on down the bar, flush first
                        if (h.kind() == Mould.GripKind.THROUGH) {
                            for (double dd = h.len(); dd <= b.len - 0.01 + h.len() && dd <= b.len + 0.01; dd += 10) {
                                ways.add(new double[] {hi, dd});
                            }
                            if (ways.isEmpty() || dev.studworks.legacy.J21.last(ways)[0] != hi) {
                                ways.add(new double[] {hi, Math.min(h.len(), b.len)});
                            }
                        } else {
                            ways.add(new double[] {hi, Math.min(h.len(), b.len)});
                        }
                    }
                    for (int w = 0; w < ways.size(); w++) {
                        if (anchor >= 0 && w != Math.floorMod(anchor, ways.size())) {
                            continue;
                        }
                        Mould.Grip h = hg.get((int) ways.get(w)[0]);
                        Quaterniond q = onto(new Vector3d(h.ax(), h.ay(), h.az()), new Vector3d(d).negate(), rel);
                        Vector3d mouth = new Vector3d(d).mul(-ways.get(w)[1]).add(end);
                        Vector3d at = new Vector3d(mouth).sub(q.transform(new Vector3d(h.x(), h.y(), h.z())));
                        put(out, seen, at, q, end.distance(aim) + w * 0.01, end);
                    }
                }
            }
        }
    }

    /**
     * A bar piece's ends that are ends of the piece (along the bar's own axis: a bar standing along y, a horn's along
     * z), as {grip, which end (1 or -1)}.
     */
    public static List<double[]> realEnds(Mould held) {
        List<double[]> ends = new ArrayList<>();
        float[] bb = held.bounds();
        List<Mould.Grip> hg = held.grips();
        for (int i = 0; i < hg.size(); i++) {
            Mould.Grip g = hg.get(i);
            if (g.kind() != Mould.GripKind.BAR) {
                continue;
            }
            for (int e : new int[] {1, -1}) {
                if (g.free() >= 0) {
                    if ((g.free() & (e > 0 ? 1 : 2)) != 0) {
                        ends.add(new double[] {i, e});          // (measured on the part's own solid)
                    }
                    continue;
                }
                Vector3d end = new Vector3d(g.ax(), g.ay(), g.az()).mul(e * g.len() / 2).add(g.x(), g.y(), g.z());
                int k = Math.abs(g.ax()) > 0.5f ? 0 : Math.abs(g.az()) > 0.5f ? 2 : 1;
                double v = k == 0 ? end.x : k == 1 ? end.y : end.z;
                if (Math.abs(v - bb[k]) < 0.5 || Math.abs(v - bb[k + 3]) < 0.5) {
                    ends.add(new double[] {i, e});
                }
            }
        }
        return ends;
    }

    /** Whether a piece holds on by one peg (a bar's end: a flame, a horn, a plant's stem), not a bar with two free ends. */
    public static boolean peg(Mould m) {
        return barPiece(m) && realEnds(m).size() == 1;
    }

    /**
     * What the anchor key chooses for a held piece with bar joints: "face" (a peg: which way it faces), "up" (clips: which
     * way up), "way" (a bar: where along it, and which way round).
     */
    public static String wayKind(Mould m) {
        if (peg(m)) {
            return "face";
        }
        boolean clips = m.grips().stream().anyMatch(g -> g.kind() == Mould.GripKind.CLIP);
        boolean bars = m.grips().stream().anyMatch(g -> g.kind() == Mould.GripKind.BAR);
        return clips && !bars ? "up" : "way";
    }

    /**
     * A held piece's clips, those on one line together: {middle x, y, z, axis x, y, z, span (between the outer clips'
     * middles)}.
     */
    static List<double[]> clipGroups(Mould held) {
        List<double[]> groups = new ArrayList<>();
        List<Mould.Grip> clips = held.grips().stream().filter(g -> g.kind() == Mould.GripKind.CLIP).toList();
        boolean[] used = new boolean[clips.size()];
        for (int i = 0; i < clips.size(); i++) {
            if (used[i]) {
                continue;
            }
            Mould.Grip a = clips.get(i);
            Vector3d ax = new Vector3d(a.ax(), a.ay(), a.az()), p = new Vector3d(a.x(), a.y(), a.z());
            double lo = 0, hi = 0;
            for (int j = i; j < clips.size(); j++) {
                Mould.Grip b = clips.get(j);
                Vector3d rel = new Vector3d(b.x(), b.y(), b.z()).sub(p);
                double along = rel.dot(ax), off = Math.sqrt(Math.max(0, rel.lengthSquared() - along * along));
                if (Math.abs(ax.dot(new Vector3d(b.ax(), b.ay(), b.az()))) > 0.999 && off < 0.5) {
                    used[j] = true;
                    lo = Math.min(lo, along);
                    hi = Math.max(hi, along);
                }
            }
            Vector3d mid = new Vector3d(ax).mul((lo + hi) / 2).add(p);
            groups.add(new double[] {mid.x, mid.y, mid.z, ax.x, ax.y, ax.z, hi - lo});
        }
        return groups;
    }

    /** A held bar's ways into a clip: {grip, offset along it, way round}, its middle first. */
    private static List<double[]> barWays(Mould held) {
        List<Mould.Grip> hg = held.grips();
        List<double[]> barWays = new ArrayList<>();
        for (int i = 0; i < hg.size(); i++) {
            Mould.Grip g = hg.get(i);
            if (g.kind() != Mould.GripKind.BAR) {
                continue;
            }
            double room = peg(held) ? 0 : Math.max(0, g.len() / 2 - Mould.CLIP_WIDTH / 2);
            List<Double> offs = new ArrayList<>(List.of(0.0));
            if (peg(held) && g.len() < Mould.CLIP_WIDTH + 1) {
                // A peg shorter than a clip: the clip's edge half a unit off its collar, out over the peg's free end (a
                // gem's, 6 long: centred, the clip went into the gem; after the user's look, 2026-12-21).
                double free = dev.studworks.legacy.J21.first(realEnds(held))[1];
                offs.set(0, free * (Mould.CLIP_WIDTH / 2 + 0.5 - g.len() / 2));
            }
            for (double o = 10; o <= room + 1e-6; o += 10) {
                offs.add(o);
                offs.add(-o);
            }
            if (room > 0 && Math.abs(room % 10) > 1e-6) {
                offs.add(room);
                offs.add(-room);
            }
            for (double o : offs) {
                barWays.add(new double[] {i, o, 1});
                if (g.flip() || !barPiece(held) || peg(held)) {        // (a peg, as a flame's, goes in a clip either way round: after the user's look)
                    barWays.add(new double[] {i, o, -1});
                }
            }
        }
        return barWays;
    }

    /** How deep a bar {@code barLen} long can go into a hole: to its floor; through, flush first, then less, then further. */
    private static List<Double> depths(GripAt h, double barLen) {
        List<Double> out = new ArrayList<>();
        double full = Math.min(h.len, barLen);
        out.add(full);
        if (h.kind == Mould.GripKind.THROUGH) {
            for (double d = full - 10; d >= Mould.STUD_HEIGHT; d -= 10) {
                out.add(d);
            }
            for (double d = full + 10; d <= barLen - Mould.STUD_HEIGHT + 0.01; d += 10) {
                out.add(d);
            }
        }
        return out;
    }

    /** How many choices the anchor key steps through for a held mould (the most any kind of joint offers). */
    public static int anchorCount(Mould m) {
        int clips = clipGroups(m).size() * 2;
        int holes = (int) m.grips().stream().filter(g -> g.kind() == Mould.GripKind.HOLE || g.kind() == Mould.GripKind.THROUGH).count() * 4;
        int ends = !barEnds(m) ? 0 : realEnds(m).size() == 1 ? 4 * (peg(m) ? 1 : 3) : m.grips().stream().filter(g -> g.kind() == Mould.GripKind.BAR).mapToInt(g -> (int) (g.len() / 10) + 3).sum() * 2;
        return Math.max(Math.max(Math.max(m.holePoints().size(), m.pivots().size() * 2), holeWays(m).size()), Math.max(m.shafts().isEmpty() ? 0 : shaftWays(m).size() + m.allStuds().size(),
                Math.max(Math.max(clips, holes), Math.max(ends, barWays(m).size()))));
    }

    /** A pivot in the world: its point, axis, arm, kind and mate, and its shared room. */
    record PivotAt(Vector3d at, Vector3d axis, Vector3d arm, String kind, String mate, double reach, double half) {}

    static List<PivotAt> pivots(BrickWorld.Placed p) {
        Vector3d o = origin(p);
        Quaterniond q = turn(p.piece());
        List<PivotAt> out = new ArrayList<>();
        for (Mould.Pivot v : p.piece().shape().pivots()) {
            out.add(new PivotAt(q.transform(new Vector3d(v.x(), v.y(), v.z())).add(o), q.transform(new Vector3d(v.ax(), v.ay(), v.az())),
                    q.transform(new Vector3d(v.rx(), v.ry(), v.rz())), v.kind(), v.mate(), v.reach(), v.half()));
        }
        return out;
    }

    /**
     * Hinge and turntable places (DESIGN §7): a held piece's pivot onto a target's pivot it pairs with (one finger into
     * two, a hinge top onto its base, a turntable top onto its base): on the same axis, at the same point, the held
     * piece straight out from the target (arms opposite), turned about the axis by the angle keys (R, Shift+R); the
     * anchor key (V) picks the held pivot and which way along the axis it faces.
     */
    private static void hinges(BrickWorld.Placed target, Mould held, double rel, Vector3d aim, int anchor, List<Spot> out) {
        List<Mould.Pivot> hp = held.pivots();
        if (hp.isEmpty()) {
            return;
        }
        List<PivotAt> tp = pivots(target);
        if (tp.isEmpty()) {
            return;
        }
        List<Vector3d> seen = new ArrayList<>();
        Vector3d up = turn(target.piece()).transform(new Vector3d(0, 1, 0));
        for (PivotAt t : tp) {
            // Every held pivot that pairs with this one, each way along the axis: the held piece's axis on the target's,
            // its arm opposite the target's (straight out); the ways that keep it upright first.
            List<Object[]> ways = new ArrayList<>();
            for (Mould.Pivot h : hp) {
                if (!h.kind().equals(t.mate) || !h.mate().equals(t.kind)) {
                    continue;
                }
                for (int sign : new int[] {1, -1}) {
                    Vector3d ah = new Vector3d(h.ax(), h.ay(), h.az()), rh = new Vector3d(h.rx(), h.ry(), h.rz());
                    Vector3d at2 = new Vector3d(t.axis).mul(sign), rt = new Vector3d(t.arm).negate();
                    org.joml.Matrix3d mh = new org.joml.Matrix3d(ah, rh, new Vector3d(ah).cross(rh));
                    org.joml.Matrix3d mt = new org.joml.Matrix3d(at2, rt, new Vector3d(at2).cross(rt));
                    Quaterniond q0 = new Quaterniond().setFromNormalized(new org.joml.Matrix3d(mt).mul(mh.transpose()));
                    double upright = q0.transform(new Vector3d(0, 1, 0)).dot(up);
                    ways.add(new Object[] {h, q0, upright});
                }
            }
            ways.sort((x, y) -> Double.compare((double) y[2], (double) x[2]));
            for (int w = 0; w < ways.size(); w++) {
                if (anchor >= 0 && w != Math.floorMod(anchor, ways.size())) {
                    continue;
                }
                Mould.Pivot h = (Mould.Pivot) ways.get(w)[0];
                Quaterniond q = new Quaterniond().rotateAxis(t.kind.endsWith(":still") ? 0 : rel, t.axis.x, t.axis.y, t.axis.z).mul((Quaterniond) ways.get(w)[1]);
                Vector3d at = new Vector3d(t.at).sub(q.transform(new Vector3d(h.x(), h.y(), h.z())));
                put(out, seen, at, q, t.at.distance(aim) + w * 0.01, t.at);
            }
        }
    }

    /**
     * Whether two pieces made for one another (a door and its frame, a pane, a drawer in its cupboard) stand home, shut:
     * their own pivots at one point and their arms opposite. They fit so snugly in the files that their faces touch or
     * cross by a hair, so nothing between them is measured then (a door could only go in open, 2026-12-22).
     */
    public static boolean home(BrickWorld.Placed a, BrickWorld.Placed b) {
        if (!sameSize(a, b) || a.piece().shape().pivots().isEmpty() || b.piece().shape().pivots().isEmpty()) {
            return false;
        }
        for (PivotAt pa : pivots(a)) {
            if (pa.kind.indexOf(':') < 0) {
                continue;
            }
            for (PivotAt pb : pivots(b)) {
                if (pa.kind.equals(pb.mate) && pa.at.distance(pb.at) < TOL && pa.axis.dot(pb.axis) > 0.999 && pa.arm.dot(pb.arm) < -0.999) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The room round a hinge's line its two halves share: knuckles, clicks and pins (LDU), for each pair (-1: none does). */
    private static final java.util.Map<String, Double> KNUCKLES = new java.util.concurrent.ConcurrentHashMap<>();

    /** The least of a few rooms in which a pair standing straight is clear: 9 for nearly all; a few sockets are deeper. */
    private static double knuckle(int a, String kind, int b) {
        return KNUCKLES.computeIfAbsent(a + " " + kind + " " + b, k -> {
            Mould.Pivot pa = Moulds.get(a).pivots().stream().filter(p -> p.kind().equals(kind)).findFirst().orElseThrow();
            Mould.Pivot pb = Moulds.get(b).pivots().stream().filter(p -> p.kind().equals(pa.mate())).findFirst().orElseThrow();
            Vector3d ax = new Vector3d(pa.ax(), pa.ay(), pa.az()), arm = new Vector3d(pa.rx(), pa.ry(), pa.rz()).negate();
            Vector3d bx = new Vector3d(pb.ax(), pb.ay(), pb.az()), brm = new Vector3d(pb.rx(), pb.ry(), pb.rz());
            org.joml.Matrix3d ma = new org.joml.Matrix3d(ax, arm, new Vector3d(ax).cross(arm)), mb = new org.joml.Matrix3d(bx, brm, new Vector3d(bx).cross(brm));
            Quaterniond q = new Quaterniond().setFromNormalized(ma.mul(mb.transpose()));
            Vector3d at = new Vector3d(pa.x(), pa.y(), pa.z()), o = new Vector3d(at).sub(q.transform(new Vector3d(pb.x(), pb.y(), pb.z())));
            BrickWorld.Placed pla = BrickWorld.at(a, 0, 0, 0, 0, new Quaternionf(), Piece.DEFAULT_SCALE),
                    plb = BrickWorld.at(b, 0, o.x, o.y, o.z, new Quaternionf((float) q.x, (float) q.y, (float) q.z, (float) q.w), Piece.DEFAULT_SCALE);
            for (double room : new double[] {9, 12, 16, 20}) {
                if (!HingeSolid.meet(pla, plb, at, ax, room)) {
                    return room;
                }
            }
            return -1.0;
        });
    }

    /** Whether a pivot is a hinge's: fingers, balls, forks, levers, a door in its frame (not a wheel, a tyre or a turntable, free to spin). */
    private static boolean hinge(PivotAt p) {
        return p.reach < 100 && (p.kind.startsWith("f1") || p.kind.startsWith("f2") || p.kind.startsWith("ball") || p.kind.startsWith("socket") || p.kind.startsWith("stub")
                || p.kind.startsWith("fork") || p.kind.startsWith("swivel") || p.kind.startsWith("lever") || p.kind.startsWith("brick_") || p.kind.indexOf(':') > 0);
    }

    /** Whether a box's door stands swung into its box (up to a third of a turn: further round, it lies against the outside). */
    private static boolean inward(BrickWorld.Placed a, PivotAt pa, PivotAt pb) {
        // the kind names the box first; the door's turn from shut, about the box's axis
        boolean aBox = pa.kind.startsWith("r" + a.piece().shape().part() + ":");
        PivotAt box = aBox ? pa : pb, door = aBox ? pb : pa;
        Vector3d now = new Vector3d(door.arm).negate();
        double turn = Math.toDegrees(Math.atan2(new Vector3d(box.arm).cross(now).dot(box.axis), box.arm.dot(now)));
        return turn < -1 && turn > -120;
    }

    /**
     * For two pieces that meet on a hinge: whether they stand deep in one another as they are turned (their true solids
     * decide, {@link HingeSolid}); null for two pieces with no hinge between them. A pane that clips in fits only home.
     */
    static @Nullable Boolean hingeMeets(BrickWorld.Placed a, BrickWorld.Placed b) {
        if (!sameSize(a, b) || a.piece().shape().pivots().isEmpty() || b.piece().shape().pivots().isEmpty()) {
            return null;
        }
        for (PivotAt pa : pivots(a)) {
            if (!hinge(pa)) {
                continue;
            }
            for (PivotAt pb : pivots(b)) {
                if (pa.kind.equals(pb.mate) && pa.at.distance(pb.at) < TOL && Math.abs(pa.axis.dot(pb.axis)) > 0.999) {
                    if (home(a, b)) {
                        return false;
                    }
                    if (pa.kind.endsWith(":still")) {
                        return true;
                    }
                    if (pa.kind.endsWith(":out") && inward(a, pa, pb)) {
                        return true;
                    }
                    double room = knuckle(a.piece().mould(), pa.kind, b.piece().mould());
                    return room < 0 ? null : HingeSolid.meet(a, b, pa.at, pa.axis, room);
                }
            }
        }
        return null;
    }

    /**
     * Where two pieces join by a bar (a clip on it, its end in a hole): the stretch of axis each such joint takes, as
     * {point, axis, from, to} (BrickWorld.overlap lets bodies overlap there).
     */
    public static List<Vector3d[]> barJoins(BrickWorld.Placed a, BrickWorld.Placed b) {
        List<Vector3d[]> out = new ArrayList<>();
        if (!sameSize(a, b)) {
            return out;
        }
        // Pivots that pair, on one axis at one point: the room round them is shared.
        if (!a.piece().shape().pivots().isEmpty() && !b.piece().shape().pivots().isEmpty()) {
            for (PivotAt pa : pivots(a)) {
                for (PivotAt pb : pivots(b)) {
                    if (pa.kind.equals(pb.mate) && Math.abs(pa.axis.dot(pb.axis)) > 0.999 && pa.at.distance(pb.at) < TOL) {
                        double half = Math.max(pa.half, pb.half), reach = Math.max(pa.reach, pb.reach);
                        out.add(new Vector3d[] {new Vector3d(pa.at), new Vector3d(pa.axis), new Vector3d(-half, half, reach)});
                    }
                }
            }
        }
        if (a.piece().shape().grips().isEmpty() || b.piece().shape().grips().isEmpty()) {
            return out;
        }
        List<GripAt> ga = grips(a), gb = grips(b);
        for (int pass = 0; pass < 2; pass++) {
            List<GripAt> holders = pass == 0 ? ga : gb, bars = pass == 0 ? gb : ga;
            for (GripAt h : holders) {
                if (h.kind == Mould.GripKind.BAR) {
                    continue;
                }
                for (GripAt bar : bars) {
                    if (bar.kind != Mould.GripKind.BAR || Math.abs(h.axis.dot(bar.axis)) < 0.999) {
                        continue;
                    }
                    Vector3d rel = new Vector3d(h.at).sub(bar.at);
                    double along = rel.dot(bar.axis);
                    double off = Math.sqrt(Math.max(0, rel.lengthSquared() - along * along));
                    if (off > TOL) {
                        continue;
                    }
                    double lo, hi;
                    if (h.kind == Mould.GripKind.CLIP) {
                        if (Math.abs(along) > bar.len / 2 + Mould.CLIP_WIDTH / 2 + 0.5) {
                            continue;                           // (a bar's end partly in a clip, as through a flag's two: still joined there)
                        }
                        lo = -Mould.CLIP_WIDTH / 2 - 1;
                        hi = Mould.CLIP_WIDTH / 2 + 1;
                        out.add(new Vector3d[] {new Vector3d(h.at), new Vector3d(h.axis), new Vector3d(lo, hi, 0)});
                    } else {
                        // a hole: from its mouth in to its depth, if the bar reaches in
                        if (Math.abs(along) > bar.len / 2 + h.len + 0.5) {
                            continue;
                        }
                        out.add(new Vector3d[] {new Vector3d(h.at), new Vector3d(h.axis), new Vector3d(-h.len - 1, 1, 0)});
                    }
                }
            }
        }
        return out;
    }

    /** Whether a shaft segment already sits in some other piece's hole. */
    private static boolean taken(BlockGetter level, BrickWorld.Placed shaftPiece, Axis seg) {
        int l = shaftPiece.piece().lduPerBlock();
        double r = 24.0 / l;
        AABB area = new AABB(seg.at.x / l - r, seg.at.y / l - r, seg.at.z / l - r, seg.at.x / l + r, seg.at.y / l + r, seg.at.z / l + r);
        java.util.Set<Piece> done = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        {
            for (BrickWorld.Placed p : BrickWorld.piecesNear(level, area)) {
                if (p.piece() == shaftPiece.piece() || !sameSize(p, shaftPiece) || !done.add(p.piece()) || p.piece().shape().pinHoles().isEmpty()) {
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
        return onto(level, target, new Vector3d(face.getStepX(), face.getStepY(), face.getStepZ()), held, rel, aim, anchor);
    }

    /**
     * As {@link #onto(BlockGetter, BrickWorld.Placed, Direction, Mould, double, Vector3d, int)}, by the aimed face's
     * true outward direction (on a turned piece, a hinge top swung over, its faces lie between the world's six: its
     * studs were never found; after the user's look).
     */
    public static List<Spot> onto(BlockGetter level, BrickWorld.Placed target, Vector3d faceDir, Mould held, double rel, Vector3d aim, int anchor) {
        List<Spot> out = new ArrayList<>();
        Direction face = Direction.getNearest(faceDir.x, faceDir.y, faceDir.z);
        technic(level, target, face, held, rel, aim, anchor, out);
        bars(target, face, held, rel, aim, anchor, out);
        hinges(target, held, rel, aim, anchor, out);
        Piece t = target.piece();
        Quaterniond qt = turn(t);
        Vector3d faceN = new Vector3d(faceDir).normalize();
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
                        double turnBy = click(level, target.piece().scale(), held, sAt, h, q, n);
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
    private static double click(BlockGetter level, int scale, Mould held, Vector3d pivot, float[] hole, Quaterniond q, Vector3d n) {
        double reach = (held.width() + held.depth()) * Mould.STUD;
        List<Point> near = studsNear(level, pivot, reach, scale);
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
    private static List<Point> studsNear(BlockGetter level, Vector3d at, double reach, int scale) {
        List<Point> out = new ArrayList<>();
        int l = Mould.STUD * scale;
        AABB area = new AABB((at.x - reach) / l, (at.y - reach) / l, (at.z - reach) / l, (at.x + reach) / l, (at.y + reach) / l, (at.z + reach) / l);
        java.util.Set<Piece> done = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        {
            for (BrickWorld.Placed p : BrickWorld.piecesNear(level, area)) {
                if (p.piece().scale() == scale && done.add(p.piece())) {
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
        {
            for (BrickWorld.Placed p : BrickWorld.piecesNear(level, around)) {
                Piece pp = p.piece();
                if (!done.add(pp) || pp == hp || pp.scale() != hp.scale()) {
                    continue;                                   // (another size never joins: studsHit keeps them apart)
                }
                if (!barJoins(h, p).isEmpty()) {
                    continue;                                   // (joined by a bar: a bar standing in an open stud is no stud on its underside)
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
        List<BrickWorld.Placed> near = BrickWorld.piecesNear(level, around);
        if (near.isEmpty() || near.size() == 1 && dev.studworks.legacy.J21.first(near).piece() == hp) {
            return null;
        }
        List<Obb> hBody = null;
        List<Point> hStuds = studs(h);
        List<Obb> hStudBoxes = studBoxes(hStuds, l);
        java.util.Set<Piece> done = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        {
            for (BrickWorld.Placed p : BrickWorld.piecesNear(level, around)) {
                Piece pp = p.piece();
                if (!done.add(pp) || pp == hp) {
                    continue;
                }
                AABB pBox = pp.fullBox().move(p.cell().getX(), p.cell().getY(), p.cell().getZ());
                if (!pBox.intersects(around)) {
                    continue;
                }
                if (!pp.shape().pivots().isEmpty() && !hp.shape().pivots().isEmpty() && barJoins(h, p).stream().anyMatch(j -> j[2].z > 0)) {
                    continue;                                   // (a hinge's two halves: the real parts are shaped to clear there)
                }
                List<Obb> pBody = Obb.of(p);
                double play = play(h, p);
                if (!sameSize(h, p)) {
                    // Two sizes side by side: no stud of one in the body or the studs of the other, wherever it is.
                    List<Obb> others = new ArrayList<>(studBoxes(studs(p), pp.lduPerBlock()));
                    if (Obb.any(hStudBoxes, pBody, play) || Obb.any(hStudBoxes, others, play) || Obb.any(others, Obb.of(h), play)) {
                        return "studs";
                    }
                    continue;
                }
                for (int i = 0; i < hStuds.size(); i++) {
                    if (Obb.any(List.of(hStudBoxes.get(i)), pBody, play) && !inHole(hStuds.get(i), p) && !barThrough(hStuds.get(i), h, p)
                            && !inPinHole(hStuds.get(i), p) && !clearOfShafts(hStuds.get(i), p)
                            && (!TrueShape.of(p) || TrueShape.studInside(p, worldLdu(hStuds.get(i).at, p, h), hStuds.get(i).n, play))) {
                        return "studs";
                    }
                }
                List<Point> pStuds = studs(p);
                List<Obb> pStudBoxes = studBoxes(pStuds, l);
                if (hBody == null) {
                    hBody = Obb.of(h);
                }
                for (int i = 0; i < pStuds.size(); i++) {
                    if (Obb.any(List.of(pStudBoxes.get(i)), hBody, play) && !inHole(pStuds.get(i), h) && !barThrough(pStuds.get(i), h, p)
                            && !inPinHole(pStuds.get(i), h) && !clearOfShafts(pStuds.get(i), h)
                            && (!TrueShape.of(h) || TrueShape.studInside(h, worldLdu(pStuds.get(i).at, h, p), pStuds.get(i).n, play))) {
                        return "studs";
                    }
                }
                if (!hStudBoxes.isEmpty() && !pStudBoxes.isEmpty() && Obb.any(hStudBoxes, pStudBoxes, play) && studsMeet(hStuds, pStuds)) {
                    return "studs";
                }
            }
        }
        return null;
    }

    /**
     * Whether a stud sits in a round Technic hole of {@code p} (a stud fits a pin hole, as on the real parts: the axle 3
     * with stud's end, after the user's look): on the hole's axis, pointing along it, all of it within the hole.
     */
    private static boolean inPinHole(Point stud, BrickWorld.Placed p) {
        if (p.piece().shape().pinHoles().isEmpty()) {
            return false;
        }
        for (Axis h : joints(p, p.piece().shape().pinHoles())) {
            if (h.cross || Math.abs(stud.n.dot(h.axis)) < 0.999) {
                continue;
            }
            Vector3d rel = new Vector3d(stud.at).sub(h.at);
            double along = rel.dot(h.axis), off = Math.sqrt(Math.max(0, rel.lengthSquared() - along * along));
            double tip = along + Mould.STUD_HEIGHT * stud.n.dot(h.axis);
            if (off < TOL && Math.abs(along) <= h.len / 2 + TOL && Math.abs(tip) <= h.len / 2 + TOL) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether a stud clears a pin's or axle's round body, though it meets its square box (a pin in a Technic plate's
     * hole, between its studs: the box's corners met them; 2026-12-22).
     */
    private static boolean clearOfShafts(Point stud, BrickWorld.Placed p) {
        if (p.piece().shape().shafts().isEmpty() || Meshes.of(p.piece().shape().key()) != null) {
            return false;                                       // (one drawn from its file: its true shape says)
        }
        Vector3d c = new Vector3d(stud.n).mul(Mould.STUD_HEIGHT / 2.0).add(stud.at);
        for (Axis s : joints(p, p.piece().shape().shafts())) {
            Vector3d rel = new Vector3d(c).sub(s.at);
            double along = rel.dot(s.axis), off = Math.sqrt(Math.max(0, rel.lengthSquared() - along * along));
            // the stud a round post (6 across its middle, 2 up and down its height) against the segment's cylinder
            double reachAlong = s.len / 2 + Mould.STUD_HEIGHT / 2.0, reachOff = Mould.PIN_RADIUS + Mould.STUD_DIAMETER / 2.0 - 0.5;
            if (Math.abs(along) < reachAlong && off < reachOff) {
                return false;
            }
        }
        return true;
    }

    /**
     * Whether two pieces' studs truly meet: round posts, so two side by side are clear while their square boxes' corners
     * touch (an axle's stud up through a Technic plate, between its studs; 2026-12-22).
     */
    private static boolean studsMeet(List<Point> a, List<Point> b) {
        for (Point s : a) {
            for (Point t : b) {
                Vector3d sc = new Vector3d(s.n).mul(Mould.STUD_HEIGHT / 2.0).add(s.at), tc = new Vector3d(t.n).mul(Mould.STUD_HEIGHT / 2.0).add(t.at);
                Vector3d rel = new Vector3d(tc).sub(sc);
                if (Math.abs(s.n.dot(t.n)) > 0.999) {
                    double along = rel.dot(s.n), off = Math.sqrt(Math.max(0, rel.lengthSquared() - along * along));
                    if (Math.abs(along) < Mould.STUD_HEIGHT - 0.5 && off < Mould.STUD_DIAMETER - 0.5) {
                        return true;
                    }
                } else if (rel.length() < Mould.STUD_DIAMETER - 0.5) {
                    return true;                                // (at an angle: near enough that their posts cross)
                }
            }
        }
        return false;
    }

    /** A stud's point (world LDU at the stud's piece's scale) as world LDU at the body's scale. */
    private static Vector3d worldLdu(Vector3d at, BrickWorld.Placed body, BrickWorld.Placed studs) {
        return new Vector3d(at).mul(body.piece().lduPerBlock() / (double) studs.piece().lduPerBlock());
    }

    /** Whether a stud is a hollow one a bar of the other piece goes into (its middle within the bar's join). */
    private static boolean barThrough(Point stud, BrickWorld.Placed a, BrickWorld.Placed b) {
        Vector3d c = new Vector3d(stud.n).mul(Mould.STUD_HEIGHT / 2.0).add(stud.at);
        for (Vector3d[] j : barJoins(a, b)) {
            Vector3d rel = new Vector3d(c).sub(j[0]);
            double along = rel.dot(j[1]);
            double off = Math.sqrt(Math.max(0, rel.lengthSquared() - along * along));
            if (along >= j[2].x && along <= j[2].y && off < (j[2].z > 0 ? j[2].z : 9)) {
                return true;
            }
        }
        return false;
    }

    /** A stud's solid in the world and the way it points. */
    record StudBox(Obb box, Vector3d n) {}

    static List<StudBox> studBoxes(BrickWorld.Placed p) {
        List<Point> points = studs(p);
        List<Obb> boxes = studBoxes(points, p.piece().lduPerBlock());
        List<StudBox> out = new ArrayList<>(boxes.size());
        for (int i = 0; i < boxes.size(); i++) {
            out.add(new StudBox(boxes.get(i), points.get(i).n));
        }
        return out;
    }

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

    /** A joint a piece turns on: a point on the axis, the axis, and the piece it turns against. */
    public record TurnJoint(Vector3d at, Vector3d axis, BrickWorld.Placed partner) {}

    /**
     * The joint a placed piece turns on, if any (for turning by hand, DESIGN §7): a hinge's or turntable's pivot paired
     * with another's, a bar in a clip or a bar hole (or a clip or holed piece on a bar), a pin or axle in a Technic hole.
     * Studs don't turn. The first found.
     */
    public static @Nullable TurnJoint turnJoint(BlockGetter level, BrickWorld.Placed p) {
        AABB around = p.box().inflate(2.0 / p.piece().lduPerBlock());
        java.util.Set<Piece> done = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        {
            for (BrickWorld.Placed q : BrickWorld.piecesNear(level, around.inflate(12.0 / p.piece().lduPerBlock()))) {   // (a joint's axis may lie off the body)
                if (q.piece() == p.piece() || !sameSize(p, q) || !done.add(q.piece())) {
                    continue;
                }
                for (PivotAt pa : pivots(p)) {
                    for (PivotAt pb : pivots(q)) {
                        if (pa.kind.equals(pb.mate) && !pa.kind.endsWith(":still") && Math.abs(pa.axis.dot(pb.axis)) > 0.999 && pa.at.distance(pb.at) < TOL) {
                            return new TurnJoint(pa.at, pa.axis, q);
                        }
                    }
                }
                for (Vector3d[] j : barJoins(p, q)) {
                    if (j[2].z == 0) {
                        return new TurnJoint(j[0], j[1], q);
                    }
                }
                List<Mould.Joint> ps = p.piece().shape().shafts(), qs = q.piece().shape().shafts();
                for (int i = 0; i < ps.size(); i++) {
                    if (seated(p, i, q)) {
                        Axis a = dev.studworks.legacy.J21.first(joints(p, List.of(ps.get(i))));
                        return new TurnJoint(a.at, a.axis, q);
                    }
                }
                for (int i = 0; i < qs.size(); i++) {
                    if (seated(q, i, p)) {
                        Axis a = dev.studworks.legacy.J21.first(joints(q, List.of(qs.get(i))));
                        return new TurnJoint(a.at, a.axis, q);
                    }
                }
            }
        }
        return null;
    }

    /**
     * Whether two placed pieces are joined: a stud of one in a hole of the other, a pin's or axle's segment of one in
     * a Technic hole of the other, or a bar of one in a clip or bar hole of the other (the Build Lifter's chains).
     */
    public static boolean joined(BrickWorld.Placed a, BrickWorld.Placed b) {
        if (!sameSize(a, b)) {
            return false;
        }
        for (Point s : studs(a)) {
            if (inHole(s, b)) {
                return true;
            }
        }
        for (Point s : studs(b)) {
            if (inHole(s, a)) {
                return true;
            }
        }
        for (int i = 0; i < a.piece().shape().shafts().size(); i++) {
            if (seated(a, i, b)) {
                return true;
            }
        }
        for (int i = 0; i < b.piece().shape().shafts().size(); i++) {
            if (seated(b, i, a)) {
                return true;
            }
        }
        return !barJoins(a, b).isEmpty();
    }

    /** Whether a stud sits in one of a piece's holes (pointing into its underside, on its plane, at a hole). */
    private static boolean inHole(Point stud, BrickWorld.Placed p) {
        Quaterniond q = turn(p.piece());
        Vector3d up = q.transform(new Vector3d(0, 1, 0));
        if (stud.n.dot(up) < 0.999) {
            return false;
        }
        Vector3d local = new Quaterniond(q).conjugate().transform(new Vector3d(stud.at).sub(origin(p)));
        return onHoleGrid(local, p.piece().shape());
    }

    /**
     * Whether a point on a piece's underside (its frame) takes a stud: at one of its holes, or on the stud grid through
     * them at their level (the underside is hollow there too: a wedge plate's part cells, a round plate's corners, a
     * bracket's plate; 2026-12-22, they went on no big plate's middle). Off the grid (a jumper's half step) it is solid.
     */
    private static boolean onHoleGrid(Vector3d local, Mould m) {
        for (float[] hole : m.holePoints()) {
            double dx = local.x - hole[0], dz = local.z - hole[1];
            if (Math.abs(local.y - Mould.holeY(hole)) < LEVEL && Math.abs(dx - Math.round(dx / Mould.STUD) * Mould.STUD) < TOL
                    && Math.abs(dz - Math.round(dz / Mould.STUD) * Mould.STUD) < TOL) {
                return true;
            }
        }
        return false;
    }

    /** Whether a stud is clear of a piece's underside (pointing another way, off its plane or beside it), or in a hole. */
    private static boolean seated(Point stud, BrickWorld.Placed p) {
        if (inPinHole(stud, p)) {
            return true;                                        // (a stud in a round Technic hole: it fits there)
        }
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
        return onHoleGrid(local, m);
    }
}
