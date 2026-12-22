package dev.studworks.devworld;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import dev.studworks.Studworks;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.event.TickEvent;

/**
 * Development aid, left out of the released jar: breaks grass beside bricks as a player does, with the chunk builder the
 * Fancy preset uses (what a player changes is drawn again within the frame), and measures the frames (the user, 2026-12-22:
 * "The game lags immensley whenever anything is broken. Including normal blocks").
 */
@EventBusSubscriber(value = Dist.CLIENT, modid = Studworks.MODID)
final class BreakLag {
    private static @Nullable String at;
    private static int ticks, broken;
    private static volatile long last;
    private static final List<Long> frames = new ArrayList<>();
    private static final List<BlockPos> holes = new ArrayList<>();
    private static final Map<String, Integer> where = new HashMap<>();
    /** What a frame already 12 ms long is held up by: the calls it is in, innermost first. */
    private static final Map<String, Integer> longFrames = new HashMap<>();
    private static dev.studworks.brick.@Nullable Piece taken;
    private static volatile boolean sampling;
    private static int samples;
    /**
     * By place: the longest frame without the time the whole program stood still in it (us; Java clearing memory with Distant Horizons is
     * 20 ms and more now and then, bricks or none), how many blocks were broken, and the memory the drawing thread asked for, MB.
     */
    static final Map<String, long[]> RESULTS = new LinkedHashMap<>();

    /** Of each frame measured, how long the whole program stood still within it, ms. */
    private static final List<Long> pauses = new ArrayList<>();
    private static long cleared, allocated;

    private BreakLag() {}

    private static final java.util.concurrent.atomic.AtomicLong STILL = new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicLong BEAT = new java.util.concurrent.atomic.AtomicLong();
    private static @Nullable Thread heart;

    /**
     * How long the whole program has stood still, ms, since the first call: a thread of its own that does nothing but look at
     * the clock every millisecond wasn't let run for 6 ms or more (Java clearing memory, or the computer busy elsewhere).
     * Work of the drawing thread, however long, doesn't stop it.
     */
    static long cleared() {
        if (heart == null) {
            BEAT.set(System.nanoTime());
            heart = new Thread(() -> {
                while (true) {
                    try {
                        Thread.sleep(1);
                    } catch (InterruptedException e) {
                        return;
                    }
                    long now = System.nanoTime(), gap = now - BEAT.getAndSet(now);
                    if (gap > 6_000_000) {
                        STILL.addAndGet(gap);
                    }
                }
            }, "Lab heart");
            heart.setDaemon(true);
            heart.setPriority(Thread.MAX_PRIORITY);
            heart.start();
        }
        // (a stop just over that the thread hasn't told of yet)
        long now = System.nanoTime(), gap = now - BEAT.get();
        if (gap > 6_000_000 && BEAT.compareAndSet(now - gap, now)) {
            STILL.addAndGet(gap);
        }
        return STILL.get() / 1_000_000;
    }

    /** What this thread has asked for in memory so far, bytes. */
    private static long allocated() {
        return ((com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean()).getThreadAllocatedBytes(Thread.currentThread().getId());
    }

    static void start(String name) {
        at = name;
        ticks = broken = samples = 0;
        last = 0;
        frames.clear();
        pauses.clear();
        holes.clear();
        where.clear();
        longFrames.clear();
    }

    /** Each tick: after a second to settle, a block every six ticks, then the result. */
    static void tick(Minecraft mc) {
        if (at == null || mc.player == null || mc.level == null || mc.gameMode == null) {
            return;
        }
        int t = ticks++;
        if (t == 30) {
            allocated = allocated();
            sample(Thread.currentThread());
        }
        if (at.equals("break_brick") && t >= 30 && t < 90 && t % 6 == 0) {
            // a brick of the miniature taken, then put back, in turn
            boolean take = t % 12 == 6;
            var server = mc.getSingleplayerServer();
            server.execute(() -> {
                var level = server.overworld();
                if (((Object) level.getBlockEntity(Lab.miniAt())) instanceof dev.studworks.brick.BrickCellBlockEntity cell) {
                    if (take) {
                        int top = cell.pieces().size() - 1;
                        taken = cell.pieces().get(top);
                        dev.studworks.brick.BrickWorld.remove(level, Lab.miniAt(), top);
                    } else if (taken != null) {
                        dev.studworks.brick.BrickWorld.place(level, new dev.studworks.brick.BrickWorld.Placed(Lab.miniAt(), taken));
                        taken = null;
                    }
                }
            });
            broken++;
        } else if (t >= 30 && t < 90 && t % 6 == 0) {
            BlockPos feet = mc.player.blockPosition();
            for (BlockPos p : BlockPos.withinManhattan(feet.below(), 4, 4, 4)) {
                if (p.getY() == feet.getY() - 1 && !p.equals(feet.below()) && mc.level.getBlockState(p).is(Blocks.GRASS_BLOCK)) {
                    holes.add(p.immutable());
                    mc.gameMode.startDestroyBlock(dev.studworks.legacy.J21.last(holes), Direction.UP);
                    mc.gameMode.stopDestroyBlock();
                    broken++;
                    break;
                }
            }
        }
        if (t == 95) {
            sampling = false;
            String name = at;
            StringBuilder held = new StringBuilder();
            for (int i = 0; i < frames.size(); i++) {
                if (frames.get(i) > 12_000_000) {
                    held.append(' ').append(frames.get(i) / 1_000_000).append('(').append(pauses.get(i)).append(')');
                }
            }
            Studworks.LOGGER.info("Lab timing: {} frames over 12 ms (of which the whole program stood still, ms):{}; {} MB asked for by the drawing thread", name, held,
                    (allocated() - allocated) >> 20);
            long[] f = frames.stream().mapToLong(Long::longValue).sorted().toArray();
            long worst = -1;
            for (int i = 0; i < frames.size(); i++) {
                worst = Math.max(worst, frames.get(i) / 1000 - pauses.get(i) * 1000);
            }
            RESULTS.put(at, new long[] {worst, broken, (allocated() - allocated) >> 20});
            StringBuilder top = new StringBuilder();
            where.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(9)
                    .forEach(e -> top.append("\n    ").append(e.getValue() * 100 / Math.max(1, samples)).append("% ").append(e.getKey()));
            Studworks.LOGGER.info("Lab timing: breaking {} grass blocks at {}: {} frames, middle {} us, ten longest {} us{}", broken, at + " (" + dev.studworks.client.Placing.keptFaces() + ")", f.length,
                    f.length == 0 ? 0 : f[f.length / 2] / 1000,
                    Arrays.toString(Arrays.stream(f, Math.max(0, f.length - 10), f.length).map(x -> x / 1000).toArray()), top);
            synchronized (where) {
                longFrames.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(3)
                        .forEach(e -> Studworks.LOGGER.info("Lab timing: {} long frames, {} looks: {}", name, e.getValue(), e.getKey()));
            }
            var server = mc.getSingleplayerServer();
            if (taken != null) {
                dev.studworks.brick.Piece last = taken;
                taken = null;
                server.execute(() -> dev.studworks.brick.BrickWorld.place(server.overworld(), new dev.studworks.brick.BrickWorld.Placed(Lab.miniAt(), last)));
            }
            List<BlockPos> back = List.copyOf(holes);
            server.execute(() -> back.forEach(p -> server.overworld().setBlockAndUpdate(p, Blocks.GRASS_BLOCK.defaultBlockState())));
            at = null;
        }
    }

    /** What the drawing thread is at, looked at every two milliseconds. */
    private static void sample(Thread of) {
        sampling = true;
        Thread s = new Thread(() -> {
            while (sampling) {
                var seen = new java.util.HashSet<String>();
                boolean held = last != 0 && System.nanoTime() - last > 12_000_000;
                StackTraceElement[] stack = of.getStackTrace();
                if (held) {
                    StringBuilder calls = new StringBuilder();
                    Arrays.stream(stack).filter(e -> !e.getClassName().startsWith("java.") && !e.getClassName().startsWith("jdk.")).limit(16)
                            .forEach(e -> calls.append(e.getClassName().substring(e.getClassName().lastIndexOf('.') + 1)).append('.').append(e.getMethodName()).append(" < "));
                    synchronized (where) {
                        longFrames.merge(calls.toString(), 1, Integer::sum);
                    }
                }
                for (StackTraceElement e : stack) {
                    String c = e.getClassName(), n = c.substring(c.lastIndexOf('.') + 1) + "." + e.getMethodName();
                    if (c.startsWith("dev.studworks") || n.contains("compileSync") || n.contains("SectionCompiler.compile") || n.startsWith("Particle")
                            || n.contains("collideBoundingBox") || n.contains("putBlockBakedQuad") || n.contains("sortQuads") || n.contains("tesselateBlock")) {
                        seen.add(n);
                    }
                }
                synchronized (where) {
                    samples++;
                    seen.forEach(n -> where.merge(n, 1, Integer::sum));
                }
                try {
                    Thread.sleep(2);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, "Lab sampler");
        s.setDaemon(true);
        s.start();
    }

    @SubscribeEvent
    static void frame(net.minecraftforge.event.TickEvent.RenderTickEvent e) { if (e.phase != net.minecraftforge.event.TickEvent.Phase.END) return;
        long now = System.nanoTime();
        if (at != null) {
            long c = cleared();
            if (ticks > 30 && last != 0) {
                frames.add(now - last);
                pauses.add(c - cleared);
            }
            cleared = c;
        }
        last = now;
    }
}
