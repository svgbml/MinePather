package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.io.MapFile;
import io.github.svgbml.minepather.core.memory.Sectioner;
import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.MoveRules;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.DeadEnds;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.GuideCache;
import io.github.svgbml.minepather.core.plan.PlanArea;
import io.github.svgbml.minepather.core.plan.Plan;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.plan.Planner;
import io.github.svgbml.minepather.core.world.World;

import java.nio.file.Path;
import java.util.List;
import java.util.ArrayList;

/**
 * Offline runner: plans on an exported map and checks the plan by replaying it in the physics.
 * <pre>
 * gradlew :core:run --args="map.json [--goal x y z] [--start x y z] [--ignore-fall] [--fall-damage N] [--budget ms] [--weight w] [--trace] [--guide] [--via x y z]... [--area x1 y1 z1 x2 y2 z2] [--trials N [--name jump]] [--json-out run.json] [--routes file] | course ... | lablog"
 * </pre>
 * Start and goal default to the ones saved in the map.
 */
public final class Lab {
    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            System.out.println("usage: Lab map.json [--goal x y z] [--start x y z] [--ignore-fall] [--fall-damage N] [--budget ms] [--weight w] [--trace] [--guide] [--via x y z]... [--area x1 y1 z1 x2 y2 z2] [--trials N [--name jump]] [--json-out run.json] [--routes file] | course ... | lablog");
            System.exit(2);
        }
        if (args[0].equals("course")) {
            JumpCourse.main(java.util.Arrays.copyOfRange(args, 1, args.length));
            return;
        }
        if (args[0].equals("lablog")) { // move runs logged the old way into the month files, rebuild the totals
            LabLogTotals.main(java.util.Arrays.copyOfRange(args, 1, args.length));
            return;
        }
        MapFile map = MapFile.read(Path.of(args[0]));
        // the movement of the version the map was exported from, unless -Dminepather.mc says otherwise
        MoveRules.current = MoveRules.of(System.getProperty("minepather.mc", map.mc));
        double[] start = map.player;
        int[] goal = map.goal;
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true; // the same search however many runs share the computer
        boolean trace = false, guide = false;
        String jsonOut = null;
        int trials = 0;
        String name = null;
        List<Goal> via = new ArrayList<>();
        int[] mb = map.bounds();
        for (int i = 1; i < args.length; i++) {
            switch (args[i]) {
                case "--goal" -> goal = new int[]{Integer.parseInt(args[++i]), Integer.parseInt(args[++i]), Integer.parseInt(args[++i])};
                case "--start" -> start = new double[]{Double.parseDouble(args[++i]), Double.parseDouble(args[++i]),
                        Double.parseDouble(args[++i]), 0};
                case "--ignore-fall" -> s.ignoreFallDamage = true;
                case "--fall-damage" -> { // take up to this much fall damage per drop, as a survival player may
                    s.maxFallDamagePerJump = Integer.parseInt(args[++i]);
                    s.minHealth = 1;
                }
                case "--budget" -> s.timeBudgetMs = Long.parseLong(args[++i]);
                case "--weight" -> s.heuristicWeight = Double.parseDouble(args[++i]);
                case "--trace" -> trace = true;
                case "--json-out" -> jsonOut = args[++i]; // the run for tools/viewer: blocks, ticks, inputs, plans
                case "--guide" -> guide = true;
                case "--trials" -> trials = Integer.parseInt(args[++i]);
                case "--name" -> name = args[++i];
                case "--via" -> via.add(new Goal(Integer.parseInt(args[++i]), Integer.parseInt(args[++i]), Integer.parseInt(args[++i])));
                case "--area" -> { // keep the planner inside this box, e.g. a building whose outside is off limits
                    int[] a = new int[6];
                    for (int k = 0; k < 6; k++) a[k] = Integer.parseInt(args[++i]);
                    mb = new int[]{Math.max(mb[0], Math.min(a[0], a[3])), Math.max(mb[1], Math.min(a[1], a[4])),
                            Math.max(mb[2], Math.min(a[2], a[5])), Math.min(mb[3], Math.max(a[0], a[3])),
                            Math.min(mb[4], Math.max(a[1], a[4])), Math.min(mb[5], Math.max(a[2], a[5]))};
                }
                case "--routes" -> { // a route memory file from the game (minepather/routes/...); read, never written
                    s.memory = io.github.svgbml.minepather.core.memory.RouteMemory.read(Path.of(args[++i]));
                    System.out.println("route memory: " + s.memory.sections().size() + " remembered section(s)");
                }
                default -> throw new IllegalArgumentException("unknown option " + args[i]);
            }
        }
        if (start == null || goal == null) throw new IllegalArgumentException("map has no start/goal; pass --start and --goal");

        World w = map.toWorld();
        PlayerSim p = new PlayerSim(w, start[0], start[1], start[2], start.length > 3 ? (float) start[3] : 0);
        Goal g = new Goal(goal[0], goal[1], goal[2]);
        if (trials > 0) {
            if (name == null) name = String.format(java.util.Locale.ROOT, "%.1f %.1f %.1f to %s", start[0], start[1], start[2], g);
            trials(map, mb, Path.of(args[0]).getFileName().toString(), start, via, g, s, trials, name);
            return;
        }
        if (guide) {
            for (double[] c : new Planner(w, area(mb, p, g), g, s, 20).guideRoute(p))
                System.out.printf("guide %4.0f %4.0f %4.0f  feet %7.3f  %6.1f ticks to go%n", c[0], c[1], c[2], c[3], c[4]);
        }
        // like the in-game driver: checkpoints (--via) first, in order, then the goal
        PlayerSim replay = p.copy();
        PlanView view = jsonOut == null ? null : new PlanView(replay);
        int t = 0;
        long[] ahead = {0};
        via.add(g);
        for (Goal target : via) {
            if (target != g) System.out.println("checkpoint " + target);
            PlanSettings ls = s.copy();
            ls.stopAtGoal = s.stopAtGoal && target == g; // a checkpoint: run on
            t = playTo(w, mb, replay, target, ls, trace, t, System.out, ahead, null, () -> false, view);
            if (!target.reached(replay)) break;
            if (target != g) System.out.printf("  checkpoint reached after %d ticks (%.1f s)%n", t, t / 20.0);
        }
        String end = String.format(java.util.Locale.ROOT, "replay ends at %.2f %.2f %.2f after %d ticks (%.1f s), goal %s%s, fall damage %d",
                replay.x, replay.y, replay.z, t, t / 20.0, g, g.reached(replay) ? " reached" : " NOT reached", replay.totalFallDamage);
        System.out.println(end);
        if (view != null) {
            view.write(Path.of(jsonOut), w, Path.of(args[0]).getFileName().toString(), via, g.reached(replay), end);
            System.out.println("wrote " + Path.of(jsonOut).toAbsolutePath() + ": open it in tools/viewer/index.html");
        }
        System.exit(g.reached(replay) ? 0 : 1);
    }

    /** A few plans whose results are thrown away, so the measured ones run compiled code. */
    static void warmUp(World w, int[] mb, double[] st, Goal g, PlanSettings s) {
        PlayerSim p = new PlayerSim(w, st[0], st[1], st[2], (float) st[3]);
        long end = System.currentTimeMillis() + 8000;
        while (System.currentTimeMillis() < end) new Planner(w, area(mb, p, g), g, s, 20).plan(p.copy());
    }

    /**
     * Plan, play it, plan on from its end like the driver: the next plan is made while this one plays, with the
     * budget that leaves, or after a stop when the plan is too short for that. Returns the tick count.
     * {@code ahead} carries the budget for the first plan from one leg to the next (0: stop first). When
     * {@code path} isn't null, every played tick adds the feet position to it.
     */
    static int playTo(World w, int[] mb, PlayerSim replay, Goal target, PlanSettings s, boolean trace, int t,
                      java.io.PrintStream out, long[] ahead, List<double[]> path, java.util.function.BooleanSupplier cancelled) {
        return playTo(w, mb, replay, target, s, trace, t, out, ahead, path, cancelled, null);
    }

    /** {@link #playTo} that also adds every tick and plan to {@code rec}, when it isn't null. */
    static int playTo(World w, int[] mb, PlayerSim replay, Goal target, PlanSettings s, boolean trace, int t,
                      java.io.PrintStream out, long[] ahead, List<double[]> path, java.util.function.BooleanSupplier cancelled,
                      PlanView rec) {
        // like the driver: look again after "no progress", banning the guide step it got stuck on
        DeadEnds dead = new DeadEnds();
        s = s.copy();
        s.deadEnds = dead.banned();
        s.guides = new GuideCache();
        long budget = ahead[0];
        for (int round = 0; round <= MAX_REPLANS && !cancelled.getAsBoolean(); round++) {
            if (budget == 0) t = settle(replay, t, rec);
            PlanSettings ps = s.copy();
            if (budget > 0) ps.timeBudgetMs = budget;
            budget = 0; // after a plan that comes back empty the driver stops, then plans with the full budget
            // like the driver: a rough map of the area ahead picks the box along the way round
            ps.coarse = s.guides.coarse(w, mb, replay, target, ps.maxSafeDrop(20), PlanArea.needsCoarse(mb, replay, target, dead.margin()));
            int[] box = s.guides.area(PlanArea.box(mb, replay, target, dead.margin(), ps.coarse), target);
            Plan plan = new Planner(w, box, target, ps, 20).plan(replay.copy());
            int before = dead.banned().size();
            if (dead.retry(plan)) {
                String then = dead.banned().size() > before ? "banned the step " + plan.stuckOn()
                        : plan.status().startsWith("no route") ? "looking " + dead.margin() + " blocks around" : "looking again";
                out.printf("%s, %d nodes: %s%n", plan.status(), plan.nodesExpanded(), then);
                if (rec != null) rec.plan(t, plan, then);
                continue;
            }
            out.printf("%s: %d ticks (%.1f s), %d nodes, %d ms%n", plan.status(), plan.ticks(), plan.ticks() / 20.0,
                    plan.nodesExpanded(), plan.millis());
            if (rec != null) rec.plan(t, plan, null);
            for (Inputs in : plan.inputs()) {
                replay.tick(in);
                t++;
                if (path != null) path.add(new double[]{replay.x, replay.y, replay.z});
                if (rec != null) rec.tick(in, replay);
                if (trace) out.printf("%4d %-40s %8.3f %8.3f %8.3f%n", t, describe(in), replay.x, replay.y, replay.z);
            }
            if (!plan.complete()) out.printf("  ends at %.2f %.2f %.2f%n", replay.x, replay.y, replay.z);
            budget = s.aheadBudget(plan.ticks());
            ahead[0] = budget;
            if (plan.complete() || plan.ticks() == 0 || target.reached(replay)) break;
            if (!replay.onGround && !replay.inWater) break; // the game would be falling or flying here
        }
        return t;
    }

    /**
     * The whole route the way a goto finds it before moving, without playing it in the game: leg by leg, plans,
     * plays each plan in the physics and plans on from its end. Returns the feet position at every tick, from the
     * start; it ends short of the last goal when no way was found or {@code cancelled} turned true.
     */
    public static List<double[]> preview(World w, int[] mb, PlayerSim start, List<Goal> legs, PlanSettings s,
                                         java.util.function.BooleanSupplier cancelled) {
        return preview(w, mb, start, legs, s, cancelled, null);
    }

    /** The same, and the keys of every tick after the first point into {@code inputs} (null: not wanted). */
    public static List<double[]> preview(World w, int[] mb, PlayerSim start, List<Goal> legs, PlanSettings s,
                                         java.util.function.BooleanSupplier cancelled, List<Inputs> inputs) {
        PlayerSim at = start.copy();
        settle(at, 0); // the driver waits until the player stands still before its first plan
        List<double[]> path = new ArrayList<>();
        path.add(new double[]{at.x, at.y, at.z});
        for (Goal g : legs) {
            PlanSettings ls = s.copy();
            ls.stopAtGoal = s.stopAtGoal && g == legs.get(legs.size() - 1); // a checkpoint: run on
            at = wholeLeg(w, mb, at, g, ls, path, cancelled, inputs);
            if (!g.reached(at) || cancelled.getAsBoolean()) break;
        }
        return path;
    }

    /**
     * Replays a preview from its start with its keys and gives the positions stood on, climbed or swum, a tick each,
     * the way the game's Recorder collects them on a goto: for the route memory (Sectioner).
     */
    public static List<Sectioner.Step> previewSteps(PlayerSim start, List<Inputs> inputs) {
        PlayerSim at = start.copy();
        settle(at, 0);
        List<Sectioner.Step> out = new ArrayList<>();
        boolean airborne = false, jumped = false;
        for (Inputs in : inputs) {
            at.tick(in);
            boolean climbing = at.onClimbable() && !at.onGround;
            if (!at.onGround && !climbing && !at.inWater) {
                if (!airborne) jumped = at.vy > 0;
                airborne = true;
                continue;
            }
            Sectioner.How how = climbing ? Sectioner.How.CLIMB : at.inWater ? Sectioner.How.SWIM
                    : airborne && jumped ? Sectioner.How.JUMP : Sectioner.How.WALK;
            airborne = false;
            out.add(new Sectioner.Step((int) Math.floor(at.x), (int) Math.floor(at.y), (int) Math.floor(at.z), how));
        }
        return out;
    }

    /**
     * One leg of {@link #preview}, like the driver's search for the whole route: each part is planned with the full
     * budget from where the parts so far end, in the air too. A dead end (a search from there that gets nowhere)
     * throws those parts away and searches again from the leg's start, with the step it was stuck on banned; the
     * same search from the dead end itself would only find the same dead end. Adds the played ticks to path and
     * returns the player where they end.
     */
    static PlayerSim wholeLeg(World w, int[] mb, PlayerSim from, Goal target, PlanSettings s, List<double[]> path,
                              java.util.function.BooleanSupplier cancelled, List<Inputs> inputs) {
        DeadEnds dead = new DeadEnds();
        s = s.copy();
        s.deadEnds = dead.banned();
        s.guides = new GuideCache();
        int mark = path.size();
        PlayerSim at = from.copy();
        for (int round = 0, parts = 0; round <= MAX_REPLANS && parts < MAX_REPLANS && !cancelled.getAsBoolean(); round++) {
            PlanSettings ps = s.copy();
            ps.coarse = s.guides.coarse(w, mb, at, target, ps.maxSafeDrop(20), PlanArea.needsCoarse(mb, at, target, dead.margin()));
            int[] box = s.guides.area(PlanArea.box(mb, at, target, dead.margin(), ps.coarse), target);
            Plan plan = new Planner(w, box, target, ps, 20).plan(at.copy());
            if (dead.retry(plan)) {
                if (path.size() > mark) { // back to the leg's start
                    if (inputs != null) inputs.subList(inputs.size() - (path.size() - mark), inputs.size()).clear();
                    path.subList(mark, path.size()).clear();
                    at = from.copy();
                    parts = 0;
                }
                continue;
            }
            for (Inputs in : plan.inputs()) {
                at.tick(in);
                path.add(new double[]{at.x, at.y, at.z});
                if (inputs != null) inputs.add(in);
            }
            parts++;
            if (plan.complete() || plan.ticks() == 0 || target.reached(at)) break;
        }
        return at;
    }

    /** The driver lets go of the keys and waits (up to 20 ticks) until the player stands still. */
    static int settle(PlayerSim replay, int t) {
        return settle(replay, t, null);
    }

    static int settle(PlayerSim replay, int t, PlanView rec) {
        for (int k = 0; k < 20 && !(replay.onGround && Math.hypot(replay.vx, replay.vz) < 0.003); k++) {
            Inputs in = Inputs.none(replay.yaw);
            replay.tick(in);
            t++;
            if (rec != null) rec.tick(in, replay);
        }
        return t;
    }

    /**
     * The whole run (checkpoints, replans) {@code n} times from slightly different start spots, on several threads;
     * prints and logs the success rate.
     */
    static void trials(MapFile map, int[] mb, String mapName, double[] start, List<Goal> via, Goal g, PlanSettings s, int n, String name)
            throws InterruptedException {
        ThreadLocal<World> worlds = ThreadLocal.withInitial(map::toWorld); // the world caches shapes: one per thread
        List<double[]> starts = Trials.starts(map.toWorld(), start, n, name.hashCode());
        int threads = Math.max(1, Math.min(n, Runtime.getRuntime().availableProcessors() / 2));
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(threads);
        java.io.PrintStream quiet = new java.io.PrintStream(java.io.OutputStream.nullOutputStream());
        java.util.concurrent.atomic.AtomicInteger made = new java.util.concurrent.atomic.AtomicInteger();
        // warm-up, not counted: the first searches run before Java has compiled the planner and get far fewer nodes
        System.out.printf("%s: warming up...%n", name);
        warmUp(map.toWorld(), mb, starts.get(0), g, s);
        System.out.printf("%s: %d attempts on %d threads...%n", name, n, threads);
        for (double[] st : starts) {
            pool.submit(() -> {
                // the pool keeps what a task throws in a future nobody reads: catch it here, so it shows as a miss
                try {
                    World w = worlds.get();
                    PlayerSim replay = new PlayerSim(w, st[0], st[1], st[2], (float) st[3]);
                    int t = 0;
                    long[] ahead = {0};
                    List<Goal> route = new ArrayList<>(via);
                    route.add(g);
                    StringBuilder splits = new StringBuilder();
                    for (Goal target : route) {
                        PlanSettings ls = s.copy();
                        ls.stopAtGoal = s.stopAtGoal && target == g; // a checkpoint: run on
                        t = playTo(w, mb, replay, target, ls, false, t, quiet, ahead, null, () -> false);
                        if (!target.reached(replay)) break;
                        if (target != g) splits.append(splits.length() == 0 ? " (checkpoints at tick " : ", ").append(t);
                    }
                    if (splits.length() > 0) splits.append(")");
                    boolean ok = g.reached(replay);
                    if (ok) made.incrementAndGet();
                    synchronized (System.out) {
                        System.out.printf(java.util.Locale.ROOT, "  from %.2f %.2f %.2f: %s after %d ticks%s, ends at %.2f %.2f %.2f%n",
                                st[0], st[1], st[2], ok ? "made" : "missed", t, splits, replay.x, replay.y, replay.z);
                    }
                } catch (RuntimeException | Error e) {
                    synchronized (System.out) {
                        System.out.printf(java.util.Locale.ROOT, "  from %.2f %.2f %.2f: missed, the attempt threw%n", st[0], st[1], st[2]);
                        e.printStackTrace(System.out);
                    }
                }
            });
        }
        pool.shutdown();
        pool.awaitTermination(1, java.util.concurrent.TimeUnit.DAYS);
        String opts = (s.ignoreFallDamage ? ", fall damage ignored" : "") + (via.isEmpty() ? "" : ", " + via.size() + " checkpoint(s)");
        Trials.report(String.format(java.util.Locale.ROOT, "%s, budget %d ms%s", mapName, s.timeBudgetMs, opts),
                List.of(new Trials.Row(name, n, made.get())));
    }

    /** Same as the driver (Driver.MAX_REPLANS). */
    static final int MAX_REPLANS = 40;

    /** The box around player and goal that the in-game driver plans in, clipped to the export. */
    static int[] area(int[] mb, PlayerSim p, Goal g) {
        return area(mb, p, g, PlanSettings.AREA_MARGIN);
    }

    static int[] area(int[] mb, PlayerSim p, Goal g, int m) {
        // the same box as the driver's: around player and goal, at most RADIUS from the player (see PlanSettings.boxLo)
        return PlanArea.around(mb, p, g, m);
    }

    static String describe(Inputs in) {
        StringBuilder sb = new StringBuilder(String.format("yaw %6.1f", in.yaw()));
        if (in.forward()) sb.append(" fwd");
        if (in.back()) sb.append(" back");
        if (in.left()) sb.append(" left");
        if (in.right()) sb.append(" right");
        if (in.sprint()) sb.append(" sprint");
        if (in.jump()) sb.append(" jump");
        if (in.sneak()) sb.append(" sneak");
        return sb.toString();
    }
}
