package io.github.svgbml.minepather.core.plan;

/** Planner rules. Health and damage are in half-hearts, like the game. */
public final class PlanSettings {
    /**
     * How far around the box spanned by player and goal the planner looks, in blocks. A parkour course can wind
     * well past both ends (a room of presents that loops back to a gap next to where you came in).
     */
    public static final int AREA_MARGIN = 48;
    /** Furthest the planner looks from the player, sideways; a goal further away is approached in parts. */
    public static final int RADIUS = 128;
    /**
     * Furthest the planner looks above or below the player. A course can drop a long way into water, or climb a tall
     * tower, inside one stage, so this is as far as sideways; the box only grows that tall when the goal is that far.
     */
    public static final int HEIGHT = 128;

    /**
     * Low end of the planning box along one sideways axis: at most {@link #RADIUS} from the player at {@code p}, but a
     * goal at {@code g} within that radius keeps half the margin {@code m} past it, since the way there can wind round
     * past the goal (a tower climbed from its far side) and a box cut off right at the goal has no way to it at all.
     */
    public static int boxLo(int p, int g, int m) {
        return p - g <= RADIUS ? Math.min(p - RADIUS, g - m / 2) : p - RADIUS;
    }

    /** High end of the planning box along one sideways axis: {@link #boxLo} mirrored. */
    public static int boxHi(int p, int g, int m) {
        return g - p <= RADIUS ? Math.max(p + RADIUS, g + m / 2) : p + RADIUS;
    }

    /** Time the snapshot and the switch-over take, kept off the budget of a plan made while the last one plays. */
    public static final long AHEAD_SLACK_MS = 250;
    /** Below this budget a plan made ahead isn't worth it: stop, then plan with the full budget. */
    public static final long MIN_AHEAD_MS = 300;

    /**
     * Budget for the next plan, made while a plan of {@code ticks} ticks plays (it must be ready when that one ends),
     * or 0 when that's too short and the player stops first.
     */
    public long aheadBudget(int ticks) {
        long b = Math.min(timeBudgetMs, ticks * 50L - AHEAD_SLACK_MS);
        return b < MIN_AHEAD_MS ? 0 : b;
    }

    /** Fall damage allowed per landing (0 = none). */
    public int maxFallDamagePerJump = 0;
    /** Never plan a route that leaves you with less health than this. */
    public int minHealth = 12;
    /** Treat falls as harmless (maps with fall damage turned off). */
    public boolean ignoreFallDamage = false;
    /** Walls learned from failed moves (Barriers), already in the world planned in; null for none. */
    public Barriers barriers;
    /**
     * Open doors by hand on the way (see {@link Doors}): the planner plans as if they were open and the driver opens
     * them. Off for maps whose doors can't be used: then a closed door is a wall. Likewise fence gates, and trapdoors
     * over the top of a ladder (hatches).
     */
    public boolean useDoors = true, useGates = true, useTrapdoors = true;
    /** Jumps around the end of a wall (neos). */
    public boolean allowNeos = true;
    /** Jumps that hit the head on a ceiling (headhitters). */
    public boolean allowHeadHitters = true;
    /** Jumps that need the keys changed in the air: steering round a corner or a wall (neos among them). */
    public boolean allowAirTurns = true;
    /** Stay away from lava, fire, cactus, magma and similar blocks. */
    public boolean avoidHazards = true;
    /**
     * How hard the route may be, 0 to {@link #MAX_DIFFICULTY}. At the top every route is judged by time alone, so the
     * fastest wins however tight its jumps. Lower, each hard jump costs extra ticks (see {@link Hardness}): a route
     * with easier jumps wins when it is at most that much slower. At 0 a near-limit jump is worth about four seconds
     * of running round it.
     */
    public int difficulty = DEFAULT_DIFFICULTY;
    public static final int MAX_DIFFICULTY = 10;
    public static final int DEFAULT_DIFFICULTY = 8;

    /** Ticks one unit of {@link Hardness} costs at this difficulty: 0 at the top, 8 per step below it. */
    public double hardnessCost() {
        int d = Math.max(0, Math.min(MAX_DIFFICULTY, difficulty));
        return 8.0 * (MAX_DIFFICULTY - d);
    }

    /**
     * End a plan that reaches the goal standing still in the goal block (Planner.stopTail): goals often sit on the
     * edge of a roof, and the speed of the way there would carry the player on and off it. Off for a checkpoint,
     * where the route runs on.
     */
    public boolean stopAtGoal = true;
    /** Allow sprinting. */
    public boolean allowSprint = true;
    /** Time budget for one search. */
    public long timeBudgetMs = 2000;
    /**
     * Count the budget in CPU time of the planning thread instead of wall-clock time. The offline lab does, so tests
     * run side by side each get the same amount of search; the game counts real time, which is what the player waits.
     */
    public boolean cpuTimeBudget = false;
    /** A* weight: 1 = optimal but slow, higher = faster and a bit less optimal. */
    public double heuristicWeight = 2.0;
    /** Guide steps this goto found it can't make (shared, not copied: see {@link DeadEnds}). */
    public java.util.Set<DeadEnds.Step> deadEnds = java.util.Set.of();
    /** Guide map kept between the searches of one goto (shared, not copied), or null to build one each time. */
    public GuideCache guides;
    /**
     * Rough map of a wider area toward the goal (see CoarseMap; shared, not copied), or null. When the goal lies
     * outside the planning box, it says which ways out of the box lead on.
     */
    public CoarseMap coarse;
    /**
     * The routes walked in this world before (shared, not copied), or null: their sections that lead toward the goal
     * make the guide map cheaper along them (see GuideMap.applicable).
     */
    public io.github.svgbml.minepather.core.memory.RouteMemory memory;

    public PlanSettings copy() {
        PlanSettings s = new PlanSettings();
        s.maxFallDamagePerJump = maxFallDamagePerJump;
        s.minHealth = minHealth;
        s.ignoreFallDamage = ignoreFallDamage;
        s.useDoors = useDoors;
        s.useGates = useGates;
        s.useTrapdoors = useTrapdoors;
        s.allowNeos = allowNeos;
        s.allowHeadHitters = allowHeadHitters;
        s.allowAirTurns = allowAirTurns;
        s.barriers = barriers;
        s.avoidHazards = avoidHazards;
        s.allowSprint = allowSprint;
        s.stopAtGoal = stopAtGoal;
        s.difficulty = difficulty;
        s.timeBudgetMs = timeBudgetMs;
        s.cpuTimeBudget = cpuTimeBudget;
        s.heuristicWeight = heuristicWeight;
        s.deadEnds = deadEnds;
        s.guides = guides;
        s.coarse = coarse;
        s.memory = memory;
        return s;
    }

    /** Highest drop (in blocks) that stays within the damage rules, ignoring soft landings. */
    public double maxSafeDrop(int health) {
        if (ignoreFallDamage) return 1000;
        int allowed = Math.min(maxFallDamagePerJump, Math.max(0, health - minHealth));
        return 3.0 + allowed; // damage = ceil(fall - 3)
    }
}
