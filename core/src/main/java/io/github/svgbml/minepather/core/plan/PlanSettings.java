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
    /**
     * Kinds of jump a route may make (MinePather+'s #toggle longjumps, momentum, diagonals, upjumps, tdhh, slime,
     * ladderjumps, waterjumps and thinlandings; see {@link JumpFilter}): gaps of 4 blocks or more, such gaps right after a
     * landing with no run-up, jumps with an offset to the side, jumps up onto a higher block, trapdoor headhitters,
     * bounces off slime, jumps from or onto a ladder or vine, jumps into water, and landings on a fence, wall or pane.
     * All on by default.
     */
    public boolean allowLongJumps = true, allowMomentum = true, allowDiagonals = true, allowUpJumps = true,
            allowTrapdoorHeadHitters = true, allowSlime = true, allowLadderJumps = true, allowWaterJumps = true,
            allowThinLandings = true;
    /** Stay away from lava, fire, cactus, magma and similar blocks. */
    public boolean avoidHazards = true;
    /**
     * Keep away from hostile mobs (MinePather+'s #toggle mobs): they don't block, but each move of the plan that comes
     * within {@link Planner#MOB_RANGE} blocks of one in {@link #mobs} costs {@link Planner#MOB_COST} ticks more. Mobs
     * move every tick, so this is a cost, not a wall.
     */
    public boolean avoidMobs = false;
    /**
     * Jump over fences (MinePather+'s #toggle fencejump, off by default): a jump beside a fence, wall or fence gate goes
     * 0.05 faster up, as with the Jump Over Fences mod. The mod puts this in MoveRules.current (fenceJump), which the
     * physics reads; this is the switch the settings keep.
     */
    public boolean fenceJump = false;
    /**
     * Blocks a route keeps out of besides the hazards (MinePather+'s #toggle portals, powdersnow, cobwebs, water,
     * traps, sculk and crops; see {@link Avoid}): portals, powder snow (unless in leather boots), cobwebs, water,
     * tripwire and non-weighted pressure plates, sculk sensors and shriekers, turtle eggs and falls onto farmland.
     * Portals and powder snow on by default; the rest off, so routes stay as they were.
     */
    public boolean avoidPortals = true, avoidPowderSnow = true, avoidCobwebs = false, avoidWater = false,
            avoidTraps = false, avoidSculk = false, avoidCrops = false;
    /**
     * Sneak along edges a fall from would hurt more than allowed (MinePather+'s #toggle careful, in survival): a move
     * that doesn't jump sneaks on each tick it starts on the ground beside such a drop (Planner.deadlyEdge), so sneaking
     * keeps the player on the edge where the keys or the server's lag would have taken them off it. Slower, but a
     * jump is never sneaked. Nothing changes with {@link #ignoreFallDamage}.
     */
    public boolean careful = false;
    /**
     * Where nothing connects to the goal but through a closed iron door or trapdoor, plan to the lever beside it
     * (MinePather+'s #toggle levers, see {@link Levers}): the plan ends there with Plan.Status.LEVER, and the driver
     * flips the lever and plans again. Off, an iron door is a wall.
     */
    public boolean useLevers = false;
    /**
     * Moves and acts that use what is in the hotbar (MinePather+'s #toggle eat, drink, windcharge, riptide, bucket and
     * pearls; see {@link ItemAct}): eat at 6 food on safe ground, drink a jump boost or speed potion the route needs,
     * throw a wind charge at the feet, launch with a riptide trident, land a drop in placed water, throw an ender pearl.
     * All off here: the client turns them on, and only MinePather+ fills the hotbar, so the public edition plans none.
     */
    public boolean eat = false, drink = false, windCharges = false, riptide = false, bucket = false, pearls = false;
    /** Levers this goto found open nothing (shared, not copied: see {@link DeadEnds#leversBanned}). */
    public java.util.Set<DeadEnds.Lever> deadLevers = java.util.Set.of();
    /** Where the hostile mobs were when the world was copied, {x, y, z} of their feet each; copied by {@link #copy}. */
    public java.util.List<double[]> mobs = java.util.List.of();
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
    /**
     * Cores the search simulates a node's moves on (see Planner); 1 runs it all on the planning thread. The course and
     * the lab keep 1, and so does {@link #cpuTimeBudget}, which counts only the planning thread. The plan is the same
     * for any count.
     */
    public int threads = 1;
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
    /**
     * Where the searches note every move they simulate, with its features and whether it ended on the plan's path
     * (shared, not copied), or null: the lab's {@code course run --dump-moves}, for training the move order.
     */
    public MoveLog moveLog;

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
        s.allowLongJumps = allowLongJumps;
        s.allowMomentum = allowMomentum;
        s.allowDiagonals = allowDiagonals;
        s.allowUpJumps = allowUpJumps;
        s.allowTrapdoorHeadHitters = allowTrapdoorHeadHitters;
        s.allowSlime = allowSlime;
        s.allowLadderJumps = allowLadderJumps;
        s.allowWaterJumps = allowWaterJumps;
        s.allowThinLandings = allowThinLandings;
        s.barriers = barriers;
        s.avoidHazards = avoidHazards;
        s.avoidMobs = avoidMobs;
        s.avoidPortals = avoidPortals;
        s.avoidPowderSnow = avoidPowderSnow;
        s.avoidCobwebs = avoidCobwebs;
        s.avoidWater = avoidWater;
        s.avoidTraps = avoidTraps;
        s.avoidSculk = avoidSculk;
        s.avoidCrops = avoidCrops;
        s.careful = careful;
        s.useLevers = useLevers;
        s.deadLevers = deadLevers;
        s.eat = eat;
        s.drink = drink;
        s.windCharges = windCharges;
        s.riptide = riptide;
        s.bucket = bucket;
        s.pearls = pearls;
        s.fenceJump = fenceJump;
        s.mobs = mobs.stream().map(double[]::clone).toList();
        s.allowSprint = allowSprint;
        s.stopAtGoal = stopAtGoal;
        s.difficulty = difficulty;
        s.timeBudgetMs = timeBudgetMs;
        s.cpuTimeBudget = cpuTimeBudget;
        s.threads = threads;
        s.heuristicWeight = heuristicWeight;
        s.deadEnds = deadEnds;
        s.guides = guides;
        s.coarse = coarse;
        s.memory = memory;
        s.moveLog = moveLog;
        return s;
    }

    /** Highest drop (in blocks) that stays within the damage rules, ignoring soft landings. */
    public double maxSafeDrop(int health) {
        return maxSafeDrop(health, 1.0F);
    }

    /**
     * The same for a player whose fall damage is multiplied by {@code reduction} (PlayerSim.fallReduction: Feather
     * Falling and Protection). With no damage allowed (the default) it stays 3: no armour makes a fall do less than none.
     */
    public double maxSafeDrop(int health, float reduction) {
        if (ignoreFallDamage) return 1000;
        int allowed = Math.min(maxFallDamagePerJump, Math.max(0, health - minHealth));
        // damage = ceil(fall - 3), times the reduction
        return 3.0 + Math.floor(allowed / (double) reduction + 1e-6);
    }
}
