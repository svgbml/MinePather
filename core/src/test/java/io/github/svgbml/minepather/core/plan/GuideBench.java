package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.world.World;

import java.util.Set;

/**
 * Build time and size of the guide map over growing boxes of the forest, then of the rough map over a full
 * {@link PlanArea#COARSE_RADIUS} region. Args: [sizes...], "coarse" for the rough map only, "reuse" (see
 * {@link #reuse}), "slime" (see {@link #slime}), or "mem size height" (see {@link #mem}). The memory columns are
 * what the map keeps after a GC, not what building it allocated.
 */
final class GuideBench {
    public static void main(String[] args) {
        World w = HardRoutes.forest(520, 7);
        if (args.length == 1 && args[0].equals("reuse")) {
            reuse(w);
            return;
        }
        if (args.length == 3 && args[0].equals("mem")) {
            mem(w, Integer.parseInt(args[1]), Integer.parseInt(args[2]));
            return;
        }
        if (args.length == 1 && args[0].equals("slime")) {
            slime(w);
            return;
        }
        boolean coarseOnly = args.length == 1 && args[0].equals("coarse");
        if (coarseOnly) args = new String[0];
        int[] sizes = coarseOnly ? new int[0] : args.length == 0 ? new int[]{64, 128, 192, 256, 384, 512} : java.util.Arrays.stream(args).mapToInt(Integer::parseInt).toArray();
        Goal.Block g = new Goal.Block(260, HardRoutes.forestTop(w, 260, 260) + 1, 260);
        // warm-up
        for (int k = 0; k < 3; k++) new GuideMap(w, new int[]{200, HardRoutes.G - 24, 200, 320, HardRoutes.G + 24, 320}, GuideParams.of(g, 3, Set.of()));
        for (int size : sizes) {
            int[] b = {260 - size / 2, HardRoutes.G - 24, 260 - size / 2, 260 + size / 2 - 1, HardRoutes.G + 24, 260 + size / 2 - 1};
            System.gc();
            Runtime rt = Runtime.getRuntime();
            long m0 = rt.totalMemory() - rt.freeMemory();
            long t0 = System.nanoTime();
            GuideMap m = new GuideMap(w, b, GuideParams.of(g, 3, Set.of()));
            long ms = (System.nanoTime() - t0) / 1_000_000;
            System.gc();
            long m1 = rt.totalMemory() - rt.freeMemory();
            System.out.printf("%4d x %4d: %6d ms, %8d stand cells, %6d MB (cells %d)%n", size, size, ms, m.standCells,
                    (m1 - m0) >> 20, (long) m.sx * m.sy * m.sz);
        }
        io.github.svgbml.minepather.core.physics.PlayerSim p = new io.github.svgbml.minepather.core.physics.PlayerSim(w, 260.5,
                HardRoutes.forestTop(w, 260, 260) + 1, 260.5, 0);
        Goal.Block far = new Goal.Block(500, HardRoutes.forestTop(w, 500, 500) + 1, 500);
        int[] region = PlanArea.coarseRegion(w.bounds(), p, far);
        for (int k = 0; k < 6; k++) {
            long t0 = System.nanoTime();
            CoarseMap c = new CoarseMap(w, region, far, 3, p);
            System.out.printf("rough map %d x %d: %6d ms, %8d floors, dist %.1f%n", region[3] - region[0] + 1,
                    region[5] - region[2] + 1, (System.nanoTime() - t0) / 1_000_000, c.nodes(), c.dist(p));
        }
    }

    /**
     * What a guide map over a size x size box {@code height} blocks high keeps, after a GC: the default sizes are
     * only 51 high, and a box in the game is up to 140. Three builds, each with its time and memory.
     */
    static void mem(World w, int size, int height) {
        int[] b = {260 - size / 2, HardRoutes.G - height / 2, 260 - size / 2, 260 + size / 2 - 1, HardRoutes.G - height / 2 + height - 1, 260 + size / 2 - 1};
        Goal.Block g = new Goal.Block(260, HardRoutes.forestTop(w, 260, 260) + 1, 260);
        Runtime rt = Runtime.getRuntime();
        for (int k = 0; k < 3; k++) {
            System.gc();
            long m0 = rt.totalMemory() - rt.freeMemory();
            long t0 = System.nanoTime();
            GuideMap m = new GuideMap(w, b, GuideParams.of(g, 3, Set.of()));
            long ms = (System.nanoTime() - t0) / 1_000_000;
            System.gc();
            long m1 = rt.totalMemory() - rt.freeMemory();
            System.out.printf("%d x %d x %d: %6d ms, %8d stand cells, %7.1f MB kept (cells %d)%n", size, size, height, ms,
                    m.standCells, (m1 - m0) / 1048576.0, (long) m.sx * m.sy * m.sz);
        }
    }

    /**
     * The forest has no slime, so the sizes above never bounce: here every 40th floor block is slime, and a 256 box
     * is built 10 times (the last 5 count), printing each build and their median.
     */
    static void slime(World w) {
        int n = 0;
        for (int x = 0; x < 520; x++)
            for (int z = 0; z < 520; z++)
                if (++n % 40 == 0) w.set(x, HardRoutes.forestTop(w, x, z), z, "slime_block");
        int[] b = {260 - 128, HardRoutes.G - 24, 260 - 128, 260 + 127, HardRoutes.G + 24, 260 + 127};
        Goal.Block g = new Goal.Block(260, HardRoutes.forestTop(w, 260, 260) + 1, 260);
        long[] ms = new long[10];
        for (int k = 0; k < ms.length; k++) {
            long t0 = System.nanoTime();
            GuideMap m = new GuideMap(w, b, GuideParams.of(g, 3, Set.of()));
            ms[k] = (System.nanoTime() - t0) / 1_000_000;
            System.out.printf("slime 256 x 256: %6d ms, %8d stand cells%n", ms[k], m.standCells);
        }
        long[] last = java.util.Arrays.copyOfRange(ms, 5, 10);
        java.util.Arrays.sort(last);
        System.out.printf("median of the last 5: %d ms%n", last[2]);
    }

    /**
     * What a goto rebuilds on the way: a 256 box planned toward one goal, then toward another, then again with a ban
     * and with jump boost, each made from scratch and then from the GuideCache, which keeps the stand cells.
     */
    static void reuse(World w) {
        int[] b = {260 - 128, HardRoutes.G - 24, 260 - 128, 260 + 127, HardRoutes.G + 24, 260 + 127};
        Goal.Block g1 = new Goal.Block(300, HardRoutes.forestTop(w, 300, 300) + 1, 300), g2 = new Goal.Block(200, HardRoutes.forestTop(w, 200, 220) + 1, 220);
        Set<DeadEnds.Step> ban = Set.of(new DeadEnds.Step(260, HardRoutes.forestTop(w, 260, 260) + 1, 260, 262, HardRoutes.forestTop(w, 262, 260) + 1, 260));
        for (int round = 0; round < 4; round++) {
            long[] fresh = new long[4], cached = new long[4];
            GuideCache c = new GuideCache();
            Object[][] steps = {{g1, Set.of(), 0}, {g2, Set.of(), 0}, {g2, ban, 0}, {g2, ban, 2}};
            for (int k = 0; k < steps.length; k++) {
                Goal g = (Goal) steps[k][0];
                @SuppressWarnings("unchecked") Set<DeadEnds.Step> d = (Set<DeadEnds.Step>) steps[k][1];
                int jb = (Integer) steps[k][2];
                long t0 = System.nanoTime();
                new GuideMap(w, b, GuideParams.of(g, 3, d).withEffects(jb, 0));
                fresh[k] = (System.nanoTime() - t0) / 1_000_000;
                t0 = System.nanoTime();
                c.get(w, b, GuideParams.of(g, 3, d).withEffects(jb, 0));
                cached[k] = (System.nanoTime() - t0) / 1_000_000;
            }
            System.out.printf("first goal %4d / %4d ms, new goal %4d / %4d ms, a ban %4d / %4d ms, jump boost %4d / %4d ms (from scratch / cached)%n",
                    fresh[0], cached[0], fresh[1], cached[1], fresh[2], cached[2], fresh[3], cached[3]);
        }
    }

}
