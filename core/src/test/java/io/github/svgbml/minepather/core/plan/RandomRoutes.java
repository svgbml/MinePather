package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Finding the way alone: gotos between random spots of generated terrain, played whole in the physics (RouteRunner).
 * A pair whose goal a whole-map rough map can't reach is counted apart (no way there, or none the rough map knows).
 * Args: [terrain forest|terrain] [size] [seed] [pairs] [budget ms] [min dist] [max dist] [-v]
 */
final class RandomRoutes {
    record Pair(int[] from, int[] to) {}

    record Outcome(int done, int made, int unreachable, long millis, Map<String, Integer> why, List<String> missed) {}

    static World world(String kind, int size, long seed) {
        return kind.equals("forest") ? HardRoutes.forest(size, seed) : terrain(size, seed);
    }

    /** Terrain.generate, looked up at run time so this class builds without it. */
    static World terrain(int size, long seed) {
        try {
            return (World) Class.forName("io.github.svgbml.minepather.core.plan.Terrain")
                    .getDeclaredMethod("generate", int.class, long.class).invoke(null, size, seed);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("no Terrain generator", e);
        }
    }

    /** Standable spots on dry ground: feet at the column's top + 1, two blocks of air, not in water. */
    static List<int[]> spots(World w, int size, Random r, int n) {
        try {
            @SuppressWarnings("unchecked")
            List<int[]> s = (List<int[]>) Class.forName("io.github.svgbml.minepather.core.plan.Terrain")
                    .getDeclaredMethod("spots", World.class, int.class, Random.class, int.class).invoke(null, w, size, r, n);
            if (s != null) return s;
        } catch (ReflectiveOperationException ignored) {
            // no generator: the forest's tops
        }
        List<int[]> out = new ArrayList<>();
        while (out.size() < n) {
            int x = 4 + r.nextInt(size - 8), z = 4 + r.nextInt(size - 8);
            int y = HardRoutes.forestTop(w, x, z);
            var st = w.get(x, y, z);
            if (st == null || !st.name.equals("grass_block") || w.get(x, y + 1, z) != null || w.get(x, y + 2, z) != null) continue;
            out.add(new int[]{x, y + 1, z});
        }
        return out;
    }

    static List<Pair> pairs(World w, int size, long seed, int n, int minDist, int maxDist) {
        Random r = new Random(seed * 31 + 7);
        List<int[]> s = spots(w, size, r, Math.max(64, n * 8));
        List<Pair> out = new ArrayList<>();
        for (int tries = 0; out.size() < n && tries < n * 200; tries++) {
            int[] a = s.get(r.nextInt(s.size())), b = s.get(r.nextInt(s.size()));
            double d = Math.hypot(a[0] - b[0], a[2] - b[2]);
            if (d >= minDist && d <= maxDist) out.add(new Pair(a, b));
        }
        return out;
    }

    static Outcome run(String kind, int size, long seed, int n, long budget, int minDist, int maxDist, boolean verbose) {
        World w0 = world(kind, size, seed);
        List<Pair> pairs = pairs(w0, size, seed, n, minDist, maxDist);
        ThreadLocal<World> worlds = ThreadLocal.withInitial(() -> world(kind, size, seed));
        AtomicInteger made = new AtomicInteger(), unreachable = new AtomicInteger(), done = new AtomicInteger();
        AtomicLong ms = new AtomicLong();
        Map<String, Integer> why = new ConcurrentHashMap<>();
        List<String> missed = java.util.Collections.synchronizedList(new ArrayList<>());
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        for (Pair p : pairs) {
            pool.submit(() -> {
                try {
                    World w = worlds.get();
                    Goal.Block g = new Goal.Block(p.to()[0], p.to()[1], p.to()[2]);
                    PlayerSim start = new PlayerSim(w, p.from()[0] + 0.5, p.from()[1], p.from()[2] + 0.5, 0);
                    // whole-map rough map: is there a way at all (as far as it knows)?
                    CoarseMap c = new CoarseMap(w, w.bounds(), g, 3, start);
                    if (!c.reachesGoal(start)) {
                        unreachable.incrementAndGet();
                        return;
                    }
                    PlanSettings ps = new PlanSettings();
                    ps.timeBudgetMs = budget;
                    ps.difficulty = Integer.getInteger("difficulty", ps.difficulty); // -Ddifficulty=10: the fastest routes
                    ps.cpuTimeBudget = true;
                    RouteRunner.Result r = RouteRunner.run(w, start, g, ps, null);
                    done.incrementAndGet();
                    ms.addAndGet(r.millis());
                    String line = String.format(java.util.Locale.ROOT, "%s -> %s  dist %.0f, rough %.0f: %s",
                            java.util.Arrays.toString(p.from()), java.util.Arrays.toString(p.to()),
                            Math.hypot(p.from()[0] - p.to()[0], p.from()[2] - p.to()[2]), c.dist(start), r);
                    if (r.reached()) made.incrementAndGet();
                    else {
                        String k = r.last().replaceAll("[0-9]+", "#");
                        why.merge(k, 1, Integer::sum);
                        missed.add(line);
                    }
                    if (verbose) synchronized (System.out) {
                        System.out.println(line);
                    }
                } catch (Throwable t) {
                    why.merge("crash: " + t, 1, Integer::sum);
                    t.printStackTrace();
                }
            });
        }
        pool.shutdown();
        try {
            pool.awaitTermination(1, java.util.concurrent.TimeUnit.DAYS);
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }
        return new Outcome(done.get(), made.get(), unreachable.get(), ms.get(), new TreeMap<>(why), missed);
    }

    public static void main(String[] a) {
        String kind = a.length > 0 ? a[0] : "forest";
        int size = a.length > 1 ? Integer.parseInt(a[1]) : 320;
        long seed = a.length > 2 ? Long.parseLong(a[2]) : 1;
        int n = a.length > 3 ? Integer.parseInt(a[3]) : 40;
        long budget = a.length > 4 ? Long.parseLong(a[4]) : 2000;
        int minDist = a.length > 5 ? Integer.parseInt(a[5]) : 20, maxDist = a.length > 6 ? Integer.parseInt(a[6]) : 250;
        boolean verbose = List.of(a).contains("-v");
        long t0 = System.nanoTime();
        Outcome o = run(kind, size, seed, n, budget, minDist, maxDist, verbose);
        System.out.printf("%s %d seed %d: %d of %d made (%d without a way skipped), %d ms planning on average, %.0f s wall%n",
                kind, size, seed, o.made(), o.done(), o.unreachable(), o.done() == 0 ? 0 : o.millis() / o.done(),
                (System.nanoTime() - t0) / 1e9);
        o.why().forEach((k, v) -> System.out.printf("  %3d x %s%n", v, k));
        if (!verbose) o.missed().forEach(l -> System.out.println("  missed " + l));
    }
}
