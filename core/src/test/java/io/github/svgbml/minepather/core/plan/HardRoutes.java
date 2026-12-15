package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Hard routes built in code: ordinary terrain with parkour on the way, long detours, routes that wind through
 * several chunks while start and goal are close, and chains of tight jumps. The ground's top is at y = 63, so the
 * feet stand at y = 64 as on a real map. Used by {@code HardRoutesTest} and, with {@link #main}, as a benchmark.
 */
final class HardRoutes {
    static final int G = 63;   // ground block height
    static final int F = G + 1; // feet on the ground

    record Scenario(String name, String what, Supplier<World> world, double[] start, Goal goal, Consumer<PlanSettings> opts) {
        PlayerSim player(World w) {
            return new PlayerSim(w, start[0], start[1], start[2], 0);
        }

        PlanSettings settings() {
            PlanSettings s = new PlanSettings();
            if (opts != null) opts.accept(s);
            return s;
        }
    }

    static World flat(int x1, int z1, int x2, int z2) {
        return new World().fill(x1, G - 1, z1, x2, G, z2, "grass_block");
    }

    // ---------------------------------------------------------------- priority 1: hard routes

    /**
     * The straight way leads through a tunnel two blocks high with a 4-block pit in it: the guide counts a 4-block
     * gap as a jump, but under a 2-block ceiling nobody clears it. Three of those in a row, each with the way round
     * outside the tunnel: the search has to give up on each one and turn back to the detour.
     */
    static World tunnelLies() {
        World w = flat(-30, -10, 30, 80);
        for (int k = 0; k < 3; k++) {
            int z0 = 5 + k * 22;
            // tunnel along +z at x = -1..1, walls x = -2 and 2, roof at feet + 2
            w.fill(-2, F, z0, 2, F + 1, z0 + 14, "stone").fill(-1, F, z0, 1, F + 1, z0 + 14, "air");
            w.fill(-2, F + 2, z0, 2, F + 2, z0 + 14, "stone");
            // pit across the tunnel, deadly deep
            w.fill(-1, G - 30, z0 + 5, 1, G, z0 + 8, "air");
            // a long wall either side of the tunnel, so the way round is a detour of 14 blocks out and back
            w.fill(-16, F, z0 + 7, -3, F + 3, z0 + 7, "stone").fill(3, F, z0 + 7, 16, F + 3, z0 + 7, "stone");
        }
        return w;
    }

    /**
     * Ordinary ground with a ravine too wide to jump right between start and goal; 40 blocks along it a parkour
     * bridge: single pillars with 3- and 4-block gaps, one diagonal, one up, and a neo around a pillar.
     */
    static World ravineBridge() {
        World w = flat(-20, -15, 70, 40);
        w.fill(-20, G - 40, 5, 70, G, 14, "air"); // 10 wide and deadly deep
        // pillars of the bridge at x = 45, rising from the depths
        int[][] pil = {{45, 7, 0}, {46, 11, 1}}; // x, z, up
        // run-up is the near edge (z = 4); 2-block gap to z=7, then 3-block gap to z = 11 one to the side, then 2 to z = 15
        for (int[] p : pil) w.fill(p[0], G - 40, p[1], p[0], G + p[2], p[1], "stone");
        // a wall on the near side forces a neo on the first jump: stone in front of the run-up at x = 44..45, z = 4
        w.fill(40, F, 4, 45, F + 3, 4, "stone");
        w.fill(40, G - 40, 4, 45, G, 4, "air"); // the edge in front of the wall is gone too
        w.fill(46, G - 40, 3, 46, G, 4, "stone");
        // a few trees on the near bank, in the way of the straight walk there
        for (int x = 10; x < 40; x += 7) tree(w, x, G, 0);
        return w;
    }

    /** Two neos in a row the other way round, then a double neo, single-block landings. */
    static World neoChain() {
        World w = flat(-6, -6, 6, 0);
        w.fill(-6, G, 0, 6, G, 30, "air").fill(-6, G - 30, 0, 6, G - 1, 30, "air");
        // neo 1: wall at z=0 x=-4..0 (open on +x), landing (0, 1)
        w.fill(-4, F, 0, 0, F + 3, 0, "stone").set(0, G, 1, "stone");
        // neo 2 from (0,1): wall at z=2 x=0..4 (open on -x), landing (0, 3); run-up z=1 only: add (0,G,-1.. no) one block
        w.set(0, G, 2 - 0, "air");
        w.fill(0, F, 2, 4, F + 3, 2, "stone").set(0, G, 3, "stone").set(0, G, 4, "stone");
        // double neo from (0,3..4): wall z=5..6 x=-4..0, landing (0, 7)
        w.fill(-4, F, 5, 0, F + 3, 6, "stone").set(0, G, 7, "stone");
        return w;
    }

    /** The triple neo of the jump course: a wall three blocks wide, five blocks of run-up. */
    static World tripleNeo() {
        World w = new World();
        w.fill(0, G, -5, 0, G, -1, "stone");
        w.fill(-4, F, 0, 0, F + 3, 2, "stone");
        w.set(0, G, 3, "stone");
        return w;
    }

    /**
     * A parkour line of single pillars: 3-block gaps, diagonals, +1 ups, a 4-block gap straight after a landing
     * (only with the speed kept), and drops, over a deadly drop.
     */
    static World pillarLine() {
        World w = new World().fill(-1, G, -3, 1, G, -1, "stone");
        int[][] p = {{0, 3, 0}, {1, 7, 0}, {1, 10, 1}, {-1, 13, 1}, {-1, 17, 1}, {-1, 22, 0}, {1, 25, 0}, {1, 28, 1},
                {1, 32, 1}, {-2, 35, 1}, {-2, 38, 2}, {-2, 43, 1}};
        for (int[] q : p) w.set(q[0], G + q[2], q[1], "stone");
        w.set(-30, G - 40, -30, "stone").set(30, G - 40, 60, "stone"); // the deadly depth is part of the map
        return w;
    }

    /**
     * A tower climbed by a spiral of single blocks around a 3x3 core, 24 blocks up, the goal on its top right
     * above the start: the straight line says "up", the way goes round and round.
     */
    static World spiralTower() {
        World w = flat(-12, -12, 12, 12);
        w.fill(-1, F, -1, 1, F + 25, 1, "stone");
        // the ring of positions two blocks out from the core, walked round; one block up every step, 2-block gaps
        int[][] ring = {{3, -3}, {3, 0}, {3, 3}, {0, 3}, {-3, 3}, {-3, 0}, {-3, -3}, {0, -3}};
        int h = 0;
        for (int k = 0; h <= 24; k++, h++) {
            int[] r = ring[k % ring.length];
            w.set(r[0], G + 1 + h, r[1], "stone");
        }
        // the top of the core is reached from the last block
        return w;
    }

    /**
     * A house: in through the doorway, up the stairs to the first floor, out of the window onto a balcony, then a
     * 3-block jump onto the roof of a shed next door, which has no other way up.
     */
    static World houseToRoof() {
        World w = flat(-15, -15, 25, 25);
        // house x 0..8, z 0..8, walls 4 high per floor, two floors
        w.fill(0, F, 0, 8, F + 9, 8, "oak_planks").fill(1, F, 1, 7, F + 3, 7, "air").fill(1, F + 5, 1, 7, F + 8, 7, "air");
        w.fill(4, F, 0, 4, F + 1, 0, "air"); // doorway on the north side
        // stairs up along the east wall inside: x = 7, z = 2..6
        for (int i = 0; i < 5; i++) w.fill(6, F, 2 + i, 7, F + i, 2 + i, "oak_planks");
        w.fill(6, F + 4, 2, 7, F + 4, 6, "air").fill(6, F + 4, 7, 7, F + 4, 7, "oak_planks");
        w.fill(6, F + 4, 3, 7, F + 4, 7, "air"); // the hole in the first floor over the stairs
        for (int i = 0; i < 5; i++) w.fill(6, F, 2 + i, 7, F + i, 2 + i, "oak_planks");
        // window in the south wall of the first floor, and a balcony outside it
        w.fill(3, F + 5, 8, 4, F + 6, 8, "air");
        w.fill(2, F + 4, 9, 5, F + 4, 10, "oak_planks");
        // shed roof 3 blocks south of the balcony, as high as the balcony floor: walls all round, no door
        w.fill(1, F, 14, 6, F + 4, 19, "stone_bricks");
        return w;
    }

    // ---------------------------------------------------------------- priority 2: big areas and long routes

    /**
     * Start and goal 10 blocks apart on either side of a wall; the wall runs from the map's west edge {@code len}
     * blocks east, so the only way is round its east end and back.
     */
    static World longWall(int len) {
        World w = flat(-30, -15, len + 15, 25);
        w.fill(-40, F, 5, len, F + 3, 5, "stone"); // past the ground's edge: no jumping round its west end
        return w;
    }

    /**
     * A basement right under the goal, whose only stairs are at the far end of a tunnel {@code len} blocks long:
     * the goal is 6 blocks above the start and the way there runs out through the tunnel and back on the surface.
     */
    static World basement(int len) {
        World w = flat(-15, -15, len + 15, 15);
        w.fill(-15, G - 20, -15, len + 15, G - 2, 15, "stone");
        // the basement room and tunnel, feet at G - 6
        int fy = G - 6;
        w.fill(-3, fy, -3, 3, fy + 2, 3, "air");
        w.fill(3, fy, -1, len, fy + 2, 1, "air");
        // stairs up at the tunnel's end, along +x
        for (int i = 0; i < 7; i++) w.fill(len + 1 + i, fy + i, -1, len + 1 + i, G, 1, "air");
        for (int i = 0; i < 7; i++) w.fill(len + 1 + i, fy - 1, -1, len + 1 + i, fy - 1 + i, 1, "stone");
        return w;
    }

    /**
     * The goal 300 blocks north; halfway there a wall runs across the whole way west and 150 blocks east, so the
     * route turns east along it, well outside any box around the straight line.
     */
    static World farWall() {
        World w = flat(-200, -10, 200, 310);
        w.fill(-210, F, 150, 150, F + 3, 150, "stone");
        return w;
    }

    /**
     * Switchbacks: start and goal 16 blocks apart, with four walls 80 blocks long between them, each open at the
     * other end; the way runs some 330 blocks up and down the corridors.
     */
    static World switchbacks() {
        World w = flat(-45, -4, 45, 20);
        w.fill(-45, F, -4, 45, F + 3, -4, "stone").fill(-45, F, 20, 45, F + 3, 20, "stone");
        w.fill(-45, F, -4, -45, F + 3, 20, "stone").fill(45, F, -4, 45, F + 3, 20, "stone");
        for (int k = 0; k < 4; k++) {
            int z = 3 + 4 * k;
            if (k % 2 == 0) w.fill(-44, F, z, 41, F + 3, z, "stone");
            else w.fill(-41, F, z, 44, F + 3, z, "stone");
        }
        // a few 2-block gaps (stream crossings) in the corridors
        for (int k = 0; k < 4; k++) w.fill(-10 + 7 * k, G - 3, 4 * k, -9 + 7 * k, G, 2 + 4 * k, "water");
        return w;
    }

    /**
     * Hills and trees: rolling ground with one-block steps, two- and three-block cliffs that need a way round,
     * ponds, and trees (leaves count as floor) over a {@code size} square; seeded.
     */
    static World forest(int size, long seed) {
        World w = new World();
        Random r = new Random(seed);
        int n = size / 16 + 2;
        double[][] grid = new double[n + 1][n + 1];
        for (double[] row : grid) for (int i = 0; i < row.length; i++) row[i] = r.nextDouble();
        int[][] h = new int[size][size];
        for (int x = 0; x < size; x++)
            for (int z = 0; z < size; z++) {
                double gx = x / 16.0, gz = z / 16.0;
                int ix = (int) gx, iz = (int) gz;
                double fx = smooth(gx - ix), fz = smooth(gz - iz);
                double v = lerp(lerp(grid[ix][iz], grid[ix + 1][iz], fx), lerp(grid[ix][iz + 1], grid[ix + 1][iz + 1], fx), fz);
                h[x][z] = G + (int) Math.round(v * 12) - 6;
            }
        for (int x = 0; x < size; x++)
            for (int z = 0; z < size; z++) {
                int top = h[x][z];
                w.fill(x, G - 12, z, x, top, z, top >= G - 3 ? "grass_block" : "sand");
                if (top < G - 3) w.fill(x, top + 1, z, x, G - 3, z, "water");
            }
        for (int k = 0; k < size * size / 90; k++) {
            int x = 2 + r.nextInt(size - 4), z = 2 + r.nextInt(size - 4);
            if (h[x][z] >= G - 3) tree(w, x, h[x][z], z);
        }
        return w;
    }

    static int forestTop(World w, int x, int z) {
        for (int y = G + 20; y > G - 13; y--) {
            var st = w.get(x, y, z);
            if (st != null && !st.name.endsWith("_leaves") && !st.name.endsWith("_log")) return y;
        }
        return G;
    }

    private static double smooth(double t) {
        return t * t * (3 - 2 * t);
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    static void tree(World w, int x, int y, int z) {
        w.fill(x - 2, y + 4, z - 2, x + 2, y + 5, z + 2, "oak_leaves[persistent=true]");
        w.fill(x - 1, y + 6, z - 1, x + 1, y + 6, z + 1, "oak_leaves[persistent=true]");
        w.fill(x, y + 1, z, x, y + 5, z, "oak_log");
    }

    /**
     * A lake 30 blocks across and 3 deep from shore to shore, the whole map wide (no way round): the plan swims.
     * Water nodes have the longest move lists (run, swim up and the held jump at every yaw).
     */
    static World lake() {
        World w = flat(-20, -10, 20, 50);
        w.fill(-20, G - 3, 5, 20, G - 3, 34, "stone").fill(-20, G - 2, 5, 20, G, 34, "water");
        return w;
    }

    // ---------------------------------------------------------------- the list

    static List<Scenario> all() {
        List<Scenario> out = new ArrayList<>();
        Consumer<PlanSettings> fallOk = s -> s.ignoreFallDamage = false;
        out.add(new Scenario("tunnel-lies", "three tunnels whose pits the guide thinks a jump clears; detours outside",
                HardRoutes::tunnelLies, new double[]{0.5, F, 0.5}, new Goal.Block(0, F, 75), null));
        out.add(new Scenario("ravine-bridge", "ground, trees, a ravine; the way over is a parkour bridge 45 blocks along",
                HardRoutes::ravineBridge, new double[]{0.5, F, -5.5}, new Goal.Block(0, F, 20), null));
        out.add(new Scenario("neo-chain", "neo, reverse neo, double neo, single-block landings",
                HardRoutes::neoChain, new double[]{0.5, F, -4.5}, new Goal.Block(0, F, 7), s -> s.ignoreFallDamage = true));
        out.add(new Scenario("triple-neo", "triple neo, 5 blocks of run-up",
                HardRoutes::tripleNeo, new double[]{0.5, F, -4.5}, new Goal.Block(0, F, 3), s -> s.ignoreFallDamage = true));
        out.add(new Scenario("pillar-line", "12 single pillars: 3b, 4b chained, diagonals, ups and downs",
                HardRoutes::pillarLine, new double[]{0.5, F, -1.5}, new Goal.Block(-2, F + 1, 43), s -> s.ignoreFallDamage = true));
        out.add(new Scenario("spiral-tower", "spiral of single blocks round a tower, 25 up, goal on top",
                HardRoutes::spiralTower, new double[]{5.5, F, 5.5}, new Goal.Block(0, F + 26, 0), null));
        out.add(new Scenario("house-to-roof", "doorway, stairs, window, balcony, a jump onto a shed roof",
                HardRoutes::houseToRoof, new double[]{4.5, F, -5.5}, new Goal.Block(3, F + 5, 16), null));
        out.add(new Scenario("wall-60", "goal 10 blocks away behind a wall; the way round is 130 blocks",
                () -> longWall(60), new double[]{0.5, F, 0.5}, new Goal.Block(0, F, 10), null));
        out.add(new Scenario("wall-120", "goal 10 blocks away behind a wall; the way round is 250 blocks",
                () -> longWall(120), new double[]{0.5, F, 0.5}, new Goal.Block(0, F, 10), null));
        out.add(new Scenario("basement-70", "goal 6 above; out through a 70-block tunnel and back",
                () -> basement(70), new double[]{0.5, G - 6, 0.5}, new Goal.Block(0, F, 0), null));
        out.add(new Scenario("basement-140", "goal 6 above; out through a 140-block tunnel and back",
                () -> basement(140), new double[]{0.5, G - 6, 0.5}, new Goal.Block(0, F, 0), null));
        out.add(new Scenario("far-wall", "goal 300 blocks away; a wall across the way ends 150 blocks to the side",
                HardRoutes::farWall, new double[]{0.5, F, 0.5}, new Goal.Block(0, F, 300), null));
        out.add(new Scenario("switchbacks", "goal 16 blocks away; 330 blocks of corridors with streams",
                HardRoutes::switchbacks, new double[]{0.5, F, 0.5}, new Goal.Block(0, F, 18), null));
        out.add(new Scenario("lake", "a lake 30 blocks across and 3 deep from shore to shore; the way is a swim",
                HardRoutes::lake, new double[]{0.5, F, 0.5}, new Goal.Block(0, F, 40), null));
        out.add(new Scenario("forest-200", "200 blocks across hills, cliffs, ponds and trees",
                () -> forest(240, 7), null, null, null));
        return fix(out);
    }

    /** The forest's start and goal depend on its ground: on top of it at two far corners. */
    private static List<Scenario> fix(List<Scenario> in) {
        List<Scenario> out = new ArrayList<>();
        for (Scenario s : in) {
            if (s.start() != null) {
                out.add(s);
                continue;
            }
            World w = s.world().get();
            int sx = 15, sz = 15, gx = 220, gz = 210;
            double[] st = {sx + 0.5, forestTop(w, sx, sz) + 1, sz + 0.5};
            Goal.Block g = new Goal.Block(gx, forestTop(w, gx, gz) + 1, gz);
            out.add(new Scenario(s.name(), s.what(), s.world(), st, g, s.opts()));
        }
        return out;
    }

    static Scenario named(String name) {
        for (Scenario s : all()) if (s.name().equals(name)) return s;
        throw new IllegalArgumentException(name);
    }

    /** Start spots jittered by up to 0.15 blocks that still rest on the start floor (in the game you never stand on exactly the same spot). */
    static List<PlayerSim> starts(Scenario s, World w, int n, long seed) {
        List<PlayerSim> out = new ArrayList<>();
        Random r = new Random(seed);
        PlayerSim home = s.player(w);
        for (int k = 0; k < 10; k++) home.tick(io.github.svgbml.minepather.core.physics.Inputs.none(0));
        out.add(home);
        for (int tries = 0; out.size() < n && tries < n * 100; tries++) {
            PlayerSim p = new PlayerSim(w, s.start()[0] + (r.nextDouble() * 2 - 1) * 0.15, s.start()[1], s.start()[2] + (r.nextDouble() * 2 - 1) * 0.15, 0);
            for (int k = 0; k < 10; k++) p.tick(io.github.svgbml.minepather.core.physics.Inputs.none(0));
            if (p.onGround && Math.abs(p.y - home.y) < 1e-6) out.add(p);
        }
        return out;
    }

    /** The scenario from n jittered start spots, two at a time. */
    static int trials(Scenario s, long budget, int n) {
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        java.util.concurrent.atomic.AtomicInteger made = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicLong ms = new java.util.concurrent.atomic.AtomicLong();
        ThreadLocal<World> worlds = ThreadLocal.withInitial(() -> s.world().get());
        World w0 = s.world().get();
        for (PlayerSim st : starts(s, w0, n, s.name().hashCode())) {
            pool.submit(() -> {
                World w = worlds.get();
                PlayerSim p = st.copy();
                p.world = w;
                PlanSettings ps = s.settings();
                ps.timeBudgetMs = budget;
                ps.cpuTimeBudget = true;
                RouteRunner.Result r = RouteRunner.run(w, p, s.goal(), ps, null);
                if (r.reached()) made.incrementAndGet();
                ms.addAndGet(r.millis());
            });
        }
        pool.shutdown();
        try {
            pool.awaitTermination(1, java.util.concurrent.TimeUnit.DAYS);
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }
        System.out.printf("%-14s %3d of %3d made, %6d ms planning on average%n", s.name(), made.get(), n, ms.get() / n);
        return made.get();
    }

    /** Benchmark: every scenario (or those named) once, printed. Args: [budgetMs] [name...] */
    public static void main(String[] args) {
        long budget = args.length > 0 ? Long.parseLong(args[0]) : 2000;
        java.util.Set<String> only = new java.util.HashSet<>(List.of(args).subList(Math.min(1, args.length), args.length));
        boolean verbose = only.remove("-v"), trace = only.remove("-t");
        int trials = 0;
        for (String o : List.copyOf(only)) if (o.startsWith("-n")) { trials = Integer.parseInt(o.substring(2)); only.remove(o); }
        if (trials > 0) {
            for (Scenario s : all()) if (only.isEmpty() || only.contains(s.name())) trials(s, budget, trials);
            return;
        }
        // warm up the JIT a little on an easy route, as the lab does
        Scenario warm = named("wall-60");
        long end = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < end) {
            World w = warm.world().get();
            new Planner(w, w.bounds(), new Goal.Block(20, F, 0), warm.settings(), 20).plan(warm.player(w));
        }
        int made = 0, n = 0;
        long totalMs = 0;
        for (Scenario s : all()) {
            if (!only.isEmpty() && !only.contains(s.name())) continue;
            World w = s.world().get();
            PlanSettings ps = s.settings();
            ps.timeBudgetMs = budget;
            ps.cpuTimeBudget = true;
            ps.difficulty = Integer.getInteger("difficulty", ps.difficulty); // -Ddifficulty=10: the fastest routes
            long t0 = System.nanoTime();
            RouteRunner.Result r = RouteRunner.run(w, s.player(w), s.goal(), ps, verbose ? System.out : null);
            long wall = (System.nanoTime() - t0) / 1_000_000;
            System.out.printf("%-14s %s  (wall %d ms)%n", s.name(), r, wall);
            if (trace) for (int i = 0; i < r.path().size(); i += 10) {
                double[] q = r.path().get(i);
                System.out.printf(java.util.Locale.ROOT, "    t=%d %.2f %.2f %.2f%n", i, q[0], q[1], q[2]);
            }
            n++;
            totalMs += r.millis();
            if (r.reached()) made++;
        }
        System.out.printf("%d of %d made, %d ms planning%n", made, n, totalMs);
    }
}
