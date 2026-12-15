package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;

/**
 * Runs a whole goto the way the in-game driver does: plan, play the plan in the physics, plan on from where it ends
 * (made while it plays, with the budget that leaves), look again after "no progress" or "nothing connects" as
 * {@link DeadEnds} says. The replay is the physics itself, so a goto that "arrives" is one the game can play.
 */
final class RouteRunner {
    /** Same as the driver (Driver.MAX_REPLANS). */
    static final int MAX_REPLANS = 40;
    /** Plan along the rough route (PlanArea.box with a CoarseMap), as the driver does; off for the old box. */
    static boolean COARSE = !Boolean.getBoolean("noCoarse");

    /** {@code searchMillis}: the part of millis the searches took, their guide maps left out (PlanTimes.searchMs). */
    record Result(boolean reached, int ticks, int plans, long millis, long nodes, String last, double[] end,
                  java.util.List<double[]> path, long searchMillis) {
        @Override
        public String toString() {
            return String.format(java.util.Locale.ROOT, "%-8s %5d ticks %3d plans %7d nodes %6d ms  last: %s  end %.1f %.1f %.1f",
                    reached ? "made" : "MISSED", ticks, plans, nodes, millis, last, end[0], end[1], end[2]);
        }
    }

    /** The box the driver plans in: around player and goal with margin m, at most RADIUS from the player, inside the map. */
    static int[] area(int[] mb, PlayerSim p, Goal goal, int m) {
        Goal.Block g = goal.nearest(p.world, p.bx(), p.by(), p.bz());
        int px = (int) Math.floor(p.x), py = (int) Math.floor(p.y), pz = (int) Math.floor(p.z);
        return new int[]{
                Math.max(Math.max(Math.min(px, g.x()) - m, PlanSettings.boxLo(px, g.x(), m)), mb[0]),
                Math.max(Math.max(Math.min(py, g.y()) - 24, py - PlanSettings.HEIGHT), mb[1]),
                Math.max(Math.max(Math.min(pz, g.z()) - m, PlanSettings.boxLo(pz, g.z(), m)), mb[2]),
                Math.min(Math.min(Math.max(px, g.x()) + m, PlanSettings.boxHi(px, g.x(), m)), mb[3]),
                Math.min(Math.min(Math.max(py, g.y()) + 16, py + PlanSettings.HEIGHT), mb[4] + 2),
                Math.min(Math.min(Math.max(pz, g.z()) + m, PlanSettings.boxHi(pz, g.z(), m)), mb[5])};
    }

    static Result run(World w, PlayerSim start, Goal goal, PlanSettings base, java.io.PrintStream log) {
        return run(w, null, start, goal, base, log);
    }

    /**
     * With {@code planWorld} (null: w), the planner sees that world, while the plan plays in w: the same map with its
     * doors and gates open, as the driver plans; playing, the doors ahead are opened in w as the driver opens them
     * ({@link Doors#ahead}).
     */
    static Result run(World w, World planWorld, PlayerSim start, Goal goal, PlanSettings base, java.io.PrintStream log) {
        return run(w, planWorld, start, goal, base, log, null);
    }

    /**
     * With {@code keepOut}, a server rule the planner can't see: a tick that ends where it says puts the player back
     * where the tick started, standing still ("you are not permitted to leave this area"). Off course, the driver's
     * way: replan, and learn walls ({@link Barriers}) in planWorld, which must then be another copy than w.
     */
    static Result run(World w, World planWorld, PlayerSim start, Goal goal, PlanSettings base, java.io.PrintStream log,
                      java.util.function.Predicate<PlayerSim> keepOut) {
        World pw = planWorld != null ? planWorld : w;
        if (keepOut != null && pw == w) throw new IllegalArgumentException("walls are learned in a copy of the world to plan in");
        Barriers walls = new Barriers();
        int[] mb = w.bounds();
        DeadEnds dead = new DeadEnds();
        PlanSettings s = base.copy();
        s.deadEnds = dead.banned();
        s.guides = new GuideCache();
        PlayerSim replay = start.copy();
        int t = 0, plans = 0;
        long nodes = 0, millis = 0, budget = 0, searchMillis = 0;
        String last = "";
        java.util.List<double[]> path = new java.util.ArrayList<>();
        for (int round = 0; round <= MAX_REPLANS; round++) {
            if (budget == 0) {
                if (keepOut == null) t = settle(replay, t);
                else {
                    // out of a wall just learned first, as the driver steps out
                    for (int k = 0; k < 15; k++, t++) {
                        float away = walls.awayYaw(replay.x, replay.y, replay.z);
                        if (Float.isNaN(away)) break;
                        replay = step(replay, Inputs.walk(away), keepOut);
                    }
                    for (int k = 0; k < 20 && !(replay.onGround && Math.hypot(replay.vx, replay.vz) < 0.003); k++, t++) replay = step(replay, Inputs.none(replay.yaw), keepOut);
                }
            }
            PlanSettings ps = s.copy();
            if (budget > 0) ps.timeBudgetMs = budget;
            budget = 0;
            int[] box;
            if (COARSE) {
                ps.coarse = s.guides.coarse(pw, mb, replay, goal, ps.maxSafeDrop(20), PlanArea.needsCoarse(mb, replay, goal.nearest(pw, replay.bx(), replay.by(), replay.bz()), dead.margin()));
                box = s.guides.area(PlanArea.box(mb, replay, goal.nearest(pw, replay.bx(), replay.by(), replay.bz()), dead.margin(), ps.coarse), goal);
                if (log != null && ps.coarse != null) {
                    var rt = ps.coarse.route(replay, PlanArea.ROUTE_SPAN);
                    log.printf(java.util.Locale.ROOT, "  at %.1f %.1f %.1f coarse %.0f, route %d, end %s, box %s%n", replay.x, replay.y, replay.z,
                            ps.coarse.dist(replay), rt.size(), rt.isEmpty() ? "-" : java.util.Arrays.toString(rt.get(rt.size() - 1)), java.util.Arrays.toString(box));
                }
            } else box = s.guides.area(area(mb, replay, goal, dead.margin()), goal);
            walls.apply(pw);
            ps.barriers = walls;
            PlayerSim from = replay.copy();
            from.world = pw;
            Plan plan = new Planner(pw, box, goal, ps, 20).plan(from);
            plans++;
            nodes += plan.nodesExpanded();
            millis += plan.millis();
            searchMillis += plan.times().searchMs();
            last = plan.text();
            int before = dead.banned().size();
            if (dead.retry(plan)) {
                if (log != null) log.printf("  %s, %d nodes, %d ms: %s%n", plan.text(), plan.nodesExpanded(), plan.millis(),
                        dead.banned().size() > before ? "banned " + plan.stuckOn()
                                : plan.status().noRoute() ? "looking " + dead.margin() + " around" : "again");
                continue;
            }
            if (log != null) log.printf("  %s: %d ticks, %d nodes, %d ms%n", plan.text(), plan.ticks(), plan.nodesExpanded(), plan.millis());
            int k = 0;
            boolean off = false;
            for (Inputs in : plan.inputs()) {
                if (pw != w) for (int[] d : Doors.ahead(w, plan.predicted(), k, Doors.AHEAD, replay.x, replay.y, replay.z, s)) Doors.open(w, d);
                if (keepOut != null) replay = step(replay, in, keepOut);
                else replay.tick(in);
                t++;
                path.add(new double[]{replay.x, replay.y, replay.z});
                double[] e = plan.predicted().get(k);
                k++;
                if (keepOut != null && (Math.hypot(replay.x - e[0], replay.z - e[2]) > 0.25 || Math.abs(replay.y - e[1]) > 0.5)) {
                    int[] wall = walls.miss(plan.predicted(), k - 1, replay.x, replay.y, replay.z);
                    if (wall != null) s.guides = new GuideCache();
                    if (log != null) log.printf(java.util.Locale.ROOT, "  off course at tick %d, at %.2f %.2f %.2f, plan %.2f %.2f %.2f%s%n", k, replay.x, replay.y, replay.z, e[0], e[1], e[2], wall == null ? "" : ", wall at " + java.util.Arrays.toString(wall));
                    off = true;
                    break;
                }
            }
            if (off) {
                budget = 0;
                continue;
            }
            budget = s.aheadBudget(plan.ticks());
            if (plan.complete() || plan.ticks() == 0 || goal.reached(replay)) break;
            if (!replay.onGround && !replay.inWater) break; // the game would be falling or flying here
        }
        if (log != null && !walls.isEmpty()) log.printf("  %d walls learned%n", walls.size());
        return new Result(goal.reached(replay), t, plans, millis, nodes, last, new double[]{replay.x, replay.y, replay.z}, path, searchMillis);
    }

    /** One tick; one that ends where keepOut says puts the player back where it started, standing still. */
    static PlayerSim step(PlayerSim p, Inputs in, java.util.function.Predicate<PlayerSim> keepOut) {
        PlayerSim was = p.copy();
        p.tick(in);
        if (!keepOut.test(p)) return p;
        was.vx = was.vy = was.vz = 0;
        return was;
    }

    /** The driver lets go of the keys and waits (up to 20 ticks) until the player stands still. */
    static int settle(PlayerSim p, int t) {
        for (int k = 0; k < 20 && !(p.onGround && Math.hypot(p.vx, p.vz) < 0.003); k++) {
            p.tick(Inputs.none(p.yaw));
            t++;
        }
        return t;
    }
}
