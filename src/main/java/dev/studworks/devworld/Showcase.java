package dev.studworks.devworld;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

import dev.studworks.Studworks;
import dev.studworks.brick.BrickWorld;
import dev.studworks.brick.Moulds;
import dev.studworks.brick.PieceItem;
import dev.studworks.client.BookScreen;
import dev.studworks.instructions.Instructions;
import dev.studworks.instructions.LDrawReader;
import dev.studworks.instructions.Model;
import dev.studworks.instructions.Planned;
import dev.studworks.network.BookNetwork;
import dev.studworks.registry.SWRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.FileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * Development aid, main only, left out of the released jar: the mod page's pictures, from a normally generated world
 * (the user's rule for every picture players see). With {@code -Dstudworks.showcase=true} (the {@code showcase} Gradle
 * run) the client makes a default world from a fixed seed and, on the nearest open, level grass to the spawn, sets out
 * the mod's own models (tools/showcase_sets.py): the cottage, the lighthouse and the truck. It photographs them, then a
 * piece about to click on, the cottage half built with the Instruction Book showing the next step, the truck at all six
 * sizes, and the Brick Press's, the Brick Bin's and the item tab's screens. Pictures in run/screenshots/showcase_*.png,
 * then it quits. {@code -Pseed=<n>} picks another world, {@code -PshotSize=1920x1080} the page's size.
 */
@EventBusSubscriber(value = Dist.CLIENT, modid = Studworks.MODID)
public final class Showcase {
    private static final boolean ENABLED = Boolean.getBoolean("studworks.showcase");
    private static final long SEED = Long.getLong("studworks.seed", 20261222L);
    /** Ticks for the place's chunks to be made and drawn; between one view's setup and its picture. */
    private static final int SETTLE = 400, EACH = 80;
    /** The step of the cottage the book is open at, everything before it built. */
    private static final int STEP = 8;

    /** A picture: from where, whether the hand and hotbar show, what is set out for it on the server and on the client. */
    private record View(String name, Vec3 eye, float yaw, float pitch, boolean hud, Consumer<ServerLevel> stage, Consumer<Minecraft> setup) {}

    private static boolean worldMade, built;
    private static volatile List<View> views;
    private static int waited, shot;
    private static BlockPos base;
    private static BlockPos press, bin, half;

    private Showcase() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!ENABLED) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        mc.options.pauseOnLostFocus = false;
        if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.PauseScreen) {
            mc.gui.setScreen(null);
        }
        if (mc.options.tutorialStep != net.minecraft.client.tutorial.TutorialSteps.NONE) {
            mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
        }
        if (mc.level == null && !worldMade && mc.gui.screen() instanceof net.minecraft.client.gui.screens.TitleScreen) {
            worldMade = true;
            try {
                var settings = new LevelSettings("Studworks Showcase", GameType.CREATIVE, LevelSettings.DifficultySettings.DEFAULT, true,
                        WorldDataConfiguration.DEFAULT);
                mc.createWorldOpenFlows().createFreshLevel(fresh(mc, "studworks_showcase"), settings, new WorldOptions(SEED, true, false),
                        WorldPresets::createNormalWorldDimensions, mc.gui.screen());
            } catch (IOException e) {
                Studworks.LOGGER.error("Showcase: could not make a world", e);
            }
            return;
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (mc.level == null || mc.player == null || server == null) {
            return;
        }
        if (!built) {
            built = true;
            mc.options.renderDistance().set(12);
            mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.FANCY);
            mc.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
            server.execute(() -> build(server.overworld()));
            return;
        }
        if (views == null || ++waited < SETTLE) {
            return;
        }
        int t = ++shot;
        if (t % EACH == 25 && t / EACH >= 1 && t / EACH - 1 < views.size()) {
            views.get(t / EACH - 1).setup().accept(mc);         // (once the player stands there and no screen is open)
            return;
        }
        if (t % EACH != 0) {
            return;
        }
        int step = t / EACH;
        if (step > 1 && step - 2 < views.size()) {
            Screenshot.grab(mc.gameDirectory, "showcase_" + views.get(step - 2).name() + ".png", mc.gameRenderer.mainRenderTarget(), 1,
                    msg -> Studworks.LOGGER.info("Showcase: {}", msg.getString()));
        }
        if (step - 1 < views.size()) {
            View v = views.get(step - 1);
            server.execute(() -> {
                ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
                p.closeContainer();
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                p.teleportTo(server.overworld(), v.eye().x, v.eye().y - 1.62, v.eye().z, Set.of(), v.yaw(), v.pitch(), true);
                v.stage().accept(server.overworld());
            });
            if (mc.gui.screen() != null) {
                mc.gui.setScreen(null);
            }
            if (mc.gui.hud.isHidden() == v.hud()) {
                mc.gui.hud.toggle();
            }
        } else if (step - 1 > views.size() + 1) {
            Studworks.LOGGER.info("Showcase done");
            mc.stop();
        }
    }

    /** One of the mod's own models, read as a player's file is. */
    private static Instructions set(String name) {
        try {
            return LDrawReader.read(name + ".ldr", Files.readAllBytes(file(name)));
        } catch (IOException e) {
            throw new IllegalStateException("Showcase: " + name, e);
        }
    }

    private static Path file(String name) {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("../tools/showcase/" + name + ".ldr");
    }

    /** The base to give a set for its lowest north-west corner to stand at {@code corner}. */
    private static BlockPos baseFor(Instructions set, BlockPos corner, int turns, int scale) {
        AABB all = null;
        for (List<Planned> step : set.steps()) {
            for (Planned p : step) {
                AABB b = Model.place(p, BlockPos.ZERO, turns, scale).box();
                all = all == null ? b : all.minmax(b);
            }
        }
        return corner.offset(-(int) Math.floor(all.minX + 0.02), -(int) Math.floor(all.minY + 0.3), -(int) Math.floor(all.minZ + 0.02));
    }

    /** Builds a set's first {@code steps} steps; returns the base it stands on. */
    private static BlockPos put(ServerLevel level, String name, BlockPos corner, int turns, int scale, int steps) {
        Instructions set = set(name);
        BlockPos at = baseFor(set, corner, turns, scale);
        int done = 0, all = 0;
        for (int s = 0; s < Math.min(steps, set.steps().size()); s++) {
            for (Planned p : set.steps().get(s)) {
                all++;
                BrickWorld.Placed placed = Model.place(p, at, turns, scale);
                if (p.known() && BrickWorld.place(level, placed)) {
                    done++;
                } else {
                    Studworks.LOGGER.warn("Showcase: {} step {}: {} doesn't go at {}", name, s + 1, p.part(), placed.box().getCenter());
                }
            }
        }
        Studworks.LOGGER.info("Showcase: {} at 1/{}: {} of {} pieces", name, scale, done, all);
        return at;
    }

    /** Clears the site, for the next thing set out on it. */
    private static void clear(ServerLevel level) {
        for (BlockPos p : BlockPos.betweenClosed(base.offset(-4, 0, -4), base.offset(17, 14, 11))) {
            if (!level.getBlockState(p).isAir()) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
            }
        }
        for (BlockPos p : BlockPos.betweenClosed(base.offset(-4, -1, -4), base.offset(17, -1, 11))) {
            level.setBlock(p, Blocks.GRASS_BLOCK.defaultBlockState(), 2 | 16);   // (grass under a solid block turns to dirt)
        }
        level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withSuppressedOutput(), "kill @e[type=item]");
    }

    /** On the server: a still day, the site by the spawn, the views. */
    private static void build(ServerLevel level) {
        var commands = level.getServer().getCommands();
        var source = level.getServer().createCommandSourceStack().withSuppressedOutput();
        for (String c : List.of("time set 2500", "gamerule advance_time false", "gamerule advance_weather false", "weather clear",
                "gamerule spawn_mobs false", "difficulty peaceful", "clear @a")) {
            commands.performPrefixedCommand(source, c);
        }
        base = site(level, level.getRespawnData().pos());
        int y = base.getY();
        Studworks.LOGGER.info("Showcase: the scene at {} in {}", base, level.getBiome(base).getRegisteredName());
        // The ground under the models levelled, the plants between them and the camera cut (the rest is left as made).
        for (int dx = -4; dx <= 17; dx++) {
            for (int dz = -13; dz <= 11; dz++) {
                for (int dy = 0; dy < 4; dy++) {
                    level.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 2 | 16);
                }
                level.setBlock(base.offset(dx, -1, dz), Blocks.GRASS_BLOCK.defaultBlockState(), 2 | 16);
                if (level.getBlockState(base.offset(dx, -2, dz)).isAir()) {
                    level.setBlock(base.offset(dx, -2, dz), Blocks.DIRT.defaultBlockState(), 2 | 16);
                }
            }
        }
        scene(level);

        double x = base.getX(), z = base.getZ();
        Consumer<ServerLevel> as = l -> {};
        Consumer<Minecraft> none = mc -> {};
        views = new ArrayList<>(List.of(
                new View("scene", new Vec3(x + 5.6, y + 2.9, z - 5.0), 0f, 8f, false, as, none),
                new View("scene_low", new Vec3(x + 12.2, y + 1.4, z - 3.6), 36f, 0f, false, as, none),
                new View("cottage", new Vec3(x + 6.4, y + 2.0, z - 1.4), 30f, 12f, false, as, none),
                new View("truck", new Vec3(x + 12.6, y + 1.0, z - 1.3), 53f, 9f, false, as, none),
                new View("inside_door", new Vec3(x + 3.5, y + 1.5, z - 1.0), -10f, 6f, false, as, none),
                new View("press", new Vec3(press.getX() + 0.5, y + 1.62, press.getZ() - 2.5), 0f, 25f, true, Showcase::fill, mc -> open(mc, press)),
                new View("bin", new Vec3(bin.getX() + 0.5, y + 1.62, bin.getZ() - 2.5), 0f, 25f, true, as, mc -> open(mc, bin)),
                new View("tab", new Vec3(x + 5.6, y + 2.9, z - 5.0), 0f, 8f, true, as, mc -> Lab.creativeTab(mc, SWRegistry.TAB.get())),
                new View("click", new Vec3(x + 6.0, y + 2.2, z - 0.6), 0f, 50f, true, l -> hold(l, PieceItem.stack(Moulds.byPart("3001"), 4, 16)), none),
                new View("step_ready", new Vec3(x + 4.0, y + 2.7, z - 2.4), 0f, 20f, true, l -> {
                    clear(l);
                    half = put(l, "cottage", base, 2, 4, STEP);
                    hold(l, new ItemStack(SWRegistry.INSTRUCTION_BOOK.get()));
                }, none),
                new View("step_import", new Vec3(x + 4.0, y + 2.7, z - 2.4), 0f, 20f, true, as, mc -> {
                    try {
                        BookScreen.importFile(0, file("cottage"));
                    } catch (IOException e) {
                        Studworks.LOGGER.error("Showcase: the cottage couldn't be imported", e);
                    }
                }),
                new View("step", new Vec3(x + 4.0, y + 2.7, z - 2.4), 0f, 20f, true, as, mc -> {
                    ClientPacketDistributor.sendToServer(new BookNetwork.SetBase(0, Optional.of(half), 2, 4));
                    ClientPacketDistributor.sendToServer(new BookNetwork.SetStep(0, STEP));
                }),
                new View("sizes", new Vec3(x + 4.6, y + 2.0, z - 4.4), -12f, 11f, false, l -> {
                    clear(l);
                    hold(l, ItemStack.EMPTY);
                    // Side by side, their fronts to the camera: 4 studs wide each, from 4 blocks down to an eighth of one.
                    int[][] places = {{1, 0}, {2, 5}, {4, 8}, {8, 10}, {16, 11}, {32, 12}};
                    for (int[] s : places) {
                        put(l, "truck", base.offset(12 - s[1] - (s[0] == 1 ? 3 : s[0] == 2 ? 1 : 0), 0, 0), 2, s[0], 99);
                    }
                }, none)));
        List<View> dusk = List.of(new View("dusk", new Vec3(x + 5.6, y + 2.2, z - 5.0), 0f, 2f, false, l -> {
            clear(l);
            scene(l);
            l.getServer().getCommands().performPrefixedCommand(l.getServer().createCommandSourceStack().withSuppressedOutput(), "time set 12700");
        }, none));
        views.addAll(dusk);
    }

    /** The cottage, the lighthouse and the truck, a Brick Press and a Brick Bin beside them. */
    private static void scene(ServerLevel level) {
        put(level, "cottage", base, 2, 4, 99);
        put(level, "lighthouse", base.offset(10, 0, 4), 0, 4, 99);
        put(level, "truck", base.offset(9, 0, 0), 1, 4, 99);
        press = base.offset(-3, 0, 3);
        bin = base.offset(-2, 0, 3);
        level.setBlock(press, SWRegistry.PRESS.get().defaultBlockState(), 3);
        level.setBlock(bin, SWRegistry.BIN.get().defaultBlockState(), 3);
    }

    /** Plastic and dyes for the press, as a player puts them in. */
    private static void fill(ServerLevel level) {
        if (level.getBlockEntity(press) instanceof dev.studworks.make.BrickPressBlockEntity b) {
            int in = dev.studworks.make.BrickPressBlockEntity.INPUT;
            b.inventory().setItem(in, new ItemStack(SWRegistry.PLASTIC.get(), 48));
            var items = List.of(Lab.dyeItem("red"), Lab.dyeItem("blue"), Lab.dyeItem("yellow"));
            for (int i = 0; i < items.size(); i++) {
                b.inventory().setItem(in, new ItemStack(items.get(i), 5 + 3 * i));
            }
        }
    }

    private static void hold(ServerLevel level, ItemStack stack) {
        ServerPlayer p = level.getServer().getPlayerList().getPlayers().getFirst();
        p.getInventory().setItem(p.getInventory().getSelectedSlot(), stack);
    }

    /** Opens a block's screen for the player, as a click on it does. */
    private static void open(Minecraft mc, BlockPos at) {
        MinecraftServer server = mc.getSingleplayerServer();
        server.execute(() -> {
            if (server.overworld().getBlockEntity(at) instanceof net.minecraft.world.MenuProvider m) {
                server.getPlayerList().getPlayers().getFirst().openMenu(m, at);
            }
        });
    }

    /** The nearest place to {@code spawn} (searched outward) whose ground over 24 x 26 blocks is grass at one height
     * (give or take one), with no leaves or water on it: the scene and the camera's ground. */
    private static BlockPos site(ServerLevel level, BlockPos spawn) {
        for (int r = 0; r <= 480; r += 8) {
            for (int dx = -r; dx <= r; dx += 8) {
                for (int dz = -r; dz <= r; dz += 8) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                        continue;
                    }
                    BlockPos c = spawn.offset(dx, 0, dz);
                    level.getChunk(c.getX() >> 4, c.getZ() >> 4);
                    int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING, c.getX(), c.getZ());
                    boolean ok = true;
                    for (int x = -5; x <= 18 && ok; x += 1) {
                        for (int z = -14; z <= 11 && ok; z += 1) {
                            int px = c.getX() + x, pz = c.getZ() + z;
                            level.getChunk(px >> 4, pz >> 4);
                            int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, px, pz);
                            int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, px, pz);
                            BlockPos under = new BlockPos(px, top - 1, pz);
                            ok = top == ground && Math.abs(top - h) <= 1 && level.getBlockState(under).is(Blocks.GRASS_BLOCK);
                        }
                    }
                    if (ok) {
                        return new BlockPos(c.getX(), h, c.getZ());
                    }
                }
            }
        }
        Studworks.LOGGER.warn("Showcase: no open level grass near the spawn; the spawn itself");
        return new BlockPos(spawn.getX(), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn.getX(), spawn.getZ()), spawn.getZ());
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
