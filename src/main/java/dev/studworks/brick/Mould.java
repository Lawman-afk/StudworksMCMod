package dev.studworks.brick;

import java.util.ArrayList;
import java.util.List;

/**
 * A mould: one shape of piece, made in every colour (DESIGN §4). Sizes are in studs across ({@code width} along x,
 * {@code depth} along z, before turning) and plates high (a brick is 3 plates). {@code part} is the part number builders
 * know and imported files use; {@code aliases} are other numbers files use for the same shape.
 *
 * <p>Its connectors (DESIGN §7), in the piece's own frame (LDU, x and z from the middle of its underside):
 * <ul>
 * <li>{@link #studPoints()}: the studs on top, from {@link Top}: every stud of the grid, one in the middle (a jumper:
 * half a stud off the grid), or none (a tile).</li>
 * <li>{@link #holePoints()}: where a stud can go in underneath: under every grid stud, and, on pieces two or more studs
 * both ways, also between four of them (the tubes), so a piece can sit half a stud over on a jumper.</li>
 * </ul>
 */
public record Mould(String part, String key, Kind kind, int width, int depth, int plates, Top top, Body body, int sideStuds, String... aliases) {
    /** How tall it is and whether its top is studded: a brick, a plate, or a smooth tile. */
    public enum Kind { BRICK, PLATE, TILE }

    /** The studs on top: the full grid, one in the middle (jumpers), or none. */
    public enum Top { GRID, CENTRE, NONE }

    /**
     * The body: square-cornered, round (round plates, bricks and tiles), or a headlight brick's (its front set back
     * {@link #HEADLIGHT_INSET} above a lip at the bottom, its side stud standing on the set-back face; from LDraw's 4070).
     */
    public enum Body { BOX, ROUND, HEADLIGHT }

    /** How far a headlight brick's front is set back (LDU), and how tall the lip under it is. */
    public static final int HEADLIGHT_INSET = 4, HEADLIGHT_LIP = 4;
    /** Side studs stand this far below the top of the body (LDU; LDraw's side-stud bricks). */
    public static final int SIDE_STUD_DROP = 10;

    /** One stud's pitch, a plate's height and a stud's own size, in LDraw units (LDU, 0.4 mm). */
    public static final int STUD = 20, PLATE = 8, STUD_DIAMETER = 12, STUD_HEIGHT = 4;

    /** The plain mould of its kind: the full grid of studs (none for a tile), square body. */
    public Mould(String part, String key, Kind kind, int width, int depth, int plates, String... aliases) {
        this(part, key, kind, width, depth, plates, kind == Kind.TILE ? Top.NONE : Top.GRID, Body.BOX, 0, aliases);
    }

    /** A mould with no side studs. */
    public Mould(String part, String key, Kind kind, int width, int depth, int plates, Top top, Body body, String... aliases) {
        this(part, key, kind, width, depth, plates, top, body, 0, aliases);
    }

    /** A stud: where its base's middle is and which way it points, in the piece's own frame (LDU; a unit normal). */
    public record Stud(float x, float y, float z, float nx, float ny, float nz) {
        public boolean onTop() {
            return ny > 0.5f;
        }
    }

    /**
     * A Technic joint, in the piece's own frame (LDU): a pin hole (round, or an axle's cross) or one 20 long piece of a
     * pin or axle (a shaft segment), by its middle and its axis (a unit vector). {@code cross}: an axle hole, or an
     * axle's segment (a pin's is round). Round holes take pins and axles (turning freely); cross holes only axles.
     */
    public record Joint(float x, float y, float z, float ax, float ay, float az, boolean cross, float len) {
        /** A joint the usual length (a Technic hole through a brick, a shaft's segment). */
        public Joint(float x, float y, float z, float ax, float ay, float az, boolean cross) {
            this(x, y, z, ax, ay, az, cross, JOINT_LENGTH);
        }
    }

    /**
     * A bar joint, in the piece's own frame (LDU): a stretch of bar (a bar piece or a handle), a clip that grips a bar
     * (or a closed ring a bar runs through), or a bar hole (a hollow stud, a round plate's underside) a bar's end goes
     * into. By its middle (a hole: its mouth) and axis (a hole: pointing out of the piece), and its length along the axis
     * (a hole: how deep). {@code free}: which of a bar's ends are free (1 the axis' way, 2 the other; -1 told by the piece's
     * bounds). {@code flip}: turned end for end, a bar piece is not the same (a bar with a stop).
     */
    public record Grip(float x, float y, float z, float ax, float ay, float az, GripKind kind, float len, boolean flip, int free) {
        /** A joint whose free ends (a bar's) are told by the piece's bounds. */
        public Grip(float x, float y, float z, float ax, float ay, float az, GripKind kind, float len, boolean flip) {
            this(x, y, z, ax, ay, az, kind, len, flip, -1);
        }
    }

    /** A bar stretch, a clip, a bar hole with a floor, or a bar hole right through (a bar may pass out the far side). */
    public enum GripKind { BAR, CLIP, HOLE, THROUGH }

    /** A bar's radius (LDU; 3.2 mm), a clip's width along its bar, and how deep a bar goes into a hollow stud. */
    public static final float BAR_RADIUS = 4, CLIP_WIDTH = 8, HOLLOW_DEPTH = 6;

    /**
     * The open studs' holes into the body, for drawing: {x, y, z (the stud's base), nx, ny, nz (out), how far the hole
     * runs on into the body below the base (0: only the stud is hollow), 1 if right through}.
     */
    public List<float[]> studHoles() {
        return Points.of(this).studHoles;
    }

    /** For each of {@link #allStuds()}: whether it is hollow (an open stud a bar's end goes into; cached). */
    public List<Boolean> hollowStuds() {
        return Points.of(this).hollow;
    }

    /**
     * A pivot (hinges, turntables): where two parts of a pair turn about one another, in the piece's own frame (LDU):
     * the point on the axis, the axis, the arm (from the point toward the piece's body, square to the axis), its
     * {@code kind} and the kind it pairs with ({@code mate}), and the room the pair shares round it ({@code reach}
     * from the axis, {@code half} along it: the two bodies may overlap there).
     */
    public record Pivot(float x, float y, float z, float ax, float ay, float az, float rx, float ry, float rz, String kind, String mate,
                        float reach, float half) {}

    /** The piece's pivots (cached). */
    public List<Pivot> pivots() {
        return Points.of(this).pivots;
    }

    /** The piece's bar joints (cached). */
    public List<Grip> grips() {
        return Points.of(this).grips;
    }

    /** A Technic hole's radius and a joint's length along its axis (LDU; LDraw's peghole). */
    public static final float PIN_RADIUS = 6, JOINT_LENGTH = 20;

    /** The piece's Technic holes (cached). */
    public List<Joint> pinHoles() {
        return Points.of(this).pinHoles;
    }

    /** The piece's pin and axle segments (cached). */
    public List<Joint> shafts() {
        return Points.of(this).shafts;
    }

    public boolean studs() {
        return top != Top.NONE;
    }

    public boolean round() {
        return body == Body.ROUND;
    }

    /** How far the front (+z) face is set back from the footprint's edge, in LDU (a headlight brick's). */
    public float frontInset() {
        return body == Body.HEADLIGHT ? HEADLIGHT_INSET : 0;
    }

    /**
     * One solid of a piece's body: a prism along x from {@code x0} to {@code x1} whose outline across it is the convex
     * polygon {@code profile} ((z, y) pairs, LDU). A box is a prism with a rectangle outline; a slope's is a wedge.
     */
    public record Solid(float x0, float x1, float[] profile, boolean vertical, float r0, float r1) {
        /** A prism along x (the usual kind). */
        public Solid(float x0, float x1, float[] profile) {
            this(x0, x1, profile, false, 0, 0);
        }

        public static Solid box(float x0, float y0, float z0, float x1, float y1, float z1) {
            return new Solid(x0, x1, new float[] {z0, y0, z1, y0, z1, y1, z0, y1});
        }

        /**
         * A prism standing up, from {@code y0} to {@code y1}, whose outline seen from above is {@code xz} ((x, z) pairs):
         * wedge plates, quarter and half round tiles, round corner plates. {@code x0}/{@code x1} hold y0/y1.
         */
        public static Solid upright(float y0, float y1, float[] xz) {
            return new Solid(y0, y1, xz, true, 0, 0);
        }

        /** A round solid standing up from {@code y0} (radius {@code r0}) to {@code y1} (radius {@code r1}): a cone or cylinder. */
        public static Solid cone(float y0, float y1, float r0, float r1) {
            return new Solid(y0, y1, new float[0], true, r0, r1);
        }

        public boolean isCone() {
            return r0 > 0 || r1 > 0;
        }

        /** Whether its outline is a rectangle square to the axes. */
        public boolean isBox() {
            if (isCone() || profile.length != 8) {
                return false;
            }
            for (int i = 0; i < 4; i++) {
                float z0 = profile[2 * i], y0 = profile[2 * i + 1], z1 = profile[(2 * i + 2) % 8], y1 = profile[(2 * i + 3) % 8];
                if (z0 != z1 && y0 != y1) {
                    return false;
                }
            }
            return true;
        }

        /** Whether a point (the piece's frame) lies inside, more than {@code margin} from every face. */
        public boolean contains(float x, float y, float z, float margin) {
            if (isCone()) {
                if (y < x0 + margin || y > x1 - margin) {
                    return false;
                }
                float r = r0 + (r1 - r0) * (y - x0) / (x1 - x0);
                return Math.hypot(x, z) < r - margin;
            }
            // along x: outline (z, y); upright: along y, outline (x, z)
            float a = vertical ? y : x, u = vertical ? x : z, v = vertical ? z : y;
            if (a < x0 + margin || a > x1 - margin) {
                return false;
            }
            int n = profile.length / 2;
            float sign = 0;
            for (int i = 0; i < n; i++) {
                float pu = profile[2 * i], pv = profile[2 * i + 1], qu = profile[(2 * i + 2) % profile.length], qv = profile[(2 * i + 3) % profile.length];
                float eu = qu - pu, ev = qv - pv, len = (float) Math.sqrt(eu * eu + ev * ev);
                if (len < 1e-6f) {
                    continue;
                }
                float cross = (eu * (v - pv) - ev * (u - pu)) / len;     // signed distance from the edge
                if (Math.abs(cross) < margin) {
                    return false;
                }
                if (sign == 0) {
                    sign = Math.signum(cross);
                }
                if (cross * sign < margin) {
                    return false;
                }
            }
            return sign != 0;
        }

        /** {minZ, minY, maxZ, maxY} of the outline. */
        public float[] extent() {
            float[] e = {Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
            for (int i = 0; i < profile.length; i += 2) {
                e[0] = Math.min(e[0], profile[i]);
                e[1] = Math.min(e[1], profile[i + 1]);
                e[2] = Math.max(e[2], profile[i]);
                e[3] = Math.max(e[3], profile[i + 1]);
            }
            return e;
        }

        /** The outline's height range over z in [za, zb]: the outline cut to that band, its lowest and highest points. */
        float[] yRange(float za, float zb) {
            List<float[]> pts = new ArrayList<>();
            for (int i = 0; i < profile.length; i += 2) {
                pts.add(new float[] {profile[i], profile[i + 1]});
            }
            pts = clip(pts, za, true);
            pts = clip(pts, zb, false);
            float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
            for (float[] p : pts) {
                lo = Math.min(lo, p[1]);
                hi = Math.max(hi, p[1]);
            }
            return new float[] {lo, hi};
        }

        /** The polygon's part with z at least ({@code keepAbove}) or at most {@code z} (Sutherland-Hodgman). */
        private static List<float[]> clip(List<float[]> in, float z, boolean keepAbove) {
            List<float[]> out = new ArrayList<>();
            for (int i = 0; i < in.size(); i++) {
                float[] a = in.get(i), b = in.get((i + 1) % in.size());
                boolean ina = keepAbove ? a[0] >= z - 1e-5f : a[0] <= z + 1e-5f, inb = keepAbove ? b[0] >= z - 1e-5f : b[0] <= z + 1e-5f;
                if (ina) {
                    out.add(a);
                }
                if (ina != inb) {
                    float t = (z - a[0]) / (b[0] - a[0]);
                    out.add(new float[] {z, a[1] + (b[1] - a[1]) * t});
                }
            }
            return out;
        }
    }

    /** The body's solids, in the piece's frame (cached). */
    public List<Solid> solids() {
        return Points.of(this).solids;
    }

    /**
     * The body as boxes {x0, y0, z0, x1, y1, z1} (LDU, the piece's frame): each box solid as it is, each wedge as a few
     * steps around it (for walking, aiming and overlap; cached).
     */
    public List<float[]> boxes() {
        return Points.of(this).boxes;
    }

    /** The box round the body and its studs {x0, y0, z0, x1, y1, z1} (LDU, the piece's frame; cached). */
    public float[] bounds() {
        return Points.of(this).bounds;
    }

    /**
     * Where the piece's origin (the middle of its footprint's underside) lies in the part's own LDraw frame (y down):
     * most parts have theirs at the top's middle, so (0, height, 0); slopes at their stud row, the cheese slope at its
     * underside (from the LDraw files, 2026-12-20).
     */
    public float[] ldrawOrigin() {
        MouldShapes.Shape sh = MouldShapes.of(key);
        return sh != null && sh.ldrawOrigin() != null ? sh.ldrawOrigin() : new float[] {0, height(), 0};
    }

    /** Whether LDraw has this part along z where the mod has it along x (the bush, the axle joiner). */
    public boolean ldrawAlongZ() {
        MouldShapes.Shape sh = MouldShapes.of(key);
        return sh != null && sh.ldrawAlongZ();
    }

    /** Height of the body in LDU (studs not counted). */
    public int height() {
        return plates * PLATE;
    }

    /** The studs on top, as {x, z} pairs in LDU (cached). */
    public List<float[]> studPoints() {
        return Points.of(this).studs;
    }

    /**
     * Every stud, on top and on the side, with its direction (cached). Side studs stand on the +z face (the front of a
     * piece with studs on one side; LDraw's -z), in a row along x, {@link #SIDE_STUD_DROP} below the top.
     */
    public List<Stud> allStuds() {
        return Points.of(this).all;
    }

    /** A hole's height above the underside: its third value, if it has one (a curved slope's raised back), else 0. */
    public static float holeY(float[] hole) {
        return hole.length > 2 ? hole[2] : 0;
    }

    /** Where studs go in underneath, as {x, z} or {x, z, y} in LDU (cached). */
    public List<float[]> holePoints() {
        return Points.of(this).holes;
    }

    /** The connector points of each mould, worked out once. */
    private record Points(List<float[]> studs, List<float[]> holes, List<Stud> all, List<Solid> solids, List<float[]> boxes, float[] bounds,
                          List<Joint> pinHoles, List<Joint> shafts, List<Grip> grips, List<Boolean> hollow, List<float[]> studHoles,
                          List<Pivot> pivots) {
        private static final java.util.Map<String, Points> CACHE = new java.util.concurrent.ConcurrentHashMap<>();

        static Points of(Mould m) {
            return CACHE.computeIfAbsent(m.key, k -> make(m));
        }

        /** Boxes cut in two where they cross {@code at} along axis {@code k}. */
        private static List<float[]> cut(List<float[]> boxes, int k, float at) {
            List<float[]> out = new ArrayList<>();
            for (float[] bx : boxes) {
                if (bx[k] < at - 0.5f && bx[k + 3] > at + 0.5f) {
                    float[] lo = bx.clone(), hi = bx.clone();
                    lo[k + 3] = at;
                    hi[k] = at;
                    out.add(lo);
                    out.add(hi);
                } else {
                    out.add(bx);
                }
            }
            return out;
        }

        private static Points make(Mould m) {
            float hw = m.width * STUD / 2f, hd = m.depth * STUD / 2f;
            List<float[]> grid = new ArrayList<>();
            for (int i = 0; i < m.width; i++) {
                for (int j = 0; j < m.depth; j++) {
                    grid.add(new float[] {-hw + STUD / 2f + i * STUD, -hd + STUD / 2f + j * STUD});
                }
            }
            List<float[]> studs = switch (m.top) {
                case GRID -> grid;
                case CENTRE -> List.of(new float[] {0, 0});
                case NONE -> List.of();
            };
            MouldShapes.Shape sh = MouldShapes.of(m.key);
            List<float[]> holes = new ArrayList<>(grid);
            if (sh != null && sh.holes() != null) {
                holes = new ArrayList<>(sh.holes());
            } else if (m.width >= 2 && m.depth >= 2) {
                for (int i = 1; i < m.width; i++) {
                    for (int j = 1; j < m.depth; j++) {
                        holes.add(new float[] {-hw + i * STUD, -hd + j * STUD});
                    }
                }
            }
            List<Stud> all = new ArrayList<>();
            if (sh != null && sh.studs() != null) {
                all.addAll(sh.studs());
                studs = new ArrayList<>();
                for (Stud st : sh.studs()) {
                    if (st.onTop()) {
                        studs.add(new float[] {st.x(), st.z()});
                    }
                }
            } else {
                for (float[] st : studs) {
                    all.add(new Stud(st[0], m.height(), st[1], 0, 1, 0));
                }
                for (int i = 0; i < m.sideStuds; i++) {
                    all.add(new Stud(-hw + STUD / 2f + i * STUD, m.height() - SIDE_STUD_DROP, hd - m.frontInset(), 0, 0, 1));
                }
            }
            // The body's solids: a shape's own, or the box (a headlight brick's: set back above its lip).
            List<Solid> solids = new ArrayList<>();
            if (sh != null && sh.solids() != null) {
                solids.addAll(sh.solids());
            } else if (m.body == Body.HEADLIGHT) {
                solids.add(Solid.box(-hw, 0, -hd, hw, m.height(), hd - HEADLIGHT_INSET));
                solids.add(Solid.box(-hw, 0, hd - HEADLIGHT_INSET, hw, HEADLIGHT_LIP, hd));
            } else {
                solids.add(Solid.box(-hw, 0, -hd, hw, m.height(), hd));
            }
            Meshes.Mesh mesh = Meshes.of(m.key);
            List<Joint> pinHoles = new ArrayList<>();
            for (Joint j : sh != null && sh.pinHoles() != null ? sh.pinHoles() : List.<Joint>of()) {
                // (a long hole read as one: a place for each 20 long pin or axle piece in it)
                int parts = mesh != null && j.len() > 30 ? Math.round(j.len() / JOINT_LENGTH) : 1;
                for (int k = 0; k < parts; k++) {
                    float len = j.len() / parts, off = (k - (parts - 1) / 2f) * len;
                    pinHoles.add(parts == 1 ? j : new Joint(j.x() + j.ax() * off, j.y() + j.ay() * off, j.z() + j.az() * off, j.ax(), j.ay(), j.az(), j.cross(), len));
                }
            }
            List<Joint> shafts = sh != null && sh.shafts() != null ? sh.shafts() : List.of();
            List<float[]> boxes = new ArrayList<>();
            // A pin or axle: one box per segment, so a segment sitting in a hole can be told apart (BrickWorld.blocked).
            for (Joint j : mesh != null ? List.<Joint>of() : shafts) {
                float h = JOINT_LENGTH / 2, r = PIN_RADIUS;
                float hx = Math.abs(j.ax()) > 0.5f ? h : r, hy = Math.abs(j.ay()) > 0.5f ? h : r, hz = Math.abs(j.az()) > 0.5f ? h : r;
                boxes.add(new float[] {j.x() - hx, j.y() - hy, j.z() - hz, j.x() + hx, j.y() + hy, j.z() + hz});
            }
            for (Solid so : shafts.isEmpty() ? solids : List.<Solid>of()) {
                if (so.isCone()) {
                    // A cone: a few stacked square boxes inside it (for walking, aiming and overlap).
                    for (int k = 0; k < 3; k++) {
                        float ya = so.x0() + (so.x1() - so.x0()) * k / 3, yb = so.x0() + (so.x1() - so.x0()) * (k + 1) / 3;
                        float r = Math.max(so.r0() + (so.r1() - so.r0()) * k / 3f, so.r0() + (so.r1() - so.r0()) * (k + 1) / 3f) * 0.85f;
                        boxes.add(new float[] {-r, ya, -r, r, yb, r});
                    }
                    continue;
                }
                float[] e = so.extent();
                if (so.vertical()) {
                    // Standing up: the outline (x, z) cut into bands across x, each band's z range, the solid's height.
                    if (so.isBox()) {
                        boxes.add(new float[] {e[0], so.x0(), e[1], e[2], so.x1(), e[3]});
                        continue;
                    }
                    int steps = Math.max(2, Math.round((e[2] - e[0]) / 5f));
                    for (int k = 0; k < steps; k++) {
                        float xa = e[0] + (e[2] - e[0]) * k / steps, xb = e[0] + (e[2] - e[0]) * (k + 1) / steps;
                        float[] z = so.yRange(xa, xb);
                        if (z[1] > z[0]) {
                            boxes.add(new float[] {xa, so.x0(), z[0], xb, so.x1(), z[1]});
                        }
                    }
                    continue;
                }
                if (so.isBox()) {
                    boxes.add(new float[] {so.x0(), e[1], e[0], so.x1(), e[3], e[2]});
                    continue;
                }
                int steps = Math.max(2, Math.round((e[2] - e[0]) / 5f));
                for (int k = 0; k < steps; k++) {
                    float za = e[0] + (e[2] - e[0]) * k / steps, zb = e[0] + (e[2] - e[0]) * (k + 1) / steps;
                    float[] y = so.yRange(za, zb);
                    if (y[1] > y[0]) {
                        boxes.add(new float[] {so.x0(), y[0], za, so.x1(), y[1], zb});
                    }
                }
            }
            if (mesh != null) {
                // A piece drawn from its LDraw geometry: its own boxes, cut where a clip or bar hole is (6 LDU round its
                // axis), so the part round a bar is a box of its own (BrickWorld lets it share room with the bar).
                List<float[]> mb = new ArrayList<>(mesh.boxes());
                for (Grip g : sh != null && sh.grips() != null ? sh.grips() : List.<Grip>of()) {
                    float[] at = {g.x(), g.y(), g.z()};
                    int ax = Math.abs(g.ax()) > 0.5f ? 0 : Math.abs(g.az()) > 0.5f ? 2 : 1;
                    float dir = ax == 0 ? g.ax() : ax == 1 ? g.ay() : g.az();
                    for (int k = 0; k < 3; k++) {
                        float[] cuts;
                        if (k != ax) {
                            cuts = new float[] {at[k] - 6, at[k] + 6};
                        } else if (g.kind() == GripKind.HOLE || g.kind() == GripKind.THROUGH) {
                            cuts = new float[] {at[k], at[k] - dir * g.len()};          // (the hole's mouth and floor)
                        } else if (g.kind() == GripKind.CLIP) {
                            cuts = new float[] {at[k] - CLIP_WIDTH / 2, at[k] + CLIP_WIDTH / 2};
                        } else {
                            continue;
                        }
                        for (float cut : cuts) {
                            mb = cut(mb, k, cut);
                        }
                    }
                }
                // and where a pin or axle is: a box of its own for each 20 long piece, to sit in a hole
                for (Joint j : shafts) {
                    float[] at = {j.x(), j.y(), j.z()};
                    int ax = Math.abs(j.ax()) > 0.5f ? 0 : Math.abs(j.az()) > 0.5f ? 2 : 1;
                    for (int k = 0; k < 3; k++) {
                        float r = k == ax ? j.len() / 2 : PIN_RADIUS + 1;
                        mb = cut(cut(mb, k, at[k] - r), k, at[k] + r);
                    }
                }
                boxes.addAll(mb);
            }
            float[] b = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
            for (float[] bx : boxes) {
                for (int i = 0; i < 3; i++) {
                    b[i] = Math.min(b[i], bx[i]);
                    b[i + 3] = Math.max(b[i + 3], bx[i + 3]);
                }
            }
            for (Stud st : all) {
                float r = STUD_DIAMETER / 2f;
                float[] tip = {st.x() + st.nx() * STUD_HEIGHT, st.y() + st.ny() * STUD_HEIGHT, st.z() + st.nz() * STUD_HEIGHT};
                float[] mid = {st.x(), st.y(), st.z()};
                for (float[] pt : new float[][] {tip, mid}) {
                    for (int i = 0; i < 3; i++) {
                        b[i] = Math.min(b[i], pt[i] - r);
                        b[i + 3] = Math.max(b[i + 3], pt[i] + r);
                    }
                }
            }
            // Hollow studs (HollowStuds, from the LDraw files): each is also a bar hole, its mouth at the stud's top.
            List<Boolean> hollow = new ArrayList<>();
            List<Grip> grips = new ArrayList<>(sh != null && sh.grips() != null ? sh.grips() : List.of());
            float[] open = HollowStuds.BY_PART.get(m.part);
            MouldShapes.Shape shp = sh;
            float[] o = shp != null && shp.ldrawOrigin() != null ? shp.ldrawOrigin() : new float[] {0, m.height(), 0};
            List<float[]> studHoles = new ArrayList<>();
            for (Stud st : all) {
                float depth = 0;
                if (open != null && (shp == null || !shp.ldrawAlongZ())) {
                    float lx = o[0] + st.x(), ly = o[1] - st.y(), lz = o[2] - st.z();
                    for (int i = 0; i + 3 < open.length; i += 4) {
                        if (Math.abs(open[i] - lx) < 1 && Math.abs(open[i + 1] - ly) < 1 && Math.abs(open[i + 2] - lz) < 1) {
                            depth = open[i + 3];
                            break;
                        }
                    }
                }
                hollow.add(depth != 0);
                if (depth == 0) {
                    continue;
                }
                // The mouth at the stud's top; a floor {@code depth} down, or (negative) a hole right through that long, a
                // bar going in at either end.
                float len = Math.abs(depth);
                float mx = st.x() + st.nx() * STUD_HEIGHT, my = st.y() + st.ny() * STUD_HEIGHT, mz = st.z() + st.nz() * STUD_HEIGHT;
                GripKind kind = depth < 0 ? GripKind.THROUGH : GripKind.HOLE;
                grips.add(new Grip(mx, my, mz, st.nx(), st.ny(), st.nz(), kind, len, false));
                if (depth < 0) {
                    grips.add(new Grip(mx - st.nx() * len, my - st.ny() * len, mz - st.nz() * len, -st.nx(), -st.ny(), -st.nz(), kind, len, false));
                }
                studHoles.add(new float[] {st.x(), st.y(), st.z(), st.nx(), st.ny(), st.nz(), Math.max(0, len - STUD_HEIGHT), depth < 0 ? 1 : 0});
            }
            return new Points(List.copyOf(studs), List.copyOf(holes), List.copyOf(all), List.copyOf(solids), List.copyOf(boxes), b,
                    List.copyOf(pinHoles), List.copyOf(shafts), List.copyOf(grips), List.copyOf(hollow), List.copyOf(studHoles),
                    sh != null && sh.pivots() != null ? List.copyOf(sh.pivots()) : List.of());
        }
    }
}
