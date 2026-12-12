package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.world.World;

import java.util.Set;

/**
 * Build time and size of the guide map over growing boxes of the forest, then of the rough map over a full
 * {@link PlanArea#COARSE_RADIUS} region. Args: [sizes...], or "coarse" for the rough map only.
 */
final class GuideBench {
    public static void main(String[] args) {
        World w = HardRoutes.forest(520, 7);
        boolean coarseOnly = args.length == 1 && args[0].equals("coarse");
        if (coarseOnly) args = new String[0];
        int[] sizes = coarseOnly ? new int[0] : args.length == 0 ? new int[]{64, 128, 192, 256, 384, 512} : java.util.Arrays.stream(args).mapToInt(Integer::parseInt).toArray();
        Goal g = new Goal(260, HardRoutes.forestTop(w, 260, 260) + 1, 260);
        // warm-up
        for (int k = 0; k < 3; k++) new GuideMap(w, new int[]{200, HardRoutes.G - 24, 200, 320, HardRoutes.G + 24, 320}, g, 3, Set.of());
        for (int size : sizes) {
            int[] b = {260 - size / 2, HardRoutes.G - 24, 260 - size / 2, 260 + size / 2 - 1, HardRoutes.G + 24, 260 + size / 2 - 1};
            System.gc();
            Runtime rt = Runtime.getRuntime();
            long m0 = rt.totalMemory() - rt.freeMemory();
            long t0 = System.nanoTime();
            GuideMap m = new GuideMap(w, b, g, 3, Set.of());
            long ms = (System.nanoTime() - t0) / 1_000_000;
            long m1 = rt.totalMemory() - rt.freeMemory();
            System.out.printf("%4d x %4d: %6d ms, %8d stand cells, %6d MB (cells %d)%n", size, size, ms, m.standCells,
                    (m1 - m0) >> 20, (long) m.sx * m.sy * m.sz);
        }
        io.github.svgbml.minepather.core.physics.PlayerSim p = new io.github.svgbml.minepather.core.physics.PlayerSim(w, 260.5,
                HardRoutes.forestTop(w, 260, 260) + 1, 260.5, 0);
        Goal far = new Goal(500, HardRoutes.forestTop(w, 500, 500) + 1, 500);
        int[] region = PlanArea.coarseRegion(w.bounds(), p, far);
        for (int k = 0; k < 6; k++) {
            long t0 = System.nanoTime();
            CoarseMap c = new CoarseMap(w, region, far, 3, p);
            System.out.printf("rough map %d x %d: %6d ms, %8d floors, dist %.1f%n", region[3] - region[0] + 1,
                    region[5] - region[2] + 1, (System.nanoTime() - t0) / 1_000_000, c.nodes(), c.dist(p));
        }
    }
}
