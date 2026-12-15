package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;

import java.util.List;
import java.util.Set;

/**
 * What the first plan of a goto waits for before its search starts: the rough map and the guide map, in the box the
 * driver picks, for random pairs of spots on generated terrain (RandomRoutes). Args: [kind] [size] [seed] [pairs].
 */
final class FirstPlanBench {
    public static void main(String[] a) {
        String kind = a.length > 0 ? a[0] : "terrain";
        int size = a.length > 1 ? Integer.parseInt(a[1]) : 320;
        long seed = a.length > 2 ? Long.parseLong(a[2]) : 1;
        int n = a.length > 3 ? Integer.parseInt(a[3]) : 30;
        World w = RandomRoutes.world(kind, size, seed);
        List<RandomRoutes.Pair> pairs = RandomRoutes.pairs(w, size, seed, n, 20, 250);
        int[] mb = w.bounds();
        long rough = 0, scan = 0, guide = 0;
        int k = 0;
        for (int round = 0; round < 2; round++) {
            rough = scan = guide = 0;
            k = 0;
            for (RandomRoutes.Pair p : pairs) {
                Goal.Block g = new Goal.Block(p.to()[0], p.to()[1], p.to()[2]);
                PlayerSim start = new PlayerSim(w, p.from()[0] + 0.5, p.from()[1], p.from()[2] + 0.5, 0);
                long t0 = System.nanoTime();
                GuideCache c = new GuideCache();
                CoarseMap cm = c.coarse(w, mb, start, g, 3, PlanArea.needsCoarse(mb, start, g, PlanSettings.AREA_MARGIN));
                int[] box = c.area(PlanArea.box(mb, start, g, PlanSettings.AREA_MARGIN, cm), g);
                long t1 = System.nanoTime();
                StandCells cells = new StandCells(w, box, true);
                long t2 = System.nanoTime();
                new GuideMap(cells, GuideParams.of(g, 3, Set.of()).withCoarse(cm));
                long t3 = System.nanoTime();
                rough += t1 - t0;
                scan += t2 - t1;
                guide += t3 - t2;
                k++;
            }
        }
        System.out.printf("%s %d seed %d, %d gotos: rough map %d ms, stand cells %d ms, guide search %d ms (means)%n",
                kind, size, seed, k, rough / k / 1_000_000, scan / k / 1_000_000, guide / k / 1_000_000);
    }
}
