package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.memory.RouteMemory;
import io.github.svgbml.minepather.core.memory.Section;
import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.physics.Mth;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.Blocks;
import io.github.svgbml.minepather.core.world.Trigger;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Backward search from the goal over "places you could stand", ignoring physics.
 * Every stand cell gets an optimistic estimate (in ticks) of how long it takes to reach the goal.
 * The physics search uses it as its heuristic; an infinite distance at the start means no route exists.
 */
final class GuideMap {
    static final byte NONE = 0, GROUND = 1, WATER = 2, CLIMB = 3;
    /** Fastest horizontal speed we plan with (sprint-jumping is ~0.356 blocks/tick). */
    static final double MAX_SPEED = 0.36;
    /** Columns this far around a cell are always looked at; further ones only where the drop allows the reach. */
    static final int REACH = 5;
    /** The furthest any jump can reach, in blocks (a long fall on blue ice). */
    static final int MAX_REACH = 20;

    /**
     * Floor flags per stand cell: a landing that takes the fall (slime, hay, honey, a cobweb), ice, blue ice, and a
     * floor that throws you back up (slime).
     */
    static final byte SOFT = 1, ICE = 2, BLUE_ICE = 4, BOUNCE = 8;
    final byte[] floor;

    // the jump arc: height above take-off after t ticks of a jump, and the furthest horizontal travel by then
    private static final double[] ARC = new double[400];
    static final double[] TRAVEL = new double[400];
    static {
        double y = 0, vy = 0.42;
        for (int t = 1; t < ARC.length; t++) {
            y += vy;
            vy = (vy - 0.08) * 0.98;
            ARC[t] = y;
        }
        // 4.323 blocks flat (landing on tick 12, docs/PARKOUR_JUMPS.md), then each tick a little less: in the air
        // sprint speed settles at about 0.289 blocks/tick
        double v = 0.317;
        TRAVEL[12] = 4.323;
        for (int t = 13; t < TRAVEL.length; t++) {
            TRAVEL[t] = TRAVEL[t - 1] + v;
            v = 0.289 + (v - 0.289) * 0.91;
        }
    }

    /**
     * Furthest jump, block middle to block middle, onto a landing {@code up} blocks higher (negative: lower) with a
     * full run-up on a normal floor. A drop gives more ticks in the air and so more reach.
     */
    double reach(double up) {
        if (!pf.plain) return pf.reach(up);
        return plainReach(up);
    }

    static double plainReach(double up) {
        if (up > 0.6) return 4.3;
        if (up >= 0) return 5.3;
        int t = 12;
        while (t < ARC.length - 1 && ARC[t] > up) t++;
        // landing lower: the travel limits of docs/PARKOUR_JUMPS.md (with the speed of sprint jumps on the run-up), plus
        // the player's width (gap = travel + 0.6) and one block from middle to middle
        return TRAVEL[t] + 1.6;
    }

    /** Sprint-swimming speed in blocks per tick (the physics gives 0.188). */
    static final double SWIM_SPEED = 0.19;

    /** Highest point of a jump above take-off, in blocks. */
    static final double JUMP_PEAK = 1.2523;

    /** The jump and run numbers this map was made with. */
    final JumpProfile pf;

    /**
     * Furthest you get, block middle to block middle, running off an edge at sprint speed (no jump) onto a floor
     * {@code down} blocks lower: the ticks of the fall at about 0.29 blocks/tick, plus the player's width and a block.
     */
    double walkOff(double down) {
        double y = 0, vy = 0;
        int t = 0;
        while (y < down && t < 400) {
            vy = (vy - (pf.key.slowFalling() ? 0.01 : 0.08)) * 0.98;
            y -= vy;
            t++;
        }
        return t * 0.29 * pf.k + 1.6;
    }

    /** Extra reach from the floor you jump off: ice keeps your speed. */
    static double floorBonus(byte f) {
        return (f & BLUE_ICE) != 0 ? 2.0 : (f & ICE) != 0 ? 1.5 : 0;
    }

    /**
     * dropFor per squared horizontal distance in whole blocks, with the best floor bonus in the area: with no ice
     * around, the columns to look at for each cell are half as many.
     */
    private final double[] dropFor = new double[MAX_REACH * MAX_REACH + 1];
    /** The largest {@link #floorBonus} of any stand cell in the area. */
    private double bonus;

    /**
     * The smallest drop that gives a reach of hd with a floor bonus, 0 if none is needed. A diagonal jump counts the
     * gap between the blocks, so its middles may be up to {@link #DIAGONAL} further apart than the reach.
     */
    double dropFor(double hd, double bonus) {
        if (reach(0) + bonus + DIAGONAL >= hd) return 0;
        if (!pf.plain) {
            int t = pf.landing(0);
            while (t < pf.arc.length - 1 && pf.travel(t) + 1.6 + bonus + DIAGONAL < hd) t++;
            return Math.max(0, -pf.arc[t - 1]);
        }
        int t = 12;
        while (t < ARC.length - 1 && TRAVEL[t] + 1.6 + bonus + DIAGONAL < hd) t++;
        return Math.max(0, -ARC[t - 1]);
    }

    static final double DIAGONAL = Math.sqrt(2) - 1 + 0.01;
    /** Highest rise that still has the flat reach (see plainReach). */
    static final double FLAT_RISE = 0.6;

    final int x0, y0, z0, sx, sy, sz;
    /** Where one can stand, and the room checks between cells: the blocks' half of the map. */
    final StandCells cells;
    /** Per column (x, z): the local y of every stand cell in it (StandCells.columns). */
    private final int[][] columns;
    private static final int TILE = StandCells.TILE;
    private final int tx, tz;
    /** Highest stand height per 4x4 tile of columns (StandCells.tileTop). */
    private final float[] tileTop;
    /** The rough map of the wider area that rates the ways out of this one, or null. */
    final CoarseMap coarse;
    /** The ways out when the goal lies outside (see search), each true where it was rated. */
    private boolean[] exitCell;
    /** Cells near a goal nothing connects to, seeded as ends (see CoarseMap.approaches); null for none. */
    private java.util.BitSet nearEnd;
    final float[] stand;   // feet height of the cell, NaN if you can't stand there
    final byte[] kind;
    final float[] dist;    // ticks to goal, +inf if unreachable
    final int[] next;      // the cell after this one on the shortest route, -1 at the goal
    final boolean[] bent;  // the way to next goes around the end of a wall (a neo): only a turn in the air makes it
    /** Set by pathClear: the last clear path it found goes around a wall. */
    private boolean lastBent;
    /** Extra ticks for a neo: it's harder than the straight jump of the same length. */
    static final double NEO_COST = 10;
    /** The teleports this map counts as a way to the goal (see search); the planner takes no others. */
    final java.util.Set<Trigger> usable = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    /** Ticks a trigger is counted as: pressing a button, a moment on the plate. */
    static final float PORTAL_COST = 2;
    final float[] solidLo, solidHi; // lowest/highest collision height inside each cell (local 0..1.5), NaN if empty
    final double maxDrop;
    /** The effect levels it was made for. */
    final int jumpBoost, speed;
    /** Ticks a unit of {@link Hardness} costs; 0 to judge by time alone. */
    final double hardCost;
    /** Whether hazard cells are left out (see mark). */
    final boolean avoidHazards;
    /** Whether a jump may go round the end of a wall, and round a corner (see pathClear). */
    final boolean neos, airTurns;
    private final World w;
    private final java.util.Set<DeadEnds.Step> deadEnds;
    int standCells;

    GuideMap(World w, int[] bounds, Goal goal, double maxDrop, java.util.Set<DeadEnds.Step> deadEnds) {
        this(w, bounds, goal, maxDrop, deadEnds, 0, 0);
    }

    /** With the player's jump boost and speed levels, which change how far and high they get. */
    GuideMap(World w, int[] bounds, Goal goal, double maxDrop, java.util.Set<DeadEnds.Step> deadEnds, int jumpBoost, int speed) {
        this(w, bounds, goal, maxDrop, deadEnds, jumpBoost, speed, null);
    }

    /**
     * With a rough map of a larger area: when the goal lies outside this one, its edge cells are rated by how far the
     * rough map says the goal is from there, on every side, instead of by the straight line on the goal's sides.
     */
    GuideMap(World w, int[] bounds, Goal goal, double maxDrop, java.util.Set<DeadEnds.Step> deadEnds, int jumpBoost, int speed,
             CoarseMap coarse) {
        this(w, bounds, goal, maxDrop, deadEnds, jumpBoost, speed, coarse, 0);
    }

    /**
     * With the ticks one unit of {@link Hardness} costs (PlanSettings.hardnessCost): each jump is charged the least the
     * planner will charge for it, so the guide leads the search the easier way too.
     */
    GuideMap(World w, int[] bounds, Goal goal, double maxDrop, java.util.Set<DeadEnds.Step> deadEnds, int jumpBoost, int speed,
             CoarseMap coarse, double hardCost) {
        this(w, bounds, goal, maxDrop, deadEnds, jumpBoost, speed, coarse, hardCost, true);
    }

    /** With whether the planner keeps the body out of hazards (PlanSettings.avoidHazards): off, they are floors like any. */
    GuideMap(World w, int[] bounds, Goal goal, double maxDrop, java.util.Set<DeadEnds.Step> deadEnds, int jumpBoost, int speed,
             CoarseMap coarse, double hardCost, boolean avoidHazards) {
        this(w, bounds, goal, maxDrop, deadEnds, jumpBoost, speed, coarse, hardCost, avoidHazards, null);
    }

    /**
     * With the route memory of this world (null for none): the remembered sections that lead toward the goal make
     * their blocks cheaper (see {@link #applicable}), so the search prefers a way that worked before. Every jump on
     * them is still found and checked by the physics.
     */
    GuideMap(World w, int[] bounds, Goal goal, double maxDrop, java.util.Set<DeadEnds.Step> deadEnds, int jumpBoost, int speed,
             CoarseMap coarse, double hardCost, boolean avoidHazards, RouteMemory memory) {
        this(w, bounds, goal, maxDrop, deadEnds, JumpProfile.of(jumpBoost, speed), coarse, hardCost, avoidHazards, memory);
    }

    /** For a player with these effects ({@link JumpProfile#of(PlayerSim)}). */
    GuideMap(World w, int[] bounds, Goal goal, double maxDrop, java.util.Set<DeadEnds.Step> deadEnds, JumpProfile pf,
             CoarseMap coarse, double hardCost, boolean avoidHazards, RouteMemory memory) {
        this(w, bounds, goal, maxDrop, deadEnds, pf, coarse, hardCost, avoidHazards, memory, true, true);
    }

    /**
     * With whether jumps may go round the end of a wall (neos) and round a corner (turns in the air; see pathClear),
     * as PlanSettings allows.
     */
    GuideMap(World w, int[] bounds, Goal goal, double maxDrop, java.util.Set<DeadEnds.Step> deadEnds, JumpProfile pf,
             CoarseMap coarse, double hardCost, boolean avoidHazards, RouteMemory memory, boolean neos, boolean airTurns) {
        this(new StandCells(w, bounds, avoidHazards), goal, maxDrop, deadEnds, pf, coarse, hardCost, memory, neos, airTurns);
    }

    /** On stand cells already found ({@link StandCells}, kept by GuideCache while the blocks and the area stay the same). */
    GuideMap(StandCells found, Goal goal, double maxDrop, java.util.Set<DeadEnds.Step> deadEnds, int jumpBoost, int speed,
             CoarseMap coarse, double hardCost) {
        this(found, goal, maxDrop, deadEnds, JumpProfile.of(jumpBoost, speed), coarse, hardCost, null);
    }

    GuideMap(StandCells found, Goal goal, double maxDrop, java.util.Set<DeadEnds.Step> deadEnds, JumpProfile pf,
             CoarseMap coarse, double hardCost, RouteMemory memory) {
        this(found, goal, maxDrop, deadEnds, pf, coarse, hardCost, memory, true, true);
    }

    GuideMap(StandCells found, Goal goal, double maxDrop, java.util.Set<DeadEnds.Step> deadEnds, JumpProfile pf,
             CoarseMap coarse, double hardCost, RouteMemory memory, boolean neos, boolean airTurns) {
        this.neos = neos;
        this.airTurns = airTurns;
        StandCells c = found.forGoal(goal);
        this.cells = c;
        this.avoidHazards = c.avoidHazards;
        this.memory = memory;
        this.hardCost = hardCost;
        this.coarse = coarse;
        this.pf = pf;
        this.jumpBoost = pf.jumpBoost();
        this.speed = pf.speed();
        this.x0 = c.x0;
        this.y0 = c.y0;
        this.z0 = c.z0;
        this.sx = c.sx;
        this.sy = c.sy;
        this.sz = c.sz;
        this.maxDrop = maxDrop;
        this.deadEnds = deadEnds;
        this.w = c.w;
        int n = sx * sy * sz;
        stand = c.stand;
        kind = c.kind;
        floor = c.floor;
        solidLo = c.solidLo;
        solidHi = c.solidHi;
        standCells = c.standCells;
        columns = c.columns;
        tileTop = c.tileTop;
        tx = c.tx;
        tz = c.tz;
        dist = new float[n];
        next = new int[n];
        bent = new boolean[n];
        Arrays.fill(next, -1);
        Arrays.fill(dist, Float.POSITIVE_INFINITY);
        for (int i = 0; i < n; i++) if (kind[i] != NONE) bonus = Math.max(bonus, floorBonus(floor[i]));
        // negative: no drop needed, the landing may even be that much higher (reach stays the flat one up to a
        // 0.6 rise; a lily pad 4+1 diagonal was skipped as a far column that needs a drop)
        for (int d2 = 0; d2 < dropFor.length; d2++) {
            dropFor[d2] = dropFor(Math.sqrt(d2), bonus);
            if (dropFor[d2] == 0 && reach(FLAT_RISE) + bonus + DIAGONAL >= Math.sqrt(d2)) dropFor[d2] = -FLAT_RISE;
        }
        findBounces();
        search(goal);
        if (memory != null && !memory.isEmpty()) {
            applied = applicable();
            if (!applied.isEmpty()) {
                // search again with the sections' blocks cheaper; the plain distances still say which apply
                plainDist = dist.clone();
                cheap = new float[n];
                Arrays.fill(cheap, 1);
                for (Section sec : applied) {
                    float f = sec.kind() == Section.Kind.UP_CLIMB ? UP_CLIMB_COST : LIGHT_COST;
                    for (Section.Pos q : sec.at()) {
                        int i = cellNear(q);
                        if (i >= 0) cheap[i] = Math.min(cheap[i], f);
                    }
                }
                Arrays.fill(dist, Float.POSITIVE_INFINITY);
                Arrays.fill(next, -1);
                Arrays.fill(bent, false);
                usable.clear();
                exitCell = null;
                nearEnd = null;
                search(goal);
            }
            memory.noteApplied(new Section.Pos(goal.x(), goal.y(), goal.z()), applied);
        }
    }

    /**
     * What a step between the blocks of a remembered section costs, as a share of the usual: up-climbs strongly,
     * across-climbs and platforms lightly, ground not at all. Tuning values (docs/LAB_LOG.md).
     */
    static final float UP_CLIMB_COST = 0.5f, LIGHT_COST = 0.8f;

    /** The route memory this map was made with, or null. */
    final RouteMemory memory;
    /** The remembered sections that made it cheaper (see {@link #applicable}); empty for none. */
    List<Section> applied = List.of();
    /** Per cell the share of the usual cost a step from it costs (1 for most), or null without sections. */
    private float[] cheap;
    /** The distances before the sections made anything cheaper, or null when none did (then dist holds them). */
    private float[] plainDist;

    /**
     * The sections of the memory that apply to this map's goal: inside the area, not ground, and ending closer to
     * the goal than they start, by this map's own distances without any discount. A section with a position that
     * is no longer standable (a cut-down tree) is stale: it is dropped from the memory.
     */
    List<Section> applicable() {
        float[] d = plainDist != null ? plainDist : dist;
        List<Section> out = new ArrayList<>();
        for (Section sec : memory.sections()) {
            Section.Pos a = sec.start(), b = sec.end();
            if (cells.idx(a.x(), a.y(), a.z()) < 0 || cells.idx(b.x(), b.y(), b.z()) < 0) continue;
            if (stale(sec)) {
                memory.drop(sec);
                continue;
            }
            if (sec.kind() == Section.Kind.GROUND) continue;
            if (d[cellNear(b)] < d[cellNear(a)]) out.add(sec);
        }
        return out;
    }

    /** A position of the section inside the area has no stand cell left a block around it. */
    private boolean stale(Section sec) {
        for (Section.Pos q : sec.at())
            if (cells.idx(q.x(), q.y(), q.z()) >= 0 && cellNear(q) < 0) return true;
        return false;
    }

    /**
     * The stand cell of a remembered position (the block the feet were in): its own, else one a block around it,
     * as standing on an edge leaves the feet over the next column. -1 when there is none.
     */
    private int cellNear(Section.Pos q) {
        int i = cells.idx(q.x(), q.y(), q.z());
        if (i >= 0 && kind[i] != NONE) return i;
        for (int dy : new int[]{0, -1, 1})
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) {
                    int j = cells.idx(q.x() + dx, q.y() + dy, q.z() + dz);
                    if (j >= 0 && kind[j] != NONE) return j;
                }
        return -1;
    }

    /** How far down a landing in cell i may be from where you jump: any height onto water, slime or a soft landing. */
    private double allowedDrop(int i) {
        return kind[i] == WATER || (floor[i] & (SOFT | BOUNCE)) != 0 ? 384 : Math.min(maxDrop, 64);
    }

    /** Per stand cell on slime, how high a bounce off it can take you (null when the area has no slime). */
    private float[] bounce;
    /** The highest bounce in the area: how far below a cell the search looks for slime that reaches it. */
    private double maxBounce;
    /** Floors up to this far around a slime cell, sideways, count as places to drop onto it from, if a jump off them falling that far carries you there. */
    static final int BOUNCE_FROM = 24;

    /**
     * Slime throws you back up about as high as you fell. The guide doesn't know where you come from, so it takes the
     * highest floor a jump could fall from onto the slime as the fall and lets a bounce reach what that fall gives back.
     */
    private void findBounces() {
        for (int i = 0; i < stand.length; i++) {
            if (kind[i] != GROUND || (floor[i] & BOUNCE) == 0) continue;
            if (bounce == null) bounce = new float[stand.length];
            int ix = i / (sy * sz), iz = i % sz;
            double top = stand[i];
            for (int x = Math.max(0, ix - BOUNCE_FROM); x <= Math.min(sx - 1, ix + BOUNCE_FROM); x++)
                for (int z = Math.max(0, iz - BOUNCE_FROM); z <= Math.min(sz - 1, iz + BOUNCE_FROM); z++)
                    for (int y : columns[x * sz + z]) {
                        double h = stand[(x * sy + y) * sz + z];
                        if (h > top && Math.hypot(x - ix, z - iz) <= Math.max(2, reach(stand[i] - h))) top = h;
                    }
            bounce[i] = (float) bounceApex(Math.min(top - stand[i] + pf.peak, 64));
            maxBounce = Math.max(maxBounce, bounce[i]);
        }
    }

    private double bounceOf(int i) {
        return bounce == null ? 0 : bounce[i];
    }

    /**
     * Furthest a bounce rising {@code apex} blocks carries you sideways, block middle to block middle, to a landing
     * {@code up} blocks above the slime: the travel of a jump that stays as long in the air.
     */
    double bounceReach(double apex, double up) {
        double vy = 0, y = 0;
        while (-y < apex) { // the fall that gives this bounce, so its take-off speed
            vy = (vy - 0.08) * 0.98;
            y += vy;
        }
        vy = -vy;
        y = 0;
        int t = 0;
        while (t < TRAVEL.length - 1 && (vy > 0 || y > up)) {
            y += vy;
            vy = (vy - 0.08) * 0.98;
            t++;
        }
        return (t >= 12 ? TRAVEL[t] : TRAVEL[12] * t / 12) * pf.k + 1.6;
    }

    /** Height a slime bounce rises after a fall of {@code fall} blocks: the landing speed turned upward. */
    static double bounceApex(double fall) {
        double y = 0, vy = 0;
        while (y < fall) {
            vy = (vy - 0.08) * 0.98;
            y -= vy;
        }
        double up = 0;
        vy = -vy;
        while (vy > 0) {
            up += vy;
            vy = (vy - 0.08) * 0.98;
        }
        return up;
    }

    private void search(Goal goal) {
        LongHeap open = new LongHeap();
        // the goal cell itself, plus a cell below it (goal given as the block you stand on)
        for (int gy : new int[]{goal.y(), goal.y() - 1, goal.y() + 1}) {
            int g = cells.idx(goal.x(), gy, goal.z());
            if (g >= 0 && kind[g] != NONE) {
                dist[g] = 0;
                open.add(entry(g, 0));
                break;
            }
        }
        // with the goal cut off (CoarseMap.approaches), the ways out and the floors near the goal are seeded only
        // after the search from the goal itself, for the cells it doesn't reach
        List<Integer> later = new ArrayList<>();
        List<Float> laterVals = new ArrayList<>();
        List<Boolean> laterNear = new ArrayList<>();
        if (coarse != null && (cells.idx(goal.x(), goal.y(), goal.z()) < 0 || coarse.viaEdges())) {
            // goal outside the area: the rough map says how far it is from each stand cell on the edge, on any side;
            // also with the goal inside when the rough map found the way to it leads out of its area first
            exitCell = new boolean[stand.length];
            for (int ix = 0; ix < sx; ix++)
                for (int iz = 0; iz < sz; iz++) {
                    if (ix != 0 && iz != 0 && ix != sx - 1 && iz != sz - 1) continue;
                    for (int iy : columns[ix * sz + iz]) {
                        int i = (ix * sy + iy) * sz + iz;
                        double d = coarse.dist(ix + x0, stand[i], iz + z0);
                        if (d == Double.POSITIVE_INFINITY) continue;
                        exitCell[i] = true;
                        if (coarse.approaches()) {
                            // a way out next to floors near the goal: both only where the goal itself isn't reached
                            later.add(i);
                            laterVals.add((float) d);
                            laterNear.add(false);
                            continue;
                        }
                        // never above what a cell has already (the goal itself on the edge, seeded at 0)
                        if (d < dist[i]) {
                            dist[i] = (float) d;
                            open.add(entry(i, dist[i]));
                        }
                    }
                }
        }
        if (coarse != null && coarse.approaches()) {
            // the rough map found the goal cut off and leads to the floors near it instead: the same here, so the
            // two agree on where to go, but only from where this finds no way to the goal (a long way round, which
            // the rough map didn't see, still counts and beats getting near)
            int r = CoarseMap.NEAR;
            for (int ix = Math.max(0, goal.x() - x0 - r); ix <= Math.min(sx - 1, goal.x() - x0 + r); ix++)
                for (int iz = Math.max(0, goal.z() - z0 - r); iz <= Math.min(sz - 1, goal.z() - z0 + r); iz++)
                    for (int iy : columns[ix * sz + iz]) {
                        int i = (ix * sy + iy) * sz + iz;
                        double d = CoarseMap.near(goal.x() - (ix + x0), goal.y() - stand[i], goal.z() - (iz + z0));
                        if (d == Double.POSITIVE_INFINITY) continue;
                        // only after the way to the goal itself is known: seeded then where it doesn't reach (below)
                        later.add(i);
                        laterVals.add((float) d);
                        laterNear.add(true);
                    }
        }
        if (cells.idx(goal.x(), goal.y(), goal.z()) < 0 && exitCell == null) {
            // goal outside the area: every stand cell on the edge is an exit, rated by straight-line distance
            for (int ix = 0; ix < sx; ix++)
                for (int iz = 0; iz < sz; iz++) {
                    if (!exit(goal, ix, iz)) continue;
                    for (int iy = 0; iy < sy; iy++) {
                        int i = (ix * sy + iy) * sz + iz;
                        if (kind[i] == NONE) continue;
                        double dx = goal.x() - (ix + x0), dy = goal.y() - stand[i], dz = goal.z() - (iz + z0);
                        dist[i] = (float) (Math.sqrt(dx * dx + dz * dz) / pf.maxSpeed + Math.abs(dy) * 2);
                        open.add(entry(i, dist[i]));
                    }
                }
        }
        // a teleport: its trigger cells are one step from where it puts you. Out of the area, that's rated like an
        // exit (as h rates a player standing there). A trigger that gives more speed or jump boost than you have is
        // rated the same from where it is: the next plan is made with the effect, so it may join what this can't
        java.util.Map<Integer, List<Integer>> portals = new java.util.HashMap<>();
        for (Trigger t : w.triggers) {
            boolean boost = t.to() == null && t.boosts(speed, jumpBoost, pf.key.slowFalling(), pf.key.levitation());
            if (t.to() == null && !boost) continue;
            List<Integer> from = new ArrayList<>();
            for (int x = t.x1(); x <= t.x2(); x++)
                for (int y = t.y1(); y <= t.y2(); y++)
                    for (int z = t.z1(); z <= t.z2(); z++) {
                        int i = cells.idx(x, y, z);
                        if (i >= 0 && kind[i] == GROUND && Math.floor(stand[i] + 1e-3) == y
                                && t.picks(x + 0.5, stand[i], z + 0.5, new Box(x + 0.2, stand[i], z + 0.2, x + 0.8, stand[i] + 1.8, z + 0.8)))
                            from.add(i);
                    }
            if (from.isEmpty()) continue;
            double[] at = boost ? new double[]{(t.x1() + t.x2() + 1) / 2.0, t.y1(), (t.z1() + t.z2() + 1) / 2.0} : t.to();
            // a teleport counts only if it lands you nearer the goal than its button is, and one out of the area
            // (where nothing is known about the way on) only if much nearer: a map's back-to-the-lobby button
            // doesn't, though the hopeful sketch may find a way on from the lobby
            double bx = (t.x1() + t.x2() + 1) / 2.0 - goal.x() - 0.5, by = t.y1() - goal.y(), bz = (t.z1() + t.z2() + 1) / 2.0 - goal.z() - 0.5;
            double ax = at[0] - goal.x() - 0.5, ay = at[1] - goal.y(), az = at[2] - goal.z() - 0.5;
            double near = (ax * ax + ay * ay + az * az) / (bx * bx + by * by + bz * bz + 1e-9);
            if (!boost && near >= 1) continue;
            int to = -1;
            for (int dy : new int[]{0, -1}) {
                int i = boost ? -1 : cells.idx((int) Math.floor(at[0]), (int) Math.floor(at[1]) + dy, (int) Math.floor(at[2]));
                if (to < 0 && i >= 0 && kind[i] != NONE) to = i;
            }
            if (to >= 0) {
                portals.computeIfAbsent(to, k -> new ArrayList<>()).addAll(from);
                usable.add(t);
                continue;
            }
            if (!boost && near > 0.25) continue;
            if (!boost) usable.add(t);
            double dx = goal.x() + 0.5 - at[0], dz = goal.z() + 0.5 - at[2];
            float d = (float) (Math.sqrt(dx * dx + dz * dz) / pf.maxSpeed + 40 + PORTAL_COST);
            for (int i : from)
                if (d < dist[i]) {
                    dist[i] = d;
                    open.add(entry(i, d));
                }
        }
        // the loop below reads a few facts of each stand cell over and over, and the full arrays are mostly empty
        // air: keep those facts, one slot per stand cell in column order, in arrays small enough to stay in the cache
        int cols = sx * sz;
        colStart = new int[cols + 1];
        for (int c = 0; c < cols; c++) colStart[c + 1] = colStart[c] + columns[c].length;
        int m = colStart[cols];
        slotY = new short[m];
        int[] cell = new int[m];
        float[] cstand = new float[m], cdist = new float[m], cbounce = bounce == null ? null : new float[m];
        float[] ccheap = cheap == null ? null : new float[m];
        byte[] ckind = new byte[m], cfloor = new byte[m];
        slotStand = cstand;
        slotKind = ckind;
        for (int c = 0; c < cols; c++)
            for (int j = 0, k = colStart[c]; j < columns[c].length; j++, k++) {
                int i = (c / sz * sy + columns[c][j]) * sz + c % sz;
                slotY[k] = (short) columns[c][j];
                cell[k] = i;
                cstand[k] = stand[i];
                cdist[k] = dist[i];
                ckind[k] = kind[i];
                cfloor[k] = floor[i];
                if (cbounce != null) cbounce[k] = bounce[i];
                if (ccheap != null) ccheap[k] = cheap[i];
            }
        // the highest distance among a column's stand cells (+inf while one is unreached): a taken cell has its final
        // distance, never above where the search is now, and no step is cheaper than the straight run, so a column
        // where even that run can't beat the highest is skipped whole. Likewise a tile, by its highest column (kept
        // exact only where it matters: it's an upper bound, so a stale one just skips less).
        float[] colMax = new float[cols], tileMax = new float[tx * tz];
        Arrays.fill(tileMax, Float.NEGATIVE_INFINITY);
        for (int c = 0; c < cols; c++) {
            colMax[c] = columnMax(c, cdist);
            int t = c / sz / TILE * tz + c % sz / TILE;
            tileMax[t] = Math.max(tileMax[t], colMax[c]);
        }
        // with remembered sections, the cheapest share of a step in each column and tile: the bounds below scale by it
        float[] colCheap = null, tileCheap = null;
        if (ccheap != null) {
            colCheap = new float[cols];
            tileCheap = new float[tx * tz];
            Arrays.fill(colCheap, 1);
            Arrays.fill(tileCheap, 1);
            for (int c = 0; c < cols; c++) {
                for (int k = colStart[c]; k < colStart[c + 1]; k++) colCheap[c] = Math.min(colCheap[c], ccheap[k]);
                int t = c / sz / TILE * tz + c % sz / TILE;
                tileCheap[t] = Math.min(tileCheap[t], colCheap[c]);
            }
        }
        double[] runTime = new double[SQRT.length];
        for (int d2 = 0; d2 < runTime.length; d2++) runTime[d2] = SQRT[d2] / pf.maxSpeed;
        boolean noDeadEnds = deadEnds.isEmpty();
        // from here a cell is in the queue once, at its best distance, instead of once per improvement: the order the
        // cells come out in (nearest first, ties by cell number) is the same, the stale entries were skipped anyway
        SlotHeap queue = new SlotHeap(m);
        while (!open.isEmpty()) {
            long first = open.poll();
            int k = slotOf((int) first);
            if (Float.intBitsToFloat((int) (first >>> 32)) <= cdist[k]) queue.push(k, first);
        }
        boolean[] connected = null;
        for (int phase = 0; phase < 2; phase++) {
            if (phase == 1) {
                // the floors near a goal nothing connects to, as ends for the cells the goal doesn't reach; those it
                // does keep their way to it
                if (later.isEmpty()) break;
                connected = new boolean[m];
                for (int k = 0; k < m; k++) connected[k] = cdist[k] != Float.POSITIVE_INFINITY;
                for (int j = 0; j < later.size(); j++) {
                    int i = later.get(j), k = slotOf(i);
                    if (connected[k] || laterVals.get(j) >= cdist[k]) continue;
                    cdist[k] = laterVals.get(j);
                    lowered(i / (sy * sz) * sz + i % sz, cdist, colMax, tileMax);
                    next[i] = -1;
                    if (laterNear.get(j)) {
                        if (nearEnd == null) nearEnd = new java.util.BitSet(stand.length);
                        nearEnd.set(i);
                    } else if (nearEnd != null) nearEnd.clear(i);
                    queue.push(k, entry(i, cdist[k]));
                }
            }
            while (!queue.isEmpty()) {
                int bk = queue.poll();
                int bi = cell[bk];
                float bd = Float.intBitsToFloat((int) (queue.key(bk) >>> 32));
                List<Integer> into = portals.isEmpty() ? null : portals.get(bi);
                if (into != null)
                    for (int ai : into) {
                        int ak = slotOf(ai);
                        if (connected != null && connected[ak]) continue;
                        if (bd + PORTAL_COST < cdist[ak]) {
                            cdist[ak] = bd + PORTAL_COST;
                            lowered(ai / (sy * sz) * sz + ai % sz, cdist, colMax, tileMax);
                            next[ai] = -1; // the route goes on from elsewhere: nothing to steer by here
                            queue.push(ak, entry(ai, cdist[ak]));
                        }
                    }
                int bx = bi / (sy * sz) + x0, by = (bi / sz) % sy + y0, bz = bi % sz + z0;
                float bh = cstand[bk];
                // a ban covers a landing within 2 blocks of its own: most cells are near none, and skip the checks
                boolean banned = !noDeadEnds && nearBan(bx, by, bz);
                double drop = allowedDrop(bi);
                int lowY = by - 2 - (int) Math.ceil(maxBounce) - (int) Math.ceil(pf.peak - JUMP_PEAK), highY = by + (int) Math.ceil(drop) + 2;
                // far columns only count where a drop of that much gives the reach
                int r = Math.min(MAX_REACH, (int) Math.ceil(reach(-drop) + bonus + DIAGONAL));
                int bix = bx - x0, biz = bz - z0;
                double climbLimit = pf.peak + 1.0577;
                byte bkind = ckind[bk];
                for (int ti = Math.max(0, (bix - r) / TILE); ti <= Math.min(tx - 1, (bix + r) / TILE); ti++)
                    for (int tk = Math.max(0, (biz - r) / TILE); tk <= Math.min(tz - 1, (biz + r) / TILE); tk++) {
                        // nearest column of the tile to b: past REACH a jump needs a drop (or a bounce, which falls from
                        // its top), so a tile whose highest floor is too low for even that is skipped without looking at its columns
                        int nx = Math.max(ti * TILE - bix, Math.max(0, bix - (ti * TILE + TILE - 1)));
                        int nz = Math.max(tk * TILE - biz, Math.max(0, biz - (tk * TILE + TILE - 1)));
                        int nd2 = nx * nx + nz * nz;
                        if (nd2 > r * r) continue;
                        if (bd + runTime[nd2] * (tileCheap == null ? 1 : tileCheap[ti * tz + tk]) >= tileMax[ti * tz + tk]) continue;
                        if (nd2 > REACH * REACH && tileTop[ti * tz + tk] + maxBounce < bh + dropFor[nd2]) continue;
                        for (int ix = ti * TILE; ix < Math.min(sx, ti * TILE + TILE); ix++)
                            for (int iz = tk * TILE; iz < Math.min(sz, tk * TILE + TILE); iz++) {
                                int c = ix * sz + iz, from = colStart[c], to = colStart[c + 1];
                                int ax = ix + x0, az = iz + z0;
                                int d2 = (ax - bx) * (ax - bx) + (az - bz) * (az - bz);
                                if (d2 > r * r) continue;
                                // no cost is below the straight run at top speed (plus the climb)
                                double run = runTime[d2];
                                if (bd + run * (colCheap == null ? 1 : colCheap[c]) >= colMax[c]) continue;
                                if (d2 > REACH * REACH && cstand[to - 1] + maxBounce < bh + dropFor[d2]) continue;
                                double far = d2 > REACH * REACH ? dropFor[d2] : 0;
                                for (int k = from; k < to; k++) {
                                    if (slotY[k] < lowY - y0 || slotY[k] > highY - y0) continue;
                                    if (k == bk || connected != null && connected[k]) continue;
                                    // quick rejects that cost() would make anyway, after much more work: too high to reach,
                                    // a drop over the limit, or too low for a jump this long
                                    float ah = cstand[k];
                                    double bounceA = cbounce == null ? 0 : cbounce[k];
                                    if (bh - ah > climbLimit + bounceA || (d2 > 2 && ah - bh > drop) || (far > 0 && ah + bounceA - bh < far)) continue;
                                    // where even that can't beat what a already has, skip the path checks; the result is the same
                                    double lb = run + Math.max(bh - ah, 0) * 2;
                                    // a step between two blocks of remembered sections costs a share of the usual
                                    double f = ccheap == null ? 1 : Math.max(ccheap[k], ccheap[bk]);
                                    if (bd + lb * f >= cdist[k]) continue;
                                    if (banned && dead(cell[k], bi)) continue;
                                    double cst = f == 1 ? cost(ax, az, ah, ckind[k], cfloor[k], bx, bz, bh, bkind, drop, bounceA, bd, cdist[k])
                                            : cost(ax, az, ah, ckind[k], cfloor[k], bx, bz, bh, bkind, drop, bounceA, 0, (float) ((cdist[k] - bd) / f));
                                    if (cst < 0) continue;
                                    float nd = (float) (bd + cst * f);
                                    if (nd < cdist[k]) {
                                        cdist[k] = nd;
                                        lowered(c, cdist, colMax, tileMax);
                                        next[cell[k]] = bi;
                                        bent[cell[k]] = lastBent;
                                        queue.push(k, entry(cell[k], nd));
                                    }
                                }
                            }
                    }
            }
        }
        for (int k = 0; k < m; k++) dist[cell[k]] = cdist[k];
    }

    /** Column c's distances went down: update its highest, and its tile's if it held that. */
    private void lowered(int c, float[] cdist, float[] colMax, float[] tileMax) {
        int t = c / sz / TILE * tz + c % sz / TILE;
        float was = colMax[c];
        colMax[c] = columnMax(c, cdist);
        if (was != tileMax[t]) return;
        float hi = Float.NEGATIVE_INFINITY;
        for (int ix = t / tz * TILE; ix < Math.min(sx, t / tz * TILE + TILE); ix++)
            for (int iz = t % tz * TILE; iz < Math.min(sz, t % tz * TILE + TILE); iz++) hi = Math.max(hi, colMax[ix * sz + iz]);
        tileMax[t] = hi;
    }

    /** The highest of the distances of column c's slots. */
    private float columnMax(int c, float[] cdist) {
        float hi = Float.NEGATIVE_INFINITY;
        for (int k = colStart[c]; k < colStart[c + 1]; k++) hi = Math.max(hi, cdist[k]);
        return hi;
    }

    /** First slot of each column in the compact arrays of search, and the stand height (local y) of each slot. */
    private int[] colStart;
    private short[] slotY;
    private float[] slotStand;
    private byte[] slotKind;

    /** The slot of stand cell i (a full-array index) in search's compact arrays. */
    private int slotOf(int i) {
        int c = i / (sy * sz) * sz + i % sz, y = (i / sz) % sy, k = colStart[c];
        while (slotY[k] != y) k++;
        return k;
    }

    private static final double[][] HYPOT = new double[MAX_REACH + 1][MAX_REACH + 1];
    static {
        for (int i = 0; i <= MAX_REACH; i++)
            for (int j = 0; j <= MAX_REACH; j++) HYPOT[i][j] = Math.hypot(i, j);
    }

    /** Math.hypot of whole numbers, from a table where it has one. */
    private static double hypot(int a, int b) {
        return a <= MAX_REACH && b <= MAX_REACH ? HYPOT[a][b] : Math.hypot(a, b);
    }

    private static final double[] SQRT = new double[2 * MAX_REACH * MAX_REACH + 1];
    static {
        for (int i = 0; i < SQRT.length; i++) SQRT[i] = Math.sqrt(i);
    }

    /** A heap entry: distance in the high half (a non-negative float's bits sort like the float), cell in the low. */
    static long entry(int cell, float d) {
        return (long) Float.floatToIntBits(d) << 32 | (cell & 0xffffffffL);
    }

    /** Binary min-heap of slots by a long key each, a slot in it at most once: pushing one that's in it lowers its key. */
    static final class SlotHeap {
        private final long[] key;
        private final int[] heap, pos;
        private int n;

        SlotHeap(int slots) {
            key = new long[slots];
            heap = new int[slots];
            pos = new int[slots];
            Arrays.fill(pos, -1);
        }

        boolean isEmpty() {
            return n == 0;
        }

        long key(int slot) {
            return key[slot];
        }

        void push(int slot, long v) {
            int i = pos[slot];
            if (i < 0) i = n++;
            else if (v >= key[slot]) return;
            key[slot] = v;
            while (i > 0) {
                int p = (i - 1) >>> 1;
                if (key[heap[p]] <= v) break;
                heap[i] = heap[p];
                pos[heap[i]] = i;
                i = p;
            }
            heap[i] = slot;
            pos[slot] = i;
        }

        int poll() {
            int top = heap[0], last = heap[--n];
            pos[top] = -1;
            if (n > 0) {
                long v = key[last];
                int i = 0;
                while (true) {
                    int c = 2 * i + 1;
                    if (c >= n) break;
                    if (c + 1 < n && key[heap[c + 1]] < key[heap[c]]) c++;
                    if (key[heap[c]] >= v) break;
                    heap[i] = heap[c];
                    pos[heap[i]] = i;
                    i = c;
                }
                heap[i] = last;
                pos[last] = i;
            }
            return top;
        }
    }

    /** Binary min-heap of longs: Dijkstra's queue without an object per entry. */
    static final class LongHeap {
        private long[] a = new long[1024];
        private int n;

        boolean isEmpty() {
            return n == 0;
        }

        void add(long v) {
            if (n == a.length) a = Arrays.copyOf(a, n * 2);
            int i = n++;
            while (i > 0) {
                int p = (i - 1) >>> 1;
                if (a[p] <= v) break;
                a[i] = a[p];
                i = p;
            }
            a[i] = v;
        }

        long poll() {
            long top = a[0], v = a[--n];
            int i = 0;
            while (true) {
                int c = 2 * i + 1;
                if (c >= n) break;
                if (c + 1 < n && a[c + 1] < a[c]) c++;
                if (a[c] >= v) break;
                a[i] = a[c];
                i = c;
            }
            if (n > 0) a[i] = v;
            return top;
        }
    }

    /**
     * Optimistic cost in ticks to get from stand cell a to stand cell b, or -1 if it looks impossible; {@code bounce} is
     * how high slime under a can throw you (0 without slime). The caller only takes a cost with {@code (float) (bd + c)
     * < cur}, so once the cost so far can't beat {@code cur} the answer is -1: the result is the same, minus the path checks.
     */
    private double cost(int ax, int az, float ah, byte ak, byte af, int bx, int bz, float bh, byte bk, double drop,
                        double bounce, double bd, float cur) {
        lastBent = false;
        double dx = bx - ax, dz = bz - az;
        double hd = Math.sqrt(dx * dx + dz * dz);
        double up = bh - ah;
        boolean soft = ak != GROUND || bk != GROUND;
        boolean easy = soft && hd <= 1.5 && up <= (ak == CLIMB ? 2.3 : 1.3);
        double reach = 0, span = 0, hard = 0;
        if (!easy) {
            // the jump's arithmetic first: it rejects most of what the geometry below would take much longer to
            // reject; every check is a plain yes/no, so their order changes nothing
            // higher than a jump only off slime, bouncing back from a fall
            if (up > Math.max(pf.peak + 0.0077, bounce)) return -1;
            if (-up > drop) return -1;
            reach = reachOf(up) + floorBonus(af);
            // a bounce keeps you in the air while it rises and comes back down to b, moving all the while
            if (bounce > Math.max(up, pf.peak)) reach = Math.max(reach, bounceReach(bounce, up));
            // a diagonal jump cuts the corners: what counts is the gap between the blocks, not between their middles
            double adx = Math.abs(dx), adz = Math.abs(dz);
            span = adx >= 1 && adz >= 1 ? hypot((int) adx - 1, (int) adz - 1) + 1 : hd;
            if (span > reach) return -1;
            // further than running off the edge carries you takes a jump, and its arc adds to the fall
            if (up < 0 && span > walkOffOf(-up) && -up + pf.peak > drop) return -1;
            // the least the planner charges for the jump: the shortest travel that clears the gap (the player is 0.6
            // wide, and span runs from block middle to block middle), in the time a jump takes to land that high.
            // Running off an edge is no jump, and costs nothing
            if (hardCost > 0 && !(up < 0 && span <= walkOffOf(-up)))
                hard = hardCost * Hardness.jump(Math.max(0, span - 1.6), landingOf(up));
        }
        // a step to a neighbouring cell crosses a block edge: iron bars, panes, fence gates or two walls meeting
        // at a corner sit right there, and a cell holds stand spots on both sides of them
        if (hd <= 1.5 && hd > 0 && !cells.stepClear(ax, az, bx, bz, Math.max(ah, bh))) return -1;
        // two floors in one column (a roof over a room): only a ladder or water between them joins them, never a
        // step through the floor you stand on
        if (hd == 0 && (!soft || !cells.fallOpen(bx, bz, Math.min(ah, bh) + 0.1, Math.max(ah, bh) - 0.01))) return -1;
        // pathClear looks at take-off height; dropping into b (a ladder or water too) the body
        // also needs a way down from there (not a roof over the floor it lands on): b's own column, or the column beside it on a's side all the way down, to slip
        // in under the ledge once the head is below it
        // down past a ladder: it holds you to 0.15 blocks a tick, falling or not, in the column you go down
        int ladders = up < -0.5 ? ladderBelow(bx, bz, bh, ah) : 0;
        if (hd > 0 && ah - bh > 0.3 && !cells.fallOpen(bx, bz, bh + 1.8, ah + 1.5)) {
            int sx1 = bx - (int) Math.signum(dx), sz1 = bz - (int) Math.signum(dz);
            boolean viaX = dx != 0 && cells.fallOpen(sx1, bz, bh, ah + 1.5), viaZ = dz != 0 && cells.fallOpen(bx, sz1, bh, ah + 1.5);
            if (!viaX && !viaZ) return -1;
            // in under the ledge from the column beside: the quicker of the two ways down
            int side = Math.min(viaX ? ladderBelow(sx1, bz, bh, ah) : Integer.MAX_VALUE, viaZ ? ladderBelow(bx, sz1, bh, ah) : Integer.MAX_VALUE);
            ladders = Math.max(ladders, side);
        }
        double ladder = ladders / CLIMB_DOWN_SPEED;
        // from a ladder you climb to the top of its block, then step or jump off: about a block more
        if (easy) {
            // swimming at sprint ~0.19 blocks/tick (the guide must not be slower than the player, or it steers round
            // lakes and the search in water expands far too much), ladders 0.12 blocks/tick up
            double speed = ak == WATER || bk == WATER ? SWIM_SPEED : pf.maxSpeed;
            return Math.max(hd / speed, ladder) + Math.max(up, 0) * 8;
        }
        double base = Math.max(hd / pf.maxSpeed, ladder) + Math.max(up, 0) * 2, extra = 0;
        // the reach above needs a run-up of about two blocks; from a small spot (a slab, a lantern, a corner) it is
        // a block shorter per missing block. Not forbidden, since landing from a jump and jumping straight on keeps
        // the speed, but dear enough that a route with a stop in between wins when there is one
        if (ak == GROUND && hd > reach - RUN_UP) {
            double short_ = hd - (reach - RUN_UP + runUp(ax, az, ah, (int) dx, (int) dz));
            if (short_ > 0) extra = SHORT_RUN_UP_COST * (1 + short_);
        }
        // the neo's extra cost can only add: if it's already too dear, skip the path check
        if ((float) (bd + (base + extra)) >= cur) return -1;
        if (hd > 1.5 && !pathClear(ax, az, ah, bx, bz, bh)) return -1;
        // a neo pays its own NEO_COST, not the length charge: its take-off cell must stay the one the jump goes from
        double c = base + (lastBent ? NEO_COST : hard);
        return extra > 0 ? c + extra : c;
    }

    /** How fast a ladder lets you down, in blocks per tick (vanilla caps the fall on one at 0.15). */
    static final double CLIMB_DOWN_SPEED = 0.15;

    /** Ladder blocks in column (x, z) from feet height lo up to (not including) hi: the ones a way down passes. */
    private int ladderBelow(int x, int z, float lo, float hi) {
        if (x < x0 || z < z0 || x >= x0 + sx || z >= z0 + sz) return 0;
        int c = (x - x0) * sz + z - z0, n = 0;
        for (int k = colStart[c]; k < colStart[c + 1]; k++)
            if (slotKind[k] == CLIMB && slotStand[k] >= lo - 0.01f && slotStand[k] < hi - 0.01f) n++;
        return n;
    }

    // reach and walkOff are loops over the arc: remember the answers per rise or fall (few distinct floor heights)
    private final long[] reachKey = new long[256], walkKey = new long[256];
    private final double[] reachVal = new double[256], walkVal = new double[256];
    {
        Arrays.fill(reachKey, Double.doubleToLongBits(Double.NaN));
        Arrays.fill(walkKey, Double.doubleToLongBits(Double.NaN));
    }

    private double reachOf(double up) {
        long k = Double.doubleToLongBits(up);
        int h = (int) (k ^ k >>> 32) * 0x9E3779B1 >>> 24;
        if (reachKey[h] != k) {
            reachKey[h] = k;
            reachVal[h] = reach(up);
        }
        return reachVal[h];
    }

    private final long[] landKey = new long[256];
    private final int[] landVal = new int[256];
    {
        Arrays.fill(landKey, Double.doubleToLongBits(Double.NaN));
    }

    private int landingOf(double up) {
        long k = Double.doubleToLongBits(up);
        int h = (int) (k ^ k >>> 32) * 0x9E3779B1 >>> 24;
        if (landKey[h] != k) {
            landKey[h] = k;
            landVal[h] = pf.landing(up);
        }
        return landVal[h];
    }

    private double walkOffOf(double down) {
        long k = Double.doubleToLongBits(down);
        int h = (int) (k ^ k >>> 32) * 0x9E3779B1 >>> 24;
        if (walkKey[h] != k) {
            walkKey[h] = k;
            walkVal[h] = walkOff(down);
        }
        return walkVal[h];
    }

    /** Blocks of run-up a full-length jump needs, and the extra guide cost per block a jump is too long for its run-up. */
    static final int RUN_UP = 2;
    static final double SHORT_RUN_UP_COST = 15;

    /**
     * Stand cells in a row behind cell a (in direction ux, uz) at about its height, up to {@link #RUN_UP}: the room
     * for a run-up before a jump.
     */
    private int runUp(int ax, int az, float ah, int dx, int dz) {
        int n = 0;
        boolean table = Math.abs(dx) <= MAX_REACH && Math.abs(dz) <= MAX_REACH;
        int row = ((dx + MAX_REACH) * (2 * MAX_REACH + 1) + dz + MAX_REACH) * 2 * RUN_UP;
        double hd = Math.sqrt((double) dx * dx + (double) dz * dz);
        for (int k = 1; k <= RUN_UP; k++) {
            int x, z;
            if (table) {
                x = ax + RUN_BACK[row + 2 * k - 2];
                z = az + RUN_BACK[row + 2 * k - 1];
            } else {
                x = ax + (int) Math.round(-dx / hd * k);
                z = az + (int) Math.round(-dz / hd * k);
            }
            int ix = x - x0, iz = z - z0;
            if (ix < 0 || iz < 0 || ix >= sx || iz >= sz) break;
            boolean ok = false;
            int c = ix * sz + iz;
            for (int j = colStart[c]; j < colStart[c + 1]; j++)
                if (slotKind[j] == GROUND && Math.abs(slotStand[j] - ah) <= 0.6) {
                    ok = true;
                    break;
                }
            if (!ok) break;
            n++;
        }
        return n;
    }

    /** The cells runUp looks at, per step (dx, dz) from a to b: the offsets from a of the 1st and 2nd cell behind it. */
    private static final byte[] RUN_BACK = new byte[(2 * MAX_REACH + 1) * (2 * MAX_REACH + 1) * 2 * RUN_UP];
    static {
        for (int dx = -MAX_REACH; dx <= MAX_REACH; dx++)
            for (int dz = -MAX_REACH; dz <= MAX_REACH; dz++) {
                double hd = Math.sqrt((double) dx * dx + (double) dz * dz);
                int row = ((dx + MAX_REACH) * (2 * MAX_REACH + 1) + dz + MAX_REACH) * 2 * RUN_UP;
                for (int k = 1; k <= RUN_UP && hd > 0; k++) {
                    RUN_BACK[row + 2 * k - 2] = (byte) Math.round(-dx / hd * k);
                    RUN_BACK[row + 2 * k - 1] = (byte) Math.round(-dz / hd * k);
                }
            }
    }

    /**
     * Optimistic check that a jump from cell a to cell b has room: along the straight line, or else round one corner
     * (first along x, or first along z), the way a player turns into an opening beside the wall the line cuts.
     * Ignores the jump arc, so it may allow jumps that hit a ceiling.
     */
    private boolean pathClear(int ax, int az, double ah, int bx, int bz, double bh) {
        double base = Math.max(ah, bh);
        int dx = bx - ax, dz = bz - az;
        if (cells.segmentClear(ax, az, bx, bz, ax, az, bx, bz, base) && cells.endsClear(ax, az, ah, dx, dz, bx, bz, bh, dx, dz))
            return true;
        // round a corner only when one leg is a single block: a longer turn in the air can't be steered (a jump of
        // 4 one way then 2 the other cost whole plans before it was banned)
        if (airTurns && dx != 0 && dz != 0 && Math.min(Math.abs(dx), Math.abs(dz)) <= 1) {
            if (cells.segmentClear(ax, az, bx, az, ax, az, bx, bz, base) && cells.segmentClear(bx, az, bx, bz, ax, az, bx, bz, base)
                    && cells.endsClear(ax, az, ah, dx, 0, bx, bz, bh, 0, dz)) return true;
            if (cells.segmentClear(ax, az, ax, bz, ax, az, bx, bz, base) && cells.segmentClear(ax, bz, bx, bz, ax, az, bx, bz, base)
                    && cells.endsClear(ax, az, ah, 0, dz, bx, bz, bh, dx, 0)) return true;
        }
        // a neo: one block to the side, along the wall and back in around its end
        if (!neos) return false;
        int ox = Math.abs(dz) >= Math.abs(dx) ? 1 : 0, oz = 1 - ox;
        for (int side = -1; side <= 1; side += 2) {
            int px = ox * side, pz = oz * side;
            if (cells.segmentClear(ax, az, ax + px, az + pz, ax, az, bx, bz, base)
                    && cells.segmentClear(ax + px, az + pz, bx + px, bz + pz, ax, az, bx, bz, base)
                    && cells.segmentClear(bx + px, bz + pz, bx, bz, ax, az, bx, bz, base)
                    && cells.endsClear(ax, az, ah, px, pz, bx, bz, bh, -px, -pz)) {
                lastBent = true;
                return true;
            }
        }
        return false;
    }

    /**
     * True when the player stands in the outer ring of columns where the guide's way leads out of this area: the goal
     * lies outside it, or (exits rated by the rough map) the way to a goal inside leads out first.
     */
    boolean atExit(PlayerSim p, Goal goal) {
        if (!(p.onGround || p.inWater)) return false;
        if (exitCell != null) {
            int i = under(p);
            // only where leaving is the guide's best way on: an edge cell whose route goes on inside the box isn't one
            return i >= 0 && exitCell[i] && next[i] < 0 && (p.bx() - x0 <= 0 || p.bz() - z0 <= 0 || p.bx() - x0 >= sx - 1 || p.bz() - z0 >= sz - 1);
        }
        if (cells.idx(goal.x(), goal.y(), goal.z()) >= 0) return false;
        return exit(goal, Math.max(0, Math.min(sx - 1, p.bx() - x0)), Math.max(0, Math.min(sz - 1, p.bz() - z0)))
                && (p.bx() - x0 <= 0 || p.bz() - z0 <= 0 || p.bx() - x0 >= sx - 1 || p.bz() - z0 >= sz - 1);
    }

    /** True when the player stands where the guide's way ends near a goal nothing connects to (see nearEnd). */
    boolean atNearEnd(PlayerSim p) {
        if (nearEnd == null || !(p.onGround || p.inWater)) return false;
        int i = under(p);
        return i >= 0 && nearEnd.get(i) && next[i] < 0;
    }

    /**
     * Column ix, iz is on a side of the area with the goal beyond it: a way out toward a goal outside the area.
     * The sides behind you (the edge of the map, of a course) lead nowhere. With the goal straight above or below
     * the area, every side counts.
     */
    private boolean exit(Goal goal, int ix, int iz) {
        boolean beyondX = goal.x() < x0 || goal.x() >= x0 + sx, beyondZ = goal.z() < z0 || goal.z() >= z0 + sz;
        if (!beyondX && !beyondZ) return ix == 0 || iz == 0 || ix == sx - 1 || iz == sz - 1;
        return (ix == 0 && goal.x() < x0) || (ix == sx - 1 && goal.x() >= x0 + sx)
                || (iz == 0 && goal.z() < z0) || (iz == sz - 1 && goal.z() >= z0 + sz);
    }

    /** Heuristic for a player state, in ticks. */
    double h(PlayerSim p, Goal goal) {
        int i = under(p);
        if (i >= 0) return dist[i];
        // off the map (the search may stray past its edge): the rough map, where it has a floor here, knows more than
        // the straight line, which makes a river between high banks just past the edge look like a short cut
        if (coarse != null && (p.onGround || p.inWater)) {
            int c = coarse.under(p);
            if (c >= 0) return coarse.dist(p);
        }
        double dx = goal.x() + 0.5 - p.x, dz = goal.z() + 0.5 - p.z;
        return Math.sqrt(dx * dx + dz * dz) / pf.maxSpeed + 40;
    }

    /**
     * The stand cell under the player with the lowest distance, or -1. Every column under the feet counts, not just
     * the centre's: standing on the edge of a block (a sill, a pillar under a pane) the centre can hang over a column
     * with no floor, and h's straight-line fallback would then lure the search to any spot near the goal, even
     * through a wall. A cell holds one stand height, so a surface a little above the feet in the feet's own block (the
     * edge of a head or slab beside you) stands in for the floor it hides.
     */
    /**
     * The share of its usual cost a step of the planner from a to b costs: below 1 only where both stand on blocks of
     * remembered sections, as in this map's own steps. The planner's cost has to follow the map's: with the map alone
     * cheaper, each step along a section cost the planner more than its distance to the goal went down, and it
     * searched the whole area before taking the section (a remembered tree climb took 15000 nodes instead of 12).
     */
    double share(PlayerSim a, PlayerSim b) {
        if (cheap == null) return 1;
        int i = under(a), j = under(b);
        return i < 0 || j < 0 ? 1 : Math.max(cheap[i], cheap[j]);
    }

    private int under(PlayerSim p) {
        // on the ground the floor is right under the feet: a cell further down is another floor (a room under the
        // roof you stand on) and would make the roof look as good as the room
        int y = Mth.floor(p.y + 1e-6), best = -1, depth = p.onGround ? 1 : 6;
        for (int x = Mth.floor(p.x - 0.3); x <= Mth.floor(p.x + 0.3); x++)
            for (int z = Mth.floor(p.z - 0.3); z <= Mth.floor(p.z + 0.3); z++)
                for (int cy = y; cy >= y - depth; cy--) {
                    int i = cells.idx(x, cy, z);
                    if (i >= 0 && kind[i] != NONE && (stand[i] <= p.y + 1e-3 || cy == y)) {
                        // in the air above a dead end (a pit you're jumping over) the cell below says nothing; in
                        // water it does: you're in it, and water you can't climb out of (a river between high banks)
                        // must not get the straight line's rating, which makes it look like a short cut
                        if ((dist[i] != Float.POSITIVE_INFINITY || p.onGround || p.inWater) && (best < 0 || dist[i] < dist[best])) best = i;
                        break;
                    }
                }
        if (best < 0 && p.onGround) {
            // a floor the map has no stand cell for (too low a ceiling by its count, an odd block): the best stand
            // cell right beside it, rather than the straight line to the goal, which would lure the search here
            for (int x = Mth.floor(p.x) - 1; x <= Mth.floor(p.x) + 1; x++)
                for (int z = Mth.floor(p.z) - 1; z <= Mth.floor(p.z) + 1; z++)
                    for (int cy = y + 1; cy >= y - 1; cy--) {
                        int i = cells.idx(x, cy, z);
                        if (i >= 0 && kind[i] != NONE && (best < 0 || dist[i] < dist[best])) best = i;
                    }
        }
        return best;
    }

    /**
     * Yaw towards the next cell of the guide's own route from under the player, at least a block away, or NaN: the
     * exact line to the next landing, where downhillYaw's coarse fan of directions may miss a narrow target.
     */
    float nextYaw(PlayerSim p) {
        int i = under(p);
        for (int k = 0; i >= 0 && k < 4; k++) {
            int n = next[i];
            if (n < 0) return Float.NaN;
            double dx = n / (sy * sz) + x0 + 0.5 - p.x, dz = n % sz + z0 + 0.5 - p.z;
            if (dx * dx + dz * dz >= 1) return yawTo(dx, dz);
            i = n;
        }
        return Float.NaN;
    }

    /**
     * Where a neo from here should land: the middle of the next cell when the guide's way from the cell under the
     * player (or the one after it) goes around a wall, else null.
     */
    double[] neoTarget(PlayerSim p) {
        int i = under(p);
        for (int k = 0; i >= 0 && k < 2; k++, i = next[i]) {
            if (next[i] < 0) return null;
            if (bent[i]) {
                int n = next[i];
                return new double[]{n / (sy * sz) + x0 + 0.5, n % sz + z0 + 0.5};
            }
        }
        return null;
    }

    /** Whether a ban's landing is within 2 blocks of (x, y, z) (DeadEnds.Step.covers). */
    private boolean nearBan(int x, int y, int z) {
        for (DeadEnds.Step s : deadEnds)
            if (Math.abs(x - s.bx()) <= 2 && Math.abs(y - s.by()) <= 2 && Math.abs(z - s.bz()) <= 2) return true;
        return false;
    }

    private boolean dead(int a, int b) {
        int ax = a / (sy * sz) + x0, ay = (a / sz) % sy + y0, az = a % sz + z0;
        int bx = b / (sy * sz) + x0, by = (b / sz) % sy + y0, bz = b % sz + z0;
        for (DeadEnds.Step s : deadEnds) if (s.covers(ax, ay, az, bx, by, bz)) return true;
        return false;
    }

    private DeadEnds.Step step(int a, int b) {
        return new DeadEnds.Step(a / (sy * sz) + x0, (a / sz) % sy + y0, a % sz + z0, b / (sy * sz) + x0, (b / sz) % sy + y0, b % sz + z0);
    }

    /** The guide's next step from the cell under the player, or null at the goal or off the map. */
    DeadEnds.Step firstStep(PlayerSim p) {
        int i = under(p);
        return i < 0 || next[i] < 0 ? null : step(i, next[i]);
    }

    /** Stand cells {@link #pitExit} looks at before it takes a floor for open ground rather than a pit. */
    static final int PIT_CELLS = 4096;

    /**
     * After a drop from {@code top} to {@code low}: the step by which the guide's way leaves the floor the player
     * landed on, when that floor is a pit, or null. A pit is the stand cells one can walk, step and climb around in
     * from the landing (neighbouring cells only, no jumps across), with none as high as the floor dropped from: once
     * down, a jump out is the only way on, and if the search can't make it the player is stuck there.
     */
    DeadEnds.Step pitExit(PlayerSim top, PlayerSim low) {
        int start = under(low), from = under(top);
        if (start < 0 || from < 0 || dist[start] == Float.POSITIVE_INFINITY) return null;
        float high = stand[from] - 0.6f;
        java.util.BitSet pit = new java.util.BitSet(stand.length);
        int[] queue = new int[PIT_CELLS];
        int n = 0;
        queue[n++] = start;
        pit.set(start);
        for (int q = 0; q < n; q++) {
            int a = queue[q];
            if (stand[a] >= high) return null; // a way back up
            int ax = a / (sy * sz) + x0, az = a % sz + z0;
            for (int bx = ax - 1; bx <= ax + 1; bx++)
                for (int bz = az - 1; bz <= az + 1; bz++) {
                    if (bx < x0 || bz < z0 || bx >= x0 + sx || bz >= z0 + sz) continue;
                    int c = (bx - x0) * sz + bz - z0;
                    for (int k = colStart[c]; k < colStart[c + 1]; k++) {
                        int b = (bx - x0) * sy * sz + slotY[k] * sz + bz - z0;
                        if (pit.get(b)) continue;
                        if (cost(ax, az, stand[a], kind[a], floor[a], bx, bz, stand[b], kind[b], allowedDrop(b), bounceOf(a), 0,
                                Float.POSITIVE_INFINITY) < 0) continue;
                        if (n == queue.length) return null; // too big for a pit
                        pit.set(b);
                        queue[n++] = b;
                    }
                }
        }
        // the guide's way on from the landing, to the step that leaves the pit
        int i = start;
        for (int guard = 0; guard < PIT_CELLS && next[i] >= 0; guard++, i = next[i])
            if (!pit.get(next[i])) return step(i, next[i]);
        return null;
    }

    /** The guide's own route from the cell under the player: {x, y, z, feet height, ticks to goal} per cell. */
    java.util.List<double[]> route(PlayerSim p) {
        java.util.List<double[]> out = new java.util.ArrayList<>();
        // the cell h rates the player by: on a block's edge the middle column alone may have no floor
        int i = under(p);
        for (int guard = 0; i >= 0 && guard < 500; guard++, i = next[i]) {
            out.add(new double[]{i / (sy * sz) + x0, (i / sz) % sy + y0, i % sz + z0, stand[i], dist[i]});
        }
        return out;
    }

    /**
     * True when the guide's way from p ends near the goal instead of at it: nothing in this area connects to the
     * goal, it only leads as near as it gets.
     */
    boolean endsShortOfGoal(PlayerSim p) {
        if (nearEnd == null) return false;
        java.util.List<double[]> r = route(p);
        if (r.isEmpty()) return false;
        double[] e = r.get(r.size() - 1);
        int i = cells.idx((int) e[0], (int) e[1], (int) e[2]);
        return i >= 0 && nearEnd.get(i) && next[i] < 0;
    }

    /** Yaw towards the nearby stand cell with the lowest distance, or NaN. */
    float downhillYaw(PlayerSim p) {
        int px = p.bx(), py = Mth.floor(p.y), pz = p.bz();
        float best = Float.POSITIVE_INFINITY;
        int bx = 0, bz = 0;
        for (int x = px - 3; x <= px + 3; x++)
            for (int z = pz - 3; z <= pz + 3; z++)
                for (int y = py - 3; y <= py + 2; y++) {
                    int i = cells.idx(x, y, z);
                    if (i >= 0 && dist[i] < best) {
                        best = dist[i];
                        bx = x;
                        bz = z;
                    }
                }
        if (best == Float.POSITIVE_INFINITY) return Float.NaN;
        return yawTo(bx + 0.5 - p.x, bz + 0.5 - p.z);
    }

    /** An angle difference in degrees brought into -180..180. */
    static double wrapYaw(double d) {
        d %= 360;
        return d >= 180 ? d - 360 : d < -180 ? d + 360 : d;
    }

    static float yawTo(double dx, double dz) {
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }
}
