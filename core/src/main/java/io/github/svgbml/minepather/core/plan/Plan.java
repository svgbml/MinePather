package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;

import java.util.ArrayList;
import java.util.List;

/**
 * Result of a search: the inputs for every tick and where the physics says the player will be after each one.
 *
 * @param inputs    one entry per tick
 * @param predicted {x, y, z} after each tick
 * @param complete  true if it ends at the goal; false for a partial plan (timeout) that gets you closer
 * @param status    the outcome; {@link #text()} gives it in words
 * @param detail    what fills the status's {@code <step>}, or null
 * @param stuckOn   for "no progress": the guide's next step from the start, which the search couldn't make; for a
 *                  plan held back from a pit: the pit's way out; else null
 * @param times     where the planning time went ({@link PlanTimes}); never null
 * @param lever     for {@link Status#LEVER}: the lever the plan ends within reach of, and the door it should open; else null
 * @param falls     the fall damage the inputs take, by tick, as the replay after the search found it ({@link Planner});
 *                  only shown (the health budget), never planned on; never null
 * @param item      for {@link Status#ITEM}: the item act to do where the inputs end (eat, drink, ...); else null
 */
public record Plan(List<Inputs> inputs, List<double[]> predicted, boolean complete, Status status, String detail,
                   int nodesExpanded, long millis, DeadEnds.Step stuckOn, PlanTimes times, DeadEnds.Lever lever,
                   List<Fall> falls, ItemAct item) {

    /** Fall damage (half-hearts) taken on input {@code tick} (0-based). */
    public record Fall(int tick, int damage) {
    }

    /** How a search ended. Code branches on these; {@link #message} is only for people. */
    public enum Status {
        FOUND("found"),
        FOUND_NO_STOP("found (can't stop in the goal block)"),
        ALREADY_THERE("already there"),
        TELEPORTED("teleported"),
        EFFECTS_CHANGED("effects changed"),
        PARTIAL_EDGE("partial (edge of the searched area)"),
        PARTIAL_NEAR_GOAL("partial (near a goal nothing connects to)"),
        PARTIAL_HELD_BACK("partial (held back from a pit: can't make <step>)"),
        PARTIAL_TIME("partial (time limit)"),
        PARTIAL_CLOSEST("partial (closest reachable)"),
        NO_ROUTE("no route: nothing connects to the goal"),
        NO_ROUTE_ONLY_NEAR("no route: nothing connects to the goal, only near it"),
        NO_PROGRESS("no progress within the time limit"),
        NO_ROUTE_FOUND("no route found"),
        FAILED("the parts didn't join up"),
        /** No join onto a found path works from here (MinePather+, #walk). */
        NOT_JOINED("can't join the found path here"),
        /**
         * Nothing connects to the goal but through a closed iron door: the plan ends within reach of the lever that may
         * open it ({@link #lever}), to be flipped before the next plan (see Levers).
         */
        LEVER("partial (to the lever of a door)"),
        /**
         * The plan ends with an item act ({@link #item}): eating, drinking, a pearl's throw or picking up placed water.
         * Its result comes from the server, so the next plan is made after it.
         */
        ITEM("partial (to use an item)");

        public final String message;

        Status(String message) {
            this.message = message;
        }

        /** No route at all: nothing connects, or the search found none. */
        public boolean noRoute() {
            return this == NO_ROUTE || this == NO_ROUTE_ONLY_NEAR || this == NO_ROUTE_FOUND;
        }

        /** Nothing connects to the goal (only near it, maybe): a bigger area may help. */
        public boolean nothingConnects() {
            return this == NO_ROUTE || this == NO_ROUTE_ONLY_NEAR;
        }
    }

    public Plan {
        if (times == null) times = PlanTimes.ZERO.withNodes(nodesExpanded);
        if (falls == null) falls = List.of();
    }

    public Plan(List<Inputs> inputs, List<double[]> predicted, boolean complete, Status status, String detail,
                int nodesExpanded, long millis, DeadEnds.Step stuckOn, PlanTimes times, DeadEnds.Lever lever,
                List<Fall> falls) {
        this(inputs, predicted, complete, status, detail, nodesExpanded, millis, stuckOn, times, lever, falls, null);
    }

    public Plan(List<Inputs> inputs, List<double[]> predicted, boolean complete, Status status, String detail,
                int nodesExpanded, long millis, DeadEnds.Step stuckOn, PlanTimes times, DeadEnds.Lever lever) {
        this(inputs, predicted, complete, status, detail, nodesExpanded, millis, stuckOn, times, lever, List.of());
    }

    public Plan(List<Inputs> inputs, List<double[]> predicted, boolean complete, Status status, String detail,
                int nodesExpanded, long millis, DeadEnds.Step stuckOn, PlanTimes times) {
        this(inputs, predicted, complete, status, detail, nodesExpanded, millis, stuckOn, times, null);
    }

    public Plan(List<Inputs> inputs, List<double[]> predicted, boolean complete, Status status, String detail,
                int nodesExpanded, long millis, DeadEnds.Step stuckOn) {
        this(inputs, predicted, complete, status, detail, nodesExpanded, millis, stuckOn, null);
    }

    public Plan(List<Inputs> inputs, List<double[]> predicted, boolean complete, Status status,
                int nodesExpanded, long millis, DeadEnds.Step stuckOn) {
        this(inputs, predicted, complete, status, null, nodesExpanded, millis, stuckOn);
    }

    public static Plan failed(Status status, String detail, int nodes, long millis) {
        return failed(status, detail, nodes, millis, null);
    }

    public static Plan failed(Status status, int nodes, long millis) {
        return failed(status, null, nodes, millis, null);
    }

    public static Plan failed(Status status, String detail, int nodes, long millis, DeadEnds.Step stuckOn) {
        return new Plan(List.of(), List.of(), false, status, detail, nodes, millis, stuckOn);
    }

    /** The status in words, as the chat and the lab show it. */
    public String text() {
        return detail == null ? status.message : status.message.replace("<step>", detail);
    }

    /** The same plan with other keys and positions (a join of two plans, say). */
    public Plan with(List<Inputs> inputs, List<double[]> predicted, boolean complete, Status status, String detail) {
        return new Plan(inputs, predicted, complete, status, detail, nodesExpanded, millis, stuckOn, times, lever, falls, item);
    }

    /** The same plan with other stage times. */
    public Plan withTimes(PlanTimes times) {
        return new Plan(inputs, predicted, complete, status, detail, nodesExpanded, millis, stuckOn, times, lever, falls, item);
    }

    /** The same plan, ending at lever l (or null for none). */
    public Plan withLever(DeadEnds.Lever l) {
        return new Plan(inputs, predicted, complete, status, detail, nodesExpanded, millis, stuckOn, times, l, falls, item);
    }

    /** The same plan, ending with item act a (or null for none). */
    public Plan withItem(ItemAct a) {
        return new Plan(inputs, predicted, complete, status, detail, nodesExpanded, millis, stuckOn, times, lever, falls, a);
    }

    /** The same plan with its falls found by playing its inputs from {@code start} (a copy; for spliced plans). */
    public Plan withFallsFrom(PlayerSim start) {
        PlayerSim p = start.copy();
        List<Fall> f = new ArrayList<>();
        for (int k = 0; k < inputs.size(); k++) {
            int before = p.totalFallDamage;
            p.tick(inputs.get(k));
            if (p.totalFallDamage > before) f.add(new Fall(k, p.totalFallDamage - before));
        }
        return new Plan(inputs, predicted, complete, status, detail, nodesExpanded, millis, stuckOn, times, lever, List.copyOf(f), item);
    }

    /** All the fall damage the plan takes, in half-hearts. */
    public int fallDamage() {
        return fallDamageFrom(0);
    }

    /** The fall damage still to take when the next input to play is {@code tick}: the falls at tick or later. */
    public int fallDamageFrom(int tick) {
        int sum = 0;
        for (Fall f : falls) if (f.tick() >= tick) sum += f.damage();
        return sum;
    }

    /**
     * Plan a, then plan b from where a ends: their keys and positions in a row, b's outcome (complete, status, detail,
     * stuckOn, item act), the nodes and time of both, and the falls of both, b's moved by a's ticks.
     */
    public static Plan join(Plan a, Plan b) {
        List<Inputs> in = new ArrayList<>(a.inputs());
        in.addAll(b.inputs());
        List<double[]> pr = new ArrayList<>(a.predicted());
        pr.addAll(b.predicted());
        List<Fall> f = new ArrayList<>(a.falls());
        for (Fall x : b.falls()) f.add(new Fall(x.tick() + a.ticks(), x.damage()));
        return new Plan(in, pr, b.complete(), b.status(), b.detail(), a.nodesExpanded() + b.nodesExpanded(),
                a.millis() + b.millis(), b.stuckOn(), null, null, List.copyOf(f), b.item());
    }

    public boolean isEmpty() {
        return inputs.isEmpty();
    }

    public int ticks() {
        return inputs.size();
    }
}
