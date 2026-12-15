package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Body;
import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.physics.Hotbar;
import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.Pearl;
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
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;
import java.util.function.IntConsumer;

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
    /**
     * A {@code script} is played as it is: a move worked out tick by tick beforehand ({@link #edgeHops}, {@link #boosts}).
     * With {@code jam} the moves from where it ends are tried at once (an edge hop's jump jam).
     */
    /** The {@code kind} says which of Planner.moves' moves it is (for {@link MoveLog} and the learned order). */
    private record Move(MoveLog.Kind kind, Inputs first, Inputs rest, int minTicks, int maxTicks, boolean untilLanded,
                        double tickPenalty, int turnAt, double[] target, boolean edgeJump, List<Inputs> script, boolean jam) {
        Move(MoveLog.Kind kind, Inputs first, Inputs rest, int minTicks, int maxTicks, boolean untilLanded, double tickPenalty) {
            this(kind, first, rest, minTicks, maxTicks, untilLanded, tickPenalty, 0, null, false);
        }

        Move(MoveLog.Kind kind, Inputs first, Inputs rest, int minTicks, int maxTicks, boolean untilLanded, double tickPenalty,
             int turnAt, double[] target) {
            this(kind, first, rest, minTicks, maxTicks, untilLanded, tickPenalty, turnAt, target, false);
        }

        Move(MoveLog.Kind kind, Inputs first, Inputs rest, int minTicks, int maxTicks, boolean untilLanded, double tickPenalty,
             int turnAt, double[] target, boolean edgeJump) {
            this(kind, first, rest, minTicks, maxTicks, untilLanded, tickPenalty, turnAt, target, edgeJump, null, false);
        }

        static Move script(MoveLog.Kind kind, List<Inputs> steps, boolean jam) {
            return new Move(kind, steps.get(0), steps.get(0), steps.size(), steps.size(), true, 0, 0, null, false, steps, jam);
        }
    }

    /** The moves to try from a state, with the directions they were made from (NaN or null where there is none). */
    private record Moves(List<Move> list, float down, float next, double[] neo, float goal) {}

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
        /** With PlanSettings.moveLog: the row of the move that made this node, marked when it is on the plan's path. */
        MoveLog.Row row;
        /** A bucket's water broke the fall that made this node: the plan ends here, picking it up (ItemAct.PICK_UP). */
        boolean pickUp;
        /** The move that made this node ended a jump with a landing (only followed with a jump toggle off, see JumpFilter). */
        boolean landed;
        /** The feet a tick before this node, {x, y, z} (only followed with a jump toggle off, see JumpFilter); or null. */
        double[] before;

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
        // the mobs as they are now, copied: the search (on several threads) reads them, and the settings may change
        double[] m = new double[settings.avoidMobs ? settings.mobs.size() * 3 : 0];
        for (int k = 0; k < m.length; k += 3) System.arraycopy(settings.mobs.get(k / 3), 0, m, k, 3);
        mobs = m;
        avoid = Avoid.present(world, bounds, Avoid.mask(settings));
    }

    /** The avoid toggles that are on and whose blocks are in the bounds ({@link Avoid#present}), as Avoid.mask bits. */
    private final int avoid;

    /** With PlanSettings.avoidMobs, the mobs' feet, three doubles each; else empty. */
    private final double[] mobs;
    /** How near a mob a move may come without its cost (blocks), and that cost (ticks) with PlanSettings.avoidMobs. */
    static final double MOB_RANGE = 3, MOB_COST = 20;

    /** Whether p is within MOB_RANGE of a mob (see mobs); never without PlanSettings.avoidMobs. */
    private boolean nearMob(PlayerSim p) {
        for (int k = 0; k < mobs.length; k += 3) {
            double dx = p.x - mobs[k], dy = p.y - mobs[k + 1], dz = p.z - mobs[k + 2];
            if (dx * dx + dy * dy + dz * dz < MOB_RANGE * MOB_RANGE) return true;
        }
        return false;
    }

    private volatile boolean cancelled;

    /** Ends a running search soon, as if its time were up; for a plan that is no longer wanted. */
    public void cancel() {
        cancelled = true;
    }

    public Plan plan(PlayerSim start) {
        long w0 = System.nanoTime();
        if (start.throwSpread != null) {
            // plans aim without a spread: what the throw really does is the game's (or a course replay's) business
            start = start.copy();
            start.throwSpread = null;
        }
        guideNanos = 0;
        Plan p = search(start);
        long all = (System.nanoTime() - w0) / 1_000_000, guideMs = guideNanos / 1_000_000;
        boolean fresh = guide != null && guide.uses <= 1;
        return p.withTimes(new PlanTimes(0, 0, fresh ? guide.standMs : 0, fresh ? guide.guideMs : 0,
                Math.max(0, all - guideMs), p.nodesExpanded()));
    }

    /** How far the running search has got; null before it starts. Written by the search, read by any thread. */
    private volatile Progress progress;

    public Progress progress() {
        return progress;
    }

    /** Wall-clock nanoseconds the last plan spent getting its guide map (built or from the cache). */
    private long guideNanos;

    /** With PlanSettings.moveLog: the rows of the moves this search simulated, handed to the log when it ends. */
    private List<MoveLog.Row> logged;

    private Plan search(PlayerSim start) {
        logged = s.moveLog != null ? new ArrayList<>() : null;
        try {
            return searchFrom(start);
        } finally {
            if (logged != null) s.moveLog.add(logged);
            logged = null;
        }
    }

    private Plan searchFrom(PlayerSim start) {
        long t0 = now();
        if (s.eat) {
            Plan eat = toEat(start, t0);
            if (eat != null) return eat;
        }
        // the bans as they are now: the game thread may add one (DeadEnds.retry) while this runs
        java.util.Set<DeadEnds.Step> dead = java.util.Set.copyOf(s.deadEnds);
        GuideParams gp = guideParams(start, dead);
        long g0 = System.nanoTime();
        guide = s.guides != null ? s.guides.get(world, bounds, gp) : new GuideMap(world, bounds, gp);
        guideNanos = System.nanoTime() - g0;
        double h0 = guide.h(start);
        if (s.drink) {
            Plan drink = toDrink(start, guide, h0, dead, t0);
            if (drink != null) return drink;
        }
        if (h0 == Double.POSITIVE_INFINITY) {
            Plan pearl = s.pearls ? toPearl(start, t0) : null;
            if (pearl != null) return pearl;
            Plan lever = s.useLevers ? toLever(start, t0) : null;
            return lever != null ? lever : Plan.failed(Plan.Status.NO_ROUTE, 0, now() - t0);
        }
        long deadline = t0 + s.timeBudgetMs;

        PriorityQueue<Node> open = new PriorityQueue<>((a, b) -> Double.compare(f(a), f(b)));
        // per merge cell the lowest cost and the lowest cost without hard jumps of the states that got there: a state
        // stays if it beats either. By cost alone, an easy state there that leads nowhere would crowd out the hard one
        // a course needs (a run of neos)
        Map<Long, double[]> best = new HashMap<>();
        Node root = new Node(start.copy(), null, List.of(), 0, 0, h0, goal.reached(start), inHazard(start));
        if (root.atGoal) return build(start, root, true, Plan.Status.ALREADY_THERE, 0, t0);
        open.add(root);
        best.put(cell(root.p), new double[]{0, 0});
        Node closest = root;
        // a way into the goal block that can't stop there: taken only if no way that can turns up a while later
        Node fallback = null;
        long fallbackUntil = Long.MAX_VALUE;
        int expanded = 0;
        floors = new int[bounds[4] - bounds[1] + 80];

        while (!open.isEmpty()) {
            if ((expanded & 15) == 0) {
                long used = now() - t0;
                progress = new Progress(used, s.timeBudgetMs, closest.h, h0);
                if (used + t0 > Math.min(deadline, fallbackUntil) || cancelled) break;
            }
            Node n = open.poll();
            double[] known = best.get(cell(n.p));
            if (known != null && known[0] < n.g && known[1] < n.t) continue;
            if (n.pickUp) return build(start, n, false, Plan.Status.ITEM, expanded, t0).withItem(ItemAct.pickUp(n.p));
            if (n.atGoal) return build(start, n, true, Plan.Status.FOUND, expanded, t0);
            if (n.unstopped && fallback == null) {
                fallback = n;
                fallbackUntil = now() + s.timeBudgetMs / 4;
            }
            // a map's trigger ends the plan: the next one is made from where it puts you (in an area around there),
            // with the effects it gave
            if (n.p.triggered != start.triggered)
                return build(start, n, false, Math.hypot(n.p.x - n.parent.p.x, n.p.z - n.parent.p.z) + Math.abs(n.p.y - n.parent.p.y) > 8
                        ? Plan.Status.TELEPORTED : Plan.Status.EFFECTS_CHANGED, expanded, t0);
            if (n != root && guide.atExit(n.p)) return build(start, n, false, Plan.Status.PARTIAL_EDGE, expanded, t0);
            // where the guide's way ends near a goal nothing connects to: as near as it knows how to get. A search
            // that starts at such an end goes on, for a way the guide doesn't know
            if (n.h < root.h && guide.atNearEnd(n.p)) return build(start, n, false, Plan.Status.PARTIAL_NEAR_GOAL, expanded, t0);
            expanded++;
            floors[floorSlot(n.floorY)]++;
            if (n.h < closest.h && (n.p.onGround || n.p.inWater) && canStop(n)) closest = n;
            Moves ms = moves(n.p, n.steps.isEmpty() ? null : n.steps.get(n.steps.size() - 1));
            expand(n, ms.list(), logged != null ? features(n, ms) : null, open, best);
        }
        if (fallback != null) return build(start, fallback, true, Plan.Status.FOUND_NO_STOP, expanded, t0);
        boolean timedOut = now() > deadline;
        if (closest == root) {
            // where the guide only leads near a goal nothing connects to, and the player is already as near as
            // the search gets: the same as nothing connecting, so the area grows (DeadEnds)
            if (guide.endsShortOfGoal(start))
                return Plan.failed(Plan.Status.NO_ROUTE_ONLY_NEAR, expanded, now() - t0);
            return Plan.failed(timedOut ? Plan.Status.NO_PROGRESS : Plan.Status.NO_ROUTE_FOUND, null, expanded,
                    now() - t0, guide.firstStep(start));
        }
        Plan held = heldBack(start, closest, expanded, t0);
        if (held != null) return held;
        return build(start, closest, false, timedOut ? Plan.Status.PARTIAL_TIME : Plan.Status.PARTIAL_CLOSEST, expanded, t0);
    }

    /**
     * Nothing connects to the goal: where a closed iron door stands between (the guide reaches the cells round it from
     * the goal's side), a plan to within reach of its lever (Levers.links), by a planner of its own without levers,
     * returned as Plan.Status.LEVER; the driver flips the lever and plans again. The first {@link Levers#TRIES} such
     * doors are tried, nearest lever first; null when no plan reaches one of their levers.
     */
    private Plan toLever(PlayerSim start, long t0) {
        // the bans as they are now, as for the dead ends
        java.util.Set<DeadEnds.Lever> banned = java.util.Set.copyOf(s.deadLevers);
        int tries = 0;
        for (DeadEnds.Lever l : Levers.links(world, bounds, banned, start.x, start.y, start.z)) {
            if (guide.distNear(l.dx(), l.dy(), l.dz()) == Float.POSITIVE_INFINITY) continue;
            if (tries++ == Levers.TRIES) break;
            PlanSettings ls = s.copy();
            ls.useLevers = false;
            ls.stopAtGoal = true;
            ls.coarse = null; // the lever is in the box: the rough map leads to the goal, not to it
            ls.memory = null;
            ls.timeBudgetMs = Math.max(1, s.timeBudgetMs - (now() - t0));
            Plan p = new Planner(world, bounds, new Goal.Near(l.lx(), l.ly(), l.lz(), Doors.REACH), ls, health).search(start);
            if (p.complete())
                return p.with(p.inputs(), p.predicted(), false, Plan.Status.LEVER, null).withLever(l);
        }
        return null;
    }

    /** How far an ender pearl may be aimed (blocks), and at how many cells at most. */
    static final int PEARL_RANGE = 64, PEARL_TARGETS = 40;
    /** The least health (half-hearts) a pearl's throw needs: its 5 and 2 to spare. */
    static final int PEARL_HEALTH = Pearl.DAMAGE + 2;

    /**
     * Nothing connects to the goal from here: an ender pearl thrown to a ground cell the guide has a way on from
     * (GuideMap.reached: within {@link #PEARL_RANGE} blocks, the nearest the goal first, at most {@link #PEARL_TARGETS}).
     * Per cell the yaw at its middle and the pitches of a low and a high arc onto it ({@link #pearlPitches}); a throw is
     * kept when the flight with no spread and with each corner of the spread (Pearl.spreadCorners) teleports you
     * somewhere that, once you have fallen, stands on a cell with a way on, out of hazards, with the fall's damage
     * and the pearl's 5 under health less 2. Returns braking to a stop, a tick of aim, then Plan.Status.ITEM with
     * ItemAct.Kind.PEARL; null without a pearl, health or a throw that works.
     */
    private Plan toPearl(PlayerSim start, long t0) {
        int slot = start.hotbar.slotOf(Hotbar.Kind.ENDER_PEARL);
        if (slot < 0 || start.pearlCooldown > 0 || health <= PEARL_HEALTH) return null;
        Object[] b = brake(start);
        if (b == null) return null;
        PlayerSim still = (PlayerSim) b[2];
        double[][] corners = Pearl.spreadCorners(still.rules);
        for (double[] c : guide.reached(still.x, still.y, still.z, PEARL_RANGE, PEARL_TARGETS)) {
            if (now() - t0 > s.timeBudgetMs || cancelled) break;
            double tx = c[0] + 0.5, tz = c[2] + 0.5;
            float yaw = GuideMap.yawTo(tx - still.x, tz - still.z);
            for (float pitch : pearlPitches(still, yaw, Math.hypot(tx - still.x, tz - still.z), c[3])) {
                PlayerSim aimed = still.copy();
                Inputs aim = Inputs.aim(slot, yaw, pitch);
                aimed.tick(aim);
                double[] f = Pearl.flight(world, aimed.rules, aimed, yaw, pitch, null, Pearl.MAX_TICKS, null);
                if (f == null) continue;
                ItemAct act = new ItemAct(ItemAct.Kind.PEARL, slot, yaw, pitch, (int) f[3], null);
                if (!safePearl(start, aimed, act, null)) continue;
                boolean all = true;
                for (double[] sp : corners) all = all && safePearl(start, aimed, act, sp);
                if (!all) continue;
                List<Inputs> inputs = new ArrayList<>((List<Inputs>) b[0]);
                List<double[]> predicted = new ArrayList<>((List<double[]>) b[1]);
                inputs.add(aim);
                predicted.add(new double[]{aimed.x, aimed.y, aimed.z});
                return new Plan(inputs, predicted, false, Plan.Status.ITEM, null, 0, now() - t0, null).withItem(act);
            }
        }
        return null;
    }

    /**
     * The pitches that throw a pearl from p along yaw to {@code want} blocks away (where it teleports you, measured
     * level, or where it comes down through height {@code top} when it hits nothing): a scan every 5 degrees, then
     * bisection where the distance crosses {@code want}; the low arc first.
     */
    private List<Float> pearlPitches(PlayerSim p, float yaw, double want, double top) {
        int n = 35;
        float[] pitch = new float[n];
        double[] miss = new double[n];
        for (int k = 0; k < n; k++) {
            pitch[k] = -85 + 5 * k;
            miss[k] = pearlMiss(p, yaw, pitch[k], want, top);
        }
        List<Float> out = new ArrayList<>();
        for (int k = n - 2; k >= 0; k--) {
            if (Double.isNaN(miss[k]) || Double.isNaN(miss[k + 1]) || Math.signum(miss[k]) == Math.signum(miss[k + 1])) continue;
            float lo = pitch[k], hi = pitch[k + 1];
            double mlo = miss[k];
            for (int i = 0; i < 14; i++) {
                float mid = (lo + hi) / 2;
                double m = pearlMiss(p, yaw, mid, want, top);
                if (Double.isNaN(m)) break;
                if (Math.signum(m) == Math.signum(mlo)) {
                    lo = mid;
                    mlo = m;
                } else hi = mid;
            }
            out.add((lo + hi) / 2);
        }
        return out;
    }

    /**
     * How much further than {@code want} a pearl from p at (yaw, pitch) teleports you, measured level; when it hits
     * nothing, how much further it comes down through height {@code top}; NaN when it doesn't.
     */
    private double pearlMiss(PlayerSim p, float yaw, float pitch, double want, double top) {
        List<double[]> track = new ArrayList<>();
        double[] f = Pearl.flight(world, p.rules, p, yaw, pitch, null, Pearl.MAX_TICKS, track);
        if (f != null) return Math.hypot(f[0] - p.x, f[2] - p.z) - want;
        for (int t = 1; t < track.size(); t++)
            if (track.get(t)[1] < top && track.get(t - 1)[1] >= top) return Math.hypot(track.get(t)[0] - p.x, track.get(t)[2] - p.z) - want;
        return Double.NaN;
    }

    /**
     * Whether pearl act {@code a} from {@code aimed} with {@code spread} lands you well: teleported where the standing
     * box fits, then (no keys, at most 60 ticks) on the ground or in water, inside the area and out of hazards, on a
     * cell the guide has a way on from, and all the damage since {@code start} under health less 2.
     */
    private boolean safePearl(PlayerSim start, PlayerSim aimed, ItemAct a, double[] spread) {
        PlayerSim q = aimed.copy();
        int damage = q.totalFallDamage;
        ItemAct.play(q, a, spread);
        if (q.failedUses != aimed.failedUses || q.totalFallDamage < damage + Pearl.DAMAGE || !q.canStand()) return false;
        for (int t = 0; t < 60 && !(t > 0 && (q.onGround || q.inWater)); t++) {
            q.tick(Inputs.none(q.yaw));
            if (q.y < bounds[1] - 8) return false;
        }
        if (!q.onGround && !q.inWater) return false;
        if (inHazard(q) || q.totalFallDamage - start.totalFallDamage >= health - 2) return false;
        return guide.h(q) < Double.POSITIVE_INFINITY;
    }

    /** Ticks of no keys a plan that eats or drinks may brake for before it does. */
    static final int ACT_BRAKE = 10;

    /**
     * The keys of a plan that ends with an item act: no keys until the player stands still, at most
     * {@link #ACT_BRAKE} ticks, on safe ground (on the ground, in no hazard, and no hostile mob in {@link #MOB_RANGE}
     * when mobs are kept away from), from start on the ground and not at the goal. Null when any of that doesn't
     * hold; else {inputs, predicted, the state where they end}.
     */
    private Object[] brake(PlayerSim start) {
        if (!start.onGround || goal.reached(start) || inHazard(start) || nearMob(start)) return null;
        PlayerSim p = start.copy();
        List<Inputs> inputs = new ArrayList<>();
        List<double[]> predicted = new ArrayList<>();
        for (int k = 0; k < ACT_BRAKE && !still(p); k++) {
            Inputs in = Inputs.none(start.yaw);
            p.tick(in);
            inputs.add(in);
            predicted.add(new double[]{p.x, p.y, p.z});
        }
        if (!still(p) || p.totalFallDamage != start.totalFallDamage || inHazard(p) || nearMob(p)) return null;
        return new Object[]{inputs, predicted, p};
    }

    /** The braking plan {@code b} (from {@link #brake}) ending with act a: Plan.Status.ITEM. */
    @SuppressWarnings("unchecked")
    private Plan actPlan(Object[] b, ItemAct a, long t0) {
        return new Plan((List<Inputs>) b[0], (List<double[]>) b[1], false, Plan.Status.ITEM, null, 0, now() - t0, null).withItem(a);
    }

    /**
     * At 6 food or less with food in the hotbar (PlanSettings.eat), on safe ground: a plan that only brakes to a stop
     * and ends by eating (Plan.Status.ITEM, ItemAct.Kind.EAT); the next plan starts from what the food gave. Null when
     * any of that doesn't hold, or the braking doesn't stop on safe ground: the plan goes on as it would without food,
     * and eats at the next one that starts on safe ground.
     */
    private Plan toEat(PlayerSim start, long t0) {
        if (start.food > PlayerSim.SPRINT_FOOD) return null;
        int slot = start.hotbar.slotOf(Hotbar.Kind.FOOD);
        if (slot < 0) return null;
        Object[] b = brake(start);
        if (b == null) return null;
        return actPlan(b, new ItemAct(ItemAct.Kind.EAT, slot, start.yaw, Float.NaN, start.hotbar.get(slot).useTicks(), null), t0);
    }

    /** How much faster than without it a drink must make the route, counting the drink's own ticks: a fifth. */
    static final double DRINK_GAIN = 0.8;

    /**
     * A jump boost or speed potion in the hotbar that makes the route at least a fifth faster (PlanSettings.drink):
     * a plan that brakes to a stop on safe ground and ends by drinking it (Plan.Status.ITEM, ItemAct.Kind.DRINK). Per
     * potion stronger than what the player has, the state after the drink (ItemAct.apply: the effect comes at its
     * end, with its full ticks) gets a guide of its own (kept in the guides' side cache). The drink is worth checking
     * when the braking, the drink and that guide's estimate {@code hB} together are under {@link #DRINK_GAIN} of the
     * estimate {@code hA} without it, or when nothing connects without it ({@code hA} infinite) and something does
     * with it. The guide assumes the effect lasts; a plan from the state after the drink, whose physics counts it
     * down, decides: the drink is taken when that plan is found, or, with {@code hA} infinite, when it ends where the
     * guide without the drink reaches the goal (past the part only the effect makes); when {@code hA} is finite the
     * found plan with the drink before it must itself be under a fifth faster than {@code hA}. Null when no potion
     * passes. On flat ground speed rarely passes: it speeds up running, not the air of a sprint jump.
     */
    private Plan toDrink(PlayerSim start, GuideMap a, double hA, java.util.Set<DeadEnds.Step> dead, long t0) {
        Object[] b = null;
        for (int slot = 0; slot < Hotbar.SLOTS; slot++) {
            Hotbar.Stack st = start.hotbar.get(slot);
            if (st == null || st.kind() != Hotbar.Kind.POTION || st.effect() == null) continue;
            String n = st.effect().name();
            boolean jump = n.equals("jump_boost");
            if (!jump && !n.equals("speed")) continue; // not one that helps
            if (st.effect().level() <= Math.max(0, jump ? start.jumpBoost : start.speedEffect)) continue; // no stronger than what's on
            if (b == null && (b = brake(start)) == null) return null;
            PlayerSim braked = (PlayerSim) b[2];
            ItemAct act = new ItemAct(ItemAct.Kind.DRINK, slot, start.yaw, Float.NaN, st.useTicks(), null);
            PlayerSim after = ItemAct.apply(braked, act, null);
            if (after.failedUses != braked.failedUses) continue;
            GuideParams gp = guideParams(after, dead);
            GuideMap gb = s.guides != null ? s.guides.side().get(world, bounds, gp) : new GuideMap(world, bounds, gp);
            double hB = gb.h(after);
            if (hB == Double.POSITIVE_INFINITY) continue;
            int cost = ((List<?>) b[0]).size() + act.ticks();
            if (hA != Double.POSITIVE_INFINITY && cost + hB >= DRINK_GAIN * hA) continue;
            PlanSettings ds = s.copy();
            ds.drink = false;
            ds.guides = s.guides != null ? s.guides.side() : null;
            ds.timeBudgetMs = Math.max(1, (s.timeBudgetMs - (now() - t0)) / 2);
            Plan p = new Planner(world, bounds, goal, ds, health).search(after);
            // found, and with the drink still a fifth faster than the estimate without it (which is never slower
            // than a real plan: the guide is hopeful)
            boolean taken = p.complete() && (hA == Double.POSITIVE_INFINITY || cost + p.ticks() < DRINK_GAIN * hA);
            if (!taken && hA == Double.POSITIVE_INFINITY && !p.isEmpty()) {
                PlayerSim end = after.copy();
                for (Inputs in : p.inputs()) end.tick(in);
                taken = a.h(end) != Double.POSITIVE_INFINITY;
            }
            if (taken) return actPlan(b, act, t0);
        }
        return null;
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
                return build(start, n, false, Plan.Status.PARTIAL_HELD_BACK, String.valueOf(exit), expanded, t0, exit);
        return null;
    }

    /**
     * Simulates the moves ms from n and offers their children, in move order; with the move log on they go in it too,
     * with their features (a row per move).
     */
    private void expand(Node n, List<Move> ms, double[][] features, PriorityQueue<Node> open, Map<Long, double[]> best) {
        Node[] kids = applyAll(n, ms);
        for (int i = 0; i < kids.length; i++) {
            Node c = kids[i];
            if (logged != null) log(n, ms.get(i), features[i], c);
            if (c == null || !offer(c, open, best)) continue;
            // an edge hop lands off the edge: only a jump on the very next tick (a jump jam) is worth anything
            // there, and the guide rates the spot no better than the run-up, so its jumps are tried at once
            if (ms.get(i).jam()) {
                Moves jam = moves(c.p, null);
                Node[] ds = applyAll(c, jam.list());
                double[][] fs = logged != null ? features(c, jam) : null;
                for (int j = 0; j < ds.length; j++) {
                    if (fs != null) log(c, jam.list().get(j), fs[j], ds[j]);
                    if (ds[j] != null) offer(ds[j], open, best);
                }
            }
        }
    }

    /** A row in the move log for move m from n, made child c (null: it failed). */
    private void log(Node n, Move m, double[] features, Node c) {
        MoveLog.Row r = MoveLog.row(m.kind(), features, c == null ? Double.NaN : c.h - n.h, c == null ? 0 : c.steps.size(),
                c == null, c == null ? List.of() : c.steps);
        logged.add(r);
        if (c != null) c.row = r;
    }

    /**
     * Each move's features ({@link MoveLog#FEATURES}) from n, known before it is simulated: the state, the move's yaw
     * against the directions ms was made from, the guide's next step, the move's keys.
     */
    private double[][] features(Node n, Moves ms) {
        PlayerSim p = n.p;
        double[] base = new double[MoveLog.FEATURES.size()];
        boolean climb = p.onClimbable() || p.climbsPowderSnow();
        base[0] = p.onGround ? 1 : 0;
        base[1] = p.inWater ? 1 : 0;
        base[2] = climb ? 1 : 0;
        base[3] = p.onGround || p.inWater || climb ? 0 : 1;
        double speed = Math.hypot(p.vx, p.vz);
        base[4] = speed;
        base[5] = p.vy;
        base[6] = n.h / 100;
        base[7] = p.sprinting ? 1 : 0;
        base[8] = p.pose == PlayerSim.Pose.SWIMMING && !p.inWater ? 1 : 0;
        base[9] = p.horizontalCollision ? 1 : 0;
        base[10] = Float.isNaN(ms.down()) ? 1 : 0;
        base[12] = Float.isNaN(ms.next()) ? 1 : 0;
        float[] step = guide.nextStep(p);
        if (step != null) {
            base[15] = Math.min(8, step[0]);
            base[16] = Math.max(-8, Math.min(8, step[1]));
            base[17] = step[2];
        }
        base[18] = ms.neo() != null ? 1 : 0;
        float moving = speed < 0.01 ? Float.NaN : GuideMap.yawTo(p.vx, p.vz);
        float last = n.steps.isEmpty() ? Float.NaN : n.steps.get(n.steps.size() - 1).yaw();
        base[25] = n.steps.isEmpty() ? 1 : 0;
        base[26] = !n.steps.isEmpty() && n.steps.get(n.steps.size() - 1).jump() ? 1 : 0;
        float neo = ms.neo() == null ? Float.NaN : GuideMap.yawTo(ms.neo()[0] - p.x, ms.neo()[1] - p.z);
        double[][] out = new double[ms.list().size()][];
        for (int i = 0; i < out.length; i++) {
            Move m = ms.list().get(i);
            double[] f = base.clone();
            float yaw = m.first().yaw();
            f[11] = off(yaw, ms.down());
            f[13] = off(yaw, ms.next());
            f[14] = off(yaw, moving);
            f[19] = off(yaw, neo);
            f[20] = m.first().jump() ? 1 : 0;
            f[21] = m.first().sneak() ? 1 : 0;
            f[22] = m.edgeJump() ? 1 : 0;
            f[23] = m.maxTicks() / 30.0;
            f[24] = m.target() != null ? m.turnAt() / 12.0 : 0;
            f[27] = off(yaw, last);
            f[28] = off(yaw, ms.goal());
            f[29] = Float.isNaN(ms.down()) || f[11] > 1e-3 ? 0 : 1;
            f[30] = Float.isNaN(ms.next()) || f[13] > 1e-3 ? 0 : 1;
            f[31] = Float.isNaN(ms.next()) || f[13] > 10.5 / 180 ? 0 : 1;
            f[32] = Float.isNaN(ms.goal()) || f[28] > 1e-3 ? 0 : 1;
            f[33] = f[11] * f[11];
            f[34] = f[13] * f[13];
            out[i] = f;
        }
        return out;
    }

    /** How far yaw is from the direction d, a half turn being 1; 0 where there is no such direction. */
    private static double off(float yaw, float d) {
        return Float.isNaN(d) ? 0 : Math.abs(GuideMap.wrapYaw(yaw - d)) / 180;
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
        if (q.y < n.p.y - Body.STEP && !q.inWater) return false;
        return guide.h(q) <= n.h + 2;
    }

    /** For debugging: the route the guide map has in mind from this start, one stand cell per entry. */
    public List<double[]> guideRoute(PlayerSim start) {
        return new GuideMap(world, bounds, guideParams(start, java.util.Set.copyOf(s.deadEnds))).route(start);
    }

    /** What the guide map is made for: this goal, these settings, the start's effects, food, enchantments and boots. */
    private GuideParams guideParams(PlayerSim start, java.util.Set<DeadEnds.Step> dead) {
        // the block that stands in for the goal, seen from the start; worked out here, before the search, so whatever
        // Goal.contains reads (the surface) is there before the workers call it
        Goal.Block aim = goal.nearest(world, start.bx(), start.by(), start.bz());
        return new GuideParams(goal, aim, s.maxSafeDrop(health, start.fallReduction()), dead, JumpProfile.of(start, !s.allowSprint), s.coarse, s.hardnessCost(),
                s.avoidHazards, s.memory, neos(), s.allowAirTurns, fireProof(start), start.leatherBoots, Launches.of(start, s),
                bucketDrop(start, s), avoid);
    }

    /** Whether a water bucket may break a fall: PlanSettings.bucket, and one in the hotbar. */
    static boolean bucketDrop(PlayerSim start, PlanSettings s) {
        return s.bucket && start.hotbar.slotOf(Hotbar.Kind.WATER_BUCKET) >= 0;
    }

    /**
     * Fire Resistance that outlasts the fire lava leaves (300 ticks), or lasts for good: the guide map may swim
     * through lava then. Whether it lasts the swim itself, apply checks tick by tick.
     */
    static boolean fireProof(PlayerSim p) {
        return p.fireResistance && (p.fireResistanceTicks < 0 || p.fireResistanceTicks > 300);
    }

    /**
     * Whether p is on fire beyond its Fire Resistance: the fire outlasts the effect (lava sets 300 ticks of it, fire
     * 160), so it burns once the effect ends.
     */
    static boolean burns(PlayerSim p) {
        return p.fireTicks > 0 && !(p.fireResistance && (p.fireResistanceTicks < 0 || p.fireResistanceTicks > p.fireTicks));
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
    private Moves moves(PlayerSim p, Inputs last) {
        // in leather boots, powder snow climbs like a ladder
        boolean climb = p.onClimbable() || p.climbsPowderSnow();
        boolean grounded = p.onGround || p.inWater || climb;
        // no turns in the air: off the ground the keys stay as they were (a run off an edge goes on as it ran)
        if (!s.allowAirTurns && !grounded && last != null) {
            Inputs same = last.withJump(false);
            return new Moves(List.of(new Move(MoveLog.Kind.AIR, same, same, 3, 3, false, 0)), Float.NaN, Float.NaN, null, Float.NaN);
        }
        // steer around the guide's downhill direction; all 8 compass directions only when there's none
        List<Float> yaws = new ArrayList<>();
        float down = guide.downhillYaw(p);
        if (Float.isNaN(down)) {
            for (int i = 0; i < 8; i++) yaws.add(i * 45F);
        } else {
            for (float d : new float[]{0, -30, 30, -70, 70, 180}) yaws.add(down + d);
        }
        float toGoal = Float.NaN;
        if (goal instanceof Goal.Block g) toGoal = GuideMap.yawTo(g.x() + 0.5 - p.x, g.z() + 0.5 - p.z);
        else {
            // toward the nearest of another kind, when that is a way off sideways (a height's is straight up)
            Goal.Block g = goal.nearest(world, p.bx(), p.by(), p.bz());
            if (Math.abs(g.x() - p.bx()) >= 2 || Math.abs(g.z() - p.bz()) >= 2) toGoal = GuideMap.yawTo(g.x() + 0.5 - p.x, g.z() + 0.5 - p.z);
        }
        if (!Float.isNaN(toGoal)) yaws.add(toGoal);
        float next = guide.nextYaw(p);
        if (!Float.isNaN(next)) for (float d : new float[]{0, -10, 10}) yaws.add(next + d);

        boolean wet = p.inWater || climb || p.horizontalCollision;
        // crawling (the swimming pose out of water) goes at a fifth of a run: a longer hold, so a move gets somewhere
        boolean crawl = p.pose == PlayerSim.Pose.SWIMMING && !p.inWater;
        List<Move> out = new ArrayList<>();
        for (float yaw : yaws) {
            if (crawl) out.add(new Move(MoveLog.Kind.CRAWL, Inputs.walk(yaw), Inputs.walk(yaw), 8, 8, false, 0));
            Inputs run = s.allowSprint ? Inputs.sprint(yaw) : Inputs.walk(yaw);
            if (grounded) {
                out.add(new Move(MoveLog.Kind.RUN, run, run, 4, 4, false, 0));
                out.add(new Move(MoveLog.Kind.JUMP, run.withJump(true), run, 1, 30, true, 0));
                if (p.onGround) out.add(new Move(MoveLog.Kind.EDGE_JUMP, run, run, 1, 30, true, 0, 0, null, true));
                out.add(new Move(MoveLog.Kind.SNEAK, Inputs.walk(yaw).withSneak(true), Inputs.walk(yaw).withSneak(true), 3, 3, false, 0.2));
            } else {
                out.add(new Move(MoveLog.Kind.AIR, run, run, 3, 3, false, 0));
            }
            if (wet) out.add(new Move(MoveLog.Kind.SWIM_UP, run.withJump(true), run.withJump(true), 4, 4, false, 0));
        }
        // finer angles for the take-off only: a long diagonal jump at the limit off a small run-up needs the line
        // within a few degrees (a 5-block gap 2 over and 2 down, off one block, was made from 9 of 40 spots)
        if (!Float.isNaN(next) && p.onGround)
            for (float d : new float[]{-5, 5, -20, 20}) {
                Inputs run = s.allowSprint ? Inputs.sprint(next + d) : Inputs.walk(next + d);
                out.add(new Move(MoveLog.Kind.FINE_JUMP, run.withJump(true), run, 1, 30, true, 0));
                out.add(new Move(MoveLog.Kind.FINE_JUMP, run, run, 1, 30, true, 0, 0, null, true));
            }
        out.add(new Move(MoveLog.Kind.STAND, Inputs.none(p.yaw), Inputs.none(p.yaw), 4, 4, false, 0.5));
        // in front of a map's button: press it
        var tp = p.onGround && !world.triggers.isEmpty() ? world.triggerAt(p.bx(), p.by(), p.bz()) : null;
        if (tp != null && tp.button() != null && (tp.to() == null || guide.usable.contains(tp)) && tp.picks(p.x, p.y, p.z, p.bb())) {
            int[] b = tp.button();
            Inputs press = Inputs.none(GuideMap.yawTo(b[0] + 0.5 - p.x, b[2] + 0.5 - p.z)).withUse(true);
            out.add(new Move(MoveLog.Kind.PRESS, press, press, 1, 1, false, 0));
        }
        // a neo: jump off to one side of the wall and turn in towards the landing once past its end
        double[] neo = p.onGround && neos() ? guide.neoTarget(p) : null;
        if (neo != null) {
            float at = GuideMap.yawTo(neo[0] - p.x, neo[1] - p.z);
            for (float d : new float[]{-50, -30, -15, 15, 30, 50}) {
                Inputs run = s.allowSprint ? Inputs.sprint(at + d) : Inputs.walk(at + d);
                for (int turn : new int[]{3, 6, 9, 12})
                    out.add(new Move(MoveLog.Kind.NEO, run.withJump(true), run, 1, 30, true, 0, turn, neo));
            }
            // an edge neo: run slanting to the side edge of the run-up, jump off its last bit, then turn in. Where the
            // landing is narrow (a ladder right behind the wall's end) only this swings back far enough in time
            for (float side : new float[]{-1, 1})
                for (float air : new float[]{10, 20})
                    for (int turn : new int[]{1, 4}) {
                        Inputs run = s.allowSprint ? Inputs.sprint(at + side * 30) : Inputs.walk(at + side * 30);
                        Inputs fly = s.allowSprint ? Inputs.sprint(at + side * air) : Inputs.walk(at + side * air);
                        out.add(new Move(MoveLog.Kind.EDGE_NEO, run, fly, 1, 30, true, 0, turn, neo, true));
                    }
            out.addAll(edgeHops(p, neo));
        }
        if (p.onGround && s.allowSprint && !Float.isNaN(next) && upStairs(p)) out.addAll(boosts(next));
        if (s.windCharges && p.onGround && p.windCooldown == 0) {
            int[] ln = guide.launchNext(p);
            int slot = p.hotbar.slotOf(Hotbar.Kind.WIND_CHARGE);
            if (ln != null && ln[3] == Launches.GROUND && slot >= 0) out.addAll(winds(p, ln, slot));
        }
        if (s.riptide && p.using < 0 && p.inWaterOrRain()) {
            int[] ln = guide.launchNext(p);
            int slot = riptideSlot(p.hotbar);
            if (ln != null && ln[3] != Launches.GROUND && slot >= 0) out.addAll(riptides(p, ln, slot));
        }
        return new Moves(out, down, next, neo, toGoal);
    }

    /** The slot of the hotbar's riptide trident with the highest level, -1 for none. */
    private static int riptideSlot(Hotbar h) {
        int best = -1;
        for (int k = 0; k < Hotbar.SLOTS; k++) {
            Hotbar.Stack st = h.get(k);
            if (st != null && st.kind() == Hotbar.Kind.TRIDENT && st.riptide() > 0 && (best < 0 || st.riptide() > h.get(best).riptide())) best = k;
        }
        return best;
    }

    /**
     * Where the guide's next step is a riptide's launch (GuideMap.launchNext): aim at the landing's yaw and one of
     * {@link Launches#RIPTIDE_PITCHES}, hold the use 10 ticks, let go, then forward at the landing until landed. The
     * release acts on the client at once (TridentItem.releaseUsing), so the replay is the plan's.
     */
    private List<Move> riptides(PlayerSim p, int[] to, int slot) {
        List<Move> out = new ArrayList<>();
        float yaw = GuideMap.yawTo(to[0] + 0.5 - p.x, to[2] + 0.5 - p.z);
        Inputs go = s.allowSprint ? Inputs.sprint(yaw) : Inputs.walk(yaw);
        for (float pitch : Launches.RIPTIDE_PITCHES) {
            List<Inputs> steps = new ArrayList<>();
            PlayerSim q = p.copy();
            Inputs aim = Inputs.aim(slot, yaw, pitch);
            q.tick(aim);
            steps.add(aim);
            for (int t = 0; t < 10; t++) {
                Inputs use = Inputs.use(slot, yaw, pitch);
                q.tick(use);
                steps.add(use);
            }
            q.tick(aim); // let go
            steps.add(aim);
            if (q.failedUses != p.failedUses || q.spinTicks == 0) return out;
            for (int t = 0; t < 80; t++) {
                q.tick(go);
                steps.add(go);
                if (q.onGround || q.inWater || q.onClimbable()) break;
            }
            out.add(Move.script(MoveLog.Kind.RIPTIDE, steps, false));
        }
        return out;
    }

    /** Ticks after the knock the wind charge moves wait before they head for the landing (see {@link #winds}). */
    private static final int[] WIND_DELAYS = {0, 3, 6};

    /**
     * Where the guide's next step is a wind charge's launch (GuideMap.launchNext): no keys until the player stands
     * still (at most 8 ticks), aim straight down at the landing's yaw, throw, no keys until the knock (at most 4
     * ticks), then forward at the landing from 0, 3 or 6 ticks after it until landed. Worked out on a copy of the
     * player (no spread: the replay brings its own); the search plays them back tick by tick.
     */
    private List<Move> winds(PlayerSim p, int[] to, int slot) {
        List<Move> out = new ArrayList<>();
        float yaw = GuideMap.yawTo(to[0] + 0.5 - p.x, to[2] + 0.5 - p.z);
        List<Inputs> pre = new ArrayList<>();
        PlayerSim q = p.copy();
        q.throwSpread = null;
        for (int t = 0; t < 8 && Math.hypot(q.vx, q.vz) >= 0.003; t++) {
            Inputs none = Inputs.none(yaw);
            q.tick(none);
            pre.add(none);
        }
        for (Inputs in : new Inputs[]{Inputs.aim(slot, yaw, 90), Inputs.use(slot, yaw, 90)}) {
            q.tick(in);
            pre.add(in);
        }
        if (q.failedUses != p.failedUses) return out;
        for (int t = 0; t < 4 && q.vy <= 0.3; t++) {
            Inputs none = Inputs.none(yaw);
            q.tick(none);
            pre.add(none);
        }
        if (q.vy <= 0.3) return out;
        Inputs go = s.allowSprint ? Inputs.sprint(yaw) : Inputs.walk(yaw);
        for (int delay : WIND_DELAYS) {
            List<Inputs> steps = new ArrayList<>(pre);
            PlayerSim r = q.copy();
            for (int t = 0; t < 60; t++) {
                Inputs in = t < delay ? Inputs.none(yaw) : go;
                r.tick(in);
                steps.add(in);
                if (r.onGround || r.inWater || r.onClimbable()) break;
            }
            out.add(Move.script(MoveLog.Kind.WIND, steps, false));
        }
        return out;
    }

    /**
     * Whether the guide's way goes up next onto stairs: the floor of its next cell is a bottom-half stair. Offered on
     * every step up (a hillside), the boosts cost TerrainRoutesTest's in-downstairs a third plan.
     */
    private boolean upStairs(PlayerSim p) {
        int[] n = guide.upNext(p);
        if (n == null) return false;
        var st = world.get(n[0], n[1] - 1, n[2]);
        return st != null && st.name.endsWith("_stairs") && !"top".equals(st.prop("half", "bottom"));
    }

    /** Ticks of the stair boosts offered (see {@link #boosts}). */
    private static final int[] BOOST_TICKS = {4, 8};

    /**
     * Where the guide's way goes up stairs next: sprinting toward its next cell with jump pressed every second tick,
     * from the second on, for 4 and 8 ticks (a stair boost). A jump off stairs keeps the sprint jump's push, so up a
     * staircase this beats walking up the steps or single jumps (StairBoostTest: 44 ticks against 70 without it).
     * Pressed from the first tick instead, the plan took 66.
     */
    private static List<Move> boosts(float yaw) {
        List<Move> out = new ArrayList<>();
        for (int n : BOOST_TICKS) {
            List<Inputs> steps = new ArrayList<>();
            for (int t = 0; t < n; t++) steps.add(Inputs.sprint(yaw).withJump(t % 2 == 1));
            out.add(Move.script(MoveLog.Kind.BOOST, steps, false));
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
                    if (best != null && !best.isEmpty()) out.add(Move.script(MoveLog.Kind.EDGE_HOP, best, true));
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

    /** Fewer moves than this are simulated on the planning thread alone: handing them out costs more than it saves. */
    static final int MIN_SPLIT = 4;

    /**
     * The children of {@code from} by the moves in {@code ms}, by move position (null where a move fails), so they are
     * offered in move order whichever thread made them. With {@link PlanSettings#threads} above 1 (and the budget on
     * the wall clock: a CPU-time budget counts only this thread), the moves are shared out between this thread and a
     * {@link Crew}'s, each taking the next one not yet taken. A worker only reads the world, the guide map and the
     * walls learned, and ticks its own copies of the player; its exception is thrown again here.
     */
    private Node[] applyAll(Node from, List<Move> ms) {
        Node[] out = new Node[ms.size()];
        Crew crew = s.cpuTimeBudget || s.threads <= 1 || out.length < MIN_SPLIT ? null : Crew.take(s.threads - 1);
        if (crew == null) {
            for (int i = 0; i < out.length; i++) out[i] = apply(from, ms.get(i));
            return out;
        }
        try {
            crew.run(out.length, s.threads - 1, i -> out[i] = apply(from, ms.get(i)));
        } finally {
            crew.release();
        }
        return out;
    }

    /**
     * Threads that simulate moves beside the planning thread. A pool that woke a parked thread for each node's moves
     * lost most of the gain to the waking; these spin a while after a batch, as the next node's moves come a fraction
     * of a millisecond later, and only then sleep. One planner uses the crew at a time: another running meanwhile does
     * its moves alone.
     */
    static final class Crew {
        /** How long a worker waits for the next batch before it sleeps. */
        static final long SPIN_NS = 2_000_000;
        private static Crew crew;
        private static final AtomicInteger NAMES = new AtomicInteger();

        private final Thread[] workers;
        private final boolean[] asleep;
        private final AtomicBoolean busy = new AtomicBoolean();
        /** The batch being worked on, null between batches (so a finished search isn't kept). */
        private volatile Batch batch;
        private volatile boolean stopped;

        /** Jobs 0 .. n - 1, each taken by whichever thread asks next: the caller's and the first {@code helpers} workers. */
        private record Batch(int n, int helpers, IntConsumer job, AtomicInteger next, AtomicInteger done,
                             AtomicReference<Throwable> error) {
            Batch(int n, int helpers, IntConsumer job) {
                this(n, helpers, job, new AtomicInteger(), new AtomicInteger(), new AtomicReference<>());
            }

            /** Whether worker k has jobs to take here. */
            boolean open(int k) {
                return k < helpers && next.get() < n;
            }

            /** Takes jobs until none is left; after an exception the rest are only counted. */
            void work() {
                for (int i; (i = next.getAndIncrement()) < n; ) {
                    try {
                        if (error.get() == null) job.accept(i);
                    } catch (Throwable e) {
                        error.compareAndSet(null, e);
                    } finally {
                        done.incrementAndGet();
                    }
                }
            }
        }

        private Crew(int size) {
            workers = new Thread[size];
            asleep = new boolean[size];
            for (int k = 0; k < size; k++) {
                int me = k;
                workers[k] = new Thread(() -> loop(me), "MinePather sim " + NAMES.incrementAndGet());
                workers[k].setDaemon(true);
                workers[k].start();
            }
        }

        /** The crew, of at least {@code size} workers (made or grown here), now the caller's; null while another has it. */
        static synchronized Crew take(int size) {
            if (crew == null || crew.workers.length < size) {
                if (crew != null) crew.stop(); // a planner still on it finishes its batch: the caller works through it too
                crew = new Crew(size);
            }
            return crew.busy.compareAndSet(false, true) ? crew : null;
        }

        void release() {
            busy.set(false);
        }

        private void stop() {
            stopped = true;
            for (Thread t : workers) LockSupport.unpark(t);
        }

        /**
         * Runs job(0 .. n - 1) on this thread and at most {@code helpers} workers. Returns when every job is done (what
         * they wrote is then seen here), throwing what one of them threw.
         */
        void run(int n, int helpers, IntConsumer job) {
            Batch b = new Batch(n, Math.min(helpers, workers.length), job);
            batch = b;
            for (int k = 0; k < b.helpers(); k++) if (sleeping(k)) LockSupport.unpark(workers[k]);
            b.work();
            while (b.done.get() < n) Thread.onSpinWait();
            batch = null;
            Throwable e = b.error.get();
            if (e instanceof RuntimeException r) throw r;
            if (e instanceof Error r) throw r;
            if (e != null) throw new RuntimeException(e);
        }

        // a worker marks itself asleep before it looks for a batch one last time, and run() looks at the mark after it
        // set the batch, both under this lock: so either the worker sees the batch or run() wakes it
        private synchronized boolean sleeping(int k) {
            return asleep[k];
        }

        private synchronized void sleep(int k, boolean on) {
            asleep[k] = on;
        }

        private void loop(int me) {
            long idle = System.nanoTime();
            while (!stopped) {
                Batch b = batch;
                if (b != null && b.open(me)) {
                    b.work();
                    idle = System.nanoTime();
                } else if (System.nanoTime() - idle < SPIN_NS) {
                    Thread.onSpinWait();
                } else {
                    sleep(me, true);
                    b = batch;
                    if ((b == null || !b.open(me)) && !stopped) LockSupport.park(this);
                    sleep(me, false);
                    idle = System.nanoTime();
                }
            }
        }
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

    /** How far past the body careful mode looks for a drop, sideways (see deadlyEdge). */
    static final double EDGE_REACH = 0.3;

    /**
     * Whether the player stands beside a drop that would hurt more than allowed, where careful mode sneaks: the feet
     * box grown {@link #EDGE_REACH} sideways reaches a column whose first floor below the feet is more than the guide's
     * maxDrop down (looked for down to maxDrop + 1). Water on the way down counts as safe, and so do the floors the
     * guide lands on softly (StandCells.floorOf: slime, hay, honey, a cobweb or powder snow over the floor, a bed). Only
     * reads the world, which nothing changes during a plan.
     */
    boolean deadlyEdge(PlayerSim p) {
        World w = p.world;
        double drop = guide.maxDrop, r = Body.WIDTH / 2 + EDGE_REACH, bottom = p.y - drop - 1;
        double x0 = p.x - r, x1 = p.x + r, z0 = p.z - r, z1 = p.z + r;
        World.Boxes found = new World.Boxes();
        for (int cx = Mth.floor(x0); cx <= Mth.floor(x1 - 1e-7); cx++)
            for (int cz = Mth.floor(z0); cz <= Mth.floor(z1 - 1e-7); cz++) {
                Box col = new Box(Math.max(cx, x0), bottom, Math.max(cz, z0), Math.min(cx + 1, x1), p.y + 1e-3, Math.min(cz + 1, z1));
                w.collisionBoxes(col, null, found);
                double top = Double.NEGATIVE_INFINITY;
                for (int k = 0; k < found.n; k++) top = Math.max(top, found.a[k * 6 + 4]);
                if (p.y - top <= drop) continue; // a floor near enough below, or a wall
                boolean safe = false;
                int lo = Mth.floor(Math.max(top, bottom));
                for (int y = Mth.floor(p.y); y >= lo && !safe; y--) safe = "water".equals(w.fluid(w.get(cx, y, cz)));
                if (!safe && top > bottom) {
                    int fy = Mth.floor(top - 1e-6);
                    safe = (StandCells.floorOf(w.get(cx, fy, cz), w.get(cx, fy + 1, cz)) & (GuideMap.SOFT | GuideMap.HALF)) != 0;
                }
                if (!safe) return true;
            }
        return false;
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
        // fire on the player that Fire Resistance won't see out hurts once it ends: a move that sets it is refused,
        // unless the player already burned at the start of it (then it is up to them to find water)
        boolean burning = burns(from.p);
        // the avoid toggles (see Avoid): a move that starts in what they keep out of (in water with water on, say)
        // may go on in it, so the way out is never refused
        boolean avoids = avoid != 0 && !Avoid.hits(avoid, world, from.p);
        // the jump toggles (see JumpFilter): followed only when one is off
        JumpFilter kinds = JumpFilter.any(s) ? new JumpFilter(s, world, from.p, from.before, from.landed) : null;
        int allowed = s.ignoreFallDamage ? Integer.MAX_VALUE
                : Math.min(s.maxFallDamagePerJump, health - s.minHealth - startDamage);
        // a move that leaves the player in the air keeps going until they land: mid-air nodes over a
        // deadly drop look cheap to the heuristic and would otherwise be expanded over and over
        int limit = m.script() != null ? m.script().size() : m.maxTicks() + 40;
        boolean pickUp = false;
        boolean passesMob = false;
        // careful mode: a move that doesn't jump sneaks on each tick it starts on the ground beside a deadly drop; the
        // sneak's slowdown and Player.maybeBackOffFromEdge keep the player on the edge
        boolean careful = s.careful && !s.ignoreFallDamage && m.script() == null && !m.edgeJump() && !m.first().jump();
        if (m.edgeJump()) {
            // careful mode: an edge jump whose run-up passes a deadly edge and reaches the goal before it jumps is no
            // jump at all; the plain run covers that, sneaking
            boolean edgy = false, watch = s.careful && !s.ignoreFallDamage;
            // run (first) until one more tick would leave the ground, then jump on this one (rest from then on)
            for (int t = 0; ; t++) {
                if (t == EDGE_RUN) return null; // no edge ahead: the plain run covers that
                edgy = edgy || watch && p.onGround && deadlyEdge(p);
                PlayerSim ahead = p.copy();
                if (escaping) ahead.hazard = false;
                Inputs run = m.first();
                ahead.tick(run);
                if (pushesWall(ahead)) return null;
                if (!ahead.onGround || ahead.triggered != p.triggered) break;
                if (avoids && Avoid.hits(avoid, world, true, 0, ahead) && !goal.reached(ahead)) return null;
                if (kinds != null && !kinds.tick(stands(p), p.onClimbable(), p.vy, ahead)) return null;
                jumps.after(stands(p), p.x, p.z, ahead);
                p = ahead;
                passesMob |= nearMob(p);
                escaping &= p.hazard;
                steps.add(run);
                if (goal.reached(p)) {
                    if (edgy) return null;
                    atGoal = true;
                    break;
                }
            }
            if (!atGoal) {
                boolean was = stands(p);
                double bx = p.x, bz = p.z;
                if (escaping) p.hazard = false;
                Inputs jump = m.rest().withJump(true);
                boolean wasClimbing = p.onClimbable();
                double vyBefore = p.vy;
                p.tick(jump);
                if (kinds != null && !kinds.tick(was, wasClimbing, vyBefore, p)) return null;
                if (avoids && Avoid.hits(avoid, world, true, 0, p) && !goal.reached(p)) return null;
                escaping &= p.hazard;
                jumps.after(was, bx, bz, p);
                if (pushesWall(p) || hitsHead(p)) return null;
                steps.add(jump);
                passesMob |= nearMob(p);
            }
            limit = 60;
        }
        for (int t = 0; t < limit && !atGoal; t++) {
            if (m.edgeJump() && (p.onGround || p.inWater || p.onClimbable())) break;
            Inputs in = m.script() != null ? m.script().get(t) : t == 0 && !m.edgeJump() ? m.first() : m.rest();
            if (m.target() != null && t >= m.turnAt())
                in = in.withYaw(GuideMap.yawTo(m.target()[0] - p.x, m.target()[1] - p.z));
            if (careful && p.onGround && deadlyEdge(p)) in = in.withSneak(true);
            boolean was = stands(p), wasOnGround = p.onGround, wasClimbing = kinds != null && p.onClimbable();
            double bx = p.x, bz = p.z, fallBefore = p.fallDistance, yBefore = p.y, vyBefore = p.vy;
            if (escaping) p.hazard = false;
            p.tick(in);
            if (kinds != null && !kinds.tick(was, wasClimbing, vyBefore, p)) return null;
            escaping &= p.hazard;
            jumps.after(was, bx, bz, p);
            if (pushesWall(p) || hitsHead(p)) return null;
            // in a riptide's spin the body is 0.6 high, but only the server ends it: a plan never needs the small box
            if (p.spinTicks > 0 && !p.canStand()) return null;
            steps.add(in);
            passesMob |= nearMob(p);
            if (p.triggered != from.p.triggered) {
                // a teleport the guide doesn't count as a way on (back to a map's lobby) is never taken
                if (p.lastSet.to() != null && !guide.usable.contains(p.lastSet)) return null;
                break; // maybe teleported out of the area: the plan ends here anyway
            }
            if (p.y < Math.max(world.minY, bounds[1] - 8) || p.x < bounds[0] - 1 || p.x > bounds[3] + 2
                    || p.z < bounds[2] - 1 || p.z > bounds[5] + 2) return null;
            if (s.avoidHazards && p.hazard && !escaping) return null;
            if (s.avoidHazards && !burning && burns(p)) return null;
            if (avoids && Avoid.hits(avoid, world, wasOnGround, fallBefore + Math.max(0, yBefore - p.y), p)
                    && !goal.reached(p)) return null;
            if (!s.ignoreFallDamage && p.totalFallDamage - startDamage > Math.max(0, allowed)) {
                // a water bucket may break the fall: placed in reach before the landing, and picked up after
                List<Inputs> rescued = s.bucket ? bucketRescue(from.p, steps, startDamage + Math.max(0, allowed)) : null;
                if (rescued == null) return null;
                p = from.p.copy();
                for (Inputs in2 : rescued) p.tick(in2);
                steps.clear();
                steps.addAll(rescued);
                pickUp = true;
                break;
            }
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
        // a move that uses an item needs it: an empty slot, an item that does nothing there, a cooldown or a stack
        // used up by an earlier move raise the physics' failed uses
        if (p.failedUses != from.p.failedUses) return null;
        if (cell(p) == cell(from.p)) return null;
        if (s.avoidHazards && !burning && burns(p)) return null;
        // a turn of the keys costs a little: of two routes about as fast, the one that runs straighter wins, and the
        // player doesn't swing from side to side where nothing calls for it
        double turn = Math.abs(GuideMap.wrapYaw(steps.get(0).yaw() - from.p.yaw));
        double step = steps.size() * (1 + m.tickPenalty()) + TURN_COST * turn / 180;
        double time = from.t + step;
        if (jumps.on) {
            double units = jumps.units + (m.target() != null ? Hardness.TURN_IN_AIR : 0);
            step += units * s.hardnessCost();
        }
        // a move that passes near a hostile mob costs a second more, when the settings say to keep away
        if (passesMob) step += MOB_COST;
        // a bucket's landing costs a second more, and its pick-up: a way down that hurts nobody without one wins
        if (pickUp) step += BUCKET_COST;
        // between blocks of a remembered section a step costs less, as in the guide map (see GuideMap.share)
        double g = from.g + step * guide.share(from.p, p);
        double h = atGoal ? 0 : guide.h(p);
        if (h == Double.POSITIVE_INFINITY) return null;
        Node c = new Node(p, from, steps, g, time, h, atGoal, escaping);
        c.landed = kinds != null && kinds.landed;
        c.before = kinds != null ? kinds.beforeEnd() : null;
        c.unstopped = unstopped;
        c.pickUp = pickUp && ItemAct.pickUp(p) != null;
        return c;
    }

    /**
     * A fall that the keys {@code steps} from {@code from} end with, and that hurts more than {@code maxDamage} in all
     * (PlayerSim.totalFallDamage), broken with a water bucket from the hotbar: aimed then used at the last tick before
     * or on the landing tick whose eye is in reach of the landing's top (PlayerSim.useReach), and the tick before,
     * looking straight down or at the landing spot. The keys up to the landing with the aim and use put in, from the
     * first of those that lands within maxDamage with the water placed; null if none does, or there is no water bucket.
     */
    public static List<Inputs> bucketRescue(PlayerSim from, List<Inputs> steps, int maxDamage) {
        int slot = from.hotbar.slotOf(Hotbar.Kind.WATER_BUCKET);
        if (slot < 0) return null;
        PlayerSim q = from.copy();
        int n = steps.size(), land = -1;
        double[][] at = new double[n][]; // x, eye y, z before each tick
        for (int i = 0; i < n; i++) {
            at[i] = new double[]{q.x, q.y + q.pose.eye, q.z};
            q.tick(steps.get(i));
            if (q.totalFallDamage > maxDamage) {
                land = i;
                break;
            }
        }
        if (land < 0) return null;
        double lx = q.x, ly = q.y, lz = q.z, reach = from.useReach();
        int tried = 0;
        for (int u = land; u >= 0 && tried < 2; u--) {
            if (at[u][1] - ly > reach) continue;
            tried++;
            double dx = lx - at[u][0], dz = lz - at[u][2], hd = Math.hypot(dx, dz);
            float[][] aims = {{steps.get(u).yaw(), 90},
                    {hd < 0.05 ? steps.get(u).yaw() : GuideMap.yawTo(dx, dz), (float) Math.toDegrees(Math.atan2(at[u][1] - ly, hd))}};
            for (float[] aim : aims) {
                List<Inputs> out = new ArrayList<>(steps.subList(0, land + 1));
                if (u > 0) out.set(u - 1, out.get(u - 1).withSlot(slot).withYaw(aim[0]).withPitch(aim[1]).withUse(false));
                out.set(u, out.get(u).withSlot(slot).withYaw(aim[0]).withPitch(aim[1]).withUse(true));
                PlayerSim r = from.copy();
                for (Inputs in : out) r.tick(in);
                if (r.failedUses == from.failedUses && r.placedWater != null && r.totalFallDamage <= maxDamage) return out;
            }
        }
        return null;
    }

    /**
     * The state after the scripted move {@code steps} from {@code start}, as the search makes it, or null when the
     * search would drop it: for tests of what apply allows.
     */
    PlayerSim tryScript(PlayerSim start, List<Inputs> steps) {
        guide = new GuideMap(world, bounds, guideParams(start, java.util.Set.of()));
        Node root = new Node(start.copy(), null, List.of(), 0, 0, guide.h(start), goal.reached(start), inHazard(start));
        Node c = apply(root, Move.script(MoveLog.Kind.STAND, steps, false));
        return c == null ? null : c.p;
    }

    /** What a landing in a bucket's water costs on top of its ticks (see apply). */
    static final double BUCKET_COST = 20;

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

    private Plan build(PlayerSim start, Node end, boolean complete, Plan.Status status, int expanded, long t0) {
        return build(start, end, complete, status, null, expanded, t0, null);
    }

    private Plan build(PlayerSim start, Node end, boolean complete, Plan.Status status, String detail, int expanded, long t0, DeadEnds.Step stuckOn) {
        Deque<Node> chain = new ArrayDeque<>();
        for (Node n = end; n != null; n = n.parent) chain.addFirst(n);
        for (Node n : chain) if (n.row != null) n.row.onPath = true;
        List<Inputs> inputs = new ArrayList<>();
        for (Node n : chain) inputs.addAll(n.steps);
        List<double[]> predicted = new ArrayList<>();
        // the falls are only noted for the HUD: nothing here goes back into the search
        List<Plan.Fall> falls = new ArrayList<>();
        PlayerSim p = start.copy();
        for (int k = 0; k < inputs.size(); k++) {
            int before = p.totalFallDamage;
            p.tick(inputs.get(k));
            predicted.add(new double[]{p.x, p.y, p.z});
            if (p.totalFallDamage > before) falls.add(new Plan.Fall(k, p.totalFallDamage - before));
        }
        return new Plan(inputs, predicted, complete, status, detail, expanded, now() - t0, stuckOn, null, null, List.copyOf(falls));
    }
}
