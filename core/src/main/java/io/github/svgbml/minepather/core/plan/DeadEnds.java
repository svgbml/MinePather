package io.github.svgbml.minepather.core.plan;

import java.util.concurrent.ConcurrentHashMap;
import java.util.Set;

/**
 * Guide steps one goto found it can't make. The guide map's jumps are optimistic, so on a decorated map its cheapest
 * route can lead to a jump nobody makes (a far leap off a bush, a gap that only a 45° strafe clears). When a search
 * gets nowhere, the step it was stuck on is banned for the rest of the goto and the guide finds the next best way.
 * A ban covers the same jump from the cells around its start to the cells around its landing, or the guide would
 * just shift it one block. When nothing connects any more, the area the planner looks in grows: a course can wind
 * far past both ends before it comes back. When even the largest area has no other way, the bans cut the only one (a
 * step that only failed because the search ran out of time): they are lifted and the step is tried again instead.
 */
public final class DeadEnds {
    /** Steps banned per goto before giving up. */
    public static final int MAX = 24;
    /** Largest area margin the planner grows to, and the step it grows by. */
    public static final int MAX_MARGIN = 96, GROW = 16;
    /** Searches for a step that turned out to be the only way, before giving up on it. */
    public static final int ONLY_WAY_TRIES = 4;

    /** A step of the guide's route: from the stand cell at a to the one at b. */
    public record Step(int ax, int ay, int az, int bx, int by, int bz) {
        @Override
        public String toString() {
            return ax + " " + ay + " " + az + " -> " + bx + " " + by + " " + bz;
        }

        /** Whether this ban covers the step from a to b: start within a block of its start, landing within two of its landing. */
        boolean covers(int ax, int ay, int az, int bx, int by, int bz) {
            return Math.abs(ax - this.ax) <= 1 && Math.abs(ay - this.ay) <= 1 && Math.abs(az - this.az) <= 1
                    && Math.abs(bx - this.bx) <= 2 && Math.abs(by - this.by) <= 2 && Math.abs(bz - this.bz) <= 2;
        }
    }

    /**
     * Shared with the plans (PlanSettings.deadEnds), which read it on their own thread while retry may change it here:
     * a set that can be read while it changes, and each plan works from a copy (Planner.plan).
     */
    private final Set<Step> banned = ConcurrentHashMap.newKeySet();
    private int noProgress, margin = PlanSettings.AREA_MARGIN, onlyWayTries = -1;

    public Set<Step> banned() {
        return banned;
    }

    /** How far around player and goal the planner should look now. */
    public int margin() {
        return margin;
    }

    /**
     * Call after every plan. True when it made no progress and planning again from the same spot may still help:
     * <ul>
     * <li>nothing connects to the goal: look further around; at the largest area, lift the bans, which cut the only
     * way;</li>
     * <li>out of time the first time: again without a ban (in the game the first search after starting is slow);</li>
     * <li>out of time again, or out of moves (every move from here breaks the rules, often a hopeful drop onto a
     * tiny spot): ban the guide step it was stuck on, unless the bans were lifted before: then the step is the only
     * way, and it gets {@link #ONLY_WAY_TRIES} more searches;</li>
     * <li>a plan that stopped short of a pit it couldn't get out of (Planner.heldBack) is played, and the pit's way
     * out banned.</li>
     * </ul>
     */
    public boolean retry(Plan plan) {
        // a plan held back from a pit (Planner.heldBack) is played; its way out is banned, so the next plan goes
        // round, unless the bans were lifted before: then the pit is the only way, and the next plan goes in
        if (plan.ticks() > 0 && plan.stuckOn() != null && onlyWayTries < 0 && banned.size() < MAX) banned.add(plan.stuckOn());
        if (plan.ticks() > 0 || plan.complete()) return false;
        String st = plan.status();
        if (st.startsWith("no route: nothing connects")) {
            if (margin < MAX_MARGIN) {
                margin += GROW;
                return true;
            }
            if (banned.isEmpty() || onlyWayTries >= 0) return false;
            banned.clear();
            onlyWayTries = 0;
            return true;
        }
        boolean outOfTime = st.startsWith("no progress");
        if (!outOfTime && !st.startsWith("no route found")) return false;
        if (outOfTime && ++noProgress == 1 && banned.isEmpty()) return true;
        if (onlyWayTries >= 0) return ++onlyWayTries <= ONLY_WAY_TRIES;
        if (plan.stuckOn() == null || banned.size() >= MAX) return false;
        return banned.add(plan.stuckOn());
    }
}
