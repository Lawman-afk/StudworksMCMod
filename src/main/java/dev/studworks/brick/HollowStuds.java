package dev.studworks.brick;

import java.util.Map;

/**
 * Which studs are hollow (open studs: a bar's end goes in), by part, from the LDraw files (their stud2, stud2a, stud6
 * and stud17a studs; read 2026-12-20): each as its base in the part's own LDraw frame and how deep a bar goes in from
 * the stud's top, measured down its axis in the part's geometry (x, y, z, depth); a negative depth is a hole right
 * through the part, that long.
 */
final class HollowStuds {
    static final Map<String, float[]> BY_PART = Map.ofEntries(
            Map.entry("3794b", new float[] {0, 0, 0, 4}),
            Map.entry("87580", new float[] {0, 0, 0, 4}),
            Map.entry("3062b", new float[] {0, 0, 0, -28}),
            Map.entry("87087", new float[] {0, 10, -10, 20}),
            Map.entry("4070", new float[] {0, 10, -6, -20}),
            Map.entry("11211", new float[] {-10, 10, -10, 20, 10, 10, -10, 20}),
            Map.entry("30414", new float[] {-30, 10, -10, 20, -10, 10, -10, 20, 10, 10, -10, 20, 30, 10, -10, 20}),
            Map.entry("3660", new float[] {10, 4, -20, 10, -10, 4, -20, 10}),
            Map.entry("3665", new float[] {0, 4, -20, 10}),
            Map.entry("99781", new float[] {10, 10, -14, 4, -10, 10, -14, 4}),
            Map.entry("99780", new float[] {10, -2, -14, 4, -10, -2, -14, 4}),
            Map.entry("44728", new float[] {10, 10, -14, 4, -10, 10, -14, 4, -10, 30, -14, 4, 10, 30, -14, 4}),
            Map.entry("4460b", new float[] {0, 0, 0, 4}),
            Map.entry("3747b", new float[] {10, 0, -20, 20.2f, 10, 0, -40, 9.7f, -10, 0, -20, 20.2f, -10, 0, -40, 9.7f}),
            Map.entry("34103", new float[] {-10, 0, 0, 4, 10, 0, 0, 4}),
            Map.entry("18674", new float[] {0, 0, 0, -12}),
            Map.entry("99207", new float[] {10, -2, -14, 4, -10, -2, -14, 4, 10, -22, -14, 4, -10, -22, -14, 4}),
            Map.entry("36841", new float[] {0, 10, -14, 4}),
            Map.entry("36840", new float[] {0, -2, -14, 4}),
            Map.entry("73825", new float[] {0, -22, -14, 4, 0, -2, -14, 4}),
            Map.entry("47905", new float[] {0, 10, -10, -28, 0, 10, 10, -28}),
            Map.entry("4733", new float[] {0, 0, 0, -28, 10, 10, 0, -28, 0, 10, -10, -28, -10, 10, 0, -28, 0, 10, 10, -28}),
            Map.entry("52107", new float[] {-10, 10, -10, -28, 10, 10, -10, -28, 10, 10, 10, -28, -10, 10, 10, -28}),
            Map.entry("32952", new float[] {0, 10, -10, 4, 0, 30, -10, 4}),
            Map.entry("22885", new float[] {-10, 10, -10, 4, -10, 30, -10, 4, 10, 10, -10, 4, 10, 30, -10, 4}),
            Map.entry("4589", new float[] {0, 0, 0, -28}),
            Map.entry("3942c", new float[] {0, 0, 0, -52}),
            Map.entry("79389", new float[] {0, 10, -14, 4, 0, 30, -14, 4}),
            Map.entry("2436", new float[] {30, 10, -14, 4, 10, 10, -14, 4, -10, 10, -14, 4, -30, 10, -14, 4}),
            Map.entry("93274", new float[] {-30, 10, -14, 4, -30, 30, -14, 4, -10, 10, -14, 4, -10, 30, -14, 4, 10, 10, -14, 4, 10, 30, -14, 4, 30, 10, -14, 4, 30, 30, -14, 4}),
            Map.entry("2454b", new float[] {10, 0, 0, 4, -10, 0, 0, 4}),
            Map.entry("6541", new float[] {0, 0, 0, 4}),
            Map.entry("3700", new float[] {10, 0, 0, 4, -10, 0, 0, 4}),
            Map.entry("32000", new float[] {10, 0, 0, 4, -10, 0, 0, 4}),
            Map.entry("3701", new float[] {30, 0, 0, 4, 10, 0, 0, 4, -10, 0, 0, 4, -30, 0, 0, 4}),
            Map.entry("3894", new float[] {30, 0, 0, 4, 50, 0, 0, 4, 10, 0, 0, 4, -10, 0, 0, 4, -30, 0, 0, 4, -50, 0, 0, 4}),
            Map.entry("3702", new float[] {30, 0, 0, 4, 50, 0, 0, 4, 70, 0, 0, 4, 10, 0, 0, 4, -10, 0, 0, 4, -30, 0, 0, 4, -50, 0, 0, 4, -70, 0, 0, 4}),
            Map.entry("2730", new float[] {30, 0, 0, 4, 50, 0, 0, 4, 70, 0, 0, 4, 90, 0, 0, 4, 10, 0, 0, 4, -10, 0, 0, 4, -30, 0, 0, 4, -50, 0, 0, 4, -70, 0, 0, 4, -90, 0, 0, 4}),
            Map.entry("3895", new float[] {30, 0, 0, 4, 50, 0, 0, 4, 70, 0, 0, 4, 90, 0, 0, 4, 110, 0, 0, 4, 10, 0, 0, 4, -10, 0, 0, 4, -30, 0, 0, 4, -50, 0, 0, 4, -70, 0, 0, 4, -90, 0, 0, 4, -110, 0, 0, 4}),
            Map.entry("3703", new float[] {30, 0, 0, 4, 50, 0, 0, 4, 70, 0, 0, 4, 90, 0, 0, 4, 110, 0, 0, 4, 130, 0, 0, 4, 150, 0, 0, 4, 10, 0, 0, 4, -10, 0, 0, 4, -30, 0, 0, 4, -50, 0, 0, 4, -70, 0, 0, 4, -90, 0, 0, 4, -110, 0, 0, 4, -130, 0, 0, 4, -150, 0, 0, 4}),
            Map.entry("4081b", new float[] {4, 2, -20, -18, -4, 2, -20, -18}),
            Map.entry("32828", new float[] {0, 0, 0, 4}),
            Map.entry("35480", new float[] {10, 0, 0, -12, -10, 0, 0, -12}),
            Map.entry("86996", new float[] {0, 0, 0, -20}),
            Map.entry("60475b", new float[] {0, 0, 0, 4}),
            Map.entry("3938", new float[] {10, 0, 0, 4, -10, 0, 0, 4}),
            Map.entry("6134", new float[] {10, 0, 0, 4, -10, 0, 0, 4, 10, 0, 20, 4, -10, 0, 20, 4}),
            Map.entry("2654a", new float[] {-10, 0, 10, 4, 10, 0, 10, 4, 10, 0, -10, 4, -10, 0, -10, 4}),
            Map.entry("4274", new float[] {0, 0, 0, -24}),
            Map.entry("4740", new float[] {0, 0, 0, -12}),
            Map.entry("32064a", new float[] {-10, 0, 0, 4, 10, 0, 0, 4}),
            Map.entry("24866", new float[] {0, 0, 0, -12}),
            Map.entry("6587", new float[] {30, 0, 0, 4}),
            Map.entry("32607", new float[] {0, 0, 0, -12}),
            Map.entry("33291", new float[] {0, 0, 0, -12}),
            Map.entry("2423", new float[] {0, 0, 0, -12, -20, 0, -20, -12, 20, 0, -20, -12, -20, 0, -40, -12, 20, 0, -40, -12, 0, 0, -60, -12}),
            Map.entry("2417", new float[] {40, 0, 40, -12, 20, 0, 40, -12, -20, 0, 40, -12, -40, 0, 40, -12, 40, 0, 20, -12, -40, 0, 20, -12, 40, 0, 0, -12, 0, 0, 0, -12, -40, 0, 0, -12, 20, 0, -20, -12, -20, 0, -20, -12, 20, 0, -40, -12, -20, 0, -40, -12, 0, 0, -60, -12}),
            Map.entry("30176", new float[] {0, 0, 0, -28}),
            Map.entry("4495b", new float[] {0, 0, 0, -28}),
            Map.entry("64648", new float[] {0, 0, 0, 24}),
            Map.entry("24201", new float[] {0, 0, 0, 10, 0, 8, 20, 7.8f}),
            Map.entry("99206", new float[] {10, 6, -10, 4, -10, 6, -10, 4}),
            Map.entry("32803", new float[] {-10, 0, 0, 10, -10, 8, 20, 7.8f, 10, 0, 0, 10, 10, 8, 20, 7.8f}),
            Map.entry("4871", new float[] {10, 4, 30, 10, -10, 4, 30, 10, 10, 4, -30, 10, -10, 4, -30, 10}),
            Map.entry("87552", new float[] {-10, 0, 0, 4, 10, 0, 0, 4}),
            Map.entry("18677", new float[] {-10, 0, 0, 4, 10, 0, 0, 4}),
            Map.entry("2817", new float[] {-10, 0, -10, 4, 10, 0, -10, 4, -10, 0, 10, 4, 10, 0, 10, 4}),
            Map.entry("26604", new float[] {0, 10, -10, 20, 10, 10, 0, 20}));

    private HollowStuds() {}
}
