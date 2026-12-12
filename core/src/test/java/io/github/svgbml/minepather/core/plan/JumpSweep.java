package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Single jumps over the void, swept over gap length, sideways offset, height and run-up: which ones the guide
 * thinks possible, and which of those the planner makes. Args: [budgetMs] [threads] [oracle]
 */
final class JumpSweep {
    static final int G = HardRoutes.G, F = HardRoutes.F;

    record Jump(int gap, int dx, int dy, int run, boolean wall) {
        World world() {
            World w = new World();
            w.fill(0, G, -run, 0, G, -1, "stone");
            if (wall) w.fill(0, F, -run - 1, 0, F + 1, -run - 1, "stone");
            w.set(dx, G + dy, gap, "stone");
            w.set(-20, G - 40, -20, "stone"); // the depth below is part of the map
            return w;
        }

        Goal goal() {
            return new Goal(dx, F + dy, gap);
        }

        double[] start() {
            return new double[]{0.5, F, -run + 0.5};
        }

        @Override
        public String toString() {
            return String.format(Locale.ROOT, "%db x%d %+d run %d%s", gap, dx, dy, run, wall ? " backwall" : "");
        }
    }

    static List<Jump> jumps() {
        List<Jump> out = new ArrayList<>();
        for (int run : new int[]{1, 2, 6})
            for (int dy = 1; dy >= -3; dy--)
                for (int gap = 1; gap <= 6; gap++)
                    for (int dx = 0; dx <= 4; dx++) out.add(new Jump(gap, dx, dy, run, run == 1));
        return out;
    }

    public static void main(String[] args) throws Exception {
        long budget = args.length > 0 ? Long.parseLong(args[0]) : 2000;
        int threads = args.length > 1 ? Integer.parseInt(args[1]) : 2;
        boolean oracle = args.length > 2 && args[2].equals("oracle");
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<String>> res = new ArrayList<>();
        // SWEEP_ONLY: a file of lines as the sweep prints them ("5b x0 -1 run 2 ..."): only those jumps
        String only = System.getenv("SWEEP_ONLY");
        java.util.Set<String> keep = only == null ? null : new java.util.HashSet<>();
        if (keep != null) for (String l : java.nio.file.Files.readAllLines(java.nio.file.Path.of(only))) {
            var m = java.util.regex.Pattern.compile("^(\\d+b x\\d+ [-+]\\d+ run \\d+( backwall)?)").matcher(l.trim());
            if (m.find()) keep.add(m.group(1));
        }
        for (Jump j : jumps()) {
            if (keep != null && !keep.contains(j.toString())) continue;
            res.add(pool.submit(() -> {
                World w = j.world();
                PlayerSim p = new PlayerSim(w, j.start()[0], j.start()[1], j.start()[2], 0);
                PlanSettings s = new PlanSettings();
                s.ignoreFallDamage = true;
                s.timeBudgetMs = budget;
                s.cpuTimeBudget = true;
                // the guide alone first: a jump it rules out is not the planner's to make
                Plan first = new Planner(w, RouteRunner.area(w.bounds(), p, j.goal(), PlanSettings.AREA_MARGIN), j.goal(), s, 20).plan(p.copy());
                if (first.status().startsWith("no route: nothing")) return null;
                RouteRunner.Result r = RouteRunner.run(w, p, j.goal(), s, null);
                String extra = "";
                if (!r.reached() && oracle) {
                    // by reflection while the oracle is being written
                    var m = Class.forName("io.github.svgbml.minepather.core.plan.JumpOracle")
                            .getDeclaredMethod("find", World.class, PlayerSim.class, Goal.class, long.class);
                    m.setAccessible(true);
                    var seq = (List<?>) m.invoke(null, w, p, j.goal(), 20000L);
                    extra = seq == null ? "  oracle: impossible" : "  oracle: POSSIBLE in " + seq.size() + " ticks";
                }
                return String.format(Locale.ROOT, "%-22s %s%s", j, r.reached() ? "made  " + r.ticks() + " ticks, " + r.nodes() + " nodes"
                        : "MISSED " + r.last() + ", " + r.nodes() + " nodes, " + r.millis() + " ms", extra);
            }));
        }
        int made = 0, tried = 0;
        for (Future<String> f : res) {
            String line = f.get();
            if (line == null) continue;
            tried++;
            if (line.contains(" made ")) made++;
            System.out.println(line);
        }
        pool.shutdown();
        System.out.printf("%d of %d guide-possible jumps made%n", made, tried);
    }
}
