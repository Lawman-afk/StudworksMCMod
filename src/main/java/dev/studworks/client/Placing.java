package dev.studworks.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.commands.RenderPass;

import dev.studworks.Studworks;
import dev.studworks.brick.BrickWorld;
import dev.studworks.brick.Connect;
import dev.studworks.brick.Mould;
import dev.studworks.brick.Moulds;
import dev.studworks.brick.Palette;
import dev.studworks.brick.Piece;
import dev.studworks.brick.PieceItem;
import dev.studworks.brick.PieceRay;
import dev.studworks.network.SWNetwork;
import dev.studworks.registry.SWRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Placing pieces by hand (DESIGN §5): while a piece is held, a see-through ghost shows where it goes, snapped to the
 * studs of what is aimed at (a piece's top, underside or side; a block's face). Right-click places it, left-click on a
 * piece takes that piece, R turns the held piece a quarter turn (with Shift, 15 degrees: DESIGN §7's angled pieces, which
 * fit only where one stud holds them). The server checks each ask (SWNetwork).
 */
public final class Placing {
    public static final KeyMapping.Category CATEGORY = new KeyMapping.Category(Identifier.fromNamespaceAndPath(Studworks.MODID, "studworks"));
    public static final KeyMapping TURN = new KeyMapping("key.studworks.turn", KeyConflictContext.IN_GAME, InputConstants.Type.KEYBOARD,
            InputConstants.KEY_R, CATEGORY);
    /** Chooses which of the held piece's holes (its anchor) goes on the stud aimed at: V forward, Shift+V back. */
    public static final KeyMapping ANCHOR = new KeyMapping("key.studworks.anchor", KeyConflictContext.IN_GAME, InputConstants.Type.KEYBOARD,
            InputConstants.KEY_V, CATEGORY);

    /** The size of the next piece, build or set placed: B smaller, Shift+B bigger (DESIGN §3). */
    public static final KeyMapping SIZE = new KeyMapping("key.studworks.size", KeyConflictContext.IN_GAME, InputConstants.Type.KEYBOARD,
            InputConstants.KEY_B, CATEGORY);
    /** Studs to a block for a piece put on a block (on a piece it takes that piece's), and for a set's base. */
    private static int size = Piece.DEFAULT_SCALE;
    /** The lifted build's size (0: as it was lifted). */
    private static int buildSize;
    private static dev.studworks.brick.@Nullable Assembly sized, sizedOf;

    static int size() {
        return size;
    }

    /** Dev check (devworld.Lab): chooses the size of pieces, and of the lifted build. */
    public static void setSize(int scale) {
        size = scale;
        buildSize = scale;
    }

    /** Steps through the sizes and says which one is chosen. */
    private static int step(Minecraft mc, int from) {
        int to = Piece.nextScale(from, mc.hasShiftDown() ? -1 : 1);
        mc.player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("studworks.size." + to));
        return to;
    }

    /** B with a piece, or a book whose set has no base yet, in hand. */
    static void cycleSize(Minecraft mc) {
        size = step(mc, size);
    }

    /** Ticks before the next piece may be taken (or a block broken) after taking one: creative's pause between blocks. */
    private static final int TAKE_PAUSE = 5;
    private static int takeDelay;
    /** The held piece's turn, in degrees (whole quarter turns, or 15 degree steps with Shift+R). */
    private static int angle;
    /** The held piece's anchor: which hole joins the stud aimed at; -1 for none (its middle goes nearest the aim). */
    private static int anchor = -1;
    /** The mould the anchor was chosen for (another mould in hand starts again with none). */
    private static int anchorMould = -1;
    /** Where the aimed piece's anchor joins, world LDU, to mark on the ghost (null: no anchor chosen). */
    private static org.joml.@Nullable Vector3d pin;
    /** Where the held piece would go this frame, and whether it fits. */
    private static BrickWorld.@Nullable Placed aimed;
    private static boolean fits;
    /** The piece looked at, for taking. */
    private static PieceRay.@Nullable Hit looked;

    private static final SubmitNodeStorage STORAGE = new SubmitNodeStorage();
    private static final PoseStack IDENTITY = new PoseStack();
    private static @Nullable FeatureRenderDispatcher dispatcher;
    private static final SubmitNodeCollector.CustomGeometryRenderer GHOST = Placing::ghost;
    private static final SubmitNodeCollector.CustomGeometryRenderer OUTLINE = Placing::outline;
    private static Vec3 cam = Vec3.ZERO;
    /** Lifted builds this client has been sent (by id), the parts still arriving, and the ids asked for. */
    private static final java.util.Map<String, dev.studworks.brick.Assembly> BUILDS = new java.util.HashMap<>();
    private static final java.util.Map<String, byte[][]> BUILD_PARTS = new java.util.HashMap<>();
    private static final java.util.Set<String> ASKED = new java.util.HashSet<>();
    private static @Nullable String buildId;
    /** The most pieces looked for before lifting, and outlined one by one. */
    private static final int PREVIEW = 2000, FRAMES = 300;
    /** How long a frame may spend on a big build's fit, or on finding the pieces to lift (the rest goes on next frame). */
    private static final long SLICE = 1_500_000L;

    /** The lifted build a tool holds, once this client has it (asked for the first time it's needed). */
    static dev.studworks.brick.@Nullable Assembly clientBuild(ItemStack tool) {
        dev.studworks.tool.LiftRef ref = dev.studworks.tool.BuildLifter.ref(tool);
        if (ref == null) {
            return null;
        }
        dev.studworks.brick.Assembly a = BUILDS.get(ref.id());
        if (a == null && ASKED.add(ref.id())) {
            ClientPacketDistributor.sendToServer(new SWNetwork.BuildNeed(ref.id()));
        }
        return a;
    }

    /** What is known of the lifted build's place: nowhere aimed at, still working it out, or whether it fits. */
    private enum Known { NOWHERE, NOT_YET, FITS, BLOCKED }

    /** The Build Lifter: the lifted build's joining piece where it would go this frame, what is known of it, and the part V chose. */
    private static BrickWorld.@Nullable Placed buildRef;
    private static Known build = Known.NOWHERE;
    private static int buildPart;
    /** Its ghost, once drawn up, and that ghost standing where the build would go. */
    private static dev.studworks.brick.@Nullable Assembly buildOf;
    private static java.util.concurrent.@Nullable CompletableFuture<GhostMesh> buildMesh;
    private static GhostMesh.@Nullable Stood buildStood;
    private static BrickWorld.@Nullable Placed buildStoodAt;
    /** Each place tried for the build, kept until the bricks change (or a second is over: other blocks may have). */
    private static final java.util.Map<BrickWorld.Placed, dev.studworks.brick.Assembly.Fit> BUILD_FITS = new java.util.HashMap<>();
    private static int fitsChanges, fitsPart;
    private static long fitsSince, notYetSince;
    /** Whether a place tried this frame isn't worked out yet. */
    private static boolean waiting;
    /** The Build Lifter, empty: the pieces a right-click would lift (the looked-at piece and all joined to it). */
    private static List<BrickWorld.Placed> liftPreview = List.of();
    private static dev.studworks.brick.Assembly.@Nullable Walk lift;
    private static int liftChanges;

    /** The book's ghost this frame. */
    private static BookClient.@Nullable Ghost book;

    private Placing() {}

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            e.registerCategory(CATEGORY);
            e.register(TURN);
            e.register(ANCHOR);
            e.register(SIZE);
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            KeptFaces.tick(Minecraft.getInstance());
            if (takeDelay > 0) {
                takeDelay--;
            }
            if (pieceHand(Minecraft.getInstance()) != null) {
                while (TURN.consumeClick()) {
                    angle = Math.floorMod(angle + (Minecraft.getInstance().hasShiftDown() ? 15 : 90), 360);
                }
                while (ANCHOR.consumeClick()) {
                    cycleAnchor(Minecraft.getInstance());
                }
                while (SIZE.consumeClick()) {
                    cycleSize(Minecraft.getInstance());
                }
            } else if (lifter(Minecraft.getInstance()) != null) {
                Minecraft mc = Minecraft.getInstance();
                while (TURN.consumeClick()) {
                    angle = Math.floorMod(angle + (mc.hasShiftDown() ? 15 : 90), 360);
                }
                while (SIZE.consumeClick()) {
                    // B: the build shrinks (Shift+B: grows), its pieces keeping their places.
                    dev.studworks.brick.Assembly held = clientBuild(lifter(mc));
                    if (held != null && !held.isEmpty()) {
                        buildSize = step(mc, buildSize == 0 ? held.scale() : buildSize);
                    }
                }
                while (ANCHOR.consumeClick()) {
                    // V: which of the build's pieces joins what is aimed at (Shift+V back).
                    dev.studworks.tool.LiftRef ref = dev.studworks.tool.BuildLifter.ref(lifter(mc));
                    int n = ref == null ? 0 : ref.count();
                    if (n > 0) {
                        buildPart = Math.floorMod(buildPart + (mc.hasShiftDown() ? -1 : 1), n);
                        mc.player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("studworks.lifter.part", buildPart + 1, n));
                    }
                }
            } else if (!BookClient.choosingBase(Minecraft.getInstance())) {
                // Pressed with nothing to turn or size: forgotten (kept, they turned the next piece picked up).
                for (KeyMapping key : List.of(TURN, ANCHOR, SIZE)) {
                    while (key.consumeClick()) {
                    }
                }
            }
        });
        SWNetwork.onBuildPart = p -> Minecraft.getInstance().execute(() -> {
            byte[][] parts = BUILD_PARTS.computeIfAbsent(p.id(), k -> new byte[p.total()][]);
            if (p.index() < parts.length) {
                parts[p.index()] = p.data();
            }
            for (byte[] part : parts) {
                if (part == null) {
                    return;
                }
            }
            BUILD_PARTS.remove(p.id());
            try {
                BUILDS.put(p.id(), SWNetwork.BuildPart.join(parts));
            } catch (RuntimeException ex) {
                Studworks.LOGGER.warn("A lifted build from the server couldn't be read", ex);
            }
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) -> {
            BUILDS.clear();
            BUILD_PARTS.clear();
            ASKED.clear();
        });
        NeoForge.EVENT_BUS.addListener(Placing::input);
        NeoForge.EVENT_BUS.addListener(Placing::draw);
        // The game's own outline would trace a whole cell's pieces as one shape: the piece outline (below) replaces it.
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ExtractBlockOutlineRenderStateEvent e) -> {
            if (e.getBlockState().is(SWRegistry.CELL.get())) {
                e.setCanceled(true);
            }
        });
    }

    /**
     * The hand whose piece a right-click places: the main hand first, as vanilla; an off-hand piece only when the main
     * hand holds no Instruction Book (the book's right-click wins, so placing a book never also places a piece).
     */
    private static @Nullable InteractionHand pieceHand(Minecraft mc) {
        if (mc.player == null) {
            return null;
        }
        if (mc.player.getMainHandItem().getItem() instanceof PieceItem) {
            return InteractionHand.MAIN_HAND;
        }
        if (mc.player.getMainHandItem().getItem() instanceof dev.studworks.instructions.InstructionBook) {
            return null;
        }
        return mc.player.getOffhandItem().getItem() instanceof PieceItem ? InteractionHand.OFF_HAND : null;
    }

    /** V: the next of the held piece's holes as its anchor (Shift+V the one before); past the last, none again. */
    private static void cycleAnchor(Minecraft mc) {
        InteractionHand hand = pieceHand(mc);
        if (hand == null || !(mc.player.getItemInHand(hand).getItem() instanceof PieceItem item)) {
            return;
        }
        Mould hm = Moulds.get(item.mould());
        int count = Connect.anchorCount(hm);
        if (item.mould() != anchorMould) {
            anchor = -1;
            anchorMould = item.mould();
        }
        // -1, 0, 1, ... count - 1, then back to -1.
        anchor = Math.floorMod(anchor + 1 + (mc.hasShiftDown() ? -1 : 1), count + 1) - 1;
        mc.player.sendOverlayMessage(anchor < 0 ? net.minecraft.network.chat.Component.translatable("studworks.anchor.none")
                : net.minecraft.network.chat.Component.translatable(!hm.shafts().isEmpty() ? "studworks.anchor.end" : !hm.grips().isEmpty() ? "studworks.anchor." + Connect.wayKind(hm) : "studworks.anchor.hole", anchor + 1, count));
    }

    /** The main hand's Build Lifter, or null. */
    static @Nullable ItemStack lifter(Minecraft mc) {
        return mc.player != null && mc.player.getMainHandItem().getItem() instanceof dev.studworks.tool.BuildLifter ? mc.player.getMainHandItem() : null;
    }

    /**
     * The Build Lifter's aim (sets {@link #build}, {@link #buildRef}, {@link #liftPreview}): empty, the pieces a
     * right-click would lift; holding a build, where it goes (its part {@link #buildPart} placed as a held piece of
     * that mould would be, turned by R, the rest following), the first place all of it fits. {@code until}: the
     * {@code System.nanoTime()} to stop at; what isn't known by then goes on next frame, the last place shown meanwhile.
     */
    private static void aimLifter(Minecraft mc, ItemStack tool, long until) {
        Known before = build;
        build = Known.NOWHERE;
        liftPreview = List.of();
        dev.studworks.tool.LiftRef ref = dev.studworks.tool.BuildLifter.ref(tool);
        if (ref == null) {
            buildId = null;
            buildOf = null;
            buildMesh = null;
            buildStood = null;
            BUILD_FITS.clear();
            PieceRay.Hit h = PieceRay.look(mc.player);
            if (h == null) {
                lift = null;
                return;
            }
            if (lift == null || liftChanges != BrickWorld.changes() || !lift.has(h.piece())) {
                liftChanges = BrickWorld.changes();
                lift = new dev.studworks.brick.Assembly.Walk(new BrickWorld.Placed(h.owner(), h.piece()), PREVIEW, java.util.Set.of());
            }
            lift.run(mc.level, until);
            liftPreview = lift.found();
            return;
        }
        lift = null;
        if (!ref.id().equals(buildId)) {
            buildId = ref.id();
            buildPart = 0;                                      // (a new build: its lowest piece joins first)
            buildSize = 0;
        }
        dev.studworks.brick.Assembly a = clientBuild(tool);
        if (a == null || a.isEmpty()) {
            return;
        }
        if (buildSize != 0 && buildSize != a.scale()) {
            if (sized == null || sizedOf != a || sized.scale() != buildSize) {
                sizedOf = a;
                sized = a.scaled(buildSize);
            }
            a = sized;
        }
        int k = Math.floorMod(buildPart, a.parts().size());
        if (a != buildOf) {
            buildOf = a;
            List<Piece> parts = a.parts();
            buildMesh = GhostMesh.of(parts, i -> Palette.get(parts.get(i).colour()).rgb());
            buildStood = null;
            BUILD_FITS.clear();
            before = Known.NOWHERE;
        }
        long now = System.nanoTime();
        if (fitsPart != k || fitsChanges != BrickWorld.changes() || now - fitsSince > 1_000_000_000L || BUILD_FITS.size() > 200) {
            if (fitsPart != k) {
                before = Known.NOWHERE;
                buildStood = null;
            }
            fitsPart = k;
            fitsChanges = BrickWorld.changes();
            fitsSince = now;
            BUILD_FITS.clear();
        }
        dev.studworks.brick.Assembly whole = a;
        Piece pk = a.parts().get(k);
        waiting = false;
        BrickWorld.Placed at = aimFor(mc, surface(mc), pk.mould(), pk.colour(), p -> {
            Boolean ok = BUILD_FITS.computeIfAbsent(p, x -> whole.new Fit(k, x)).run(mc.level, until);
            waiting |= ok == null;
            return ok != null && ok;
        }, -1, false, a.scale(), true);
        if (at == null) {
            buildRef = null;
            return;
        }
        if (!waiting) {
            build = fits ? Known.FITS : Known.BLOCKED;
            buildRef = at;
            notYetSince = 0;
            return;
        }
        // Not known yet: where it last was, for a moment; then where it is aimed, in its own colours but fainter.
        if (notYetSince == 0) {
            notYetSince = now;
        }
        if (before != Known.NOWHERE && before != Known.NOT_YET && buildRef != null && now - notYetSince < 120_000_000L) {
            build = before;
        } else {
            build = Known.NOT_YET;
            buildRef = at;
        }
    }

    /** The lifted build's ghost where it would go (null while it is still being drawn up). */
    private static GhostMesh.@Nullable Stood buildGhost() {
        if (buildRef == null || buildOf == null || buildMesh == null) {
            return null;
        }
        if (buildStood == null || !buildRef.equals(buildStoodAt)) {
            GhostMesh m = buildMesh.getNow(null);
            if (m == null) {
                return null;
            }
            dev.studworks.brick.Assembly.Frame f = buildOf.frame(Math.floorMod(buildPart, buildOf.parts().size()), buildRef);
            buildStood = new GhostMesh.Stood(m, f.turn(), new org.joml.Vector3d(f.origin()).div(Mould.STUD * (double) buildOf.scale()));
            buildStoodAt = buildRef;
        }
        return buildStood;
    }

    /** The anchor for the held mould (none if it was chosen for another). */
    private static int anchorFor(int mould) {
        return mould == anchorMould ? anchor : -1;
    }

    /** Right-click places the held piece; left-click on a piece takes it. */
    private static void input(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        if (event.isUseItem() && lifter(mc) != null) {
            event.setCanceled(true);
            ItemStack tool = lifter(mc);
            if (dev.studworks.tool.BuildLifter.ref(tool) == null) {
                PieceRay.Hit hit = PieceRay.look(mc.player);
                event.setSwingHand(hit != null);
                if (hit != null) {
                    ClientPacketDistributor.sendToServer(new SWNetwork.Lift(hit.owner(), hit.index(), hit.piece()));
                    lift = null;
                }
            } else if (mc.hasShiftDown() && (dev.studworks.tool.BuildLifter.isCopier(tool)
                    || PieceRay.look(mc.player) == null && !(mc.hitResult instanceof BlockHitResult b && b.getType() == HitResult.Type.BLOCK))) {
                event.setSwingHand(true);
                ClientPacketDistributor.sendToServer(new SWNetwork.Unload());
            } else {
                aimLifter(mc, tool, Long.MAX_VALUE);
                if (build == Known.FITS && buildRef != null) {
                    event.setSwingHand(true);
                    ClientPacketDistributor.sendToServer(new SWNetwork.SetDown(Math.floorMod(buildPart, dev.studworks.tool.BuildLifter.ref(tool).count()),
                            buildRef.cell(), buildRef.piece()));
                } else {
                    event.setSwingHand(false);
                }
            }
            return;
        }
        if (event.isUseItem() && pieceHand(mc) == null && mc.player.getMainHandItem().isEmpty()) {
            // An empty hand turns a piece on its joint (a hinge, a turntable, a bar, a pin): 15 degrees, Shift the other way.
            PieceRay.Hit hit = PieceRay.look(mc.player);
            if (hit != null) {
                event.setCanceled(true);
                event.setSwingHand(true);
                ClientPacketDistributor.sendToServer(new SWNetwork.Turn(hit.owner(), hit.index(), hit.piece(), mc.hasShiftDown() ? -1 : 1));
            }
            return;
        }
        if (event.isUseItem()) {
            InteractionHand hand = pieceHand(mc);
            if (hand == null) {
                return;
            }
            event.setCanceled(true);
            BrickWorld.Placed at = aim(mc, mc.player.getItemInHand(hand));
            if (at != null && fits) {
                event.setSwingHand(true);
                ClientPacketDistributor.sendToServer(new SWNetwork.Place(at.cell(), at.piece(), hand == InteractionHand.OFF_HAND));
            } else {
                event.setSwingHand(false);
            }
        } else if (event.isAttack()) {
            if (takeDelay > 0) {
                // Holding the button: wait as breaking blocks does, then go on (to a piece or a block) at creative's pace.
                event.setCanceled(true);
                event.setSwingHand(false);
                return;
            }
            PieceRay.Hit hit = PieceRay.look(mc.player);
            if (hit != null) {
                event.setCanceled(true);
                event.setSwingHand(true);
                takeDelay = TAKE_PAUSE;
                if (mc.gameMode != null) {
                    ((dev.studworks.mixin.GameModeAccessor) mc.gameMode).studworks$setDestroyDelay(TAKE_PAUSE);
                }
                ClientPacketDistributor.sendToServer(new SWNetwork.Take(hit.owner(), hit.index(), hit.piece()));
            } else if (mc.hitResult instanceof BlockHitResult b && b.getType() == HitResult.Type.BLOCK
                    && mc.level.getBlockState(b.getBlockPos()).is(SWRegistry.CELL.get())) {
                event.setCanceled(true);                        // never break a cell as a block
                event.setSwingHand(false);
                // A cell aimed at with no piece found in it: this client's view may be behind; ask for it again.
                if (takeDelay == 0) {
                    takeDelay = TAKE_PAUSE;
                    ClientPacketDistributor.sendToServer(new SWNetwork.Resync(b.getBlockPos()));
                }
            }
        }
    }

    /** The block's face the player looks at within reach, past any brick cells (a miss: none). */
    static BlockHitResult surface(Minecraft mc) {
        Vec3 eye = mc.player.getEyePosition();
        return PieceRay.past(mc.player, eye, eye.add(mc.player.getViewVector(1f).scale(mc.player.blockInteractionRange())), net.minecraft.world.level.ClipContext.Block.OUTLINE);
    }

    /**
     * Where the held piece goes for the player's aim: measured from a cell, snapped to the studs of what is aimed at.
     * Sets {@link #fits}.
     */
    static BrickWorld.@Nullable Placed aim(Minecraft mc, ItemStack held) {
        fits = false;
        pin = null;
        if (!(held.getItem() instanceof PieceItem item) || mc.player == null || mc.level == null
                || mc.player.isSpectator()) {
            return null;
        }
        BlockHitResult hr = surface(mc);
        BrickWorld.Placed snapped = BookClient.snap(mc, held);
        if (snapped != null) {
            fits = BrickWorld.blocked(mc.level, snapped.owned()) == null;
            return snapped;                                     // its place in the book's step
        }
        return aimFor(mc, hr, item.mould(), PieceItem.colour(held), p -> BrickWorld.blocked(mc.level, p.owned()) == null, anchorFor(item.mould()), true, size, false);
    }

    /**
     * Where a piece of mould {@code mouldIndex} goes for the player's aim, the first place {@code ok} takes (a held
     * piece: it fits; a lifted build: all of it fits), with anchor {@code an}; sets {@link #fits}. {@code mark}: show
     * the anchor's joint. {@code scale}: its size on a block; on a piece it takes that piece's, unless {@code keep}
     * (a lifted build keeps its own: it joins pieces of its size and stands on those of any other, as on a block).
     */
    static BrickWorld.@Nullable Placed aimFor(Minecraft mc, BlockHitResult hr, int mouldIndex, int colour, java.util.function.Predicate<BrickWorld.Placed> ok,
                                             int an, boolean mark, int scale, boolean keep) {
        fits = false;
        Mould m = Moulds.get(mouldIndex);
        double rel = Math.toRadians(angle);
        Vec3 eye = mc.player.getEyePosition();
        Vec3 to = eye.add(mc.player.getViewVector(1f).scale(mc.player.blockInteractionRange()));
        PieceRay.Hit ph = PieceRay.along(mc.level, eye, to, mc.player), under = null;
        if (ph != null && ph.piece().scale() != scale) {
            if (keep) {
                under = ph;
                ph = null;
            } else {
                scale = ph.piece().scale();
            }
        }
        if (ph == null && under == null && hr.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        int l = Mould.STUD * scale;
        boolean mini = scale >= 16;
        if (ph != null) {
            // On a piece's studs (top or side) or under it: a stud of one in a hole of the other, the nearest place that fits.
            Vec3 p = ph.point().scale(l);
            List<Connect.Spot> spots = Connect.onto(mc.level, new BrickWorld.Placed(ph.owner(), ph.piece()), ph.normal(), m, rel,
                    new org.joml.Vector3d(p.x, p.y, p.z), an);
            BrickWorld.Placed first = null;
            int tried = 0;
            for (Connect.Spot spot : spots) {
                BrickWorld.Placed placed = at(mouldIndex, colour, spot.x(), spot.y(), spot.z(), spot.turn(), scale);
                if (first == null) {
                    first = placed;
                    pin = mark && an >= 0 ? spot.pin() : null;
                }
                if (ok.test(placed)) {
                    fits = true;
                    pin = mark && an >= 0 ? spot.pin() : null;
                    return placed;
                }
                if (++tried >= 16) {
                    break;
                }
            }
            if (first != null) {
                return first;                                   // (shown red: nowhere near fits)
            }
        }
        if (ph != null && !ph.piece().square()) {
            return null;                                        // (the sides of a turned piece: side studs come later)
        }
        if (ph != null && m.holePoints().isEmpty() && m.studPoints().isEmpty()) {
            return null;                                        // (a bar, pin or beam holds on only by its joints, never floats beside a piece)
        }
        if (ph != null && ph.face() == Direction.UP && ph.point().y < ph.box().maxY - 1e-4) {
            return null;                                        // (a slope's face, below its top: nothing sits on it)
        }
        double yaw = Math.toRadians(angle) + (ph != null ? ph.piece().yaw() : 0);
        boolean across = Math.floorMod(Math.round(Math.toDegrees(yaw) / 90.0), 2) == 1;
        double hx = (across ? m.depth() : m.width()) * Mould.STUD / 2.0, hz = (across ? m.width() : m.depth()) * Mould.STUD / 2.0;
        double h = m.height();
        double x, y, z;
        boolean side;
        if (ph != null) {
            if (!Connect.quarter(Math.toRadians(angle))) {
                return null;                                    // (against a side only square: an angled piece needs one stud)
            }
            side = ph.face().getAxis().isHorizontal();
            AABB t = ph.box();
            Vec3 p = ph.point().scale(l);
            double tx0 = t.minX * l, ty0 = t.minY * l, tz0 = t.minZ * l, tx1 = t.maxX * l, ty1 = t.maxY * l, tz1 = t.maxZ * l;
            // The new piece's studs fall on the target's: its middle lies on the target's lattice, shifted by its own half size.
            x = snap(p.x, tx0 + hx);
            z = snap(p.z, tz0 + hz);
            y = ty1;
            switch (ph.face()) {
                case UP -> y = ty1;
                case DOWN -> y = ty0 - h;
                case EAST -> { x = tx1 + hx; y = snapY(p.y, ty0, h, mini); }
                case WEST -> { x = tx0 - hx; y = snapY(p.y, ty0, h, mini); }
                case SOUTH -> { z = tz1 + hz; y = snapY(p.y, ty0, h, mini); }
                case NORTH -> { z = tz0 - hz; y = snapY(p.y, ty0, h, mini); }
            }
        } else {
            Vec3 p = (under != null ? under.point() : hr.getLocation()).scale(l);
            double bottom = under != null ? under.box().minY * l : hr.getBlockPos().getY() * (double) l;
            Direction face = under != null ? under.face() : hr.getDirection();
            side = face.getAxis().isHorizontal();
            if (side && !Connect.quarter(yaw)) {
                return null;
            }
            // On a block the studs line up with the block's edges (turned to an angle, it just stands there, as on a table).
            x = snap(p.x, hx);
            z = snap(p.z, hz);
            y = p.y;
            switch (face) {
                case UP -> y = p.y;
                case DOWN -> y = p.y - h;
                case EAST -> { x = p.x + hx; y = snapY(p.y, bottom, h, mini); }
                case WEST -> { x = p.x - hx; y = snapY(p.y, bottom, h, mini); }
                case SOUTH -> { z = p.z + hz; y = snapY(p.y, bottom, h, mini); }
                case NORTH -> { z = p.z - hz; y = snapY(p.y, bottom, h, mini); }
            }
        }
        BrickWorld.Placed placed = at(mouldIndex, colour, x, y, z, yaw, scale);
        fits = ok.test(placed);
        if (!fits && under != null && under.face() == Direction.UP) {
            // On pieces of another size: on top of their studs.
            double top = Math.max(under.point().y, under.box().maxY + Mould.STUD_HEIGHT / (double) under.piece().lduPerBlock());
            BrickWorld.Placed onStuds = at(mouldIndex, colour, x, top * l, z, yaw, scale);
            if (ok.test(onStuds)) {
                placed = onStuds;
                fits = true;
            }
        }
        if (!fits && mini && !side) {
            // A miniature's stud is a few pixels: a place taken gives way to the free one next to it nearest the aim.
            Vec3 p = (ph != null ? ph.point() : under != null ? under.point() : hr.getLocation()).scale(l);
            double best = Double.MAX_VALUE;
            BrickWorld.Placed near = placed;
            for (int i = -1; i <= 1; i++) {
                for (int j = -1; j <= 1; j++) {
                    double nx = x + i * Mould.STUD, nz = z + j * Mould.STUD, d = (nx - p.x) * (nx - p.x) + (nz - p.z) * (nz - p.z);
                    BrickWorld.Placed tryAt = at(mouldIndex, colour, nx, near.cell().getY() * (double) l + near.piece().y(), nz, yaw, scale);
                    if (d < best && ok.test(tryAt)) {
                        best = d;
                        placed = tryAt;
                        fits = true;
                    }
                }
            }
        }
        if (!fits && side) {
            // Against a side, the nearest plate height that fits (aiming low on a bottom brick would sink it into the ground).
            for (int k = 1; k <= 6 && !fits; k++) {
                for (int sign : new int[] {1, -1}) {
                    BrickWorld.Placed tryAt = at(mouldIndex, colour, x, y + sign * k * Mould.PLATE, z, yaw, scale);
                    if (ok.test(tryAt)) {
                        placed = tryAt;
                        fits = true;
                        break;
                    }
                }
            }
        }
        return placed;
    }

    /** The held piece with its underside's middle at (x, y, z) LDU from the world's origin, turned {@code yaw} radians. */
    private static BrickWorld.Placed at(int mould, int colour, double x, double y, double z, double yaw, int scale) {
        int l = Mould.STUD * scale;
        BlockPos cell = BlockPos.containing(x / l, y / l, z / l);
        return new BrickWorld.Placed(cell, Piece.ofYaw(mould, colour, (float) (x - cell.getX() * (double) l), (float) (y - cell.getY() * (double) l),
                (float) (z - cell.getZ() * (double) l), yaw, scale));
    }

    /** The held piece with its underside's middle at (x, y, z) LDU from the world's origin, turned {@code q}. */
    private static BrickWorld.Placed at(int mould, int colour, double x, double y, double z, org.joml.Quaternionf q, int scale) {
        int l = Mould.STUD * scale;
        BlockPos cell = BlockPos.containing(x / l, y / l, z / l);
        return new BrickWorld.Placed(cell, new Piece(mould, colour, (float) (x - cell.getX() * (double) l), (float) (y - cell.getY() * (double) l),
                (float) (z - cell.getZ() * (double) l), q.x, q.y, q.z, q.w, scale));
    }

    /** Dev check (devworld.Lab): sets the held piece's anchor (-1 for none). */
    public static void setAnchor(int mould, int index) {
        anchorMould = mould;
        anchor = index;
    }

    /** Dev check (devworld.Lab): sets the held piece's turn, in degrees. */
    public static void setAngle(int degrees) {
        angle = Math.floorMod(degrees, 360);
    }

    /** Dev check (devworld.Lab): places the held piece where the aim puts it now, as a right-click does; returns it. */
    public static BrickWorld.@Nullable Placed placeNow(Minecraft mc) {
        InteractionHand hand = pieceHand(mc);
        BrickWorld.Placed at = hand == null ? null : aim(mc, mc.player.getItemInHand(hand));
        if (at != null && fits) {
            ClientPacketDistributor.sendToServer(new SWNetwork.Place(at.cell(), at.piece(), hand == InteractionHand.OFF_HAND));
            return at;
        }
        return null;
    }

    /** Dev check (devworld.Lab): sets the lifted build down where the aim puts it now, as a right-click does; returns its joining piece. */
    public static BrickWorld.@Nullable Placed setDownNow(Minecraft mc) {
        ItemStack tool = lifter(mc);
        if (tool == null) {
            return null;
        }
        aimLifter(mc, tool, Long.MAX_VALUE);
        if (build != Known.FITS || buildRef == null) {
            return null;
        }
        ClientPacketDistributor.sendToServer(new SWNetwork.SetDown(Math.floorMod(buildPart, dev.studworks.tool.BuildLifter.ref(tool).count()), buildRef.cell(), buildRef.piece()));
        return buildRef;
    }

    /** Dev check (devworld.Lab): the lifted build's ghost and fit as they are: faces drawn, and what is known. */
    public static String keptFaces() {
        return KeptFaces.state();
    }

    public static String buildState() {
        GhostMesh m = buildMesh == null ? null : buildMesh.getNow(null);
        return build + " " + (m == null ? -1 : m.faces()) + (m != null && m.cut ? " cut" : "");
    }

    /** Dev check (devworld.Lab): one frame's work on the book's ghost and callout, in nanoseconds. */
    public static long bookTime(Minecraft mc) {
        long t = System.nanoTime();
        book = BookClient.ghost(mc);
        return System.nanoTime() - t;
    }

    public static String bookState() {
        return book == null || book.faces() == null ? "0 faces" : book.faces().faces() + " faces" + (book.faces().cut ? " cut" : "");
    }

    /** Dev check (devworld.Lab): one frame's work on the held thing, in nanoseconds; {@code all}: as a click does, to the end. */
    public static long aimTime(Minecraft mc, boolean all) {
        ItemStack tool = lifter(mc);
        long t = System.nanoTime();
        if (tool != null) {
            aimLifter(mc, tool, all ? Long.MAX_VALUE : t + SLICE);
        }
        return System.nanoTime() - t;
    }

    /** Dev check (devworld.Lab): where a piece would go from here at a size, and if it fits; {@code old}: aimed by the game's own ray. */
    public static BrickWorld.@Nullable Placed wouldGo(Minecraft mc, int mould, int scale, boolean old) {
        BlockHitResult hr = old && mc.player.pick(mc.player.blockInteractionRange(), 1f, false) instanceof BlockHitResult b ? b : surface(mc);
        BrickWorld.Placed at = aimFor(mc, hr, mould, 0, p -> BrickWorld.blocked(mc.level, p.owned()) == null, -1, false, scale, false);
        return fits ? at : null;
    }

    /** Dev check (devworld.Lab): whether the held piece fits where the aim puts it now. */
    public static boolean fitsNow(Minecraft mc) {
        InteractionHand hand = pieceHand(mc);
        return hand != null && aim(mc, mc.player.getItemInHand(hand)) != null && fits;
    }

    /** The nearest of {@code base + 20k} (a stud lattice) to {@code v}. */
    private static double snap(double v, double base) {
        return base + Math.round((v - base) / Mould.STUD) * (double) Mould.STUD;
    }

    /**
     * A height on the plate grid from {@code base}, the piece's middle nearest the aim. On a miniature the layer aimed at
     * instead, counted in the piece's own heights: a third of its side is too few pixels to choose by.
     */
    private static double snapY(double aimY, double base, double h, boolean mini) {
        if (mini) {
            return base + Math.floor((aimY - base) / h + 1e-4) * h;
        }
        return base + Math.round((aimY - base - h / 2) / Mould.PLATE) * (double) Mould.PLATE;
    }

    // --- the ghost ------------------------------------------------------------------------------------------------

    private static void draw(RenderLevelStageEvent.AfterLevel event) {
        Minecraft mc = Minecraft.getInstance();
        InteractionHand hand = pieceHand(mc);
        aimed = hand == null ? null : aim(mc, mc.player.getItemInHand(hand));
        ItemStack tool = hand == null ? lifter(mc) : null;
        if (tool != null) {
            aimLifter(mc, tool, System.nanoTime() + SLICE);
        } else {
            build = Known.NOWHERE;
            liftPreview = List.of();
        }
        looked = hand == null && tool == null && mc.player != null ? PieceRay.look(mc.player) : null;
        book = BookClient.ghost(mc);
        if (aimed == null && looked == null && book == null && build == Known.NOWHERE && liftPreview.isEmpty()) {
            return;
        }
        cam = event.getLevelRenderState().cameraRenderState.pos;
        if (aimed != null || book != null || build != Known.NOWHERE) {
            STORAGE.order(0).afterTerrain.submit(new CustomFeatureRenderer.Submit(IDENTITY.last(), RenderTypes.debugQuads(), GHOST));
        }
        STORAGE.order(0).afterTerrain.submit(new CustomFeatureRenderer.Submit(IDENTITY.last(), RenderTypes.linesTranslucent(), OUTLINE));
        if (dispatcher == null) {
            dispatcher = new FeatureRenderDispatcher(mc.gameRenderer.renderBuffers(), mc.getModelManager(), mc.getAtlasManager(), mc.font,
                    mc.gameRenderer.gameRenderState());
        }
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.mul(event.getModelViewMatrix());
        try (FeatureRenderDispatcher.PreparedFrame frame = dispatcher.prepareFrame(STORAGE)) {
            if (!frame.isEmpty()) {
                RenderTarget main = mc.gameRenderer.mainRenderTarget();
                try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Studworks ghost",
                        main.getColorTextureView(), Optional.empty(), main.getDepthTextureView(), OptionalDouble.empty())) {
                    RenderSystem.bindDefaultUniforms(pass);
                    FeatureRenderDispatcher.renderAllFeatures(pass, frame);
                }
            }
        } finally {
            modelView.popMatrix();
        }
    }

    /** The held piece where it would go, in its colour (red if it doesn't fit), see-through. */
    private static void ghost(PoseStack.Pose pose, VertexConsumer buffer) {
        if (book != null && book.faces() != null) {
            book.faces().draw(buffer, cam, book.alpha(), -1);
        }
        if (build != Known.NOWHERE) {
            GhostMesh.Stood g = buildGhost();
            if (g != null) {
                g.draw(buffer, cam, build == Known.NOT_YET ? 0x58 : 0x90, build == Known.BLOCKED ? 0xE02020 : -1);
            }
        }
        BrickWorld.Placed at = aimed;
        if (at != null) {
            piece(pose, buffer, at, (0x90 << 24) | (fits ? Palette.get(at.piece().colour()).rgb() : 0xE02020));
        }
    }

    private static void piece(PoseStack.Pose pose, VertexConsumer buffer, BrickWorld.Placed at, int argb) {
        float ox = (float) (at.cell().getX() - cam.x), oy = (float) (at.cell().getY() - cam.y), oz = (float) (at.cell().getZ() - cam.z);
        List<AABB> none = new ArrayList<>();
        PieceMesher.piece(at.piece(), none, GhostMesh.inset(at.piece()), (a, b, c, d, n, facing, colour) -> {
            float shade = switch (facing) {
                case UP -> 1f;
                case DOWN -> 0.5f;
                case NORTH, SOUTH -> 0.8f;
                default -> 0.65f;
            };
            int col = (argb & 0xFF000000) | (int) (((argb >> 16) & 0xFF) * shade) << 16 | (int) (((argb >> 8) & 0xFF) * shade) << 8 | (int) ((argb & 0xFF) * shade);
            vertex(buffer, pose, a, ox, oy, oz, col);
            vertex(buffer, pose, b, ox, oy, oz, col);
            vertex(buffer, pose, c, ox, oy, oz, col);
            vertex(buffer, pose, d, ox, oy, oz, col);
        });
    }

    private static void vertex(VertexConsumer b, PoseStack.Pose pose, Vector3f p, float ox, float oy, float oz, int colour) {
        b.addVertex(pose, p.x + ox, p.y + oy, p.z + oz).setColor(colour);
    }

    /** A thin outline round the piece that would be taken, or round the ghost. */
    private static void outline(PoseStack.Pose pose, VertexConsumer buffer) {
        if (book != null) {
            for (int i = 0; i < Math.min(FRAMES, book.outlined().size()); i++) {
                BrickWorld.Placed p = book.outlined().get(i);
                frame(pose, buffer, p.cell(), p.piece(), 0xE0FF2020);
            }
            if (book.faces() != null && book.faces().cut) {
                box(pose, buffer, book.faces().box, 0x90FFFFFF);
            }
        }
        if (aimed != null) {
            frame(pose, buffer, aimed.cell(), aimed.piece(), fits ? 0xC0FFFFFF : 0xE0FF3030);
            org.joml.Vector3d joint = pin;
            if (joint != null) {
                // The anchor: a yellow star on the ghost's top, over the hole that joins.
                org.joml.Vector3f up = aimed.piece().rotation().transform(new org.joml.Vector3f(0, 1, 0));
                double lift = aimed.piece().shape().height() + Mould.STUD_HEIGHT + 2;
                org.joml.Vector3d at = new org.joml.Vector3d(joint).add(up.x * lift, up.y * lift, up.z * lift);
                double l = aimed.piece().lduPerBlock(), r = 7;
                for (int a = 0; a < 3; a++) {
                    double dx = a == 0 ? r : 0, dy = a == 1 ? r : 0, dz = a == 2 ? r : 0;
                    line(buffer, pose, (float) ((at.x - dx) / l - cam.x), (float) ((at.y - dy) / l - cam.y), (float) ((at.z - dz) / l - cam.z),
                            (float) ((at.x + dx) / l - cam.x), (float) ((at.y + dy) / l - cam.y), (float) ((at.z + dz) / l - cam.z), 0xF0FFD020);
                }
            }
        } else if (looked != null) {
            frame(pose, buffer, looked.owner(), looked.piece(), 0x90000000);
        }
        // The Build Lifter: what it would lift (white frames), or the joining piece of the build set down.
        for (int i = 0; i < Math.min(FRAMES, liftPreview.size()); i++) {
            BrickWorld.Placed p = liftPreview.get(i);
            frame(pose, buffer, p.cell(), p.piece(), 0xB0FFFFFF);
        }
        if (liftPreview.size() > FRAMES) {
            AABB all = null;
            for (BrickWorld.Placed p : liftPreview) {
                all = all == null ? p.box() : all.minmax(p.box());
            }
            box(pose, buffer, all, 0xB0FFFFFF);                 // (a big build: its box, past the first pieces' frames)
        }
        if (build != Known.NOWHERE && buildRef != null) {
            int white = build == Known.BLOCKED ? 0xC0FF3030 : 0x90FFFFFF;
            frame(pose, buffer, buildRef.cell(), buildRef.piece(), build == Known.BLOCKED ? 0xE0FF3030 : 0xF0FFD020);
            GhostMesh.Stood g = buildGhost();
            if (g != null && buildOf != null && buildOf.parts().size() > FRAMES) {
                box(pose, buffer, g.box, white);                // (a big build: around all of it)
            }
        }
    }

    /** The edges of a box in the world (blocks). */
    private static void box(PoseStack.Pose pose, VertexConsumer buffer, AABB b, int colour) {
        float x0 = (float) (b.minX - cam.x), y0 = (float) (b.minY - cam.y), z0 = (float) (b.minZ - cam.z);
        float x1 = (float) (b.maxX - cam.x), y1 = (float) (b.maxY - cam.y), z1 = (float) (b.maxZ - cam.z);
        float[][] c = {{x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}, {x0, y0, z1}, {x0, y1, z0}, {x1, y1, z0}, {x1, y1, z1}, {x0, y1, z1}};
        int[][] e = {{0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {6, 7}, {7, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
        for (int[] k : e) {
            line(buffer, pose, c[k[0]][0], c[k[0]][1], c[k[0]][2], c[k[1]][0], c[k[1]][1], c[k[1]][2], colour);
        }
    }

    /** The edges of a piece's box (studs included), turned as the piece is, a hair outside it. */
    private static void frame(PoseStack.Pose pose, VertexConsumer buffer, BlockPos cell, Piece piece, int colour) {
        float[] bd = piece.shape().bounds();
        float e = 0.15f;
        float s = 1f / piece.lduPerBlock();
        float[][] c = new float[8][];
        org.joml.Vector3f v = new org.joml.Vector3f();
        for (int k = 0; k < 8; k++) {
            piece.toCell((k & 1) == 0 ? bd[0] - e : bd[3] + e, (k & 2) == 0 ? bd[1] - e : bd[4] + e, (k & 4) == 0 ? bd[2] - e : bd[5] + e, v).mul(s);
            c[k] = new float[] {(float) (v.x + cell.getX() - cam.x), (float) (v.y + cell.getY() - cam.y), (float) (v.z + cell.getZ() - cam.z)};
        }
        int[][] edges = {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {0, 2}, {1, 3}, {4, 6}, {5, 7}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
        for (int[] ed : edges) {
            float[] a = c[ed[0]], b = c[ed[1]];
            line(buffer, pose, a[0], a[1], a[2], b[0], b[1], b[2], colour);
        }
    }

    private static void line(VertexConsumer b, PoseStack.Pose p, float x0, float y0, float z0, float x1, float y1, float z1, int c) {
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        dx /= len;
        dy /= len;
        dz /= len;
        b.addVertex(p, x0, y0, z0).setColor(c).setNormal(p, dx, dy, dz).setLineWidth(2f);
        b.addVertex(p, x1, y1, z1).setColor(c).setNormal(p, dx, dy, dz).setLineWidth(2f);
    }
}
