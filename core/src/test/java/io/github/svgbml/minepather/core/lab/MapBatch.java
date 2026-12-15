package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.io.MapFile;
import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.physics.MoveRules;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.world.Ctx;
import io.github.svgbml.minepather.core.world.World;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * #path on a saved map from its player spot to random places to stand around it: found or not, search time, running
 * time against the straight distance, clips and warps. A search that fails is tried again with ten times the budget:
 * found then, the normal search gave up on a route it could have found.
 * Usage: MapBatch map.json [goals=60] [seed=1] [minDist=10] [maxDist=60] [dy=10] [threads=4] [startX startZ [startY]]
 * With startX startZ the player starts on the highest open-sky block of that column instead of the map's player spot.
 * With startY too the player starts on the first floor at or below startY, and the goals are places under a roof
 * instead of under open sky: a cave test. Goals in other caves can't be reached; check misses by hand.
 * One line per goal: goal;dist;result;searchS;runS;ratio;bigBudget;problems
 */
public final class MapBatch {
    public static void main(String[] args) throws Exception {
        MapFile map = MapFile.read(Path.of(args[0]));
        int n = arg(args, 1, 60);
        long seed = arg(args, 2, 1);
        int minD = arg(args, 3, 10), maxD = arg(args, 4, 60), dy = arg(args, 5, 10), threads = arg(args, 6, 4);
        MoveRules.current = MoveRules.of(System.getProperty("mc", map.mc));
        int[] mb = map.bounds();
        double[] st = map.player;
        World w0 = map.toWorld();
        boolean caves = args.length > 9;
        if (args.length > 8) {
            int sx = Integer.parseInt(args[7]), sz = Integer.parseInt(args[8]);
            int sy = caves ? Integer.parseInt(args[9]) : mb[4] - 1;
            while (sy > mb[1] && !(standable(w0, sx, sy, sz) && (caves || open(w0, sx, sy, sz)))) sy--;
            st = new double[]{sx + 0.5, sy, sz + 0.5, 0};
        }
        final double[] start = st;
        List<int[]> spots = new ArrayList<>();
        for (int x = (int) st[0] - maxD; x <= st[0] + maxD; x++)
            for (int z = (int) st[2] - maxD; z <= st[2] + maxD; z++) {
                double d = Math.hypot(x + 0.5 - st[0], z + 0.5 - st[2]);
                if (d < minD || d > maxD || x <= mb[0] || z <= mb[2] || x >= mb[3] || z >= mb[5]) continue;
                for (int y = (int) st[1] - dy; y <= st[1] + dy; y++)
                    if (standable(w0, x, y, z) && open(w0, x, y, z) != caves) spots.add(new int[]{x, y, z});
            }
        Random r = new Random(seed);
        List<int[]> goals = new ArrayList<>();
        for (int i = 0; i < n && !spots.isEmpty(); i++) goals.add(spots.remove(r.nextInt(spots.size())));
        System.out.printf("# start %.1f %.1f %.1f, %d places to stand, %d goals, %s rules%n", st[0], st[1], st[2], spots.size() + goals.size(), goals.size(), MoveRules.current);
        ThreadLocal<World> worlds = ThreadLocal.withInitial(map::toWorld);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<String>> out = new ArrayList<>();
        for (int[] g : goals) out.add(pool.submit(() -> one(worlds.get(), mb, start, new Goal.Block(g[0], g[1], g[2]))));
        int found = 0, rescued = 0, bad = 0;
        double searchSum = 0;
        for (Future<String> f : out) {
            String line = f.get();
            System.out.println(line);
            String[] p = line.split(";", -1);
            if (p[2].equals("found")) found++;
            if (p[6].equals("found")) rescued++;
            if (!p[7].isEmpty()) bad++;
            searchSum += Double.parseDouble(p[3]);
        }
        pool.shutdown();
        System.out.printf("# found %d/%d, found only with 10x budget %d, bad paths %d, mean search %.1f s%n",
                found, goals.size(), rescued, bad, searchSum / goals.size());
    }

    static String one(World w, int[] mb, double[] st, Goal.Block g) {
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true;
        long t0 = cpu();
        List<double[]> path = Lab.preview(w, mb, new PlayerSim(w, st[0], st[1], st[2], (float) st[3]), List.of(g), s, () -> false);
        double secs = (cpu() - t0) / 1e9;
        boolean made = reached(path, g);
        String big = "";
        if (!made) {
            PlanSettings b = s.copy();
            b.timeBudgetMs *= 10;
            big = reached(Lab.preview(w, mb, new PlayerSim(w, st[0], st[1], st[2], (float) st[3]), List.of(g), b, () -> false), g) ? "found" : "missed";
        }
        String bad = "";
        int c = ClipCheck.clip(w, path);
        if (c >= 0) bad += String.format("clip at tick %d (%.2f %.2f %.2f) ", c, path.get(c)[0], path.get(c)[1], path.get(c)[2]);
        for (int k = 1; k < path.size(); k++) {
            double[] a = path.get(k - 1), q = path.get(k);
            if (Math.abs(a[0] - q[0]) + Math.abs(a[1] - q[1]) + Math.abs(a[2] - q[2]) > 1.5) {
                bad += "warp at tick " + k;
                break;
            }
        }
        double dist = Math.hypot(g.x() + 0.5 - st[0], g.z() + 0.5 - st[2]);
        double run = (path.size() - 1) / 20.0;
        // sprinting covers about 5.6 blocks a second: how many times longer than a straight sprint
        double ratio = made ? run / (dist / 5.6) : 0;
        return String.format(java.util.Locale.ROOT, "%s;%.0f;%s;%.1f;%.1f;%.1f;%s;%s", g, dist, made ? "found" : "missed", secs, run, ratio, big, bad.trim());
    }

    static boolean reached(List<double[]> path, Goal.Block g) {
        double[] e = path.get(path.size() - 1);
        return Math.floor(e[0]) == g.x() && Math.floor(e[2]) == g.z() && Math.abs(e[1] - g.y()) < 1;
    }

    static long cpu() {
        return java.lang.management.ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime();
    }

    static int arg(String[] a, int i, int def) {
        return a.length > i ? Integer.parseInt(a[i]) : def;
    }

    /** Room for a standing player at x y z, on a block with a top to stand on. */
    static boolean standable(World w, int x, int y, int z) {
        Box body = new Box(x + 0.2, y + 0.13, z + 0.2, x + 0.8, y + 1.93, z + 0.8);
        Box under = new Box(x + 0.2, y - 0.1, z + 0.2, x + 0.8, y + 0.12, z + 0.8);
        return w.noCollision(body, new Ctx(y, false, 0)) && !w.noCollision(under, new Ctx(y, false, 0));
    }

    /** Open sky above: outdoors, not inside a building the player may have no way into. */
    static boolean open(World w, int x, int y, int z) {
        for (int k = y + 2; k < y + 40; k++)
            if (w.get(x, k, z) != null) return false;
        return true;
    }
}
