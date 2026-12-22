package dev.studworks.devworld;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import dev.studworks.Studworks;
import dev.studworks.brick.BrickWorld;
import dev.studworks.brick.Moulds;
import dev.studworks.instructions.Instructions;
import dev.studworks.instructions.LDrawReader;
import dev.studworks.instructions.Model;
import dev.studworks.instructions.Planned;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * Real sets' files built in the air piece by piece, by the rules a player's own hand meets: what the mod lacks, and what
 * is refused and by which piece. {@code -PauditSets=<folder>} on runShowcase.
 */
final class SetAudit {
    static final String FOLDER = System.getProperty("studworks.auditSets", "");

    private SetAudit() {}

    static void run(ServerLevel level, BlockPos base) {
        List<Path> files;
        try (Stream<Path> s = Files.list(Path.of(FOLDER))) {
            files = s.filter(f -> f.toString().matches(".*\\.(ldr|mpd|io)")).sorted().toList();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        Thread me = Thread.currentThread();
        Map<String, Integer> where = new java.util.concurrent.ConcurrentHashMap<>();
        Thread sampler = new Thread(() -> sample(me, where), "set audit sampler");
        sampler.setDaemon(true);
        sampler.start();
        int at = 0;
        for (Path f : files) {
            try {
                one(level, f, new BlockPos(base.getX() + 20 * (at % 4), 200, base.getZ() + 20 * (at / 4)));
            } catch (IOException | RuntimeException e) {
                Studworks.LOGGER.error("Audit: {} failed", f.getFileName(), e);
            }
            at++;
        }
        sampler.interrupt();
        where.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(12)
                .forEach(e -> Studworks.LOGGER.info("Audit: time {} {}", e.getValue(), e.getKey()));
    }

    /** Where the time goes: the audited thread's calls, twenty times a second. */
    private static void sample(Thread of, Map<String, Integer> where) {
        try {
            while (true) {
                Thread.sleep(50);
                StringBuilder b = new StringBuilder();
                int n = 0;
                for (StackTraceElement e : of.getStackTrace()) {
                    if (e.getClassName().endsWith("SetAudit")) {
                        break;
                    }
                    if (n++ < 40 && (n < 3 || e.getClassName().startsWith("dev.studworks") || e.getMethodName().matches("setBlock.*|sendBlock.*|.*[Ss]hape.*|.*[Ll]ight.*"))) {
                        b.append(e.getClassName().replaceAll(".*\\.", "")).append('.').append(e.getMethodName()).append(':').append(e.getLineNumber()).append(" < ");
                    }
                }
                where.merge(b.toString(), 1, Integer::sum);
            }
        } catch (InterruptedException e) {
            // done
        }
    }

    private static void one(ServerLevel level, Path file, BlockPos at) throws IOException {
        long start = System.nanoTime();
        Instructions set = LDrawReader.read(file.getFileName().toString(), Files.readAllBytes(file));
        Map<String, Integer> why = new HashMap<>();
        var book = new dev.studworks.instructions.BookData(file.toString(), set.name(), 0, java.util.Optional.of(at), 0, 4);
        Map<String, Long> slow = new HashMap<>();
        long checks = 0, slowest = 0;
        int known = 0, done = 0, built = 0;
        for (List<Planned> step : set.steps()) {
            for (Planned p : step) {
                if (!p.known()) {
                    continue;
                }
                known++;
                BrickWorld.Placed placed = Model.place(p, at, 0, 4).owned();
                long t = System.nanoTime();
                String no = dev.studworks.instructions.SetFit.blocked(level, set, book, placed);
                t = System.nanoTime() - t;
                checks += t;
                if (t > 5_000_000) {
                    slow.merge(p.part(), t / 1_000_000, Long::sum);
                    slowest = Math.max(slowest, t);
                }
                if (no == null) {
                    BrickWorld.placeFitted(level, placed);
                    done++;
                    built += Model.built(level, p, at, 0, 4) ? 1 : 0;
                } else {
                    BrickWorld.Placed other = no.equals("piece") ? BrickWorld.inTheWay(level, placed) : null;
                    why.merge(no + " " + p.part() + (other == null ? "" : " by " + Moulds.get(other.piece().mould()).key()), 1, Integer::sum);
                }
            }
        }
        Studworks.LOGGER.info("Audit: {} steps {} pieces {} known {} placed {} seen as built {} in {} ms", set.name(), set.steps().size(),
                set.pieceCount(), known, done, built, (System.nanoTime() - start) / 1_000_000);
        Studworks.LOGGER.info("Audit: {} checks {} ms, slowest {} ms; over 5 ms, by part: {}", set.name(), checks / 1_000_000, slowest / 1_000_000,
                slow.entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(14).toList());
        Studworks.LOGGER.info("Audit: {} lacks {}", set.name(), set.missing());
        why.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(60)
                .forEach(e -> Studworks.LOGGER.info("Audit: {} refused {} x {}", set.name(), e.getValue(), e.getKey()));
    }
}
