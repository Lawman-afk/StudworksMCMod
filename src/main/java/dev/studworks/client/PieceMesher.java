package dev.studworks.client;

import java.util.ArrayList;
import java.util.List;

import dev.studworks.brick.Mould;
import dev.studworks.brick.Piece;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

/**
 * The shapes of pieces as quads (DESIGN §4, §8): the body as a box, each stud a true round post of {@link #SIDES}
 * sides with a flat top. Studs under another piece are left out (nobody sees them). Used for the chunk's mesh and for
 * the placing ghost, through a {@link Sink}.
 */
public final class PieceMesher {
    /** Sides of a stud: round at any distance a stud can be seen at (a stud is 4 pixels across at 4 studs a block). */
    static final int SIDES = 12;
    /** Seam quads' colour index: the piece's plus this times (1 + its shade level in {@link #SHADES}). */
    public static final int SHADE_OFFSET = dev.studworks.brick.Palette.ALL.size();
    /** Sides of a round body: rounder than a stud, as it is bigger. */
    static final int ROUND_SIDES = 24;
    /** A stud's rim, by its sides: more on a big one, fewer on a miniature's (a pixel or less across). */
    private static final Rim RIM_BIG = new Rim(24, 0), RIM = new Rim(SIDES, 0), RIM_SMALL = new Rim(8, 0), RIM_TINY = new Rim(4, Math.PI / 4);

    private record Rim(int sides, float[] cos, float[] sin) {
        Rim(int sides, double from) {
            this(sides, new float[sides + 1], new float[sides + 1]);
            for (int i = 0; i <= sides; i++) {
                cos[i] = (float) Math.cos(Math.PI * 2 * i / sides + from);
                sin[i] = (float) Math.sin(Math.PI * 2 * i / sides + from);
            }
        }

        static Rim of(int scale) {
            return scale <= 2 ? RIM_BIG : scale <= 8 ? RIM : scale == 16 ? RIM_SMALL : RIM_TINY;
        }
    }

    /** Where quads go: four corners in blocks (from the cell's lowest corner), facing out along {@code normal}. */
    public interface Sink {
        void quad(Vector3f a, Vector3f b, Vector3f c, Vector3f d, Vector3f normal, Direction facing, int colour);
    }

    private PieceMesher() {}

    /** Every piece in {@code pieces}, its studs left out where another of them, or one of {@code covers}, sits on them. */
    public static void mesh(List<Piece> pieces, List<AABB> covers, Sink sink) {
        List<AABB> bodies = new ArrayList<>(pieces.size() + covers.size());
        bodies.addAll(covers);
        for (Piece p : pieces) {
            if (!dev.studworks.brick.Palette.get(p.colour()).transparent() && !p.shape().holePoints().isEmpty()) {
                bodies.addAll(p.bodyBoxes());                   // (studs show through a transparent piece, and a bar or pin hides none)
            }
        }
        Hidden hidden = null;
        for (Piece p : pieces) {
            if (!p.mini()) {
                piece(p, bodies, 0, sink, SEAMS);
                continue;
            }
            if (hidden == null) {
                hidden = new Hidden(pieces, covers, 12);
            }
            piece(p, List.of(), 0, hidden.visible(p, sink), false);
        }
    }

    /**
     * Seams where pieces meet: off. Tried three ways on 2026-12-20 (a darker shade, a thin black line, rounded-edge
     * shading); the user: "Nevermind just scratch that idea for now and move on". The code stays for a later try.
     */
    public static final boolean SEAMS = false;

    /**
     * Seams the way brick renders and games make them (researched 2026-12-20, after a darker shade and then a black line
     * both looked wrong to the user): not a drawn line but rounded edges. Where two pieces meet, a strip {@link #SEAM}
     * wide along each face's edge is shaded as if it turned toward the edge (lighter where it would face up, darker where
     * it would face down or sideways), with a thin {@link #CORE} crease in shadow at the very edge. Sizes don't change.
     */
    public static final float SEAM = 1.2f, CORE = 0.3f;
    /** Shades a seam strip can take (shares of the colour); the cell's tint list holds each colour at each of them. */
    public static final float[] SHADES = {0.40f, 0.55f, 0.68f, 0.78f, 0.86f, 0.93f, 1.0f, 1.07f, 1.14f, 1.22f, 1.30f};

    /**
     * How far a ghost is drawn in from the piece's true faces (LDU): a ghost's faces lying exactly on the surface under
     * it, or on a neighbour's face, flickered as the two fought over which was in front.
     */
    public static final float GHOST_INSET = 0.6f;

    /** One piece; {@code covers} are the bodies that may sit on its studs. */
    public static void piece(Piece p, List<AABB> covers, Sink sink) {
        piece(p, covers, 0, sink);
    }

    /** One piece, every face {@code inset} LDU in from where it truly lies (0 for the world's pieces). */
    public static void piece(Piece p, List<AABB> covers, float inset, Sink sink) {
        piece(p, covers, inset, sink, false);
    }

    /**
     * One piece; with {@code seams}, a thin darker line along each face edge where another piece's body lies just past
     * it (the seam real bricks show where they meet; the pieces keep their full size). Seam quads come with the colour
     * index plus the palette's size (the cell's tint list has the darker colours there).
     */
    public static void piece(Piece p, List<AABB> covers, float inset, Sink sink, boolean seams) {
        Mould m = p.shape();
        float hw = m.width() * Mould.STUD / 2f, hd = m.depth() * Mould.STUD / 2f, h = m.height();
        Ctx c = new Ctx(p, sink);
        // Holes cut through the body: Technic pin holes, and open studs' holes on into it (a bar's way in).
        List<float[]> cuts = new ArrayList<>();
        for (Mould.Joint j : m.pinHoles()) {
            cuts.add(new float[] {j.x(), j.y(), j.z(), j.ax(), j.ay(), j.az(), Mould.PIN_RADIUS, j.len() / 2});
        }
        for (float[] sh : m.studHoles()) {
            if (sh[6] > 0.5f) {
                float half = sh[6] / 2;
                cuts.add(new float[] {sh[0] - sh[3] * half, sh[1] - sh[4] * half, sh[2] - sh[5] * half, sh[3], sh[4], sh[5], Mould.BAR_RADIUS + 0.1f, half});
            }
        }
        c.holes = cuts.isEmpty() ? null : cuts;
        if (seams && !dev.studworks.brick.Palette.get(p.colour()).transparent()) {
            c.others = covers;
            c.self = p.bodyBoxes();
        }
        // The body, at its full size: neighbours touch, no gap (after the user's look, 2026-12-20).
        if (m.round()) {
            c.round(0, inset, h - inset, 0, hw - inset);
        } else {
            float bodyInset = inset;
            if (inset > 0) {
                // A see-through ghost: drawn whole and shrunk, without the faces where its solids meet (they showed
                // through as lines, after the user's look: the corner tile looked cut in two).
                c.ghost(m, inset);
                bodyInset = 0;
            }
            float inset0 = inset;
            inset = bodyInset;
            for (Mould.Solid so : m.solids()) {
                if (so.isCone()) {
                    c.cone(so, inset);
                } else if (so.isBox()) {
                    float[] e = so.extent();
                    if (so.vertical()) {
                        c.box(e[0] + inset, so.x0() + inset, e[1] + inset, e[2] - inset, so.x1() - inset, e[3] - inset);
                    } else {
                        c.box(so.x0() + inset, e[1] + inset, e[0] + inset, so.x1() - inset, e[3] - inset, e[2] - inset);
                    }
                } else {
                    c.prism(so, inset);
                }
            }
            dev.studworks.brick.Meshes.Mesh mesh = dev.studworks.brick.Meshes.of(m.key());
            if (mesh != null) {
                boolean clear = dev.studworks.brick.Palette.get(p.colour()).transparent();
                c.mesh(mesh.faces(), false, clear);
                c.mesh(mesh.twoSidedFaces(), true, clear);
            }
            if (c.holes != null && mesh == null) {                 // (a mesh has its holes' walls of its own)
                for (float[] j : c.holes) {
                    c.holeWall(j);
                }
            }
            c.solids = null;
            inset = inset0;
        }
        // On a piece drawn from its LDraw file the face's hole for a stud is cut 16-sided; a 12-sided stud as wide left
        // slivers round its foot (after the user's look: gaps round a 1x1's side studs): a hair wider covers them.
        // (a miniature's square stud: as wide across its flats as the round one)
        float r = (p.scale() == 32 ? 8f : p.scale() == 16 ? 6.5f : dev.studworks.brick.Meshes.of(m.key()) != null ? 6.25f : Mould.STUD_DIAMETER / 2f) - inset;
        Vector3f probe = new Vector3f();
        double s = 1.0 / p.lduPerBlock();
        List<Boolean> hollow = m.hollowStuds();
        List<Mould.Stud> studList = m.allStuds();
        for (int si = 0; si < studList.size(); si++) {
            Mould.Stud st = studList.get(si);
            float half = Mould.STUD_HEIGHT / 2f;
            p.toCell(st.x() + st.nx() * half, st.y() + st.ny() * half, st.z() + st.nz() * half, probe);
            if (covered(covers, probe.x * s, probe.y * s, probe.z * s)) {
                continue;
            }
            if (hollow.get(si) && !p.mini()) {
                c.sideStud(st, r, inset, true, dev.studworks.brick.Meshes.of(m.key()) != null);   // (an open stud: a tube a bar goes into)
            } else if (st.onTop()) {
                c.stud(st.x(), st.y() - inset, st.y() + Mould.STUD_HEIGHT - inset, st.z(), r);
            } else {
                c.sideStud(st, r, inset);
            }
        }
    }

    private static boolean covered(List<AABB> covers, double x, double y, double z) {
        for (AABB b : covers) {
            if (x > b.minX && x < b.maxX && y > b.minY && y < b.maxY && z > b.minZ && z < b.maxZ) {
                return true;
            }
        }
        return false;
    }

    /** One piece's frame: turns its own LDU into the cell's blocks. */
    private static final class Ctx {
        private final Piece p;
        private final Sink sink;
        private final Quaternionfc q;
        private final float s;
        private final int colour;
        private final int sides;
        private final float[] cos, sin;
        /** A see-through piece: its faces drawn from inside too. */
        private final boolean seeThrough;
        /** The colour index the next quad gets (the piece's, or its seam shade). */
        private int colourNow;
        private final Vector3f a = new Vector3f(), b = new Vector3f(), c = new Vector3f(), d = new Vector3f(), n = new Vector3f();
        private final Vector3f ia = new Vector3f(), ib = new Vector3f(), ic = new Vector3f(), id = new Vector3f();

        Ctx(Piece p, Sink sink) {
            this.p = p;
            this.sink = sink;
            this.q = p.rotation();
            this.s = 1f / p.lduPerBlock();
            this.colour = p.colour();
            Rim rim = Rim.of(p.scale());
            this.sides = rim.sides;
            this.cos = rim.cos;
            this.sin = rim.sin;
            // (not for a piece drawn from its LDraw file: its own inner walls and hollows are many layers already, and
            // doubled, the blend of so many see-through faces shifted as Minecraft re-sorted them while one moved;
            // after the user's look, 2026-12-22)
            this.seeThrough = dev.studworks.brick.Palette.get(p.colour()).transparent() && dev.studworks.brick.Meshes.of(p.shape().key()) == null;
            this.colourNow = colour;
        }

        private void at(Vector3f out, float x, float y, float z) {
            p.toCell(x, y, z, out).mul(s);
        }

        /** For a ghost's body: its solids (to leave out faces inside another), and the shrink about its middle. */
        List<Mould.Solid> solids;
        private float gx, gy, gz, fx = 1, fy = 1, fz = 1;

        void ghost(Mould m, float inset) {
            float[] lo = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE}, hi = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
            for (float[] b : m.boxes()) {
                for (int i = 0; i < 3; i++) {
                    lo[i] = Math.min(lo[i], b[i]);
                    hi[i] = Math.max(hi[i], b[i + 3]);
                }
            }
            gx = (lo[0] + hi[0]) / 2;
            gy = (lo[1] + hi[1]) / 2;
            gz = (lo[2] + hi[2]) / 2;
            fx = shrink(hi[0] - lo[0], inset);
            fy = shrink(hi[1] - lo[1], inset);
            fz = shrink(hi[2] - lo[2], inset);
            solids = m.solids();
        }

        private static float shrink(float size, float inset) {
            return size > 4 * inset ? (size - 2 * inset) / size : 1;
        }

        /** A quad given in the piece's frame, with its outward normal there; wound to face out. */
        void quad(float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3,
                  float nx, float ny, float nz) {
            if (solids == null) {
                emit(x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3, nx, ny, nz);
            } else {
                ghostQuad(new float[] {x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3}, nx, ny, nz, 0);
            }
        }

        /** Whether a point just outside a face is free (not inside another of the piece's solids). */
        private boolean open(float x, float y, float z, float nx, float ny, float nz) {
            float px = x + nx * 0.3f, py = y + ny * 0.3f, pz = z + nz * 0.3f;
            for (Mould.Solid so : solids) {
                if (so.contains(px, py, pz, 0.05f)) {
                    return false;
                }
            }
            return true;
        }

        /** A ghost's face: whole where it is outside, none where it lies inside another solid, else split and looked at again. */
        private void ghostQuad(float[] q, float nx, float ny, float nz, int depth) {
            float cx = (q[0] + q[3] + q[6] + q[9]) / 4, cy = (q[1] + q[4] + q[7] + q[10]) / 4, cz = (q[2] + q[5] + q[8] + q[11]) / 4;
            int free = 5;
            if (solids.size() > 1) {
                free = open(cx, cy, cz, nx, ny, nz) ? 1 : 0;
                for (int i = 0; i < 4; i++) {
                    // the corners, a little in (a corner on another solid's edge counts by its own side)
                    free += open(q[3 * i] * 0.85f + cx * 0.15f, q[3 * i + 1] * 0.85f + cy * 0.15f, q[3 * i + 2] * 0.85f + cz * 0.15f, nx, ny, nz) ? 1 : 0;
                }
            }
            if (free == 0 || depth >= 4 && free < 3) {
                return;
            }
            if (free == 5 || depth >= 4) {
                float[] s = new float[12];
                for (int i = 0; i < 4; i++) {
                    s[3 * i] = gx + (q[3 * i] - gx) * fx;
                    s[3 * i + 1] = gy + (q[3 * i + 1] - gy) * fy;
                    s[3 * i + 2] = gz + (q[3 * i + 2] - gz) * fz;
                }
                emit(s[0], s[1], s[2], s[3], s[4], s[5], s[6], s[7], s[8], s[9], s[10], s[11], nx, ny, nz);
                return;
            }
            float[] m01 = mid(q, 0, 1), m12 = mid(q, 1, 2), m23 = mid(q, 2, 3), m30 = mid(q, 3, 0), cc = {cx, cy, cz};
            ghostQuad(join(pt(q, 0), m01, cc, m30), nx, ny, nz, depth + 1);
            ghostQuad(join(m01, pt(q, 1), m12, cc), nx, ny, nz, depth + 1);
            ghostQuad(join(cc, m12, pt(q, 2), m23), nx, ny, nz, depth + 1);
            ghostQuad(join(m30, cc, m23, pt(q, 3)), nx, ny, nz, depth + 1);
        }

        private static float[] pt(float[] q, int i) {
            return new float[] {q[3 * i], q[3 * i + 1], q[3 * i + 2]};
        }

        private static float[] mid(float[] q, int i, int j) {
            return new float[] {(q[3 * i] + q[3 * j]) / 2, (q[3 * i + 1] + q[3 * j + 1]) / 2, (q[3 * i + 2] + q[3 * j + 2]) / 2};
        }

        private static float[] join(float[] a, float[] b, float[] c, float[] d) {
            return new float[] {a[0], a[1], a[2], b[0], b[1], b[2], c[0], c[1], c[2], d[0], d[1], d[2]};
        }

        private void emit(float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3,
                  float nx, float ny, float nz) {
            // Wound counter-clockwise seen from outside: flip if the corners turn the other way.
            float ux = x1 - x0, uy = y1 - y0, uz = z1 - z0, vx = x2 - x0, vy = y2 - y0, vz = z2 - z0;
            float cx = uy * vz - uz * vy, cy = uz * vx - ux * vz, cz = ux * vy - uy * vx;
            if (cx * nx + cy * ny + cz * nz < 0) {
                float tx = x1, ty = y1, tz = z1;
                x1 = x3;
                y1 = y3;
                z1 = z3;
                x3 = tx;
                y3 = ty;
                z3 = tz;
            }
            at(a, x0, y0, z0);
            at(b, x1, y1, z1);
            at(c, x2, y2, z2);
            at(d, x3, y3, z3);
            n.set(nx, ny, nz);
            q.transform(n).normalize();
            sink.quad(a, b, c, d, n, Direction.getNearest(n.x, n.y, n.z), colourNow);
            if (seeThrough) {
                // See-through plastic shows its far walls, tubes and studs from inside, tinted again: the depth real
                // trans pieces have (after the user's look: they looked like a thin film). Set a hair in from the
                // outside (0.5 LDU): on the face, it lay on the face of a piece touching it and flickered.
                float in = -0.5f * s;
                ia.set(a).fma(in, n);
                ib.set(b).fma(in, n);
                ic.set(c).fma(in, n);
                id.set(d).fma(in, n);
                n.negate();
                sink.quad(ia, id, ic, ib, n, Direction.getNearest(n.x, n.y, n.z), colourNow);
            }
        }

        /**
         * A piece's LDraw triangles, lit by their own facing: wound counter-clockwise from outside (drawn once), or
         * {@code both} ways (from files that don't say which side is out).
         */
        void mesh(float[] q, boolean both, boolean clear) {
            for (int i = 0; i + 11 < q.length; i += 12) {
                boolean tri = q[i + 9] == q[i + 6] && q[i + 10] == q[i + 7] && q[i + 11] == q[i + 8];
                if (tri && clear) {
                    // See-through: a triangle as three faces of four true corners (a corner twice puts a face's middle,
                    // by which see-through faces are sorted, off its true middle; they swapped as one moved: after the
                    // user's look, 2026-12-22)
                    float gx = (q[i] + q[i + 3] + q[i + 6]) / 3, gy = (q[i + 1] + q[i + 4] + q[i + 7]) / 3, gz = (q[i + 2] + q[i + 5] + q[i + 8]) / 3;
                    for (int k = 0; k < 3; k++) {
                        int a = i + 3 * k, b = i + 3 * ((k + 1) % 3), c = i + 3 * ((k + 2) % 3);
                        face(q[a], q[a + 1], q[a + 2], (q[a] + q[b]) / 2, (q[a + 1] + q[b + 1]) / 2, (q[a + 2] + q[b + 2]) / 2, gx, gy, gz,
                                (q[a] + q[c]) / 2, (q[a + 1] + q[c + 1]) / 2, (q[a + 2] + q[c + 2]) / 2, both);
                    }
                } else {
                    face(q[i], q[i + 1], q[i + 2], q[i + 3], q[i + 4], q[i + 5], q[i + 6], q[i + 7], q[i + 8], q[i + 9], q[i + 10], q[i + 11], both);
                }
            }
        }

        /** One face of four corners, lit by its own facing (from its first three corners), drawn both ways if asked. */
        private void face(float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3, boolean both) {
            float ux = x1 - x0, uy = y1 - y0, uz = z1 - z0, vx = x2 - x0, vy = y2 - y0, vz = z2 - z0;
            float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
            float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (len < 1e-4f) {
                return;
            }
            nx /= len;
            ny /= len;
            nz /= len;
            quad(x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3, nx, ny, nz);
            if (both) {
                quad(x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3, -nx, -ny, -nz);
            }
        }

        /** With seams: the bodies around (blocks, cell frame) and this piece's own; null for none. */
        List<AABB> others, self;
        private final Vector3f probe = new Vector3f();

        void box(float x0, float y0, float z0, float x1, float y1, float z1) {
            if (others != null) {
                float[] lo = {x0, y0, z0}, hi = {x1, y1, z1};
                for (int axis = 0; axis < 3; axis++) {
                    face(axis, false, lo, hi);
                    face(axis, true, lo, hi);
                }
                return;
            }
            if (holes != null) {
                // Faces a Technic hole opens on, cut round it.
                float[] lo = {x0, y0, z0}, hi = {x1, y1, z1};
                for (int axis = 0; axis < 3; axis++) {
                    int u = (axis + 1) % 3, v = (axis + 2) % 3;
                    float[] poly = {lo[u], lo[v], hi[u], lo[v], hi[u], hi[v], lo[u], hi[v]};
                    for (int side = 0; side < 2; side++) {
                        float w = side == 0 ? lo[axis] : hi[axis];
                        if (!holedFace(poly, axis, w, side == 0 ? -1 : 1)) {
                            float[] q = new float[12];
                            for (int k = 0; k < 4; k++) {
                                q[3 * k + axis] = w;
                                q[3 * k + u] = poly[2 * k];
                                q[3 * k + v] = poly[2 * k + 1];
                            }
                            float[] n = new float[3];
                            n[axis] = side == 0 ? -1 : 1;
                            quad(q[0], q[1], q[2], q[3], q[4], q[5], q[6], q[7], q[8], q[9], q[10], q[11], n[0], n[1], n[2]);
                        }
                    }
                }
                return;
            }
            quad(x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0, 1, 0);
            quad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0);
            quad(x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, 0, 0, -1);
            quad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1);
            quad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0);
            quad(x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, 1, 0, 0);
        }

        /** Holes cut through the body (null for none): {x, y, z (middle), axis x, y, z, radius, half length}. */
        List<float[]> holes;

        /**
         * A face square to {@code axis} at {@code w} (normal {@code sign} along it), outline {@code poly} ((u, v) pairs in
         * the next two axes' order, convex), with the Technic holes that open on it cut out: split between the holes,
         * each part fanned from its hole's 16-sided rim out to its edge. False if no hole opens on it (nothing drawn).
         */
        boolean holedFace(float[] poly, int axis, float w, float sign) {
            int u = (axis + 1) % 3, v = (axis + 2) % 3;
            List<float[]> on = new ArrayList<>();
            for (float[] j : holes) {
                float[] c = {j[0], j[1], j[2]}, d = {j[3], j[4], j[5]};
                if (Math.abs(d[axis]) < 0.5f || Math.abs(Math.abs(c[axis] - w) - j[7]) > 0.6f) {
                    continue;
                }
                if (inside(poly, c[u], c[v])) {
                    on.add(new float[] {c[u], c[v], j[6]});
                }
            }
            if (on.isEmpty()) {
                return false;
            }
            // Split between neighbouring holes, along the way they are spread.
            boolean alongU = on.size() < 2 || Math.abs(on.get(0)[0] - on.get(1)[0]) > Math.abs(on.get(0)[1] - on.get(1)[1]);
            int k = alongU ? 0 : 1;
            on.sort((a, b) -> Float.compare(a[k], b[k]));
            for (int i = 0; i < on.size(); i++) {
                float[] cell = poly;
                if (i > 0) {
                    cell = clip(cell, k, (on.get(i - 1)[k] + on.get(i)[k]) / 2, true);
                }
                if (i + 1 < on.size()) {
                    cell = clip(cell, k, (on.get(i)[k] + on.get(i + 1)[k]) / 2, false);
                }
                ring(cell, on.get(i), axis, w, sign);
            }
            return true;
        }

        /** One part of a holed face: from the hole's rim out to the part's outline, by rays through both's corners. */
        private void ring(float[] cell, float[] c, int axis, float w, float sign) {
            int u = (axis + 1) % 3, v = (axis + 2) % 3;
            int sides = 16;
            float r = c.length > 2 ? c[2] : Mould.PIN_RADIUS;
            float[] rim = new float[sides * 2];
            List<Double> angles = new ArrayList<>();
            for (int i = 0; i < sides; i++) {
                double a = Math.PI * 2 * (i + 0.5) / sides;
                rim[2 * i] = c[0] + (float) (r * Math.cos(a));
                rim[2 * i + 1] = c[1] + (float) (r * Math.sin(a));
                angles.add(a);
            }
            for (int i = 0; i < cell.length; i += 2) {
                double a = Math.atan2(cell[i + 1] - c[1], cell[i] - c[0]);
                angles.add(a < 0 ? a + Math.PI * 2 : a);
            }
            angles.sort(Double::compare);
            float[] q = new float[12], n = new float[3];
            n[axis] = sign;
            for (int i = 0; i < angles.size(); i++) {
                double a0 = angles.get(i), a1 = angles.get((i + 1) % angles.size()) + (i + 1 == angles.size() ? Math.PI * 2 : 0);
                if (a1 - a0 < 1e-5) {
                    continue;
                }
                float[] in0 = hit(rim, c, a0), in1 = hit(rim, c, a1), out0 = hit(cell, c, a0), out1 = hit(cell, c, a1);
                float[][] pts = {in0, in1, out1, out0};
                for (int t = 0; t < 4; t++) {
                    q[3 * t + axis] = w;
                    q[3 * t + u] = pts[t][0];
                    q[3 * t + v] = pts[t][1];
                }
                quad(q[0], q[1], q[2], q[3], q[4], q[5], q[6], q[7], q[8], q[9], q[10], q[11], n[0], n[1], n[2]);
            }
        }

        /** Where a ray from c at angle a leaves a convex outline ((u, v) pairs). */
        private static float[] hit(float[] poly, float[] c, double a) {
            double dx = Math.cos(a), dy = Math.sin(a), best = Double.MAX_VALUE;
            int n = poly.length / 2;
            for (int i = 0; i < n; i++) {
                double px = poly[2 * i], py = poly[2 * i + 1], qx = poly[(2 * i + 2) % poly.length], qy = poly[(2 * i + 3) % poly.length];
                double ex = qx - px, ey = qy - py, den = dx * ey - dy * ex;
                if (Math.abs(den) < 1e-9) {
                    continue;
                }
                double t = ((px - c[0]) * ey - (py - c[1]) * ex) / den, s = ((px - c[0]) * dy - (py - c[1]) * dx) / den;
                if (t > 1e-6 && s >= -1e-6 && s <= 1 + 1e-6 && t < best) {
                    best = t;
                }
            }
            if (best == Double.MAX_VALUE) {
                best = 0;
            }
            return new float[] {(float) (c[0] + dx * best), (float) (c[1] + dy * best)};
        }

        /** Whether a point lies inside a convex outline ((u, v) pairs, either way round). */
        private static boolean inside(float[] poly, float x, float y) {
            int n = poly.length / 2;
            float sign = 0;
            for (int i = 0; i < n; i++) {
                float px = poly[2 * i], py = poly[2 * i + 1], qx = poly[(2 * i + 2) % poly.length], qy = poly[(2 * i + 3) % poly.length];
                float cr = (qx - px) * (y - py) - (qy - py) * (x - px);
                if (Math.abs(cr) < 1e-4f) {
                    continue;
                }
                if (sign == 0) {
                    sign = Math.signum(cr);
                } else if (Math.signum(cr) != sign) {
                    return false;
                }
            }
            return true;
        }

        /** A convex outline cut to coordinate k (0: u, 1: v) at least ({@code above}) or at most {@code at}. */
        private static float[] clip(float[] poly, int k, float at, boolean above) {
            List<float[]> out = new ArrayList<>();
            int n = poly.length / 2;
            for (int i = 0; i < n; i++) {
                float[] a = {poly[2 * i], poly[2 * i + 1]}, b = {poly[(2 * i + 2) % poly.length], poly[(2 * i + 3) % poly.length]};
                boolean ina = above ? a[k] >= at - 1e-5f : a[k] <= at + 1e-5f, inb = above ? b[k] >= at - 1e-5f : b[k] <= at + 1e-5f;
                if (ina) {
                    out.add(a);
                }
                if (ina != inb) {
                    float t = (at - a[k]) / (b[k] - a[k]);
                    out.add(new float[] {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t});
                }
            }
            float[] o = new float[out.size() * 2];
            for (int i = 0; i < out.size(); i++) {
                o[2 * i] = out.get(i)[0];
                o[2 * i + 1] = out.get(i)[1];
            }
            return o;
        }

        /** A Technic hole's inside: 16 faces round its axis, facing in, from one end to the other. */
        void holeWall(float[] j) {
            float[] c = {j[0], j[1], j[2]}, d = {j[3], j[4], j[5]};
            int axis = Math.abs(d[0]) > 0.5f ? 0 : Math.abs(d[1]) > 0.5f ? 1 : 2, u = (axis + 1) % 3, v = (axis + 2) % 3;
            float h = j[7], r = j[6];
            int sides = 16;
            float[] q = new float[12], n = new float[3];
            for (int i = 0; i < sides; i++) {
                double a0 = Math.PI * 2 * (i + 0.5) / sides, a1 = Math.PI * 2 * (i + 1.5) / sides, am = (a0 + a1) / 2;
                float[][] pts = {{(float) Math.cos(a0), (float) Math.sin(a0), -h}, {(float) Math.cos(a1), (float) Math.sin(a1), -h},
                        {(float) Math.cos(a1), (float) Math.sin(a1), h}, {(float) Math.cos(a0), (float) Math.sin(a0), h}};
                for (int t = 0; t < 4; t++) {
                    q[3 * t + axis] = c[axis] + pts[t][2];
                    q[3 * t + u] = c[u] + r * pts[t][0];
                    q[3 * t + v] = c[v] + r * pts[t][1];
                }
                n[axis] = 0;
                n[u] = (float) -Math.cos(am);
                n[v] = (float) -Math.sin(am);
                quad(q[0], q[1], q[2], q[3], q[4], q[5], q[6], q[7], q[8], q[9], q[10], q[11], n[0], n[1], n[2]);
            }
        }

        /** The radius of a hole along y through (x, z) whose end lies on the plane y, or 0. */
        private float holeAt(float x, float z, float y) {
            if (holes == null) {
                return 0;
            }
            for (float[] j : holes) {
                if (Math.abs(j[4]) > 0.5f && Math.abs(j[0] - x) < 0.5f && Math.abs(j[2] - z) < 0.5f && Math.abs(Math.abs(j[1] - y) - j[7]) < 0.6f) {
                    return j[6];
                }
            }
            return 0;
        }

        /** A round cap at y about (x, z), radius r, with a hole there cut out: a ring. False if no hole ends there. */
        private boolean annulus(float x, float z, float y, float r, float ny) {
            float hr = holeAt(x, z, y);
            if (hr <= 0 || hr >= r) {
                return false;
            }
            int n = ROUND_SIDES;
            for (int k = 0; k < n; k++) {
                double a0 = Math.PI * 2 * k / n, a1 = Math.PI * 2 * (k + 1) / n;
                float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                quad(x + c0 * hr, y, z + s0 * hr, x + c0 * r, y, z + s0 * r, x + c1 * r, y, z + s1 * r, x + c1 * hr, y, z + s1 * hr, 0, ny, 0);
            }
            return true;
        }

        /** A round body (a round plate, brick or tile): a 24-sided prism from y0 to y1, with its top and bottom. */
        void round(float x, float y0, float y1, float z, float r) {
            int n = ROUND_SIDES;
            for (int k = 0; k < n; k++) {
                double a0 = Math.PI * 2 * k / n, a1 = Math.PI * 2 * (k + 1) / n, am = (a0 + a1) / 2;
                float ax = x + (float) Math.cos(a0) * r, az = z + (float) Math.sin(a0) * r;
                float bx = x + (float) Math.cos(a1) * r, bz = z + (float) Math.sin(a1) * r;
                quad(ax, y0, az, bx, y0, bz, bx, y1, bz, ax, y1, az, (float) Math.cos(am), 0, (float) Math.sin(am));
            }
            for (int side = 0; side < 2; side++) {
                float y = side == 0 ? y1 : y0;
                if (!annulus(x, z, y, r, side == 0 ? 1 : -1)) {
                    for (int k = 0; k < n; k += 2) {
                        double a0 = Math.PI * 2 * k / n, a1 = Math.PI * 2 * (k + 1) / n, a2 = Math.PI * 2 * (k + 2) / n;
                        quad(x, y, z, x + (float) Math.cos(a0) * r, y, z + (float) Math.sin(a0) * r, x + (float) Math.cos(a1) * r, y,
                                z + (float) Math.sin(a1) * r, x + (float) Math.cos(a2) * r, y, z + (float) Math.sin(a2) * r, 0, side == 0 ? 1 : -1, 0);
                    }
                }
            }
        }

        /** A stud on a side face: standing out along its direction, from the face (less the inset) to its tip. */
        void sideStud(Mould.Stud st, float r, float inset) {
            sideStud(st, r, inset, false);
        }

        /** A stud pointing any way; {@code hollow}: open at its end (a ring, its inside and a floor below). */
        void sideStud(Mould.Stud st, float r, float inset, boolean hollow) {
            sideStud(st, r, inset, hollow, false);
        }

        /**
         * {@code pocket}: a piece drawn from its LDraw file, whose face has only a hole under an open stud: its hole goes on
         * a little into the body to a floor (seen through, the brick's open inside and the ground under it looked like
         * gaps; after the user's look).
         */
        void sideStud(Mould.Stud st, float r, float inset, boolean hollow, boolean pocket) {
            float nx = st.nx(), ny = st.ny(), nz = st.nz();
            // Two directions across the stud: a = n x up (or x for an up stud), b = n x a.
            float ax, ay, az;
            if (Math.abs(ny) < 0.9f) {
                ax = -nz;
                ay = 0;
                az = nx;
            } else {
                ax = 1;
                ay = 0;
                az = 0;
            }
            float al = (float) Math.sqrt(ax * ax + ay * ay + az * az);
            ax /= al;
            ay /= al;
            az /= al;
            float bx = ny * az - nz * ay, by = nz * ax - nx * az, bz = nx * ay - ny * ax;
            float b0 = -inset, b1 = Mould.STUD_HEIGHT - inset;      // from the face out
            for (int k = 0; k < sides; k++) {
                float c0 = cos[k] * r, s0 = sin[k] * r, c1 = cos[k + 1] * r, s1 = sin[k + 1] * r;
                float mx = (cos[k] + cos[k + 1]) / 2, ms = (sin[k] + sin[k + 1]) / 2;
                float px0 = st.x() + ax * c0 + bx * s0, py0 = st.y() + ay * c0 + by * s0, pz0 = st.z() + az * c0 + bz * s0;
                float px1 = st.x() + ax * c1 + bx * s1, py1 = st.y() + ay * c1 + by * s1, pz1 = st.z() + az * c1 + bz * s1;
                quad(px0 + nx * b0, py0 + ny * b0, pz0 + nz * b0, px1 + nx * b0, py1 + ny * b0, pz1 + nz * b0,
                        px1 + nx * b1, py1 + ny * b1, pz1 + nz * b1, px0 + nx * b1, py0 + ny * b1, pz0 + nz * b1,
                        ax * mx + bx * ms, ay * mx + by * ms, az * mx + bz * ms);
            }
            if (hollow) {
                float ri = Mould.BAR_RADIUS + 0.1f, fl = pocket ? b0 - Mould.HOLLOW_DEPTH : b0;   // (the floor: the face it stands on, or the pocket's)
                for (int k = 0; k < sides; k++) {
                    float c0 = cos[k], s0 = sin[k], c1 = cos[k + 1], s1 = sin[k + 1];
                    float mx = (c0 + c1) / 2, ms = (s0 + s1) / 2;
                    float[] o0 = {st.x() + (ax * c0 + bx * s0) * r, st.y() + (ay * c0 + by * s0) * r, st.z() + (az * c0 + bz * s0) * r};
                    float[] o1 = {st.x() + (ax * c1 + bx * s1) * r, st.y() + (ay * c1 + by * s1) * r, st.z() + (az * c1 + bz * s1) * r};
                    float[] i0 = {st.x() + (ax * c0 + bx * s0) * ri, st.y() + (ay * c0 + by * s0) * ri, st.z() + (az * c0 + bz * s0) * ri};
                    float[] i1 = {st.x() + (ax * c1 + bx * s1) * ri, st.y() + (ay * c1 + by * s1) * ri, st.z() + (az * c1 + bz * s1) * ri};
                    // the ring at the top
                    quad(i0[0] + nx * b1, i0[1] + ny * b1, i0[2] + nz * b1, o0[0] + nx * b1, o0[1] + ny * b1, o0[2] + nz * b1,
                            o1[0] + nx * b1, o1[1] + ny * b1, o1[2] + nz * b1, i1[0] + nx * b1, i1[1] + ny * b1, i1[2] + nz * b1, nx, ny, nz);
                    // the inside, facing in
                    quad(i0[0] + nx * fl, i0[1] + ny * fl, i0[2] + nz * fl, i1[0] + nx * fl, i1[1] + ny * fl, i1[2] + nz * fl,
                            i1[0] + nx * b1, i1[1] + ny * b1, i1[2] + nz * b1, i0[0] + nx * b1, i0[1] + ny * b1, i0[2] + nz * b1,
                            -(ax * mx + bx * ms), -(ay * mx + by * ms), -(az * mx + bz * ms));
                    if (pocket) {
                        // the pocket's floor, facing out
                        quad(st.x() + nx * fl, st.y() + ny * fl, st.z() + nz * fl, i0[0] + nx * fl, i0[1] + ny * fl, i0[2] + nz * fl,
                                i1[0] + nx * fl, i1[1] + ny * fl, i1[2] + nz * fl, i1[0] + nx * fl, i1[1] + ny * fl, i1[2] + nz * fl, nx, ny, nz);
                    }
                }
                return;
            }
            for (int k = 0; k < sides; k += 2) {
                float tx = st.x() + nx * b1, ty = st.y() + ny * b1, tz = st.z() + nz * b1;
                float[][] rim = new float[3][];
                for (int j = 0; j < 3; j++) {
                    float cj = cos[k + j] * r, sj = sin[k + j] * r;
                    rim[j] = new float[] {tx + ax * cj + bx * sj, ty + ay * cj + by * sj, tz + az * cj + bz * sj};
                }
                quad(tx, ty, tz, rim[0][0], rim[0][1], rim[0][2], rim[1][0], rim[1][1], rim[1][2], rim[2][0], rim[2][1], rim[2][2], nx, ny, nz);
            }
        }

        /**
         * One face of a box (across {@code axis}, at its high or low side), cut into a middle, four edge strips and four
         * corners; strip pieces where another body lies just past the edge (in the face's plane, just behind it) are
         * drawn darker: the seam.
         */
        private void face(int axis, boolean high, float[] lo, float[] hi) {
            int ua = (axis + 1) % 3, va = (axis + 2) % 3;
            float plane = high ? hi[axis] : lo[axis];
            float u0 = lo[ua], u1 = hi[ua], v0 = lo[va], v1 = hi[va];
            float w = SEAM;
            if (u1 - u0 < 3 * w || v1 - v0 < 3 * w) {
                rect(axis, high, plane, u0, u1, v0, v1, colour);
                return;
            }
            float sign = high ? 1 : -1;
            // Each edge's seam runs: [edge][run] = {start, end, dark}.
            List<float[]> bottom = runs(axis, plane, sign, ua, va, u0 + w, u1 - w, v0, -1);
            List<float[]> top = runs(axis, plane, sign, ua, va, u0 + w, u1 - w, v1, 1);
            List<float[]> left = runs(axis, plane, sign, va, ua, v0 + w, v1 - w, u0, -1);
            List<float[]> right = runs(axis, plane, sign, va, ua, v0 + w, v1 - w, u1, 1);
            rect(axis, high, plane, u0 + w, u1 - w, v0 + w, v1 - w, colour);
            float c = CORE;
            int bev0 = bevel(axis, sign, va, -1), bev1 = bevel(axis, sign, va, 1), bevL = bevel(axis, sign, ua, -1), bevR = bevel(axis, sign, ua, 1);
            int crease = shaded(0);
            for (float[] r : bottom) {
                if (r[2] > 0) {
                    rect(axis, high, plane, r[0], r[1], v0, v0 + c, crease);
                    rect(axis, high, plane, r[0], r[1], v0 + c, v0 + w, bev0);
                } else {
                    rect(axis, high, plane, r[0], r[1], v0, v0 + w, colour);
                }
            }
            for (float[] r : top) {
                if (r[2] > 0) {
                    rect(axis, high, plane, r[0], r[1], v1 - c, v1, crease);
                    rect(axis, high, plane, r[0], r[1], v1 - w, v1 - c, bev1);
                } else {
                    rect(axis, high, plane, r[0], r[1], v1 - w, v1, colour);
                }
            }
            for (float[] r : left) {
                if (r[2] > 0) {
                    rect(axis, high, plane, u0, u0 + c, r[0], r[1], crease);
                    rect(axis, high, plane, u0 + c, u0 + w, r[0], r[1], bevL);
                } else {
                    rect(axis, high, plane, u0, u0 + w, r[0], r[1], colour);
                }
            }
            for (float[] r : right) {
                if (r[2] > 0) {
                    rect(axis, high, plane, u1 - c, u1, r[0], r[1], crease);
                    rect(axis, high, plane, u1 - w, u1 - c, r[0], r[1], bevR);
                } else {
                    rect(axis, high, plane, u1 - w, u1, r[0], r[1], colour);
                }
            }
            // Corners: as the seam reaching them (the darker of two), or plain.
            rect(axis, high, plane, u0, u0 + w, v0, v0 + w, corner(dev.studworks.legacy.J21.first(bottom), bev0, dev.studworks.legacy.J21.first(left), bevL));
            rect(axis, high, plane, u1 - w, u1, v0, v0 + w, corner(dev.studworks.legacy.J21.last(bottom), bev0, dev.studworks.legacy.J21.first(right), bevR));
            rect(axis, high, plane, u0, u0 + w, v1 - w, v1, corner(dev.studworks.legacy.J21.first(top), bev1, dev.studworks.legacy.J21.last(left), bevL));
            rect(axis, high, plane, u1 - w, u1, v1 - w, v1, corner(dev.studworks.legacy.J21.last(top), bev1, dev.studworks.legacy.J21.last(right), bevR));
        }

        private int corner(float[] a, int shadeA, float[] b, int shadeB) {
            if (a[2] > 0 && b[2] > 0) {
                return Math.min(shadeA, shadeB);                // (the darker of the two: lower levels are darker)
            }
            return a[2] > 0 ? shadeA : b[2] > 0 ? shadeB : colour;
        }

        /** The colour index for shade {@code level} of {@link #SHADES}. */
        private int shaded(int level) {
            return colour + SHADE_OFFSET * (1 + level);
        }

        /**
         * A seam strip's shade: the face's normal turned 45 degrees toward its edge (along {@code ea}, toward {@code dir}),
         * lit as the game lights faces (up brightest, down darkest, the sides between), against the face's own light.
         */
        private int bevel(int axis, float sign, int ea, float dir) {
            float[] n = new float[3], t = new float[3];
            n[axis] = sign;
            t[axis] = sign;
            t[ea] = dir;
            float face = light(n), turned = light(t);
            float k = turned / face;
            int best = 0;
            for (int i = 1; i < SHADES.length; i++) {
                if (Math.abs(SHADES[i] - k) < Math.abs(SHADES[best] - k)) {
                    best = i;
                }
            }
            return shaded(best);
        }

        /** How bright the game lights a direction (of the piece's frame, turned into the world): its face shading. */
        private float light(float[] v) {
            Vector3f w = q.transform(new Vector3f(v[0], v[1], v[2])).normalize();
            return 0.6f * w.x * w.x + 0.8f * w.z * w.z + (w.y > 0 ? 1.0f : 0.5f) * w.y * w.y;
        }

        /**
         * Along one edge (running along axis {@code ra} from {@code from} to {@code to}, lying at {@code at} on axis
         * {@code oa}, beyond it toward {@code out}): runs of whether another body lies just past it, merged.
         */
        private List<float[]> runs(int axis, float plane, float sign, int ra, int oa, float from, float to, float at, float out) {
            List<float[]> list = new ArrayList<>();
            int n = Math.max(1, Math.round((to - from) / 5f));
            float step = (to - from) / n;
            for (int i = 0; i < n; i++) {
                float a = from + step * i, b = a + step;
                float[] pt = new float[3];
                pt[axis] = plane - sign * 0.5f;                  // just behind the face
                pt[ra] = (a + b) / 2;
                pt[oa] = at + out * 0.5f;                        // just past the edge
                boolean d = touches(pt);
                if (!list.isEmpty() && (dev.studworks.legacy.J21.last(list)[2] > 0) == d) {
                    dev.studworks.legacy.J21.last(list)[1] = b;
                } else {
                    list.add(new float[] {a, b, d ? 1 : 0});
                }
            }
            return list;
        }

        /** Whether a point of the piece's frame lies in another body (not one of this piece's own). */
        private boolean touches(float[] pt) {
            p.toCell(pt[0], pt[1], pt[2], probe).mul(s);
            for (AABB b : self) {
                if (probe.x > b.minX && probe.x < b.maxX && probe.y > b.minY && probe.y < b.maxY && probe.z > b.minZ && probe.z < b.maxZ) {
                    return false;
                }
            }
            for (AABB b : others) {
                if (probe.x > b.minX && probe.x < b.maxX && probe.y > b.minY && probe.y < b.maxY && probe.z > b.minZ && probe.z < b.maxZ) {
                    return true;
                }
            }
            return false;
        }

        /** A face rectangle across {@code axis} at {@code plane}, spanning (u, v) on the next two axes, facing out. */
        private void rect(int axis, boolean high, float plane, float u0, float u1, float v0, float v1, int col) {
            int ua = (axis + 1) % 3, va = (axis + 2) % 3;
            float[][] c = new float[4][3];
            float[][] uv = {{u0, v0}, {u1, v0}, {u1, v1}, {u0, v1}};
            for (int k = 0; k < 4; k++) {
                c[k][axis] = plane;
                c[k][ua] = uv[k][0];
                c[k][va] = uv[k][1];
            }
            float[] nrm = new float[3];
            nrm[axis] = high ? 1 : -1;
            int keep = colour;
            colourNow = col;
            quad(c[0][0], c[0][1], c[0][2], c[1][0], c[1][1], c[1][2], c[2][0], c[2][1], c[2][2], c[3][0], c[3][1], c[3][2], nrm[0], nrm[1], nrm[2]);
            colourNow = keep;
        }

        /**
         * A solid that isn't a box (a slope's wedge): its two ends (the outline, as a fan) and a quad along each edge of
         * the outline, each facing out from the outline's middle; drawn {@code inset} in for a ghost.
         */
        void prism(Mould.Solid so, float inset) {
            float[] pr = so.profile();
            int n = pr.length / 2;
            float cz = 0, cy = 0;
            for (int i = 0; i < n; i++) {
                cz += pr[2 * i] / n;
                cy += pr[2 * i + 1] / n;
            }
            float[] zs = new float[n], ys = new float[n];
            for (int i = 0; i < n; i++) {
                float dz = pr[2 * i] - cz, dy = pr[2 * i + 1] - cy, len = (float) Math.sqrt(dz * dz + dy * dy);
                float k = len < 1e-4f ? 0 : inset / len;
                zs[i] = pr[2 * i] - dz * k;
                ys[i] = pr[2 * i + 1] - dy * k;
            }
            float x0 = so.x0() + inset, x1 = so.x1() - inset;
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                float ez = zs[j] - zs[i], ey = ys[j] - ys[i];
                float nz = ey, ny = -ez;                         // perpendicular to the edge, then out from the middle
                float mz = (zs[i] + zs[j]) / 2 - cz, my = (ys[i] + ys[j]) / 2 - cy;
                if (nz * mz + ny * my < 0) {
                    nz = -nz;
                    ny = -ny;
                }
                float nl = (float) Math.sqrt(nz * nz + ny * ny);
                if (nl < 1e-6f) {
                    continue;
                }
                boolean v = so.vertical();
                // (an along-x prism's outline is (z, y); an upright one's is (x, z) with the axis y)
                quad(v ? zs[i] : x0, v ? x0 : ys[i], v ? ys[i] : zs[i], v ? zs[i] : x1, v ? x1 : ys[i], v ? ys[i] : zs[i],
                        v ? zs[j] : x1, v ? x1 : ys[j], v ? ys[j] : zs[j], v ? zs[j] : x0, v ? x0 : ys[j], v ? ys[j] : zs[j],
                        v ? nz / nl : 0, v ? 0 : ny / nl, v ? ny / nl : nz / nl);
            }
            boolean[] cut = new boolean[2];
            if (holes != null) {
                // Caps a Technic hole opens on (a beam's top and bottom, a joiner's ends), cut round it.
                boolean v = so.vertical();
                float[] poly = new float[2 * n];
                for (int i = 0; i < n; i++) {
                    // the cap's plane: an upright prism's is y (u = z, v = x), an along-x prism's is x (u = y, v = z)
                    poly[2 * i] = ys[i];
                    poly[2 * i + 1] = zs[i];
                }
                for (int side = 0; side < 2; side++) {
                    cut[side] = holedFace(poly, v ? 1 : 0, side == 0 ? x0 : x1, side == 0 ? -1 : 1);
                }
            }
            for (int i = 1; i + 1 < n; i++) {
                for (float x : new float[] {x0, x1}) {
                    float nx = x == x0 ? -1 : 1;
                    if (cut[x == x0 ? 0 : 1]) {
                        continue;
                    }
                    if (so.vertical()) {
                        quad(zs[0], x, ys[0], zs[i], x, ys[i], zs[i + 1], x, ys[i + 1], zs[i + 1], x, ys[i + 1], 0, nx, 0);
                    } else {
                        quad(x, ys[0], zs[0], x, ys[i], zs[i], x, ys[i + 1], zs[i + 1], x, ys[i + 1], zs[i + 1], nx, 0, 0);
                    }
                }
            }
        }

        /** A cone (or cylinder) standing up: 24 sides, its slant faces leaning as the cone does, a top and a bottom. */
        void cone(Mould.Solid so, float inset) {
            int n = ROUND_SIDES;
            float y0 = so.x0() + inset, y1 = so.x1() - inset, r0 = so.r0() - inset, r1 = so.r1() - inset;
            float lean = (r0 - r1) / Math.max(1e-4f, y1 - y0);         // how far the side leans in per unit up
            for (int k = 0; k < n; k++) {
                double a0 = Math.PI * 2 * k / n, a1 = Math.PI * 2 * (k + 1) / n, am = (a0 + a1) / 2;
                float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                float nl = (float) Math.sqrt(1 + lean * lean);
                quad(c0 * r0, y0, s0 * r0, c1 * r0, y0, s1 * r0, c1 * r1, y1, s1 * r1, c0 * r1, y1, s0 * r1,
                        (float) Math.cos(am) / nl, lean / nl, (float) Math.sin(am) / nl);
            }
            for (int k = 0; k < n; k += 2) {
                for (int side = 0; side < 2; side++) {
                    float y = side == 0 ? y1 : y0, r = side == 0 ? r1 : r0;
                    if (r <= 0 || k == 0 && annulus(0, 0, y, r, side == 0 ? 1 : -1) || k > 0 && holeAt(0, 0, y) > 0) {
                        continue;
                    }
                    double a0 = Math.PI * 2 * k / n, a1 = Math.PI * 2 * (k + 1) / n, a2 = Math.PI * 2 * (k + 2) / n;
                    quad(0, y, 0, (float) Math.cos(a0) * r, y, (float) Math.sin(a0) * r, (float) Math.cos(a1) * r, y, (float) Math.sin(a1) * r,
                            (float) Math.cos(a2) * r, y, (float) Math.sin(a2) * r, 0, side == 0 ? 1 : -1, 0);
                }
            }
        }

        /** A round stud standing on y0, up to y1, centred at (x, z). */
        void stud(float x, float y0, float y1, float z, float r) {
            for (int k = 0; k < sides; k++) {
                float ax = x + cos[k] * r, az = z + sin[k] * r, bx = x + cos[k + 1] * r, bz = z + sin[k + 1] * r;
                float mx = (cos[k] + cos[k + 1]) / 2, mz = (sin[k] + sin[k + 1]) / 2;
                quad(ax, y0, az, bx, y0, bz, bx, y1, bz, ax, y1, az, mx, 0, mz);
            }
            // The top: a fan of quads, each the centre and three corners of the rim.
            for (int k = 0; k < sides; k += 2) {
                quad(x, y1, z, x + cos[k] * r, y1, z + sin[k] * r, x + cos[k + 1] * r, y1, z + sin[k + 1] * r,
                        x + cos[k + 2] * r, y1, z + sin[k + 2] * r, 0, 1, 0);
            }
        }
    }
}
