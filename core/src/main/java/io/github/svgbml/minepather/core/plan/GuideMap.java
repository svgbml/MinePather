package io.github.svgbml.minepather.core.plan;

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
    private static final double[] ARC = new double[400], TRAVEL = new double[400];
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

    /**
     * The jump and run numbers for a player's jump boost and speed levels. Without either they're the measured
     * ones above; with them, the jump arc is worked out from the higher take-off speed, and every distance run or
     * jumped grows with the speed. That's on the generous side (in the air speed counts for less), which only means
     * the planner's search, which simulates the real thing, gets to try a little more.
     */
    static final class Profile {
        static final Profile PLAIN = new Profile(0, 0);
        private static final java.util.Map<Long, Profile> MADE = new java.util.concurrent.ConcurrentHashMap<>();
        final boolean plain;
        final double peak, k, maxSpeed;
        final double[] arc = new double[400];
        /** The tick a jump comes back down to its take-off height. */
        final int land;

        static Profile of(int jumpBoost, int speed) {
            if (jumpBoost == 0 && speed <= 0) return PLAIN;
            return MADE.computeIfAbsent((long) jumpBoost << 32 | (speed & 0xFFFFFFFFL), k -> new Profile(jumpBoost, speed));
        }

        private Profile(int jumpBoost, int speed) {
            plain = jumpBoost == 0 && speed <= 0;
            k = 1 + 0.2 * Math.max(0, speed);
            maxSpeed = MAX_SPEED * k;
            double y = 0, vy = 0.42 + 0.1 * jumpBoost, top = 0;
            int l = 0;
            for (int t = 1; t < arc.length; t++) {
                y += vy;
                vy = (vy - 0.08) * 0.98;
                arc[t] = y;
                top = Math.max(top, y);
                if (l == 0 && y < 0) l = t;
            }
            peak = top;
            land = Math.max(l, 1);
        }

        /** Sprint-jump travel after t ticks (the measured table past the 12th tick, in proportion before it). */
        double travel(int t) {
            return k * (t >= 12 ? TRAVEL[Math.min(t, TRAVEL.length - 1)] : TRAVEL[12] * t / 12);
        }

        /** The tick a jump lands on a floor {@code up} blocks above take-off: the first tick past the top below it. */
        int landing(double up) {
            int t = 1;
            while (t < arc.length - 1 && (arc[t] >= up || arc[t] > arc[t - 1])) t++;
            return t;
        }

        double reach(double up) {
            if (up > peak) return 0;
            // a landing at or above take-off: scaled like the measured 5.3 blocks flat (travel 4.323 by tick 12)
            double scale = up >= 0 ? 3.7 / TRAVEL[12] : 1;
            return travel(landing(up)) * scale + 1.6;
        }
    }

    /** The jump and run numbers this map was made with. */
    final Profile pf;

    /**
     * Furthest you get, block middle to block middle, running off an edge at sprint speed (no jump) onto a floor
     * {@code down} blocks lower: the ticks of the fall at about 0.29 blocks/tick, plus the player's width and a block.
     */
    double walkOff(double down) {
        double y = 0, vy = 0;
        int t = 0;
        while (y < down && t < 400) {
            vy = (vy - 0.08) * 0.98;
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
        this.hardCost = hardCost;
        this.coarse = coarse;
        this.pf = Profile.of(jumpBoost, speed);
        this.jumpBoost = jumpBoost;
        this.speed = speed;
        this.x0 = bounds[0];
        this.y0 = bounds[1];
        this.z0 = bounds[2];
        this.sx = bounds[3] - bounds[0] + 1;
        this.sy = bounds[4] - bounds[1] + 3; // room to stand on the top layer
        this.sz = bounds[5] - bounds[2] + 1;
        this.maxDrop = maxDrop;
        this.deadEnds = deadEnds;
        this.w = w;
        int n = sx * sy * sz;
        stand = new float[n];
        kind = new byte[n];
        floor = new byte[n];
        dist = new float[n];
        next = new int[n];
        bent = new boolean[n];
        edgeSpot = new boolean[n];
        Arrays.fill(next, -1);
        solidLo = new float[n];
        solidHi = new float[n];
        Arrays.fill(solidLo, Float.NaN);
        Arrays.fill(solidHi, Float.NaN);
        Arrays.fill(stand, Float.NaN);
        Arrays.fill(dist, Float.POSITIVE_INFINITY);
        maskWords = (sy + 63) >> 6;
        solidMask = new long[sx * sz * maskWords];
        findStandCells(w);
        for (int i = 0; i < n; i++) if (kind[i] != NONE) bonus = Math.max(bonus, floorBonus(floor[i]));
        // negative: no drop needed, the landing may even be that much higher (reach stays the flat one up to a
        // 0.6 rise; a lily pad 4+1 diagonal was skipped as a far column that needs a drop)
        for (int d2 = 0; d2 < dropFor.length; d2++) {
            dropFor[d2] = dropFor(Math.sqrt(d2), bonus);
            if (dropFor[d2] == 0 && reach(FLAT_RISE) + bonus + DIAGONAL >= Math.sqrt(d2)) dropFor[d2] = -FLAT_RISE;
        }
        indexColumns();
        findBounces();
        axisEnd = new byte[stand.length * 4];
        @SuppressWarnings("unchecked") List<Box>[] cb = new List[stand.length];
        columnBoxes = cb;
        search(goal);
    }

    int idx(int x, int y, int z) {
        int ix = x - x0, iy = y - y0, iz = z - z0;
        if (ix < 0 || iy < 0 || iz < 0 || ix >= sx || iy >= sy || iz >= sz) return -1;
        return (ix * sy + iy) * sz + iz;
    }

    /** Ground cells marked only by markEdge: the body stands on the edge of a box in a neighbouring column. */
    private final boolean[] edgeSpot;

    private void mark(int x, int y, int z, float h, byte k) {
        mark(x, y, z, h, k, false);
    }

    private void mark(int x, int y, int z, float h, byte k, boolean edge) {
        int i = idx(x, y, z);
        if (i < 0) return;
        // ladders and water win over ground, a ladder over water (a waterlogged ladder climbs like one); between two
        // grounds a cell's own floor wins over an edge spot on a box next to it (a fence arm reaching to a landing
        // block's side stood 0.5 over it and made the landing look out of reach), else the higher surface wins
        boolean grounds = k == GROUND && kind[i] == GROUND;
        if (kind[i] == NONE || (k != GROUND && kind[i] == GROUND) || (k == CLIMB && kind[i] == WATER)
                || (grounds && edge == edgeSpot[i] && h > stand[i]) || (grounds && !edge && edgeSpot[i])) {
            stand[i] = h;
            kind[i] = k;
            edgeSpot[i] = edge && k == GROUND;
            standCells++;
        }
    }

    private void findStandCells(World w) {
        // only the planning area, and top-down so the block above is known: under a full block nobody stands
        boolean[] full = new boolean[stand.length];
        java.util.Map<BlockState, StateFacts> facts = new java.util.IdentityHashMap<>();
        BlockState lastState = null;
        StateFacts lastFacts = null;
        for (int x = x0; x < x0 + sx; x++)
            for (int z = z0; z < z0 + sz; z++)
                for (int y = y0 + sy - 1; y >= y0; y--) {
                    BlockState st = w.get(x, y, z);
                    if (st == null) continue;
                    // most blocks are the same few states over and over: look each up once
                    if (st != lastState) {
                        lastState = st;
                        lastFacts = facts.computeIfAbsent(st, k -> new StateFacts(w, k));
                    }
                    StateFacts sf = lastFacts;
                    if (sf.water) mark(x, y, z, y, WATER);
                    boolean climb = sf.climbable;
                    if (climb) mark(x, y, z, y, CLIMB);
                    List<Box> boxes = sf.boxes != null ? sf.boxes : Blocks.collision(w, x, y, z, st, null);
                    int ci = idx(x, y, z);
                    if (sf.boxes != null) {
                        if (!boxes.isEmpty()) {
                            solidLo[ci] = sf.lo;
                            solidHi[ci] = sf.hi;
                            solidMask[((x - x0) * sz + z - z0) * maskWords + (y - y0 >> 6)] |= 1L << y - y0;
                        }
                        full[ci] = sf.full;
                    } else {
                        for (Box b : boxes) {
                            solidLo[ci] = Float.isNaN(solidLo[ci]) ? (float) b.y0() : Math.min(solidLo[ci], (float) b.y0());
                            solidHi[ci] = Float.isNaN(solidHi[ci]) ? (float) b.y1() : Math.max(solidHi[ci], (float) b.y1());
                            solidMask[((x - x0) * sz + z - z0) * maskWords + (y - y0 >> 6)] |= 1L << y - y0;
                        }
                        full[ci] = boxes.size() == 1 && boxes.get(0).equals(UNIT);
                        sf.learn(w, st, boxes);
                    }
                    if (climb) continue; // the thin top of a ladder or vine is not a floor
                    for (Box b : boxes) {
                        double top = y + b.y1();
                        int cell = Mth.floor(top);
                        int above = idx(x, cell, z);
                        if (above < 0) continue;
                        if (cell == top && full[above]) continue; // buried
                        // the body as close to the block's middle as it can be while still resting on this box: on a
                        // thin box at the edge (an open trapdoor) the body has to overlap it, and then the box above counts
                        double cx = Math.max(x + b.x0() - 0.29, Math.min(x + 0.5, x + b.x1() + 0.29));
                        double cz = Math.max(z + b.z0() - 0.29, Math.min(z + 0.5, z + b.z1() + 0.29));
                        Box head = new Box(cx - 0.3, top + 1e-3, cz - 0.3, cx + 0.3, top + 1.5, cz + 0.3);
                        if (w.noCollision(head, null)) {
                            mark(x, cell, z, (float) top, GROUND);
                            int i = idx(x, cell, z);
                            // the block that sets the grip is the one half a block under your feet: a slab on ice slides
                            BlockState grip = w.get(x, Mth.floor(top - 0.5000001), z);
                            if (kind[i] == GROUND && stand[i] == (float) top)
                                floor[i] = floorOf(grip == null ? st : grip, w.get(x, cell, z));
                        } else markEdge(w, x, z, b, top, cell);
                    }
                }
    }

    /**
     * What findStandCells needs of a block state, worked out once: water, climbable, and (when the state's shape can't
     * depend on its neighbours or the position, which is so when it comes back as one of the shared lists or the
     * state's own boxes and the world has no custom shape for it) its collision boxes with their height range.
     */
    private static final class StateFacts {
        final boolean water, climbable;
        List<Box> boxes;
        boolean full;
        float lo = Float.NaN, hi = Float.NaN;

        StateFacts(World w, BlockState st) {
            water = "water".equals(w.fluid(st));
            climbable = w.climbable(st);
        }

        void learn(World w, BlockState st, List<Box> found) {
            if (w.custom(st.name) != null || !(found == Blocks.FULL || found == Blocks.EMPTY || found == st.boxes)) return;
            for (Box b : found) {
                lo = Float.isNaN(lo) ? (float) b.y0() : Math.min(lo, (float) b.y0());
                hi = Float.isNaN(hi) ? (float) b.y1() : Math.max(hi, (float) b.y1());
            }
            full = found.size() == 1 && found.get(0).equals(UNIT);
            boxes = found;
        }
    }

    /** Floor flags for standing on block st with block feet (maybe null) around the feet. */
    private static byte floorOf(BlockState st, BlockState feet) {
        byte f = 0;
        String n = st.name;
        if (n.equals("slime_block") || n.equals("hay_block") || n.equals("honey_block")) f |= SOFT;
        if (n.equals("slime_block")) f |= BOUNCE;
        if (feet != null && feet.name.equals("cobweb")) f |= SOFT;
        if (n.equals("blue_ice")) f |= BLUE_ICE;
        else if (n.equals("ice") || n.equals("packed_ice") || n.equals("frosted_ice")) f |= ICE;
        return f;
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

    /** Per column (x, z): the local y of every stand cell in it, so the search skips the empty heights. */
    private int[][] columns;

    private void indexColumns() {
        columns = new int[sx * sz][];
        int[] buf = new int[sy];
        for (int ix = 0; ix < sx; ix++)
            for (int iz = 0; iz < sz; iz++) {
                int n = 0;
                for (int iy = 0; iy < sy; iy++) if (kind[(ix * sy + iy) * sz + iz] != NONE) buf[n++] = iy;
                columns[ix * sz + iz] = Arrays.copyOf(buf, n);
            }
        // highest stand height per 4x4 tile of columns, so far tiles too low for a long jump are skipped whole
        tx = (sx + TILE - 1) / TILE;
        tz = (sz + TILE - 1) / TILE;
        tileTop = new float[tx * tz];
        Arrays.fill(tileTop, Float.NEGATIVE_INFINITY);
        for (int ix = 0; ix < sx; ix++)
            for (int iz = 0; iz < sz; iz++) {
                int[] col = columns[ix * sz + iz];
                if (col.length == 0) continue;
                int t = ix / TILE * tz + iz / TILE;
                tileTop[t] = Math.max(tileTop[t], stand[(ix * sy + col[col.length - 1]) * sz + iz]);
            }
    }

    private static final int TILE = 4;
    private int tx, tz;
    private float[] tileTop;

    private static final Box UNIT = new Box(0, 0, 0, 1, 1, 1);

    /**
     * No room above the middle of this surface (a window sill under a pane, a ledge under an overhang): try
     * standing on one of its edges with the body sticking out, and mark the cell the player's centre is in then.
     */
    private void markEdge(World w, int x, int z, Box b, double top, int cell) {
        double[] xs = {x + b.x0() - 0.29, x + (b.x0() + b.x1()) / 2, x + b.x1() + 0.29};
        double[] zs = {z + b.z0() - 0.29, z + (b.z0() + b.z1()) / 2, z + b.z1() + 0.29};
        // the same bodies EDGE_GRIP further onto the box: a spot counts only if both fit, so there is a window to land
        // in (on a wall's top beside a fence post on it, the only free spot was a hundredth of a block on the wall)
        double[] xg = {xs[0] + EDGE_GRIP, xs[1], xs[2] - EDGE_GRIP}, zg = {zs[0] + EDGE_GRIP, zs[1], zs[2] - EDGE_GRIP};
        // one shape lookup for all the bodies; each body then checks only the blocks noCollision would scan for it
        double lx = Double.POSITIVE_INFINITY, hx = Double.NEGATIVE_INFINITY, lz = Double.POSITIVE_INFINITY, hz = Double.NEGATIVE_INFINITY;
        for (double cx : xs) { lx = Math.min(lx, cx - 0.3); hx = Math.max(hx, cx + 0.3); }
        for (double cz : zs) { lz = Math.min(lz, cz - 0.3); hz = Math.max(hz, cz + 0.3); }
        List<World.Hit> hits = w.shapesIn(new Box(lx, top + 1e-3, lz, hx, top + 1.5, hz), null);
        for (int i = 0; i < 3; i++)
            for (int k = 0; k < 3; k++) {
                double cx = xs[i], cz = zs[k];
                Box body = new Box(cx - 0.3, top + 1e-3, cz - 0.3, cx + 0.3, top + 1.5, cz + 0.3);
                if (!free(hits, body)) continue;
                if (i != 1 || k != 1) {
                    Box grip = new Box(xg[i] - 0.3, top + 1e-3, zg[k] - 0.3, xg[i] + 0.3, top + 1.5, zg[k] + 0.3);
                    if (!free(hits, grip)) continue;
                }
                mark(Mth.floor(cx), cell, Mth.floor(cz), (float) top, GROUND, true);
            }
    }

    /** How much further onto a box than the very edge a body standing on its edge must also fit (blocks). */
    static final double EDGE_GRIP = 0.15;

    /** Same answer as w.noCollision(body, null), given every block touching a region that contains body. */
    private static boolean free(List<World.Hit> hits, Box body) {
        double e = World.EPS;
        int x0 = Mth.floor(body.x0() - e) - 1, x1 = Mth.floor(body.x1() + e) + 1;
        int y0 = Mth.floor(body.y0() - e) - 1, y1 = Mth.floor(body.y1() + e) + 1;
        int z0 = Mth.floor(body.z0() - e) - 1, z1 = Mth.floor(body.z1() + e) + 1;
        for (World.Hit h : hits) {
            if (h.x() < x0 || h.x() > x1 || h.y() < y0 || h.y() > y1 || h.z() < z0 || h.z() > z1) continue;
            for (Box m : h.boxes()) if (m.intersects(body)) return false;
        }
        return true;
    }

    private void search(Goal goal) {
        LongHeap open = new LongHeap();
        // the goal cell itself, plus a cell below it (goal given as the block you stand on)
        for (int gy : new int[]{goal.y(), goal.y() - 1, goal.y() + 1}) {
            int g = idx(goal.x(), gy, goal.z());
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
        if (coarse != null && (idx(goal.x(), goal.y(), goal.z()) < 0 || coarse.viaEdges())) {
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
                        dist[i] = (float) d;
                        open.add(entry(i, dist[i]));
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
        if (idx(goal.x(), goal.y(), goal.z()) < 0 && exitCell == null) {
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
            boolean boost = t.to() == null && t.boosts(speed, jumpBoost);
            if (t.to() == null && !boost) continue;
            List<Integer> from = new ArrayList<>();
            for (int x = t.x1(); x <= t.x2(); x++)
                for (int y = t.y1(); y <= t.y2(); y++)
                    for (int z = t.z1(); z <= t.z2(); z++) {
                        int i = idx(x, y, z);
                        if (i >= 0 && kind[i] == GROUND && Math.floor(stand[i] + 1e-3) == y) from.add(i);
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
                int i = boost ? -1 : idx((int) Math.floor(at[0]), (int) Math.floor(at[1]) + dy, (int) Math.floor(at[2]));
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
                        if (bd + runTime[nd2] >= tileMax[ti * tz + tk]) continue;
                        if (nd2 > REACH * REACH && tileTop[ti * tz + tk] + maxBounce < bh + dropFor[nd2]) continue;
                        for (int ix = ti * TILE; ix < Math.min(sx, ti * TILE + TILE); ix++)
                            for (int iz = tk * TILE; iz < Math.min(sz, tk * TILE + TILE); iz++) {
                                int c = ix * sz + iz, from = colStart[c], to = colStart[c + 1];
                                int ax = ix + x0, az = iz + z0;
                                int d2 = (ax - bx) * (ax - bx) + (az - bz) * (az - bz);
                                if (d2 > r * r) continue;
                                // no cost is below the straight run at top speed (plus the climb)
                                double run = runTime[d2];
                                if (bd + run >= colMax[c]) continue;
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
                                    if (bd + lb >= cdist[k]) continue;
                                    if (!noDeadEnds && dead(cell[k], bi)) continue;
                                    double cst = cost(ax, az, ah, ckind[k], cfloor[k], bx, bz, bh, bkind, drop, bounceA, bd, cdist[k]);
                                    if (cst < 0) continue;
                                    float nd = (float) (bd + cst);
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
        if (hd <= 1.5 && hd > 0 && !stepClear(ax, az, bx, bz, Math.max(ah, bh))) return -1;
        // two floors in one column (a roof over a room): only a ladder or water between them joins them, never a
        // step through the floor you stand on
        if (hd == 0 && (!soft || !fallOpen(bx, bz, Math.min(ah, bh) + 0.1, Math.max(ah, bh) - 0.01))) return -1;
        // pathClear looks at take-off height; dropping into b (a ladder or water too) the body
        // also needs a way down from there (not a roof over the floor it lands on): b's own column, or the column beside it on a's side all the way down, to slip
        // in under the ledge once the head is below it
        // down past a ladder: it holds you to 0.15 blocks a tick, falling or not, in the column you go down
        int ladders = up < -0.5 ? ladderBelow(bx, bz, bh, ah) : 0;
        if (hd > 0 && ah - bh > 0.3 && !fallOpen(bx, bz, bh + 1.8, ah + 1.5)) {
            int sx1 = bx - (int) Math.signum(dx), sz1 = bz - (int) Math.signum(dz);
            boolean viaX = dx != 0 && fallOpen(sx1, bz, bh, ah + 1.5), viaZ = dz != 0 && fallOpen(bx, sz1, bh, ah + 1.5);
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
        if (segmentClear(ax, az, bx, bz, ax, az, bx, bz, base) && endsClear(ax, az, ah, dx, dz, bx, bz, bh, dx, dz))
            return true;
        // round a corner only when one leg is a single block: a longer turn in the air can't be steered (a jump of
        // 4 one way then 2 the other cost whole plans before it was banned)
        if (dx != 0 && dz != 0 && Math.min(Math.abs(dx), Math.abs(dz)) <= 1) {
            if (segmentClear(ax, az, bx, az, ax, az, bx, bz, base) && segmentClear(bx, az, bx, bz, ax, az, bx, bz, base)
                    && endsClear(ax, az, ah, dx, 0, bx, bz, bh, 0, dz)) return true;
            if (segmentClear(ax, az, ax, bz, ax, az, bx, bz, base) && segmentClear(ax, bz, bx, bz, ax, az, bx, bz, base)
                    && endsClear(ax, az, ah, 0, dz, bx, bz, bh, dx, 0)) return true;
        }
        // a neo: one block to the side, along the wall and back in around its end
        int ox = Math.abs(dz) >= Math.abs(dx) ? 1 : 0, oz = 1 - ox;
        for (int side = -1; side <= 1; side += 2) {
            int px = ox * side, pz = oz * side;
            if (segmentClear(ax, az, ax + px, az + pz, ax, az, bx, bz, base)
                    && segmentClear(ax + px, az + pz, bx + px, bz + pz, ax, az, bx, bz, base)
                    && segmentClear(bx + px, bz + pz, bx, bz, ax, az, bx, bz, base)
                    && endsClear(ax, az, ah, px, pz, bx, bz, bh, -px, -pz)) {
                lastBent = true;
                return true;
            }
        }
        return false;
    }

    /**
     * True when a body at feet height {@code base} fits through every column the line from the middle of s to the
     * middle of e crosses (an exact grid walk). Where the line passes exactly through a corner it only touches the
     * two blocks beside it, so it is blocked only if both are. The take-off and landing cells a and b are left to
     * endsClear.
     */
    private boolean segmentClear(int sx, int sz, int ex, int ez, int ax, int az, int bx, int bz, double base) {
        double lo = base + 0.6, hi = base + 1.5; // step-up height to sneaking head height
        int nx = Math.abs(ex - sx), nz = Math.abs(ez - sz), stepX = Integer.signum(ex - sx), stepZ = Integer.signum(ez - sz);
        int x = sx, z = sz;
        if (!cellClear(x, z, ax, az, bx, bz, lo, hi)) return false;
        for (int ix = 0, iz = 0; ix < nx || iz < nz; ) {
            long cx = (1 + 2L * ix) * nz, cz = (1 + 2L * iz) * nx; // which boundary comes first, scaled to integers
            if (cx == cz) {
                if (!cellClear(x + stepX, z, ax, az, bx, bz, lo, hi) && !cellClear(x, z + stepZ, ax, az, bx, bz, lo, hi))
                    return false;
                x += stepX;
                z += stepZ;
                ix++;
                iz++;
            } else if (cx < cz) {
                x += stepX;
                ix++;
            } else {
                z += stepZ;
                iz++;
            }
            if (!cellClear(x, z, ax, az, bx, bz, lo, hi)) return false;
        }
        return true;
    }

    private boolean cellClear(int x, int z, int ax, int az, int bx, int bz, double lo, double hi) {
        if ((x == ax && z == az) || (x == bx && z == bz)) return true;
        return openBetween(x, z, lo, hi);
    }

    /** Per column, one bit per cell height that holds any collision box (solidLo set), so empty stretches are passed without a look at the big arrays. */
    private final int maskWords;
    private final long[] solidMask;

    /** Whether any cell of column (ix, iz) from height iy0 to iy1 (local, inclusive; the part outside the area ignored) holds a collision box. */
    private boolean anySolid(int ix, int iz, int iy0, int iy1) {
        iy0 = Math.max(iy0, 0);
        iy1 = Math.min(iy1, sy - 1);
        if (iy0 > iy1) return false;
        for (int wi = iy0 >> 6; wi <= iy1 >> 6; wi++) {
            int lo = Math.max(iy0, wi << 6) - (wi << 6), hi = Math.min(iy1, (wi << 6) + 63) - (wi << 6);
            long bits = hi - lo == 63 ? -1L : ((1L << hi - lo + 1) - 1) << lo;
            if ((solidMask[(ix * sz + iz) * maskWords + wi] & bits) != 0) return true;
        }
        return false;
    }

    /** openBetween for falling down a column: a ladder or vine there is something to climb down, not a lid. */
    private boolean fallOpen(int x, int z, double lo, double hi) {
        if (x >= x0 && z >= z0 && x < x0 + sx && z < z0 + sz && !anySolid(x - x0, z - z0, Mth.floor(lo) - y0, Mth.floor(hi - 1e-6) - y0))
            return true;
        for (int cy = Mth.floor(lo); cy <= Mth.floor(hi - 1e-6); cy++) {
            int i = idx(x, cy, z);
            if (i < 0 || Float.isNaN(solidLo[i]) || kind[i] == CLIMB) continue;
            if (cy + solidLo[i] < hi && cy + solidHi[i] > lo) return false;
        }
        return true;
    }

    /**
     * True when nothing solid in column x, z overlaps the heights lo to hi. A column outside the area is looked up
     * in the world itself: taken as open, a neo "around" a wall there would open a way that isn't there.
     */
    private boolean openBetween(int x, int z, double lo, double hi) {
        if (x < x0 || z < z0 || x >= x0 + sx || z >= z0 + sz)
            return w.collisionBoxes(new Box(x + 1e-7, lo + 1e-7, z + 1e-7, x + 1 - 1e-7, hi - 1e-7, z + 1 - 1e-7), null).isEmpty();
        if (!anySolid(x - x0, z - z0, Mth.floor(lo) - y0, Mth.floor(hi - 1e-6) - y0)) return true;
        for (int cy = Mth.floor(lo); cy <= Mth.floor(hi - 1e-6); cy++) {
            int i = idx(x, cy, z);
            if (i < 0 || Float.isNaN(solidLo[i])) continue;
            if (cy + solidLo[i] < hi && cy + solidHi[i] > lo) return false;
        }
        return true;
    }

    /**
     * segmentClear skips the take-off and landing cells; a thin barrier inside them (a closed door, a pane at the
     * edge of the block) is checked here, on the line leaving a in direction (dxa, dza) and entering b in direction
     * (dxb, dzb), over the first and last half block. Thin touching boxes, so a door 0.19 thick can't slip between,
     * kept inside the end cell so they don't clip the wall beside an opening.
     */
    private boolean endsClear(int ax, int az, double ah, int dxa, int dza, int bx, int bz, double bh, int dxb, int dzb) {
        for (int end = 0; end < 2; end++) {
            int x = end == 0 ? ax : bx, z = end == 0 ? az : bz;
            double base = end == 0 ? ah : bh; // near each end the feet are at about that end's height
            if (columnEmpty(x, z, base)) continue; // the usual case: open air
            int ox = end == 0 ? dxa : -dxb, oz = end == 0 ? dza : -dzb; // pointing out of the cell
            if (ox == 0 || oz == 0) {
                // along an axis (every L-shaped path): the same few answers over and over, so remember them
                int dir = ox > 0 ? 0 : ox < 0 ? 1 : oz > 0 ? 2 : 3;
                int k = idx(x, Mth.floor(base), z) * 4 + dir;
                if (axisEnd[k] == 0) axisEnd[k] = (byte) (lineClear(x, z, base, Integer.signum(ox), Integer.signum(oz)) ? 1 : 2);
                if (axisEnd[k] == 2) return false;
            } else {
                double len = Math.hypot(ox, oz);
                if (!lineClear(x, z, base, ox / len, oz / len)) return false;
            }
        }
        return true;
    }

    /** endsClear's answers along the axes per stand cell and direction (+x, -x, +z, -z): 0 unknown, 1 clear, 2 blocked. */
    private byte[] axisEnd;
    /** lineClear's collision boxes per column and feet block, fetched on first use. */
    private List<Box>[] columnBoxes;

    /** True when the thin line from the middle of cell x, z out in direction (ux, uz) is clear for half a block. */
    private boolean lineClear(int x, int z, double base, double ux, double uz) {
        // the probes stay inside this column: its boxes from the feet's block up, fetched once per stand cell
        int fb = Mth.floor(base), key = idx(x, fb, z);
        List<Box> solid = key >= 0 ? columnBoxes[key] : null;
        if (solid == null) {
            solid = w.collisionBoxes(new Box(x, fb, z, x + 1, fb + 3, z + 1), null);
            if (key >= 0) columnBoxes[key] = solid;
        }
        if (solid.isEmpty()) return true;
        for (double d = 0.05; d < 0.6; d += 0.1) {
            double cx = x + 0.5 + ux * d, cz = z + 0.5 + uz * d;
            Box b = new Box(Math.max(cx - 0.05, x), base + 0.6, Math.max(cz - 0.05, z),
                    Math.min(cx + 0.05, x + 1), base + 1.5, Math.min(cz + 0.05, z + 1));
            if (b.x0() < b.x1() && b.z0() < b.z1() && hits(solid, b)) return false;
        }
        return true;
    }

    /** Whether b overlaps any of the boxes: World.noCollision's test, for boxes already fetched around b. */
    private static boolean hits(List<Box> solid, Box b) {
        for (Box s : solid) if (s.intersects(b)) return true;
        return false;
    }

    /** True when nothing solid sits in column x, z between step-up and sneaking head height above {@code base}. */
    private boolean columnEmpty(int x, int z, double base) {
        if (x >= x0 && z >= z0 && x < x0 + sx && z < z0 + sz
                && !anySolid(x - x0, z - z0, Mth.floor(base + 0.6) - y0, Mth.floor(base + 1.5 - 1e-6) - y0)) return true;
        for (int cy = Mth.floor(base + 0.6); cy <= Mth.floor(base + 1.5 - 1e-6); cy++) {
            int i = idx(x, cy, z);
            if (i >= 0 && !Float.isNaN(solidLo[i])) return false;
        }
        return true;
    }

    /** True when a slim body (from step-up height to sneaking head height above {@code base}) can slide from cell a to b. */
    private boolean stepClear(int ax, int az, int bx, int bz, double base) {
        if (straightStepClear(ax, az, bx, bz, base)) return true;
        // a diagonal step past a block on one side bends round it, through the open side
        return ax != bx && az != bz
                && (straightStepClear(ax, az, bx, az, base) && straightStepClear(bx, az, bx, bz, base)
                || straightStepClear(ax, az, ax, bz, base) && straightStepClear(ax, bz, bx, bz, base));
    }

    private boolean straightStepClear(int ax, int az, int bx, int bz, double base) {
        double lx = ax + 0.5 + (bx - ax) / 4.0, lz = az + 0.5 + (bz - az) / 4.0;
        double hx = ax + 0.5 + (bx - ax) * 3 / 4.0, hz = az + 0.5 + (bz - az) * 3 / 4.0;
        List<Box> solid = w.collisionBoxes(new Box(Math.min(lx, hx) - 0.25, base + 0.6, Math.min(lz, hz) - 0.25,
                Math.max(lx, hx) + 0.25, base + 1.5, Math.max(lz, hz) + 0.25), null);
        if (solid.isEmpty()) return true;
        for (int k = 1; k <= 3; k++) {
            double cx = ax + 0.5 + (bx - ax) * k / 4.0, cz = az + 0.5 + (bz - az) * k / 4.0;
            if (hits(solid, new Box(cx - 0.25, base + 0.6, cz - 0.25, cx + 0.25, base + 1.5, cz + 0.25))) return false;
        }
        return true;
    }

    /** True when the goal lies outside this area and the player stands in its outer ring of columns. */
    boolean atExit(PlayerSim p, Goal goal) {
        if (idx(goal.x(), goal.y(), goal.z()) >= 0 || !(p.onGround || p.inWater)) return false;
        if (exitCell != null) {
            int i = under(p);
            // only where leaving is the guide's best way on: an edge cell whose route goes on inside the box isn't one
            return i >= 0 && exitCell[i] && next[i] < 0 && (p.bx() - x0 <= 0 || p.bz() - z0 <= 0 || p.bx() - x0 >= sx - 1 || p.bz() - z0 >= sz - 1);
        }
        return exit(goal, Math.max(0, Math.min(sx - 1, p.bx() - x0)), Math.max(0, Math.min(sz - 1, p.bz() - z0)))
                && (p.bx() - x0 <= 0 || p.bz() - z0 <= 0 || p.bx() - x0 >= sx - 1 || p.bz() - z0 >= sz - 1);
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
    private int under(PlayerSim p) {
        // on the ground the floor is right under the feet: a cell further down is another floor (a room under the
        // roof you stand on) and would make the roof look as good as the room
        int y = Mth.floor(p.y + 1e-6), best = -1, depth = p.onGround ? 1 : 6;
        for (int x = Mth.floor(p.x - 0.3); x <= Mth.floor(p.x + 0.3); x++)
            for (int z = Mth.floor(p.z - 0.3); z <= Mth.floor(p.z + 0.3); z++)
                for (int cy = y; cy >= y - depth; cy--) {
                    int i = idx(x, cy, z);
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
                        int i = idx(x, cy, z);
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

    /** The guide's own route from the cell under the player: {x, y, z, feet height, ticks to goal} per cell. */
    java.util.List<double[]> route(PlayerSim p) {
        java.util.List<double[]> out = new java.util.ArrayList<>();
        int i = -1;
        for (int cy = Mth.floor(p.y + 1e-6); cy >= Mth.floor(p.y) - 6 && i < 0; cy--) {
            int c = idx(p.bx(), cy, p.bz());
            if (c >= 0 && kind[c] != NONE) i = c;
        }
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
        int i = idx((int) e[0], (int) e[1], (int) e[2]);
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
                    int i = idx(x, y, z);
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
