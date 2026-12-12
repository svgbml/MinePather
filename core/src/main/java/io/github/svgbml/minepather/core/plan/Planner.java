package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.Mth;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Hybrid A* over player states. Each edge is a short input sequence (a "move") run through the physics;
 * an edge exists only if the physics says it works. States that land in the same small cell with similar
 * velocity are merged. The {@link GuideMap} (backward search from the goal) is the heuristic.
 */
public final class Planner {
    private final World world;
    private final int[] bounds;
    private final Goal goal;
    private final PlanSettings s;
    private final int health;
    private GuideMap guide;

    /** A move: per-tick inputs, played until done or (for jumps) until the player lands. */
    /** From tick turnAt on (if target is set) the player steers straight at target {x, z}: a neo's turn in the air. */
    /**
     * With edgeJump the player runs with {@code rest} and jumps on the last tick they still stand (one tick ahead they
     * would be off the edge), then holds {@code rest} until landing: the latest possible take-off, as parkour players do.
     */
    private record Move(Inputs first, Inputs rest, int minTicks, int maxTicks, boolean untilLanded, double tickPenalty,
                        int turnAt, double[] target, boolean edgeJump) {
        Move(Inputs first, Inputs rest, int minTicks, int maxTicks, boolean untilLanded, double tickPenalty) {
            this(first, rest, minTicks, maxTicks, untilLanded, tickPenalty, 0, null, false);
        }

        Move(Inputs first, Inputs rest, int minTicks, int maxTicks, boolean untilLanded, double tickPenalty, int turnAt,
             double[] target) {
            this(first, rest, minTicks, maxTicks, untilLanded, tickPenalty, turnAt, target, false);
        }
    }

    /** Running ticks an edge jump looks ahead for an edge before it gives up. */
    private static final int EDGE_RUN = 12;

    private static final class Node {
        final PlayerSim p;
        final Node parent;
        final List<Inputs> steps;
        /** g: the cost so far, with what hard jumps cost ({@link Hardness}); t: the same without that. */
        final double g, t, h;
        final boolean atGoal;

        Node(PlayerSim p, Node parent, List<Inputs> steps, double g, double t, double h, boolean atGoal) {
            this.p = p;
            this.parent = parent;
            this.steps = steps;
            this.g = g;
            this.t = t;
            this.h = h;
            this.atGoal = atGoal;
        }
    }

    /**
     * @param bounds {minX, minY, minZ, maxX, maxY, maxZ}: the area the planner may use (the snapshot)
     * @param health current health in half-hearts
     */
    public Planner(World world, int[] bounds, Goal goal, PlanSettings settings, int health) {
        this.world = world;
        this.bounds = bounds;
        this.goal = goal;
        this.s = settings;
        this.health = health;
    }

    private volatile boolean cancelled;

    /** Ends a running search soon, as if its time were up; for a plan that is no longer wanted. */
    public void cancel() {
        cancelled = true;
    }

    public Plan plan(PlayerSim start) {
        long t0 = now();
        guide = s.guides != null
                ? s.guides.get(world, bounds, goal, s.maxSafeDrop(health), s.deadEnds, start.jumpBoost, start.speedEffect, s.coarse, s.hardnessCost())
                : new GuideMap(world, bounds, goal, s.maxSafeDrop(health), s.deadEnds, start.jumpBoost, start.speedEffect, s.coarse, s.hardnessCost());
        double h0 = guide.h(start, goal);
        if (h0 == Double.POSITIVE_INFINITY) {
            return Plan.failed("no route: nothing connects to the goal", 0, now() - t0);
        }
        long deadline = t0 + s.timeBudgetMs;

        PriorityQueue<Node> open = new PriorityQueue<>((a, b) -> Double.compare(f(a), f(b)));
        // per merge cell the lowest cost and the lowest cost without hard jumps of the states that got there: a state
        // stays if it beats either. By cost alone, an easy state there that leads nowhere would crowd out the hard one
        // a course needs (a run of neos)
        Map<Long, double[]> best = new HashMap<>();
        Node root = new Node(start.copy(), null, List.of(), 0, 0, h0, goal.reached(start));
        if (root.atGoal) return build(start, root, true, "already there", 0, t0);
        open.add(root);
        best.put(cell(root.p), new double[]{0, 0});
        Node closest = root;
        int expanded = 0;

        while (!open.isEmpty()) {
            if ((expanded & 15) == 0 && (now() > deadline || cancelled)) break;
            Node n = open.poll();
            double[] known = best.get(cell(n.p));
            if (known != null && known[0] < n.g && known[1] < n.t) continue;
            if (n.atGoal) return build(start, n, true, "found", expanded, t0);
            // a map's trigger ends the plan: the next one is made from where it puts you (in an area around there),
            // with the effects it gave
            if (n.p.triggered != start.triggered)
                return build(start, n, false, Math.hypot(n.p.x - n.parent.p.x, n.p.z - n.parent.p.z) + Math.abs(n.p.y - n.parent.p.y) > 8
                        ? "teleported" : "effects changed", expanded, t0);
            if (n != root && guide.atExit(n.p, goal)) return build(start, n, false, "partial (edge of the searched area)", expanded, t0);
            expanded++;
            if (n.h < closest.h && (n.p.onGround || n.p.inWater) && canStop(n)) closest = n;
            for (Move m : moves(n.p)) {
                Node c = apply(n, m);
                if (c == null) continue;
                long key = cell(c.p);
                double[] prev = best.get(key);
                if (prev == null) best.put(key, new double[]{c.g, c.t});
                else if (prev[0] <= c.g && prev[1] <= c.t) continue;
                else {
                    prev[0] = Math.min(prev[0], c.g);
                    prev[1] = Math.min(prev[1], c.t);
                }
                open.add(c);
            }
        }
        boolean timedOut = now() > deadline;
        if (closest == root) {
            // where the guide only leads near a goal nothing connects to, and the player is already as near as
            // the search gets: the same as nothing connecting, so the area grows (DeadEnds)
            if (guide.endsShortOfGoal(start))
                return Plan.failed("no route: nothing connects to the goal, only near it", expanded, now() - t0);
            return Plan.failed(timedOut ? "no progress within the time limit" : "no route found", expanded,
                    now() - t0, guide.firstStep(start));
        }
        return build(start, closest, false, timedOut ? "partial (time limit)" : "partial (closest reachable)", expanded, t0);
    }

    /**
     * A partial plan ends with the keys let go: only a node where the player then comes to a stop without falling
     * (not at the edge of a run-up at full speed) may end one.
     */
    private boolean canStop(Node n) {
        PlayerSim q = n.p.copy();
        for (int k = 0; k < 20 && !((q.onGround || q.inWater) && Math.hypot(q.vx, q.vz) < 0.003); k++) q.tick(Inputs.none(q.yaw));
        if (!q.onGround && !q.inWater) return false;
        if (q.y < n.p.y - 0.6 && !q.inWater) return false;
        return guide.h(q, goal) <= n.h + 2;
    }

    /** For debugging: the route the guide map has in mind from this start, one stand cell per entry. */
    public List<double[]> guideRoute(PlayerSim start) {
        return new GuideMap(world, bounds, goal, s.maxSafeDrop(health), s.deadEnds, start.jumpBoost, start.speedEffect, s.coarse, s.hardnessCost()).route(start);
    }

    private static final java.lang.management.ThreadMXBean THREADS = java.lang.management.ManagementFactory.getThreadMXBean();

    /** Milliseconds, on the clock the settings ask for. */
    private long now() {
        return s.cpuTimeBudget ? THREADS.getCurrentThreadCpuTime() / 1_000_000 : System.currentTimeMillis();
    }

    private double f(Node n) {
        return n.g + s.heuristicWeight * n.h;
    }

    /** Merge key: position in 1/4 blocks, ground state, sprinting, and velocity in coarse buckets. */
    private static long cell(PlayerSim p) {
        long h = Mth.floor(p.x * 4);
        h = h * 31 + Mth.floor(p.y * 4);
        h = h * 31 + Mth.floor(p.z * 4);
        h = h * 31 + Math.round(p.vx * 6);
        h = h * 31 + Math.round(p.vz * 6);
        h = h * 31 + (p.onGround ? 0 : Math.round(p.vy * 4) + 7);
        h = h * 31 + (p.onGround ? 1 : 0) + (p.sprinting ? 2 : 0) + (p.pose.ordinal() << 2);
        return h;
    }

    /** Extra ticks a plan is charged for turning the keys right round (180 degrees) between two moves. */
    static final double TURN_COST = 2;

    private List<Move> moves(PlayerSim p) {
        // steer around the guide's downhill direction; all 8 compass directions only when there's none
        List<Float> yaws = new ArrayList<>();
        float down = guide.downhillYaw(p);
        if (Float.isNaN(down)) {
            for (int i = 0; i < 8; i++) yaws.add(i * 45F);
        } else {
            for (float d : new float[]{0, -30, 30, -70, 70, 180}) yaws.add(down + d);
        }
        yaws.add(GuideMap.yawTo(goal.x() + 0.5 - p.x, goal.z() + 0.5 - p.z));
        float next = guide.nextYaw(p);
        if (!Float.isNaN(next)) for (float d : new float[]{0, -10, 10}) yaws.add(next + d);

        boolean grounded = p.onGround || p.inWater || p.onClimbable();
        boolean wet = p.inWater || p.onClimbable() || p.horizontalCollision;
        List<Move> out = new ArrayList<>();
        for (float yaw : yaws) {
            Inputs run = s.allowSprint ? Inputs.sprint(yaw) : Inputs.walk(yaw);
            if (grounded) {
                out.add(new Move(run, run, 4, 4, false, 0));
                out.add(new Move(run.withJump(true), run, 1, 30, true, 0));
                if (p.onGround) out.add(new Move(run, run, 1, 30, true, 0, 0, null, true));
                out.add(new Move(Inputs.walk(yaw).withSneak(true), Inputs.walk(yaw).withSneak(true), 3, 3, false, 0.2));
            } else {
                out.add(new Move(run, run, 3, 3, false, 0));
            }
            if (wet) out.add(new Move(run.withJump(true), run.withJump(true), 4, 4, false, 0));
        }
        // finer angles for the take-off only: a long diagonal jump at the limit off a small run-up needs the line
        // within a few degrees (a 5-block gap 2 over and 2 down, off one block, was made from 9 of 40 spots)
        if (!Float.isNaN(next) && p.onGround)
            for (float d : new float[]{-5, 5, -20, 20}) {
                Inputs run = s.allowSprint ? Inputs.sprint(next + d) : Inputs.walk(next + d);
                out.add(new Move(run.withJump(true), run, 1, 30, true, 0));
                out.add(new Move(run, run, 1, 30, true, 0, 0, null, true));
            }
        out.add(new Move(Inputs.none(p.yaw), Inputs.none(p.yaw), 4, 4, false, 0.5));
        // in front of a map's button: press it
        var tp = p.onGround && !world.triggers.isEmpty() ? world.triggerAt(p.bx(), p.by(), p.bz()) : null;
        if (tp != null && tp.button() != null && (tp.to() == null || guide.usable.contains(tp))) {
            int[] b = tp.button();
            Inputs press = Inputs.none(GuideMap.yawTo(b[0] + 0.5 - p.x, b[2] + 0.5 - p.z)).withUse(true);
            out.add(new Move(press, press, 1, 1, false, 0));
        }
        // a neo: jump off to one side of the wall and turn in towards the landing once past its end
        double[] neo = p.onGround ? guide.neoTarget(p) : null;
        if (neo != null) {
            float at = GuideMap.yawTo(neo[0] - p.x, neo[1] - p.z);
            for (float d : new float[]{-50, -30, -15, 15, 30, 50}) {
                Inputs run = s.allowSprint ? Inputs.sprint(at + d) : Inputs.walk(at + d);
                for (int turn : new int[]{3, 6, 9, 12})
                    out.add(new Move(run.withJump(true), run, 1, 30, true, 0, turn, neo));
            }
            // an edge neo: run slanting to the side edge of the run-up, jump off its last bit, then turn in. Where the
            // landing is narrow (a ladder right behind the wall's end) only this swings back far enough in time
            for (float side : new float[]{-1, 1})
                for (float air : new float[]{10, 20})
                    for (int turn : new int[]{1, 4}) {
                        Inputs run = s.allowSprint ? Inputs.sprint(at + side * 30) : Inputs.walk(at + side * 30);
                        Inputs fly = s.allowSprint ? Inputs.sprint(at + side * air) : Inputs.walk(at + side * air);
                        out.add(new Move(run, fly, 1, 30, true, 0, turn, neo, true));
                    }
        }
        return out;
    }

    /**
     * Running into a wall learned from a failed move ({@link Barriers}): there is no block there, only something that
     * puts you back, so a move that leans on it to slide along fails in the game. Along it is fine.
     */
    private boolean pushesWall(PlayerSim p) {
        return p.horizontalCollision && s.barriers != null && !s.barriers.isEmpty() && s.barriers.touches(p.x, p.y, p.z);
    }

    /** Follows one move tick by tick and adds up the {@link Hardness} of the jumps in it. */
    private final class Jumps {
        final boolean on = s.hardnessCost() > 0;
        /** A neo's jump is charged {@link Hardness#TURN_IN_AIR} instead of by its length, as the guide does. */
        boolean neo;
        double units;
        boolean air, jumped;
        double tx, tz;
        int ticks;

        /** {@code before}: whether the player stood (or swam, or climbed) before this tick; p is after it. */
        void after(boolean before, double bx, double bz, PlayerSim p) {
            if (!on) return;
            boolean now = p.onGround || p.inWater || p.onClimbable();
            if (before && !now) {
                air = true;
                jumped = p.vy > 0;
                tx = bx;
                tz = bz;
                ticks = 1;
            } else if (air && !now) {
                ticks++;
            } else if (air) {
                air = false;
                // only a landing on ground can be tight; water and ladders catch you
                if (jumped && !neo) units += Hardness.jump(Math.hypot(p.x - tx, p.z - tz), ticks);
                if (p.onGround && !p.inWater && !p.onClimbable() && (jumped || ticks > 2))
                    units += Hardness.landing(world, p, p.x - tx, p.z - tz);
            }
        }
    }

    private static boolean stands(PlayerSim p) {
        return p.onGround || p.inWater || p.onClimbable();
    }

    private Node apply(Node from, Move m) {
        PlayerSim p = from.p.copy();
        Jumps jumps = new Jumps();
        jumps.neo = m.target() != null;
        int startDamage = p.totalFallDamage;
        List<Inputs> steps = new ArrayList<>();
        boolean atGoal = false;
        int allowed = s.ignoreFallDamage ? Integer.MAX_VALUE
                : Math.min(s.maxFallDamagePerJump, health - s.minHealth - startDamage);
        // a move that leaves the player in the air keeps going until they land: mid-air nodes over a
        // deadly drop look cheap to the heuristic and would otherwise be expanded over and over
        int limit = m.maxTicks() + 40;
        if (m.edgeJump()) {
            // run (first) until one more tick would leave the ground, then jump on this one (rest from then on)
            for (int t = 0; ; t++) {
                if (t == EDGE_RUN) return null; // no edge ahead: the plain run covers that
                PlayerSim ahead = p.copy();
                ahead.tick(m.first());
                if (pushesWall(ahead)) return null;
                if (!ahead.onGround || ahead.triggered != p.triggered) break;
                jumps.after(stands(p), p.x, p.z, ahead);
                p = ahead;
                steps.add(m.first());
                if (goal.reached(p)) {
                    atGoal = true;
                    break;
                }
            }
            if (!atGoal) {
                boolean was = stands(p);
                double bx = p.x, bz = p.z;
                p.tick(m.rest().withJump(true));
                jumps.after(was, bx, bz, p);
                if (pushesWall(p)) return null;
                steps.add(m.rest().withJump(true));
            }
            limit = 60;
        }
        for (int t = 0; t < limit && !atGoal; t++) {
            if (m.edgeJump() && (p.onGround || p.inWater || p.onClimbable())) break;
            Inputs in = t == 0 && !m.edgeJump() ? m.first() : m.rest();
            if (m.target() != null && t >= m.turnAt())
                in = in.withYaw(GuideMap.yawTo(m.target()[0] - p.x, m.target()[1] - p.z));
            boolean was = stands(p);
            double bx = p.x, bz = p.z;
            p.tick(in);
            jumps.after(was, bx, bz, p);
            if (pushesWall(p)) return null;
            steps.add(in);
            if (p.triggered != from.p.triggered) {
                // a teleport the guide doesn't count as a way on (back to a map's lobby) is never taken
                if (p.lastSet.to() != null && !guide.usable.contains(p.lastSet)) return null;
                break; // maybe teleported out of the area: the plan ends here anyway
            }
            if (p.y < Math.max(world.minY, bounds[1] - 8) || p.x < bounds[0] - 1 || p.x > bounds[3] + 2
                    || p.z < bounds[2] - 1 || p.z > bounds[5] + 2) return null;
            if (s.avoidHazards && p.hazard) return null;
            if (!s.ignoreFallDamage && p.totalFallDamage - startDamage > Math.max(0, allowed)) return null;
            if (goal.reached(p)) {
                atGoal = true;
                break;
            }
            boolean supported = p.onGround || p.inWater || p.onClimbable();
            if (supported && t + 1 >= (m.untilLanded() ? m.minTicks() : m.maxTicks())) break;
        }
        if (cell(p) == cell(from.p)) return null;
        // a turn of the keys costs a little: of two routes about as fast, the one that runs straighter wins, and the
        // player doesn't swing from side to side where nothing calls for it
        double turn = Math.abs(GuideMap.wrapYaw(steps.get(0).yaw() - from.p.yaw));
        double g = from.g + steps.size() * (1 + m.tickPenalty()) + TURN_COST * turn / 180;
        double time = from.t + (g - from.g);
        if (jumps.on) {
            double units = jumps.units + (m.target() != null ? Hardness.TURN_IN_AIR : 0);
            g += units * s.hardnessCost();
        }
        double h = atGoal ? 0 : guide.h(p, goal);
        if (h == Double.POSITIVE_INFINITY) return null;
        return new Node(p, from, steps, g, time, h, atGoal);
    }

    private Plan build(PlayerSim start, Node end, boolean complete, String status, int expanded, long t0) {
        Deque<Node> chain = new ArrayDeque<>();
        for (Node n = end; n != null; n = n.parent) chain.addFirst(n);
        List<Inputs> inputs = new ArrayList<>();
        for (Node n : chain) inputs.addAll(n.steps);
        List<double[]> predicted = new ArrayList<>();
        PlayerSim p = start.copy();
        for (Inputs in : inputs) {
            p.tick(in);
            predicted.add(new double[]{p.x, p.y, p.z});
        }
        return new Plan(inputs, predicted, complete, status, expanded, now() - t0, null);
    }
}
