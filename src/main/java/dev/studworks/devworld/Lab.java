package dev.studworks.devworld;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import dev.studworks.Studworks;
import org.joml.Vector3d;

import dev.studworks.brick.BrickCellBlockEntity;
import dev.studworks.brick.BrickWorld;
import dev.studworks.brick.Connect;
import dev.studworks.brick.Moulds;
import dev.studworks.brick.Palette;
import dev.studworks.brick.Piece;
import dev.studworks.brick.PieceRay;
import dev.studworks.brick.PieceItem;
import dev.studworks.client.Placing;
import dev.studworks.network.BookNetwork;
import dev.studworks.legacy.net.PacketDistributor;
import dev.studworks.registry.SWRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.FileUtil;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;

import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.flat.FlatLayerInfo;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.event.TickEvent;

/**
 * Development aid, left out of the released jar (build.gradle): the world the user tests in. With
 * {@code -Dstudworks.lab=true} (the {@code lab} Gradle run) the client makes a flat creative world, "Brick Lab"
 * (run/saves/brick_lab): every mould in a row, a brick wall built the real way (each course on the joints of the one
 * below), a little house on a 16x16 plate, a turned piece, signs saying what to try, and a field of 5,000 pieces for
 * the frame rate. It checks placing, fitting, taking and the shapes, photographs the views (run/screenshots/lab_*.png)
 * and quits, the world saved to copy into the test instance's saves.
 */
@EventBusSubscriber(value = Dist.CLIENT, modid = Studworks.MODID)
public final class Lab {
    private static final boolean ENABLED = Boolean.getBoolean("studworks.lab");
    private static final int SETTLE = 200, EACH = 60, QUICK = 16;
    private static int viewIndex = -1, viewLeft;
    /** Set when the server has built the world and run its checks. */
    private static volatile boolean serverBuilt;

    /** Whether a view is photographed this run (-PlabViews: all of them, or those named). */
    private static boolean photo(View v) {
        String want = System.getProperty("studworks.labViews", "all");
        return want.equals("all") || Set.of(want.split(",")).contains(v.name());
    }
    private static final int L = 80;                            // LDU in a block at the default scale

    private record View(String name, Vec3 eye, float yaw, float pitch, Consumer<Minecraft> setup) {}

    private static boolean worldMade, built;
    private static int waited, shot, ground;
    private static List<View> views = List.of();
    /** The views that only take a picture (a hotbar of icons, or a look): no check needs them. */
    private static final Set<String> PICTURES = Set.of("big_base", "mini_lift", "mini_on", "mini_side", "sizes1", "sizes2", "sizes3", "sizes4", "sizes5", "ends1", "ends2", "ends3", "ends4", "shut1", "shut2", "shut3", "shut4", "joined1", "joined2", "joined3", "joined4", "waved1", "waved2", "wavec1", "wavec2", "wavec3", "wavec4", "wavec5", "wavec6", "wavec7", "wavec8", "wavec9", "wavec10", "wavec11", "wavec12", "wavec13", "wavec14", "wavec15", "wavec16", "wavec17", "wavec18", "wavec19", "wavec20", "wavec21", "wavec22", "wavec23", "wavec24", "wavec25", "wavec26", "wavec27", "wavec28", "wavec29", "wavec30", "wavec31", "wavec32", "wavec33", "wavec34", "wavec35", "wavec36", "wavec37", "wavec38", "wavec39", "wavec40", "inv_search", "inv_tab", "waveb1", "waveb2", "waveb3", "waveb4", "waveb5", "waveb6", "waveb7", "waveb8", "waveb9", "waveb10", "waveb11", "waveb12", "waveb13", "waveb14", "waveb15", "waveb16", "waveb17", "waveb18", "waveb19", "waveb20", "waveb21", "waveb22", "waveb23", "waveb24", "waveb25", "waveb26", "waveb27", "waveb28", "waveb29", "waveb30", "waveb31", "waveb32", "waveb33", "waveb34", "waveb35", "waveb36", "waveb37", "waveb38", "waveb39", "waveb40", "waveb41", "waveb42", "wave1", "wave2", "wave3", "wave4", "wave5", "wave6", "wave7", "wave8", "wave9", "wave10", "wave11", "wave12", "wave13", "wave14", "wave15", "wave16", "wave17", "wave18", "wave19", "wave20", "wave21", "wave22", "wall_close", "offgrid_close", "sideways", "slopes", "curves", "cutouts", "technic", "technic_close", "bars", "bars_close", "hollow", "hinges", "batch3", "batch3b", "deco", "deco2", "trans", "trans_wide", "batch5", "batch5b", "batch5c", "curves_far", "curves_end", "rounds", "cones", "newest", "newest_far", "brackets", "headlight", "sidestuds", "undersides", "under_plate", "under_round", "under_brick", "under_top", "under_icons");
    private static final List<String> checks = new ArrayList<>();
    private static final List<String> fps = new ArrayList<>();
    private static int pieceCount;
    /** The piece the "placed" view put down by aiming, as a right-click does. */
    private static BrickWorld.Placed handPlaced;
    /** The 1x4 plate the "offgrid_hand" view put on a round plate by aiming, turned 30 degrees with Shift+R. */
    private static BrickWorld.Placed handAngled;
    /** Whether the "anchor_aim" view's ghost fit (a 1x4 plate by its first hole on a round plate). */
    private static boolean anchorFits;
    /** The take-a-copied-piece test: what the client aimed at and what the server made of it. */
    private static String takeCopy = "not run";
    private static dev.studworks.brick.@org.jspecify.annotations.Nullable Piece takeCopyPiece;
    private static BlockPos takeCopyOwner;
    private static boolean sideFits;
    /** The Instruction Book's walk-through: the test set as read, the base, the piece snapped into step 1. */
    private static dev.studworks.instructions.Instructions parsed;
    private static String parseError = "";
    private static BlockPos bookBase;
    private static BrickWorld.Placed snappedPlate;
    private static final int BOOK_SLOT = 1;
    private static boolean unfinishedBeforeFill;
    /** Placing the book by a real right-click with a piece in the off hand: what happened ("not run" until it does). */
    private static String offhandResult = "not run";
    /** The Brick Press and Brick Bin corner (x -18..-14, z 4..8), and what their checks found. */
    private static BlockPos pressPos, binPos;
    private static String binResult = "not run";

    private Lab() {}

    @SubscribeEvent
    public static void tick(net.minecraftforge.event.TickEvent.ClientTickEvent event) { if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) return;
        if (!ENABLED) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        mc.options.pauseOnLostFocus = false;
        if (mc.screen instanceof net.minecraft.client.gui.screens.PauseScreen) {
            mc.setScreen(null);
        }
        if (mc.options.tutorialStep != net.minecraft.client.tutorial.TutorialSteps.NONE) {
            mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
        }
        if (mc.level == null && !worldMade && mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen) {
            worldMade = true;
            try {
                var settings = new LevelSettings("Brick Lab", GameType.CREATIVE, false, net.minecraft.world.Difficulty.NORMAL, true,
                        new net.minecraft.world.level.GameRules(), WorldDataConfiguration.DEFAULT);
                mc.createWorldOpenFlows().createFreshLevel(fresh(mc, "brick_lab"), settings, new WorldOptions(0L, false, false), Lab::flat);
            } catch (IOException e) {
                Studworks.LOGGER.error("Lab: could not make a world", e);
            }
            return;
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (mc.level == null || mc.player == null || server == null) {
            return;
        }
        mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
        mc.options.framerateLimit().set(260);                   // unlimited, for the frame-rate readings
        mc.options.enableVsync().set(false);
        mc.options.prioritizeChunkUpdates().set(net.minecraft.client.PrioritizeChunkUpdates.PLAYER_AFFECTED);   // (as the Fancy preset: most players')
        BreakLag.tick(mc);
        if (!built) {
            built = true;
            server.execute(() -> build(server.overworld()));
            return;
        }
        if (!serverBuilt || ++waited < SETTLE) {
            return;                                             // (the build and its sweeps first: with many pieces they outlast the wait)
        }
        // One view at a time: a picture's view waits for the world to draw (3 s); a view only a check needs, a moment.
        if (viewLeft > 0) {
            viewLeft--;
            if (viewLeft == 5 && viewIndex < views.size() && photo(views.get(viewIndex))) {
                fps.add(views.get(viewIndex).name() + " " + mc.getFps() + " fps");
            }
            return;
        }
        if (viewIndex >= 0 && viewIndex < views.size() && photo(views.get(viewIndex))) {
            View v = views.get(viewIndex);
            Screenshot.grab(mc.gameDirectory, "lab_" + v.name() + ".png", mc.getMainRenderTarget(),
                    msg -> Studworks.LOGGER.info("Lab: {}", msg.getString()));
        }
        viewIndex++;
        if (viewIndex < views.size()) {
            View v = views.get(viewIndex);
            server.execute(() -> {
                ServerPlayer p = dev.studworks.legacy.J21.first(server.getPlayerList().getPlayers());
                p.teleportTo(server.overworld(), v.eye().x, v.eye().y - 1.62, v.eye().z, v.yaw(), v.pitch());
            });
            v.setup().accept(mc);
            viewLeft = v.name().startsWith("break_") ? 100 : photo(v) ? EACH : QUICK;
            return;
        }
        if (viewIndex == views.size()) {
            server.execute(() -> finish(server.overworld()));
            viewLeft = 2;
            return;
        }
        if (viewIndex > views.size()) {
            Studworks.LOGGER.info("Lab built");
            mc.stop();
        }
    }

    private static void check(boolean ok, String what) {
        checks.add((ok ? "PASS " : "FAIL ") + what);
    }

    private static void finish(ServerLevel level) {
        // Pieces out of the main creative search and out of recipe viewers (2026-12-22): the tab has its own search.
        {
            net.minecraft.world.item.CreativeModeTabs.tryRebuildTabContents(net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS, true, level.registryAccess());
            var tab = dev.studworks.registry.SWRegistry.TAB.get();
            long inTab = tab.getDisplayItems().stream().filter(st -> st.getItem() instanceof dev.studworks.brick.PieceItem).count();
            long inSearch = tab.getSearchTabDisplayItems().stream().filter(st -> st.getItem() instanceof dev.studworks.brick.PieceItem).count();
            long toolsInSearch = tab.getSearchTabDisplayItems().stream().filter(st -> !(st.getItem() instanceof dev.studworks.brick.PieceItem)).count();
            check(tab.hasSearchBar() && inTab > 1000 && inSearch == 0 && toolsInSearch >= 5,
                    "the pieces are in the Studworks tab (" + inTab + ") with its own search bar, none in the main search, the tools still there (" + toolsInSearch + ")");
            var hidden = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, new net.minecraft.resources.ResourceLocation("c", "hidden_from_recipe_viewers"));
            long tagged = dev.studworks.registry.SWRegistry.PIECES.stream().filter(it -> new net.minecraft.world.item.ItemStack(it.get()).is(hidden)).count();
            check(tagged == dev.studworks.registry.SWRegistry.PIECES.size() && !new net.minecraft.world.item.ItemStack(dev.studworks.registry.SWRegistry.INSTRUCTION_BOOK.get()).is(hidden),
                    "every piece is hidden from recipe viewers (c:hidden_from_recipe_viewers: " + tagged + "), the book is not");
        }
        bookChecks(level);
        check(handPlaced != null && BrickWorld.blocked(level, handPlaced.owned()) != null,
                "aiming at the wall with a 2x4 in hand and right-clicking put it there (" + handPlaced + ")");
        check(stands(level, "ground", 8) && stands(level, "on", 8) && Connect.joined(HAND_SIZES.get("ground"), HAND_SIZES.get("on")) && stands(level, "mini", 32),
                "a brick put on the ground takes the size chosen, one put on it takes the brick's size, whatever is chosen (" + HAND_SIZES + ")");
        check(stands(level, "grown", 2), "a lifted build set down at twice its size stands there at that size");
        check(bigOk && !bigResult.isEmpty(), "a set of 3,072 pieces in one step costs little of a frame:" + bigResult);
        check(holdOk, "holding a 3,072-brick build against its copy takes little of a frame: " + holdResult);
        check(BreakLag.RESULTS.size() == 6 && BreakLag.RESULTS.values().stream().allMatch(r -> r[0] >= 0 && r[0] < 25_000 && r[1] >= 8)
                        && BreakLag.RESULTS.values().stream().allMatch(r -> r[2] < 200 + 3 * BreakLag.RESULTS.get("break_empty")[2] / 2),
                "breaking grass beside bricks holds no frame up over 25 ms (Fancy's chunk builder): " + BreakLag.RESULTS.entrySet().stream()
                        .map(e -> e.getKey() + " " + e.getValue()[0] + " us, " + e.getValue()[1] + " broken, " + e.getValue()[2] + " MB").toList());
        check(besideResult.isEmpty(), "a 1x1 goes right beside another on the ground, all round, at every size: " + besideResult);
        check(sideFits, "aiming at a joint in the wall's face shows a ghost that fits, in front of the wall");
        check(anchorFits, "aiming at a round plate with a 1x4 plate anchored by its first hole shows a ghost that fits");
        check(takeCopy.startsWith("taken"), "a piece of a build set down turned (as the Copier does) can be taken: " + takeCopy);
        check(TAKES.getOrDefault("bar", "").startsWith("taken"), "the user's stuck pair can be taken: " + TAKES.get("bar"));
        check(handAngled != null && !handAngled.piece().square() && Math.abs(Math.toDegrees(handAngled.piece().yaw()) - 30) < 0.5
                        && BrickWorld.blocked(level, handAngled.owned()) != null,
                "aiming at a round plate with a 1x4 plate turned 30 degrees put it there at that angle (" + handAngled + ")");
        for (String f : fps) {
            Studworks.LOGGER.info("Lab frame rate: {}", f);
        }
        boolean ok = checks.stream().allMatch(c -> c.startsWith("PASS"));
        for (String c : checks) {
            Studworks.LOGGER.info("Lab check: {}", c);
        }
        Studworks.LOGGER.info("Lab checks: {} of {} passed{}", checks.stream().filter(c -> c.startsWith("PASS")).count(), checks.size(),
                ok ? "" : " (SOME FAILED)");
        // The world is left for the user to try: a fresh Instruction Book, not the one the checks stepped through.
        dev.studworks.legacy.J21.first(level.getServer().getPlayerList().getPlayers()).getInventory().setItem(BOOK_SLOT,
                new net.minecraft.world.item.ItemStack(SWRegistry.INSTRUCTION_BOOK.get()));
    }

    static net.minecraft.world.item.Item dyeItem(String colour) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.get(new net.minecraft.resources.ResourceLocation(colour + "_dye"));
    }

    private static void openMenu(Minecraft mc, BlockPos pos) {
        MinecraftServer server = mc.getSingleplayerServer();
        server.execute(() -> {
            ServerPlayer p = dev.studworks.legacy.J21.first(server.getPlayerList().getPlayers());
            p.closeContainer();
            if (((Object) server.overworld().getBlockEntity(pos)) instanceof net.minecraft.world.MenuProvider menu) {
                net.minecraftforge.network.NetworkHooks.openScreen((net.minecraft.server.level.ServerPlayer) p, menu, pos);
            }
        });
    }

    /** Off the grid (x 18..26, z -9..-5): jumpers, round plates, angled plates, the stud rule and the angle rule. */
    private static void offGrid(ServerLevel level, double gy) {
        double ox = 18 * L, oz = -8 * L;
        sign(level, 17, ground, -9, "Off the grid:", "jumpers and round", "plates; Shift+R", "turns 15 degrees");
        // A jumper on a 2x4 plate, and a 2x2 plate on the jumper's stud: half a stud off the plate's grid.
        put(level, "3020", 1, ox + 40, gy, oz + 20, 0);
        put(level, "3794b", 4, ox + 20, gy + 8, oz + 10, 0);           // its stud at x = ox + 20: between two of the plate's
        BrickWorld.Placed jumper = placedAt(level, ox + 20, gy + 8, oz + 10);
        List<Connect.Spot> spots = jumper == null ? List.of()
                : Connect.onto(level, jumper, Direction.UP, Moulds.get(Moulds.byPart("3022")), 0, new Vector3d(ox + 20, gy + 16, oz + 10));
        Connect.Spot onJumper = null;
        for (Connect.Spot sp : spots) {
            if (putSpot(level, "3022", 14, sp)) {
                onJumper = sp;
                break;
            }
        }
        // (centred on the jumper's stud: its own studs at z = oz + 0 and oz + 20, between the plate's at oz + 10 and oz + 30)
        check(onJumper != null && Math.abs(onJumper.x() - (ox + 20)) < 0.01 && Math.abs(onJumper.z() - (oz + 10)) < 0.01,
                "a 2x2 plate on a jumper's stud sits half a stud off the plate's grid (" + onJumper + ")");
        // The stud rule: a 2x2 plate half a stud over on a 2x4 brick would sit on studs that miss its holes.
        put(level, "3001", 2, ox + 40, gy, oz + 120, 0);
        check(!put(level, "3022", 0, ox + 30, gy + 24, oz + 120, 0), "a 2x2 plate can't sit half a stud over on a plain brick");
        // Turning on one stud: a 1x4 plate at 30 degrees on a round 1x1 plate.
        put(level, "4073", 11, ox + 170, gy, oz + 10, 0);
        BrickWorld.Placed round = placedAt(level, ox + 170, gy, oz + 10);
        Connect.Spot angled = null;
        if (round != null) {
            for (Connect.Spot sp : Connect.onto(level, round, Direction.UP, Moulds.get(Moulds.byPart("3710")), Math.toRadians(30), new Vector3d(ox + 170 + 26, gy + 8, oz + 10 - 15))) {
                if (putSpot(level, "3710", 22, sp)) {
                    angled = sp;
                    break;
                }
            }
        }
        check(angled != null && Math.abs(Math.toDegrees(angled.yaw()) - 30) < 0.01, "a 1x4 plate turns 30 degrees on a round plate's one stud (" + angled + ")");
        // ... but not on a brick, whose other studs would miss its holes.
        BrickWorld.Placed brick = placedAt(level, ox + 40, gy, oz + 120);
        boolean any = false;
        if (brick != null) {
            for (Connect.Spot sp : Connect.onto(level, brick, Direction.UP, Moulds.get(Moulds.byPart("3710")), Math.toRadians(30), new Vector3d(ox + 40, gy + 24, oz + 120))) {
                BrickWorld.Placed at = spotPlaced("3710", 0, sp);
                any |= BrickWorld.blocked(level, at.owned()) == null;
            }
        }
        check(!any, "a 1x4 plate can't sit at 30 degrees on a 2x4 brick");
        // The angle rule: two round plates 60 LDU apart at 37 degrees; a 1x4 plate turned 30 degrees on the first clicks
        // onto the second, at 37.
        double a = Math.toRadians(37), r1x = ox + 330, r1z = oz + 10, r2x = r1x + 60 * Math.cos(a), r2z = r1z - 60 * Math.sin(a);
        put(level, "4073", 4, r1x, gy, r1z, 0);
        put(level, "4073", 4, r2x, gy, r2z, 0);
        BrickWorld.Placed r1 = placedAt(level, r1x, gy, r1z);
        Connect.Spot clicked = null;
        if (r1 != null) {
            List<Connect.Spot> near = Connect.onto(level, r1, Direction.UP, Moulds.get(Moulds.byPart("3710")), Math.toRadians(30),
                    new Vector3d(r1x + 30 * Math.cos(a), gy + 8, r1z - 30 * Math.sin(a)));
            if (!near.isEmpty() && putSpot(level, "3710", 1, dev.studworks.legacy.J21.first(near))) {
                clicked = dev.studworks.legacy.J21.first(near);
            }
        }
        check(clicked != null && Math.abs(Math.toDegrees(clicked.yaw()) - 37) < 0.01,
                "a 1x4 plate turned 30 degrees on one round plate clicks onto a second at 37 degrees (" + clicked + ")");
        // Timings with an angled plate in place (the user saw lag spikes placing them).
        if (clicked != null) {
            BrickWorld.Placed at = spotPlaced("3710", 1, clicked);
            List<BlockPos> cs = BrickWorld.cells(at.box());
            long t0 = System.nanoTime();
            int boxes = 0;
            for (int i = 0; i < 20; i++) {
                for (BlockPos c : cs) {
                    if (((Object) level.getBlockEntity(c)) instanceof BrickCellBlockEntity be) {
                        be.invalidateShape();
                        boxes += be.shape(level).toAabbs().size();
                    }
                }
            }
            long t1 = System.nanoTime();
            for (int i = 0; i < 200; i++) {
                for (Connect.Spot sp : Connect.onto(level, r1, Direction.UP, Moulds.get(Moulds.byPart("3710")), Math.toRadians(30), new Vector3d(r1x + 25, gy + 8, r1z - 15))) {
                    BrickWorld.blocked(level, spotPlaced("3710", 1, sp).owned());
                }
            }
            long t2 = System.nanoTime();
            var box = new net.minecraft.world.phys.AABB(r1x / L - 0.3, gy / L, r1z / L - 0.3, r1x / L + 0.3, gy / L + 1.8, r1z / L + 0.3);
            for (int i = 0; i < 1000; i++) {
                level.noCollision(null, box);
            }
            long t3 = System.nanoTime();
            int quads = 0;
            if (((Object) level.getBlockEntity(at.owned().cell())) instanceof BrickCellBlockEntity owner) {
                List<net.minecraft.world.phys.AABB> covers = new java.util.ArrayList<>();
                for (Piece p : owner.pieces()) {
                    covers.addAll(p.bodyBoxes());
                }
                int[] n = {0};
                for (int i = 0; i < 100; i++) {
                    dev.studworks.client.PieceMesher.mesh(owner.pieces(), covers, (a1, b1, c1, d1, nn, f, col) -> n[0]++);
                }
                quads = n[0] / 100;
            }
            long t4 = System.nanoTime();
            Studworks.LOGGER.info("Lab timing: angled cells {} shape {} us each ({} boxes), aim {} us, collision {} us, mesh {} us ({} quads)", cs.size(),
                    (t1 - t0) / 1000 / 20 / Math.max(1, cs.size()), boxes / 20, (t2 - t1) / 1000 / 200, (t3 - t2) / 1000 / 1000,
                    (t4 - t3) / 1000 / 100, quads);
        }
        // Building sideways: a 1x4 brick with four side studs (facing +z), a 1x4 plate on them (lying on its back, its
        // studs facing +z), and 1x2 tiles on the plate's studs.
        put(level, "30414", 1, ox + 60, gy, oz + 210, 0);
        BrickWorld.Placed side = placedAt(level, ox + 60, gy, oz + 210);
        Connect.Spot onSide = null;
        if (side != null) {
            for (Connect.Spot sp : Connect.onto(level, side, Direction.SOUTH, Moulds.get(Moulds.byPart("3710")), 0, new Vector3d(ox + 60, gy + 12, oz + 220))) {
                if (putSpot(level, "3710", 14, sp)) {
                    onSide = sp;
                    break;
                }
            }
        }
        org.joml.Vector3f up = onSide == null ? new org.joml.Vector3f() : onSide.turn().transform(new org.joml.Vector3f(0, 1, 0));
        check(onSide != null && up.z > 0.999f && Math.abs(onSide.z() - (oz + 220)) < 0.01 && Math.abs(onSide.x() - (ox + 60)) < 0.01,
                "a 1x4 plate goes on a brick's four side studs, lying on its back (" + onSide + ")");
        boolean sideways = false;
        if (onSide != null) {
            BrickWorld.Placed plate = placedAt(level, onSide.x(), onSide.y(), onSide.z());
            int tiles = 0;
            for (double tx : new double[] {ox + 40, ox + 80}) {
                for (Connect.Spot sp : Connect.onto(level, plate, Direction.SOUTH, Moulds.get(Moulds.byPart("3069b")), 0, new Vector3d(tx, gy + 12, oz + 228))) {
                    if (putSpot(level, "3069b", 22, sp)) {
                        tiles++;
                        break;
                    }
                }
            }
            sideways = tiles == 2;
        }
        check(sideways, "two 1x2 tiles go on the sideways plate's studs");
        // The stud rule sideways: a 1x4 plate turned 15 degrees can't sit on the four side studs.
        put(level, "30414", 4, ox + 60, gy, oz + 290, 0);
        BrickWorld.Placed side2 = placedAt(level, ox + 60, gy, oz + 290);
        boolean turnedFits = false;
        if (side2 != null) {
            for (Connect.Spot sp : Connect.onto(level, side2, Direction.SOUTH, Moulds.get(Moulds.byPart("3710")), Math.toRadians(15), new Vector3d(ox + 60, gy + 12, oz + 300))) {
                turnedFits |= BrickWorld.blocked(level, spotPlaced("3710", 0, sp).owned()) == null;
            }
        }
        check(!turnedFits, "a 1x4 plate can't sit turned on four side studs");
        // The anchor: with the 1x4 plate's first hole chosen, that hole goes on the stud aimed at (aiming left of the stud,
        // where without an anchor the plate's middle would go).
        put(level, "4073", 13, ox + 250, gy, oz + 130, 0);
        BrickWorld.Placed pinRound = placedAt(level, ox + 250, gy, oz + 130);
        Connect.Spot anchored = null;
        if (pinRound != null) {
            List<Connect.Spot> sps = Connect.onto(level, pinRound, Direction.UP, Moulds.get(Moulds.byPart("3710")), 0, new Vector3d(ox + 245, gy + 8, oz + 130), 0);
            anchored = sps.isEmpty() ? null : dev.studworks.legacy.J21.first(sps);
        }
        check(anchored != null && Math.abs(anchored.x() - (ox + 280)) < 0.01 && Math.abs(anchored.z() - (oz + 130)) < 0.01,
                "with its first hole as the anchor, a 1x4 plate puts that hole on the stud aimed at (" + anchored + ")");
        put(level, "4073", 4, 23 * L + 10, gy, -6 * L + 10, 0);                  // for the "anchor_aim" view
        put(level, "87087", 2, ox + 130, gy, oz + 210, 0);
        put(level, "4070", 0, ox + 160, gy, oz + 210, 0);
        // A headlight brick: its front is set back 4 LDU above a lip, so a round plate on its stud (a light) sits sunk
        // into the front, its underside 4 LDU behind the brick's footprint edge, clear of the lip.
        BrickWorld.Placed headlight = placedAt(level, ox + 160, gy, oz + 210);
        Connect.Spot light = null;
        if (headlight != null) {
            for (Connect.Spot sp : Connect.onto(level, headlight, Direction.SOUTH, Moulds.get(Moulds.byPart("4073")), 0, new Vector3d(ox + 160, gy + 14, oz + 222))) {
                if (putSpot(level, "4073", Palette.byLdraw(46), sp)) {
                    light = sp;
                    break;
                }
            }
        }
        check(light != null && Math.abs(light.z() - (oz + 216)) < 0.01 && Math.abs(light.y() - (gy + 14)) < 0.01 && Math.abs(light.x() - (ox + 160)) < 0.01,
                "a round plate on a headlight brick's stud sits sunk 4 LDU into its front (" + light + ")");
        put(level, "11211", 5, ox + 200, gy, oz + 210, 0);
        // A round 1x1 plate to aim at by hand (the "offgrid_hand" view), and a row of every new piece.
        put(level, "4073", 2, 22 * L + 10, gy, -6 * L + 10, 0);
        double rx = ox + 20;
        for (String part : List.of("3794b", "87580", "4073", "4032", "3062b", "3941", "98138", "14769")) {
            var m = Moulds.get(Moulds.byPart(part));
            put(level, part, (int) (rx / 7) % 40, rx + m.width() * 10.0, gy, oz - 60 + m.depth() * 10.0, 0);
            rx += m.width() * 20.0 + 20;
        }
    }

    /** The pins and axles every hole read from a file is tried with, and the bars every new clip and bar hole is. */
    private static final java.util.Set<String> SHAFT_REFS = java.util.Set.of("2780", "3705", "3673", "32062", "6587"),
            BAR_REFS = java.util.Set.of("30374", "87994", "63965", "37775", "2540", "48336");

    /**
     * Joints read from the files (pins, axles, bars, handles, hinges, balls, wheels, tyres), each into a reference
     * partner: a shaft into a round hole and an axle hole, a bar into a clip, a bar's free end into an open stud, a
     * pivot onto every piece it pairs with. Each hole and clip above took the reference pins, axles and bars, so
     * together every pair is covered.
     */
    private static void readJoints(ServerLevel level, double gy) {
        java.util.Map<String, Integer> jBad = new java.util.TreeMap<>();
        java.util.Map<String, Integer> jSome = new java.util.TreeMap<>();
        int jTried = 0;
        double jy = gy + 60 * L;
        String[] refs = {"3700", "32064", "60897", "3062b"};
        BrickWorld.Placed[] ref = new BrickWorld.Placed[refs.length];
        for (int r = 0; r < refs.length; r++) {
            put(level, refs[r], 0, (90 + 20 * r) * L, jy, -11 * L, 0);
            ref[r] = placedAt(level, (90 + 20 * r) * L, jy, -11 * L, refs[r]);
            check(ref[r] != null, "the reference piece " + refs[r] + " stands");
        }
        for (int mi2 = 0; mi2 < Moulds.ALL.size(); mi2++) {
            dev.studworks.brick.Mould sm = Moulds.get(mi2);
            if (dev.studworks.brick.MouldShapes.byHand(sm.key())) {
                continue;
            }
            List<int[]> ways = sm.shafts().isEmpty() ? List.of() : Connect.shaftWays(sm);
            if (!sm.shafts().isEmpty() && ways.isEmpty()) {
                jBad.put(sm.part() + " has shafts and no way", 1);
            }
            for (int r = 0; r < 2 && !ways.isEmpty(); r++) {
                dev.studworks.brick.Mould.Joint hj = dev.studworks.legacy.J21.first(Moulds.get(ref[r].piece().mould()).pinHoles());
                Direction fc = Direction.getNearest(hj.ax(), hj.ay(), hj.az());
                double reach = hj.len() / 2 + 1;
                Vector3d am = new Vector3d((90 + 20 * r) * L + hj.x() + hj.ax() * reach, jy + hj.y() + hj.ay() * reach, -11 * L + hj.z() + hj.az() * reach);
                java.util.Set<Integer> segs = new java.util.TreeSet<>(), okSegs = new java.util.HashSet<>();
                int ok = 0;
                for (int an = 0; an < ways.size(); an++) {
                    int seg = ways.get(an)[0];
                    if (hj.cross() && !sm.shafts().get(seg).cross()) {
                        continue;
                    }
                    jTried++;
                    segs.add(seg);
                    for (int deg = 0; deg < 360 && !okSegs.contains(seg); deg += 90) {   // (a wing or a blade beside its axle: turned clear)
                        List<Connect.Spot> sps = Connect.onto(level, ref[r], fc, sm, Math.toRadians(deg), am, an);
                        if (!sps.isEmpty() && BrickWorld.blocked(level, spotPlaced(sm.part(), 0, dev.studworks.legacy.J21.first(sps)).owned()) == null) {
                            ok++;
                            okSegs.add(seg);
                        }
                    }
                }
                segs.removeAll(okSegs);
                if (!okSegs.isEmpty() && !segs.isEmpty()) {
                    jSome.put(sm.part() + " segments " + segs + " in " + refs[r], 1);
                }
                if (ok == 0 && !(hj.cross() && sm.shafts().stream().noneMatch(dev.studworks.brick.Mould.Joint::cross))) {
                    jBad.put(sm.part() + " no way into " + refs[r], 1);
                }
            }
            boolean handle = sm.grips().stream().anyMatch(gg -> gg.kind() == dev.studworks.brick.Mould.GripKind.BAR);
            for (int r = 2; r < 4 && handle; r++) {
                if (r == 3 && (!Connect.barPiece(sm) || Connect.realEnds(sm).isEmpty())) {
                    continue;
                }
                double rx = (90 + 20 * r) * L, rz = -11 * L;
                dev.studworks.brick.Mould.GripKind want = r == 2 ? dev.studworks.brick.Mould.GripKind.CLIP : null;
                dev.studworks.brick.Mould.Grip g = Moulds.get(ref[r].piece().mould()).grips().stream().filter(gg -> want == null
                        ? gg.kind() == dev.studworks.brick.Mould.GripKind.HOLE || gg.kind() == dev.studworks.brick.Mould.GripKind.THROUGH : gg.kind() == want).findFirst().orElseThrow();
                Vector3d am = new Vector3d(rx + g.x() + (r == 2 ? 0 : g.ax() * 2), jy + g.y() + (r == 2 ? 0 : g.ay() * 2), rz + g.z() + (r == 2 ? 0 : g.az() * 2));
                int ok = 0, all = Connect.anchorCount(sm);
                for (int an = 0; an < all && ok == 0; an++) {
                    for (Direction d : r == 2 ? Direction.values() : new Direction[] {Direction.UP}) {
                        for (int deg = 0; deg < (r == 2 ? 360 : 1) && ok == 0; deg += 45) {
                            jTried++;
                            for (Connect.Spot sp : Connect.onto(level, ref[r], d, sm, Math.toRadians(deg), am, an)) {
                                if (BrickWorld.blocked(level, spotPlaced(sm.part(), 0, sp).owned()) == null) {
                                    ok++;
                                    break;
                                }
                            }
                        }
                    }
                }
                if (ok == 0) {
                    jBad.put(sm.part() + (r == 2 ? " no way into a clip" : " no way into an open stud"), 1);
                }
            }
        }
        // pivots: every piece's onto each kind it pairs with (every partner for tyres and rims, else three of them)
        java.util.Set<String> told = new java.util.TreeSet<>();
        int pAt = 0;
        for (int ti = 0; ti < Moulds.ALL.size(); ti++) {
            dev.studworks.brick.Mould tm = Moulds.get(ti);
            if (tm.pivots().isEmpty()) {
                continue;
            }
            double px = (200 + 12 * (pAt % 10)) * L, pz = (-11 - 12 * (pAt / 10)) * L;
            pAt++;
            put(level, tm.part(), 0, px, jy, pz, 0);
            BrickWorld.Placed tgt = placedAt(level, px, jy, pz, tm.part());
            if (tgt == null) {
                if (tm.shafts().isEmpty()) {
                    jBad.put(tm.part() + " (pivots) not placed", 1);
                }
                continue;
            }
            java.util.Set<String> kinds = new java.util.HashSet<>();
            for (dev.studworks.brick.Mould.Pivot pv : tm.pivots()) {
                boolean twice = !kinds.add(pv.kind() + pv.x() + pv.y() + pv.z());
                int partners = 0;
                for (int mi2 = 0; mi2 < Moulds.ALL.size(); mi2++) {
                    dev.studworks.brick.Mould sm = Moulds.get(mi2);
                    if (twice || partners >= 3 && !pv.kind().contains(":") || sm.pivots().stream().noneMatch(h -> h.kind().equals(pv.mate()) && h.mate().equals(pv.kind()))) {
                        continue;
                    }
                    partners++;
                    String why = "no place";
                    for (int an = 0; an < Connect.anchorCount(sm) && why != null; an++) {
                        for (int deg = 0; deg < 360 && why != null; deg += 45) {
                            jTried++;
                            for (Connect.Spot sp : Connect.onto(level, tgt, Direction.UP, sm, Math.toRadians(deg), new Vector3d(px + pv.x(), jy + pv.y(), pz + pv.z()), an)) {
                                why = BrickWorld.blocked(level, spotPlaced(sm.part(), 0, sp).owned());
                                if (why == null) {
                                    break;
                                }
                            }
                        }
                    }
                    if (why != null) {
                        jBad.put(tm.part() + " " + pv.kind() + " with " + sm.part() + " (" + why + ")", 1);
                    }
                }
                if (partners == 0 && !twice) {
                    told.add(tm.part() + " " + pv.kind());
                }
            }
        }
        Studworks.LOGGER.info("Lab: pivots with no partner in the mod: {}", told);
        Studworks.LOGGER.info("Lab: shaft segments that go in no way: {}", jSome.keySet());
        check(jBad.isEmpty(), "every joint read from a file takes its reference partner (" + jBad.size() + " misses of " + jTried + ")" + jBad.keySet());
    }

    /** Hinges, balls and doors, each turned by hand as far as it goes: one way in the row at z 14, the other at z 17 (x -36..). */
    private static final String[] ENDS = {"30365 30364", "30540 30552", "44568 44570", "44301b 44302a", "60471 44567a", "3937 3938", "14417 14704", "3184 98263",
            "57909 92013", "60596 60616b", "60596 60623", "60596 92589", "4345b 4346", "4532 4533"};

    private static void ends(ServerLevel level, double gy) {
        sign(level, -37, ground, 13, "Hinges, turned", "by hand as far", "as each goes", "both ways");
        StringBuilder bad = new StringBuilder(), log = new StringBuilder();
        for (int i = 0; i < ENDS.length; i++) {
            String[] parts = ENDS[i].split(" ");
            int[] went = new int[2];
            for (int way = 0; way < 2; way++) {
                double x = (-34 + 2.5 * i) * L, z = (14 + 3 * way) * L, y = gy + 80;
                put(level, parts[0], 1, x, y, z, 0);
                BrickWorld.Placed base = placedAt(level, x, y, z, parts[0]);
                if (base == null || !join(level, base, parts[1], 4)) {
                    bad.append(" [").append(ENDS[i]).append(" not joined]");
                    break;
                }
                for (int t = 0; t < 24; t++) {
                    BrickWorld.Placed top = null;
                    for (BlockPos c : BrickWorld.cells(base.box().inflate(1))) {
                        for (BrickWorld.Placed q : BrickWorld.piecesIn(level, c)) {
                            if (q.piece().mould() == Moulds.byPart(parts[1])) {
                                top = q;
                            }
                        }
                    }
                    String why = top == null ? "gone" : dev.studworks.network.SWNetwork.turn(level, top, Math.toRadians(way == 0 ? 15 : -15));
                    if (why != null) {
                        if (!why.equals("blocked")) {
                            bad.append(" [").append(ENDS[i]).append(' ').append(why).append(']');
                        }
                        break;
                    }
                    went[way]++;
                }
            }
            log.append(' ').append(ENDS[i]).append(" +").append(went[0] * 15).append(" -").append(went[1] * 15).append(';');
            int all = went[0] + went[1];
            if (all < 6 || all > 22) {
                bad.append(" [").append(ENDS[i]).append(" +").append(went[0] * 15).append(" -").append(went[1] * 15).append(']');
            }
        }
        Studworks.LOGGER.info("Lab: turned by hand:{}", log);
        check(bad.isEmpty(), "every hinge, ball and door turns by hand a quarter turn or more in all, and stops before going through itself" + bad);
    }

    /** One house at every size (z 24..), sizes that join only their own kind, and a set of 3,000 pieces in one block. */
    private static void sizes(ServerLevel level, double gy) {
        sign(level, -61, ground, 23, "One house at", "all six sizes", "(B changes the", "size you place)");
        for (int k = 0; k < Piece.SCALES.size(); k++) {         // (for the "beside" view: a 1x1 on the block's studs)
            int s = Piece.SCALES.get(k);
            double off = (Math.min(s / 2, 5) + 0.5) / s;
            BrickWorld.place(level, BrickWorld.at(Moulds.byPart("3005"), 1, (-52 + 2.0 * k + off) * 20 * s, ground * 20.0 * s, (-5 + off) * 20 * s, new org.joml.Quaternionf(), s));
        }
        StringBuilder bad = new StringBuilder();
        // every size: a brick on a brick, a pin in a beam's hole, a hinge that turns
        for (int s : Piece.SCALES) {
            int l = 20 * s;
            double x = 60.0 * l, y = (ground + 40) * (double) l, z = 30.0 * l;
            for (String[] pair : new String[][] {{"3001", "3001"}, {"3701", "2780"}, {"30365", "30364"}}) {
                BrickWorld.Placed a = BrickWorld.at(Moulds.byPart(pair[0]), 1, x, y, z, new org.joml.Quaternionf(), s).owned();
                boolean ok = BrickWorld.place(level, a);
                BrickWorld.Placed b = null;
                dev.studworks.brick.Mould m = Moulds.get(Moulds.byPart(pair[1]));
                Vector3d face = pair[1].equals("2780") ? new Vector3d(0, 0, 1) : new Vector3d(0, 1, 0);
                Vector3d aim = pair[1].equals("2780") ? new Vector3d(x, y + 14, z + 10) : new Vector3d(x, y + 24, z);
                for (int deg = 0; deg < 360 && b == null; deg += 90) {
                    for (Connect.Spot sp : Connect.onto(level, a, face, m, Math.toRadians(deg), aim, -1)) {
                        BrickWorld.Placed p = BrickWorld.at(Moulds.byPart(pair[1]), 4, sp.x(), sp.y(), sp.z(), sp.turn(), s).owned();
                        if ((pair[0].equals("30365") ? Connect.turnJoint(level, p) != null : Connect.joined(a, p)) && BrickWorld.place(level, p)) {
                            b = p;
                            break;
                        }
                    }
                }
                if (!ok || b == null) {
                    bad.append(' ').append(pair[1]).append(" on ").append(pair[0]).append(" at ").append(s);
                } else {
                    if (dev.studworks.brick.Assembly.connected(level, a).size() != 2) {
                        bad.append(" not one build at ").append(s);
                    }
                    if (pair[0].equals("30365")) {
                        String t1 = dev.studworks.network.SWNetwork.turn(level, b, Math.toRadians(15)), t2 = t1 == null ? null : dev.studworks.network.SWNetwork.turn(level, b, Math.toRadians(-15));
                        if (t1 != null && t2 != null) {
                            bad.append(" hinge ").append(t1).append(" at ").append(s);
                        }
                    }
                }
                clear(level, a.box().inflate(4));
            }
        }
        check(bad.isEmpty(), "at every size bricks stack, a pin goes in its hole and a hinge turns:" + bad);
        // two sizes: side by side, never joined, never in one another
        {
            int by = ground + 40;
            BrickWorld.Placed big = BrickWorld.at(Moulds.byPart("3001"), 1, 60 * 80, by * 80, 30 * 80, new org.joml.Quaternionf(), 4).owned();
            BrickWorld.place(level, big);
            int small = Moulds.byPart("3003"), l = 160;
            BrickWorld.Placed in = BrickWorld.at(small, 2, 60 * l, by * l + 10, 30 * l, new org.joml.Quaternionf(), 8);
            BrickWorld.Placed onBody = BrickWorld.at(small, 2, 60 * l, by * l + 48, 30 * l, new org.joml.Quaternionf(), 8);
            BrickWorld.Placed onStuds = BrickWorld.at(small, 2, 60 * l, by * l + 56, 30 * l, new org.joml.Quaternionf(), 8);
            BrickWorld.Placed beside = BrickWorld.at(small, 2, 60 * l + 80 + 20, by * l, 30 * l, new org.joml.Quaternionf(), 8);
            String a = BrickWorld.blocked(level, in.owned()), b = BrickWorld.blocked(level, onBody.owned()), c = BrickWorld.blocked(level, onStuds.owned()), d = BrickWorld.blocked(level, beside.owned());
            boolean joins = Connect.joined(big, onStuds) || Connect.joined(big, onBody);
            check(a != null && b != null && c == null && d == null && !joins, "a half-size brick goes beside a normal one or on top of its studs, never into it, and never joins it ("
                    + a + ", " + b + ", " + c + ", " + d + ", " + joins + ")");
            clear(level, big.box().inflate(2));
        }
        // the little house, lifted and set down at each size, and back to how it was
        BrickWorld.Placed plate = placedAt(level, 10 * L + 160, gy, 3 * L + 160, "91405");
        List<BrickWorld.Placed> group = plate == null ? List.of() : dev.studworks.brick.Assembly.connected(level, plate);
        check(group.size() > 40, "the little house is one build (" + group.size() + " pieces)");
        if (group.size() > 40) {
            dev.studworks.brick.Assembly house = dev.studworks.brick.Assembly.of(group);
            int k = 0;
            while (house.parts().get(k).mould() != Moulds.byPart("91405")) {
                k++;
            }
            StringBuilder wrong = new StringBuilder();
            for (int i = 0; i < SIZE_X.length; i++) {
                int s = Piece.SCALES.get(i), l = 20 * s;
                dev.studworks.brick.Assembly at = house.scaled(s);
                double half = 160;
                BrickWorld.Placed ref = BrickWorld.at(Moulds.byPart("91405"), 5, SIZE_X[i] * l + half, ground * (double) l, 25.0 * l + half, new org.joml.Quaternionf(), s);
                if (!BrickWorld.placeAll(level, at.place(k, ref))) {
                    wrong.append(" not set down at ").append(s);
                    continue;
                }
                pieceCount += group.size();
                BrickWorld.Placed there = null;
                for (BrickWorld.Placed p : BrickWorld.piecesIn(level, ref.owned().cell())) {
                    there = p.piece().mould() == ref.piece().mould() ? p : there;
                }
                List<BrickWorld.Placed> again = there == null ? List.of() : dev.studworks.brick.Assembly.connected(level, there);
                if (again.size() != group.size()) {
                    wrong.append(" ").append(again.size()).append(" pieces at ").append(s);
                    continue;
                }
                // back at the normal size, every piece where it was (to a hundredth of an LDU, whatever the order)
                List<Piece> back = new ArrayList<>(dev.studworks.brick.Assembly.of(reorder(again, there)).scaled(4).parts());
                List<Piece> first = dev.studworks.brick.Assembly.of(reorder(group, plate)).parts();
                for (Piece p : first) {
                    if (!back.removeIf(q -> q.mould() == p.mould() && q.colour() == p.colour() && Math.abs(q.x() - p.x()) < 0.02 && Math.abs(q.y() - p.y()) < 0.02 && Math.abs(q.z() - p.z()) < 0.02)) {
                        wrong.append(" a ").append(p.shape().part()).append(" moved at ").append(s);
                        break;
                    }
                }
            }
            check(wrong.isEmpty(), "the house sets down at all six sizes, whole, and is the same build back at the normal one:" + wrong);
        }
        // cells saved as plain numbers read back the same
        List<Piece> some = group.stream().map(BrickWorld.Placed::piece).toList();
        check(Piece.unpack(Piece.pack(some)).equals(some), "a cell's pieces save and read back the same");
        // 3,072 bricks (32x32 studs, 24 courses) as a miniature in one block
        sign(level, -8, ground, 23, "3,072 bricks", "in one block", "(32 studs", "to a block)");
        List<Piece> tower = new ArrayList<>();
        for (int c = 0; c < 24; c++) {
            for (int i = 0; i < 8; i++) {
                for (int j = 0; j < 16; j++) {
                    boolean odd = c % 2 == 1;
                    float u = i * 80 + 40, v = j * 40 + 20;
                    Piece p = Piece.of(Moulds.byPart("3001"), (i * 3 + j + c * 5) % 12, odd ? v : u, c * 24, odd ? u : v, odd ? 1 : 0, 32);
                    tower.add(p);
                }
            }
        }
        dev.studworks.brick.Assembly mini = new dev.studworks.brick.Assembly(tower);
        miniBuild = mini;
        long t0 = System.nanoTime();
        miniAt = new BlockPos(-7, ground, 25);
        boolean set = BrickWorld.placeAll(level, mini.place(0, BrickWorld.at(dev.studworks.legacy.J21.first(tower).mould(), dev.studworks.legacy.J21.first(tower).colour(), -7 * 640 + 40, ground * 640.0, 25 * 640 + 20, new org.joml.Quaternionf(), 32)));
        long t1 = System.nanoTime();
        int joinedAll = set ? dev.studworks.brick.Assembly.connected(level, dev.studworks.legacy.J21.first(BrickWorld.piecesIn(level, miniAt))).size() : 0;
        long t2 = System.nanoTime();
        int boxes = set && ((Object) level.getBlockEntity(miniAt)) instanceof BrickCellBlockEntity c ? c.shape(level).toAabbs().size() : -1;
        long t3 = System.nanoTime();
        int bytes = set && ((Object) level.getBlockEntity(miniAt)) instanceof BrickCellBlockEntity c ? c.getUpdateTag().sizeInBytes() : 0;
        Vec3 eye = new Vec3(-9, ground + 1.6, 23.4), to = new Vec3(-6, ground + 0.2, 26);
        dev.studworks.brick.PieceRay.along(level, eye, to, null);
        long t4 = System.nanoTime();
        for (int i = 0; i < 20; i++) {
            dev.studworks.brick.PieceRay.along(level, eye, to, null);
        }
        long t5 = System.nanoTime();
        Studworks.LOGGER.info("Lab timing: 3,072-brick miniature: set down {} ms, all found joined {} ms ({}), shape {} ms ({} boxes), {} KB sent, aimed at {} us", (t1 - t0) / 1000000,
                (t2 - t1) / 1000000, joinedAll, (t3 - t2) / 1000000, boxes, bytes / 1024, (t5 - t4) / 20000);
        check(set && joinedAll == 3072 && boxes > 0 && boxes < 80 && bytes < 1_000_000 && (t5 - t4) / 20 < 3_000_000, "a 3,072-brick miniature sets down in one block, is one build, and stays light ("
                + joinedAll + " joined, " + boxes + " boxes, " + bytes / 1024 + " KB, " + (t5 - t4) / 20000 + " us to aim at)");
        // one brick changed in it: found, taken, put back, its cell drawn again
        {
            long[] took = new long[3], faces = new long[1];
            boolean fine = set && level.getBlockEntity(miniAt) instanceof BrickCellBlockEntity;
            for (int i = 0; i < 6 && fine; i++) {
                var cell = (BrickCellBlockEntity) level.getBlockEntity(miniAt);
                int top = cell.pieces().size() - 1;
                Piece was = cell.pieces().get(top);
                long a = System.nanoTime();
                BrickWorld.remove(level, miniAt, top);
                long b = System.nanoTime();
                fine = BrickWorld.place(level, new BrickWorld.Placed(miniAt, was));
                long c = System.nanoTime();
                faces[0] = 0;
                dev.studworks.client.PieceMesher.mesh(((BrickCellBlockEntity) level.getBlockEntity(miniAt)).pieces(), List.of(), (v0, v1, v2, v3, n, f, col) -> faces[0]++);
                long d = System.nanoTime();
                took = new long[] {(b - a) / 1000, (c - b) / 1000, (d - c) / 1000};
            }
            String r = "take " + took[0] + " us, place " + took[1] + " us, draw again " + took[2] + " us (" + faces[0] + " faces)";
            Studworks.LOGGER.info("Lab timing: one brick of 3,072: {}", r);
            check(fine && took[0] < 20_000 && took[1] < 20_000 && took[2] < 100_000, "changing one brick of a 3,072-brick miniature is quick: " + r);
        }
        // big pieces are drawn block by block: the shares' faces add up to the whole, none outside its block
        StringBuilder cut = new StringBuilder();
        for (String part : new String[] {"3001", "91405", "3811", "3308", "3941", "2417"}) {
            for (int turn = 0; turn < 2; turn++) {
                Piece p = Piece.ofYaw(Moulds.byPart(part), 0, 3, 5, 7, turn * 0.6, 1);
                if (!dev.studworks.brick.BigPiece.is(p)) {
                    continue;
                }
                double[] whole = new double[1], shares = new double[1];
                int[] out = new int[1];
                dev.studworks.client.PieceMesher.piece(p, List.of(), (a, b, c, d, n, f, col) -> whole[0] += area(a, b, c, d));
                dev.studworks.brick.BigPiece big = new dev.studworks.brick.BigPiece(p, List.of());
                AABB in = big.box();
                for (BlockPos at : BrickWorld.cells(in)) {
                    dev.studworks.client.BigMesher.draw(big, at, (a, b, c, d, n, f, col) -> {
                        shares[0] += area(a, b, c, d);
                        for (org.joml.Vector3f v : List.of(a, b, c, d)) {
                            out[0] += Math.min(v.x, Math.min(v.y, v.z)) < -0.25 || Math.max(v.x, Math.max(v.y, v.z)) > 1.25 ? 1 : 0;
                        }
                    });
                }
                if (Math.abs(shares[0] - whole[0]) > whole[0] * 1e-3 || out[0] > 0) {
                    cut.append(' ').append(part).append(" whole ").append(whole[0]).append(" shares ").append(shares[0]).append(" out ").append(out[0]);
                }
            }
        }
        check(cut.isEmpty(), "big pieces' shares by block add up to the whole piece:" + cut);
    }

    /**
     * A 1x1 brick (and plate) beside another on the ground, at every size, from near and far: aimed at the ground of each
     * of the 8 places round it, and at points up its two near sides. Each must go right there, on the ground.
     */
    private static void beside(Minecraft mc) {
        StringBuilder bad = new StringBuilder();
        int tried = 0, oldMissed = 0, wrong = 0;
        double y0 = ground;
        for (int k = 0; k < Piece.SCALES.size(); k++) {
            int s = Piece.SCALES.get(k), l = 20 * s;
            double stud = 1.0 / s, off = (Math.min(s / 2, 5) + 0.5) / s, cx = -52 + 2.0 * k + off, cz = -5 + off;
            for (double[] stand : new double[][] {{0.5, -0.6}, {-1.3, -2.0}, {0.2, -3.2}}) {
                Vec3 eye = new Vec3(cx + stand[0], y0 + mc.player.getEyeHeight(), cz - stud + stand[1]);
                mc.player.moveTo(eye.x, y0, eye.z);
                for (String part : new String[] {"3005", "3024"}) {
                    double tall = part.equals("3005") ? 24.0 / l : 8.0 / l;
                    List<Vec3[]> aims = new ArrayList<>();       // what to look at, and where the piece should go
                    for (int i = -1; i <= 1; i++) {
                        for (int j = -1; j <= 1; j++) {
                            for (double[] in : new double[][] {{0, 0}, {-i * 0.4, -j * 0.4}}) {
                                if (i != 0 || j != 0) {
                                    aims.add(new Vec3[] {new Vec3(cx + (i + in[0]) * stud, y0, cz + (j + in[1]) * stud), new Vec3(cx + i * stud, y0, cz + j * stud)});
                                }
                            }
                        }
                    }
                    for (double up : new double[] {0.1, 0.3, 0.5, 0.7, 0.9}) {
                        aims.add(new Vec3[] {new Vec3(cx, y0 + up * Math.min(tall, 24.0 / l), cz - stud / 2), new Vec3(cx, y0, cz - stud)});
                    }
                    for (Vec3[] a : aims) {
                        Vec3 d = a[0].subtract(eye);
                        mc.player.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
                        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
                        boolean ground = a[0].y == y0;
                        if (d.length() > mc.player.getBlockReach() - 0.1 || ground && dev.studworks.brick.PieceRay.look(mc.player) != null) {
                            continue;                           // (out of reach, or hidden behind the brick)
                        }
                        if (!ground && s < 16) {
                            continue;                           // (a big one's side takes the height aimed at, as it always has)
                        }
                        tried++;
                        for (boolean old : new boolean[] {true, false}) {
                            BrickWorld.Placed p = Placing.wouldGo(mc, Moulds.byPart(part), s, old);
                            net.minecraft.world.phys.AABB b = p == null ? null : p.box();
                            boolean right = b != null && Math.abs(b.getCenter().x - a[1].x) < stud * 0.05 && Math.abs(b.getCenter().z - a[1].z) < stud * 0.05 && Math.abs(b.minY - y0) < stud * 0.05;
                            if (!right && old) {
                                oldMissed++;
                            } else if (!right) {
                                wrong++;
                                if (bad.length() < 700) {
                                    bad.append(" [").append(part).append(" at ").append(s).append(" from ").append(stand[1]).append(ground ? " ground " : " side ")
                                            .append(a[1].subtract(cx, y0, cz).scale(s)).append(" -> ").append(b == null ? "none" : b.getCenter().subtract(cx, y0, cz).scale(s)).append(']');
                                }
                            }
                        }
                    }
                }
            }
        }
        Studworks.LOGGER.info("Lab: placing beside a 1x1: {} aims, {} missed by the game's own ray, {} now", tried, oldMissed, wrong);
        besideResult = tried > 150 && wrong == 0 ? "" : tried + " aims, " + wrong + " wrong" + bad;
    }

    /** Holding 3,072 bricks against their copy: the work of each frame while the aim sweeps over it, and of a click. */
    private static void holdTimes(Minecraft mc) {
        long worst = 0, sum = 0, click = 0;
        int frames = 0, fit = 0;
        for (int i = 0; i < 400; i++) {
            mc.player.setYRot((float) Math.sin(i * 0.05) * 25);
            mc.player.setXRot(40 + (float) Math.cos(i * 0.031) * 15);
            long cleared = BreakLag.cleared(), t = Placing.aimTime(mc, false);
            t = Math.max(0, t - (BreakLag.cleared() - cleared) * 1_000_000);        // (Java standing still to clear memory)
            if (i >= 20) {                                      // (the first, before the code is warm)
                worst = Math.max(worst, t);
                sum += t;
                frames++;
            }
            if (i % 20 == 19) {
                click = Math.max(click, Placing.aimTime(mc, true));
                fit += Placing.buildState().startsWith("FITS") ? 1 : 0;
            }
        }
        holdResult = "a frame " + sum / frames / 1000 + " us, at worst " + worst / 1000 + " us, a click " + click / 1000 + " us at worst, " + fit + " of 20 fit, " + Placing.buildState();
        holdOk = sum / frames < 2_500_000 && worst < 12_000_000 && click < 150_000_000 && fit > 0;
        Studworks.LOGGER.info("Lab timing: holding 3,072 bricks: {}", holdResult);
    }

    private static String holdResult = "not run";
    private static boolean holdOk;
    private static String besideResult = "not run";
    private static BlockPos miniAt;

    static BlockPos miniAt() {
        return miniAt;
    }

    private static dev.studworks.brick.Assembly miniBuild;
    private static final int BIG_SLOT = 6;
    private static String bigResult = "";
    private static boolean bigOk = true;

    private static void bigBook(Minecraft mc, boolean have) {
        MinecraftServer server = mc.getSingleplayerServer();
        mc.player.getInventory().selected = have ? BIG_SLOT : 0;
        server.execute(() -> {
            ServerPlayer p = dev.studworks.legacy.J21.first(server.getPlayerList().getPlayers());
            p.getInventory().selected = have ? BIG_SLOT : 0;
            p.getInventory().setItem(BIG_SLOT, have ? new net.minecraft.world.item.ItemStack(dev.studworks.registry.SWRegistry.INSTRUCTION_BOOK.get())
                    : net.minecraft.world.item.ItemStack.EMPTY);
        });
    }

    private static void bigImport(Minecraft mc) {
        StringBuilder f = new StringBuilder("0 Big\n");
        for (int c = 0; c < 24; c++) {
            for (int i = 0; i < 8; i++) {
                for (int j = 0; j < 16; j++) {
                    f.append("1 ").append(new int[] {4, 1, 2, 14, 15}[(i + j + c) % 5]).append(' ').append(i * 80 - 280).append(' ').append(-c * 24).append(' ').append(j * 40 - 300)
                            .append(" 1 0 0 0 1 0 0 0 1 3001.dat\n");
                }
            }
        }
        try {
            Path file = mc.gameDirectory.toPath().resolve("lab_big.ldr");
            Files.writeString(file, f);
            int n = dev.studworks.client.BookScreen.importFile(BIG_SLOT, file).pieceCount();
            bigOk &= n == 3072;
        } catch (IOException | RuntimeException e) {
            bigOk = false;
            Studworks.LOGGER.error("Lab: the big set couldn't be imported", e);
        }
    }

    private static void bookTimes(Minecraft mc, String what) {
        long worst = 0, sum = 0;
        for (int i = 0; i < 200; i++) {
            mc.player.setYRot((float) Math.sin(i * 0.05) * 25);
            long t = Placing.bookTime(mc);
            worst = Math.max(worst, t);
            sum += t;
        }
        String r = what + ": " + sum / 200000 + " us a frame, at worst " + worst / 1000 + " us, " + Placing.bookState();
        bigOk &= sum / 200 < 2_000_000 && worst < 25_000_000 && !Placing.bookState().startsWith("0");
        bigResult += " " + r + ";";
        Studworks.LOGGER.info("Lab timing: a set of 3,072 pieces, {}", r);
    }

    /** The 3,072-brick miniature in a Build Copier ({@code false}: the copier empty). */
    private static void holdMini(Minecraft mc, boolean full) {
        MinecraftServer server = mc.getSingleplayerServer();
        server.execute(() -> {
            ServerPlayer p = dev.studworks.legacy.J21.first(server.getPlayerList().getPlayers());
            var stack = new net.minecraft.world.item.ItemStack(dev.studworks.registry.SWRegistry.BUILD_COPIER.get());
            if (full) {
                dev.studworks.legacy.component.Comps.set(stack, dev.studworks.registry.SWRegistry.LIFTED.get(),
                        new dev.studworks.tool.LiftRef(dev.studworks.brick.LiftedBuilds.of(server).add(miniBuild), miniBuild.parts().size()));
            }
            p.getInventory().setItem(p.getInventory().selected, stack);
        });
    }

    /** What the size views put down by aiming, as a right-click does. */
    private static final java.util.Map<String, BrickWorld.Placed> HAND_SIZES = new java.util.HashMap<>();

    /** Whether a piece put down by hand stands there on the server at this size. */
    private static boolean stands(ServerLevel level, String key, int scale) {
        BrickWorld.Placed p = HAND_SIZES.get(key);
        return p != null && p.piece().scale() == scale && BrickWorld.piecesIn(level, p.owned().cell()).stream().anyMatch(q -> q.piece().equals(p.owned().piece()));
    }
    /** Where the house stands at each size, biggest first (x, blocks). */
    private static final int[] SIZE_X = {-60, -40, -28, -20, -15, -11};

    /** The same pieces, one of them first (a build is measured from its first). */
    private static List<BrickWorld.Placed> reorder(List<BrickWorld.Placed> group, BrickWorld.Placed first) {
        List<BrickWorld.Placed> out = new ArrayList<>(group);
        out.removeIf(p -> p.piece() == first.piece());
        dev.studworks.legacy.J21.addFirst(out, first);
        return out;
    }

    private static double area(org.joml.Vector3f a, org.joml.Vector3f b, org.joml.Vector3f c, org.joml.Vector3f d) {
        org.joml.Vector3f ac = new org.joml.Vector3f(c).sub(a), bd = new org.joml.Vector3f(d).sub(b);
        return ac.cross(bd).length() / 2;
    }

    /** Takes every piece in a box out again. */
    private static void clear(ServerLevel level, AABB box) {
        for (BlockPos pos : BrickWorld.cells(box)) {
            while (((Object) level.getBlockEntity(pos)) instanceof BrickCellBlockEntity c && !c.pieces().isEmpty()) {
                BrickWorld.remove(level, pos, 0);
            }
        }
    }

    /** The big wave's joints put together (x -30..-6, z -26..-14): tyres on rims, doors and panes in frames, hinges, balls. */
    private static final String[][] JOINED = {
            {"56145 44309", "56145 55976", "30285 58090", "6014b 87697", "6595 6594", "88517 11957", "2903 2902", "18976 18977 18978a"},
            {"60596 60616b", "60596 60623", "60596 57895", "60594 60603", "60592 60601", "60593 60602", "4033 4034", "4345b 4346"},
            {"4182 4183", "42205 42509", "51239 51266", "4532 4533", "4719 92851 92851", "50859b 50862 50862", "15391 15392", "4600 6014b 6014b"},
            {"30365 30364", "30540 30552", "44568 44570", "14417 14704", "3184 98263", "2429 2430", "2415 3464b", "57909 92013"}};

    private static void joined(ServerLevel level, double gy) {
        sign(level, -29, ground, -13, "Joined", "tyres, doors,", "panes, hinges", "");
        StringBuilder none = new StringBuilder();
        for (int r = 0; r < JOINED.length; r++) {
            for (int c = 0; c < JOINED[r].length; c++) {
                String[] parts = JOINED[r][c].split(" ");
                double x = (-28 + 3 * c) * L, z = (-16 - 3 * r) * L, y = gy + 60;
                put(level, parts[0], 1, x, y, z, 0);
                BrickWorld.Placed tgt = placedAt(level, x, y, z, parts[0]);
                for (int k = 1; k < parts.length; k++) {
                    if (tgt == null || !join(level, tgt, parts[k], 3 + k)) {
                        none.append(' ').append(JOINED[r][c]).append(';');
                    }
                }
            }
        }
        // every pane, door and drawer read from the files goes home into its frame: shut, square with it
        StringBuilder open = new StringBuilder();
        String[] shut = {"60596 60616b", "60596 60623", "60596 92589", "60596 57895", "51239 51266", "42205 42509", "60594 60603", "60592 60601",
                "60593 60602", "4033 4034", "4181 4183", "4182 4183", "4345b 4346", "4532 4533"};
        for (int i = 0; i < shut.length; i++) {
            String[] fp = shut[i].split(" ");
            double x = (-28 + 3 * i) * L, z = -32 * L, y = gy + 60;
            put(level, fp[0], 1, x, y, z, 0);
            BrickWorld.Placed frame = placedAt(level, x, y, z, fp[0]);
            dev.studworks.brick.Mould sm = Moulds.get(Moulds.byPart(fp[1]));
            BrickWorld.Placed home = null;
            StringBuilder saw = new StringBuilder();
            for (int pi = 0; frame != null && home == null && pi < frame.piece().shape().pivots().size(); pi++) {
                dev.studworks.brick.Mould.Pivot pv = frame.piece().shape().pivots().get(pi);
                for (int an = 0; home == null && an < Connect.anchorCount(sm); an++) {
                    for (int deg = 0; home == null && deg < 360; deg += 15) {
                        for (Connect.Spot sp : Connect.onto(level, frame, Direction.UP, sm, Math.toRadians(deg), new Vector3d(x + pv.x(), y + pv.y(), z + pv.z()), an)) {
                            // shut: its box within the frame's, front to back and up and down
                            BrickWorld.Placed p = spotPlaced(fp[1], 4, sp);
                            net.minecraft.world.phys.AABB in = p.box(), out = frame.box().inflate(6 / (double) L);
                            boolean within = in.minY >= out.minY && in.maxY <= out.maxY && in.minX >= out.minX && in.maxX <= out.maxX && in.minZ >= out.minZ && in.maxZ <= out.maxZ;
                            String why = BrickWorld.blocked(level, p.owned());
                            if (within && why == null) {
                                home = p;
                                break;
                            }
                            if (saw.length() < 260) {
                                saw.append(' ').append(an).append('/').append(deg).append(within ? " shut " : " open ").append(why);
                            }
                        }
                    }
                }
            }
            // and how far it opens, 15 degrees a step
            StringBuilder swings = new StringBuilder();
            java.util.Set<String> stood = new java.util.HashSet<>();
            for (int pi = 0; frame != null && pi < 1; pi++) {
                dev.studworks.brick.Mould.Pivot pv = frame.piece().shape().pivots().stream().filter(q -> sm.pivots().stream().anyMatch(h -> h.mate().equals(q.kind()))).findFirst().orElseThrow();
                for (int deg = 0; deg < 360; deg += 15) {
                    for (Connect.Spot sp : Connect.onto(level, frame, Direction.UP, sm, Math.toRadians(deg), new Vector3d(x + pv.x(), y + pv.y(), z + pv.z()), 0)) {
                        org.joml.Quaternionf t = sp.turn();
                        String turned = Math.round(Math.abs(t.x) * 50) + "," + Math.round(Math.abs(t.y) * 50) + "," + Math.round(Math.abs(t.z) * 50) + "," + Math.round(Math.abs(t.w) * 50);
                        if (BrickWorld.blocked(level, spotPlaced(fp[1], 4, sp).owned()) == null && stood.add(turned)) {
                            swings.append(' ').append(deg);
                        }
                    }
                }
            }
            Studworks.LOGGER.info("Lab: {} stands at:{}", shut[i], swings);
            boolean door = java.util.Set.of("60596 60616b", "60596 60623", "60596 92589", "4345b 4346", "4532 4533").contains(shut[i]);
            long ways = java.util.Arrays.stream(swings.toString().trim().split(" ")).distinct().count();
            if (door ? ways < 6 || ways > 20 : ways > 2) {      // (a door opens a quarter turn or more, never through its box; a pane never turns)
                open.append(" [").append(shut[i]).append(" stands at").append(swings).append(']');
            }
            if (home == null || !BrickWorld.place(level, home)) {
                open.append(" [").append(shut[i]).append(saw).append(']');
            } else {
                pieceCount++;
            }
        }
        check(open.isEmpty(), "every pane, door and drawer goes home into its frame" + open);
        check(none.isEmpty(), "the joined pieces of the big wave stand together" + none);
    }

    /** Puts a piece onto the first pivot of a target it fits, any way round; whether it did. */
    private static boolean join(ServerLevel level, BrickWorld.Placed tgt, String part, int colour) {
        dev.studworks.brick.Mould sm = Moulds.get(Moulds.byPart(part));
        double tx = tgt.cell().getX() * (double) L + tgt.piece().x(), ty = tgt.cell().getY() * (double) L + tgt.piece().y(), tz = tgt.cell().getZ() * (double) L + tgt.piece().z();
        for (dev.studworks.brick.Mould.Pivot pv : tgt.piece().shape().pivots()) {
            for (dev.studworks.brick.Mould.Pivot h : sm.pivots()) {
                if (!h.kind().equals(pv.mate()) || !h.mate().equals(pv.kind())) {
                    continue;
                }
                for (int an = 0; an < Connect.anchorCount(sm); an++) {
                    for (int deg = 0; deg < 360; deg += 45) {
                        for (Connect.Spot sp : Connect.onto(level, tgt, Direction.UP, sm, Math.toRadians(deg), new Vector3d(tx + pv.x(), ty + pv.y(), tz + pv.z()), an)) {
                            BrickWorld.Placed p = spotPlaced(part, colour, sp);
                            if (BrickWorld.blocked(level, p.owned()) == null && BrickWorld.place(level, p)) {
                                pieceCount++;
                                return true;
                            }
                        }
                    }
                }
            }
        }
        return false;
    }

    /** Slopes and brackets (x 28..36, z -8..-4): their shapes, their studs, and slopes from a building file. */
    private static void slopes(ServerLevel level, double gy) {
        double ox = 28 * L, oz = -8 * L;
        sign(level, 27, ground, -9, "Slopes and", "brackets", "", "");
        // A row of every slope and bracket, the brackets' down flaps over the edge of a stack of plates.
        double x = ox + 20;
        for (String part : List.of("3039", "3040b", "3298", "3660", "3665", "54200")) {
            var m = Moulds.get(Moulds.byPart(part));
            put(level, part, (int) (x / 3) % 40, x + m.width() * 10.0, gy, oz + 40, 0);
            x += m.width() * 20.0 + 20;
        }
        for (int k = 0; k < 5; k++) {
            put(level, "3001", 5, ox + 60, gy + k * 24, oz + 150, 1);           // a pillar for the brackets, 5 bricks high
        }
        double top = gy + 5 * 24;
        put(level, "99780", 2, ox + 40, top, oz + 140, 0);                       // up, its flap over the pillar's front edge
        boolean down = put(level, "99781", 4, ox + 80, top, oz + 140, 0) || true;
        // A 1x2 plate on the up bracket's flap studs: it lies on its back, facing front.
        BrickWorld.Placed up = placedAt(level, ox + 40, top, oz + 140);
        Connect.Spot onFlap = null;
        if (up != null) {
            for (Connect.Spot sp : Connect.onto(level, up, Direction.SOUTH, Moulds.get(Moulds.byPart("3023")), 0, new Vector3d(ox + 40, top + 10, oz + 154))) {
                if (putSpot(level, "3023", 14, sp)) {
                    onFlap = sp;
                    break;
                }
            }
        }
        org.joml.Vector3f upDir = onFlap == null ? new org.joml.Vector3f() : onFlap.turn().transform(new org.joml.Vector3f(0, 1, 0));
        check(onFlap != null && upDir.z > 0.999f && Math.abs(onFlap.z() - (oz + 154)) < 0.01,
                "a 1x2 plate goes on an up bracket's flap studs, facing front (" + onFlap + ")");
        // A slope's studs take a plate; nothing goes on its sloped face; and a 2x2 inverted slope sits on a 2x2 brick (the
        // front studs fit under its slope, as on real bricks) and on a 1x2 brick under its back row.
        BrickWorld.Placed slope = placedAt(level, ox + 40, gy, oz + 40);
        boolean onStuds = false;
        if (slope != null) {
            for (Connect.Spot sp : Connect.onto(level, slope, Direction.UP, Moulds.get(Moulds.byPart("3023")), 0, new Vector3d(ox + 40, gy + 24, oz + 30))) {
                if (putSpot(level, "3023", 1, sp)) {
                    onStuds = Math.abs(sp.y() - (gy + 24)) < 0.01;
                    break;
                }
            }
        }
        check(onStuds, "a 1x2 plate goes on a 2x2 slope's back studs");
        put(level, "3003", 0, ox + 420, gy, oz + 40, 0);
        check(put(level, "3660", 2, ox + 420, gy + 24, oz + 40, 0), "a 2x2 inverted slope sits on a 2x2 brick (its front studs fit under the slope)");
        put(level, "3004", 0, ox + 420, gy, oz + 110, 0);
        check(put(level, "3660", 2, ox + 420, gy + 24, oz + 120, 0), "a 2x2 inverted slope sits on a 1x2 brick under its back row");
        // Studs are solid (the user found 4-sided bricks side by side with their studs in each other): a 1x1 brick with
        // studs on 4 sides can't go next to another, nor next to a plain brick, nor with a bracket's flap in its stud.
        double sx = ox + 520, sz = oz + 40;
        put(level, "4733", 3, sx, gy, sz, 0);
        check(!put(level, "4733", 3, sx + 20, gy, sz, 0) && !put(level, "4733", 3, sx + 26, gy, sz, 0) && !put(level, "3005", 3, sx, gy, sz + 20, 0),
                "a brick with studs on 4 sides can't go right next to another or a plain brick (studs are solid)");
        check(!put(level, "36841", 3, sx, gy + 24, sz + 24, 2), "a bracket's flap can't go through a side stud");
        check(put(level, "4733", 3, sx + 28, gy, sz, 0), "two bricks with side studs fit with their studs just touching");
        // The newest pieces in a row (z about -11), to look at.
        double rx = ox + 20;
        for (String part : List.of("3038", "3037", "4286", "60481", "3678b", "4460b", "3747b", "85984", "2420", "2357", "14719", "33909",
                "41740", "34103", "18674", "99207", "36840", "73825", "47905", "4733", "52107", "32952", "22885", "14716", "3245c", "2412b",
                "63864", "26603")) {
            var m = Moulds.get(Moulds.byPart(part));
            float[] b = m.bounds();
            put(level, part, (int) (rx / 11) % 40, rx - b[0], gy, oz - 230 + 30, 0);
            rx += (b[3] - b[0]) + 20;
        }
        // Curved slopes, wedge plates, round shapes and cones in a second row (z about -12.5), with checks.
        double cx = ox + 20, cz = oz - 360;
        for (String part : List.of("11477", "15068", "50950", "61678", "93273", "37352", "60477", "30363", "3297", "98560", "5404", "43722",
                "43723", "41769", "41770", "51739", "24307", "24299", "26601", "2450", "2419", "25269", "24246", "1748", "30357", "30565",
                "22888", "60474", "87081", "67095", "4589", "3942c", "6233", "79389", "2436", "3956")) {
            int mi = Moulds.byPart(part);
            if (mi < 0) {
                check(false, "a new part is in the catalogue: " + part);
                continue;
            }
            float[] b = Moulds.get(mi).bounds();
            boolean hangs = b[1] < -1;
            put(level, part, (int) (cx / 13) % 40, cx - b[0], gy + (hangs ? -b[1] : 0), cz - (b[2] + b[5]) / 2, 0);
            cx += (b[3] - b[0]) + 20;
        }
        // Technic in a third row (z about -14).
        double tx = ox + 20, tz = oz - 480;
        for (String part : List.of("6541", "3700", "32000", "3701", "3894", "3702", "2730", "3895", "3703", "18654", "32523", "32316", "32524",
                "40490", "32525", "41239", "32278", "2780", "6558", "43093", "3704", "4519", "3705", "32073", "3706", "44294", "3707", "3737",
                "3708", "3713", "59443", "62462", "87994", "30374", "63965", "61252", "60470b", "11476", "60897", "63868", "44861", "15712",
                "4081b", "48336", "2540", "26047", "60478", "32828", "88072", "35480", "86996", "60475b", "20482", "44301b", "44302a", "44567a",
                "60471", "30383", "3937", "3938", "6134", "3680", "3679", "2654a", "4274", "4740", "32028", "32123b", "30136", "2432",
                "32064a", "24866", "61409", "15672", "4865b", "2877", "15535", "99563", "3176", "6587", "87083", "27925", "88646", "28192",
                "11458", "3659", "49668", "41677", "6091", "32013", "24201", "99206", "29120", "29119", "47457", "11090", "32803", "6536", "49307", "32034", "18980", "3065", "3709b", "98283", "4871", "32140", "6632", "87552", "6231", "92593", "18677", "2817", "26604", "35787", "27263", "22385")) {
            int mi = Moulds.byPart(part);
            if (mi < 0) {
                check(false, "a Technic part is in the catalogue: " + part);
                continue;
            }
            float[] b = Moulds.get(mi).bounds();
            put(level, part, (int) (tx / 13) % 40, tx - b[0], gy - b[1], tz - (b[2] + b[5]) / 2, 0);
            tx += (b[3] - b[0]) + 20;
        }
        put(level, "43722", 1, ox + 40, gy, cz + 75, 0);
        BrickWorld.Placed wedge = placedAt(level, ox + 40, gy, cz + 75);
        boolean onWedge = false;
        if (wedge != null) {
            for (Connect.Spot sp : Connect.onto(level, wedge, Direction.UP, Moulds.get(Moulds.byPart("3023")), Math.PI / 2, new Vector3d(ox + 50, gy + 8, cz + 75))) {
                if (putSpot(level, "3023", 4, sp)) {
                    onWedge = true;
                    break;
                }
            }
        }
        check(onWedge && Moulds.get(Moulds.byPart("43722")).studPoints().size() == 3, "a 1x2 plate goes on a 3x2 wedge plate's studs (it has 3)");
        put(level, "4589", 2, ox + 120, gy, cz + 75, 0);
        check(put(level, "4073", 14, ox + 120, gy + 24, cz + 75, 0), "a round 1x1 plate goes on a cone's top stud");
        // Curved slopes have their high ends cut out underneath (as the real parts): they sit over a step.
        put(level, "3024", 4, ox + 160, gy, cz + 75, 0);
        check(put(level, "11477", 14, ox + 160, gy, cz + 85, 0), "a 2x1 curved slope sits with its high end over a 1x1 plate");
        put(level, "3024", 4, ox + 200, gy, cz + 95, 0);
        check(!put(level, "11477", 14, ox + 200, gy, cz + 85, 0), "a 2x1 curved slope does not go over a plate under its low end");
        put(level, "3024", 4, ox + 240, gy, cz + 75, 0);
        put(level, "3024", 4, ox + 240, gy, cz + 55, 0);
        put(level, "3024", 4, ox + 240, gy + 8, cz + 55, 0);
        check(put(level, "61678", 1, ox + 240, gy, cz + 85, 0), "a 4x1 curved slope sits over a step of one plate and one of two");
        put(level, "3024", 4, ox + 280, gy, cz + 85, 0);
        check(put(level, "93273", 2, ox + 280, gy, cz + 95, 0), "a 4x1 double curved slope sits over a 1x1 plate under its middle");
        // Technic: pins into holes, beams and bricks onto pins, axles through beams, joiners on axles.
        put(level, "3700", 15, ox + 350, gy, cz + 75, 0);
        BrickWorld.Placed tb = placedAt(level, ox + 350, gy, cz + 75);
        Connect.Spot pinIn = tb == null ? null : fit(level, tb, Direction.SOUTH, "2780", 0, 0, new Vector3d(ox + 350, gy + 14, cz + 86));
        check(pinIn != null && Math.abs(pinIn.z() - (cz + 85)) < 0.01 && Math.abs(pinIn.y() - (gy + 14)) < 0.01,
                "a pin goes into a Technic brick's hole, half of it standing out");
        BrickWorld.Placed pinP = pinIn == null ? null : placedAt(level, pinIn.x(), pinIn.y(), pinIn.z());
        Connect.Spot beamOn = pinP == null ? null : fit(level, pinP, Direction.SOUTH, "32523", 1, Math.PI / 2, new Vector3d(ox + 350, gy + 14, cz + 95));
        check(beamOn != null, "a 3 long beam goes onto the pin, turned about it");
        boolean secondPin = false;
        if (tb != null) {
            for (Connect.Spot sp : Connect.onto(level, tb, Direction.NORTH, Moulds.get(Moulds.byPart("2780")), 0, new Vector3d(ox + 350, gy + 14, cz + 64))) {
                secondPin |= BrickWorld.blocked(level, spotPlaced("2780", 0, sp).owned()) == null;
            }
        }
        check(!secondPin, "a hole takes one pin");
        put(level, "3700", 15, ox + 450, gy, cz + 75, 0);
        BrickWorld.Placed tb2 = placedAt(level, ox + 450, gy, cz + 75);
        Connect.Spot pin2 = tb2 == null ? null : fit(level, tb2, Direction.SOUTH, "2780", 0, 0, new Vector3d(ox + 450, gy + 14, cz + 86));
        BrickWorld.Placed pin2P = pin2 == null ? null : placedAt(level, pin2.x(), pin2.y(), pin2.z());
        Connect.Spot brickOn = pin2P == null ? null : fit(level, pin2P, Direction.SOUTH, "3700", 4, 0, new Vector3d(ox + 450, gy + 14, cz + 95));
        String why = "";
        if (brickOn == null && pin2P != null) {
            for (Connect.Spot sp : Connect.onto(level, pin2P, Direction.SOUTH, Moulds.get(Moulds.byPart("3700")), 0, new Vector3d(ox + 450, gy + 14, cz + 95))) {
                why += " [" + sp + " " + BrickWorld.blocked(level, spotPlaced("3700", 4, sp).owned()) + "]";
            }
        }
        check(brickOn != null && Math.abs(brickOn.y() - gy) < 0.01 && Math.abs(brickOn.z() - (cz + 95)) < 0.01,
                "a pin joins two Technic bricks face to face" + (pin2P == null ? " (no pin)" : "") + why + (brickOn != null ? " " + brickOn : ""));
        put(level, "32523", 1, ox + 530, gy, cz + 95, 0);
        BrickWorld.Placed beamFlat = placedAt(level, ox + 530, gy, cz + 95);
        Connect.Spot axleIn = beamFlat == null ? null : fit(level, beamFlat, Direction.UP, "4519", 0, 0, new Vector3d(ox + 530, gy + 20, cz + 95));
        check(axleIn != null, "an axle goes into a beam's hole, standing up");
        BrickWorld.Placed axleP = axleIn == null ? null : placedAt(level, axleIn.x(), axleIn.y(), axleIn.z());
        Connect.Spot joinOn = axleP == null ? null : fit(level, axleP, Direction.UP, "59443", 4, 0, new Vector3d(ox + 530, gy + 50, cz + 95));
        check(joinOn != null, "an axle joiner goes onto the axle");
        BrickWorld.Placed joinP = joinOn == null ? null : placedAt(level, joinOn.x(), joinOn.y(), joinOn.z());
        boolean pinInCross = false;
        if (joinP != null) {
            for (Direction d : Direction.values()) {
                for (Connect.Spot sp : Connect.onto(level, joinP, d, Moulds.get(Moulds.byPart("2780")), 0, new Vector3d(joinOn.x(), joinOn.y() + 20, joinOn.z()))) {
                    pinInCross |= BrickWorld.blocked(level, spotPlaced("2780", 0, sp).owned()) == null;
                }
            }
        }
        check(!pinInCross, "a pin does not go into an axle hole");
        // An axle pin goes in either end first (the anchor key steps through both ways round; after the user's look).
        put(level, "3700", 15, ox + 590, gy, cz + 75, 0);
        BrickWorld.Placed tb3 = placedAt(level, ox + 590, gy, cz + 75);
        boolean roundIn = false, crossIn = false;
        if (tb3 != null) {
            dev.studworks.brick.Mould ap = Moulds.get(Moulds.byPart("43093"));
            Vector3d hole = new Vector3d(ox + 590, gy + 14, cz + 75);
            for (int an = 0; an < ap.shafts().size() * 2; an++) {
                for (Connect.Spot sp : Connect.onto(level, tb3, Direction.SOUTH, ap, 0, new Vector3d(ox + 590, gy + 14, cz + 86), an)) {
                    if (BrickWorld.blocked(level, spotPlaced("43093", 1, sp).owned()) != null) {
                        continue;
                    }
                    for (dev.studworks.brick.Mould.Joint j : ap.shafts()) {
                        Vector3d at = new Vector3d(j.x(), j.y(), j.z());
                        new org.joml.Quaterniond(sp.turn().x, sp.turn().y, sp.turn().z, sp.turn().w).transform(at).add(sp.x(), sp.y(), sp.z());
                        if (at.distance(hole) < 0.5) {
                            roundIn |= !j.cross();
                            crossIn |= j.cross();
                        }
                    }
                }
            }
        }
        check(roundIn && crossIn, "an axle pin goes into a hole by either end (round " + roundIn + ", cross " + crossIn + ")");
        // Bars and clips: a clip onto a standing bar, a bar into a clip, a bar into a round plate and one onto its top,
        // a clip on a handle; two clips can't share a place on a bar.
        put(level, "3062b", 4, ox + 650, gy, cz + 75, 0);
        BrickWorld.Placed rp = placedAt(level, ox + 650, gy, cz + 75);
        Connect.Spot barIn = rp == null ? null : fit(level, rp, Direction.UP, "30374", 0, 0, new Vector3d(ox + 650, gy + 28, cz + 75));
        String whyIn = "";
        if (barIn == null && rp != null) {
            for (Connect.Spot sp : Connect.onto(level, rp, Direction.UP, Moulds.get(Moulds.byPart("30374")), 0, new Vector3d(ox + 650, gy + 28, cz + 75))) {
                whyIn += " [" + sp + " " + BrickWorld.blocked(level, spotPlaced("30374", 0, sp).owned()) + "]";
            }
        }
        check(barIn != null && Math.abs(barIn.y() - gy) < 0.01, "a bar goes right through a round brick's open stud, to its foot" + whyIn + (barIn != null ? " " + barIn : ""));
        BrickWorld.Placed barP = barIn == null ? null : placedAt(level, barIn.x(), barIn.y(), barIn.z(), "30374");
        Connect.Spot topPlate = barP == null ? null : fit(level, barP, Direction.UP, "4073", 1, 0, new Vector3d(ox + 650, gy + 80, cz + 75));
        check(topPlate != null, "a round plate goes onto the bar's top end by its underside"
                + (topPlate == null ? why(level, barP, Direction.UP, "4073", 0, new Vector3d(ox + 650, gy + 80, cz + 75)) : ""));
        Connect.Spot clipOn = barP == null ? null : fit(level, barP, Direction.SOUTH, "61252", 14, 0, new Vector3d(ox + 650, gy + 40, cz + 79));
        check(clipOn != null, "a clip goes onto the bar where it is aimed"
                + (clipOn == null ? why(level, barP, Direction.SOUTH, "61252", 0, new Vector3d(ox + 650, gy + 40, cz + 79)) : ""));
        boolean twoClips = false;
        if (barP != null) {
            for (Connect.Spot sp : Connect.onto(level, barP, Direction.SOUTH, Moulds.get(Moulds.byPart("61252")), 0, new Vector3d(ox + 650, gy + 40, cz + 79))) {
                twoClips |= Math.abs(sp.y() - clipOn.y()) < 3 && BrickWorld.blocked(level, spotPlaced("61252", 2, sp).owned()) == null;
            }
        }
        check(clipOn != null && !twoClips, "two clips can't take the same place on a bar");
        put(level, "3024", 4, ox + 900, gy, cz + 75, 0);             // (the clip's ring reaches 1.4 below the plate)
        boolean cpPut = put(level, "61252", 1, ox + 900, gy + 8, cz + 75, 0);
        BrickWorld.Placed cp = placedAt(level, ox + 900, gy + 8, cz + 75);
        if (!cpPut) {
            BlockPos cc = BlockPos.containing((ox + 900) / L, (gy + 8) / L, (cz + 75) / L);
            Piece pc = Piece.of(Moulds.byPart("61252"), 1, (float) (ox + 900 - cc.getX() * (double) L), (float) (gy + 8 - cc.getY() * (double) L),
                    (float) (cz + 75 - cc.getZ() * (double) L), 0, Piece.DEFAULT_SCALE);
            check(false, "the clip plate for the bar test is placed: " + BrickWorld.blocked(level, new BrickWorld.Placed(cc, pc)));
        }
        Connect.Spot barClipped = cp == null ? null : fit(level, cp, Direction.SOUTH, "87994", 4, 0, new Vector3d(ox + 900, gy + 14, cz + 93));
        String whyBar = "";
        if (barClipped == null && cp != null) {
            for (Connect.Spot sp : Connect.onto(level, cp, Direction.SOUTH, Moulds.get(Moulds.byPart("87994")), 0, new Vector3d(ox + 900, gy + 14, cz + 93))) {
                whyBar += " [" + sp + " " + BrickWorld.blocked(level, spotPlaced("87994", 4, sp).owned()) + "]";
                if (whyBar.length() > 900) {
                    break;
                }
            }
        }
        check(barClipped != null, "a bar goes into a clip, lying along it" + whyBar);
        put(level, "48336", 15, ox + 800, gy, cz + 75, 0);
        BrickWorld.Placed hp = placedAt(level, ox + 800, gy, cz + 75);
        Connect.Spot onHandle = null;
        for (int k = 0; k < 4 && hp != null && onHandle == null; k++) {
            onHandle = fit(level, hp, Direction.SOUTH, "61252", 2, k * Math.PI / 2, new Vector3d(ox + 800, gy + 6, cz + 99));
        }
        check(onHandle != null, "a clip goes onto a plate's handle");
        // Hollow studs (from the LDraw files) take a bar's end: the 1x1 brick's side stud, a Technic brick's top studs.
        var side = Moulds.get(Moulds.byPart("87087")).hollowStuds();
        var tech = Moulds.get(Moulds.byPart("3700")).hollowStuds();
        var plain = Moulds.get(Moulds.byPart("3004")).hollowStuds();
        check(side.equals(List.of(false, true)) && tech.equals(List.of(true, true)) && !plain.contains(true),
                "open studs are where the parts have them (1x1 side stud brick " + side + ", Technic 1x2 " + tech + ", 1x2 brick none)");
        put(level, "87087", 1, ox + 960, gy, cz + 75, 0);
        BrickWorld.Placed ss = placedAt(level, ox + 960, gy, cz + 75);
        Connect.Spot barSide = ss == null ? null : fit(level, ss, Direction.SOUTH, "87994", 0, 0, new Vector3d(ox + 960, gy + 14, cz + 86));
        check(barSide != null && Math.abs(barSide.y() - (gy + 14)) < 0.5 && (Math.abs(barSide.z() - (cz + 75 - 6)) < 0.5 || Math.abs(barSide.z() - (cz + 75 - 6 + 60)) < 0.5),
                "a bar goes into a 1x1 brick's open side stud as deep as the part's hole (20), standing out of it" + (barSide != null ? " " + barSide : ""));
        put(level, "3700", 4, ox + 1030, gy, cz + 75, 0);
        BrickWorld.Placed tt = placedAt(level, ox + 1030, gy, cz + 75);
        Connect.Spot barTop = tt == null ? null : fit(level, tt, Direction.UP, "87994", 14, 0, new Vector3d(ox + 1020, gy + 28, cz + 75));
        check(barTop != null, "a bar stands in a Technic brick's open top stud" + (barTop == null ? why(level, tt, Direction.UP, "87994", 0, new Vector3d(ox + 1020, gy + 28, cz + 75)) : ""));
        boolean roundTop = false;
        BrickWorld.Placed rp2 = null;
        put(level, "4073", 4, ox + 1090, gy, cz + 75, 0);
        rp2 = placedAt(level, ox + 1090, gy, cz + 75);
        if (rp2 != null) {
            for (Connect.Spot sp : Connect.onto(level, rp2, Direction.UP, Moulds.get(Moulds.byPart("30374")), 0, new Vector3d(ox + 1090, gy + 12, cz + 75))) {
                roundTop |= BrickWorld.blocked(level, spotPlaced("30374", 0, sp).owned()) == null;
            }
        }
        check(!roundTop, "the round 1x1 plate's stud is solid (as the part): no bar goes into it");
        put(level, "4589", 2, ox + 1150, gy, cz + 75, 0);
        BrickWorld.Placed cone = placedAt(level, ox + 1150, gy, cz + 75);
        Connect.Spot coneBar = cone == null ? null : fit(level, cone, Direction.UP, "87994", 0, 0, new Vector3d(ox + 1150, gy + 28, cz + 75));
        check(coneBar != null && Math.abs(coneBar.y() - gy) < 0.01, "a bar goes right through a 1x1 cone to its foot" + (coneBar != null ? " " + coneBar : ""));
        // Taking aims through every cell on the way: a bar standing beside another, aimed at past the first one's cell.
        BrickWorld.Placed coneBarP = coneBar == null ? null : placedAt(level, coneBar.x(), coneBar.y(), coneBar.z(), "87994");
        PieceRay.Hit aimed = coneBarP == null ? null : PieceRay.along(level, new net.minecraft.world.phys.Vec3((ox + 1150) / L, (gy + 40) / L, (cz + 75 + 60) / L),
                new net.minecraft.world.phys.Vec3((ox + 1150) / L, (gy + 40) / L, (cz + 75 - 60) / L), null);
        check(aimed != null && aimed.piece() == coneBarP.piece(), "a bar is found by aiming at it (thin as it is)"
                + (coneBarP == null ? " (no bar)" : aimed == null ? " (nothing)" : " (" + aimed.piece().shape().key() + ")"));
        // The Build Lifter: a 2x4 plate with a 1x2 brick on it, a 1x1 brick beside it (not joined); lift the plate's
        // build, set it down on a 2x4 brick elsewhere.
        put(level, "3020", 4, ox + 1250, gy, cz + 75, 0);
        check(put(level, "3004", 1, ox + 1230, gy + 8, cz + 65, 0), "the test build's 1x2 brick goes on the plate's studs");
        put(level, "3005", 14, ox + 1300, gy, cz + 75, 0);
        BrickWorld.Placed sub = placedAt(level, ox + 1250, gy, cz + 75, "3020");
        List<BrickWorld.Placed> group = sub == null ? List.of() : dev.studworks.brick.Assembly.connected(level, sub);
        check(group.size() == 2, "the lifter finds the plate and the brick on it, not the brick beside it (" + group.size() + ")");
        dev.studworks.brick.Assembly lifted = group.isEmpty() ? null : dev.studworks.brick.Assembly.of(group);
        for (BrickWorld.Placed g : group) {
            if (((Object) level.getBlockEntity(g.cell())) instanceof dev.studworks.brick.BrickCellBlockEntity owner) {
                BrickWorld.remove(level, g.cell(), owner.pieces().indexOf(g.piece()));
            }
        }
        check(put(level, "3001", 15, ox + 1400, gy, cz + 75, 1), "the lifter test's base (a 2x4 brick turned a quarter) is placed");
        put(level, "3001", 2, 44 * L, gy, -9.35 * L, 0);       // (under the lifter view's aim)
        BrickWorld.Placed base = placedAt(level, ox + 1400, gy, cz + 75, "3001");
        boolean setDown = false;
        StringBuilder whySet = new StringBuilder(lifted == null ? " (nothing lifted)" : base == null ? " (no base)" : "");
        if (lifted != null && base != null) {
            for (Connect.Spot sp : Connect.onto(level, base, Direction.UP, Moulds.get(dev.studworks.legacy.J21.first(lifted.parts()).mould()), 0, new Vector3d(ox + 1400, gy + 24, cz + 75))) {
                var at = BrickWorld.at(dev.studworks.legacy.J21.first(lifted.parts()).mould(), 4, sp.x(), sp.y(), sp.z(), sp.turn(), Piece.DEFAULT_SCALE);
                var whole = lifted.place(0, at);
                for (var w : whole) {
                    whySet.append(' ').append(Moulds.get(w.piece().mould()).part()).append(':').append(BrickWorld.blocked(level, w.owned()));
                }
                if (BrickWorld.placeAll(level, whole)) {
                    setDown = placedAt(level, sp.x(), sp.y(), sp.z(), "3020") != null && whole.size() == 2
                            && BrickWorld.piecesIn(level, whole.get(1).owned().cell()).stream().anyMatch(q -> q.piece().mould() == Moulds.byPart("3004"));
                    pieceCount += 2;
                    break;
                }
            }
        }
        check(setDown, "the lifted build goes down on a 2x4 brick, turned to fit, the 1x2 brick still on its plate" + (setDown ? "" : whySet.toString()));
        // A big build (700 plates in a column, past the old limit): lifted whole, its lowest piece first, set down elsewhere.
        int tall = 700;
        for (int i = 0; i < tall; i++) {
            put(level, "3023", i % 40, ox + 1470, gy + i * 8, cz + 75, 0);
        }
        BrickWorld.Placed mid = placedAt(level, ox + 1470, gy + 350 * 8, cz + 75, "3023");
        long t0 = System.nanoTime();
        List<BrickWorld.Placed> column = mid == null ? List.of() : dev.studworks.brick.Assembly.connected(level, mid);
        dev.studworks.brick.Assembly big = column.isEmpty() ? null : dev.studworks.brick.Assembly.of(column);
        long t1 = System.nanoTime();
        boolean lowestFirst = big != null && Math.abs(dev.studworks.legacy.J21.first(big.parts()).y() - (-350 * 8)) < 0.01;
        check(column.size() == tall && lowestFirst, "a build of " + tall + " pieces is lifted whole (" + column.size() + "), its lowest piece first ("
                + (big == null ? "-" : dev.studworks.legacy.J21.first(big.parts()).y()) + "), found in " + (t1 - t0) / 1_000_000 + " ms");
        boolean bigDown = false;
        if (big != null) {
            for (BrickWorld.Placed g : column) {
                if (((Object) level.getBlockEntity(g.cell())) instanceof dev.studworks.brick.BrickCellBlockEntity owner) {
                    BrickWorld.remove(level, g.cell(), owner.pieces().indexOf(g.piece()));
                }
            }
            long t2 = System.nanoTime();
            var at = BrickWorld.at(dev.studworks.legacy.J21.first(big.parts()).mould(), 0, ox + 1530, gy, cz + 75, new org.joml.Quaternionf(), Piece.DEFAULT_SCALE);
            bigDown = BrickWorld.placeAll(level, big.place(0, at));
            pieceCount += bigDown ? tall : 0;
            Studworks.LOGGER.info("Lab timing: setting down a {}-piece build took {} ms", tall, (System.nanoTime() - t2) / 1_000_000);
        }
        check(bigDown, "the " + tall + "-piece build goes down on the ground by its lowest piece");
        // The creative Build Copier: the same tool, copying (one build, set down again and again).
        var copierStack = new net.minecraft.world.item.ItemStack(dev.studworks.registry.SWRegistry.BUILD_COPIER.get());
        var lifterStack = new net.minecraft.world.item.ItemStack(dev.studworks.registry.SWRegistry.BUILD_LIFTER.get());
        boolean twice = false;
        if (lifted != null) {
            var one = BrickWorld.at(dev.studworks.legacy.J21.first(lifted.parts()).mould(), 4, ox + 1600, gy, cz + 75, new org.joml.Quaternionf(), Piece.DEFAULT_SCALE);
            var two = BrickWorld.at(dev.studworks.legacy.J21.first(lifted.parts()).mould(), 4, ox + 1700, gy, cz + 75, new org.joml.Quaternionf(), Piece.DEFAULT_SCALE);
            twice = BrickWorld.placeAll(level, lifted.place(0, one)) && BrickWorld.placeAll(level, lifted.place(0, two));
        }
        // The user's stuck pair, as their save had it (2026-12-21): a 4L bar standing on the ground turned half round, a 1x1
        // clip plate on it turned upright; both alone in one cell (here moved to x 53, z -12 so the take views can aim).
        {
            BlockPos c = new BlockPos(53, Mth.floor(gy / L), -12);
            Piece bar = new Piece(Moulds.byPart("30374"), 0, 10, (float) (gy - c.getY() * L), 50, 0, 1, 0, 0, Piece.DEFAULT_SCALE);
            Piece clip = new Piece(Moulds.byPart("61252"), 2, 4, (float) (gy - c.getY() * L) + 66, 68, 0.70710677f, 0.70710677f, 0, 0, Piece.DEFAULT_SCALE);
            check(BrickWorld.place(level, new BrickWorld.Placed(c, bar)), "the user's bar goes down as their save had it");
            String clipWhy = BrickWorld.blocked(level, new BrickWorld.Placed(c, clip).owned());
            check(clipWhy == null && BrickWorld.place(level, new BrickWorld.Placed(c, clip)), "the user's clip goes on it as their save had it (" + clipWhy + ")");
        }
        // Hinges and turntables (x about 56 to 60): a click hinge pair straight and upright, a hinge brick top on its base, a
        // turntable top on its base turned 30 degrees; two single fingers don't pair.
        {
            double hx = 56 * L, hz = cz + 75, hy = gy + 3 * L;     // (the click hinges in the air, clear of the showcase rows)
            put(level, "44302a", 4, hx, hy, hz, 0);
            BrickWorld.Placed two = placedAt(level, hx, hy, hz, "44302a");
            Connect.Spot one = two == null ? null : fit(level, two, Direction.NORTH, "44301b", 1, 0, new Vector3d(hx, hy + 6, hz - 28.5));
            BrickWorld.Placed oneP = one == null ? null : placedAt(level, one.x(), one.y(), one.z(), "44301b");
            boolean straight = oneP != null && oneP.piece().upright() && Math.abs(one.y() - hy) < 0.01 && Math.abs(one.z() - (hz - 57)) < 0.01;
            check(straight, "a 1-finger hinge plate goes on a 2-finger one end to end, straight and upright"
                    + (one == null ? why(level, two, Direction.NORTH, "44301b", 0, new Vector3d(hx, hy + 6, hz - 28.5)) : " " + one));
            boolean singles = false;
            BrickWorld.Placed oneFinger = oneP;
            if (oneFinger != null) {
                for (Connect.Spot sp : Connect.onto(level, oneFinger, Direction.NORTH, Moulds.get(Moulds.byPart("44301b")), 0, new Vector3d(hx, hy + 6, hz - 85.5))) {
                    singles |= BrickWorld.blocked(level, spotPlaced("44301b", 2, sp).owned()) == null;
                }
            }
            check(!singles, "two single-finger hinge plates don't pair");
            put(level, "3937", 15, hx + 80, gy, hz, 0);
            BrickWorld.Placed hBase = placedAt(level, hx + 80, gy, hz, "3937");
            Connect.Spot hTop = hBase == null ? null : fit(level, hBase, Direction.UP, "3938", 14, 0, new Vector3d(hx + 80, gy + 22, hz));
            check(hTop != null && Math.abs(hTop.y() - (gy + 22)) < 0.01, "a hinge brick top goes on its base, flush on it, its pins in the base's sockets" + (hTop == null
                    ? why(level, hBase, Direction.UP, "3938", 0, new Vector3d(hx + 80, gy + 22, hz)) : " " + hTop));
            Connect.Spot tilted = null;
            if (hTop != null) {
                BrickWorld.Placed topP = placedAt(level, hTop.x(), hTop.y(), hTop.z(), "3938");
                if (topP != null && ((Object) level.getBlockEntity(topP.cell())) instanceof dev.studworks.brick.BrickCellBlockEntity owner) {
                    BrickWorld.remove(level, topP.cell(), owner.pieces().indexOf(topP.piece()));
                }
                boolean intoWall = false;
                for (Connect.Spot sp : Connect.onto(level, hBase, Direction.UP, Moulds.get(Moulds.byPart("3938")), Math.toRadians(-60), new Vector3d(hx + 80, gy + 22, hz))) {
                    intoWall |= BrickWorld.blocked(level, spotPlaced("3938", 14, sp).owned()) == null;
                }
                check(!intoWall, "the hinge brick top can't swing back through its base's wall");
                tilted = fit(level, hBase, Direction.UP, "3938", 14, Math.toRadians(45), new Vector3d(hx + 80, gy + 22, hz));
            }
            // Turning by hand (an empty hand's right-click): the swung top turns 15 more; a turntable top turns; a brick on studs doesn't.
            if (tilted != null) {
                BrickWorld.Placed swung = placedAt(level, tilted.x(), tilted.y(), tilted.z(), "3938");
                String whySwing = swung == null ? "missing" : dev.studworks.network.SWNetwork.turn(level, swung, Math.toRadians(15));
                check(whySwing == null, "turning by hand swings the hinge brick top 15 degrees more (" + whySwing + ")");
            }
            if (tilted != null) {
                // A piece goes on the swung top's studs (its faces lie between the world's six).
                BrickWorld.Placed swungTop = null;
                for (BlockPos c : BrickWorld.cells(hBase.box().inflate(0.5))) {
                    for (BrickWorld.Placed q : BrickWorld.piecesIn(level, c)) {
                        if (q.piece().mould() == Moulds.byPart("3938")) {
                            swungTop = q;                     // (wherever the turns before left it)
                        }
                    }
                }
                Connect.Spot onTop = null;
                if (swungTop != null) {
                    Vector3d topUp = new Vector3d(0, 1, 0);
                    new org.joml.Quaterniond(swungTop.piece().qx(), swungTop.piece().qy(), swungTop.piece().qz(), swungTop.piece().qw()).transform(topUp);
                    int lpb = swungTop.piece().lduPerBlock();
                    Vector3d topAt = new Vector3d(swungTop.cell().getX() * (double) lpb + swungTop.piece().x(), swungTop.cell().getY() * (double) lpb + swungTop.piece().y(),
                            swungTop.cell().getZ() * (double) lpb + swungTop.piece().z()).add(new Vector3d(topUp).mul(4));
                    for (Connect.Spot sp : Connect.onto(level, swungTop, topUp, Moulds.get(Moulds.byPart("3023")), 0, topAt, -1)) {
                        if (putSpot(level, "3023", 3, sp)) {
                            onTop = sp;
                            break;
                        }
                    }
                }
                check(onTop != null, "a 1x2 plate goes on the studs of the swung hinge brick top");
                // Turning by the plate on it swings the hinge back, the plate riding along; forward it soon stops (a turn
                // short of where it would meet itself), never going round.
                if (onTop != null && swungTop != null) {
                    BrickWorld.Placed rider = placedAt(level, onTop.x(), onTop.y(), onTop.z(), "3023");
                    String back = rider == null ? "no plate" : dev.studworks.network.SWNetwork.turn(level, swungTop, Math.toRadians(-15));
                    BrickWorld.Placed riderAfter = placedAt(level, onTop.x(), onTop.y(), onTop.z(), "3023");
                    check(back == null && riderAfter == null, "the swung top swings back 15 degrees by hand, the plate on it riding along (" + back + ")");
                    int turns = 0;
                    BrickWorld.Placed now = null;
                    while (turns < 24) {
                        now = null;
                        for (BlockPos c : BrickWorld.cells(hBase.box().inflate(0.5))) {
                            for (BrickWorld.Placed q : BrickWorld.piecesIn(level, c)) {
                                if (q.piece().mould() == Moulds.byPart("3938")) {
                                    now = q;
                                }
                            }
                        }
                        if (now == null || dev.studworks.network.SWNetwork.turn(level, now, Math.toRadians(15)) != null) {
                            break;
                        }
                        turns++;
                    }
                    check(now != null && turns < 24, "swinging on, the hinge brick top stops before going round (" + turns + " more turns)");
                }
            }
            check(tilted != null, "the hinge brick top swings 45 degrees on its pin"
                    + (tilted == null ? why(level, hBase, Direction.UP, "3938", Math.toRadians(45), new Vector3d(hx + 80, gy + 22, hz)) : ""));
            put(level, "3680", 1, hx + 160, gy, hz, 0);
            BrickWorld.Placed turnBase = placedAt(level, hx + 160, gy, hz, "3680");
            Connect.Spot turnTop = turnBase == null ? null : fit(level, turnBase, Direction.UP, "3679", 4, Math.toRadians(30), new Vector3d(hx + 160, gy + 8, hz));
            if (turnTop != null) {
                BrickWorld.Placed tp = placedAt(level, turnTop.x(), turnTop.y(), turnTop.z(), "3679");
                Connect.Spot rider = tp == null ? null : fit(level, tp, Direction.UP, "3003", 2, 0, new Vector3d(hx + 160, gy + 8, hz));
                BrickWorld.Placed before = rider == null ? null : placedAt(level, rider.x(), rider.y(), rider.z(), "3003");
                double yaw0 = before == null ? 0 : Math.toDegrees(before.piece().yaw());
                String whyTurn = tp == null || before == null ? "nothing to turn" : dev.studworks.network.SWNetwork.turn(level, tp, Math.toRadians(15));
                BrickWorld.Placed after = rider == null ? null : placedAt(level, rider.x(), rider.y(), rider.z(), "3003");
                double turned = after == null ? 0 : Math.toDegrees(after.piece().yaw()) - yaw0;
                check(whyTurn == null && after != null && Math.abs(Math.abs(turned) - 15) < 0.5,
                        "turning the turntable top by hand takes the 2x2 brick on it round too, 15 degrees (" + whyTurn + ", " + turned + ")");
                put(level, "3005", 5, hx + 240, gy, hz, 0);
                put(level, "3005", 6, hx + 240, gy + 24, hz, 0);
                BrickWorld.Placed stacked = placedAt(level, hx + 240, gy + 24, hz, "3005");
                check(stacked != null && "none".equals(dev.studworks.network.SWNetwork.turn(level, stacked, Math.toRadians(15))),
                        "a brick on studs doesn't turn by hand");
            }
            check(turnTop != null && Math.abs(turnTop.y() - (gy + 4)) < 0.01, "a turntable top goes on its base, turned 30 degrees" + (turnTop == null
                    ? why(level, turnBase, Direction.UP, "3679", Math.toRadians(30), new Vector3d(hx + 160, gy + 8, hz)) : " " + turnTop));
        }
        // The next batch (2026-12-21): a half pin in a Technic hole with a plate on its stud end; an arch over two bricks;
        // a bar in the flower plate's open stud.
        {
            double bx = 62 * L, bz = cz + 75, by = gy + 3 * L;
            put(level, "3700", 1, bx, by, bz, 0);
            BrickWorld.Placed tbk = placedAt(level, bx, by, bz, "3700");
            Connect.Spot half = tbk == null ? null : fit(level, tbk, Direction.SOUTH, "4274", 4, 0, new Vector3d(bx, by + 14, bz + 11));
            check(half != null, "a half pin goes into a Technic brick's hole" + (half == null ? why(level, tbk, Direction.SOUTH, "4274", 0, new Vector3d(bx, by + 14, bz + 11)) : ""));
            BrickWorld.Placed halfP = half == null ? null : placedAt(level, half.x(), half.y(), half.z(), "4274");
            Connect.Spot onEnd = null;
            if (halfP != null) {
                for (Direction d : Direction.values()) {
                    for (Connect.Spot sp : Connect.onto(level, halfP, d, Moulds.get(Moulds.byPart("3024")), 0, new Vector3d(bx, by + 14, bz + 30))) {
                        if (onEnd == null && putSpot(level, "3024", 14, sp)) {
                            onEnd = sp;
                        }
                    }
                }
            }
            check(onEnd != null, "a 1x1 plate goes on the half pin's stud end");
            put(level, "3005", 2, bx + 100, by, bz, 0);
            put(level, "3005", 2, bx + 160, by, bz, 0);
            check(put(level, "3659", 4, bx + 130, by + 24, bz, 1), "a 1x4 arch goes over two 1x1 bricks, its legs on their studs");
            put(level, "24866", 13, bx + 220, by, bz, 0);
            BrickWorld.Placed fl = placedAt(level, bx + 220, by, bz, "24866");
            Connect.Spot stem = fl == null ? null : fit(level, fl, Direction.UP, "87994", 10, 0, new Vector3d(bx + 220, by + 12, bz));
            check(stem != null, "a bar goes into the flower plate's open stud" + (stem == null ? why(level, fl, Direction.UP, "87994", 0, new Vector3d(bx + 220, by + 12, bz)) : ""));
        }
        // Decorative parts (2026-12-21): laid out to look at, and a few joints: leaves on a stud, a gem's peg in an open
        // stud, a flag's clips on an antenna, a carrot top in a carrot.
        {
            double dx = 66 * L, dz = -13 * L, dDeep = 0;
            for (String part : List.of("32607", "33291", "2423", "2417", "30176", "4495b", "30153", "30385", "33320", "33051", "95343", "2489", "3829c01", "3957b", "53451", "87747", "6126b", "37775", "33183", "33172", "22667", "37695", "24855", "93160", "89522", "33085", "64648", "11055", "44676")) {
                float[] b = Moulds.get(Moulds.byPart(part)).bounds();
                if (dx + (b[3] - b[0]) > 72 * L) {
                    dx = 66 * L;
                    dz -= dDeep + 20;
                    dDeep = 0;
                }
                put(level, part, 1 + (int) (dx / 37) % 30, dx - b[0], gy - b[1], dz - b[5], 0);
                dx += (b[3] - b[0]) + 16;
                dDeep = Math.max(dDeep, b[5] - b[2]);
            }
            double ex = 66 * L, ez = -11 * L, ey = gy;
            put(level, "3024", 2, ex + 10, ey, ez, 0);
            BrickWorld.Placed lp = placedAt(level, ex + 10, ey, ez, "3024");
            check(lp != null && fit(level, lp, Direction.UP, "2423", 10, 0, new Vector3d(ex + 10, ey + 8, ez)) != null,
                    "plant leaves go on a stud" + (lp == null ? "" : why(level, lp, Direction.UP, "2423", 0, new Vector3d(ex + 10, ey + 8, ez))));
            put(level, "24866", 13, ex + 130, ey, ez, 0);
            BrickWorld.Placed flw = placedAt(level, ex + 130, ey, ez, "24866");
            check(flw != null && fit(level, flw, Direction.UP, "30153", 41, 0, new Vector3d(ex + 130, ey + 12, ez)) != null,
                    "a gem's peg goes into an open stud" + (flw == null ? "" : why(level, flw, Direction.UP, "30153", 0, new Vector3d(ex + 130, ey + 12, ez))));
            put(level, "3957b", 0, ex + 210, ey, ez, 0);
            BrickWorld.Placed mast = placedAt(level, ex + 210, ey, ez, "3957b");
            Connect.Spot flg = mast == null ? null : fit(level, mast, Direction.SOUTH, "11055", 4, 0, new Vector3d(ex + 210, ey + 60, ez + 6));
            check(flg != null, "a flg's clips go onto an antenna" + (flg == null ? why(level, mast, Direction.SOUTH, "11055", 0, new Vector3d(ex + 210, ey + 60, ez + 6)) : ""));
            // After the user's look: a flag turns about its bar (R) and goes either way up (V), its clips' middle where
            // aimed; a flame faces four ways (V); an axle stands in the barrel's floor hole; a flower stem's peg sinks no
            // collar into an open stud.
            put(level, "3957b", 0, ex + 400, ey, ez, 0);
            BrickWorld.Placed mast2 = placedAt(level, ex + 400, ey, ez, "3957b");
            int flagWays = 0;
            boolean flagMid = true;
            if (mast2 != null) {
                for (int deg : new int[] {0, 90, 180, 270}) {
                    for (int an = 0; an < 2; an++) {
                        for (Connect.Spot sp : Connect.onto(level, mast2, Direction.SOUTH, Moulds.get(Moulds.byPart("11055")), Math.toRadians(deg), new Vector3d(ex + 400, ey + 50, ez + 6), an)) {
                            if (BrickWorld.blocked(level, spotPlaced("11055", 0, sp).owned()) == null) {
                                flagWays++;
                                flagMid &= Math.abs(sp.y() - ey - (an == 0 ? 30 : 70)) < 0.6;   // (its clips' middle, 20 up it, at 50)
                            }
                        }
                    }
                }
            }
            check(Connect.anchorCount(Moulds.get(Moulds.byPart("11055"))) == 2 && flagWays == 8 && flagMid && "up".equals(Connect.wayKind(Moulds.get(Moulds.byPart("11055")))),
                    "a flag on a bar: four ways round, either way up, its clips' middle where aimed (" + flagWays + " of 8" + (flagMid ? "" : ", off the aim") + ")");
            put(level, "24866", 13, ex + 480, ey, ez, 0);
            BrickWorld.Placed fl2 = placedAt(level, ex + 480, ey, ez, "24866");
            java.util.Set<String> faces = new java.util.HashSet<>();
            if (fl2 != null) {
                for (int an = 0; an < 4; an++) {
                    for (Connect.Spot sp : Connect.onto(level, fl2, Direction.UP, Moulds.get(Moulds.byPart("6126b")), 0, new Vector3d(ex + 480, ey + 12, ez), an)) {
                        if (BrickWorld.blocked(level, spotPlaced("6126b", 0, sp).owned()) == null) {
                            org.joml.Vector3f f = sp.turn().transform(new org.joml.Vector3f(1, 0, 0));
                            faces.add(Math.round(f.x) + "," + Math.round(f.y) + "," + Math.round(f.z));
                        }
                    }
                }
            }
            check(faces.size() == 4 && Connect.anchorCount(Moulds.get(Moulds.byPart("6126b"))) == 4 && "face".equals(Connect.wayKind(Moulds.get(Moulds.byPart("6126b")))),
                    "a flame in an open stud faces four ways with V (" + faces + ")");
            // A flame's peg in a clip, either way round (V).
            double cy2 = ey + 4 * L;                            // (in the air, clear of the rows)
            put(level, "61252", 2, ex + 720, cy2, ez, 0);
            BrickWorld.Placed clp = placedAt(level, ex + 720, cy2, ez, "61252");
            java.util.Set<String> flameWays = new java.util.HashSet<>();
            String flameWhy = "";
            dev.studworks.brick.Mould.Grip cg = Moulds.get(Moulds.byPart("61252")).grips().stream().filter(g -> g.kind() == dev.studworks.brick.Mould.GripKind.CLIP).findFirst().orElse(null);
            Vector3d clipAt = cg == null ? new Vector3d(ex + 720, cy2, ez) : new Vector3d(ex + 720 + cg.x(), cy2 + cg.y(), ez + cg.z());
            if (clp != null) {
                for (Direction d : Direction.values()) {
                    for (int an = 0; an < Connect.anchorCount(Moulds.get(Moulds.byPart("6126b"))); an++) {
                        for (Connect.Spot sp : Connect.onto(level, clp, d, Moulds.get(Moulds.byPart("6126b")), 0, clipAt, an)) {
                            String fWhy = BrickWorld.blocked(level, spotPlaced("6126b", 0, sp).owned());
                            if (fWhy == null) {
                                org.joml.Vector3f f = sp.turn().transform(new org.joml.Vector3f(0, 0, 1));
                                flameWays.add(Math.round(f.x) + "," + Math.round(f.y) + "," + Math.round(f.z));
                            } else if (flameWhy.length() < 300) {
                                flameWhy += " [" + fWhy + "]";
                            }
                        }
                    }
                }
            }
            check(flameWays.size() >= 2, "a flame's peg goes in a clip either way round (" + flameWays + flameWhy + (clp == null ? " no clip plate" : "") + " clip " + cg + ")");
            put(level, "2489", 7, ex + 560, ey, ez, 0);
            BrickWorld.Placed brl = placedAt(level, ex + 560, ey, ez, "2489");
            Connect.Spot ax = brl == null ? null : fit(level, brl, Direction.UP, "3705", 0, 0, new Vector3d(ex + 560, ey + 8, ez));
            check(ax != null, "an axle stands in the barrel's floor hole" + (ax == null && brl != null ? why(level, brl, Direction.UP, "3705", 0, new Vector3d(ex + 560, ey + 8, ez)) : ""));
            put(level, "4495b", 9, ex + 640, ey, ez, 0);
            BrickWorld.Placed wf = placedAt(level, ex + 640, ey, ez, "4495b");
            Connect.Spot stem2 = wf == null ? null : fit(level, wf, Direction.UP, "24855", 10, 0, new Vector3d(ex + 640, ey + 28, ez));
            check(stem2 != null && Math.abs(stem2.y() - ey - (24 + 4 - 8)) < 0.6, "a flower stem's peg goes into an open stud to its collar"
                    + (stem2 == null ? (wf == null ? "" : why(level, wf, Direction.UP, "24855", 0, new Vector3d(ex + 640, ey + 28, ez))) : " (at " + (stem2.y() - ey) + ")"));
            put(level, "33172", 25, ex + 300, ey, ez, 0);
            BrickWorld.Placed crt = placedAt(level, ex + 300, ey, ez, "33172");
            check(crt != null && fit(level, crt, Direction.UP, "33183", 2, 0, new Vector3d(ex + 300, ey + 48, ez)) != null,
                    "a carrot top goes into a carrot" + (crt == null ? " (no carrot)" : why(level, crt, Direction.UP, "33183", 0, new Vector3d(ex + 300, ey + 48, ez))));
        }
        // Undersides of pieces with holes, seen from below (the user saw gaps under holes, 2026-12-22), and a spider on a crab.
        put(level, "3738", Palette.byLdraw(14), 80 * L, gy + 3 * L, -9 * L, 0);
        put(level, "3709b", Palette.byLdraw(14), 80 * L, gy + 3 * L, -9 * L - 60, 0);
        put(level, "2817", Palette.byLdraw(14), 80 * L + 120, gy + 3 * L, -9 * L - 60, 0);
        put(level, "3941", Palette.byLdraw(14), 80 * L - 140, gy + 3 * L, -9 * L - 60, 0);
        put(level, "4032", Palette.byLdraw(14), 80 * L - 140, gy + 3 * L, -9 * L, 0);
        put(level, "3700", Palette.byLdraw(14), 80 * L + 120, gy + 3 * L, -9 * L, 0);
        put(level, "4032", Palette.byLdraw(14), 82 * L - 30, gy, -9 * L, 0);
        put(level, "3941", Palette.byLdraw(14), 82 * L + 30, gy, -9 * L, 0);
        put(level, "33121", 1, 84 * L, gy, -9 * L, 0);
        BrickWorld.Placed crab = placedAt(level, 84 * L, gy, -9 * L, "33121");
        Connect.Spot spd = crab == null ? null : fit(level, crab, Direction.UP, "30238", 2, 0, new Vector3d(84 * L, gy + 20, -9 * L));
        check(spd != null, "a spider goes onto a crab's stud" + (crab == null ? " (no crab)" : spd == null ? why(level, crab, Direction.UP, "30238", 0, new Vector3d(84 * L, gy + 20, -9 * L)) : ""));
        put(level, "26604", 1, 74 * L, gy + 104, -9 * L, 0);             // (the 1x1 with studs on two sides, close up at eye height, and turned)
        put(level, "26604", 1, 74 * L - 40, gy + 104, -9 * L, 2);
        // See-through colours (2026-12-21): each colour as a 2x4 brick with a 1x2 slope and a round plate on it, in
        // front of a white wall, and a white plate under each (to see the colour through).
        {
            double tx0 = 76 * L, tz0 = -11 * L;
            int white = Palette.byLdraw(15);
            for (int i = 0; i < 6; i++) {
                put(level, "3001", white, tx0 - 20 + i * 100, gy, tz0 - 60, 0);
                put(level, "3001", white, tx0 - 20 + i * 100, gy + 24, tz0 - 60, 0);
                put(level, "3001", white, tx0 - 20 + i * 100, gy + 48, tz0 - 60, 0);
            }
            int k = 0;
            for (Palette.Colour c : Palette.ALL) {
                if (!c.transparent()) {
                    continue;
                }
                int ci = Palette.ALL.indexOf(c);
                double px = tx0 + k * 60;
                put(level, "3001", ci, px, gy, tz0, 1);
                put(level, "3040b", ci, px - 10, gy + 24, tz0 - 10, 0);
                put(level, "4073", ci, px + 10, gy + 24, tz0 + 30, 0);
                put(level, "3024", ci, px - 10, gy + 24, tz0 + 30, 0);
                k++;
            }
        }
        // Every pin and axle, every way (each segment in the hole, either way round), into every Technic hole of every
        // piece, from either side: each must fit, but a round segment in an axle hole (after the user's look,
        // 2026-12-21: the axle 3 with stud missed some).
        {
            StringBuilder swBad = new StringBuilder();
            java.util.Map<String, Integer> swByPart = new java.util.TreeMap<>();
            java.util.Set<String> meshHoles = new java.util.TreeSet<>(), meshHoleOk = new java.util.HashSet<>();
            java.util.Map<String, String> meshWhy = new java.util.HashMap<>();
            int swTried = 0, swFails = 0, swAt = 0;
            for (int ti = 0; ti < Moulds.ALL.size(); ti++) {
                dev.studworks.brick.Mould tm = Moulds.get(ti);
                if (tm.pinHoles().isEmpty()) {
                    continue;
                }
                double px = (90 + 8 * (swAt % 6)) * L, pz = (-11 - 8 * (swAt / 6)) * L, py = gy + 8 * L;
                swAt++;
                put(level, tm.part(), 0, px, py, pz, 0);
                BrickWorld.Placed tgt = placedAt(level, px, py, pz, tm.part());
                if (tgt == null) {
                    swBad.append(" [").append(tm.part()).append(" not placed]");
                    swFails++;
                    continue;
                }
                boolean meshTarget = dev.studworks.brick.Meshes.of(tm.key()) != null;
                for (dev.studworks.brick.Mould.Joint hj : tm.pinHoles()) {
                    if (meshTarget) {
                        String hk = tm.part() + " " + String.format("%.0f,%.0f,%.0f", hj.x(), hj.y(), hj.z());
                        meshHoles.add(hk + " axle");
                        if (!hj.cross()) {
                            meshHoles.add(hk + " pin");
                        }
                    }
                    for (int sg : new int[] {1, -1}) {
                        Direction fc = Direction.getNearest(hj.ax() * sg, hj.ay() * sg, hj.az() * sg);
                        double reach = hj.len() / 2 + 1;
                        Vector3d am = new Vector3d(px + hj.x() + hj.ax() * reach * sg, py + hj.y() + hj.ay() * reach * sg, pz + hj.z() + hj.az() * reach * sg);
                        boolean inside = true;                  // (a hole's end inside the piece, as between a joiner's halves: no way in there;
                        for (int out = 0; out <= (meshTarget ? 12 : 0) && inside; out += 4) {   // a mouth behind a collar or in a ball is one)
                            boolean in = false;
                            for (float[] bx : tm.boxes()) {
                                double lx = am.x - px + hj.ax() * sg * out, ly = am.y - py + hj.ay() * sg * out, lz = am.z - pz + hj.az() * sg * out;
                                in |= lx > bx[0] + 0.5 && lx < bx[3] - 0.5 && ly > bx[1] + 0.5 && ly < bx[4] - 0.5 && lz > bx[2] + 0.5 && lz < bx[5] - 0.5;
                            }
                            inside = in;
                        }
                        if (inside) {
                            continue;
                        }
                        // A blind hole (its far end inside the piece, as an angle connector's axle hole): no shaft goes
                        // through, so each pin or axle must fit only some way.
                        Vector3d far = new Vector3d(px + hj.x() - hj.ax() * reach * sg, py + hj.y() - hj.ay() * reach * sg, pz + hj.z() - hj.az() * reach * sg);
                        boolean blind = false;
                        for (float[] bx : tm.boxes()) {
                            double lx = far.x - px, ly = far.y - py, lz = far.z - pz;
                            blind |= lx > bx[0] + 0.5 && lx < bx[3] - 0.5 && ly > bx[1] + 0.5 && ly < bx[4] - 0.5 && lz > bx[2] + 0.5 && lz < bx[5] - 0.5;
                        }
                        for (int mi2 = 0; mi2 < Moulds.ALL.size(); mi2++) {
                            dev.studworks.brick.Mould sm = Moulds.get(mi2);
                            if (sm.shafts().isEmpty() || !dev.studworks.brick.MouldShapes.byHand(sm.key()) || meshTarget && !SHAFT_REFS.contains(sm.part())) {
                                continue;                       // (a shaft read from its file: into the reference holes, further down; a hole read from
                            }                                   // its file: the reference shafts, which are what the count below asks of it)
                            List<int[]> ways = Connect.shaftWays(sm);
                            int blindFits = 0, blindTried = 0;
                            for (int an = 0; an < ways.size() + sm.allStuds().size(); an++) {
                                if (an < ways.size() ? hj.cross() && !sm.shafts().get(ways.get(an)[0]).cross() : hj.cross()) {
                                    continue;                   // (a pin's round segment, or a stud, in an axle hole)
                                }
                                swTried++;
                                List<Connect.Spot> sps = Connect.onto(level, tgt, fc, sm, 0, am, an);
                                String w2 = sps.isEmpty() ? "no place" : BrickWorld.blocked(level, spotPlaced(sm.part(), 0, dev.studworks.legacy.J21.first(sps)).owned());
                                // a part drawn from its file (a panel's tab, a wing, a blind hole): each hole must take a pin or an
                                // axle some way, from some side; some ways meet its own curved shape, as on the real part
                                // (and a round one an axle too: an axle turns freely in a round hole, as the user found
                                // missing on the 2x8 Technic plate, 2026-12-22)
                                if (meshTarget && w2 == null && sm.part().equals("2780")) {
                                    meshHoleOk.add(tm.part() + " " + String.format("%.0f,%.0f,%.0f", hj.x(), hj.y(), hj.z()) + " pin");
                                }
                                if (meshTarget && w2 == null && sm.part().equals("3705")) {
                                    meshHoleOk.add(tm.part() + " " + String.format("%.0f,%.0f,%.0f", hj.x(), hj.y(), hj.z()) + " axle");
                                }
                                if (meshTarget && w2 != null && sm.part().equals("3705")) {
                                    meshWhy.merge(tm.part() + " " + String.format("%.0f,%.0f,%.0f", hj.x(), hj.y(), hj.z()), w2 + "/" + fc + "/" + an, (x1, x2) -> x1.length() < 60 ? x1 + " " + x2 : x1);
                                }
                                if (w2 != null && tm.part().equals("59443") && (sm.part().equals("43093") || sm.part().equals("6587"))) {
                                    w2 = null;                  // (through an axle joiner: a pin half or a stud's flange can't go into its far half, as real)
                                }
                                if (blind) {
                                    blindTried++;
                                    blindFits += w2 == null ? 1 : 0;
                                    continue;
                                }
                                if (meshTarget) {
                                    continue;                   // (counted above)
                                }
                                if (w2 != null) {
                                    swByPart.merge(tm.part() + " (" + w2 + ")", 1, Integer::sum);
                                    swFails++;
                                    if (swBad.length() < 2500) {
                                        swBad.append(" [").append(tm.part()).append(" hole ").append(String.format("%.0f,%.0f,%.0f", hj.x(), hj.y(), hj.z()))
                                                .append(sg > 0 ? "+" : "-").append(' ').append(sm.part()).append(" way ").append(an).append(": ").append(w2).append(']');
                                    }
                                }
                            if (blind && blindTried > 0 && blindFits == 0) {
                                swFails++;
                                if (swBad.length() < 2500) {
                                    swBad.append(" [").append(tm.part()).append(" blind hole: ").append(sm.part()).append(" no way]");
                                }
                            }
                            }
                        }
                    }
                }
            }
            meshHoles.removeAll(meshHoleOk);
            // a hole that opens only into the piece's next one (a horn's second axle hole, a tail's): an axle comes through that
            java.util.List<String> inner = meshHoles.stream().filter(h -> !meshWhy.containsKey(h.substring(0, h.lastIndexOf(' ')))).toList();
            Studworks.LOGGER.info("Lab: Technic holes that open inside their piece only: {}", inner);
            meshHoles.removeAll(inner);
            for (String h : meshHoles) {
                swFails++;
                swByPart.merge(h + " (no way in: " + meshWhy.get(h.substring(0, h.lastIndexOf(' '))) + ")", 1, Integer::sum);
                if (swBad.length() < 2500) {
                    swBad.append(" [").append(h).append(": no way in]");
                }
            }
            StringBuilder byPart = new StringBuilder();
            swByPart.entrySet().stream().sorted((x1, x2) -> x2.getValue() - x1.getValue()).forEach(e -> byPart.append(" {").append(e.getKey()).append(" x").append(e.getValue()).append('}'));
            Studworks.LOGGER.info("Lab: Technic misses by piece:{}", byPart);
            check(swFails == 0, "every pin and axle goes into every Technic hole every way, from either side (" + swFails + " of " + swTried + " fail)" + swBad);
        }
        // Every bar piece (bars, pegs), every way, into every bar hole of every piece, from its open side; and every
        // piece with a bar or handle into every clip, every way: each must fit (the sweep the user asked for, 2026-12-21).
        {
            StringBuilder bBad = new StringBuilder();
            java.util.Map<String, Integer> bPairs = new java.util.TreeMap<>(), clipFit = new java.util.TreeMap<>();
            int bTried = 0, bFails = 0, bAt = 0;
            java.util.Map<String, Integer> newJoint = new java.util.TreeMap<>();
            for (int ti = 0; ti < Moulds.ALL.size(); ti++) {
                dev.studworks.brick.Mould tm = Moulds.get(ti);
                boolean newTarget = ti >= 1011;                 // (the big wave's: straight bars, a peg and a handle)
                List<dev.studworks.brick.Mould.Grip> holes = tm.grips().stream().filter(g -> g.kind() == dev.studworks.brick.Mould.GripKind.HOLE
                        || g.kind() == dev.studworks.brick.Mould.GripKind.THROUGH || g.kind() == dev.studworks.brick.Mould.GripKind.CLIP).toList();
                if (holes.isEmpty()) {
                    continue;
                }
                double px = (270 + 8 * (bAt % 6)) * L, pz = (-11 - 8 * (bAt / 6)) * L, py = gy + 14 * L;   // (its own ground: the Technic rows grow)
                bAt++;
                put(level, tm.part(), 0, px, py, pz, 0);
                BrickWorld.Placed tgt = placedAt(level, px, py, pz, tm.part());
                if (tgt == null) {
                    if (tm.shafts().isEmpty()) {                // (a pin or axle never stands alone in the air)
                        bBad.append(" [").append(tm.part()).append(" not placed: ").append(BrickWorld.blocked(level, BrickWorld.at(ti, 0, px, py, pz, new org.joml.Quaternionf(), Piece.DEFAULT_SCALE).owned())).append(']');
                        bFails++;
                    }
                    continue;
                }
                for (dev.studworks.brick.Mould.Grip g : holes) {
                    boolean clip = g.kind() == dev.studworks.brick.Mould.GripKind.CLIP;
                    Direction fc = Direction.getNearest(g.ax(), g.ay(), g.az());
                    Vector3d am = new Vector3d(px + g.x() + (clip ? 0 : g.ax() * 2), py + g.y() + (clip ? 0 : g.ay() * 2), pz + g.z() + (clip ? 0 : g.az() * 2));
                    for (int mi2 = 0; mi2 < Moulds.ALL.size(); mi2++) {
                        dev.studworks.brick.Mould sm = Moulds.get(mi2);
                        boolean bar = Connect.barPiece(sm);
                        boolean handle = sm.grips().stream().anyMatch(gg -> gg.kind() == dev.studworks.brick.Mould.GripKind.BAR);
                        if (!dev.studworks.brick.MouldShapes.byHand(sm.key()) || newTarget && !BAR_REFS.contains(sm.part()) || (clip ? !handle : !bar || Connect.realEnds(sm).isEmpty())) {
                            continue;                           // (into a hole only a bar with a free end: not a bone's or a handle's middle)
                        }
                        int ways = Connect.anchorCount(sm);
                        for (int an = 0; an < ways; an++) {
                            if (clip && clipFit.getOrDefault(tm.part() + " clip " + sm.part(), 0) > 0) {
                                break;                          // (one way is what is asked)
                            }
                            bTried++;
                            List<Connect.Spot> sps = new java.util.ArrayList<>();
                            for (Direction d : clip ? Direction.values() : new Direction[] {fc}) {
                                for (int deg : clip ? new int[] {0, 90, 180, 270} : new int[] {0}) {     // (in a clip, R turns it about the bar)
                                    sps.addAll(Connect.onto(level, tgt, d, sm, Math.toRadians(deg), am, an));
                                }
                            }
                            String w2 = "no place";
                            for (Connect.Spot sp : sps) {
                                String why3 = BrickWorld.blocked(level, spotPlaced(sm.part(), 0, sp).owned());
                                if (why3 == null) {
                                    w2 = null;
                                    break;
                                }
                                w2 = why3;
                            }
                            if (w2 != null && !clip && tm.part().equals("30360") && (sm.part().equals("24855") || sm.part().equals("37695"))) {
                                w2 = null;                      // (a stem's leaves meet the horizontal cylinder's curve, as real)
                            }
                            if (w2 != null && !clip && java.util.Set.of("18976", "66727", "30294", "4598", "6064").contains(tm.part())
                                    && java.util.Set.of("24855", "30153", "33085", "33183", "37695", "6126b", "87747").contains(sm.part())) {
                                w2 = null;                      // (wave three: a stem's leaves, a banana's curve, a claw, a gem or a flame
                            }                                   // meets a wheel's tyre, a boulder, a seat's back or a bush's leaves, as real)
                            if (w2 != null && !clip && java.util.Set.of("30103", "4595").contains(tm.part())
                                    && java.util.Set.of("24855", "30153", "37775", "6126b", "87747").contains(sm.part())) {
                                w2 = null;                      // (a bat's wings, a brick's side holder: a flower's, gem's or claw's body meets them, as real)
                            }
                            if (w2 != null && !clip && tm.part().equals("15395")) {
                                w2 = null;                      // (its open stud sits in a bowl: a stem's or a claw's body meets the bowl, as real)
                            }
                            if (newTarget) {
                                newJoint.merge(tm.part() + (clip ? " clip " : " hole ") + String.format("%.0f,%.0f,%.0f", g.x(), g.y(), g.z()),
                                        w2 == null && (sm.part().equals("30374") || sm.part().equals("87994") || clip) ? 1 : 0, Integer::sum);
                                continue;                       // (a flower's or a gem's body against the piece is as real: one bar's way in is asked)
                            }
                            if (w2 != null && !clip) {
                                bFails++;
                                bPairs.merge(tm.part() + " hole " + sm.part() + " (" + w2 + ")", 1, Integer::sum);
                            }
                            if (clip) {
                                // In a clip some ways are truly blocked (a handle plate turned back into the clip's plate, a
                                // gem's facets or a stem's leaves against it): each piece must fit at least one way.
                                clipFit.merge(tm.part() + " clip " + sm.part(), w2 == null ? 1 : 0, Integer::sum);
                            }
                        }
                    }
                }
            }
            newJoint.values().removeIf(v -> v > 0);
            newJoint.remove("20612 hole 13,7,-0");              // (a ring's bar tube, its mouth inside the ring: from outside only)
            check(newJoint.isEmpty(), "every clip and bar hole read from a file takes a bar (" + newJoint.size() + " misses)" + newJoint.keySet());
            bPairs.forEach((k, v) -> bBad.append(" [").append(k).append(" x").append(v).append(']'));
            StringBuilder noWay = new StringBuilder();
            clipFit.forEach((k, v) -> {
                if (v == 0) {
                    noWay.append(" [").append(k).append(']');
                }
            });
            Studworks.LOGGER.info("Lab: pieces that fit a clip no way at all:{}", noWay);
            // The known ones are as real: a gem's facets or a stem's leaves against the side clip's plate, a round tile or
            // a claw's blade against the top clip's tile or plate (no turn clears them).
            // Wave three: 12825's top clip as 15712's; a road sign's plate lies 5 behind its clip's bar, so a round tile's disc,
            // a gem, a stem's leaves or a claw at the bar's end meets it however turned.
            check(noWay.toString().equals(" [11476 clip 30153] [11476 clip 37695] [12825 clip 20482] [12825 clip 87747] [15210 clip 37695]"
                    + " [15712 clip 20482] [15712 clip 87747] [30259 clip 20482] [30259 clip 30153] [30259 clip 37695] [30259 clip 87747]"
                    + " [30261 clip 20482] [30261 clip 24855] [30261 clip 30153] [30261 clip 37695] [30261 clip 87747] [44861 clip 87747]"
                    + " [65676 clip 37695]"),
                    "every bar, handle and peg fits a clip some way, but for the known real misses:" + noWay);
            check(bFails == 0, "every bar and peg goes into every bar hole every way (" + bFails + " fail)" + bBad);
        }
        readJoints(level, gy);
        // Studs and stud holes of every piece: a 1x1 plate onto each of its top studs (each piece alone in the air), and
        // every piece with stud holes onto a 6x6 plate (2026-12-22: joints read from the LDraw files are checked so).
        {
            java.util.Map<String, Integer> sBad = new java.util.TreeMap<>();
            int sAt = 0, sTried = 0;
            for (int ti = 0; ti < Moulds.ALL.size(); ti++) {
                dev.studworks.brick.Mould tm = Moulds.get(ti);
                List<dev.studworks.brick.Mould.Stud> tops = tm.allStuds().stream().filter(dev.studworks.brick.Mould.Stud::onTop).toList();
                if (tops.isEmpty() || !tm.shafts().isEmpty()) {
                    continue;
                }
                double px = (140 + 7 * (sAt % 16)) * L, pz = (-11 - 7 * (sAt / 16)) * L, py = gy + 10 * L;   // (7 apart: a 22-long zipline)
                float[] size = tm.bounds();
                if (Math.max(size[3] - size[0], size[5] - size[2]) > 110) {
                    py += (12 + 14 * (sAt % 3 + sAt / 16 % 2 * 3)) * L;    // (long ones each at a height of its own, clear of the next)
                }
                sAt++;
                put(level, tm.part(), 0, px, py, pz, 0);
                BrickWorld.Placed tgt = placedAt(level, px, py, pz, tm.part());
                if (tgt == null) {
                    sBad.merge(tm.part() + " not placed", 1, Integer::sum);
                    continue;
                }
                for (dev.studworks.brick.Mould.Stud st : tops) {
                    sTried++;
                    Vector3d am = new Vector3d(px + st.x(), py + st.y(), pz + st.z());
                    boolean ok = false;
                    for (String plate1 : new String[] {"3024", "6141"}) {   // (or the round plate, where the square one's corners meet something)
                        for (int t8 = 0; t8 < 6 && !ok; t8++) {          // (studs on a diagonal, or a hexagon's: the plate turned to match)
                            double turn = new double[] {0, 45, 30, 60, 15, 75}[t8] * Math.PI / 180;
                            for (Connect.Spot sp : Connect.onto(level, tgt, Direction.UP, Moulds.get(Moulds.byPart(plate1)), turn, am)) {
                                if (Math.abs(sp.x() - am.x) < 0.6 && Math.abs(sp.z() - am.z) < 0.6 && BrickWorld.blocked(level, spotPlaced(plate1, 0, sp).owned()) == null) {
                                    ok = true;
                                    break;
                                }
                            }
                        }
                    }
                    if (!ok) {
                        sBad.merge(tm.part() + " stud " + String.format("%.0f,%.0f,%.0f", st.x(), st.y(), st.z()), 1, Integer::sum);
                    }
                }
            }
            double bx6 = 140 * L, bz6 = -160 * L, by6 = gy + 40 * L;
            put(level, "3958", 0, bx6, by6, bz6, 0);
            BrickWorld.Placed six = placedAt(level, bx6, by6, bz6, "3958");
            put(level, "2453b", 0, bx6, by6, bz6 + 60 * L, 0);
            BrickWorld.Placed post = placedAt(level, bx6, by6, bz6 + 60 * L, "2453b");
            put(level, "3062b", 0, bx6, by6, bz6 + 80 * L, 0);
            BrickWorld.Placed round1 = placedAt(level, bx6, by6, bz6 + 80 * L, "3062b");
            check(post != null && round1 != null, "the 1x1 post and the round brick stand");
            for (int mi2 = 0; six != null && mi2 < Moulds.ALL.size(); mi2++) {
                dev.studworks.brick.Mould sm = Moulds.get(mi2);
                if (sm.holePoints().isEmpty() || sm.bounds()[1] < -0.5) {
                    continue;                                   // (a clip or a bracket's flap below its underside: it can't sit mid-plate, as real)
                }
                sTried++;
                boolean ok = false;
                // aimed at each of the plate's studs (a long arch's foot reaches a stud only from near it)
                for (int ai = 0; ai < 6 && !ok; ai++) {
                    for (int ak = 0; ak < 6 && !ok; ak++) {
                        for (Connect.Spot sp : Connect.onto(level, six, Direction.UP, sm, 0, new Vector3d(bx6 - 50 + 20 * ai, by6 + 8, bz6 - 50 + 20 * ak))) {
                            if (BrickWorld.blocked(level, spotPlaced(sm.part(), 0, sp).owned()) == null) {
                                ok = true;
                                break;
                            }
                        }
                    }
                }
                // a piece that reaches below its fixing (pins, a dish's rim, a hanging frame): onto a 1x1 post, or a round brick
                for (int ai = 0; !ok && round1 != null && ai < sm.holePoints().size(); ai++) {
                    for (Connect.Spot sp : Connect.onto(level, round1, Direction.UP, sm, 0, new Vector3d(bx6, by6 + 24, bz6 + 80 * L), ai)) {
                        ok |= BrickWorld.blocked(level, spotPlaced(sm.part(), 0, sp).owned()) == null;
                    }
                }
                for (int ai = 0; !ok && post != null && ai < sm.holePoints().size(); ai++) {
                    for (int deg = 0; deg < 360 && !ok; deg += 90) {
                        for (Connect.Spot sp : Connect.onto(level, post, Direction.UP, sm, Math.toRadians(deg), new Vector3d(bx6, by6 + 120, bz6 + 60 * L), ai)) {
                            ok |= BrickWorld.blocked(level, spotPlaced(sm.part(), 0, sp).owned()) == null;
                        }
                    }
                }
                if (!ok) {
                    List<Connect.Spot> sps6 = Connect.onto(level, six, Direction.UP, sm, 0, new Vector3d(bx6, by6 + 8, bz6));
                    sBad.merge(sm.part() + " onto a 6x6 plate (" + sps6.size() + " places" + (sps6.isEmpty() ? "" : ", first: "
                            + BrickWorld.blocked(level, spotPlaced(sm.part(), 0, dev.studworks.legacy.J21.first(sps6)).owned()) + String.format(" at %.0f %.0f %.0f", dev.studworks.legacy.J21.first(sps6).x() - bx6, dev.studworks.legacy.J21.first(sps6).y() - by6, dev.studworks.legacy.J21.first(sps6).z() - bz6)) + ")", 1, Integer::sum);
                }
            }
            // Real misses: the leaves rise round 32607's stud and 32828's bar stands on its stud (a 1x1 plate's corners meet
            // them); 15395's stud sits in a bowl; 44375b's rim reaches below its fixing and 4595's end holder below its
            // underside (neither sits on a flat plate).
            sBad.remove("32607 stud 0,8,0");
            sBad.remove("32828 stud 0,8,0");
            sBad.keySet().removeIf(k -> k.startsWith("15395 stud"));
            // More of them: inverted dishes (rims below their fixing), brackets with a flap below, curved slopes held up at
            // their back, a slope with a fin below, a roof whose studs stand on its slope.
            java.util.Set<String> real = java.util.Set.of("44375b", "4595", "3961", "4285b", "44375a", "50990b", "6970", "69906", "77180", "77182", "79897",
                    "15469", "30293", "2878c01");               // (and a bogie on its wheels)
            // The big wave: a stand's back (18663), a carved lid's mummy (30164), a hexagon's raised edge (27255), a boat's
            // rim behind its bow stud (21301, 2551).
            // Wave three (each measured against the part's solid): petals round a flower's stud (5904, 6901), a stem or leaf
            // beside it (3741, 6255), a bush's stud deep in its leaves (6064), a recess wall a square plate's corner meets
            // (73111), an angled plate's bend (79846); a petal base hanging below its holes (15469), a boulder top's sides
            // reaching down over the bottom (30293).
            sBad.keySet().removeIf(k -> java.util.Set.of("3741", "5904", "6064", "6255", "6901", "73111", "79846", "18663", "30164", "27255", "21301", "2551").contains(k.split(" ")[0]) && k.contains(" stud "));
            sBad.keySet().removeIf(k -> real.contains(k.split(" ")[0]) && k.contains(" onto ") || k.startsWith("33215 stud"));
            StringBuilder sb = new StringBuilder();
            sBad.forEach((k, v) -> sb.append(" [").append(k).append(']'));
            check(six != null && sBad.isEmpty(), "a 1x1 plate goes on every top stud of every piece, and every piece with stud holes onto a 6x6 plate (" + sBad.size() + " misses of " + sTried + ")" + sb);
        }
        // Windows and door frames, whose files draw their outer studs by hand (they were taken for body, so nothing went on
        // top; found by the mod page's cottage, 2026-12-22): a brick across the whole top of each.
        {
            StringBuilder tBad = new StringBuilder();
            String[][] frames = {{"60594", "3010"}, {"60596", "3010"}, {"57894", "3010"}, {"3853", "3010"}, {"60598", "3001"}, {"60599", "3001"}, {"60593", "3004"},
                    {"60592", "3004"}};
            for (int i = 0; i < frames.length; i++) {
                dev.studworks.brick.Mould frame = Moulds.get(Moulds.byPart(frames[i][0]));
                double px = (150 + 8 * i) * L, py = gy + 60 * L, pz = -16 * L;
                put(level, frames[i][0], 1, px, py, pz, 0);
                put(level, frames[i][1], 2, px, py + frame.height(), pz, 0);
                if (placedAt(level, px, py, pz, frames[i][0]) == null || placedAt(level, px, py + frame.height(), pz, frames[i][1]) == null) {
                    tBad.append(' ').append(frames[i][0]);
                }
            }
            check(tBad.isEmpty(), "a brick goes across the whole top of every window and door frame:" + tBad);
        }
        // A file's colours: the palette's own codes as they are, others by LDraw's own list of colours to the nearest.
        try {
            java.util.Map<Integer, String> want = java.util.Map.of(43, "trans_light_blue", 47, "trans_clear", 4, "red", 41, "trans_", 383, "", 45, "trans_");
            StringBuilder cBad2 = new StringBuilder();
            for (var e : want.entrySet()) {
                var one = dev.studworks.instructions.LDrawReader.read("colours.ldr",
                        ("1 " + e.getKey() + " 0 0 0 1 0 0 0 1 0 0 0 1 3001.dat\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
                String got = dev.studworks.brick.Palette.get(dev.studworks.legacy.J21.first(dev.studworks.legacy.J21.first(one.steps())).colour()).key();
                if (!got.startsWith(e.getValue())) {
                    cBad2.append(' ').append(e.getKey()).append(" as ").append(got);
                }
            }
            check(cBad2.isEmpty(), "a set's colours come in as themselves or the nearest there is:" + cBad2);
        } catch (java.io.IOException e) {
            check(false, "a set's colours come in: " + e);
        }
        // Flat cv_curved pieces on a big cv_plate: a 1x1 cv_plate goes on every free stud inside their arc (after the user's look,
        // 2026-12-22: placing inside the arc was refused one stud short of the curve).
        {
            StringBuilder cBad = new StringBuilder();
            int cAt = 0, cTried = 0;
            for (String cv_part : List.of("27507", "79393", "68568", "11833", "35044", "18646", "6003", "48092", "85080")) {
                double cv_px = (90 + 10 * cAt) * L, cv_pz = -230 * L, cv_py = gy + 20 * L;
                cAt++;
                put(level, "3958", 0, cv_px, cv_py, cv_pz, 0);
                BrickWorld.Placed cv_base = placedAt(level, cv_px, cv_py, cv_pz, "3958");
                if (cv_base == null || Moulds.byPart(cv_part) < 0) {
                    cBad.append(" [").append(cv_part).append(" setup]");
                    continue;
                }
                // the cv_curved piece by its holes on the cv_base's studs, its corner cv_at the cv_base's corner
                Connect.Spot cv_cs = null;
                for (Connect.Spot sp : Connect.onto(level, cv_base, Direction.UP, Moulds.get(Moulds.byPart(cv_part)), 0, new Vector3d(cv_px - 50, cv_py + 8, cv_pz - 50), 0)) {
                    if (putSpot(level, cv_part, 4, sp)) {
                        cv_cs = sp;
                        break;
                    }
                }
                if (cv_cs == null) {
                    cBad.append(" [").append(cv_part).append(" not placed]");
                    continue;
                }
                BrickWorld.Placed cv_curved = placedAt(level, cv_cs.x(), cv_cs.y(), cv_cs.z(), cv_part);
                // a second of the same piece, every turn, every place near: refused only where the two truly meet
                for (int turn = 0; turn < 4; turn++) {
                    for (int i = -3; i <= 3; i++) {
                        for (int k = -3; k <= 3; k++) {
                            Vector3d aim2 = new Vector3d(cv_px - 50 + 20 * (i + 2), cv_py + 8, cv_pz - 50 + 20 * (k + 2));
                            for (Connect.Spot sp : Connect.onto(level, cv_base, Direction.UP, Moulds.get(Moulds.byPart(cv_part)), turn * Math.PI / 2, aim2, 0)) {
                                if (Math.abs(sp.y() - cv_cs.y()) > 0.5) {
                                    continue;
                                }
                                BrickWorld.Placed second = spotPlaced(cv_part, 0, sp).owned();
                                String w2 = BrickWorld.blocked(level, second);
                                if (w2 == null || cv_curved == null) {
                                    continue;
                                }
                                cTried++;
                                List<dev.studworks.brick.Obb> ob1 = dev.studworks.brick.Obb.of(cv_curved), ob2 = dev.studworks.brick.Obb.of(second);
                                boolean meets2 = dev.studworks.brick.Obb.any(ob1, ob2, 0.5 / 80.0);
                                // (the true solids, sampled where boxes meet: checked against a dense count by hand for a corner
                                // overlap of two flat plates, 2026-12-22, which their corners alone missed)
                                boolean truly = false;
                                for (dev.studworks.brick.Obb o1 : ob1) {
                                    for (dev.studworks.brick.Obb o2 : ob2) {
                                        truly |= o1.intersects(o2, 0.5 / 80.0) && dev.studworks.brick.TrueShape.meet(cv_curved, second, o1, o2, 0.5 / 80.0);
                                    }
                                }
                                if (!meets2 || !w2.equals("piece") || !truly) {
                                    if (cBad.length() < 1500) {
                                        cBad.append(" [").append(cv_part).append(" second turn ").append(turn).append(String.format(" at %.0f,%.0f", sp.x() - cv_cs.x(), sp.z() - cv_cs.z())).append(": ").append(w2).append(meets2 ? " (boxes meet" : " (boxes clear").append(truly ? ", surfaces meet)" : ", surfaces clear)").append(']');
                                    }
                                }
                                break;
                            }
                        }
                    }
                }
                for (int i = -2; i <= 3; i++) {
                    for (int k = -2; k <= 3; k++) {
                        Vector3d cv_at = new Vector3d(cv_px - 50 + 20 * (i + 2), cv_py + 8, cv_pz - 50 + 20 * (k + 2));
                        List<Connect.Spot> cv_sps = Connect.onto(level, cv_base, Direction.UP, Moulds.get(Moulds.byPart("3024")), 0, cv_at);
                        Connect.Spot cv_near = null;
                        for (Connect.Spot sp : cv_sps) {
                            if (Math.abs(sp.x() - cv_at.x) < 0.6 && Math.abs(sp.z() - cv_at.z) < 0.6) {
                                cv_near = sp;
                                break;
                            }
                        }
                        if (cv_near == null) {
                            continue;
                        }
                        String cv_w = BrickWorld.blocked(level, spotPlaced("3024", 0, cv_near).owned());
                        // blocked: does a 1x1 there really meet the cv_curved piece? (its body boxes against the cv_plate's box)
                        if (cv_w != null) {
                            cTried++;
                            net.minecraft.world.phys.AABB cv_plate = spotPlaced("3024", 0, cv_near).owned().box();
                            boolean cv_meets = cv_curved != null && cv_curved.piece().bodyBoxes().stream().anyMatch(bb -> bb.move(cv_curved.cell().getX(), cv_curved.cell().getY(), cv_curved.cell().getZ()).deflate(0.004).intersects(cv_plate.deflate(0.004)));
                            if (!cv_meets) {
                                cBad.append(" [").append(cv_part).append(" stud ").append(i).append(',').append(k).append(": ").append(cv_w).append(']');
                            }
                        }
                    }
                }
            }
            check(cBad.length() == 0, "a 1x1 cv_plate goes on every stud beside a flat cv_curved piece that it doesn't meet (" + cTried + " refused)" + cBad);
        }
        if (lifted != null) {
            // A copy set down a quarter turned, its first piece's origin on a block's corner (as the user's were), under the
            // take_copy view's aim.
            var turned = BrickWorld.at(dev.studworks.legacy.J21.first(lifted.parts()).mould(), 4, 46 * L, gy, -9.5 * L,
                    new org.joml.Quaternionf().rotationY((float) (Math.PI / 2)), Piece.DEFAULT_SCALE);
            BrickWorld.placeAll(level, lifted.place(0, turned));
        }
        check(dev.studworks.tool.BuildLifter.isCopier(copierStack) && !dev.studworks.tool.BuildLifter.isCopier(lifterStack) && twice,
                "the Build Copier is the copying one, and one build sets down twice (" + twice + ")");
        // A building file's slope lands on the brick under it: a 2x4 brick, and a 2x2 slope at its middle (LDraw puts a
        // slope's origin at its stud row, 10 behind its middle).
        try {
            var set = dev.studworks.instructions.LDrawReader.parse("slope_test.ldr", String.join("\n",
                    "1 4 0 0 0 1 0 0 0 1 0 0 0 1 3001.dat", "1 14 0 -24 10 1 0 0 0 1 0 0 0 1 3039.dat"));
            var parts = dev.studworks.legacy.J21.first(set.steps());
            var brickP = parts.get(0);
            var slopeP = parts.get(1);
            check(slopeP.mould() == Moulds.byPart("3039") && Math.abs(slopeP.x() - brickP.x()) < 0.01 && Math.abs(slopeP.z() - brickP.z()) < 0.01
                            && Math.abs(slopeP.y() - brickP.y() - 24) < 0.01,
                    "a building file's 2x2 slope sits centred on the 2x4 brick under it (" + slopeP + ")");
        } catch (Exception e) {
            check(false, "the slope test file read: " + e);
        }
    }

    /** The piece whose underside's middle is at (x, y, z) LDU, or null. */
    /** The piece of this part whose origin is at (x, y, z) (a bar standing in a brick shares the brick's origin). */
    private static BrickWorld.Placed placedAt(ServerLevel level, double x, double y, double z, String part) {
        int mi = Moulds.byPart(part);
        // (the cell that owns a piece holds its lowest corner: for a long one, as a fish, maybe a neighbour)
        for (BlockPos at : BlockPos.betweenClosed(BlockPos.containing(x / L - 1, (y + 1) / L - 1, z / L - 1), BlockPos.containing(x / L + 1, (y + 1) / L, z / L + 1)))
        for (BrickWorld.Placed p : BrickWorld.piecesIn(level, at.immutable())) {
            double px = p.cell().getX() * (double) L + p.piece().x(), py = p.cell().getY() * (double) L + p.piece().y(),
                    pz = p.cell().getZ() * (double) L + p.piece().z();
            if (p.piece().mould() == mi && Math.abs(px - x) < 0.01 && Math.abs(py - y) < 0.01 && Math.abs(pz - z) < 0.01) {
                return p;
            }
        }
        return null;
    }

    private static BrickWorld.Placed placedAt(ServerLevel level, double x, double y, double z) {
        for (BrickWorld.Placed p : BrickWorld.piecesIn(level, BlockPos.containing(x / L, (y + 1) / L, z / L))) {
            double px = p.cell().getX() * (double) L + p.piece().x(), py = p.cell().getY() * (double) L + p.piece().y(),
                    pz = p.cell().getZ() * (double) L + p.piece().z();
            if (Math.abs(px - x) < 0.01 && Math.abs(py - y) < 0.01 && Math.abs(pz - z) < 0.01) {
                return p;
            }
        }
        return null;
    }

    /** Why a held part fits none of its places on a target (each place and what blocks it), for a failed check's line. */
    private static String why(ServerLevel level, BrickWorld.Placed target, Direction face, String part, double rel, Vector3d aim) {
        if (target == null) {
            return " (no target)";
        }
        StringBuilder b = new StringBuilder();
        for (Connect.Spot sp : Connect.onto(level, target, face, Moulds.get(Moulds.byPart(part)), rel, aim)) {
            b.append(" [").append(String.format("%.1f %.1f %.1f", sp.x(), sp.y(), sp.z())).append(' ')
                    .append(BrickWorld.blocked(level, spotPlaced(part, 0, sp).owned())).append(']');
            if (b.length() > 600) {
                break;
            }
        }
        return b.length() == 0 ? " (no places)" : b.toString();
    }

    /** Places a held part at the first of its places on a target that fits; that place, or null. */
    private static Connect.Spot fit(ServerLevel level, BrickWorld.Placed target, Direction face, String part, int colour, double rel, Vector3d aim) {
        for (Connect.Spot sp : Connect.onto(level, target, face, Moulds.get(Moulds.byPart(part)), rel, aim)) {
            if (putSpot(level, part, colour, sp)) {
                return sp;
            }
        }
        return null;
    }

    private static BrickWorld.Placed spotPlaced(String part, int colour, Connect.Spot sp) {
        BlockPos cell = BlockPos.containing(sp.x() / L, sp.y() / L, sp.z() / L);
        return new BrickWorld.Placed(cell, new Piece(Moulds.byPart(part), colour, (float) (sp.x() - cell.getX() * (double) L),
                (float) (sp.y() - cell.getY() * (double) L), (float) (sp.z() - cell.getZ() * (double) L), sp.turn().x, sp.turn().y, sp.turn().z,
                sp.turn().w, Piece.DEFAULT_SCALE));
    }

    private static boolean putSpot(ServerLevel level, String part, int colour, Connect.Spot sp) {
        boolean done = BrickWorld.place(level, spotPlaced(part, colour, sp));
        if (done) {
            pieceCount++;
        }
        return done;
    }

    /** Places a piece with its underside's middle at (x, y, z) in LDU from the world origin. */
    private static boolean put(ServerLevel level, String part, int colour, double x, double y, double z, int turns) {
        BlockPos cell = BlockPos.containing(x / L, y / L, z / L);
        Piece p = Piece.of(Moulds.byPart(part), colour, (float) (x - cell.getX() * (double) L), (float) (y - cell.getY() * (double) L),
                (float) (z - cell.getZ() * (double) L), turns, Piece.DEFAULT_SCALE);
        boolean done = BrickWorld.place(level, new BrickWorld.Placed(cell, p));
        if (done) {
            pieceCount++;
        }
        return done;
    }

    private static void build(ServerLevel level) {
        var commands = level.getServer().getCommands();
        var source = level.getServer().createCommandSourceStack().withSuppressedOutput();
        for (String c : List.of("gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false", "time set 6000",
                "weather clear")) {
            commands.performPrefixedCommand(source, c);
        }
        ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
        double gy = ground * (double) L;
        // Every mould in a row, each in the next colour (x 2..).
        double x = 2 * L;
        for (int m = 0; m < Moulds.ALL.size(); m++) {
            var mould = Moulds.get(m);
            double hw = mould.width() * 10.0;
            put(level, mould.part(), m % Palette.ALL.size(), x + hw, gy, -2 * L + mould.depth() * 10.0, 0);
            x += mould.width() * 20.0 + 20;
        }
        sign(level, 1, ground, -3, "Every mould", "in this first set", "", "");
        // A wall the real way: 2x4 bricks, each course on the joints below (z = 4 blocks).
        for (int course = 0; course < 6; course++) {
            double off = course % 2 == 0 ? 0 : 40;
            for (int b = 0; b < 5; b++) {
                double bx = 2 * L + off + b * 80 + 40;
                if (course % 2 == 1 && b == 4) {
                    continue;
                }
                put(level, "3001", course % 2 == 0 ? 2 : 4, bx, gy + course * 24, 4 * L + 20, 0);
            }
        }
        sign(level, 1, ground, 4, "A wall: each course", "sits on the joints", "of the one below", "");
        // A little house on a 16x16 plate (x 10..14, z 3..7).
        double hx0 = 10 * L, hz0 = 3 * L;
        put(level, "91405", 5, hx0 + 160, gy, hz0 + 160, 0);
        double base = gy + 8;
        for (int course = 0; course < 5; course++) {
            for (int i = 0; i < 4; i++) {
                double shift = course % 2 == 0 ? 0 : 20;
                // Front and back walls (x along), side walls (turned, z along).
                put(level, "3010", 0, hx0 + 40 + shift + i * 80, base + course * 24, hz0 + 30, 0);
                put(level, "3010", 0, hx0 + 40 + shift + i * 80, base + course * 24, hz0 + 290, 0);
                if (i < 3) {
                    put(level, "3010", 8, hx0 + 10, base + course * 24, hz0 + 80 + shift + i * 80, 1);
                    put(level, "3010", 8, hx0 + 310, base + course * 24, hz0 + 80 + shift + i * 80, 1);
                }
            }
        }
        put(level, "3031", 2, hx0 + 160, base + 5 * 24, hz0 + 160, 0);
        sign(level, 9, ground, 3, "A little house", "on a 16x16 plate", "", "");
        ends(level, gy);
        sizes(level, gy);
        // A 2x4 across a block edge on a 2x4 below it, off by two studs: the studs it covers (in the next block) are hidden.
        put(level, "3001", 1, 6 * L - 40, gy, 8 * L + 20, 0);
        put(level, "3001", 2, 6 * L, gy + 24, 8 * L + 20, 0);
        // A turned piece on a plate.
        put(level, "3020", 6, 2 * L + 40, gy, 8 * L + 40, 0);
        put(level, "3001", 4, 2 * L + 40, gy + 8, 8 * L + 40, 1);

        // --- checks -----------------------------------------------------------------------------------------------
        check(!put(level, "3001", 0, 2 * L + 40, gy, 4 * L + 20, 0), "a piece can't go where another is");
        check(!put(level, "3001", 0, 0, gy - 40, 0, 0), "a piece can't go into the ground");
        BlockPos wallCell = BlockPos.containing(2.6, ground + 0.1, 4.3);
        check(level.getBlockState(wallCell).is(SWRegistry.CELL.get()), "the wall's blocks are brick cells");
        check(level.getBlockState(wallCell).getCollisionShape(level, wallCell).isEmpty() == false, "a brick cell has a shape to stand on");
        // Place and take one: the cell goes back to air.
        boolean placed = put(level, "3005", 1, -4 * L + 10, gy, -4 * L + 10, 0);
        BlockPos lone = BlockPos.containing(-4 + 0.05, ground + 0.05, -4 + 0.05);
        Piece taken = BrickWorld.remove(level, lone, 0);
        check(placed && taken != null && level.getBlockState(lone).isAir(), "taking the last piece leaves air");
        pieceCount--;
        // A piece across four blocks: each of them names the owner.
        put(level, "3031", 3, -6 * L, gy, -6 * L, 0);
        int named = 0;
        for (BlockPos pos : List.of(new BlockPos(-7, ground, -7), new BlockPos(-6, ground, -7), new BlockPos(-7, ground, -6), new BlockPos(-6, ground, -6))) {
            if (((Object) level.getBlockEntity(pos)) instanceof BrickCellBlockEntity c && !c.owners().isEmpty()) {
                named++;
            }
        }
        check(named == 4, "a 4x4 plate across four blocks: each block knows it (" + named + "/4)");
        // Blowing up one of those blocks takes the whole plate, as an item, and leaves no cell behind.
        level.removeBlock(new BlockPos(-6, ground, -6), false);
        int left = 0;
        for (BlockPos pos : List.of(new BlockPos(-7, ground, -7), new BlockPos(-6, ground, -7), new BlockPos(-7, ground, -6), new BlockPos(-6, ground, -6))) {
            left += level.getBlockState(pos).isAir() ? 0 : 1;
        }
        int dropped = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(-8, ground - 1, -8, -4, ground + 2, -4)).size();
        check(left == 0 && dropped == 1, "destroying one block of the plate drops the plate and clears its other blocks (" + left + " left, " + dropped + " dropped)");

        // The frame-rate field: 2,500 2x2 bricks in a 50x50 grid, two high (x 30.., z 0..): 5,000 pieces.
        int field = 0;
        for (int i = 0; i < 50; i++) {
            for (int j = 0; j < 50; j++) {
                for (int k = 0; k < 2; k++) {
                    if (put(level, "3003", (i + j + k) % Palette.ALL.size(), 30 * L + 20 + i * 40, gy + k * 24, 10 * L + 20 + j * 40, 0)) {
                        field++;
                    }
                }
            }
        }
        check(field == 5000, "the field holds 5,000 pieces (" + field + ")");

        offGrid(level, gy);
        slopes(level, gy);
        joined(level, gy);

        sign(level, 0, ground, 1, "Hold a piece:", "right-click places", "left-click takes", "R turns, V anchor");
        // The Instruction Book's corner (x -12..-8, z 4..8): a book in the hotbar's second slot.
        bookBase = new BlockPos(-10, ground, 6);
        ServerPlayer player = dev.studworks.legacy.J21.first(level.getServer().getPlayerList().getPlayers());
        player.getInventory().setItem(BOOK_SLOT, new net.minecraft.world.item.ItemStack(SWRegistry.INSTRUCTION_BOOK.get()));
        sign(level, -12, ground, 4, "Instruction Book:", "right-click it to", "import test_car", "then place its base");
        pressBinCorner(level, player);

        double eyeY = ground + 1.62;
        views = List.of(
                new View("overview", new Vec3(8, ground + 5, -9), 0f, 30f, mc -> hold(mc, -1)),
                new View("moulds", new Vec3(9, ground + 1.2, -4.5), 0f, 25f, mc -> hold(mc, -1)),
                new View("wall", new Vec3(4.2, ground + 1.0, 1.6), 0f, 15f, mc -> hold(mc, -1)),
                new View("wall_close", new Vec3(3.55, ground + 1.62, 3.35), 0f, 18f, mc -> {}),
                new View("house", new Vec3(12, ground + 2.2, 0.2), 0f, 30f, mc -> hold(mc, -1)),
                new View("studs", new Vec3(2.5, ground + 1.75, 7.2), 0f, 50f, mc -> hold(mc, -1)),
                new View("studs_across", new Vec3(5.6, ground + 1.75, 7.3), 0f, 55f, mc -> hold(mc, -1)),
                new View("ghost_side", new Vec3(4.0, ground + 2.4, 2.6), 0f, 45f, mc -> hold(mc, Moulds.byPart("3001"))),
                new View("ghost_side_check", new Vec3(4.0, ground + 2.4, 2.6), 0f, 45f, mc -> sideFits = Placing.fitsNow(mc)),
                new View("ghost", new Vec3(4.1, ground + 3.4, 3.4), 0f, 60f, mc -> hold(mc, Moulds.byPart("3001"))),
                new View("placed", new Vec3(4.1, ground + 3.4, 3.4), 0f, 60f, mc -> handPlaced = Placing.placeNow(mc)),
                new View("size_hold", new Vec3(-45, ground + 2, 5), 0f, 60f, mc -> {
                    hold(mc, Moulds.byPart("3003"));
                    Placing.setSize(8);
                }),
                new View("size_ground", new Vec3(-45, ground + 2, 5), 0f, 60f, mc -> {
                    HAND_SIZES.put("ground", Placing.placeNow(mc));
                    Placing.setSize(32);
                }),
                new View("size_on", new Vec3(-45, ground + 2, 5), 0f, 60f, mc -> HAND_SIZES.put("on", Placing.placeNow(mc))),
                new View("size_move", new Vec3(-48, ground + 2, 5), 0f, 60f, mc -> Placing.setSize(32)),   // (a click counts from where the last frame stood)
                new View("size_mini", new Vec3(-48, ground + 2, 5), 0f, 60f, mc -> HAND_SIZES.put("mini", Placing.placeNow(mc))),
                new View("size_lift", new Vec3(-52, ground + 2.4, 5), 0f, 50f, mc -> holdLifter(mc)),
                new View("size_grown", new Vec3(-52, ground + 2.4, 5), 0f, 50f, mc -> {
                    Placing.setSize(2);
                    HAND_SIZES.put("grown", Placing.setDownNow(mc));
                    Placing.setSize(4);
                }),
                new View("mini_lift", new Vec3(-6.5, ground + 2.4, 23.6), 0f, 45f, mc -> holdMini(mc, false)),
                new View("mini_hold", new Vec3(-6.5, ground + 2.4, 22.0), 0f, 60f, mc -> holdMini(mc, true)),
                new View("mini_on", new Vec3(-6.5, ground + 2.4, 23.6), 0f, 40f, mc -> {}),
                new View("mini_side", new Vec3(-6.5, ground + 2.0, 22.6), 0f, 35f, mc -> {}),
                new View("mini_time", new Vec3(-6.5, ground + 2.4, 23.6), 0f, 40f, mc -> {}),
                new View("mini_timed", new Vec3(-6.5, ground + 2.4, 23.6), 0f, 40f, Lab::holdTimes),
                new View("break_empty", new Vec3(-70.5, ground + 1.62, 70.5), 0f, 40f, mc -> BreakLag.start("break_empty")),
                new View("break_mini", new Vec3(-5.28, ground + 1.62, 19.03), 0f, 40f, mc -> BreakLag.start("break_mini")),
                new View("break_brick", new Vec3(-5.28, ground + 1.62, 19.03), 0f, 40f, mc -> BreakLag.start("break_brick")),
                new View("break_wall", new Vec3(3.55, ground + 1.62, 3.35), 0f, 18f, mc -> BreakLag.start("break_wall")),
                new View("break_wave", new Vec3(62.6, ground + 1.62, -9.9), 160f, 40f, mc -> BreakLag.start("break_wave")),
                new View("break_field", new Vec3(42, ground + 1.62, 4), 0f, 30f, mc -> BreakLag.start("break_field")),
                new View("beside", new Vec3(-45, ground, -8), 0f, 60f, Lab::beside),
                new View("field", new Vec3(42, ground + 6, 4), 0f, 30f, mc -> hold(mc, -1)),
                new View("empty", new Vec3(42, ground + 6, 4), 180f, 30f, mc -> hold(mc, -1)),
                new View("field_inside", new Vec3(42, ground + 1.75, 16), 0f, 20f, mc -> hold(mc, -1)),
                new View("book_import", new Vec3(-10, ground + 2, 4.8), 0f, 55f, Lab::importTestSet),
                new View("book_base", new Vec3(-10, ground + 2, 4.8), 0f, 55f, mc -> PacketDistributor.sendToServer(
                        new BookNetwork.SetBase(BOOK_SLOT, java.util.Optional.of(bookBase), 0, 4))),
                new View("book_step1", new Vec3(-10, ground + 2, 4.8), 0f, 55f, mc -> holdPiece(mc, Moulds.byPart("3020"), 7)),
                new View("book_snap", new Vec3(-10, ground + 2, 4.8), 0f, 55f, mc -> snappedPlate = Placing.placeNow(mc)),
                new View("bin_step", new Vec3(-17, ground + 1.8, 3.6), 0f, 30f, mc -> mc.getSingleplayerServer().execute(() -> binStep(mc.getSingleplayerServer().overworld()))),
                new View("book_next", new Vec3(-10, ground + 2, 4.8), 0f, 55f, mc -> {
                    PacketDistributor.sendToServer(new BookNetwork.SetStep(BOOK_SLOT, 1));
                    holdPiece(mc, Moulds.byPart("3001"), 2);
                }),
                new View("book_step2", new Vec3(-10, ground + 2, 4.8), 0f, 55f, mc -> buildRest(mc)),
                new View("book_built", new Vec3(-10, ground + 2, 4.3), 0f, 40f, mc -> hold(mc, -1)),
                new View("book_last", new Vec3(-10, ground + 2, 4.3), 0f, 40f, mc -> {
                    PacketDistributor.sendToServer(new BookNetwork.SetStep(BOOK_SLOT, 3));
                    MinecraftServer server = mc.getSingleplayerServer();
                    server.execute(() -> unfinishedBeforeFill = !dev.studworks.instructions.Model.finished(server.overworld(), parsed, bookBase, 0, 4));
                }),
                new View("book_finished", new Vec3(-10, ground + 2, 4.3), 0f, 40f, mc -> {
                    MinecraftServer server = mc.getSingleplayerServer();
                    server.execute(() -> parsed.steps().get(3).stream().filter(q -> !q.known()).forEach(q ->
                            BrickWorld.place(server.overworld(), dev.studworks.instructions.Model.place(q, bookBase, 0, 4))));   // a 1x1 brick where the slope goes
                }),
                new View("press_screen", new Vec3(-16, ground + 1.8, 4.2), 0f, 30f, mc -> openMenu(mc, pressPos)),
                new View("bin_screen", new Vec3(-18, ground + 1.8, 4.2), 0f, 30f, mc -> openMenu(mc, binPos)),
                new View("makers", new Vec3(-17, ground + 1.8, 3.4), 0f, 25f, mc -> mc.getSingleplayerServer().execute(() ->
                        dev.studworks.legacy.J21.first(mc.getSingleplayerServer().getPlayerList().getPlayers()).closeContainer())),
                new View("anchor_aim", new Vec3(23.125, ground + 1.7, -6.799), 0f, 60f, mc -> {
                    holdPiece(mc, Moulds.byPart("3710"), 1);
                    Placing.setAngle(0);
                    Placing.setAnchor(Moulds.byPart("3710"), 0);
                }),
                new View("anchor_fits", new Vec3(23.125, ground + 1.7, -6.799), 0f, 60f, mc -> {
                    anchorFits = Placing.fitsNow(mc);
                    Placing.setAnchor(-1, -1);
                    hold(mc, -1);
                }),
                new View("book_clear", new Vec3(-10.5, ground + 1.2, 5.4), 0f, 45f, mc -> hold(mc, -1)),
                // Ghosts of pieces made of several solids: whole, no lines where the solids meet (after the user's look).
                new View("ghost_corner", new Vec3(23.125, ground + 1.7, -6.799), 0f, 60f, mc -> holdPiece(mc, Moulds.byPart("14719"), 1)),
                new View("ghost_curve", new Vec3(23.125, ground + 1.7, -6.799), 0f, 60f, mc -> holdPiece(mc, Moulds.byPart("61678"), 14)),
                new View("ghost_cone", new Vec3(23.125, ground + 1.7, -6.799), 0f, 60f, mc -> holdPiece(mc, Moulds.byPart("3942c"), 4)),
                // The Build Lifter holding a little build (a plate with a brick on it), aimed at a 2x4 brick.
                new View("lifter_aim", new Vec3(44.0, ground + 1.7, -10.0), 0f, 62f, mc -> holdLifter(mc)),
                new View("copier_aim", new Vec3(44.0, ground + 1.7, -10.0), 0f, 62f, mc -> holdLifter(mc, true)),
                // Take a piece of a copy set down turned: through the client's own aim and packet, then see what's left.
                new View("take_copy", new Vec3(46.0, ground + 1.7, -10.3), 0f, 62f, mc -> {
                    hold(mc, -1);
                    PieceRay.Hit h = PieceRay.look(mc.player);
                    if (h == null) {
                        takeCopy = "nothing aimed at";
                        return;
                    }
                    takeCopyPiece = h.piece();
                    takeCopyOwner = h.owner();
                    MinecraftServer server = mc.getSingleplayerServer();
                    int index = h.index();
                    server.execute(() -> {
                        var sl = server.overworld();
                        if (!(((Object) sl.getBlockEntity(h.owner())) instanceof dev.studworks.brick.BrickCellBlockEntity cell)) {
                            takeCopy = "no cell at the owner on the server " + h.owner();
                        } else if (index < 0 || index >= cell.pieces().size()) {
                            takeCopy = "index " + index + " out of " + cell.pieces().size();
                        } else if (!cell.pieces().get(index).equals(h.piece())) {
                            takeCopy = "server's piece differs: " + cell.pieces().get(index) + " vs client's " + h.piece();
                        } else {
                            takeCopy = "same on both";
                        }
                    });
                    dev.studworks.legacy.net.PacketDistributor.sendToServer(new dev.studworks.network.SWNetwork.Take(h.owner(), index, h.piece()));
                }),
                new View("take_copy_after", new Vec3(46.0, ground + 1.7, -10.3), 0f, 62f, mc -> {
                    MinecraftServer server = mc.getSingleplayerServer();
                    server.execute(() -> {
                        boolean still = ((Object) server.overworld().getBlockEntity(takeCopyOwner)) instanceof dev.studworks.brick.BrickCellBlockEntity cell
                                && takeCopyPiece != null && cell.pieces().contains(takeCopyPiece);
                        takeCopy = (still ? "still there (" : "taken (") + takeCopy + ")";
                    });
                }),
                new View("take_bar_settle", new Vec3(53.13, ground + 1.62, -10.5), 180f, 45f, mc -> hold(mc, -1)),
                new View("take_bar", new Vec3(53.13, ground + 1.62, -10.5), 180f, 45f, mc -> takeAimed(mc, "bar")),
                new View("take_bar_after", new Vec3(53.13, ground + 1.62, -10.5), 180f, 45f, mc -> takeAfter(mc, "bar")),
                new View("offgrid", new Vec3(21, ground + 2.2, -9.6), 0f, 40f, mc -> hold(mc, -1)),
                new View("offgrid_close", new Vec3(22.6, ground + 1.3, -9.2), 0f, 40f, mc -> {}),
                new View("sideways", new Vec3(19.4, ground + 1.75, -4.0), 180f, 30f, mc -> {}),
                new View("slopes", new Vec3(33.4, ground + 1.7, -5.6), 125f, 28f, mc -> hotbar(mc, List.of("3039", "3298", "4286", "60481", "4460b", "3747b", "54200"))),
                new View("curves", new Vec3(31.0, ground + 2.4, -10.2), 200f, 32f, mc -> hotbar(mc, List.of("11477", "93273", "43722", "51739", "25269", "30565", "4589"))),
                new View("cutouts", new Vec3(32.9, ground + 1.65, -10.2), 125f, 38f, mc -> hotbar(mc, List.of("4589", "3942c", "6233", "11477", "61678", "93273", "50950"))),
                new View("technic", new Vec3(34.2, ground + 1.7, -9.9), 150f, 35f, mc -> hotbar(mc, List.of("3700", "3701", "32523", "32316", "2780", "4519", "59443"))),
                new View("technic_close", new Vec3(33.3, ground + 1.62, -10.5), 160f, 50f, mc -> hotbar(mc, List.of("43093", "6558", "3713", "62462", "18654", "32000", "3706"))),
                new View("bars", new Vec3(38.6, ground + 1.7, -9.8), 150f, 30f, mc -> hotbar(mc, List.of("61252", "60470b", "60897", "44861", "15712", "4081b", "48336"))),
                new View("bars_close", new Vec3(37.4, ground + 1.62, -10.4), 170f, 35f, mc -> hotbar(mc, List.of("2540", "26047", "60478", "32828", "88072", "30374", "63965"))),
                new View("hollow", new Vec3(40.4, ground + 1.62, -10.3), 160f, 30f, mc -> hotbar(mc, List.of("87087", "4733", "3700", "3794b", "35480", "86996", "60475b"))),
                new View("hinges", new Vec3(57.6, ground + 1.62, -10.1), 150f, 40f, mc -> hotbar(mc, List.of("44301b", "44302a", "44567a", "60471", "30383", "3937", "3679"))),
                new View("batch3", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("2654a", "4740", "30136", "2432", "24866", "3659", "27925"))),
                new View("batch3b", new Vec3(63.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("4274", "32028", "15672", "2877", "3176", "28192", "41677"))),
                new View("deco", new Vec3(69.0, ground + 2.4, -9.4), 180f, 32f, mc -> hotbar(mc, List.of("2423", "30153", "11055", "64648", "33320", "6126b", "2489"))),
                new View("deco2", new Vec3(69.0, ground + 1.8, -11.6), 180f, 30f, mc -> hotbar(mc, List.of("33051", "33085", "89522", "87747", "30176", "2417", "3829c01"))),
                new View("trans", new Vec3(79.4, ground + 1.3, -9.0), 180f, 22f, mc -> {}),
                new View("trans_wide", new Vec3(79.0, ground + 2.0, -6.8), 180f, 24f, mc -> transHotbar(mc, true)),
                new View("trans_done", new Vec3(79.0, ground + 2.0, -6.8), 180f, 24f, mc -> transHotbar(mc, false)),
                new View("batch5", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("6091", "24201", "47457", "32803", "4871", "99206", "18980"))),
                new View("batch5b", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("32013", "6536", "32140", "6632", "11090", "2817", "3709b"))),
                new View("batch5c", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("29120", "49307", "98283", "87552", "6231", "26604", "22385"))),
                new View("under_plate", new Vec3(80.0, ground + 2.1, -8.75), 180f, -72f, mc -> {}),
                new View("under_round", new Vec3(78.25, ground + 2.1, -8.9), 180f, -62f, mc -> {}),
                new View("under_brick", new Vec3(81.5, ground + 2.1, -8.9), 180f, -62f, mc -> {}),
                new View("under_top", new Vec3(82.0, ground + 1.62, -8.2), 180f, 55f, mc -> hotbar(mc, List.of("4032", "3941", "32064a", "3713", "59443", "15469", "92947", "3943b", "42205"))),
                new View("under_icons", new Vec3(82.0, ground + 1.62, -8.2), 150f, 55f, mc -> hotbar(mc, List.of("3738", "30238", "33121", "35442", "39613", "51239", "2817", "6222", "17485"))),
                new View("undersides", new Vec3(80.2, ground + 1.0, -8.2), 160f, -62f, mc -> {}),
                new View("sidestuds", new Vec3(74.35, ground + 1.62, -8.45), 150f, 22f, mc -> hotbar(mc, List.of("26604"))),
                new View("sizes1", new Vec3(-31, ground + 11, 4), 0f, 20f, mc -> hold(mc, -1)),
                new View("sizes2", new Vec3(-52, ground + 2.6, 20.5), 0f, 5f, mc -> hold(mc, -1)),
                new View("sizes3", new Vec3(-13.4, ground + 1.7, 23.2), -10f, 32f, mc -> hold(mc, -1)),
                new View("sizes4", new Vec3(-10.75, ground + 0.75, 24.45), 0f, 35f, mc -> hold(mc, -1)),
                new View("sizes5", new Vec3(-6.5, ground + 1.7, 23.9), 0f, 38f, mc -> hold(mc, -1)),
                new View("ends1", new Vec3(-30, ground + 2.6, 11.3), 0f, 18f, mc -> hold(mc, -1)),
                new View("ends2", new Vec3(-20, ground + 2.6, 11.3), 0f, 18f, mc -> hold(mc, -1)),
                new View("ends3", new Vec3(-10, ground + 2.6, 11.3), 0f, 18f, mc -> hold(mc, -1)),
                new View("ends4", new Vec3(-2, ground + 2.6, 11.3), 0f, 18f, mc -> hold(mc, -1)),
                new View("joined1", new Vec3(-24.5, ground + 2.6, -11.5), 180f, 22f, mc -> hold(mc, -1)),
                new View("joined2", new Vec3(-12.5, ground + 2.6, -11.5), 180f, 22f, mc -> hold(mc, -1)),
                new View("joined3", new Vec3(-24.5, ground + 2.6, -18.0), 180f, 22f, mc -> hold(mc, -1)),
                new View("shut1", new Vec3(-21.5, ground + 2.6, -27.0), 180f, 20f, mc -> hold(mc, -1)),
                new View("shut2", new Vec3(-10.0, ground + 2.6, -27.0), 180f, 20f, mc -> hold(mc, -1)),
                new View("shut3", new Vec3(2.0, ground + 2.6, -27.0), 180f, 20f, mc -> hold(mc, -1)),
                new View("shut4", new Vec3(11.0, ground + 2.6, -27.0), 180f, 20f, mc -> hold(mc, -1)),
                new View("joined4", new Vec3(-12.5, ground + 2.6, -18.0), 180f, 22f, mc -> hold(mc, -1)),
                new View("waved1", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("56145", "92013", "2496", "60616b", "4855", "30363", "4863"))),
                new View("waved2", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("4181", "53585", "4719", "87615", "2878c01", "30164", "6083"))),
                new View("wave1", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("43898", "15207", "11203", "4304", "41682", "30503", "93606"))),
                new View("wave2", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("54383", "6179", "92950", "54384", "60581", "23969", "85080"))),
                new View("wave3", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("15571", "64799", "87544", "13547", "30602", "65509", "3045"))),
                new View("wave4", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("87620", "59349", "27507", "15395", "3386", "6003", "77850"))),
                new View("wave5", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("15070", "22388", "98100", "93095", "2449", "18653", "6180"))),
                new View("wave6", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("30165", "24309", "42022", "48092", "50304", "2653", "6005"))),
                new View("wave7", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("50305", "15254", "67329", "13965", "13548", "11833", "43719"))),
                new View("wave8", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("88292", "4287b", "90194", "4287c", "18646", "78666", "86876"))),
                new View("wave9", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("52031", "15208", "47456", "77844", "52501", "41748", "4150"))),
                new View("wave10", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("43711", "1745", "45677", "70681", "32059", "43710", "6106"))),
                new View("wave11", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("30137", "5092", "6215", "42023", "5091", "2639", "41747"))),
                new View("wave12", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("6182", "15470", "4490", "68568", "77845", "43713", "73562"))),
                new View("wave13", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("47397", "47398", "14718", "4595", "6081", "85975", "14395"))),
                new View("wave14", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("16577", "79393", "5841", "47458", "35464", "15706", "20310"))),
                new View("wave15", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("15533", "68013", "79491", "13731", "64225", "66956", "35044"))),
                new View("wave16", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("43337", "47753", "1126", "87609", "4216", "1750", "2310"))),
                new View("wave17", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("66857", "6564", "53119", "15397", "23950", "41948", "65429"))),
                new View("wave18", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("65426", "30356", "30355", "22889", "6565", "10314", "27261"))),
                new View("wave19", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("44375b", "39739", "2462", "79756", "32802", "3676", "30099"))),
                new View("wave20", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("6223", "44126", "3049d", "30504", "11291", "78443", "43712"))),
                new View("wave21", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("78444", "33243", "3044c", "30151b", "3684", "4588", "80178"))),
                new View("wave22", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("80177", "66792", "80015", "30562", "5520", "3563", "41767"))),
                new View("waveb1", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("3043", "3675", "76797", "5852", "41768", "15209", "47759"))),
                new View("waveb2", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("4445", "41862", "13349", "73831", "4515", "91501", "4864b"))),
                new View("waveb3", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("50956", "93604", "50955", "41764", "41765", "4285b", "7126"))),
                new View("waveb4", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("92946", "3300", "5095", "48933", "72132", "5093", "6060"))),
                new View("waveb5", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("1751", "5907", "3308", "3455", "20952", "3307", "48205"))),
                new View("waveb6", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("67810", "6183", "85941", "48208", "4854", "65617", "3685"))),
                new View("waveb7", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("18759", "39613", "4585", "50373", "49311", "6259", "18838"))),
                new View("waveb8", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("41749", "41750", "4215b", "33492", "4287a", "4855", "66789"))),
                new View("waveb9", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("48183", "2339", "30505", "95188", "35470", "6908", "6178"))),
                new View("waveb10", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("42862", "48165", "14413", "74611", "24593", "43721", "43720"))),
                new View("waveb11", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("4742", "6192b", "3396", "45301", "14181", "38583", "3688"))),
                new View("waveb12", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("47407", "40066", "44675", "6191", "2413", "35442", "4569"))),
                new View("waveb13", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("24947", "68325", "64867", "3299", "65138", "80543", "3063b"))),
                new View("waveb14", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("80796", "3961", "79180", "30151a", "3041", "3573", "98281"))),
                new View("waveb15", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("4859", "1871", "22391", "5843", "7674", "30987", "64570"))),
                new View("waveb16", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("5711", "42918", "35394", "66955", "6108", "2362b", "4217"))),
                new View("waveb17", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("7904", "30249", "15624", "5906", "87421", "2571", "41855"))),
                new View("waveb18", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("50303", "79897", "42060", "42061", "86500", "38585", "5654"))),
                new View("waveb19", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("4161", "88393", "35443", "3504", "3505", "4861", "11267"))),
                new View("waveb20", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("49308", "79757", "30283", "5846", "5848", "44375a", "58181"))),
                new View("waveb21", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("5712", "43708", "68297", "4204", "14520", "65734", "1762"))),
                new View("waveb22", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("3567", "6153b", "6066", "6063", "20953", "65700", "5090"))),
                new View("waveb23", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("29115", "66790", "2577", "32739", "30360", "5850", "30180"))),
                new View("waveb24", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("28387", "4201", "47543", "3131", "5842", "3933", "5152"))),
                new View("waveb25", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("5518", "87559", "38317", "80031", "12939", "3934", "18910"))),
                new View("waveb26", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("5845", "52038", "4596", "73832", "2629", "87926", "77180"))),
                new View("waveb27", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("50967", "35565", "77182", "4045", "5540", "76768", "4858"))),
                new View("waveb28", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("92584", "27976", "80677", "7729", "7835", "3581", "40996"))),
                new View("waveb29", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("18922", "35563", "49309", "68869", "4190", "30603", "3049c"))),
                new View("waveb30", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("6205", "22390", "4202", "2362a", "39611", "71771", "5830"))),
                new View("waveb31", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("23949", "35649", "78594", "3544", "4041", "2356", "2434"))),
                new View("waveb32", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("49612", "3545", "5847", "98280", "85970", "6970", "7037"))),
                new View("waveb33", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("4088", "33215", "30274", "73304", "3535", "7826", "3754"))),
                new View("waveb34", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("15625", "75539", "7531", "30303", "49618", "73682", "2628"))),
                new View("waveb35", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("7828", "2625", "6212", "89681", "3395", "6806", "7829"))),
                new View("waveb36", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("50990b", "6192a", "2341", "50948", "69958", "79387", "93348"))),
                new View("waveb37", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("60373", "71772", "3388", "3389", "7452", "78886", "5065"))),
                new View("waveb38", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("5651", "30183", "30181", "30382", "30036", "3939", "14707"))),
                new View("waveb39", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("28598", "35446", "67440", "65140", "75538", "3263", "5175"))),
                new View("waveb40", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("7527", "47757", "99301", "3755a", "5924", "7825", "6942"))),
                new View("waveb41", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("27928", "83496", "30208", "30144", "3026", "66787", "2937"))),
                new View("waveb42", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("32084", "69906"))),
                new View("wavec1", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("60596", "60483", "32039", "92947", "10247", "32526", "60592"))),
                new View("wavec2", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("30367c", "60594", "73230", "32449", "4085c", "32001", "6019"))),
                new View("wavec3", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("3738", "32124", "60601", "3960", "4345b", "43857", "60484"))),
                new View("wavec4", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("3633", "32009", "32018", "78256", "92410", "4185", "73109"))),
                new View("wavec5", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("12825", "30150", "32348", "2444", "61780", "60593", "32056"))),
                new View("wavec6", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("32271", "43888", "17485", "40379", "60476", "85943", "6629"))),
                new View("wavec7", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("41669", "2723", "42195", "4175", "57895", "71752", "45590"))),
                new View("wavec8", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("30044", "11478", "42135", "30350b", "50943", "11609", "60219"))),
                new View("wavec9", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("90258", "32531", "3823", "76766", "2825", "18575", "35459"))),
                new View("wavec10", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("32072", "60602", "32324", "72454", "32532", "6222", "55982"))),
                new View("wavec11", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("3262", "15332", "32063", "85543", "26599", "32017", "11947"))),
                new View("wavec12", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("65886", "30046", "15210", "6126a", "11946", "4176", "3741"))),
                new View("wavec13", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("13564", "60603", "47847", "5264", "2437", "4536"))),
                new View("wavec14", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("32250", "4727", "60583b", "2819", "90195", "6239", "39789"))),
                new View("wavec15", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("44661", "13971", "30134", "64179", "3172", "3943b", "60208"))),
                new View("wavec16", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("4716", "4738b", "2682", "4151b", "6575", "14720", "32198"))),
                new View("wavec17", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("15469", "99773", "30093", "38320", "6583", "61903", "3742"))),
                new View("wavec18", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("74698", "16770", "57783", "60032", "33121", "92926", "29111"))),
                new View("wavec19", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("32065", "64951", "64683", "5904", "61408", "87080", "95347"))),
                new View("wavec20", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("89523", "64391", "64782", "11127", "87086", "51270", "48267"))),
                new View("wavec21", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("50949", "2905", "60608", "42205", "33303", "30238"))),
                new View("wavec22", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("2821", "71708", "79846", "30055", "2397", "32249", "24116"))),
                new View("wavec23", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("2854", "3649", "30103", "60607", "15458", "30115", "3185"))),
                new View("wavec24", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("32555", "15745", "39793", "65092", "60599", "92583", "2852"))),
                new View("wavec25", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("3857", "64681", "19121", "3811", "64393", "30029", "61345"))),
                new View("wavec26", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("64448", "56904", "89679", "4868b", "6064", "64847", "64178"))),
                new View("wavec27", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("4728", "23444", "73111", "30248", "64453", "30294", "6070"))),
                new View("wavec28", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("52036", "60808", "2435", "71682", "80835", "11062", "32498"))),
                new View("wavec29", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("24119", "43892", "62531", "6585", "30293", "73507", "90981"))),
                new View("wavec30", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("30285", "44224", "30261", "6901", "40234", "2389"))),
                new View("wavec31", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("11089", "2387", "21229", "3668", "20309", "35299", "35700"))),
                new View("wavec32", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("4598", "40527", "66727", "2391", "6255", "71709", "62360"))),
                new View("wavec33", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("18976", "3940b", "30259", "92691", "80286", "87407", "11399"))),
                new View("wavec34", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("32012", "28327", "39794", "6148", "41751", "51239", "65676"))),
                new View("wavec35", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("42409", "30169", "3565", "4532", "18975", "2744", "80674"))),
                new View("wavec36", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("5565", "3963", "56908", "64450", "67446", "71710", "18970"))),
                new View("wavec37", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("57520", "2376", "49577", "2850b", "6087", "58846", "60598"))),
                new View("wavec38", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("11272", "3865", "43121", "3650c", "47406", "64451", "32527"))),
                new View("wavec39", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("6641", "32905", "4862", "45705", "64392", "64682", "32528"))),
                new View("wavec40", new Vec3(62.6, ground + 4.62, -9.9), 160f, 40f, mc -> hotbar(mc, List.of("14518", "64680", "87611", "6082"))),
                new View("curves_far", new Vec3(37.5, ground + 2.8, -10.0), 160f, 28f, mc -> {}),
                new View("curves_end", new Vec3(44.0, ground + 2.8, -10.0), 160f, 28f, mc -> {}),
                new View("rounds", new Vec3(51.0, ground + 2.8, -10.0), 160f, 28f, mc -> {}),
                new View("cones", new Vec3(58.0, ground + 2.8, -10.0), 160f, 28f, mc -> {}),
                new View("newest", new Vec3(31.5, ground + 2.2, -8.6), 200f, 30f, mc -> {}),
                new View("newest_far", new Vec3(36.0, ground + 2.6, -8.4), 160f, 28f, mc -> {}),
                new View("brackets", new Vec3(31.6, ground + 2.6, -4.3), 140f, 22f, mc -> hotbar(mc, List.of())),
                new View("headlight", new Vec3(20.25, ground + 1.65, -4.35), 160f, 55f, mc -> {}),
                new View("offgrid_aim", new Vec3(22.125, ground + 1.7, -6.799), 0f, 60f, mc -> {
                    holdPiece(mc, Moulds.byPart("3710"), 22);
                    Placing.setAngle(30);
                }),
                new View("offgrid_hand", new Vec3(22.125, ground + 1.7, -6.799), 0f, 60f, mc -> {
                    handAngled = Placing.placeNow(mc);
                    Placing.setAngle(0);
                }),
                // The book in the main hand, a clear 1x2 tile in the off hand: a right-click places the book, never the tile.
                new View("book_offhand", new Vec3(-5.5, eyeY, 1.5), 0f, 50f, mc -> {
                    PacketDistributor.sendToServer(new BookNetwork.SetBase(BOOK_SLOT, java.util.Optional.empty(), 0, 4));
                    mc.player.getInventory().selected = BOOK_SLOT;
                    MinecraftServer server = mc.getSingleplayerServer();
                    server.execute(() -> {
                        ServerPlayer p = dev.studworks.legacy.J21.first(server.getPlayerList().getPlayers());
                        p.getInventory().selected = BOOK_SLOT;
                        p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,
                                PieceItem.stack(Moulds.byPart("3069b"), dev.studworks.brick.Palette.byLdraw(47), 16));
                    });
                }),
                new View("book_offhand_click", new Vec3(-5.5, eyeY, 1.5), 0f, 50f,
                        mc -> net.minecraft.client.KeyMapping.click(mc.options.keyUse.getKey())),
                new View("book_offhand_placed", new Vec3(-5.5, eyeY + 0.6, 1.0), 0f, 50f, mc -> {
                    MinecraftServer server = mc.getSingleplayerServer();
                    server.execute(() -> {
                        ServerPlayer p = dev.studworks.legacy.J21.first(server.getPlayerList().getPlayers());
                        var d = dev.studworks.instructions.InstructionBook.data(p.getInventory().getItem(BOOK_SLOT));
                        int tiles = p.getOffhandItem().getCount();
                        offhandResult = (d.base().isPresent() && tiles == 16 && d.step() == 0 ? "ok" : "wrong") + ": base " + d.base() + ", step " + d.step()
                                + ", tiles left " + tiles;
                        p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, net.minecraft.world.item.ItemStack.EMPTY);
                    });
                    PacketDistributor.sendToServer(new BookNetwork.SetBase(BOOK_SLOT, java.util.Optional.of(bookBase), 0, 4));
                    PacketDistributor.sendToServer(new BookNetwork.SetStep(BOOK_SLOT, 3));
                }),
                // A set of 3,072 pieces in one step (a file without steps): choosing its base, and its step's ghost.
                new View("big_book", new Vec3(-45, ground + 2.4, 12), 0f, 50f, mc -> bigBook(mc, true)),
                new View("big_import", new Vec3(-45, ground + 2.4, 12), 0f, 50f, Lab::bigImport),
                new View("big_base", new Vec3(-45, ground + 2.4, 12), 0f, 50f, mc -> {}),
                new View("big_place", new Vec3(-45, ground + 2.4, 12), 0f, 50f, mc -> {
                    bookTimes(mc, "choosing its base");
                    PacketDistributor.sendToServer(new BookNetwork.SetBase(BIG_SLOT, java.util.Optional.of(BlockPos.containing(-45, ground, 14)), 0, 16));
                }),
                new View("big_step", new Vec3(-45, ground + 2.4, 12), 0f, 30f, mc -> mc.getSingleplayerServer().execute(() -> {
                    // (into the off hand: the book a player builds from first, before the little car's in the hotbar)
                    ServerPlayer p = dev.studworks.legacy.J21.first(mc.getSingleplayerServer().getPlayerList().getPlayers());
                    p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, p.getInventory().getItem(BIG_SLOT).copy());
                    p.getInventory().setItem(BIG_SLOT, net.minecraft.world.item.ItemStack.EMPTY);
                })),
                new View("big_done", new Vec3(-45, ground + 2.4, 12), 0f, 30f, mc -> {
                    bookTimes(mc, "its step");
                    bigBook(mc, false);
                    mc.getSingleplayerServer().execute(() -> dev.studworks.legacy.J21.first(mc.getSingleplayerServer().getPlayerList().getPlayers())
                            .setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, net.minecraft.world.item.ItemStack.EMPTY));
                }),
                // (last: they leave the creative inventory open)
                new View("inv_search", new Vec3(0, ground + 3, 0), 0f, 0f, mc -> creativeTab(mc, net.minecraft.world.item.CreativeModeTabs.searchTab())),
                new View("inv_tab", new Vec3(0, ground + 3, 0), 0f, 0f, mc -> creativeTab(mc, dev.studworks.registry.SWRegistry.TAB.get())));
        // -PlabViews: "all" (every view), "checks" (only the views checks need: no picture-only ones), or names (those
        // pictures and the views checks need): a run for the checks takes a minute, not four (2026-12-22).
        String want = System.getProperty("studworks.labViews", "all");
        if (!want.equals("all")) {
            boolean only = want.startsWith("only,");             // ("only,trans,trans_wide": those pictures and nothing else, its checks no matter)
            Set<String> wanted = Set.of(want.split(","));
            if (only) {
                views = views.stream().filter(v -> wanted.contains(v.name())).toList();
            }
            views = views.stream().filter(v -> !PICTURES.contains(v.name()) || wanted.contains(v.name())).toList();
        }
        Studworks.LOGGER.info("Lab: {} pieces placed", pieceCount);
        serverBuilt = true;
        // Each piece's cost to draw (its faces built as a chunk section is rebuilt): the dearest, and all of them.
        {
            List<long[]> costs = new ArrayList<>();
            long total = 0, quads = 0;
            for (int mi = 0; mi < Moulds.ALL.size(); mi++) {
                dev.studworks.brick.Piece pc = dev.studworks.brick.Piece.of(mi, 0, 0, 0, 0, 0, dev.studworks.brick.Piece.DEFAULT_SCALE);
                long[] n = new long[1];
                for (int k = 0; k < 3; k++) {
                    dev.studworks.client.PieceMesher.piece(pc, List.of(), (a1, b1, c1, d1, nn, f, col) -> n[0]++);
                }
                long t0 = System.nanoTime();
                n[0] = 0;
                for (int k = 0; k < 10; k++) {
                    dev.studworks.client.PieceMesher.piece(pc, List.of(), (a1, b1, c1, d1, nn, f, col) -> n[0]++);
                }
                long us = (System.nanoTime() - t0) / 10_000;
                costs.add(new long[] {us, n[0] / 10, mi});
                total += us;
                quads += n[0] / 10;
            }
            costs.sort((ca, cb) -> Long.compare(cb[0], ca[0]));
            StringBuilder b = new StringBuilder();
            for (int k = 0; k < 12; k++) {
                b.append(' ').append(Moulds.get((int) costs.get(k)[2]).part()).append('=').append(costs.get(k)[0]).append("us/").append(costs.get(k)[1]).append('q');
            }
            Studworks.LOGGER.info("Lab timing: drawing every piece once {} us, {} quads; dearest:{}", total, quads, b);
        }
        // The cells' collision shapes (built as the player nears them): how many boxes, how long to build.
        {
            long t0 = System.nanoTime();
            int cellsN = 0, boxesN = 0, worst = 0;
            BlockPos worstAt = null;
            java.util.Map<String, Integer> heavy = new java.util.TreeMap<>();
            java.util.Map<String, Long> slow = new java.util.HashMap<>();
            for (BlockPos cp : BlockPos.betweenClosed(new BlockPos(138, ground + 8, -440), new BlockPos(250, ground + 12, -8))) {
                if (((Object) level.getBlockEntity(cp)) instanceof dev.studworks.brick.BrickCellBlockEntity cell) {
                    cell.invalidateShape();
                    long c0 = System.nanoTime();
                    int n = cell.shape(level).toAabbs().size();
                    long cus = (System.nanoTime() - c0) / 1000;
                    for (Piece hp : cell.pieces()) {
                        slow.merge(Moulds.get(hp.mould()).part(), cus, Long::sum);
                    }
                    if (n > 60) {
                        for (Piece hp : cell.pieces()) {
                            heavy.merge(Moulds.get(hp.mould()).part(), n, Math::max);
                        }
                    }
                    cellsN++;
                    boxesN += n;
                    if (n > worst) {
                        worst = n;
                        worstAt = cp.immutable();
                    }
                }
            }
            Studworks.LOGGER.info("Lab timing: {} cells' shapes built in {} ms, {} boxes, the most {} at {}", cellsN, (System.nanoTime() - t0) / 1_000_000, boxesN, worst, worstAt);
            Studworks.LOGGER.info("Lab timing: cells over 60 boxes, by piece: {}", heavy);
            Studworks.LOGGER.info("Lab timing: slowest pieces' cells (us): {}", slow.entrySet().stream().sorted((x1, x2) -> Long.compare(x2.getValue(), x1.getValue())).limit(12).toList());
        }
    }

    /** Copies the test set (tools/test_car.mpd) into the game's instructions folder and imports it into the book. */
    private static void importTestSet(Minecraft mc) {
        try {
            Path folder = mc.gameDirectory.toPath().resolve(dev.studworks.client.BookScreen.FOLDER);
            Files.createDirectories(folder);
            Path file = folder.resolve("test_car.mpd");
            Files.copy(mc.gameDirectory.toPath().resolve("../tools/test_car.mpd"), file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            parsed = dev.studworks.client.BookScreen.importFile(BOOK_SLOT, file);
        } catch (IOException | RuntimeException e) {
            parseError = String.valueOf(e);
            Studworks.LOGGER.error("Lab: the test set couldn't be imported", e);
        }
    }

    /** Builds the rest of the test set straight into the world (on the server), for the finished picture. */
    private static void buildRest(Minecraft mc) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null || parsed == null) {
            return;
        }
        server.execute(() -> {
            for (int s = 1; s < parsed.steps().size(); s++) {
                for (dev.studworks.instructions.Planned p : parsed.steps().get(s)) {
                    if (p.known()) {
                        BrickWorld.place(server.overworld(), dev.studworks.instructions.Model.place(p, bookBase, 0, 4));
                    }
                }
            }
        });
    }

    /** A set whose parts press closer than loose building allows goes up whole at its places, and only there. */
    private static void tightSetChecks(ServerLevel level) {
        dev.studworks.instructions.Instructions set;
        try {
            set = dev.studworks.instructions.LDrawReader.read("test_tight.mpd",
                    Files.readAllBytes(Minecraft.getInstance().gameDirectory.toPath().resolve("../tools/test_tight.mpd")));
        } catch (IOException e) {
            check(false, "the tight set was read (" + e + ")");
            return;
        }
        check(set.pieceCount() == 21 && set.missing().isEmpty(), "a part drawn inside the file is one piece, an old make is the part, a figure's leg is left out ("
                + set.pieceCount() + ", " + set.missing() + ")");
        BlockPos at = bookBase.offset(0, 40, 0);
        var book = new dev.studworks.instructions.BookData("test_tight", "", 0, java.util.Optional.of(at), 0, 4);
        List<BrickWorld.Placed> put = new ArrayList<>();
        int loose = 0, again = 0, beside = 0;
        for (var step : set.steps()) {
            for (var p : step) {
                BrickWorld.Placed placed = dev.studworks.instructions.Model.place(p, at, 0, 4).owned();
                loose += BrickWorld.blocked(level, placed) == null ? 1 : 0;
                if (dev.studworks.instructions.SetFit.blocked(level, set, book, placed) == null && BrickWorld.placeFitted(level, placed)) {
                    put.add(placed);
                    again += dev.studworks.instructions.SetFit.blocked(level, set, book, placed) == null ? 1 : 0;
                    var q = placed.piece();
                    var moved = new BrickWorld.Placed(placed.cell(), new dev.studworks.brick.Piece(q.mould(), q.colour(), q.x() + 3, q.y(), q.z(), q.qx(), q.qy(), q.qz(), q.qw(), 4)).owned();
                    beside += dev.studworks.instructions.SetFit.blocked(level, set, book, moved) == null ? 1 : 0;
                }
            }
        }
        check(loose < 21 && put.size() == 21, "the set's pieces all go to their places (" + put.size() + "), by loose building's rules " + loose);
        check(again == 0 && beside == 0, "none goes in twice (" + again + ") or a little beside its place (" + beside + ")");
        BrickWorld.removeAll(level, put);
    }

    /** The book's checks: the set as read, the server's copy, the base, the snapped piece. */
    private static void bookChecks(ServerLevel level) {
        tightSetChecks(level);
        check(parsed != null, "the test set was read (" + (parsed == null ? parseError : parsed.steps().size() + " steps") + ")");
        if (parsed == null) {
            return;
        }
        check(parsed.steps().size() == 4 && parsed.pieceCount() == 7,
                "the test set has 4 steps and 7 pieces, the roof's steps before the step that places it (" + parsed.steps().size() + ", " + parsed.pieceCount() + ")");
        check(parsed.missing().equals(java.util.Map.of("41250", 1)), "the one part the mod lacks is listed: " + parsed.missing());
        var plate = parsed.steps().get(0).get(0);
        var brick = parsed.steps().get(1).get(0);
        check(plate.mould() == Moulds.byPart("3020") && plate.y() == 0 && brick.y() == 8 && brick.colour() == 2,
                "the plate stands on the ground and the red brick on the plate (" + plate.y() + ", " + brick.y() + ")");
        var turned = parsed.steps().get(3).get(0);
        var box = dev.studworks.instructions.Model.place(turned, bookBase, 0, 4).box();
        check(Math.abs(box.getXsize() - 0.25) < 1e-3 && Math.abs(box.getZsize() - 0.5) < 1e-3, "the turned 1x2 lies across (" + box + ")");
        var book = dev.studworks.legacy.J21.first(level.getServer().getPlayerList().getPlayers()).getInventory().getItem(BOOK_SLOT);
        var data = dev.studworks.instructions.InstructionBook.data(book);
        check(data.hasSet() && dev.studworks.instructions.Library.of(level.getServer()).get(data.set()) != null,
                "the server kept the set and the book names it (" + data.name() + ")");
        check(data.base().equals(java.util.Optional.of(bookBase)) && data.step() == 3, "the book's base is placed and it was stepped to its last step (" + data + ")");
        check(snappedPlate != null && dev.studworks.instructions.Model.built(level, plate, bookBase, 0, 4),
                "aiming near step 1's ghost with the plate in hand put it exactly in its place (" + snappedPlate + ")");
        int built = 0, known = 0;
        for (var s : parsed.steps()) {
            for (var p : s) {
                if (p.known()) {
                    known++;
                    built += dev.studworks.instructions.Model.built(level, p, bookBase, 0, 4) ? 1 : 0;
                }
            }
        }
        check(built == known, "every piece the mod has stands in its place (" + built + "/" + known + ")");
        // The slope the mod lacks: its stand-in (a 1x1 brick) stands on the roof, on a stud.
        var slope = parsed.steps().get(3).stream().filter(q -> !q.known()).findFirst().orElse(null);
        if (slope != null) {
            var stand = dev.studworks.instructions.Model.place(slope, bookBase, 0, 4).box();
            long lx = Math.round(stand.minX * 80), lz = Math.round(stand.minZ * 80);
            boolean onStud = Math.floorMod(lx, 20) == 0 && Math.floorMod(lz, 20) == 0 && Math.abs(stand.minX * 80 - lx) < 1e-3;
            boolean onRoof = Math.abs(stand.minY - (ground + 56 / 80.0)) < 1e-3;
            check(onStud && onRoof,
                    "the missing slope's stand-in stands on the roof, on a stud (" + stand + ")");
            check(unfinishedBeforeFill, "with the stand-in empty the model isn't finished");
            check(offhandResult.startsWith("ok"), "a right-click with the book places its base (building from step 1) and not the off-hand piece ("
                    + offhandResult + ")");
            check(dev.studworks.instructions.Model.built(level, slope, bookBase, 0, 4) && dev.studworks.instructions.Model.finished(level, parsed, bookBase, 0, 4),
                    "a 1x1 brick on the stand-in's spot fills it, and the model is finished");
        }
    }

    /** The Brick Press and Brick Bin, stocked, with signs; checks making in survival. */
    private static void pressBinCorner(ServerLevel level, ServerPlayer player) {
        pressPos = new BlockPos(-16, ground, 6);
        binPos = new BlockPos(-18, ground, 6);
        level.setBlock(pressPos, SWRegistry.PRESS.get().defaultBlockState(), 3);
        level.setBlock(binPos, SWRegistry.BIN.get().defaultBlockState(), 3);
        sign(level, -16, ground, 4, "Brick Press:", "Plastic + dyes in,", "pick a mould and", "colour, make 10");
        sign(level, -18, ground, 4, "Brick Bin: pieces", "and materials in;", "G or its button", "gives a step's");
        // A bin reaches the 3x3 chunks around its own (it stands in chunk x -2): one chunk over (x -40) yes, two (x -60) no.
        var binNear = dev.studworks.make.BrickBinBlockEntity.near(level, new net.minecraft.world.phys.Vec3(-40, ground, 6));
        var binFar = dev.studworks.make.BrickBinBlockEntity.near(level, new net.minecraft.world.phys.Vec3(-60, ground, 6));
        check(binNear != null && binNear.getBlockPos().equals(binPos) && binFar == null,
                "a Brick Bin reaches the chunk next to its own but not the one beyond (" + binNear + ", " + binFar + ")");
        var press = (dev.studworks.make.BrickPressBlockEntity) level.getBlockEntity(pressPos);
        var plastic = new net.minecraft.world.item.ItemStack(SWRegistry.PLASTIC.get(), 5);
        press.inventory().setItem(dev.studworks.make.BrickPressBlockEntity.INPUT, plastic);
        press.inventory().setItem(dev.studworks.make.BrickPressBlockEntity.INPUT, new net.minecraft.world.item.ItemStack(dyeItem("red"), 2));
        check(press.materials().plastic() == 5 && press.materials().dye(net.minecraft.world.item.DyeColor.RED) == 8
                        && press.inventory().getItem(0).isEmpty() && press.inventory().getItem(1).isEmpty(),
                "the press took in 5 plastic and 2 red dye as 5 plastic and 8 red dye units");
        check(dev.studworks.make.Making.mix(2).equals(List.of(net.minecraft.world.item.DyeColor.RED)), "red is made with red dye: " + dev.studworks.make.Making.mix(2));
        {
            var neutral = java.util.Set.of(net.minecraft.world.item.DyeColor.WHITE, net.minecraft.world.item.DyeColor.LIGHT_GRAY,
                    net.minecraft.world.item.DyeColor.GRAY, net.minecraft.world.item.DyeColor.BLACK);
            boolean greysPlain = true;
            for (int i = 0; i < dev.studworks.brick.Palette.ALL.size(); i++) {
                String key = dev.studworks.brick.Palette.get(i).key();
                if (key.contains("grey") && !neutral.containsAll(dev.studworks.make.Making.mix(i))) {
                    greysPlain = false;
                }
            }
            check(dev.studworks.make.Making.mix(7).equals(List.of(net.minecraft.world.item.DyeColor.GRAY)) && greysPlain,
                    "dark grey is made with grey dye, and no grey needs a colourful dye: " + dev.studworks.make.Making.mix(7));
        }
        player.getAbilities().instabuild = false;                // making in survival costs materials
        try {
            var menu = new dev.studworks.make.BrickPressMenu(0, player.getInventory(), press, new net.minecraft.world.inventory.SimpleContainerData(
                    dev.studworks.make.BrickPressBlockEntity.DATA_COUNT));
            menu.clickMenuButton(player, dev.studworks.make.BrickPressMenu.BUTTON_COLOUR + 2);
            menu.clickMenuButton(player, dev.studworks.make.BrickPressMenu.BUTTON_MOULD + Moulds.byPart("3001"));
            menu.clickMenuButton(player, dev.studworks.make.BrickPressMenu.BUTTON_MAKE);
            var out = press.inventory().getItem(dev.studworks.make.BrickPressBlockEntity.OUTPUT);
            check(out.getCount() == 10 && ((Object) out.getItem()) instanceof PieceItem pi && pi.mould() == Moulds.byPart("3001") && PieceItem.colour(out) == 2
                            && press.materials().plastic() == 4 && press.materials().dye(net.minecraft.world.item.DyeColor.RED) == 7,
                    "making a batch gave 10 red 2x4 bricks for 1 plastic and 1 red dye unit (" + out + ")");
            menu.clickMenuButton(player, dev.studworks.make.BrickPressMenu.BUTTON_MOULD + Moulds.byPart("91405"));
            menu.clickMenuButton(player, dev.studworks.make.BrickPressMenu.BUTTON_MAKE);
            check(press.inventory().getItem(dev.studworks.make.BrickPressBlockEntity.OUTPUT).getCount() == 10 && press.materials().plastic() == 4,
                    "a 16x16 plate (11 plastic a batch) isn't made from 4 plastic, and the output keeps its bricks");
            // Every piece and every colour can be chosen, and the choice of one leaves the other alone.
            int wrong = 0;
            for (int i = 0; i < Moulds.ALL.size() + dev.studworks.brick.Palette.ALL.size(); i++) {
                boolean c = i >= Moulds.ALL.size();
                int m0 = press.mould(), c0 = press.colour(), want = c ? i - Moulds.ALL.size() : i;
                menu.clickMenuButton(player, (c ? dev.studworks.make.BrickPressMenu.BUTTON_COLOUR : dev.studworks.make.BrickPressMenu.BUTTON_MOULD) + want);
                wrong += (c ? press.colour() == want && press.mould() == m0 : press.mould() == want && press.colour() == c0) ? 0 : 1;
            }
            check(wrong == 0, "the Brick Press's buttons choose every piece and every colour (" + wrong + " wrong)");
            menu.clickMenuButton(player, dev.studworks.make.BrickPressMenu.BUTTON_COLOUR + 2);
            menu.clickMenuButton(player, dev.studworks.make.BrickPressMenu.BUTTON_MOULD + Moulds.byPart("3001"));
            var bin0 = (dev.studworks.make.BrickBinBlockEntity) level.getBlockEntity(binPos);
            var binMenu = new dev.studworks.make.BrickBinMenu(0, player.getInventory(), bin0, new net.minecraft.world.inventory.SimpleContainerData(
                    dev.studworks.make.Materials.SYNCED));
            StringBuilder binWrong = new StringBuilder();
            var kept = new ArrayList<net.minecraft.world.item.ItemStack>();
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                kept.add(player.getInventory().getItem(i));
                player.getInventory().setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
            }
            for (int m = 0; m < Moulds.ALL.size(); m++) {
                int c = m % dev.studworks.brick.Palette.ALL.size();
                bin0.inventory().setItem(0, PieceItem.stack(m, c, 3));
                for (boolean one : new boolean[] {true, false}) {
                    binMenu.clickMenuButton(player, dev.studworks.make.BrickBinMenu.take(m, c, one));
                    var got = player.getInventory().getItem(0);
                    if (!(((Object) got.getItem()) instanceof PieceItem pi) || pi.mould() != m || PieceItem.colour(got) != c || got.getCount() != (one ? 1 : 2)) {
                        binWrong.append(' ').append(m);
                    }
                    player.getInventory().clearContent();
                }
            }
            for (int i = 0; i < kept.size(); i++) {
                player.getInventory().setItem(i, kept.get(i));
            }
            check(binWrong.isEmpty() && bin0.stock().isEmpty(), "the Brick Bin hands out the very piece taken, for every piece:" + binWrong);
        } finally {
            player.getAbilities().instabuild = true;
        }
        // Pieces in worlds are kept by their mould's and colour's number: those must never move, only more be added.
        try {
            for (boolean colours : new boolean[] {false, true}) {
                List<String> now = colours ? dev.studworks.brick.Palette.ALL.stream().map(dev.studworks.brick.Palette.Colour::key).toList()
                        : Moulds.ALL.stream().map(dev.studworks.brick.Mould::key).toList();
                Path file = Minecraft.getInstance().gameDirectory.toPath().resolve(colours ? "../tools/colour_order.txt" : "../tools/mould_order.txt");
                List<String> before = Files.exists(file) ? Files.readAllLines(file) : List.of();
                boolean same = before.size() <= now.size() && now.subList(0, before.size()).equals(before);
                check(same, (colours ? "colours" : "moulds") + " keep the numbers worlds know them by (" + before.size() + " kept, " + now.size() + " now)");
                if (same && now.size() > before.size()) {
                    Files.write(file, now);
                }
            }
        } catch (IOException e) {
            check(false, "the lists of moulds and colours can be read: " + e);
        }
        // Stock the press and the bin for the user to try.
        press.inventory().setItem(dev.studworks.make.BrickPressBlockEntity.INPUT, new net.minecraft.world.item.ItemStack(SWRegistry.PLASTIC.get(), 64));
        var bin = (dev.studworks.make.BrickBinBlockEntity) level.getBlockEntity(binPos);
        bin.inventory().setItem(0, new net.minecraft.world.item.ItemStack(SWRegistry.PLASTIC.get(), 64));
        for (var dye : List.of(dyeItem("red"), dyeItem("white"), dyeItem("yellow"),
                dyeItem("gray"), dyeItem("black"), dyeItem("blue"))) {
            press.inventory().setItem(dev.studworks.make.BrickPressBlockEntity.INPUT, new net.minecraft.world.item.ItemStack(dye, 16));
            bin.inventory().setItem(0, new net.minecraft.world.item.ItemStack(dye, 16));
        }
    }

    /** The bin hands a survival player step 2's red 2x4, making a batch of 10 from its materials (9 kept). */
    private static void binStep(ServerLevel level) {
        ServerPlayer player = dev.studworks.legacy.J21.first(level.getServer().getPlayerList().getPlayers());
        var bin = (dev.studworks.make.BrickBinBlockEntity) level.getBlockEntity(binPos);
        var mainBook = player.getInventory().getItem(BOOK_SLOT);
        var d = dev.studworks.instructions.InstructionBook.data(mainBook);
        var other = new net.minecraft.world.item.ItemStack(SWRegistry.INSTRUCTION_BOOK.get());
        dev.studworks.legacy.component.Comps.set(other, SWRegistry.BOOK.get(), new dev.studworks.instructions.BookData(d.set(), d.name(), 1, java.util.Optional.of(new BlockPos(-10, ground, 12)), 0, 4));
        player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, other);
        int redBefore = bin.stock().getOrDefault(dev.studworks.make.BrickBinBlockEntity.key(Moulds.byPart("3001"), 2), 0);
        int plasticBefore = bin.materials().plastic();
        player.getAbilities().instabuild = false;
        try {
            dev.studworks.make.BrickBinBlockEntity.giveStep(player, dev.studworks.make.BrickBinBlockEntity.near(player));
        } finally {
            player.getAbilities().instabuild = true;
        }
        int got = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            var st = player.getInventory().getItem(i);
            if (((Object) st.getItem()) instanceof PieceItem pi && pi.mould() == Moulds.byPart("3001") && PieceItem.colour(st) == 2) {
                got += st.getCount();
                player.getInventory().setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
            }
        }
        int redAfter = bin.stock().getOrDefault(dev.studworks.make.BrickBinBlockEntity.key(Moulds.byPart("3001"), 2), 0);
        binResult = "got " + got + ", bin red 2x4 " + redBefore + " -> " + redAfter + ", plastic " + plasticBefore + " -> " + bin.materials().plastic();
        check(got == 1 && redAfter == redBefore + 9 && bin.materials().plastic() == plasticBefore - 1,
                "the bin made a batch for step 2's red 2x4, gave one and kept nine (" + binResult + ")");
        player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, net.minecraft.world.item.ItemStack.EMPTY);
    }

    /** Puts a piece of a colour in the player's main hand. */
    private static void holdPiece(Minecraft mc, int mould, int colour) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null) {
            server.execute(() -> {
                ServerPlayer p = dev.studworks.legacy.J21.first(server.getPlayerList().getPlayers());
                p.getInventory().setItem(p.getInventory().selected, PieceItem.stack(mould, colour, 16));
            });
        }
    }

    private static final java.util.Map<String, String> TAKES = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Map<String, Object[]> TAKE_PIECES = new java.util.concurrent.ConcurrentHashMap<>();

    /** Takes whatever the client aims at, through its own packet; notes what both sides had. */
    private static void takeAimed(Minecraft mc, String name) {
        hold(mc, -1);
        PieceRay.Hit h = PieceRay.look(mc.player);
        if (h == null) {
            TAKES.put(name, "nothing aimed at (eye " + mc.player.getEyePosition() + ", looking " + mc.player.getViewVector(1f) + ")");
            return;
        }
        TAKE_PIECES.put(name, new Object[] {h.owner(), h.piece()});
        MinecraftServer server = mc.getSingleplayerServer();
        int index = h.index();
        server.execute(() -> {
            var sl = server.overworld();
            if (!(((Object) sl.getBlockEntity(h.owner())) instanceof dev.studworks.brick.BrickCellBlockEntity cell)) {
                TAKES.put(name, "no cell at the owner on the server " + h.owner());
            } else if (index < 0 || index >= cell.pieces().size() || !cell.pieces().get(index).equals(h.piece())) {
                TAKES.put(name, "server's list differs at " + index + ": " + cell.pieces() + " vs client's " + h.piece());
            } else {
                TAKES.put(name, "aimed at " + Moulds.get(h.piece().mould()).key() + ", same on both");
            }
        });
        dev.studworks.legacy.net.PacketDistributor.sendToServer(new dev.studworks.network.SWNetwork.Take(h.owner(), index, h.piece()));
    }

    private static void takeAfter(Minecraft mc, String name) {
        MinecraftServer server = mc.getSingleplayerServer();
        server.execute(() -> {
            Object[] t = TAKE_PIECES.get(name);
            boolean still = t != null && ((Object) server.overworld().getBlockEntity((BlockPos) t[0])) instanceof dev.studworks.brick.BrickCellBlockEntity cell
                    && cell.pieces().contains(t[1]);
            TAKES.put(name, (still ? "still there (" : t == null ? "(" : "taken (") + TAKES.getOrDefault(name, "?") + "; server: "
                    + dev.studworks.network.SWNetwork.refused + "; aimed piece " + (t == null ? "-" : t[1] + " in " + t[0]) + ")");
        });
    }

    /** Puts a Build Lifter holding a small build (a 2x4 plate, a 1x2 brick on it) in the player's hand. */
    private static void holdLifter(Minecraft mc) {
        holdLifter(mc, false);
    }

    /** As {@link #holdLifter(Minecraft)}; {@code copier}: the creative Build Copier instead. */
    private static void holdLifter(Minecraft mc, boolean copier) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        server.execute(() -> {
            ServerPlayer p = dev.studworks.legacy.J21.first(server.getPlayerList().getPlayers());
            var stack = new net.minecraft.world.item.ItemStack(copier ? dev.studworks.registry.SWRegistry.BUILD_COPIER.get()
                    : dev.studworks.registry.SWRegistry.BUILD_LIFTER.get());
            dev.studworks.brick.Assembly small = new dev.studworks.brick.Assembly(List.of(
                    new Piece(Moulds.byPart("3020"), 4, 0, 0, 0, 0, 0, 0, 1, Piece.DEFAULT_SCALE),
                    new Piece(Moulds.byPart("3004"), 1, -20, 8, -10, 0, 0, 0, 1, Piece.DEFAULT_SCALE)));
            String id = dev.studworks.brick.LiftedBuilds.of(server).add(small);
            dev.studworks.legacy.component.Comps.set(stack, dev.studworks.registry.SWRegistry.LIFTED.get(), new dev.studworks.tool.LiftRef(id, 2));
            p.getInventory().setItem(p.getInventory().selected, stack);
        });
    }

    /** Fills hotbar slots 2.. with these parts (to see their icons), emptying the rest of them. */
    /** Opens the creative inventory on a tab (JEI's list beside it, if JEI is in the run's mods). */
    static void creativeTab(Minecraft mc, net.minecraft.world.item.CreativeModeTab tab) {
        var screen = new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), true);
        mc.setScreen(screen);
        try {
            var m = net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen.class.getDeclaredMethod("selectTab", net.minecraft.world.item.CreativeModeTab.class);
            m.setAccessible(true);
            m.invoke(screen, tab);
        } catch (ReflectiveOperationException e) {
            Studworks.LOGGER.warn("Lab: could not choose a creative tab", e);
        }
    }

    /** See-through pieces in the hand and the hotbar. */
    private static void transHotbar(Minecraft mc, boolean have) {
        MinecraftServer server = mc.getSingleplayerServer();
        List<Integer> clear = java.util.stream.IntStream.range(0, dev.studworks.brick.Palette.ALL.size())
                .filter(i -> dev.studworks.brick.Palette.get(i).transparent()).boxed().toList();
        server.execute(() -> {
            ServerPlayer p = dev.studworks.legacy.J21.first(server.getPlayerList().getPlayers());
            for (int i = 0; i < 9; i++) {
                if (i != BOOK_SLOT) {
                    p.getInventory().setItem(i, have ? PieceItem.stack(Moulds.byPart("3001"), clear.get(i % clear.size()), 1)
                            : net.minecraft.world.item.ItemStack.EMPTY);
                }
            }
        });
    }

    private static void hotbar(Minecraft mc, List<String> parts) {
        MinecraftServer server = mc.getSingleplayerServer();
        server.execute(() -> {
            ServerPlayer p = dev.studworks.legacy.J21.first(server.getPlayerList().getPlayers());
            for (int i = 2; i < 9; i++) {
                p.getInventory().setItem(i, i - 2 < parts.size() ? PieceItem.stack(Moulds.byPart(parts.get(i - 2)), 2, 1)
                        : net.minecraft.world.item.ItemStack.EMPTY);
            }
        });
    }

    /** Puts a piece (or nothing) in the player's main hand. */
    private static void hold(Minecraft mc, int mould) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        server.execute(() -> {
            ServerPlayer p = dev.studworks.legacy.J21.first(server.getPlayerList().getPlayers());
            p.getInventory().setItem(p.getInventory().selected, mould < 0 ? net.minecraft.world.item.ItemStack.EMPTY : PieceItem.stack(mould, 3, 16));
        });
    }

    /** A standing oak sign facing north, four lines on its front. */
    private static void sign(ServerLevel level, int x, int y, int z, String... lines) {
        BlockPos at = new BlockPos(x, y, z);
        level.setBlock(at, Blocks.OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, 8), 3);
        if (((Object) level.getBlockEntity(at)) instanceof SignBlockEntity sign) {
            SignText text = sign.getText(true);
            for (int i = 0; i < Math.min(4, lines.length); i++) {
                text = text.setMessage(i, Component.literal(lines[i]));
            }
            sign.setText(text, true);
            sign.setChanged();
            level.sendBlockUpdated(at, sign.getBlockState(), sign.getBlockState(), 3);
        }
    }

    private static WorldDimensions flat(net.minecraft.core.RegistryAccess registries) {
        var biomes = registries.lookupOrThrow(Registries.BIOME);
        var settings = FlatLevelGeneratorSettings.getDefault(biomes, registries.lookupOrThrow(Registries.STRUCTURE_SET),
                        registries.lookupOrThrow(Registries.PLACED_FEATURE))
                .withBiomeAndLayers(List.of(new FlatLayerInfo(1, Blocks.BEDROCK), new FlatLayerInfo(20, Blocks.STONE),
                        new FlatLayerInfo(3, Blocks.DIRT), new FlatLayerInfo(1, Blocks.GRASS_BLOCK)),
                        java.util.Optional.empty(), biomes.getOrThrow(Biomes.PLAINS));
        return WorldPresets.createNormalWorldDimensions(registries).replaceOverworldGenerator(registries, new FlatLevelSource(settings));
    }

    private static String fresh(Minecraft mc, String name) throws IOException {
        Path saves = mc.getLevelSource().getBaseDir();
        if (Files.isDirectory(saves)) {
            try (var old = Files.list(saves)) {
                for (Path dir : old.filter(p -> Files.isDirectory(p) && p.getFileName().toString().startsWith(name)).toList()) {
                    try (var walk = Files.walk(dir)) {
                        walk.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
                    }
                }
            }
        }
        return FileUtil.findAvailableName(saves, name, "");
    }
}
