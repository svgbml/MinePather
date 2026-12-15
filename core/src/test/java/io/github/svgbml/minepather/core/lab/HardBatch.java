package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.world.World;

import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * A big batch of random jumps near the physical limits (and the jump course's hard stations), each tried from
 * jittered starts like {@code course run --trials}. A jump whose first attempts all fail goes to the brute-force
 * {@code JumpOracle}: proven impossible ones stop there and stay out of the success rate.
 * <pre>
 * java -cp ... HardBatch [attempts=200000] [perJump=40] [budgetMs=2000] [threads=8] [seed=1] [out.csv] [onlyIds]
 * </pre>
 */
final class HardBatch {
    static final int PROBE = 6;

    record Cfg(String family, String id, Consumer<JumpCourse.Station> build) {}

    /** Result of one jump config. state: possible (made at least once or oracle found it), impossible, unknown. */
    record Res(String family, String id, int attempted, int made, String state, Map<String, Integer> why, long ms) {}

    // ---------------------------------------------------------------- generators

    static final String[] THIN = {"glass_pane", "oak_fence", "cobblestone_wall", "iron_bars", "chain[axis=y]",
            "oak_trapdoor[half=bottom]", "stone_slab[type=bottom]", "stone_slab[type=top]", "snow[layers=4]", "oak_leaves",
            "oak_fence_gate[facing=north]", "oak_fence_gate[facing=east]", "anvil[facing=north]", "anvil[facing=east]",
            "stone_stairs[facing=north]", "stone_stairs[facing=south]", "stone_stairs[facing=east]"};
    static final String[] ON_TOP = {"end_rod[facing=up]", "candle[candles=1]", "candle[candles=3]", "lantern",
            "skeleton_skull", "flower_pot", "cake", "hopper", "cauldron", "chest[facing=north]", "enchanting_table",
            "repeater", "lily_pad", "azalea", "snow[layers=8]", "oak_trapdoor[half=bottom]", "brewing_stand"};

    static int pick(Random r, int... v) { return v[r.nextInt(v.length)]; }

    static <T> T pick(Random r, T[] v) { return v[r.nextInt(v.length)]; }

    /** Longest flat-ish gap a sprint jump makes, by landing height (from docs/JUMP_DIFFICULTY.md): aim near it. */
    static int limitGap(int dy) {
        return switch (dy) {
            case 1 -> 3;
            case 0 -> 4;
            case -1 -> 4;
            case -2, -3 -> 5;
            default -> 5;
        };
    }

    static void backwall(JumpCourse.Station s, int run) {
        s.fill(-1, 0, -run - 1, 1, 2, -run - 1, "stone");
    }

    static Cfg gen(Random r, int n) {
        int f = r.nextInt(100);
        String tag;
        Consumer<JumpCourse.Station> b;
        if (f < 16) { // straight / diagonal gaps at the limit
            int run = pick(r, 1, 1, 2, 2, 3, 4, 6, 10), dy = pick(r, 1, 1, 0, 0, 0, -1, -1, -2, -3, -4);
            int dx = pick(r, 0, 0, 0, 1, 1, 2, 3);
            int gap = Math.max(1, limitGap(dy) - dx / 2 + pick(r, -1, 0, 0, 0, 1));
            boolean bw = run <= 2 && r.nextBoolean();
            tag = String.format(Locale.ROOT, "gap g%d x%d y%+d run%d%s", gap, dx, dy, run, bw ? " bw" : "");
            b = s -> {
                s.runUp(run);
                if (bw) backwall(s, run);
                s.land(dx, dy - 1, gap, "stone");
            };
        } else if (f < 30) { // ceilings over the run-up (and sometimes over the first gap blocks)
            String[][] ceil = {{"stone", "2", "hh"}, {"oak_trapdoor[half=top]", "1", "tdhh"}, {"stone_slab[type=top]", "2", "slab"},
                    {"stone_stairs[facing=south,half=top]", "2", "stairF"}, {"stone_stairs[facing=north,half=top]", "2", "stairB"},
                    {"stone", "3", "3bc"}, {"stone_slab[type=bottom]", "2", "lowslab"}};
            String[] c = pick(r, ceil);
            int run = pick(r, 1, 2, 3, 4, 6, 8, 12), dy = pick(r, 1, 0, 0, -1, -2), over = pick(r, 0, 0, 0, 1, 2);
            int gap = Math.max(1, limitGap(dy) + pick(r, -2, -1, -1, 0, 0));
            int dx = pick(r, 0, 0, 0, 1);
            tag = String.format(Locale.ROOT, "ceiling %s g%d x%d y%+d run%d over%d", c[2], gap, dx, dy, run, over);
            b = s -> {
                s.runUp(run);
                int cy = Integer.parseInt(c[1]);
                s.fill(0, cy, -run, 0, cy, -1 + over, c[0]);
                s.land(dx, dy - 1, gap, "stone");
            };
        } else if (f < 46) { // thin and odd landings
            boolean top = r.nextBoolean();
            String blk = top ? pick(r, ON_TOP) : pick(r, THIN);
            int run = pick(r, 1, 2, 3, 3, 5, 8), gap = pick(r, 1, 2, 2, 3, 3, 4), dx = pick(r, 0, 0, 0, 1, 2);
            int dy = top ? pick(r, 0, -1) : pick(r, 1, 0, 0, -1);
            boolean lineRun = !top && r.nextInt(5) == 0 && dx == 0;
            tag = String.format(Locale.ROOT, "landing %s g%d x%d y%+d run%d%s%s", blk, gap, dx, dy, run, top ? " ontop" : "",
                    lineRun ? " linerun" : "");
            b = s -> {
                if (lineRun) s.runUp(run, blk, dy);
                else s.runUp(run);
                if (top) {
                    s.set(dx, dy - 1, gap, "stone");
                    s.land(dx, dy, gap, blk);
                } else s.land(dx, dy - 1, gap, blk);
                if (lineRun) s.goalOn(dx, dy - 1, gap);
            };
        } else if (f < 62) { // neos: a wall in the jump line, landing behind it
            String wall = pick(r, new String[]{"stone", "stone", "glass_pane", "iron_bars", "cobblestone_wall", "oak_fence"});
            int len = pick(r, 1, 1, 1, 2, 2, 3), run = pick(r, 1, 2, 3, 3, 5), dy = pick(r, 0, 0, 1, -1);
            int extra = pick(r, 0, 0, 0, 1), width = pick(r, 4, 4, 2, 1);
            boolean head = r.nextInt(6) == 0, side = r.nextBoolean();
            tag = String.format(Locale.ROOT, "neo %s len%d w%d y%+d run%d +%d%s%s", wall, len, width, dy, run, extra,
                    head ? " head" : "", side ? " left" : "");
            b = s -> {
                s.runUp(run);
                int sx = side ? 1 : -1;
                s.fill(0, 0, 0, sx * (width - 1), 3, len - 1, wall);
                if (head) s.fill(0, 2, -run, 0, 2, -1, "stone");
                if (extra > 0) s.fill(0, -1, len, 0, -1, len + extra - 1, "air");
                s.land(0, dy - 1, len + extra, "stone");
            };
        } else if (f < 70) { // ice run-ups
            String ice = pick(r, new String[]{"ice", "packed_ice", "blue_ice"});
            int run = pick(r, 2, 3, 5, 8, 12), dy = pick(r, 0, 0, -1, 1), gap = pick(r, 4, 5, 5, 6, 7);
            boolean hh = r.nextInt(3) == 0;
            tag = String.format(Locale.ROOT, "ice %s g%d y%+d run%d%s", ice, gap, dy, run, hh ? " hh" : "");
            b = s -> {
                s.runUp(run, ice, 0);
                if (hh) s.fill(0, 2, -run, 0, 2, -1, "stone");
                s.land(0, dy - 1, gap, "stone");
            };
        } else if (f < 78) { // long drops
            int drop = pick(r, 2, 3, 5, 8, 12, 20), run = pick(r, 1, 2, 3, 6), dx = pick(r, 0, 0, 1, 2);
            int base = drop <= 2 ? 5 : drop <= 3 ? 5 : drop <= 5 ? 6 : drop <= 10 ? 7 : 9;
            int gap = base + pick(r, -1, 0, 0, 1) - dx / 2;
            tag = String.format(Locale.ROOT, "drop d%d g%d x%d run%d", drop, gap, dx, run);
            b = s -> {
                s.runUp(run);
                s.land(dx, -1 - drop, gap, "stone");
            };
        } else if (f < 92) { // two jumps from a lone block: straight on, or turned
            int g1 = pick(r, 2, 3, 3, 4), dy1 = pick(r, 0, 0, -1, 1), run = pick(r, 2, 3, 5);
            int turn = pick(r, 0, 45, 90, 90, 135), g2 = pick(r, 1, 2, 3, 3, 4), dy2 = pick(r, 0, 0, 1, -1);
            tag = String.format(Locale.ROOT, "chain g%d y%+d turn%d g%d y%+d run%d", g1, dy1, turn, g2, dy2, run);
            b = s -> {
                s.runUp(run);
                s.set(0, dy1 - 1, g1, "stone");
                int lx, lz;
                switch (turn) {
                    case 0 -> { lx = 0; lz = g1 + g2 + 1; }
                    case 45 -> { lx = g2; lz = g1 + g2; }
                    case 90 -> { lx = g2 + 1; lz = g1; }
                    default -> { lx = g2; lz = g1 - g2; }
                }
                s.land(lx, dy1 + dy2 - 1, lz, "stone");
            };
        } else { // slime bounces up onto a ledge
            int drop = pick(r, 3, 5, 8, 12), pad = pick(r, 1, 2, 3), gap = pick(r, 0, 1, 2);
            int up = Math.max(1, (int) Math.round(drop * pick(r, 3, 4, 5, 6) / 10.0));
            tag = String.format(Locale.ROOT, "slime d%d pad%d g%d up%d", drop, pad, gap, up);
            b = s -> {
                s.runUp(3, "stone", drop);
                s.fill(0, -1, 1, 0, -1, pad, "slime_block");
                s.land(0, -1 + up, pad + 1 + gap, "stone");
            };
        }
        String family = tag.substring(0, tag.indexOf(' '));
        return new Cfg(family, String.format(Locale.ROOT, "%05d %s", n, tag), b);
    }

    // ---------------------------------------------------------------- running

    static JumpCourse.Station single(Cfg c) {
        JumpCourse jc = new JumpCourse();
        jc.add(c.family, "x", c.id, "unknown", "", c.build);
        jc.resolveConnections();
        JumpCourse.Station s = jc.stations.get(0);
        s.bounds = jc.areaOf(s);
        return s;
    }

    static java.lang.reflect.Method oracle;

    @SuppressWarnings("unchecked")
    static String oracle(World w, JumpCourse.Station s, long ms) throws Exception {
        if (oracle == null) {
            Class<?> k = Class.forName("io.github.svgbml.minepather.core.plan.JumpOracle");
            java.lang.reflect.Method m = k.getDeclaredMethod("find", World.class, PlayerSim.class, Goal.class, long.class);
            m.setAccessible(true);
            oracle = m;
        }
        PlayerSim p = new PlayerSim(w, s.start[0], s.start[1], s.start[2], (float) s.start[3]);
        List<?> seq = (List<?>) oracle.invoke(null, w, p, new Goal.Block(s.goal[0], s.goal[1], s.goal[2]), ms);
        if (seq != null) return "possible";
        java.lang.reflect.Field ex = oracle.getDeclaringClass().getDeclaredField("lastExhausted");
        ex.setAccessible(true);
        return ex.getBoolean(null) ? "impossible" : "unknown";
    }

    static Res runOne(World w, JumpCourse.Station s, String family, String id, int per, long budget, long oracleMs,
                      AtomicInteger total, int target) throws Exception {
        long t0 = System.currentTimeMillis();
        List<double[]> starts = Trials.starts(w, s.start, per, id.hashCode());
        int att = 0, made = 0;
        Map<String, Integer> why = new TreeMap<>();
        String state = null;
        for (double[] st : starts) {
            if (att == PROBE && made == 0) {
                state = oracle(w, s, oracleMs);
                if (!state.equals("possible")) break;
            }
            if (total.get() >= target) break;
            JumpCourse.Attempt a = JumpCourse.attempt(w, s, new PlayerSim(w, st[0], st[1], st[2], (float) st[3]), budget);
            att++;
            total.incrementAndGet();
            if (a.ok()) made++;
            else why.merge(JumpCourse.failure(a), 1, Integer::sum);
        }
        if (state == null) state = made > 0 ? "possible" : oracle(w, s, oracleMs);
        if (made > 0) state = "possible";
        return new Res(family, id, att, made, state, why, System.currentTimeMillis() - t0);
    }

    /** DUMP=<number> [seed]: writes that jump as dump-<number>.json for Lab (--guide, --trace) and prints its start and goal. */
    static void dump(int number, long seed) throws Exception {
        Random r = new Random(seed);
        Cfg c = null;
        for (int n = 0; n <= number; n++) c = gen(r, n);
        JumpCourse.Station s = single(c);
        int[] b = s.bounds;
        io.github.svgbml.minepather.core.io.MapFile m = io.github.svgbml.minepather.core.io.MapFile.of(s.w, b[0], b[1], b[2], b[3], b[4], b[5]);
        m.player = s.start;
        m.goal = s.goal;
        m.write(Path.of("dump-" + number + ".json"));
        System.out.printf(Locale.ROOT, "%s%n--start %.3f %.3f %.3f --goal %d %d %d --area %d %d %d %d %d %d%n", c.id, s.start[0], s.start[1], s.start[2],
                s.goal[0], s.goal[1], s.goal[2], b[0], b[1], b[2], b[3], b[4], b[5]);
    }

    public static void main(String[] args) throws Exception {
        if (System.getenv("DUMP") != null) {
            dump(Integer.parseInt(System.getenv("DUMP")), args.length > 0 ? Long.parseLong(args[0]) : 1);
            return;
        }
        int target = args.length > 0 ? Integer.parseInt(args[0]) : 200_000;
        int per = args.length > 1 ? Integer.parseInt(args[1]) : 40;
        long budget = args.length > 2 ? Long.parseLong(args[2]) : 2000;
        int threads = args.length > 3 ? Integer.parseInt(args[3]) : 8;
        long seed = args.length > 4 ? Long.parseLong(args[4]) : 1;
        Path out = Path.of(args.length > 5 ? args[5] : "hardbatch.csv");
        java.util.Set<String> only = args.length > 6 ? new java.util.HashSet<>(Files.readAllLines(Path.of(args[6]))) : null;
        boolean courseToo = !"0".equals(System.getenv("COURSE"));
        long oracleMs = 8000;

        AtomicInteger total = new AtomicInteger();
        List<Res> results = java.util.Collections.synchronizedList(new ArrayList<>());
        ExecutorService pool = Executors.newFixedThreadPool(threads);

        // warm-up so the measured searches run compiled code
        System.out.println("warming up...");
        JumpCourse course = new JumpCourse().build();
        long end = System.currentTimeMillis() + 8000;
        for (int k = 0; System.currentTimeMillis() < end; k = (k + 1) % course.stations.size()) {
            JumpCourse.Station s = course.stations.get(k);
            JumpCourse.attempt(course.world, s, new PlayerSim(course.world, s.start[0], s.start[1], s.start[2], (float) s.start[3]), budget);
        }
        long t0 = System.currentTimeMillis();

        // part A: the course's stations, weighted by how hard they're rated
        if (courseToo && only == null) {
            ThreadLocal<JumpCourse> courses = ThreadLocal.withInitial(() -> new JumpCourse().build());
            for (int k = 0; k < course.stations.size(); k++) {
                JumpCourse.Station s0 = course.stations.get(k);
                if (s0.expected.equals("impossible")) continue;
                int n = switch (s0.expected) {
                    case "very hard", "hard", "unknown" -> 400;
                    case "normal" -> 100;
                    default -> 25;
                };
                int idx = k;
                pool.submit(() -> {
                    try {
                        JumpCourse c = courses.get();
                        JumpCourse.Station s = c.stations.get(idx);
                        results.add(runOne(c.world, s, "course", s.id + " (" + s.expected + ")", n, budget, oracleMs, total, Integer.MAX_VALUE));
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                });
            }
        }

        // part B: random hard jumps until the attempt target is reached
        Random r = new Random(seed);
        AtomicInteger done = new AtomicInteger();
        for (int n = 0; n < 20000; n++) {
            Cfg c = gen(r, n);
            if (only != null && !only.contains(c.id)) continue;
            pool.submit(() -> {
                if (total.get() >= target) return;
                try {
                    JumpCourse.Station s = single(c);
                    Res res = runOne(s.w, s, c.family, c.id, per, budget, oracleMs, total, target);
                    results.add(res);
                    int d = done.incrementAndGet();
                    if (d % 100 == 0)
                        System.out.printf(Locale.ROOT, "%d jumps, %d attempts, %.0f s%n", d, total.get(),
                                (System.currentTimeMillis() - t0) / 1000.0);
                } catch (Exception e) {
                    System.out.println("ERROR " + c.id + ": " + e);
                }
            });
        }
        pool.shutdown();
        pool.awaitTermination(7, TimeUnit.DAYS);

        // ---------------------------------------------------------------- report
        try (PrintWriter pw = new PrintWriter(Files.newBufferedWriter(out))) {
            pw.println("family;id;attempted;made;state;ms;why");
            for (Res x : results)
                pw.printf(Locale.ROOT, "%s;%s;%d;%d;%s;%d;%s%n", x.family, x.id, x.attempted, x.made, x.state, x.ms, x.why);
        }
        Map<String, long[]> fam = new TreeMap<>();
        for (Res x : results) {
            long[] a = fam.computeIfAbsent(x.family, k -> new long[7]);
            a[0]++;
            switch (x.state) {
                case "possible" -> { a[1]++; a[2] += x.attempted; a[3] += x.made; }
                case "impossible" -> a[4]++;
                default -> a[5]++;
            }
            a[6] += x.attempted;
        }
        System.out.printf(Locale.ROOT, "%n%d attempts in %.0f s%n", total.get(), (System.currentTimeMillis() - t0) / 1000.0);
        System.out.println("| family | jumps | possible | impossible | unknown | attempts (possible) | made | % |");
        long[] sum = new long[7];
        for (var e : fam.entrySet()) {
            long[] a = e.getValue();
            for (int i = 0; i < 7; i++) sum[i] += a[i];
            System.out.printf(Locale.ROOT, "| %s | %d | %d | %d | %d | %d | %d | %.1f%% |%n", e.getKey(), a[0], a[1], a[4], a[5], a[2], a[3],
                    a[2] == 0 ? 0 : 100.0 * a[3] / a[2]);
        }
        System.out.printf(Locale.ROOT, "| **all** | %d | %d | %d | %d | %d | %d | %.1f%% |  (attempts incl. probes: %d)%n",
                sum[0], sum[1], sum[4], sum[5], sum[2], sum[3], sum[2] == 0 ? 0 : 100.0 * sum[3] / sum[2], sum[6]);
        List<Res> weak = new ArrayList<>();
        for (Res x : results) if (x.state.equals("possible") && x.made < x.attempted) weak.add(x);
        weak.sort((a, b2) -> Double.compare((double) a.made / a.attempted, (double) b2.made / b2.attempted));
        System.out.println("\npossible jumps that failed sometimes (worst first):");
        for (Res x : weak.subList(0, Math.min(60, weak.size())))
            System.out.printf(Locale.ROOT, "  %3d/%-3d %-55s %s%n", x.made, x.attempted, x.id, x.why);
        List<Res> unk = new ArrayList<>();
        for (Res x : results) if (x.state.equals("unknown")) unk.add(x);
        System.out.println("\nunknown (no plan made it, oracle ran out of time): " + unk.size());
        for (Res x : unk.subList(0, Math.min(25, unk.size()))) System.out.println("  " + x.id + " " + x.why);
    }
}
