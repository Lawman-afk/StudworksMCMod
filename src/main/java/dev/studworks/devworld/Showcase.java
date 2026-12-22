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
    /** Only the pictures of real sets (their files in run/sets, not in the repository). */
    private static final boolean SETS = System.getProperty("studworks.showViews", "").startsWith("sets");
    private static final int WEST = SETS ? -18 : -10, EAST = SETS ? 26 : 18, HIGH = SETS ? 24 : 14;
    private static final long SEED = Long.getLong("studworks.seed", 20261222L);
    /** Ticks for the place's chunks to be made and drawn; between one view's setup and its picture. */
    private static final int SETTLE = 400, EACH = 80;
    /** The step of the cottage the book is open at, everything before it built. */
    private static final int STEP = 8;

    /** A picture: from where, whether the hand and hotbar show, what is set out for it on the server and on the client. */
    private record View(String name, Vec3 eye, float yaw, float pitch, boolean hud, Consumer<ServerLevel> stage, Consumer<Minecraft> setup) {}

    private static boolean worldMade, built;
    private static volatile List<View> views;
    private static volatile boolean staging;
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
            if (!SetAudit.FOLDER.isEmpty()) {
                server.execute(() -> {
                    SetAudit.run(server.overworld(), server.overworld().getRespawnData().pos());
                    mc.execute(mc::stop);
                });
                return;
            }
            server.execute(() -> build(server.overworld()));
            return;
        }
        if (views == null || ++waited < SETTLE) {
            return;
        }
        if (staging) {
            return;                                             // (a big set takes the server a while)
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
            staging = true;
            server.execute(() -> {
                ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
                p.closeContainer();
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                p.teleportTo(server.overworld(), v.eye().x, v.eye().y - 1.62, v.eye().z, Set.of(), v.yaw(), v.pitch(), true);
                // (what the last scene dropped as it was cleared, some of it a tick later)
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "kill @e[type=item]");
                v.stage().accept(server.overworld());
                staging = false;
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
            return LDrawReader.read(file(name).getFileName().toString(), Files.readAllBytes(file(name)));
        } catch (IOException e) {
            throw new IllegalStateException("Showcase: " + name, e);
        }
    }

    private static Path file(String name) {
        if (SETS) {
            return Minecraft.getInstance().gameDirectory.toPath().resolve("sets/" + name + ".mpd");
        }
        return Minecraft.getInstance().gameDirectory.toPath().resolve("../tools/showcase/" + name + ".ldr");
    }

    /** The base to give a set for its lowest north-west corner to stand at {@code corner}. */
    private static BlockPos baseFor(Instructions set, BlockPos corner, int turns, int scale) {
        return baseFor(set, corner, turns, scale, 0);
    }

    /** As above, only pieces covering {@code least} square blocks counted (a building's baseplates, not the car before it). */
    private static BlockPos baseFor(Instructions set, BlockPos corner, int turns, int scale, double least) {
        AABB all = footprint(set, turns, scale, least);
        return corner.offset(-(int) Math.floor(all.minX + 0.02), -(int) Math.floor(all.minY + 0.3), -(int) Math.floor(all.minZ + 0.02));
    }

    private static AABB footprint(Instructions set, int turns, int scale, double least) {
        AABB all = null;
        for (List<Planned> step : set.steps()) {
            for (Planned p : step) {
                AABB b = Model.place(p, BlockPos.ZERO, turns, scale).box();
                if (b.getXsize() * b.getZsize() >= least) {
                    all = all == null ? b : all.minmax(b);
                }
            }
        }
        return all;
    }

    /** Builds a set's first {@code steps} steps; returns the base it stands on. */
    private static BlockPos put(ServerLevel level, String name, BlockPos corner, int turns, int scale, int steps) {
        return put(level, name, corner, turns, scale, steps, 0);
    }

    private static BlockPos put(ServerLevel level, String name, BlockPos corner, int turns, int scale, int steps, double least) {
        return put(level, name, set(name), corner, turns, scale, steps, least);
    }

    /** A whole set in the middle of some tables ({@code wide} by {@code deep} blocks from {@code corner}), to the nearest stud. */
    private static void centred(ServerLevel level, String name, BlockPos corner, double wide, double deep, int turns, int scale, double least) {
        Instructions set = set(name);
        AABB b = footprint(set, turns, scale, least);
        int stud = dev.studworks.brick.Mould.STUD;
        // (the shift in the world, turned back into the model's own frame)
        var by = new org.joml.Vector3f(Math.round((wide / 2 - b.getCenter().x) * scale) * stud, 0, Math.round((deep / 2 - b.getCenter().z) * scale) * stud);
        new org.joml.Quaternionf().rotationY((float) (-Math.PI / 2 * turns)).transform(by);
        List<List<Planned>> steps = set.steps().stream().map(s -> s.stream().map(p -> new Planned(p.mould(), p.part(), p.colour(),
                p.x() + Math.round(by.x), p.y(), p.z() + Math.round(by.z), p.qx(), p.qy(), p.qz(), p.qw())).toList()).toList();
        Instructions moved = new Instructions(set.name(), steps);
        AABB now = footprint(moved, turns, scale, least);
        Studworks.LOGGER.info("Showcase: {} centred: x {} to {} of {}, z {} to {} of {}", name, now.minX, now.maxX, wide, now.minZ, now.maxZ, deep);
        put(level, name, moved, corner.offset(0, -(int) Math.floor(now.minY + 0.3), 0), turns, scale, 999, -1);
    }

    /** With {@code least} under 0 the corner is the base itself. */
    private static BlockPos put(ServerLevel level, String name, Instructions set, BlockPos corner, int turns, int scale, int steps, double least) {
        BlockPos at = least < 0 ? corner : baseFor(set, corner, turns, scale, least);
        var book = new dev.studworks.instructions.BookData(name, set.name(), 0, Optional.of(at), turns, scale);
        int done = 0, all = 0;
        for (int s = 0; s < Math.min(steps, set.steps().size()); s++) {
            for (Planned p : set.steps().get(s)) {
                all++;
                BrickWorld.Placed placed = Model.place(p, at, turns, scale);
                if (p.known() && dev.studworks.instructions.SetFit.blocked(level, set, book, placed.owned()) == null && BrickWorld.placeFitted(level, placed.owned())) {
                    done++;
                } else if (!p.known()) {
                    continue;                                   // (the set is shown as the mod can build it)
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
        for (BlockPos p : BlockPos.betweenClosed(base.offset(WEST, 0, -8), base.offset(EAST, HIGH, 17))) {
            if (!level.getBlockState(p).isAir()) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
            }
        }
        for (BlockPos p : BlockPos.betweenClosed(base.offset(WEST, -1, -8), base.offset(EAST, -1, 17))) {
            level.setBlock(p, Blocks.GRASS_BLOCK.defaultBlockState(), 2 | 16);   // (grass under a solid block turns to dirt)
        }
        level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withSuppressedOutput(), "kill @e[type=item]");
        level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withSuppressedOutput(), "kill @e[type=villager,tag=show]");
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
        for (int dx = WEST; dx <= EAST; dx++) {
            for (int dz = -13; dz <= 17; dz++) {
                for (int dy = 0; dy < (SETS ? HIGH : 6); dy++) {
                    level.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 2 | 16);
                }
                level.setBlock(base.offset(dx, -1, dz), Blocks.GRASS_BLOCK.defaultBlockState(), 2 | 16);
                if (level.getBlockState(base.offset(dx, -2, dz)).isAir()) {
                    level.setBlock(base.offset(dx, -2, dz), Blocks.DIRT.defaultBlockState(), 2 | 16);
                }
            }
        }
        if (!SETS) {
            scene(level);
        }

        double x = base.getX(), z = base.getZ();
        Consumer<ServerLevel> as = l -> {};
        Consumer<Minecraft> none = mc -> {};
        if (SETS) {
            // (sets:truck,train: only those)
            String only = System.getProperty("studworks.showViews").replaceAll("^sets:?", "").replace(',', '|');
            views = sets(x, y, z, as, mc -> {}).stream().filter(v -> v.name().matches("(" + only + ").*")).toList();
            return;
        }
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
                new View("files", new Vec3(x + 4.0, y + 2.7, z - 2.4), 0f, 20f, true, as, mc -> mc.gui.setScreen(new BookScreen(0))),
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
        views.addAll(special(x, y, z, as, none));
        List<View> dusk = List.of(new View("dusk", new Vec3(x + 5.6, y + 2.2, z - 5.0), 0f, 2f, false, l -> {
            clear(l);
            scene(l);
            l.getServer().getCommands().performPrefixedCommand(l.getServer().createCommandSourceStack().withSuppressedOutput(), "time set 12700");
        }, none));
        views.addAll(dusk);
        String only = System.getProperty("studworks.showViews", "").replace(',', '|');
        if (!only.isEmpty()) {
            views = views.stream().filter(v -> v.name().matches("(" + only + ").*")).toList();
        }
    }

    /** Real sets, built from their files. */
    private static List<View> sets(double x, double y, double z, Consumer<ServerLevel> as, Consumer<Minecraft> none) {
        List<View> out = new ArrayList<>();
        Vec3 street = new Vec3(x + 4, y + 4.6, z - 12.5);
        shots(out, "street", street, 0f, 0f, l -> {
            clear(l);
            hold(l, ItemStack.EMPTY);
            street(l, base.offset(-12, 0, 2), 4, 8);
            villager(l, 1.5, 0, 0.8, 180);
            villager(l, 10.5, 0, 0.2, 140);
        });
        out.add(new View("street_low", new Vec3(x + 21.5, y + 2.2, z - 3.5), 62f, -9f, false, as, none));
        out.add(new View("street_left", new Vec3(x - 13.5, y + 2.2, z - 3.5), -62f, -9f, false, as, none));
        out.add(new View("street_shop", new Vec3(x + 0.5, y + 2.6, z - 5), 0f, -8f, false, as, none));
        shots(out, "banner", new Vec3(x + 4, y + 4.6, z - 16.5), 0f, 0f, l -> {
            clear(l);
            hold(l, ItemStack.EMPTY);
            street(l, base.offset(-12, 0, 2), 4, 8);
            villager(l, -8.0, 0, 0.8, 190);
            villager(l, 16.5, 0, 0.8, 170);
        });
        // Sets of every kind together: a cafe, a house, a lighthouse and a truck.
        shots(out, "village", new Vec3(x + 3.5, y + 2.6, z - 7.2), 0f, -11f, l -> {
            clear(l);
            hold(l, ItemStack.EMPTY);
            put(l, "5770", base.offset(-9, 0, 2), 2, 4, 999);
            put(l, "4955", base.offset(-2, 0, -2), 2, 4, 999);
            put(l, "10182", base.offset(3, 0, 2), 1, 4, 999, 30);
            put(l, "5891", base.offset(12, 0, 2), 2, 4, 999);
            villager(l, 5.2, 0, -0.6, 180);
        });
        out.add(new View("village_low", new Vec3(x + 9.5, y + 2.2, z - 7.5), 30f, -8f, false, as, none));
        out.add(new View("village_left", new Vec3(x - 4.5, y + 2.4, z - 7.5), -26f, -7f, false, as, none));
        shots(out, "table", new Vec3(x + 4, y + 2.1, z - 1.6), 0f, 14f, l -> {
            clear(l);
            int i = 0;
            for (String n : List.of("10218", "Corner shop", "10197", "10182")) {
                level(l, base.offset(2 + i, 0, 0));
                level(l, base.offset(2 + i, 0, 1));          // (two deep: the fire engine stands before its station)
                centred(l, n, base.offset(2 + i++, 1, 0), 1, 2, 1, 32, 30.0 / 64);
            }
        });
        shots(out, "houses", new Vec3(x + 4, y + 3.4, z - 4.6), 0f, 6f, l -> {
            clear(l);
            put(l, "5771", base.offset(-7, 0, 0), 2, 4, 999);
            put(l, "5891", base.offset(3, 0, 0), 2, 4, 999);
            put(l, "31009", base.offset(11, 0, 0), 2, 4, 999);
        });
        shots(out, "truck_set", new Vec3(x + 9.6, y + 2.0, z - 4.2), 38f, 2f, l -> {
            clear(l);
            put(l, "4955", base, 1, 4, 999);
        });
        shots(out, "train", new Vec3(x - 4.4, y + 1.9, z - 1.2), -62f, 4f, l -> {
            clear(l);
            put(l, "10194", base.offset(-4, 0, 1), 1, 4, 999);
        });
        out.add(new View("train_side", new Vec3(x + 3, y + 1.9, z - 3.2), 0f, 4f, false, as, none));
        shots(out, "island", new Vec3(x + 3, y + 3.6, z - 6.5), 0f, -4f, l -> {
            clear(l);
            put(l, "5770", base, 2, 4, 999);
        });
        Vec3 site = new Vec3(x + 4, y + 4.9, z - 3.6);
        int step = busy("Corner shop", 150, 240);
        shots(out, "build", site, 0f, 25f, l -> {
            clear(l);
            half = put(l, "Corner shop", base, 1, 4, step, 30);
            hold(l, new ItemStack(SWRegistry.INSTRUCTION_BOOK.get()));
        });
        out.add(new View("build_import", site, 0f, 25f, true, as, mc -> {
            try {
                BookScreen.importFile(0, file("Corner shop"));
            } catch (IOException e) {
                Studworks.LOGGER.error("Showcase: the set couldn't be imported", e);
            }
        }));
        out.add(new View("build_wait", site, 0f, 25f, true, as, mc -> {
            ClientPacketDistributor.sendToServer(new BookNetwork.SetBase(0, Optional.of(half), 1, 4));
            ClientPacketDistributor.sendToServer(new BookNetwork.SetStep(0, step));
        }));
        out.add(new View("build_step", site, 0f, 25f, true, as, none));
        return out;
    }

    /** A view after two more from the same place, for the many pieces to be drawn. */
    private static void shots(List<View> out, String name, Vec3 eye, float yaw, float pitch, Consumer<ServerLevel> stage) {
        out.add(new View(name + "_ready", eye, yaw, pitch, false, stage, mc -> {}));
        out.add(new View(name + "_wait", eye, yaw, pitch, false, l -> {}, mc -> {}));
        out.add(new View(name, eye, yaw, pitch, false, l -> {}, mc -> {}));
    }

    /** The step with the most pieces between two steps of a set (0-based). */
    private static int busy(String name, int from, int to) {
        List<List<Planned>> steps = set(name).steps();
        int best = from;
        for (int i = from; i < Math.min(to, steps.size()); i++) {
            if (steps.get(i).size() > steps.get(best).size()) {
                best = i;
            }
        }
        return best;
    }

    /** Four buildings side by side, {@code wide} blocks each. */
    private static void street(ServerLevel l, BlockPos at, int scale, int wide) {
        int i = 0;
        for (String n : List.of("10218", "Corner shop", "10197", "10182")) {
            put(l, n, at.offset(wide * i++, 0, 0), 1, scale, 999, 30.0 * wide * wide / 64);
        }
    }

    /** What sets the mod apart: one set at any size, every piece there is, every colour, Technic. */
    private static List<View> special(double x, double y, double z, Consumer<ServerLevel> as, Consumer<Minecraft> none) {
        return List.of(
                new View("hero_ready", new Vec3(x + 4.6, y + 3.2, z - 9.0), 0f, 6f, false, l -> {
                    clear(l);
                    hold(l, ItemStack.EMPTY);
                    put(l, "cottage", base, 2, 4, 99);
                    put(l, "cottage", base.offset(-5, 0, 0), 2, 8, 99);
                    put(l, "cottage", base.offset(-3, 0, -3), 2, 16, 99);
                    put(l, "cottage", base.offset(0, 0, -5), 2, 32, 99);
                    put(l, "truck", base.offset(11, 0, 1), 2, 1, 99);
                    put(l, "truck", base.offset(10, 0, -3), 2, 4, 99);
                    villager(l, 9.0, 0, -0.6, 180);
                }, none),
                new View("hero", new Vec3(x + 4.6, y + 3.2, z - 9.0), 0f, 6f, false, as, none),
                new View("tiny_ready", new Vec3(x + 0.7, y + 2.2, z - 5.2), -8f, 13f, false, l -> {
                    clear(l);
                    put(l, "cottage", base, 2, 4, 99);
                    level(l, base.offset(-1, 0, -3));
                    centred(l, "cottage", base.offset(-1, 1, -3), 1, 1, 2, 32, 0);
                }, none),
                new View("tiny", new Vec3(x + 0.7, y + 2.2, z - 5.2), -8f, 13f, false, as, none),
                new View("giant_ready", new Vec3(x + 6.6, y + 2.3, z - 5.6), 0f, -6f, false, l -> {
                    clear(l);
                    put(l, "cottage", base, 2, 2, 99);
                    villager(l, 7.0, 0.1, 3.6, 180);
                }, none),
                new View("giant", new Vec3(x + 6.6, y + 2.3, z - 5.6), 0f, -6f, false, as, none),
                new View("pieces_ready", new Vec3(x + 4.0, y + 8.0, z - 12.0), 0f, 31f, false, l -> {
                    clear(l);
                    everyPiece(l);
                }, none),
                new View("pieces_wait", new Vec3(x + 4.0, y + 8.0, z - 12.0), 0f, 31f, false, as, none),
                new View("pieces", new Vec3(x + 4.0, y + 8.0, z - 12.0), 0f, 31f, false, as, none),
                new View("pieces_low", new Vec3(x + 4.3, y + 2.7, z - 4.0), 0f, 22f, false, as, none),
                new View("some_ready", new Vec3(x + 4.5, y + 2.7, z - 2.0), 0f, 24f, false, l -> {
                    clear(l);
                    somePieces(l);
                }, none),
                new View("some_wait", new Vec3(x + 4.5, y + 2.7, z - 2.0), 0f, 24f, false, as, none),
                new View("some", new Vec3(x + 4.5, y + 2.7, z - 2.0), 0f, 24f, false, as, none),
                new View("colours", new Vec3(x + 4.0, y + 3.5, z - 3.3), 0f, 22f, false, l -> {
                    clear(l);
                    everyColour(l);
                }, none));
    }

    private static void level(ServerLevel l, BlockPos at) {
        l.setBlock(at, Blocks.CRAFTING_TABLE.defaultBlockState(), 3);
    }

    /** A villager standing still, to tell the size of things by. */
    private static void villager(ServerLevel level, double dx, double dy, double dz, int yaw) {
        level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withSuppressedOutput(),
                String.format(java.util.Locale.ROOT, "summon minecraft:villager %.2f %.2f %.2f {NoAI:1b,Silent:1b,Tags:[\"show\"],Rotation:[%df,0f]}",
                        base.getX() + dx, base.getY() + dy, base.getZ() + dz, yaw));
    }

    /** A piece with its lowest north-west corner at a place measured from the base, in blocks. */
    private static boolean lay(ServerLevel level, int mould, int colour, int scale, double dx, double dy, double dz) {
        AABB b = new BrickWorld.Placed(BlockPos.ZERO, new dev.studworks.brick.Piece(mould, colour, 0, 0, 0, 0, 0, 0, 1, scale)).box();
        int l = dev.studworks.brick.Mould.STUD * scale;
        double x = base.getX() + dx - b.minX, y = base.getY() + dy - b.minY, z = base.getZ() + dz - b.minZ;
        BlockPos cell = BlockPos.containing(x, y, z);
        return BrickWorld.place(level, new BrickWorld.Placed(cell, new dev.studworks.brick.Piece(mould, colour,
                (float) ((x - cell.getX()) * l), (float) ((y - cell.getY()) * l), (float) ((z - cell.getZ()) * l), 0, 0, 0, 1, scale)));
    }

    /** The solid colours from red round to red again, the greys left out. */
    private static List<Integer> rainbow() {
        List<Integer> all = new ArrayList<>();
        for (int i = 0; i < dev.studworks.brick.Palette.ALL.size(); i++) {
            var c = dev.studworks.brick.Palette.get(i);
            float[] h = hsb(c.rgb());
            if (!c.transparent() && h[1] > 0.55f && h[2] > 0.5f) {
                all.add(i);
            }
        }
        all.sort(Comparator.comparing(i -> hsb(dev.studworks.brick.Palette.get(i).rgb())[0]));
        return all;
    }

    private static float[] hsb(int rgb) {
        return java.awt.Color.RGBtoHSB(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, null);
    }

    /** Every piece the mod has, at half size: the small ones in front, in the colours of the rainbow from side to side. */
    private static void everyPiece(ServerLevel level) {
        int scale = 8;
        double width = 27.5, gap = 0.09;
        record Size(int mould, AABB box) {}
        List<Size> all = new ArrayList<>();
        for (int i = 0; i < Moulds.ALL.size(); i++) {
            all.add(new Size(i, new BrickWorld.Placed(BlockPos.ZERO, new dev.studworks.brick.Piece(i, 0, 0, 0, 0, 0, 0, 0, 1, scale)).box()));
        }
        all.sort(Comparator.comparingDouble(s -> s.box().getZsize() + 0.6 * s.box().getYsize()));
        List<Integer> colours = rainbow();
        double x = 0, z = -8, deep = 0;
        int done = 0;
        for (Size s : all) {
            if (x + s.box().getXsize() > width) {
                x = 0;
                z += deep + gap;
                deep = 0;
            }
            int colour = colours.get((int) Math.min(colours.size() - 1, (x + s.box().getXsize() / 2) / width * colours.size()));
            if (lay(level, s.mould(), colour, scale, x - 9.7, 0, z)) {
                done++;
            } else {
                Studworks.LOGGER.warn("Showcase: {} doesn't go in the field", Moulds.get(s.mould()).key());
            }
            x += s.box().getXsize() + gap;
            deep = Math.max(deep, s.box().getZsize());
        }
        Studworks.LOGGER.info("Showcase: every piece: {} of {}, {} blocks deep", done, all.size(), z + deep + 8);
    }

    /** Some of the pieces nobody expects, small ones in front. */
    private static void somePieces(ServerLevel level) {
        String[] rows = {
                "40234 7,11602 25,92586 6,87621 13,5904 5,11127 41,48812 71,38801 10,67337 1",
                "95354 72,3648b 4,4790 70,4738a 70,3649 14,56908 71,14518 71,30150 28",
                "2551 6,87752 43,3403c01 1,4285b 15,30239 2,98835 4,4617b 25",
                "3470 2,60808 19,3471 288,4594 47,6082 72,3778 10,47674 25,7307 15,2566 2,41897 0"};
        double z = 0;
        for (String row : rows) {
            List<String[]> parts = java.util.Arrays.stream(row.split(",")).map(p -> p.split(" ")).filter(p -> {
                boolean known = Moulds.byPart(p[0]) >= 0;
                if (!known) {
                    Studworks.LOGGER.warn("Showcase: no piece {}", p[0]);
                }
                return known;
            }).toList();
            List<AABB> boxes = parts.stream().map(p -> new BrickWorld.Placed(BlockPos.ZERO,
                    new dev.studworks.brick.Piece(Moulds.byPart(p[0]), 0, 0, 0, 0, 0, 0, 0, 1, 4)).box()).toList();
            double gap = 0.3, x = 4.5 - (boxes.stream().mapToDouble(AABB::getXsize).sum() + gap * (boxes.size() - 1)) / 2;
            double deep = boxes.stream().mapToDouble(AABB::getZsize).max().orElse(0);
            for (int i = 0; i < parts.size(); i++) {
                int ldraw = Integer.parseInt(parts.get(i)[1]), colour = 0;
                for (int c = 0; c < dev.studworks.brick.Palette.ALL.size(); c++) {
                    colour = dev.studworks.brick.Palette.get(c).ldraw() == ldraw ? c : colour;
                }
                if (!lay(level, Moulds.byPart(parts.get(i)[0]), colour, 4, x, 0, z + (deep - boxes.get(i).getZsize()) / 2)) {
                    Studworks.LOGGER.warn("Showcase: {} doesn't go among the some", parts.get(i)[0]);
                }
                x += boxes.get(i).getXsize() + gap;
            }
            z += deep + 0.35;
        }
    }

    /** A 2 x 4 brick in every colour, in steps: eight across, the see-through ones on top. */
    private static void everyColour(ServerLevel level) {
        List<Integer> all = new ArrayList<>();
        for (int i = 0; i < dev.studworks.brick.Palette.ALL.size(); i++) {
            all.add(i);
        }
        all.sort(Comparator.<Integer>comparingInt(i -> dev.studworks.brick.Palette.get(i).transparent() ? 1 : 0)
                .thenComparingInt(i -> hsb(dev.studworks.brick.Palette.get(i).rgb())[1] < 0.2f ? 0 : 1)
                .thenComparingDouble(i -> hsb(dev.studworks.brick.Palette.get(i).rgb())[0]));
        int mould = Moulds.byPart("3001");
        for (int i = 0; i < all.size(); i++) {
            int row = i / 8;
            for (int h = 0; h <= row; h++) {
                lay(level, mould, all.get(i), 4, i % 8, h * 0.3, row * 0.5);
            }
        }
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
