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
    /** A {@code script} is played as it is: a move worked out tick by tick beforehand ({@link #edgeHops}). */
    private record Move(Inputs first, Inputs rest, int minTicks, int maxTicks, boolean untilLanded, double tickPenalty,
                        int turnAt, double[] target, boolean edgeJump, List<Inputs> script) {
        Move(Inputs first, Inputs rest, int minTicks, int maxTicks, boolean untilLanded, double tickPenalty) {
            this(first, rest, minTicks, maxTicks, untilLanded, tickPenalty, 0, null, false);
        }

        Move(Inputs first, Inputs rest, int minTicks, int maxTicks, boolean untilLanded, double tickPenalty, int turnAt,
             double[] target) {
            this(first, rest, minTicks, maxTicks, untilLanded, tickPenalty, turnAt, target, false);
        }

        Move(Inputs first, Inputs rest, int minTicks, int maxTicks, boolean untilLanded, double tickPenalty, int turnAt,
             double[] target, boolean edgeJump) {
            this(first, rest, minTicks, maxTicks, untilLanded, tickPenalty, turnAt, target, edgeJump, null);
        }

        static Move script(List<Inputs> steps) {
            return new Move(steps.get(0), steps.get(0), steps.size(), steps.size(), true, 0, 0, null, false, steps);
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
        /** In the goal block, but no way to come to a stop there from here (see {@link #stopTail}). */
        boolean unstopped;
        /** The body hasn't yet left the hazard the plan started in (see apply). */
        final boolean escaping;
        /** Height of the last floor on the way here, and the node that landed after the last drop too high to jump back up (or null). */
        final double floorY;
        final Node drop;

        Node(PlayerSim p, Node parent, List<Inputs> steps, double g, double t, double h, boolean atGoal, boolean escaping) {
            this.p = p;
            this.parent = parent;
            this.steps = steps;
            this.g = g;
            this.t = t;
            this.h = h;
            this.atGoal = atGoal;
            this.escaping = escaping;
            boolean stands = stands(p);
            floorY = parent == null || stands ? p.y : parent.floorY;
            drop = parent != null && stands && p.y < parent.floorY - DROP ? this : parent == null ? null : parent.drop;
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
        // the bans as they are now: the game thread may add one (DeadEnds.retry) while this runs
        java.util.Set<DeadEnds.Step> dead = java.util.Set.copyOf(s.deadEnds);
        guide = s.guides != null
                ? s.guides.get(world, bounds, goal, s.maxSafeDrop(health), dead, JumpProfile.of(start), s.coarse, s.hardnessCost(), s.avoidHazards, s.memory, neos(), s.allowAirTurns)
                : new GuideMap(world, bounds, goal, s.maxSafeDrop(health), dead, JumpProfile.of(start), s.coarse, s.hardnessCost(), s.avoidHazards, s.memory, neos(), s.allowAirTurns);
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
        Node root = new Node(start.copy(), null, List.of(), 0, 0, h0, goal.reached(start), inHazard(start));
        if (root.atGoal) return build(start, root, true, "already there", 0, t0);
        open.add(root);
        best.put(cell(root.p), new double[]{0, 0});
        Node closest = root;
        // a way into the goal block that can't stop there: taken only if no way that can turns up a while later
        Node fallback = null;
        long fallbackUntil = Long.MAX_VALUE;
        int expanded = 0;
        floors = new int[bounds[4] - bounds[1] + 80];

        while (!open.isEmpty()) {
            if ((expanded & 15) == 0 && (now() > Math.min(deadline, fallbackUntil) || cancelled)) break;
            Node n = open.poll();
            double[] known = best.get(cell(n.p));
            if (known != null && known[0] < n.g && known[1] < n.t) continue;
            if (n.atGoal) return build(start, n, true, "found", expanded, t0);
            if (n.unstopped && fallback == null) {
                fallback = n;
                fallbackUntil = now() + s.timeBudgetMs / 4;
            }
            // a map's trigger ends the plan: the next one is made from where it puts you (in an area around there),
            // with the effects it gave
            if (n.p.triggered != start.triggered)
                return build(start, n, false, Math.hypot(n.p.x - n.parent.p.x, n.p.z - n.parent.p.z) + Math.abs(n.p.y - n.parent.p.y) > 8
                        ? "teleported" : "effects changed", expanded, t0);
            if (n != root && guide.atExit(n.p, goal)) return build(start, n, false, "partial (edge of the searched area)", expanded, t0);
            // where the guide's way ends near a goal nothing connects to: as near as it knows how to get. A search
            // that starts at such an end goes on, for a way the guide doesn't know
            if (n.h < root.h && guide.atNearEnd(n.p)) return build(start, n, false, "partial (near a goal nothing connects to)", expanded, t0);
            expanded++;
            floors[floorSlot(n.floorY)]++;
            if (n.h < closest.h && (n.p.onGround || n.p.inWater) && canStop(n)) closest = n;
            for (Move m : moves(n.p, n.steps.isEmpty() ? null : n.steps.get(n.steps.size() - 1))) {
                Node c = apply(n, m);
                if (c == null || !offer(c, open, best)) continue;
                // an edge hop lands off the edge: only a jump on the very next tick (a jump jam) is worth anything
                // there, and the guide rates the spot no better than the run-up, so its jumps are tried at once
                if (m.script() != null)
                    for (Move j : moves(c.p, null)) {
                        Node d = apply(c, j);
                        if (d != null) offer(d, open, best);
                    }
            }
        }
        if (fallback != null) return build(start, fallback, true, "found (can't stop in the goal block)", expanded, t0);
        boolean timedOut = now() > deadline;
        if (closest == root) {
            // where the guide only leads near a goal nothing connects to, and the player is already as near as
            // the search gets: the same as nothing connecting, so the area grows (DeadEnds)
            if (guide.endsShortOfGoal(start))
                return Plan.failed("no route: nothing connects to the goal, only near it", expanded, now() - t0);
            return Plan.failed(timedOut ? "no progress within the time limit" : "no route found", expanded,
                    now() - t0, guide.firstStep(start));
        }
        Plan held = heldBack(start, closest, expanded, t0);
        if (held != null) return held;
        return build(start, closest, false, timedOut ? "partial (time limit)" : "partial (closest reachable)", expanded, t0);
    }

    /** Nodes expanded per floor height (the floor they last stood on, a slot per block from below the bounds). */
    private int[] floors;

    private int floorSlot(double y) {
        return (int) Math.max(0, Math.min(floors.length - 1, Math.floor(y) - bounds[1] + 9));
    }

    /** A fall higher than this can't be jumped back up (a jump rises 1.25 blocks). */
    static final double DROP = 1.3;
    /** Nodes the search must have spent below the floor a drop starts from before {@link #heldBack} judges it. */
    static final int HOLD_NODES = 300;

    /**
     * No fall without a way out: a partial plan that ends below a drop the player can't climb back up, where the
     * search spent a good part of its time (a third) without getting any further, may end in a pit whose only way
     * out is a jump the search can't make (a mineshaft under a cave floor with a sprint jump over lava as its exit).
     * Then it stops before the drop instead, and names the guide's way out of the pit as the step it was stuck on, so
     * DeadEnds bans it and the next plan goes round. Null when the plan can end where it does.
     */
    private Plan heldBack(PlayerSim start, Node end, int expanded, long t0) {
        Node d = end.drop;
        if (d == null) return null;
        int below = 0;
        for (int k = 0; k < floorSlot(d.parent.floorY - DROP); k++) below += floors[k];
        if (below < HOLD_NODES || below * 3 < expanded) return null;
        DeadEnds.Step exit = guide.pitExit(d.parent.p, d.p);
        if (exit == null) return null;
        // the last spot before the drop where the player can stop; none but the start: no hold-back, or no progress
        for (Node n = d.parent; n != null && n.parent != null; n = n.parent)
            if (n.p.onGround && canStop(n))
                return build(start, n, false, "partial (held back from a pit: can't make " + exit + ")", expanded, t0, exit);
        return null;
    }

    /** Adds c to the open list unless a state in its merge cell already got there cheaper both ways. */
    private boolean offer(Node c, PriorityQueue<Node> open, Map<Long, double[]> best) {
        long key = cell(c.p);
        double[] prev = best.get(key);
        if (prev == null) best.put(key, new double[]{c.g, c.t});
        else if (prev[0] <= c.g && prev[1] <= c.t) return false;
        else {
            prev[0] = Math.min(prev[0], c.g);
            prev[1] = Math.min(prev[1], c.t);
        }
        open.add(c);
        return true;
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
        return new GuideMap(world, bounds, goal, s.maxSafeDrop(health), java.util.Set.copyOf(s.deadEnds), JumpProfile.of(start),
                s.coarse, s.hardnessCost(), s.avoidHazards, s.memory, neos(), s.allowAirTurns).route(start);
    }

    /** Neos turn in the air: off with the turns too. */
    private boolean neos() {
        return s.allowNeos && s.allowAirTurns;
    }

    private static final java.lang.management.ThreadMXBean THREADS = java.lang.management.ManagementFactory.getThreadMXBean();

    /** Milliseconds, on the clock the settings ask for. */
    private long now() {
        return s.cpuTimeBudget ? THREADS.getCurrentThreadCpuTime() / 1_000_000 : System.currentTimeMillis();
    }

    private double f(Node n) {
        return n.g + s.heuristicWeight * n.h;
    }

    /**
     * Merge key: position in 1/4 blocks, ground state, sprinting, and velocity in coarse buckets. Packed exactly, not
     * hashed (a hash put a state 1 block up and 31 on in -z in the same cell as another): the position counted from
     * just outside the bounds (apply keeps the player within 2 of them sideways, 8 below; above, a bounce gets 64 over)
     * in the high bits, 26 bits of velocity and flags in the low ones. Exact up to about 2000 blocks across.
     */
    long cell(PlayerSim p) {
        int ox = bounds[0] - 2, oy = bounds[1] - 9, oz = bounds[2] - 2;
        long nx = (bounds[3] + 4L - ox) * 4, ny = (bounds[4] + 66L - oy) * 4, nz = (bounds[5] + 4L - oz) * 4;
        long x = clamp(Mth.floor(p.x * 4) - ox * 4L, nx), y = clamp(Mth.floor(p.y * 4) - oy * 4L, ny);
        long z = clamp(Mth.floor(p.z * 4) - oz * 4L, nz);
        long v = clamp(Math.round(p.vx * 6) + 64, 128) << 19 | clamp(Math.round(p.vz * 6) + 64, 128) << 12
                | clamp(p.onGround ? 0 : Math.round(p.vy * 4) + 128, 256) << 4
                | (p.onGround ? 1 : 0) | (p.sprinting ? 2 : 0) | (long) p.pose.ordinal() << 2;
        return ((x * ny + y) * nz + z) << 26 | v;
    }

    /** v brought into 0 .. n - 1. */
    private static long clamp(long v, long n) {
        return Math.max(0, Math.min(n - 1, v));
    }

    /** Extra ticks a plan is charged for turning the keys right round (180 degrees) between two moves. */
    static final double TURN_COST = 2;

    /** The moves to try from p; {@code last}: the keys of the tick before, or null. */
    private List<Move> moves(PlayerSim p, Inputs last) {
        boolean grounded = p.onGround || p.inWater || p.onClimbable();
        // no turns in the air: off the ground the keys stay as they were (a run off an edge goes on as it ran)
        if (!s.allowAirTurns && !grounded && last != null) {
            Inputs same = last.withJump(false);
            return List.of(new Move(same, same, 3, 3, false, 0));
        }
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
        if (tp != null && tp.button() != null && (tp.to() == null || guide.usable.contains(tp)) && tp.picks(p.x, p.y, p.z, p.bb())) {
            int[] b = tp.button();
            Inputs press = Inputs.none(GuideMap.yawTo(b[0] + 0.5 - p.x, b[2] + 0.5 - p.z)).withUse(true);
            out.add(new Move(press, press, 1, 1, false, 0));
        }
        // a neo: jump off to one side of the wall and turn in towards the landing once past its end
        double[] neo = p.onGround && neos() ? guide.neoTarget(p) : null;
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
            out.addAll(edgeHops(p, neo));
        }
        return out;
    }

    /**
     * Around a wall three blocks long (a triple neo) a jump off the run-up falls short: it has to take off beyond the
     * run-up's side edge, at the speed of a hop. So: run 0 to 3 ticks, hop at a slant and land on the side edge, moving
     * on past it in the landing tick, from where the next move jumps at once (a jump jam). The further along it lands
     * the better, so it lands as near the wall as it can without touching it: of the run-ups that would carry it into
     * the wall, the shortest, braked by facing further out on its first ticks in the air. Slant and brake are each
     * found by bisection.
     */
    private List<Move> edgeHops(PlayerSim p, double[] neo) {
        List<Move> out = new ArrayList<>();
        if (!s.allowSprint) return out;
        double dx = neo[0] - p.x, dz = neo[1] - p.z;
        boolean alongZ = Math.abs(dz) >= Math.abs(dx);
        float ahead = alongZ ? (dz > 0 ? 0 : 180) : (dx > 0 ? -90 : 90);
        for (int side = -1; side <= 1; side += 2) {
            PlayerSim lead = p.copy();
            List<Inputs> run = new ArrayList<>();
            for (int k = 0; k < 4 && lead.onGround; k++) {
                if (edgeHop(p, lead, run, alongZ, ahead, side, 0) == null) {
                    // carried into the wall: brake as little as keeps it clear
                    float lo = 0, hi = MAX_BRAKE;
                    List<Inputs> best = edgeHop(p, lead, run, alongZ, ahead, side, hi);
                    for (int it = 0; it < 10 && best != null && !best.isEmpty(); it++) {
                        float b = (lo + hi) / 2;
                        List<Inputs> h = edgeHop(p, lead, run, alongZ, ahead, side, b);
                        if (h == null) lo = b;
                        else {
                            hi = b;
                            if (!h.isEmpty()) best = h;
                        }
                    }
                    if (best != null && !best.isEmpty()) out.add(Move.script(best));
                    break;
                }
                Inputs step = Inputs.sprint(ahead);
                lead.tick(step);
                run.add(step);
            }
        }
        return out;
    }

    /** An edge hop brakes by facing up to this many degrees further out on its first air ticks. */
    private static final float MAX_BRAKE = 150;

    /**
     * One edge hop from {@code lead} (after the run-up {@code run}), its slant found by bisection: the steps, empty if
     * no slant gets it past the side edge, or null if it runs into something (the wall in front).
     */
    private List<Inputs> edgeHop(PlayerSim p, PlayerSim lead, List<Inputs> run, boolean alongZ, float ahead, int side, float brake) {
        // a player whose centre is this far out no longer stands on the block (0.3 is half the player's width)
        double edge = alongZ ? (side > 0 ? p.bx() + 1.3 : p.bx() - 0.3) : (side > 0 ? p.bz() + 1.3 : p.bz() - 0.3);
        float turn = (float) GuideMap.wrapYaw(GuideMap.yawTo(alongZ ? side : 0, alongZ ? 0 : side) - ahead) / 90;
        float lo = 0, hi = 60;
        for (int it = 0; it < 12; it++) {
            float a = (lo + hi) / 2, yaw = ahead + turn * a;
            List<Inputs> steps = new ArrayList<>(run);
            steps.add(Inputs.sprint(yaw).withJump(true));
            PlayerSim q = lead.copy();
            q.tick(steps.get(steps.size() - 1));
            for (int t = 1; t < 20 && !q.onGround && q.y >= p.y - 0.01; t++) {
                Inputs in = Inputs.sprint(t <= 3 ? yaw + turn * brake : yaw);
                q.tick(in);
                steps.add(in);
                if (q.horizontalCollision) return null;
            }
            double across = alongZ ? q.x : q.z;
            boolean past = side > 0 ? across >= edge : across <= edge;
            if (q.onGround && past && Math.abs(q.y - p.y) < 1e-6) return steps;
            if (past || !q.onGround) hi = a;
            else lo = a;
        }
        return List.of();
    }

    /**
     * Running into a wall learned from a failed move ({@link Barriers}): there is no block there, only something that
     * puts you back, so a move that leans on it to slide along fails in the game. Along it is fine.
     */
    private boolean pushesWall(PlayerSim p) {
        return p.horizontalCollision && s.barriers != null && !s.barriers.isEmpty() && s.barriers.touches(p.x, p.y, p.z);
    }

    /** A jump that bumped the head on a ceiling this tick (a headhitter), when the settings don't allow those. */
    private boolean hitsHead(PlayerSim p) {
        return !s.allowHeadHitters && p.verticalCollision && !p.onGround && !p.inWater && !p.onClimbable();
    }

    /** Follows one move tick by tick and adds up the {@link Hardness} of the jumps in it. */
    final class Jumps {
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
                // only a landing on ground can be tight; water and ladders catch you. Hardness counts to the tick
                // it lands (12 flat, as the guide), ticks only those in the air before it
                if (jumped && !neo) units += Hardness.jump(Math.hypot(p.x - tx, p.z - tz), ticks + 1);
                if (p.onGround && !p.inWater && !p.onClimbable() && (jumped || ticks > 2))
                    units += Hardness.landing(world, p, p.x - tx, p.z - tz);
            }
        }
    }

    /**
     * The keys without sprint while the player is under water: the physics doesn't model swimming (what sprinting
     * there starts in the game), so a plan that sprints there would do something else. At the surface the key does
     * nothing in the physics (sprinting stops in water) and is left as it is.
     */
    private static Inputs dry(Inputs in, PlayerSim p) {
        return p.underWater && in.sprint()
                ? new Inputs(in.forward(), in.back(), in.left(), in.right(), in.jump(), in.sneak(), false, in.useItem(), in.yaw()) : in;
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
        // the physics' hazard flag stays on once set: while the body is still in the hazard the plan started in (a
        // berry bush, a wither rose) each tick starts with it off, so it says whether that tick is in one, and the
        // first tick out of it ends that. Otherwise every move from there would be refused
        boolean escaping = from.escaping;
        int allowed = s.ignoreFallDamage ? Integer.MAX_VALUE
                : Math.min(s.maxFallDamagePerJump, health - s.minHealth - startDamage);
        // a move that leaves the player in the air keeps going until they land: mid-air nodes over a
        // deadly drop look cheap to the heuristic and would otherwise be expanded over and over
        int limit = m.script() != null ? m.script().size() : m.maxTicks() + 40;
        if (m.edgeJump()) {
            // run (first) until one more tick would leave the ground, then jump on this one (rest from then on)
            for (int t = 0; ; t++) {
                if (t == EDGE_RUN) return null; // no edge ahead: the plain run covers that
                PlayerSim ahead = p.copy();
                if (escaping) ahead.hazard = false;
                Inputs run = dry(m.first(), p);
                ahead.tick(run);
                if (pushesWall(ahead)) return null;
                if (!ahead.onGround || ahead.triggered != p.triggered) break;
                jumps.after(stands(p), p.x, p.z, ahead);
                p = ahead;
                escaping &= p.hazard;
                steps.add(run);
                if (goal.reached(p)) {
                    atGoal = true;
                    break;
                }
            }
            if (!atGoal) {
                boolean was = stands(p);
                double bx = p.x, bz = p.z;
                if (escaping) p.hazard = false;
                Inputs jump = dry(m.rest().withJump(true), p);
                p.tick(jump);
                escaping &= p.hazard;
                jumps.after(was, bx, bz, p);
                if (pushesWall(p) || hitsHead(p)) return null;
                steps.add(jump);
            }
            limit = 60;
        }
        for (int t = 0; t < limit && !atGoal; t++) {
            if (m.edgeJump() && (p.onGround || p.inWater || p.onClimbable())) break;
            Inputs in = m.script() != null ? m.script().get(t) : t == 0 && !m.edgeJump() ? m.first() : m.rest();
            if (m.target() != null && t >= m.turnAt())
                in = in.withYaw(GuideMap.yawTo(m.target()[0] - p.x, m.target()[1] - p.z));
            in = dry(in, p);
            boolean was = stands(p);
            double bx = p.x, bz = p.z;
            if (escaping) p.hazard = false;
            p.tick(in);
            escaping &= p.hazard;
            jumps.after(was, bx, bz, p);
            if (pushesWall(p) || hitsHead(p)) return null;
            steps.add(in);
            if (p.triggered != from.p.triggered) {
                // a teleport the guide doesn't count as a way on (back to a map's lobby) is never taken
                if (p.lastSet.to() != null && !guide.usable.contains(p.lastSet)) return null;
                break; // maybe teleported out of the area: the plan ends here anyway
            }
            if (p.y < Math.max(world.minY, bounds[1] - 8) || p.x < bounds[0] - 1 || p.x > bounds[3] + 2
                    || p.z < bounds[2] - 1 || p.z > bounds[5] + 2) return null;
            if (s.avoidHazards && p.hazard && !escaping) return null;
            if (!s.ignoreFallDamage && p.totalFallDamage - startDamage > Math.max(0, allowed)) return null;
            if (goal.reached(p)) {
                atGoal = true;
                break;
            }
            boolean supported = p.onGround || p.inWater || p.onClimbable();
            if (supported && t + 1 >= (m.untilLanded() ? m.minTicks() : m.maxTicks())) break;
        }
        // at the goal: let go and sneak (or brake first) until the player stands still in the goal block, so the
        // speed of the way there doesn't carry them on past it, off the edge of the roof the goal is on
        boolean unstopped = false;
        if (atGoal && s.stopAtGoal) {
            List<Inputs> tail = stopTail(p);
            if (tail == null) {
                atGoal = false;
                unstopped = true;
            } else
                for (Inputs in : tail) {
                    p.tick(in);
                    steps.add(in);
                }
        }
        if (cell(p) == cell(from.p)) return null;
        // a turn of the keys costs a little: of two routes about as fast, the one that runs straighter wins, and the
        // player doesn't swing from side to side where nothing calls for it
        double turn = Math.abs(GuideMap.wrapYaw(steps.get(0).yaw() - from.p.yaw));
        double step = steps.size() * (1 + m.tickPenalty()) + TURN_COST * turn / 180;
        double time = from.t + step;
        if (jumps.on) {
            double units = jumps.units + (m.target() != null ? Hardness.TURN_IN_AIR : 0);
            step += units * s.hardnessCost();
        }
        // between blocks of a remembered section a step costs less, as in the guide map (see GuideMap.share)
        double g = from.g + step * guide.share(from.p, p);
        double h = atGoal ? 0 : guide.h(p, goal);
        if (h == Double.POSITIVE_INFINITY) return null;
        Node c = new Node(p, from, steps, g, time, h, atGoal, escaping);
        c.unstopped = unstopped;
        return c;
    }

    /** Ticks a stop at the goal may take. */
    static final int STOP_TICKS = 20;

    /**
     * The keys that bring a player who just got into the goal block to a stop inside it: sneaking with no other key
     * (sneaking keeps you from walking off an edge), or, when that slides out of the block, holding back against the
     * speed first. Empty when already still or in water; null when neither stops in the block.
     */
    private List<Inputs> stopTail(PlayerSim p) {
        if (p.inWater || still(p)) return List.of();
        float along = GuideMap.yawTo(p.vx, p.vz);
        for (int brake = 0; brake < 2; brake++) {
            PlayerSim q = p.copy();
            List<Inputs> tail = new ArrayList<>();
            for (int t = 0; t < STOP_TICKS && !still(q); t++) {
                // back against the speed while it still carries on in its first direction
                boolean back = brake == 1 && Math.hypot(q.vx, q.vz) > 0.01 && Math.abs(GuideMap.wrapYaw(GuideMap.yawTo(q.vx, q.vz) - along)) < 90;
                Inputs in = new Inputs(false, back, false, false, false, true, false, false, brake == 1 ? along : p.yaw);
                q.tick(in);
                tail.add(in);
            }
            if (still(q) && goal.reached(q) && q.totalFallDamage == p.totalFallDamage) return tail;
        }
        return null;
    }

    /** Standing still: no speed sideways, and on the ground or held on a ladder. */
    private static boolean still(PlayerSim p) {
        return Math.hypot(p.vx, p.vz) < 0.003 && (p.onGround || p.onClimbable() && Math.abs(p.vy) < 1e-3);
    }

    /** Whether the body at p is in a hazard already, or stands on one: a tick where it is, letting go of the keys. */
    private static boolean inHazard(PlayerSim p) {
        PlayerSim q = p.copy();
        q.hazard = false;
        q.vx = q.vz = 0;
        q.tick(Inputs.none(q.yaw));
        return q.hazard;
    }

    private Plan build(PlayerSim start, Node end, boolean complete, String status, int expanded, long t0) {
        return build(start, end, complete, status, expanded, t0, null);
    }

    private Plan build(PlayerSim start, Node end, boolean complete, String status, int expanded, long t0, DeadEnds.Step stuckOn) {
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
        return new Plan(inputs, predicted, complete, status, expanded, now() - t0, stuckOn);
    }
}
