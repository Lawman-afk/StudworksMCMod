package dev.studworks.brick;

import java.util.Map;

/**
 * Which studs are hollow (open studs: a bar's end goes in), by part: each hollow stud's base in the part's own LDraw
 * frame (x, y, z triples), from the LDraw files (their stud2, stud2a, stud6 and stud17a studs; read 2026-12-20).
 */
final class HollowStuds {
    static final Map<String, float[]> BY_PART = Map.ofEntries(
            Map.entry("3794b", new float[] {0, 0, 0}),
            Map.entry("87580", new float[] {0, 0, 0}),
            Map.entry("3062b", new float[] {0, 0, 0}),
            Map.entry("87087", new float[] {0, 10, -10}),
            Map.entry("4070", new float[] {0, 10, -6}),
            Map.entry("11211", new float[] {-10, 10, -10, 10, 10, -10}),
            Map.entry("30414", new float[] {-30, 10, -10, -10, 10, -10, 10, 10, -10, 30, 10, -10}),
            Map.entry("3660", new float[] {10, 4, -20, -10, 4, -20}),
            Map.entry("3665", new float[] {0, 4, -20}),
            Map.entry("99781", new float[] {10, 10, -14, -10, 10, -14}),
            Map.entry("99780", new float[] {10, -2, -14, -10, -2, -14}),
            Map.entry("44728", new float[] {10, 10, -14, -10, 10, -14, -10, 30, -14, 10, 30, -14}),
            Map.entry("4460b", new float[] {0, 0, 0}),
            Map.entry("3747b", new float[] {10, 0, -20, 10, 0, -40, -10, 0, -20, -10, 0, -40}),
            Map.entry("34103", new float[] {-10, 0, 0, 10, 0, 0}),
            Map.entry("18674", new float[] {0, 0, 0}),
            Map.entry("99207", new float[] {10, -2, -14, -10, -2, -14, 10, -22, -14, -10, -22, -14}),
            Map.entry("36841", new float[] {0, 10, -14}),
            Map.entry("36840", new float[] {0, -2, -14}),
            Map.entry("73825", new float[] {0, -22, -14, 0, -2, -14}),
            Map.entry("47905", new float[] {0, 10, -10, 0, 10, 10}),
            Map.entry("4733", new float[] {0, 0, 0, 10, 10, 0, 0, 10, -10, -10, 10, 0, 0, 10, 10}),
            Map.entry("52107", new float[] {-10, 10, -10, 10, 10, -10, 10, 10, 10, -10, 10, 10}),
            Map.entry("32952", new float[] {0, 10, -10, 0, 30, -10}),
            Map.entry("22885", new float[] {-10, 10, -10, -10, 30, -10, 10, 10, -10, 10, 30, -10}),
            Map.entry("4589", new float[] {0, 0, 0}),
            Map.entry("3942c", new float[] {0, 0, 0}),
            Map.entry("79389", new float[] {0, 10, -14, 0, 30, -14}),
            Map.entry("2436", new float[] {30, 10, -14, 10, 10, -14, -10, 10, -14, -30, 10, -14}),
            Map.entry("93274", new float[] {-30, 10, -14, -30, 30, -14, -10, 10, -14, -10, 30, -14, 10, 10, -14, 10, 30, -14, 30, 10, -14, 30, 30, -14}),
            Map.entry("2454b", new float[] {10, 0, 0, -10, 0, 0}),
            Map.entry("6541", new float[] {0, 0, 0}),
            Map.entry("3700", new float[] {10, 0, 0, -10, 0, 0}),
            Map.entry("32000", new float[] {10, 0, 0, -10, 0, 0}),
            Map.entry("3701", new float[] {30, 0, 0, 10, 0, 0, -10, 0, 0, -30, 0, 0}),
            Map.entry("3894", new float[] {30, 0, 0, 50, 0, 0, 10, 0, 0, -10, 0, 0, -30, 0, 0, -50, 0, 0}),
            Map.entry("3702", new float[] {30, 0, 0, 50, 0, 0, 70, 0, 0, 10, 0, 0, -10, 0, 0, -30, 0, 0, -50, 0, 0, -70, 0, 0}),
            Map.entry("2730", new float[] {30, 0, 0, 50, 0, 0, 70, 0, 0, 90, 0, 0, 10, 0, 0, -10, 0, 0, -30, 0, 0, -50, 0, 0, -70, 0, 0, -90, 0, 0}),
            Map.entry("3895", new float[] {30, 0, 0, 50, 0, 0, 70, 0, 0, 90, 0, 0, 110, 0, 0, 10, 0, 0, -10, 0, 0, -30, 0, 0, -50, 0, 0, -70, 0, 0, -90, 0, 0, -110, 0, 0}),
            Map.entry("3703", new float[] {30, 0, 0, 50, 0, 0, 70, 0, 0, 90, 0, 0, 110, 0, 0, 130, 0, 0, 150, 0, 0, 10, 0, 0, -10, 0, 0, -30, 0, 0, -50, 0, 0, -70, 0, 0, -90, 0, 0, -110, 0, 0, -130, 0, 0, -150, 0, 0}),
            Map.entry("4081b", new float[] {4, 2, -20, -4, 2, -20}),
            Map.entry("32828", new float[] {0, 0, 0}),
            Map.entry("35480", new float[] {10, 0, 0, -10, 0, 0}),
            Map.entry("86996", new float[] {0, 0, 0}),
            Map.entry("60475b", new float[] {0, 0, 0}));

    private HollowStuds() {}
}
