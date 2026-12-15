package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Body;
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
    /** A floor flag: a bed, which halves the distance of a fall onto it, so it takes twice the drop. */
    static final byte HALF = 16;
    /**
     * A floor flag: a floor beside a honey face that reaches to 3 or less above it (StandCells.honeyWalls). A drop
     * into it from a cell beside (1.5 across at most) may be any height: pressed against the face the fall slides at
     * {@link #HONEY_SLIDE_SPEED} with no fall distance.
     */
    static final byte HONEY_WALL = 32;
    /**
     * A floor flag: a floor with room for the crawling body only (0.6 to 1.5 high). Into one only from another, from
     * water (a swim in) or down off a ledge; out of one only by a step or a drop; at {@link #CRAWL_SPEED}.
     */
    static final byte CRAWL = 64;
    /**
     * A floor flag of a climb cell: water in a bubble column that lifts (over soul sand). You rise at about
     * {@link #LIFT_SPEED} and can't go down it; the top block throws you about 1.5 over the water.
     */
    static final byte LIFT = (byte) 128;
    /**
     * How fast a lifting bubble column carries you up, in blocks a tick: 0.555 with the body over three of its blocks
     * (0.8 * 0.7 - 0.005; it is over two only a fifth of the time), 0.7 from 1.21.2, where the lift comes after the drag.
     */
    static final double LIFT_SPEED = 0.55;
    /** How fast a crawl goes, in blocks a tick: a walk at 0.3 on stone, 1.295 m/s (more with Swift Sneak). */
    static final double CRAWL_SPEED = 0.065;
    /** How fast a slide down a honey wall goes, in blocks a tick: vy -0.05, then gravity and drag, (0.05 + 0.08) * 0.98. */
    static final double HONEY_SLIDE_SPEED = 0.1274;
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
        if (up > Body.STEP) return 4.3;
        if (up >= 0) return 5.3;
        int t = 12;
        while (t < ARC.length - 1 && ARC[t] > up) t++;
        // landing lower: the travel limits of docs/PARKOUR_JUMPS.md (with the speed of sprint jumps on the run-up), plus
        // the player's width (gap = travel + Body.WIDTH) and one block from middle to middle
        return TRAVEL[t] + 1.6;
    }

    /**
     * Swimming speed in blocks per tick without Depth Strider or Dolphin's Grace: sprinting in water settles at 0.196
     * (walking 0.098). JumpProfile.swimSpeed has it with them.
     */
    static final double SWIM_SPEED = 0.2;

    /** Highest point of a jump above take-off, in blocks. */
    static final double JUMP_PEAK = 1.2523;

    /** The jump and run numbers this map was made with. */
    final JumpProfile pf;

    /**
     * Furthest you get, block middle to block middle, running off an edge at sprint speed (no jump) onto a floor
     * {@code down} blocks lower: the ticks of the fall at the profile's air speed (about 0.29 blocks/tick sprinting),
     * plus the player's width and a block.
     */
    double walkOff(double down) {
        double y = 0, vy = 0;
        int t = 0;
        while (y < down && t < 400) {
            vy = (vy - (pf.key.slowFalling() ? 0.01 : 0.08)) * 0.98;
            y -= vy;
            t++;
        }
        return t * pf.airSpeed * pf.k + 1.6;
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
     * How much further and faster the player runs and jumps off a soul floor (JumpProfile.soulK), where the area has
     * one; 1 otherwise, and everywhere else.
     */
    private final double soulK;
    /** The stand slots on a soul floor (StandCells.soul). */
    private final java.util.BitSet soul;

    /** Whether slot s is a take-off where Soul Speed runs faster: soul sand or soul soil (see {@link #soulK}). */
    private boolean soulAt(int s) {
        return soulK > 1 && soul.get(s);
    }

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
    static final double FLAT_RISE = Body.STEP;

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
    /** What the map leads to, and the block that stands in for it (GuideParams.aim). */
    final Goal goal;
    final Goal.Block aim;
    /** Whether the goal holds a cell of the area (a block goal: its own block is in the box), set by seed. */
    private boolean goalInside;
    /** Cells near a goal nothing connects to, seeded as ends (see CoarseMap.approaches); null for none. */
    private java.util.BitSet nearEnd;
    // per stand slot (StandCells.slot): a cell is still named by its box index (StandCells.idx), next[] holds those
    final float[] stand;   // feet height of the cell, NaN if you can't stand there
    final byte[] kind;
    final float[] dist;    // ticks to goal, +inf if unreachable
    final int[] next;      // the cell after this one on the shortest route, -1 at the goal
    final boolean[] bent;  // the way to next goes around the end of a wall (a neo): only a turn in the air makes it
    /** Set by pathClear: the last clear path it found goes around a wall. */
    private boolean lastBent;
    /** Whether the last cost() took a launch ({@link Launches}) to make the step. */
    private boolean lastLaunch;
    /** Extra ticks for a neo: it's harder than the straight jump of the same length. */
    static final double NEO_COST = 10;
    /** The teleports this map counts as a way to the goal (see search); the planner takes no others. */
    final java.util.Set<Trigger> usable = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    /** Ticks a trigger is counted as: pressing a button, a moment on the plate. */
    static final float PORTAL_COST = 2;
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
    /** What it was made for. */
    final GuideParams params;
    int standCells;
    /**
     * Milliseconds spent finding the stand cells for this map (0 when an earlier map found them) and building the
     * map itself; and how many times GuideCache has handed it out (0 for a map made without the cache).
     */
    final long standMs, guideMs;
    int uses;

    /** On the blocks of w inside bounds, for what p says ({@link GuideParams}). */
    GuideMap(World w, int[] bounds, GuideParams p) {
        this(new StandCells(w, bounds, p.rules()), p);
    }

    /**
     * On stand cells already found ({@link StandCells}, kept by GuideCache while the blocks and the area stay the
     * same); whether hazards are avoided comes from the cells.
     */
    GuideMap(StandCells found, GuideParams p) {
        this(found, p, true);
    }

    /**
     * As above; with {@code backward} false no search runs (no search from the goal, no pass with remembered
     * sections): every distance stays +inf, and the map is there for {@link #forward} alone.
     */
    GuideMap(StandCells found, GuideParams p, boolean backward) {
        long t0 = System.nanoTime();
        this.standMs = found.maps++ == 0 ? found.buildMs : 0;
        this.params = p;
        Goal goal = p.goal();
        this.goal = goal;
        double maxDrop = p.maxDrop();
        java.util.Set<DeadEnds.Step> deadEnds = p.deadEnds();
        JumpProfile pf = p.pf();
        CoarseMap coarse = p.coarse();
        double hardCost = p.hardCost();
        RouteMemory memory = p.memory();
        boolean neos = p.neos(), airTurns = p.airTurns();
        this.neos = neos;
        this.airTurns = airTurns;
        // a block goal's own cell counts even in a hazard (StandCells.forGoal); no other kind's cells do
        StandCells c = goal instanceof Goal.Block b ? found.forGoal(b) : found;
        this.cells = c;
        this.aim = p.aim() != null ? p.aim() : goal.nearest(c.w, c.x0 + c.sx / 2, c.y0 + c.sy / 2, c.z0 + c.sz / 2);
        this.avoidHazards = c.avoidHazards;
        this.memory = memory;
        this.hardCost = hardCost;
        this.coarse = coarse;
        this.pf = pf;
        this.launches = p.launches();
        this.bucketDrop = p.bucketDrop();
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
        stand = c.stand;
        kind = c.kind;
        floor = c.floor;
        int n = stand.length;
        standCells = c.standCells;
        columns = c.columns;
        colStart = c.colStart;
        colSlot = c.colSlot;
        tileTop = c.tileTop;
        tx = c.tx;
        tz = c.tz;
        dist = new float[n];
        next = new int[n];
        bent = new boolean[n];
        Arrays.fill(next, -1);
        Arrays.fill(dist, Float.POSITIVE_INFINITY);
        for (int i = 0; i < n; i++) if (kind[i] != NONE) bonus = Math.max(bonus, floorBonus(floor[i]));
        soulK = pf.soulK > 1 && !c.soul.isEmpty() ? pf.soulK : 1;
        soul = c.soul;
        // negative: no drop needed, the landing may even be that much higher (reach stays the flat one up to a
        // step-high rise; a lily pad 4+1 diagonal was skipped as a far column that needs a drop)
        for (int d2 = 0; d2 < dropFor.length; d2++) {
            // off soul sand with Soul Speed a jump goes soulK times as far: the drop it needs is at most this one's
            dropFor[d2] = dropFor(Math.sqrt(d2) / soulK, bonus);
            if (dropFor[d2] == 0 && reach(FLAT_RISE) * soulK + bonus + DIAGONAL >= Math.sqrt(d2)) dropFor[d2] = -FLAT_RISE;
        }
        bounces();
        if (launches != null) launches();
        if (bucketDrop) buckets();
        if (backward) backward(goal, memory, n);
        guideMs = (System.nanoTime() - t0) / 1_000_000;
    }

    /** The backward search from the goal, and again with the remembered sections that apply. */
    private void backward(Goal goal, RouteMemory memory, int n) {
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
                        int i = at(cellNear(q));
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
            memory.noteApplied(new Section.Pos(aim.x(), aim.y(), aim.z()), applied);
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
            if (d[at(cellNear(b))] < d[at(cellNear(a))]) out.add(sec);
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
        if (kindAt(i) != NONE) return i;
        for (int dy : new int[]{0, -1, 1})
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) {
                    int j = cells.idx(q.x() + dx, q.y() + dy, q.z() + dz);
                    if (kindAt(j) != NONE) return j;
                }
        return -1;
    }

    /** Whether a water bucket may break any fall (GuideParams.bucketDrop). */
    private final boolean bucketDrop;
    /** Per stand cell, whether water can be placed on its floor to land in (see {@link #buckets}); null without a bucket. */
    private boolean[] bucket;

    /**
     * The cells a bucket's water lands you safely in: on the top of a full block that doesn't take water in, with air
     * where the water goes (PlayerSim's bucket use), and not on a bed, slime or a soft floor, which have their own rules.
     */
    private void buckets() {
        bucket = new boolean[stand.length];
        for (int i = 0; i < stand.length; i++) {
            if (kind[i] != GROUND || (floor[i] & (SOFT | BOUNCE | HALF | LIFT | CRAWL | HONEY_WALL)) != 0) continue;
            double h = stand[i];
            if (h != Math.floor(h)) continue;
            int key = cells.key(i), x = key / (sy * sz) + x0, z = key % sz + z0, y = (int) h;
            BlockState on = w.get(x, y - 1, z), at = w.get(x, y, z);
            if (on == null || w.fluid(on) != null || on.prop("waterlogged", null) != null) continue;
            if (at != null && !at.name.endsWith("air")) continue;
            List<Box> shape = w.shape(x, y - 1, z, on, new io.github.svgbml.minepather.core.world.Ctx(y, false, 0F));
            bucket[i] = shape.size() == 1 && shape.get(0).equals(Box.FULL);
        }
    }

    /**
     * How far down a landing on stand cell {@code slot} (kind k, floor f) may be from where you jump: any height onto
     * water, slime or a soft landing, or where a bucket's water can go.
     */
    private double allowedDrop(byte k, byte f, int slot) {
        if (bucket != null && bucket[slot]) return Falls.SCAN_DOWN;
        return allowedDrop(k, f);
    }

    /** How far down a landing of kind k on floor f may be from where you jump: any height onto water, slime or a soft landing. */
    private double allowedDrop(byte k, byte f) {
        if (k == WATER || (f & (SOFT | BOUNCE | LIFT)) != 0) return Falls.SCAN_DOWN;
        // a bed counts half the fall, so twice the drop does the same damage
        return Math.min((f & HALF) != 0 ? 2 * maxDrop : maxDrop, Falls.SCAN_UP);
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
    private void bounces() {
        for (int i = 0; i < stand.length; i++) {
            if (kind[i] != GROUND || (floor[i] & BOUNCE) == 0) continue;
            if (bounce == null) bounce = new float[stand.length];
            int ix = cells.key(i) / (sy * sz), iz = cells.key(i) % sz;
            double top = stand[i];
            for (int x = Math.max(0, ix - BOUNCE_FROM); x <= Math.min(sx - 1, ix + BOUNCE_FROM); x++)
                for (int z = Math.max(0, iz - BOUNCE_FROM); z <= Math.min(sz - 1, iz + BOUNCE_FROM); z++)
                    for (int k = colStart[x * sz + z]; k < colStart[x * sz + z + 1]; k++) {
                        double h = stand[colSlot[k]];
                        if (h > top && hypot(Math.abs(x - ix), Math.abs(z - iz)) <= Math.max(2, reachOf(stand[i] - h))) top = h;
                    }
            bounce[i] = (float) bounceApex(Math.min(top - stand[i] + pf.peak, Falls.SCAN_UP));
            maxBounce = Math.max(maxBounce, bounce[i]);
        }
    }

    /** How high slime in slot s throws you. */
    private double bounceOf(int s) {
        return bounce == null ? 0 : bounce[s];
    }

    /** The launches the player's items give (GuideParams.launches), or null. */
    private final Launches launches;
    /**
     * Per stand cell, how high a launch from it rises (its apex cut to the room overhead), 0 for none; the kind of that
     * launch (Launches.kind); and whether the guide's step from it takes the launch. Null without launches.
     */
    private float[] launch;
    private byte[] launchKind;
    private boolean[] launchStep;
    /** How far round a cell the search looks for a riptide's take-off or landing (0 without one in the area). */
    private int longReach;
    /** What a riptide's take-off counts as for the long-jump filters, which ask for a drop: more than any. */
    private static final double LONG_LIFT = 1e6;

    /**
     * Per ground cell (no slime, no crawl space), the highest launch that climbs more than a jump: its apex, cut to the
     * room over the cell for the whole body all the way up. A riptide's counts from the top two blocks of water, and
     * from ground in the rain, with any room over it: it carries far as well as high.
     */
    private void launches() {
        for (int i = 0; i < stand.length; i++) {
            boolean ground = kind[i] == GROUND && (floor[i] & (BOUNCE | CRAWL)) == 0;
            if (!ground && kind[i] != WATER) continue;
            int key = cells.key(i), x = key / (sy * sz) + x0, z = key % sz + z0;
            double h = stand[i];
            for (int k = 0; k < launches.count(); k++) {
                Launches.Kind lk = launches.kind(k);
                byte where = lk.where();
                if (where == Launches.GROUND ? !ground : where == Launches.RAIN ? !ground || !rainOver(x, h, z)
                        : kind[i] != WATER || !nearTop(x, h, z)) continue;
                double least = where == Launches.GROUND ? pf.peak : 0;
                double room = lk.apex();
                while (room > least && !cells.fallOpen(x, z, h, h + Body.HEIGHT + room)) room -= Launches.STEP;
                if (room <= least + 0.0077) continue;
                if (where != Launches.GROUND)
                    longReach = Math.min(MAX_REACH, (int) Math.ceil(launches.far() + DIAGONAL));
                if (launch == null) {
                    launch = new float[stand.length];
                    launchKind = new byte[stand.length];
                    launchStep = new boolean[stand.length];
                }
                if (room > launch[i]) {
                    launch[i] = (float) room;
                    launchKind[i] = (byte) k;
                    maxBounce = Math.max(maxBounce, room);
                }
            }
        }
    }

    /** Rain on a player standing at feet height h in column x, z (PlayerSim.inWaterOrRain without the water). */
    private boolean rainOver(int x, double h, int z) {
        return w.rainAt(x, Mth.floor(h), z) || w.rainAt(x, Mth.floor(h + Body.HEIGHT), z);
    }

    /** Water at feet height h in column x, z is within two blocks of its top: a swimmer there can be let go from. */
    private boolean nearTop(int x, double h, int z) {
        return !"water".equals(w.fluid(w.get(x, Mth.floor(h) + 2, z)));
    }

    /** Whether launch kind lk carries far (a riptide's), so the long-jump filters don't apply to it. */
    private boolean longKind(int lk) {
        return lk >= 0 && launches.kind(lk).where() != Launches.GROUND;
    }

    /** How high a launch from slot s rises, 0 for none. */
    private double launchOf(int s) {
        return launch == null ? 0 : launch[s];
    }

    /** The kind of slot s's launch, -1 for none. */
    private int launchKindOf(int s) {
        return launch == null || launch[s] == 0 ? -1 : launchKind[s];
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
        return pf.travel(t) + 1.6;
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

    /** Cells to seed after the search from the goal itself, for the cells it doesn't reach (see {@link #search}). */
    private static final class Later {
        final List<Integer> cells = new ArrayList<>();
        final List<Float> vals = new ArrayList<>();
        /** Whether each is a floor near the goal (else a way out of the area). */
        final List<Boolean> near = new ArrayList<>();
    }

    /** The working arrays of one search, one slot per stand cell in column order (see {@link #compact}). */
    private static final class Pass {
        int m;
        int[] cell;
        float[] cstand, cdist, cbounce, ccheap, claunch;
        /** Per slot, the launch's kind (with claunch; null without launches). */
        byte[] clkind;
        byte[] ckind, cfloor;
        /** Per slot, a take-off where Soul Speed runs faster (soulAt); null without Soul Speed. */
        boolean[] csoul;
        float[] colMax, tileMax, colCheap, tileCheap;
        double[] runTime;
        SlotHeap queue;
        /** In the second phase: the slots the goal itself reaches, which keep their way to it. */
        boolean[] connected;
        java.util.Map<Integer, List<Integer>> portals;
        boolean noDeadEnds;
    }

    private void search(Goal goal) {
        LongHeap open = new LongHeap();
        Later later = new Later();
        seed(goal, open, later);
        Pass q = new Pass();
        q.portals = seedPortals(aim, open);
        q.noDeadEnds = deadEnds.isEmpty();
        compact(q, open);
        while (!q.queue.isEmpty()) relax(q, q.queue.poll());
        if (!later.cells.isEmpty()) {
            seedLater(q, later);
            while (!q.queue.isEmpty()) relax(q, q.queue.poll());
        }
        for (int k = 0; k < q.m; k++) dist[colSlot[k]] = q.cdist[k];
    }

    /**
     * Seeds the search: the goal cell (every stand cell the goal holds, for a goal other than a block); with a rough map, the ways out of the area (at once, or in {@code later} when
     * the goal is cut off); the floors near a goal nothing connects to (in {@code later}); with the goal outside the
     * area and no rough map, every edge cell by the straight line.
     */
    private void seed(Goal g0, LongHeap open, Later later) {
        Goal.Block goal = aim;
        if (g0 instanceof Goal.Block) {
            // the goal cell itself, plus a cell below it (goal given as the block you stand on)
            for (int gy : new int[]{goal.y(), goal.y() - 1, goal.y() + 1}) {
                int g = cells.idx(goal.x(), gy, goal.z()), gs = at(g);
                if (gs >= 0 && kind[gs] != NONE) {
                    dist[gs] = 0;
                    open.add(entry(g, 0));
                    break;
                }
            }
            goalInside = cells.idx(goal.x(), goal.y(), goal.z()) >= 0;
        } else {
            // every stand cell the goal holds, by the block the feet are in (the cell's own)
            goalInside = false;
            for (int s = 0; s < stand.length; s++) {
                if (kind[s] == NONE) continue;
                int i = cells.key(s);
                if (!g0.contains(w, i / (sy * sz) + x0, (i / sz) % sy + y0, i % sz + z0)) continue;
                dist[s] = 0;
                open.add(entry(i, 0));
                goalInside = true;
            }
        }
        // with the goal cut off (CoarseMap.approaches), the ways out and the floors near the goal are seeded only
        // after the search from the goal itself, for the cells it doesn't reach
        if (coarse != null && (!goalInside || coarse.viaEdges())) {
            // goal outside the area: the rough map says how far it is from each stand cell on the edge, on any side;
            // also with the goal inside when the rough map found the way to it leads out of its area first
            exitCell = new boolean[stand.length];
            for (int ix = 0; ix < sx; ix++)
                for (int iz = 0; iz < sz; iz++) {
                    if (ix != 0 && iz != 0 && ix != sx - 1 && iz != sz - 1) continue;
                    for (int k = colStart[ix * sz + iz]; k < colStart[ix * sz + iz + 1]; k++) {
                        int s = colSlot[k], i = cells.key(s);
                        double d = coarse.dist(ix + x0, stand[s], iz + z0);
                        if (d == Double.POSITIVE_INFINITY) continue;
                        exitCell[s] = true;
                        if (coarse.approaches()) {
                            // a way out next to floors near the goal: both only where the goal itself isn't reached
                            later.cells.add(i);
                            later.vals.add((float) d);
                            later.near.add(false);
                            continue;
                        }
                        // never above what a cell has already (the goal itself on the edge, seeded at 0)
                        if (d < dist[s]) {
                            dist[s] = (float) d;
                            open.add(entry(i, dist[s]));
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
                    for (int k = colStart[ix * sz + iz]; k < colStart[ix * sz + iz + 1]; k++) {
                        int s = colSlot[k], i = cells.key(s);
                        double d = CoarseMap.near(goal.x() - (ix + x0), goal.y() - stand[s], goal.z() - (iz + z0));
                        if (d == Double.POSITIVE_INFINITY) continue;
                        // only after the way to the goal itself is known: seeded then where it doesn't reach (below)
                        later.cells.add(i);
                        later.vals.add((float) d);
                        later.near.add(true);
                    }
        }
        if (!goalInside && exitCell == null) {
            // goal outside the area: every stand cell on the edge is an exit, rated by straight-line distance
            for (int ix = 0; ix < sx; ix++)
                for (int iz = 0; iz < sz; iz++) {
                    if (!exit(goal, ix, iz)) continue;
                    for (int k = colStart[ix * sz + iz]; k < colStart[ix * sz + iz + 1]; k++) {
                        int s = colSlot[k], i = cells.key(s);
                        double dx = goal.x() - (ix + x0), dy = goal.y() - stand[s], dz = goal.z() - (iz + z0);
                        dist[s] = (float) (Math.sqrt(dx * dx + dz * dz) / pf.maxSpeed + Math.abs(dy) * 2);
                        open.add(entry(i, dist[s]));
                    }
                }
        }
    }

    /**
     * A teleport: its trigger cells are one step from where it puts you. Out of the area, that's rated like an exit
     * (as h rates a player standing there), and seeded. Gives, per landing cell inside the area, the trigger cells
     * that lead there.
     */
    private java.util.Map<Integer, List<Integer>> seedPortals(Goal.Block goal, LongHeap open) {
        java.util.Map<Integer, List<Integer>> portals = new java.util.HashMap<>();
        // a trigger that gives more speed or jump boost than you have is
        // rated the same from where it is: the next plan is made with the effect, so it may join what this can't
        for (Trigger t : w.triggers) {
            boolean boost = t.to() == null && t.boosts(speed, jumpBoost, pf.key.slowFalling(), pf.key.levitation());
            if (t.to() == null && !boost) continue;
            List<Integer> from = new ArrayList<>();
            for (int x = t.x1(); x <= t.x2(); x++)
                for (int y = t.y1(); y <= t.y2(); y++)
                    for (int z = t.z1(); z <= t.z2(); z++) {
                        int i = cells.idx(x, y, z), s = at(i);
                        if (s >= 0 && kind[s] == GROUND && Math.floor(stand[s] + 1e-3) == y
                                && t.picks(x + 0.5, stand[s], z + 0.5, new Box(x + 0.2, stand[s], z + 0.2, x + 0.8, stand[s] + 1.8, z + 0.8)))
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
                if (to < 0 && kindAt(i) != NONE) to = i;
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
                if (d < dist[at(i)]) {
                    dist[at(i)] = d;
                    open.add(entry(i, d));
                }
        }
        return portals;
    }

    /** Fills the compact arrays of q from the full ones, and moves the seeds from open into q's queue. */
    private void compact(Pass q, LongHeap open) {
        // the loop below reads a few facts of each stand cell over and over, and the full arrays are mostly empty
        // air: keep those facts, one slot per stand cell in column order, in arrays small enough to stay in the cache
        int cols = sx * sz;
        int m = q.m = colStart[cols];
        slotY = new short[m];
        int[] cell = q.cell = new int[m];
        float[] cstand = q.cstand = new float[m], cdist = q.cdist = new float[m];
        float[] cbounce = q.cbounce = bounce == null ? null : new float[m];
        float[] claunch = q.claunch = launch == null ? null : new float[m];
        byte[] clkind = q.clkind = launch == null ? null : new byte[m];
        float[] ccheap = q.ccheap = cheap == null ? null : new float[m];
        byte[] ckind = q.ckind = new byte[m], cfloor = q.cfloor = new byte[m];
        boolean[] csoul = q.csoul = soulK > 1 ? new boolean[m] : null;
        slotStand = cstand;
        slotKind = ckind;
        slotFloor = cfloor;
        for (int c = 0; c < cols; c++)
            for (int j = 0, k = colStart[c]; j < columns[c].length; j++, k++) {
                int i = (c / sz * sy + columns[c][j]) * sz + c % sz, s = colSlot[k];
                slotY[k] = (short) columns[c][j];
                cell[k] = i;
                cstand[k] = stand[s];
                cdist[k] = dist[s];
                ckind[k] = kind[s];
                cfloor[k] = floor[s];
                if (csoul != null) csoul[k] = soulAt(s);
                if (cbounce != null) cbounce[k] = bounce[s];
                if (claunch != null) {
                    claunch[k] = launch[s];
                    clkind[k] = launchKind[s];
                }
                if (ccheap != null) ccheap[k] = cheap[s];
            }
        // the highest distance among a column's stand cells (+inf while one is unreached): a taken cell has its final
        // distance, never above where the search is now, and no step is cheaper than the straight run, so a column
        // where even that run can't beat the highest is skipped whole. Likewise a tile, by its highest column (kept
        // exact only where it matters: it's an upper bound, so a stale one just skips less).
        float[] colMax = q.colMax = new float[cols], tileMax = q.tileMax = new float[tx * tz];
        Arrays.fill(tileMax, Float.NEGATIVE_INFINITY);
        for (int c = 0; c < cols; c++) {
            colMax[c] = columnMax(c, cdist);
            int t = c / sz / TILE * tz + c % sz / TILE;
            tileMax[t] = Math.max(tileMax[t], colMax[c]);
        }
        // with remembered sections, the cheapest share of a step in each column and tile: the bounds below scale by it
        float[] colCheap = null, tileCheap = null;
        if (ccheap != null) {
            colCheap = q.colCheap = new float[cols];
            tileCheap = q.tileCheap = new float[tx * tz];
            Arrays.fill(colCheap, 1);
            Arrays.fill(tileCheap, 1);
            for (int c = 0; c < cols; c++) {
                for (int k = colStart[c]; k < colStart[c + 1]; k++) colCheap[c] = Math.min(colCheap[c], ccheap[k]);
                int t = c / sz / TILE * tz + c % sz / TILE;
                tileCheap[t] = Math.min(tileCheap[t], colCheap[c]);
            }
        }
        double[] runTime = q.runTime = new double[SQRT.length];
        for (int d2 = 0; d2 < runTime.length; d2++) runTime[d2] = SQRT[d2] / (pf.maxSpeed * soulK);
        // from here a cell is in the queue once, at its best distance, instead of once per improvement: the order the
        // cells come out in (nearest first, ties by cell number) is the same, the stale entries were skipped anyway
        SlotHeap queue = q.queue = new SlotHeap(m);
        while (!open.isEmpty()) {
            long first = open.poll();
            int k = slotOf((int) first);
            if (Float.intBitsToFloat((int) (first >>> 32)) <= cdist[k]) queue.push(k, first);
        }
    }

    /**
     * The second phase: the floors near a goal nothing connects to, as ends for the cells the goal doesn't reach;
     * those it does keep their way to it.
     */
    private void seedLater(Pass q, Later later) {
        int m = q.m;
        float[] cdist = q.cdist, colMax = q.colMax, tileMax = q.tileMax;
        SlotHeap queue = q.queue;
        boolean[] connected = q.connected = new boolean[m];
        for (int k = 0; k < m; k++) connected[k] = cdist[k] != Float.POSITIVE_INFINITY;
        for (int j = 0; j < later.cells.size(); j++) {
            int i = later.cells.get(j), k = slotOf(i);
            if (connected[k] || later.vals.get(j) >= cdist[k]) continue;
            cdist[k] = later.vals.get(j);
            lowered(i / (sy * sz) * sz + i % sz, cdist, colMax, tileMax);
            next[colSlot[k]] = -1;
            if (later.near.get(j)) {
                if (nearEnd == null) nearEnd = new java.util.BitSet(stand.length);
                nearEnd.set(colSlot[k]);
            } else if (nearEnd != null) nearEnd.clear(colSlot[k]);
            queue.push(k, entry(i, cdist[k]));
        }
    }

    /** Takes slot bk, settled at its distance, and lowers the distances of the cells that can reach it. */
    private void relax(Pass q, int bk) {
        int[] cell = q.cell;
        float[] cstand = q.cstand, cdist = q.cdist, cbounce = q.cbounce, ccheap = q.ccheap, claunch = q.claunch;
        byte[] ckind = q.ckind, cfloor = q.cfloor, clkind = q.clkind;
        boolean[] csoul = q.csoul;
        float[] colMax = q.colMax, tileMax = q.tileMax, colCheap = q.colCheap, tileCheap = q.tileCheap;
        double[] runTime = q.runTime;
        SlotHeap queue = q.queue;
        boolean[] connected = q.connected;
        java.util.Map<Integer, List<Integer>> portals = q.portals;
        boolean noDeadEnds = q.noDeadEnds;
        int[] colSlot = this.colSlot;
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
                    next[colSlot[ak]] = -1; // the route goes on from elsewhere: nothing to steer by here
                    queue.push(ak, entry(ai, cdist[ak]));
                }
            }
        int bx = bi / (sy * sz) + x0, by = (bi / sz) % sy + y0, bz = bi % sz + z0;
        float bh = cstand[bk];
        // a ban covers a landing within 2 blocks of its own: most cells are near none, and skip the checks
        boolean banned = !noDeadEnds && nearBan(bx, by, bz);
        double drop = allowedDrop(ckind[bk], cfloor[bk], colSlot[bk]);
        // beside a honey wall a slide comes down from any height (see cost)
        double above = (cfloor[bk] & HONEY_WALL) != 0 ? Falls.SCAN_DOWN : drop;
        int lowY = by - 2 - (int) Math.ceil(maxBounce) - (int) Math.ceil(pf.peak - JUMP_PEAK), highY = by + (int) Math.ceil(above) + 2;
        // far columns only count where a drop of that much gives the reach
        int r = Math.max(longReach, Math.min(MAX_REACH, (int) Math.ceil(reach(-drop) * soulK + bonus + DIAGONAL)));
        double lift = longReach > 0 ? LONG_LIFT : maxBounce;
        int bix = bx - x0, biz = bz - z0;
        double climbLimit = pf.peak + 1.0577;
        byte bkind = ckind[bk], bfloor = cfloor[bk];
        for (int ti = Math.max(0, (bix - r) / TILE); ti <= Math.min(tx - 1, (bix + r) / TILE); ti++)
            for (int tk = Math.max(0, (biz - r) / TILE); tk <= Math.min(tz - 1, (biz + r) / TILE); tk++) {
                // nearest column of the tile to b: past REACH a jump needs a drop (or a bounce, which falls from
                // its top), so a tile whose highest floor is too low for even that is skipped without looking at its columns
                int nx = Math.max(ti * TILE - bix, Math.max(0, bix - (ti * TILE + TILE - 1)));
                int nz = Math.max(tk * TILE - biz, Math.max(0, biz - (tk * TILE + TILE - 1)));
                int nd2 = nx * nx + nz * nz;
                if (nd2 > r * r) continue;
                if (bd + runTime[nd2] * (tileCheap == null ? 1 : tileCheap[ti * tz + tk]) >= tileMax[ti * tz + tk]) continue;
                if (nd2 > REACH * REACH && tileTop[ti * tz + tk] + lift < bh + dropFor[nd2]) continue;
                for (int ix = ti * TILE; ix < Math.min(sx, ti * TILE + TILE); ix++)
                    for (int iz = tk * TILE; iz < Math.min(sz, tk * TILE + TILE); iz++) {
                        int c = ix * sz + iz, from = colStart[c], to = colStart[c + 1];
                        int ax = ix + x0, az = iz + z0;
                        int d2 = (ax - bx) * (ax - bx) + (az - bz) * (az - bz);
                        if (d2 > r * r) continue;
                        // no cost is below the straight run at top speed (plus the climb)
                        double run = runTime[d2];
                        if (bd + run * (colCheap == null ? 1 : colCheap[c]) >= colMax[c]) continue;
                        if (d2 > REACH * REACH && cstand[to - 1] + lift < bh + dropFor[d2]) continue;
                        double far = d2 > REACH * REACH ? dropFor[d2] : 0;
                        for (int k = from; k < to; k++) {
                            if (slotY[k] < lowY - y0 || slotY[k] > highY - y0) continue;
                            if (k == bk || connected != null && connected[k]) continue;
                            // quick rejects that cost() would make anyway, after much more work: too high to reach,
                            // a drop over the limit, or too low for a jump this long
                            float ah = cstand[k];
                            double bounceA = cbounce == null ? 0 : cbounce[k];
                            double launchA = claunch == null ? 0 : claunch[k];
                            int lkA = launchA > 0 ? clkind[k] : -1;
                            // a riptide carries far without a drop: not the long-jump filter's
                            double liftA = longKind(lkA) ? LONG_LIFT : bounceA;
                            if (bh - ah > climbLimit + Math.max(bounceA, launchA) || (d2 > 2 && ah - bh > drop) || (far > 0 && ah + liftA - bh < far)) continue;
                            // where even that can't beat what a already has, skip the path checks; the result is the same
                            double lb = run + Math.max(bh - ah, 0) * 2;
                            // a step between two blocks of remembered sections costs a share of the usual
                            double f = ccheap == null ? 1 : Math.max(ccheap[k], ccheap[bk]);
                            if (bd + lb * f >= cdist[k]) continue;
                            if (banned && dead(cell[k], bi)) continue;
                            boolean soulA = csoul != null && csoul[k];
                            double cst = f == 1 ? cost(ax, az, ah, ckind[k], cfloor[k], soulA, bx, bz, bh, bkind, bfloor, drop, bounceA, launchA, lkA, bd, cdist[k])
                                    : cost(ax, az, ah, ckind[k], cfloor[k], soulA, bx, bz, bh, bkind, bfloor, drop, bounceA, launchA, lkA, 0, (float) ((cdist[k] - bd) / f));
                            if (cst < 0) continue;
                            float nd = (float) (bd + cst * f);
                            if (nd < cdist[k]) {
                                cdist[k] = nd;
                                lowered(c, cdist, colMax, tileMax);
                                next[colSlot[k]] = bi;
                                bent[colSlot[k]] = lastBent;
                                if (launchStep != null) launchStep[colSlot[k]] = lastLaunch;
                                queue.push(k, entry(cell[k], nd));
                            }
                        }
                    }
            }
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

    /**
     * The forward search from the player: per stand slot (the order of {@link #stand}), the optimistic ticks from the
     * cell under {@code start} to it, by Dijkstra over the same {@link #cost} from a to b the backward search runs from
     * b to a, so a drop goes one way only. +inf for a cell not reached within {@code maxTicks}, and for every cell when
     * the start stands on none. It leaves out what the backward search adds for the planner: teleports, the rough
     * map's ways out and the remembered sections. The backward search and its distances stay as they are.
     */
    float[] forward(PlayerSim start, int maxTicks) {
        float[] out = new float[stand.length];
        Arrays.fill(out, Float.POSITIVE_INFINITY);
        int i0 = startCell(start);
        if (i0 < 0) return out;
        Pass q = new Pass();
        compact(q, new LongHeap());
        int m = q.m, cols = sx * sz;
        float[] cstand = q.cstand, cdist = q.cdist, colMax = q.colMax, tileMax = q.tileMax;
        // compact took the backward distances: from here they are the forward ones, none reached yet
        Arrays.fill(cdist, Float.POSITIVE_INFINITY);
        Arrays.fill(tileMax, Float.NEGATIVE_INFINITY);
        float[] tileLow = new float[tx * tz];
        Arrays.fill(tileLow, Float.POSITIVE_INFINITY);
        for (int c = 0; c < cols; c++) {
            colMax[c] = columnMax(c, cdist);
            int t = c / sz / TILE * tz + c % sz / TILE;
            tileMax[t] = Math.max(tileMax[t], colMax[c]);
            if (colStart[c] < colStart[c + 1]) tileLow[t] = Math.min(tileLow[t], cstand[colStart[c]]);
        }
        // per landing slot b what the backward search reads off b: the drop allowed into it, the height above it a
        // take-off may be (a slide down a honey wall from any), and how far round it it looks
        float[] dropB = new float[m];
        int[] aboveB = new int[m], rB = new int[m];
        int rMax = 0, aboveMax = 0;
        for (int k = 0; k < m; k++) {
            double drop = allowedDrop(q.ckind[k], q.cfloor[k], colSlot[k]);
            dropB[k] = (float) drop;
            aboveB[k] = (int) Math.ceil((q.cfloor[k] & HONEY_WALL) != 0 ? Falls.SCAN_DOWN : drop) + 2;
            rB[k] = Math.min(MAX_REACH, (int) Math.ceil(reachOf(-drop) * soulK + bonus + DIAGONAL));
            if (longReach > 0) rMax = Math.max(rMax, longReach);
            rMax = Math.max(rMax, rB[k]);
            aboveMax = Math.max(aboveMax, aboveB[k]);
        }
        int belowA = 2 + (int) Math.ceil(maxBounce) + (int) Math.ceil(pf.peak - JUMP_PEAK);
        double climbLimit = pf.peak + 1.0577;
        SlotHeap queue = q.queue;
        int k0 = slotOf(i0);
        cdist[k0] = 0;
        lowered(i0 / (sy * sz) * sz + i0 % sz, cdist, colMax, tileMax);
        queue.push(k0, entry(i0, 0));
        boolean noDeadEnds = deadEnds.isEmpty();
        while (!queue.isEmpty()) {
            int ak = queue.poll();
            float ad = Float.intBitsToFloat((int) (queue.key(ak) >>> 32));
            if (ad > maxTicks) break;
            int ai = q.cell[ak];
            int ax = ai / (sy * sz) + x0, az = ai % sz + z0, aix = ax - x0, aiz = az - z0, ay = slotY[ak];
            float ah = cstand[ak];
            byte akind = q.ckind[ak], afloor = q.cfloor[ak];
            boolean soulA = q.csoul != null && q.csoul[ak];
            double bounceA = q.cbounce == null ? 0 : q.cbounce[ak];
            double launchA = q.claunch == null ? 0 : q.claunch[ak];
            int lkA = launchA > 0 ? q.clkind[ak] : -1;
            // a riptide carries far without a drop: past the landing's own radius, and not the long-jump filter's
            boolean longA = longKind(lkA);
            double liftA = longA ? LONG_LIFT : bounceA;
            for (int ti = Math.max(0, (aix - rMax) / TILE); ti <= Math.min(tx - 1, (aix + rMax) / TILE); ti++)
                for (int tk = Math.max(0, (aiz - rMax) / TILE); tk <= Math.min(tz - 1, (aiz + rMax) / TILE); tk++) {
                    int nx = Math.max(ti * TILE - aix, Math.max(0, aix - (ti * TILE + TILE - 1)));
                    int nz = Math.max(tk * TILE - aiz, Math.max(0, aiz - (tk * TILE + TILE - 1)));
                    int nd2 = nx * nx + nz * nz, t = ti * tz + tk;
                    if (nd2 > rMax * rMax || ad + q.runTime[nd2] >= tileMax[t]) continue;
                    // past REACH a jump needs a drop (or a bounce): a tile whose lowest floor is too high is skipped
                    if (nd2 > REACH * REACH && ah + liftA - tileLow[t] < dropFor[nd2]) continue;
                    for (int ix = ti * TILE; ix < Math.min(sx, ti * TILE + TILE); ix++)
                        for (int iz = tk * TILE; iz < Math.min(sz, tk * TILE + TILE); iz++) {
                            int c = ix * sz + iz, from = colStart[c], to = colStart[c + 1];
                            if (from == to) continue;
                            int bx = ix + x0, bz = iz + z0;
                            int d2 = (ax - bx) * (ax - bx) + (az - bz) * (az - bz);
                            if (d2 > rMax * rMax) continue;
                            double run = q.runTime[d2];
                            if (ad + run >= colMax[c]) continue;
                            double far = d2 > REACH * REACH ? dropFor[d2] : 0;
                            if (d2 > REACH * REACH && ah + liftA - cstand[from] < far) continue;
                            for (int k = from; k < to; k++) {
                                if (k == ak || slotY[k] > ay + belowA || slotY[k] < ay - aboveB[k]) continue;
                                if (d2 > rB[k] * rB[k] && !(longA && d2 <= longReach * longReach)) continue;
                                float bh = cstand[k];
                                // the quick rejects of relax, which cost() would make anyway
                                if (bh - ah > climbLimit + Math.max(bounceA, launchA) || (d2 > 2 && ah - bh > dropB[k]) || (far > 0 && ah + liftA - bh < far)) continue;
                                if (ad + run + Math.max(bh - ah, 0) * 2 >= cdist[k]) continue;
                                if (!noDeadEnds && dead(ai, q.cell[k])) continue;
                                double cst = cost(ax, az, ah, akind, afloor, soulA, bx, bz, bh, q.ckind[k], q.cfloor[k], dropB[k], bounceA, launchA, lkA, ad, cdist[k]);
                                if (cst < 0) continue;
                                float nd = (float) (ad + cst);
                                if (nd < cdist[k] && nd <= maxTicks) {
                                    cdist[k] = nd;
                                    lowered(c, cdist, colMax, tileMax);
                                    queue.push(k, entry(q.cell[k], nd));
                                }
                            }
                        }
                }
        }
        for (int k = 0; k < m; k++) if (cdist[k] <= maxTicks) out[colSlot[k]] = cdist[k];
        return out;
    }

    /**
     * The stand cell (a box index) the forward search starts from: as {@link #under}, but by the floor alone, as no
     * distance says anything yet: in the columns under the body the highest floor at or below the feet, else (on the
     * ground) the one right beside the nearest the feet. -1 when there is none.
     */
    private int startCell(PlayerSim p) {
        int y = Mth.floor(p.y + 1e-6), best = -1, depth = p.onGround ? 1 : 6;
        float bestH = Float.NEGATIVE_INFINITY;
        for (int x = Mth.floor(p.x - 0.3); x <= Mth.floor(p.x + 0.3); x++)
            for (int z = Mth.floor(p.z - 0.3); z <= Mth.floor(p.z + 0.3); z++)
                for (int cy = y; cy >= y - depth; cy--) {
                    int i = cells.idx(x, cy, z), s = at(i);
                    if (s >= 0 && kind[s] != NONE && (stand[s] <= p.y + 1e-3 || cy == y)) {
                        if (stand[s] > bestH) {
                            best = i;
                            bestH = stand[s];
                        }
                        break;
                    }
                }
        if (best < 0 && p.onGround) {
            double off = Double.POSITIVE_INFINITY;
            for (int x = Mth.floor(p.x) - 1; x <= Mth.floor(p.x) + 1; x++)
                for (int z = Mth.floor(p.z) - 1; z <= Mth.floor(p.z) + 1; z++)
                    for (int cy = y + 1; cy >= y - 1; cy--) {
                        int i = cells.idx(x, cy, z), s = at(i);
                        if (s >= 0 && kind[s] != NONE && Math.abs(stand[s] - p.y) < off) {
                            best = i;
                            off = Math.abs(stand[s] - p.y);
                        }
                    }
        }
        return best;
    }

    /**
     * First slot of each column in the compact arrays of search, and the stand slot of each (StandCells.colStart and
     * colSlot); the stand height (local y) of each slot.
     */
    private final int[] colStart, colSlot;
    private short[] slotY;
    private float[] slotStand;
    private byte[] slotKind, slotFloor;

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
     * Optimistic cost in ticks to get from stand cell a to stand cell b, or -1 if it looks impossible; {@code af} and
     * {@code bf} are their floor flags, {@code soulA} whether a is a soul floor Soul Speed runs faster on, {@code
     * bounce} how high slime under a can throw you (0 without slime), {@code launch} how high a launch from a rises and
     * {@code lk} its kind (0 and -1 without; see {@link Launches}). The caller only takes a cost with {@code (float)
     * (bd + c) < cur}, so once the cost so far can't beat {@code cur} the answer is -1: the result is the same, minus
     * the path checks.
     */
    private double cost(int ax, int az, float ah, byte ak, byte af, boolean soulA, int bx, int bz, float bh, byte bk,
                        byte bf, double drop, double bounce, double launch, int lk, double bd, float cur) {
        lastBent = false;
        lastLaunch = false;
        double dx = bx - ax, dz = bz - az;
        double hd = Math.sqrt(dx * dx + dz * dz);
        double up = bh - ah;
        boolean crawlA = ak == GROUND && (af & CRAWL) != 0, crawlB = bk == GROUND && (bf & CRAWL) != 0;
        if (crawlA || crawlB) {
            // a crawl only steps (0.6 up at most) or drops to a neighbouring cell: no jumps without room. Into a crawl
            // cell only from another, out of water (a swim in) or down off a ledge: a standing body doesn't get under
            if (hd == 0 || hd > 1.5 || up > Body.STEP || -up > drop) return -1;
            if (crawlB && !crawlA && ak != WATER && up > -0.3) return -1;
            if (!cells.swimClear(ax, az, bx, bz, Math.max(ah, bh))) return -1;
            return hd / pf.crawlSpeed;
        }
        // off a cell beside a honey wall's floor, any drop: a slide down the face (the player presses against it)
        boolean slide = (bf & HONEY_WALL) != 0 && hd > 0 && hd <= 1.5 && -up > drop;
        if (slide) drop = Falls.SCAN_DOWN;
        boolean soft = ak != GROUND || bk != GROUND;
        boolean easy = soft && hd <= 1.5 && up <= (ak == CLIMB ? 2.3 : 1.3);
        // Soul Speed off a soul floor: faster, so further (on the generous side: the air doesn't keep all of it)
        double ka = soulA ? soulK : 1;
        double reach = 0, span = 0, hard = 0;
        if (!easy) {
            // the jump's arithmetic first: it rejects most of what the geometry below would take much longer to
            // reject; every check is a plain yes/no, so their order changes nothing
            // higher than a jump only off slime, bouncing back from a fall, or with a launch (a wind charge)
            boolean jumps = up <= Math.max(pf.peak + 0.0077, bounce);
            // a riptide's carries you level or down as well
            boolean lifts = lk >= 0 && up <= launch && (up > 0 || longKind(lk));
            if (!jumps && !lifts) return -1;
            if (-up > drop) return -1;
            // a diagonal jump cuts the corners: what counts is the gap between the blocks, not between their middles
            double adx = Math.abs(dx), adz = Math.abs(dz);
            span = adx >= 1 && adz >= 1 ? hypot((int) adx - 1, (int) adz - 1) + 1 : hd;
            if (jumps) {
                reach = reachOf(up) * ka + floorBonus(af);
                // a bounce keeps you in the air while it rises and comes back down to b, moving all the while
                if (bounce > Math.max(up, pf.peak)) reach = Math.max(reach, bounceReach(bounce, up));
            }
            if (!jumps || span > reach) {
                // what no jump makes, a launch from standing may: it rises first, then moves over
                if (!lifts) return -1;
                reach = launches.reach(launches.kind(lk), up);
                if (span > reach) return -1;
                lastLaunch = true;
            } else {
                // further than running off the edge carries you takes a jump, and its arc adds to the fall
                if (up < 0 && span > walkOffOf(-up) * ka && -up + pf.peak > drop) return -1;
                // the least the planner charges for the jump: the shortest travel that clears the gap (the player is Body.WIDTH
                // wide, and span runs from block middle to block middle), in the time a jump takes to land that high.
                // Running off an edge is no jump, and costs nothing
                if (hardCost > 0 && !(up < 0 && span <= walkOffOf(-up) * ka))
                    hard = hardCost * Hardness.jump(Math.max(0, span - 1.6), landingOf(up));
            }
        }
        // a step to a neighbouring cell crosses a block edge: iron bars, panes, fence gates or two walls meeting
        // at a corner sit right there, and a cell holds stand spots on both sides of them
        // under water a player who can sprint swims, in a body 0.6 high: through a gap one block high
        if (hd <= 1.5 && hd > 0 && !cells.stepClear(ax, az, bx, bz, Math.max(ah, bh))
                && !(ak == WATER && bk == WATER && !pf.key.walk() && cells.swimClear(ax, az, bx, bz, Math.max(ah, bh)))) return -1;
        // two floors in one column (a roof over a room): only a ladder or water between them joins them, never a
        // step through the floor you stand on
        if (hd == 0 && (!soft || !cells.fallOpen(bx, bz, Math.min(ah, bh) + 0.1, Math.max(ah, bh) - 0.01))) return -1;
        // nobody swims down a lifting bubble column
        if (hd == 0 && up < 0 && (af & LIFT) != 0) return -1;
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
        if (slide) return Math.max(hd / (pf.maxSpeed * ka), -up / HONEY_SLIDE_SPEED);
        // from a ladder you climb to the top of its block, then step or jump off: about a block more
        if (easy) {
            // swimming at sprint ~0.2 blocks/tick, more with Depth Strider or Dolphin's Grace (the guide must not be
            // slower than the player, or it steers round lakes and the search in water expands far too much), ladders
            // 0.12 blocks/tick up
            double speed = ak == WATER || bk == WATER ? pf.swimSpeed : pf.maxSpeed * ka;
            // up a lifting bubble column, and out over its top, at the column's speed
            if ((af & LIFT) != 0 && up > 0) return Math.max(hd / speed, up / LIFT_SPEED);
            return Math.max(hd / speed, ladder) + Math.max(up, 0) * 8;
        }
        double base = Math.max(hd / (pf.maxSpeed * ka), ladder) + Math.max(up, 0) * 2, extra = 0;
        if (lastLaunch) {
            // stand, throw, wait for the knock, then the flight: no run-up
            Launches.Kind k = launches.kind(lk);
            base = Math.max(base, k.cost() + launches.ticks(k, up));
        }
        // the reach above needs a run-up of about two blocks; from a small spot (a slab, a lantern, a corner) it is
        // a block shorter per missing block. Not forbidden, since landing from a jump and jumping straight on keeps
        // the speed, but dear enough that a route with a stop in between wins when there is one
        if (ak == GROUND && hd > reach - RUN_UP && !lastLaunch) {
            double short_ = hd - (reach - RUN_UP + runUp(ax, az, ah, (int) dx, (int) dz));
            if (short_ > 0) extra = SHORT_RUN_UP_COST * (1 + short_);
        }
        // the neo's extra cost can only add: if it's already too dear, skip the path check
        if ((float) (bd + (base + extra)) >= cur) return -1;
        if (hd > 1.5 && !pathClear(ax, az, ah, bx, bz, bh)) return -1;
        if (lastLaunch && lastBent) return -1; // a launch goes straight over, never round a wall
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
            if (slotKind[k] == CLIMB && (slotFloor[k] & LIFT) == 0 && slotStand[k] >= lo - 0.01f && slotStand[k] < hi - 0.01f) n++;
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
                if (slotKind[j] == GROUND && Math.abs(slotStand[j] - ah) <= Body.STEP) {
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
    boolean atExit(PlayerSim p) {
        if (!(p.onGround || p.inWater)) return false;
        if (exitCell != null) {
            int i = under(p);
            // only where leaving is the guide's best way on: an edge cell whose route goes on inside the box isn't one
            return i >= 0 && exitCell[at(i)] && next[at(i)] < 0 && (p.bx() - x0 <= 0 || p.bz() - z0 <= 0 || p.bx() - x0 >= sx - 1 || p.bz() - z0 >= sz - 1);
        }
        if (goalInside) return false;
        return exit(aim, Math.max(0, Math.min(sx - 1, p.bx() - x0)), Math.max(0, Math.min(sz - 1, p.bz() - z0)))
                && (p.bx() - x0 <= 0 || p.bz() - z0 <= 0 || p.bx() - x0 >= sx - 1 || p.bz() - z0 >= sz - 1);
    }

    /** True when the player stands where the guide's way ends near a goal nothing connects to (see nearEnd). */
    boolean atNearEnd(PlayerSim p) {
        if (nearEnd == null || !(p.onGround || p.inWater)) return false;
        int i = under(p);
        return i >= 0 && nearEnd.get(at(i)) && next[at(i)] < 0;
    }

    /**
     * Column ix, iz is on a side of the area with the goal beyond it: a way out toward a goal outside the area.
     * The sides behind you (the edge of the map, of a course) lead nowhere. With the goal straight above or below
     * the area, every side counts.
     */
    private boolean exit(Goal.Block goal, int ix, int iz) {
        boolean beyondX = goal.x() < x0 || goal.x() >= x0 + sx, beyondZ = goal.z() < z0 || goal.z() >= z0 + sz;
        if (!beyondX && !beyondZ) return ix == 0 || iz == 0 || ix == sx - 1 || iz == sz - 1;
        return (ix == 0 && goal.x() < x0) || (ix == sx - 1 && goal.x() >= x0 + sx)
                || (iz == 0 && goal.z() < z0) || (iz == sz - 1 && goal.z() >= z0 + sz);
    }

    /** The length of every array this map and its stand cells keep, by name (see StandCells.arrayLengths). */
    java.util.Map<String, Integer> arrayLengths() {
        java.util.Map<String, Integer> out = cells.arrayLengths();
        out.put("dist", dist.length);
        out.put("next", next.length);
        out.put("bent", bent.length);
        if (cheap != null) out.put("cheap", cheap.length);
        if (plainDist != null) out.put("plainDist", plainDist.length);
        if (bounce != null) out.put("bounce", bounce.length);
        if (exitCell != null) out.put("exitCell", exitCell.length);
        if (nearEnd != null) out.put("nearEnd", nearEnd.size() / 64);
        out.put("slotY", slotY.length);
        out.put("slotStand", slotStand.length);
        out.put("slotKind", slotKind.length);
        out.put("dropFor", dropFor.length);
        out.put("reachKey", reachKey.length);
        out.put("reachVal", reachVal.length);
        out.put("walkKey", walkKey.length);
        out.put("walkVal", walkVal.length);
        out.put("landKey", landKey.length);
        out.put("landVal", landVal.length);
        return out;
    }

    /** The stand slot of cell i (a box index, see StandCells.idx), or -1 (StandCells.slot). */
    private int at(int i) {
        return cells.slot(i);
    }

    /** Cell i's (a box index, see StandCells.idx) feet height, NaN where no one stands. */
    float standAt(int i) {
        int s = at(i);
        return s < 0 || kind[s] == NONE ? Float.NaN : stand[s];
    }

    /** Cell i's kind of stand cell, NONE where no one stands. */
    byte kindAt(int i) {
        int s = at(i);
        return s < 0 ? NONE : kind[s];
    }

    /** Cell i's floor flags, 0 where no one stands. */
    byte floorAt(int i) {
        int s = at(i);
        return s < 0 || kind[s] == NONE ? 0 : floor[s];
    }

    /** Cell i's ticks to the goal, +inf where unreachable or no one stands. */
    float distAt(int i) {
        int s = at(i);
        return s < 0 || kind[s] == NONE ? Float.POSITIVE_INFINITY : dist[s];
    }

    /**
     * The lowest distance of the stand cells round a door at (x, y, z): the 3 x 3 x 3 cells about it, its own left
     * out (above a trapdoor is the room it leads to). Finite when the goal side of the door is reached (Levers).
     */
    float distNear(int x, int y, int z) {
        float best = Float.POSITIVE_INFINITY;
        for (int dx = -1; dx <= 1; dx++)
            for (int dy = -1; dy <= 1; dy++)
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue;
                    int i = cells.idx(x + dx, y + dy, z + dz);
                    if (i >= 0) best = Math.min(best, distAt(i));
                }
        return best;
    }

    /** The cell after cell i on the way to the goal, -1 at the goal or where there is none. */
    int nextAt(int i) {
        int s = at(i);
        return s < 0 || kind[s] == NONE ? -1 : next[s];
    }

    /** Whether the way from cell i to the next goes around the end of a wall. */
    boolean bentAt(int i) {
        int s = at(i);
        return s >= 0 && kind[s] != NONE && bent[s];
    }

    /** Heuristic for a player state, in ticks. */
    double h(PlayerSim p) {
        int i = under(p);
        if (i >= 0) return dist[at(i)];
        // off the map (the search may stray past its edge): the rough map, where it has a floor here, knows more than
        // the straight line, which makes a river between high banks just past the edge look like a short cut
        if (coarse != null && (p.onGround || p.inWater)) {
            int c = coarse.under(p);
            if (c >= 0) return coarse.dist(p);
        }
        double dx = aim.x() + 0.5 - p.x, dz = aim.z() + 0.5 - p.z;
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
        return i < 0 || j < 0 ? 1 : Math.max(cheap[at(i)], cheap[at(j)]);
    }

    private int under(PlayerSim p) {
        // on the ground the floor is right under the feet: a cell further down is another floor (a room under the
        // roof you stand on) and would make the roof look as good as the room
        int y = Mth.floor(p.y + 1e-6), best = -1, depth = p.onGround ? 1 : 6;
        float bestDist = 0;
        for (int x = Mth.floor(p.x - 0.3); x <= Mth.floor(p.x + 0.3); x++)
            for (int z = Mth.floor(p.z - 0.3); z <= Mth.floor(p.z + 0.3); z++)
                for (int cy = y; cy >= y - depth; cy--) {
                    int i = cells.idx(x, cy, z), s = at(i);
                    if (s >= 0 && kind[s] != NONE && (stand[s] <= p.y + 1e-3 || cy == y)) {
                        // in the air above a dead end (a pit you're jumping over) the cell below says nothing; in
                        // water it does: you're in it, and water you can't climb out of (a river between high banks)
                        // must not get the straight line's rating, which makes it look like a short cut
                        if ((dist[s] != Float.POSITIVE_INFINITY || p.onGround || p.inWater) && (best < 0 || dist[s] < bestDist)) {
                            best = i;
                            bestDist = dist[s];
                        }
                        break;
                    }
                }
        if (best < 0 && p.onGround) {
            // a floor the map has no stand cell for (too low a ceiling by its count, an odd block): the best stand
            // cell right beside it, rather than the straight line to the goal, which would lure the search here
            for (int x = Mth.floor(p.x) - 1; x <= Mth.floor(p.x) + 1; x++)
                for (int z = Mth.floor(p.z) - 1; z <= Mth.floor(p.z) + 1; z++)
                    for (int cy = y + 1; cy >= y - 1; cy--) {
                        int i = cells.idx(x, cy, z), s = at(i);
                        if (s >= 0 && kind[s] != NONE && (best < 0 || dist[s] < bestDist)) {
                            best = i;
                            bestDist = dist[s];
                        }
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
            int n = next[at(i)];
            if (n < 0) return Float.NaN;
            double dx = n / (sy * sz) + x0 + 0.5 - p.x, dz = n % sz + z0 + 0.5 - p.z;
            if (dx * dx + dz * dz >= 1) return yawTo(dx, dz);
            i = n;
        }
        return Float.NaN;
    }

    /**
     * The guide's next step from the cell under p: {how far its middle is from p sideways, how far its feet are above
     * p's, 1 if the step goes round a wall else 0}; null at the goal or off the map.
     */
    float[] nextStep(PlayerSim p) {
        int i = under(p);
        if (i < 0) return null;
        int s = at(i), n = next[s];
        if (n < 0) return null;
        double dx = n / (sy * sz) + x0 + 0.5 - p.x, dz = n % sz + z0 + 0.5 - p.z;
        return new float[]{(float) Math.sqrt(dx * dx + dz * dz), (float) (stand[at(n)] - p.y), bent[s] ? 1 : 0};
    }

    /** The guide's next cell from the cell under p, {x, y, z} of its feet block, when it stands higher; else null. */
    int[] upNext(PlayerSim p) {
        int i = under(p);
        if (i < 0) return null;
        int n = next[at(i)];
        if (n < 0 || stand[at(n)] <= stand[at(i)] + 1e-3) return null;
        return new int[]{n / (sy * sz) + x0, (n / sz) % sy + y0, n % sz + z0};
    }

    /**
     * Up to {@code max} ground cells with a way on to the goal (a finite distance) within {@code radius} blocks of (x, y,
     * z), the nearest the goal first: {x, y of the feet block, z, feet height, distance}. Where an ender pearl may
     * aim (Planner.toPearl).
     */
    List<double[]> reached(double x, double y, double z, double radius, int max) {
        List<double[]> out = new ArrayList<>();
        for (int s = 0; s < stand.length; s++) {
            float d = dist[s];
            if (!(d < Float.POSITIVE_INFINITY) || kind[s] != GROUND) continue;
            int key = cells.key(s), cx = key / (sy * sz) + x0, cy = (key / sz) % sy + y0, cz = key % sz + z0;
            double dx = cx + 0.5 - x, dy = stand[s] - y, dz = cz + 0.5 - z;
            if (dx * dx + dy * dy + dz * dz > radius * radius) continue;
            out.add(new double[]{cx, cy, cz, stand[s], d});
        }
        out.sort(java.util.Comparator.comparingDouble(a -> a[4]));
        return out.size() > max ? new ArrayList<>(out.subList(0, max)) : out;
    }

    /**
     * The guide's next cell from the cell under p, {x, y, z of its feet block, the launch's where}, when the step there
     * takes a launch ({@link Launches}); else null.
     */
    int[] launchNext(PlayerSim p) {
        if (launchStep == null) return null;
        int i = under(p);
        if (i < 0) return null;
        int s = at(i), n = next[s];
        if (n < 0 || !launchStep[s]) return null;
        return new int[]{n / (sy * sz) + x0, (n / sz) % sy + y0, n % sz + z0, launches.kind(launchKind[s]).where()};
    }

    /**
     * Where a neo from here should land: the middle of the next cell when the guide's way from the cell under the
     * player (or the one after it) goes around a wall, else null.
     */
    double[] neoTarget(PlayerSim p) {
        int i = under(p);
        for (int k = 0; i >= 0 && k < 2; k++) {
            int s = at(i), n = next[s];
            if (n < 0) return null;
            if (bent[s]) return new double[]{n / (sy * sz) + x0 + 0.5, n % sz + z0 + 0.5};
            i = n;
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
        return i < 0 || next[at(i)] < 0 ? null : step(i, next[at(i)]);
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
        if (start < 0 || from < 0 || dist[at(start)] == Float.POSITIVE_INFINITY) return null;
        float high = stand[at(from)] - (float) Body.STEP;
        java.util.BitSet pit = new java.util.BitSet(stand.length); // by stand slot
        int[] queue = new int[PIT_CELLS];
        int n = 0;
        queue[n++] = start;
        pit.set(at(start));
        for (int q = 0; q < n; q++) {
            int a = queue[q], sa = at(a);
            if (stand[sa] >= high) return null; // a way back up
            int ax = a / (sy * sz) + x0, az = a % sz + z0;
            for (int bx = ax - 1; bx <= ax + 1; bx++)
                for (int bz = az - 1; bz <= az + 1; bz++) {
                    if (bx < x0 || bz < z0 || bx >= x0 + sx || bz >= z0 + sz) continue;
                    int c = (bx - x0) * sz + bz - z0;
                    for (int k = colStart[c]; k < colStart[c + 1]; k++) {
                        int b = (bx - x0) * sy * sz + slotY[k] * sz + bz - z0, sb = colSlot[k];
                        if (pit.get(sb)) continue;
                        if (cost(ax, az, stand[sa], kind[sa], floor[sa], soulAt(sa), bx, bz, stand[sb], kind[sb], floor[sb], allowedDrop(kind[sb], floor[sb], sb), bounceOf(sa), launchOf(sa), launchKindOf(sa), 0,
                                Float.POSITIVE_INFINITY) < 0) continue;
                        if (n == queue.length) return null; // too big for a pit
                        pit.set(sb);
                        queue[n++] = b;
                    }
                }
        }
        // the guide's way on from the landing, to the step that leaves the pit
        int i = start;
        for (int guard = 0; guard < PIT_CELLS && next[at(i)] >= 0; guard++, i = next[at(i)])
            if (!pit.get(at(next[at(i)]))) return step(i, next[at(i)]);
        return null;
    }

    /** The guide's own route from the cell under the player: {x, y, z, feet height, ticks to goal} per cell. */
    java.util.List<double[]> route(PlayerSim p) {
        java.util.List<double[]> out = new java.util.ArrayList<>();
        // the cell h rates the player by: on a block's edge the middle column alone may have no floor
        int i = under(p);
        for (int guard = 0; i >= 0 && guard < 500; guard++, i = next[at(i)]) {
            out.add(new double[]{i / (sy * sz) + x0, (i / sz) % sy + y0, i % sz + z0, stand[at(i)], dist[at(i)]});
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
        int s = at(cells.idx((int) e[0], (int) e[1], (int) e[2]));
        return s >= 0 && nearEnd.get(s) && next[s] < 0;
    }

    /** Yaw towards the nearby stand cell with the lowest distance, or NaN. */
    float downhillYaw(PlayerSim p) {
        int px = p.bx(), py = Mth.floor(p.y), pz = p.bz();
        float best = Float.POSITIVE_INFINITY;
        int bx = 0, bz = 0;
        for (int x = px - 3; x <= px + 3; x++)
            for (int z = pz - 3; z <= pz + 3; z++)
                for (int y = py - 3; y <= py + 2; y++) {
                    int s = at(cells.idx(x, y, z));
                    if (s >= 0 && dist[s] < best) {
                        best = dist[s];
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
