package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Body;
import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.physics.Mth;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.Blocks;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The guide map's first half: where in an area one can stand (on what floor, in water, on a ladder), what is solid in
 * each cell, and the room checks between cells (a body fits through, a step slides past, a fall has no lid). All of
 * it depends on the blocks and the area alone, not on the goal, so {@link GuideCache} keeps it while the goal, the
 * bans or the player's effects change, and only {@link GuideMap}'s search, the second half, runs again. The room
 * checks remember what they looked up, which makes each later search on the same cells faster too.
 *
 * <p>A cell is named by its index in the box ({@link #idx}), but most of a box is air: what is known per stand cell is
 * kept per slot ({@link #slot}), and what is solid as a bit per cell, with heights only for the cells that aren't
 * full blocks. So the memory follows the cells one can stand in and the columns, not the box.
 */
final class StandCells {
    static final byte NONE = GuideMap.NONE, GROUND = GuideMap.GROUND, WATER = GuideMap.WATER, CLIMB = GuideMap.CLIMB;
    static final byte SOFT = GuideMap.SOFT, ICE = GuideMap.ICE, BLUE_ICE = GuideMap.BLUE_ICE, BOUNCE = GuideMap.BOUNCE;
    static final byte HALF = GuideMap.HALF, LIFT = GuideMap.LIFT, CRAWL = GuideMap.CRAWL, HONEY_WALL = GuideMap.HONEY_WALL;

    final int x0, y0, z0, sx, sy, sz;
    // per stand slot (see slot); over the whole box while the cells are being found
    float[] stand;   // feet height of the cell, NaN if you can't stand there
    byte[] kind;
    byte[] floor;
    /** The box indices of the slots, sorted: the stand cells, and the hazard cells mark left out (kind NONE), which forGoal may mark. */
    private int[] keys;
    /** Open addressing from a box index to its slot + 1 (0: free): from index * 0x9E3779B1 >>> slotShift on. */
    private int[] slotTable;
    private int slotShift;
    /**
     * What the cells are found for, besides the blocks: whether hazard cells are left out (see mark), and whether the
     * player's Fire Resistance outlasts any swim through lava (GuideParams.fireProof): then lava is water to them,
     * and fire and campfires are no hazards. And whether they wear leather boots: then powder snow is a floor from
     * above and a climb inside (PowderSnowBlock.getCollisionShape, LivingEntity.handleRelativeFrictionAndCalculateMovement).
     * And the avoid toggles as {@link Avoid#mask} bits: a cell whose body is in such a block, or stands on one, is left
     * out like a hazard's.
     */
    record Rules(boolean avoidHazards, boolean fireProof, boolean leatherBoots, int avoid) {
        Rules(boolean avoidHazards, boolean fireProof, boolean leatherBoots) {
            this(avoidHazards, fireProof, leatherBoots, 0);
        }
    }

    final Rules rules;
    /** Whether hazard cells are left out (see mark): rules.avoidHazards. */
    final boolean avoidHazards;
    /** The stand slots on soul sand or soul soil, where Soul Speed runs faster (JumpProfile.soulK). */
    java.util.BitSet soul;
    /** Over the box while the cells are found: the ground cells on a soul floor. */
    private java.util.BitSet soulBox;
    final World w;
    int standCells;
    /** The bounds it was made for. */
    final int[] bounds;
    /** Milliseconds it took to find the cells, and how many guide maps have used them (see GuideMap.standMs). */
    long buildMs;
    int maps;

    StandCells(World w, int[] bounds, boolean avoidHazards) {
        this(w, bounds, new Rules(avoidHazards, false, false));
    }

    StandCells(World w, int[] bounds, Rules rules) {
        long t0 = System.nanoTime();
        this.w = w;
        this.bounds = bounds.clone();
        this.rules = rules;
        this.avoidHazards = rules.avoidHazards();
        this.x0 = bounds[0];
        this.y0 = bounds[1];
        this.z0 = bounds[2];
        this.sx = bounds[3] - bounds[0] + 1;
        this.sy = bounds[4] - bounds[1] + 3; // room to stand on the top layer
        this.sz = bounds[5] - bounds[2] + 1;
        int n = sx * sy * sz;
        // found over the whole box first, then kept per stand cell (see compact)
        stand = new float[n];
        kind = new byte[n];
        floor = new byte[n];
        edgeSpot = new boolean[n];
        float[] lo = new float[n], hi = new float[n];
        Arrays.fill(lo, Float.NaN);
        Arrays.fill(hi, Float.NaN);
        Arrays.fill(stand, Float.NaN);
        maskWords = (sy + 63) >> 6;
        solidMask = new long[sx * sz * maskWords];
        fullMask = new long[sx * sz * maskWords];
        hazards = new ArrayList<>();
        soulBox = new java.util.BitSet();
        findStandCells(w, lo, hi);
        compact(lo, hi);
        indexColumns();
        axisEnd = new byte[stand.length * 4];
        @SuppressWarnings("unchecked") List<Box>[] cb = new List[stand.length];
        columnBoxes = cb;
        buildMs = (System.nanoTime() - t0) / 1_000_000;
    }

    /** A copy of c whose stand cells may still change (forGoal); what's solid, and the room checks, are shared. */
    private StandCells(StandCells c) {
        w = c.w;
        bounds = c.bounds;
        rules = c.rules;
        avoidHazards = c.avoidHazards;
        soul = c.soul;
        x0 = c.x0;
        y0 = c.y0;
        z0 = c.z0;
        sx = c.sx;
        sy = c.sy;
        sz = c.sz;
        stand = c.stand.clone();
        kind = c.kind.clone();
        floor = c.floor.clone();
        edgeSpot = c.edgeSpot.clone();
        keys = c.keys;
        slotTable = c.slotTable;
        slotShift = c.slotShift;
        maskWords = c.maskWords;
        solidMask = c.solidMask;
        fullMask = c.fullMask;
        solidStart = c.solidStart;
        partLo = c.partLo;
        partHi = c.partHi;
        hazards = c.hazards;
        standCells = c.standCells;
        axisEnd = c.axisEnd;
        columnBoxes = c.columnBoxes;
    }

    /**
     * These cells as a search toward goal g sees them: the goal's own cell counts even in a hazard (a berry bush
     * someone clicked on), as the planner gets there. The same cells unless a hazard was left out right there.
     */
    StandCells forGoal(Goal.Block g) {
        StandCells c = null;
        for (float[] m : hazards) {
            if ((int) m[0] != g.x() || (int) m[1] != g.y() || (int) m[2] != g.z()) continue;
            if (c == null) {
                c = new StandCells(this);
                c.goalX = g.x();
                c.goalY = g.y();
                c.goalZ = g.z();
            }
            c.mark((int) m[0], (int) m[1], (int) m[2], m[3], (byte) m[4], m[5] != 0);
        }
        if (c == null) return this;
        c.indexColumns();
        return c;
    }

    /** The length of every array these cells keep, by name (StandCellsTest checks they follow the cells, not the box). */
    java.util.Map<String, Integer> arrayLengths() {
        java.util.Map<String, Integer> out = new java.util.LinkedHashMap<>();
        out.put("keys", keys.length);
        out.put("slotTable", slotTable.length);
        out.put("stand", stand.length);
        out.put("kind", kind.length);
        out.put("floor", floor.length);
        out.put("edgeSpot", edgeSpot.length);
        out.put("solidMask", solidMask.length);
        out.put("fullMask", fullMask.length);
        out.put("solidStart", solidStart.length);
        out.put("partLo", partLo.length);
        out.put("partHi", partHi.length);
        out.put("axisEnd", axisEnd.length);
        out.put("columnBoxes", columnBoxes.length);
        out.put("columns", columns.length);
        out.put("colStart", colStart.length);
        out.put("colSlot", colSlot.length);
        out.put("tileTop", tileTop.length);
        return out;
    }

    /** The slot of cell i (a box index, see idx), or -1 when it is no stand cell (or -1 itself). */
    int slot(int i) {
        if (i < 0) return -1;
        for (int h = i * 0x9E3779B1 >>> slotShift; ; h = h + 1 & slotTable.length - 1) {
            int t = slotTable[h];
            if (t == 0) return -1;
            if (keys[t - 1] == i) return t - 1;
        }
    }

    /** The box index of slot s. */
    int key(int s) {
        return keys[s];
    }

    /** The kind of cell i (a box index), NONE where no one stands. */
    byte kindAt(int i) {
        int s = slot(i);
        return s < 0 ? NONE : kind[s];
    }

    int idx(int x, int y, int z) {
        int ix = x - x0, iy = y - y0, iz = z - z0;
        if (ix < 0 || iy < 0 || iz < 0 || ix >= sx || iy >= sy || iz >= sz) return -1;
        return (ix * sy + iy) * sz + iz;
    }

    /** Ground cells marked only by markEdge: the body stands on the edge of a box in a neighbouring column. */
    private boolean[] edgeSpot;

    /** Marks left out for a hazard, {x, y, z, height, kind, edge}: one of them may be a goal's own cell (see forGoal). */
    private final List<float[]> hazards;

    void mark(int x, int y, int z, float h, byte k) {
        mark(x, y, z, h, k, false);
    }

    void mark(int x, int y, int z, float h, byte k, boolean edge) {
        int i = idx(x, y, z);
        if (i < 0) return;
        // the planner never lets the body into lava, fire and the like (PlanSettings.avoidHazards), so nobody stands
        // there: a guide route through lava led into a lava-floored mineshaft with no way out
        if ((x != goalX || y != goalY || z != goalZ) && (avoidHazards && hazard(x, z, h, k) || avoided(x, z, h, k))) {
            hazards.add(new float[]{x, y, z, h, k, edge ? 1 : 0});
            return;
        }
        // ladders and water win over ground, a ladder over water (a waterlogged ladder climbs like one); between two
        // grounds a cell's own floor wins over an edge spot on a box next to it (a fence arm reaching to a landing
        // block's side stood 0.5 over it and made the landing look out of reach), else the higher surface wins
        int j = keys == null ? i : slot(i); // while the cells are found, the arrays are the box's
        if (j < 0) return;
        boolean grounds = k == GROUND && kind[j] == GROUND;
        if (kind[j] == NONE || (k != GROUND && kind[j] == GROUND) || (k == CLIMB && kind[j] == WATER)
                || (grounds && edge == edgeSpot[j] && h > stand[j]) || (grounds && !edge && edgeSpot[j])) {
            stand[j] = h;
            kind[j] = k;
            edgeSpot[j] = edge && k == GROUND;
            standCells++;
        }
    }

    /** The body standing at feet height h in column x, z is in lava, fire or the like, or on a lit campfire. */
    private boolean hazard(int x, int z, float h, byte k) {
        for (int hy = Mth.floor(h); hy <= Mth.floor(h + Body.CROUCH_EYE); hy++) {
            BlockState st = w.get(x, hy, z);
            if (st != null && Blocks.HAZARD_INSIDE.contains(st.name) && !out(st) && !fireProof(st)) return true;
            // a bubble column that drags you down to its floor (magma, mostly), where you can't swim up from
            if (st != null && st.is(BlockState.BUBBLE_DOWN)) return true;
        }
        // on a lit campfire too (the block the physics steps on, 0.2 under the feet), whichever set has it. Magma
        // stays: sneaking across it is safe, and the planner sneaks
        BlockState on = k == GROUND ? w.get(x, Mth.floor(h - 0.2), z) : null;
        if (on != null && on.is(BlockState.STALAGMITE)) return true; // a fall onto its tip hurts, however short
        return on != null && Blocks.HAZARD_STEP.contains(on.name) && !on.name.equals("magma_block") && !out(on)
                && !fireProof(on);
    }

    /** The body standing at feet height h in column x, z is in, or on, a block an avoid toggle keeps it from (Avoid). */
    private boolean avoided(int x, int z, float h, byte k) {
        int mask = rules.avoid();
        if (mask == 0) return false;
        if ((mask & Avoid.WATER) != 0 && k == WATER) return true;
        for (int hy = Mth.floor(h); hy <= Mth.floor(h + Body.CROUCH_EYE); hy++)
            if (Avoid.inside(mask, w.get(x, hy, z), rules.leatherBoots())) return true;
        return k == GROUND && Avoid.standing(mask, w.get(x, Mth.floor(h - 0.2), z));
    }

    /** Fire Resistance outlasting the way makes a fire block harmless (rules.fireProof). */
    private boolean fireProof(BlockState st) {
        return rules.fireProof() && st.is(BlockState.FIRE);
    }

    /** A campfire that isn't lit: it doesn't burn. */
    private static boolean out(BlockState st) {
        return st.name.endsWith("campfire") && "false".equals(st.prop("lit", "true"));
    }

    /** The goal's own cell: it counts even in a hazard (a berry bush someone clicked on), as the search reaches it. */
    private int goalX = Integer.MIN_VALUE, goalY, goalZ;

    /** Finds the stand cells and what is solid, over the whole box: lo and hi get each cell's collision heights. */
    private void findStandCells(World w, float[] lo, float[] hi) {
        // only the planning area, and top-down so the block above is known: under a full block nobody stands
        boolean[] full = new boolean[stand.length];
        java.util.Map<BlockState, StateFacts> facts = new java.util.IdentityHashMap<>();
        IntList honey = new IntList();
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
                    // with Fire Resistance to spare, lava is a slow water to swim through
                    if (sf.water || sf.lava && rules.fireProof()) mark(x, y, z, y, WATER);
                    boolean climb = sf.climbable;
                    if (climb) mark(x, y, z, y, CLIMB);
                    // in leather boots powder snow climbs (jump held, or a wall to push on) and its top is a floor
                    boolean powder = sf.powder && rules.leatherBoots();
                    if (powder) mark(x, y, z, y, CLIMB);
                    if (sf.honey) honey.add(x, y, z);
                    // a bubble column that lifts is a climb up (one that drags is water, and a hazard: see hazard)
                    if (sf.lift) {
                        mark(x, y, z, y, CLIMB);
                        int li = idx(x, y, z);
                        if (kind[li] == CLIMB && stand[li] == y) floor[li] |= LIFT;
                    }
                    List<Box> boxes = sf.boxes != null ? sf.boxes : Blocks.collision(w, x, y, z, st, null);
                    int ci = idx(x, y, z);
                    if (sf.boxes != null) {
                        if (!boxes.isEmpty()) {
                            lo[ci] = sf.lo;
                            hi[ci] = sf.hi;
                            solidMask[((x - x0) * sz + z - z0) * maskWords + (y - y0 >> 6)] |= 1L << y - y0;
                        }
                        full[ci] = sf.full;
                    } else {
                        for (Box b : boxes) {
                            lo[ci] = Float.isNaN(lo[ci]) ? (float) b.y0() : Math.min(lo[ci], (float) b.y0());
                            hi[ci] = Float.isNaN(hi[ci]) ? (float) b.y1() : Math.max(hi[ci], (float) b.y1());
                            solidMask[((x - x0) * sz + z - z0) * maskWords + (y - y0 >> 6)] |= 1L << y - y0;
                        }
                        full[ci] = boxes.size() == 1 && boxes.get(0).equals(UNIT);
                        sf.learn(w, st, boxes);
                    }
                    if (climb) continue; // the thin top of a ladder or vine is not a floor
                    for (Box b : powder ? Blocks.FULL : boxes) {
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
                            if (kind[i] == GROUND && stand[i] == (float) top) {
                                floor[i] = floorOf(grip == null ? st : grip, w.get(x, cell, z));
                                // Soul Speed reads the block half a block under the feet too (getBlockPosBelowThatAffectsMyMovement)
                                soulBox.set(i, (grip == null ? st : grip).is(BlockState.SOUL));
                            }
                        } else {
                            markEdge(w, x, z, b, top, cell);
                            // no room to stand, nor at an edge: room for the crawling body (0.6 high) is a crawl cell
                            int i = idx(x, cell, z);
                            if (kind[i] == NONE && w.noCollision(new Box(cx - 0.3, top + 1e-3, cz - 0.3, cx + 0.3, top + Body.SWIM_HEIGHT, cz + 0.3), null)) {
                                mark(x, cell, z, (float) top, GROUND);
                                if (kind[i] == GROUND && stand[i] == (float) top) {
                                    BlockState grip = w.get(x, Mth.floor(top - 0.5000001), z);
                                    floor[i] = (byte) (floorOf(grip == null ? st : grip, w.get(x, cell, z)) | CRAWL);
                                }
                            }
                        }
                    }
                }
        honeyWalls(honey);
    }

    /**
     * Marks the floors a slide down a honey wall ends on (HONEY_WALL): the floor beside a honey block whose face
     * reaches to 3 or less above it, so the slide (HoneyBlock.doSlideMovement, the fall distance kept at 0) ends in a
     * fall the floor takes without damage. Whether the face goes all the way up is left to the physics.
     */
    private void honeyWalls(IntList honey) {
        for (int h = 0; h < honey.n; h += 3) {
            int hx = honey.a[h], hy = honey.a[h + 1], hz = honey.a[h + 2];
            for (int d = 0; d < 4; d++) {
                int x = hx + (d == 0 ? 1 : d == 1 ? -1 : 0), z = hz + (d == 2 ? 1 : d == 3 ? -1 : 0);
                for (int cy = hy - 3; cy <= hy; cy++) {
                    int i = idx(x, cy, z);
                    if (i >= 0 && kind[i] == GROUND && stand[i] >= hy - 3 && stand[i] < hy + 1) floor[i] |= HONEY_WALL;
                }
            }
        }
    }

    /** A growing list of ints (block positions, three each). */
    private static final class IntList {
        int[] a = new int[48];
        int n;

        void add(int x, int y, int z) {
            if (n + 3 > a.length) a = Arrays.copyOf(a, a.length * 2);
            a[n++] = x;
            a[n++] = y;
            a[n++] = z;
        }
    }

    /**
     * What findStandCells needs of a block state, worked out once: water, climbable, and (when the state's shape can't
     * depend on its neighbours or the position, which is so when it comes back as one of the shared lists or the
     * state's own boxes and the world has no custom shape for it) its collision boxes with their height range.
     */
    private static final class StateFacts {
        final boolean water, lava, climbable, lift, powder, honey;
        List<Box> boxes;
        boolean full;
        float lo = Float.NaN, hi = Float.NaN;

        StateFacts(World w, BlockState st) {
            water = "water".equals(w.fluid(st));
            lava = "lava".equals(w.fluid(st));
            climbable = w.climbable(st);
            lift = st.is(BlockState.BUBBLE) && !st.is(BlockState.BUBBLE_DOWN);
            powder = st.is(BlockState.POWDER_SNOW);
            honey = st.is(BlockState.HONEY);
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
    static byte floorOf(BlockState st, BlockState feet) {
        byte f = 0;
        String n = st.name;
        if (n.equals("slime_block") || n.equals("hay_block") || n.equals("honey_block")) f |= SOFT;
        if (n.equals("slime_block")) f |= BOUNCE;
        // a cobweb stops a fall; powder snow takes it without damage (PowderSnowBlock.fallOn)
        if (feet != null && (feet.name.equals("cobweb") || feet.is(BlockState.POWDER_SNOW))) f |= SOFT;
        if (st.is(BlockState.BED)) f |= HALF;
        if (n.equals("blue_ice")) f |= BLUE_ICE;
        else if (n.equals("ice") || n.equals("packed_ice") || n.equals("frosted_ice")) f |= ICE;
        return f;
    }


    /**
     * From the whole box to the slots: the stand cells and the hazard cells left out, in box-index order, with their
     * facts, and the index from box index to slot. Of the solid cells only the ones that aren't full (0 to 1) keep
     * their heights, per column from the bottom up; a full one is a bit in fullMask.
     */
    private void compact(float[] lo, float[] hi) {
        int n = stand.length;
        int[] haz = new int[hazards.size()];
        for (int h = 0; h < haz.length; h++) {
            float[] m = hazards.get(h);
            haz[h] = idx((int) m[0], (int) m[1], (int) m[2]);
        }
        Arrays.sort(haz);
        int m = 0;
        for (int i = 0, h = 0; i < n; i++) {
            while (h < haz.length && haz[h] < i) h++;
            if (kind[i] != NONE || h < haz.length && haz[h] == i) m++;
        }
        keys = new int[m];
        for (int i = 0, h = 0, k = 0; i < n; i++) {
            while (h < haz.length && haz[h] < i) h++;
            if (kind[i] != NONE || h < haz.length && haz[h] == i) keys[k++] = i;
        }
        float[] st = new float[m];
        byte[] kd = new byte[m], fl = new byte[m];
        boolean[] es = new boolean[m];
        for (int k = 0; k < m; k++) {
            int i = keys[k];
            st[k] = stand[i];
            kd[k] = kind[i];
            fl[k] = floor[i];
            es[k] = edgeSpot[i];
        }
        stand = st;
        kind = kd;
        floor = fl;
        edgeSpot = es;
        soul = new java.util.BitSet(m);
        for (int i = soulBox.nextSetBit(0); i >= 0; i = soulBox.nextSetBit(i + 1)) {
            int k = Arrays.binarySearch(keys, i);
            if (k >= 0 && kind[k] == GROUND) soul.set(k);
        }
        soulBox = null;
        int cap = 2;
        while (cap < 2 * m) cap <<= 1;
        slotTable = new int[cap];
        slotShift = 32 - Integer.numberOfTrailingZeros(cap);
        for (int k = 0; k < m; k++) {
            int h = keys[k] * 0x9E3779B1 >>> slotShift;
            while (slotTable[h] != 0) h = h + 1 & cap - 1;
            slotTable[h] = k + 1;
        }
        int cols = sx * sz;
        solidStart = new int[cols + 1];
        for (int c = 0; c < cols; c++) {
            int part = 0;
            for (int wi = c * maskWords; wi < (c + 1) * maskWords; wi++)
                for (long bits = solidMask[wi]; bits != 0; bits &= bits - 1) {
                    int iy = (wi - c * maskWords << 6) + Long.numberOfTrailingZeros(bits), i = (c / sz * sy + iy) * sz + c % sz;
                    if (lo[i] == 0 && hi[i] == 1) fullMask[wi] |= 1L << iy;
                    else part++;
                }
            solidStart[c + 1] = solidStart[c] + part;
        }
        partLo = new float[solidStart[cols]];
        partHi = new float[solidStart[cols]];
        for (int c = 0, p = 0; c < cols; c++)
            for (int wi = c * maskWords; wi < (c + 1) * maskWords; wi++)
                for (long bits = solidMask[wi] & ~fullMask[wi]; bits != 0; bits &= bits - 1) {
                    int iy = (wi - c * maskWords << 6) + Long.numberOfTrailingZeros(bits), i = (c / sz * sy + iy) * sz + c % sz;
                    partLo[p] = lo[i];
                    partHi[p++] = hi[i];
                }
    }

    /** Per column (x, z): the local y of every stand cell in it, so the search skips the empty heights. */
    int[][] columns;
    /** Where each column's stand cells start in colSlot, and their slots, column by column and up each column. */
    int[] colStart, colSlot;

    private static final int[] NO_CELLS = new int[0];

    private void indexColumns() {
        int cols = sx * sz;
        colStart = new int[cols + 1];
        for (int k = 0; k < keys.length; k++)
            if (kind[k] != NONE) colStart[keys[k] / (sy * sz) * sz + keys[k] % sz + 1]++;
        for (int c = 0; c < cols; c++) colStart[c + 1] += colStart[c];
        // the slots are in box-index order, so up each column
        colSlot = new int[colStart[cols]];
        int[] at = Arrays.copyOf(colStart, cols);
        for (int k = 0; k < keys.length; k++)
            if (kind[k] != NONE) colSlot[at[keys[k] / (sy * sz) * sz + keys[k] % sz]++] = k;
        columns = new int[cols][];
        for (int c = 0; c < cols; c++) {
            int[] col = colStart[c + 1] == colStart[c] ? NO_CELLS : new int[colStart[c + 1] - colStart[c]];
            for (int j = 0; j < col.length; j++) col[j] = keys[colSlot[colStart[c] + j]] / sz % sy;
            columns[c] = col;
        }
        // highest stand height per 4x4 tile of columns, so far tiles too low for a long jump are skipped whole
        tx = (sx + TILE - 1) / TILE;
        tz = (sz + TILE - 1) / TILE;
        tileTop = new float[tx * tz];
        Arrays.fill(tileTop, Float.NEGATIVE_INFINITY);
        for (int c = 0; c < cols; c++) {
            if (colStart[c + 1] == colStart[c]) continue;
            int t = c / sz / TILE * tz + c % sz / TILE;
            tileTop[t] = Math.max(tileTop[t], stand[colSlot[colStart[c + 1] - 1]]);
        }
    }

    static final int TILE = 4;
    int tx, tz;
    float[] tileTop;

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


    /**
     * True when a body at feet height {@code base} fits through every column the line from the middle of s to the
     * middle of e crosses (an exact grid walk). Where the line passes exactly through a corner it only touches the
     * two blocks beside it, so it is blocked only if both are. The take-off and landing cells a and b are left to
     * endsClear.
     */
    boolean segmentClear(int sx, int sz, int ex, int ez, int ax, int az, int bx, int bz, double base) {
        double lo = base + Body.STEP, hi = base + Body.SNEAK_HEIGHT; // step-up height to sneaking head height
        return Geometry.segmentClear(sx, sz, ex, ez, true, true, (x, z) -> cellClear(x, z, ax, az, bx, bz, lo, hi));
    }

    private boolean cellClear(int x, int z, int ax, int az, int bx, int bz, double lo, double hi) {
        if ((x == ax && z == az) || (x == bx && z == bz)) return true;
        return openBetween(x, z, lo, hi);
    }

    /** Per column, one bit per cell height that holds any collision box, so empty stretches are passed at once. */
    private final int maskWords;
    private final long[] solidMask;
    /** Per column like solidMask: the cells whose boxes span exactly 0 to 1 (a full block, a chest-high pile is not). */
    private final long[] fullMask;
    /** Per column, where its partial solid cells (in solidMask, not in fullMask) start in partLo and partHi. */
    private int[] solidStart;
    /** The lowest and highest collision height (local 0..1.5) inside each partial solid cell, per column from the bottom. */
    private float[] partLo, partHi;

    /** Lowest collision height inside cell i (a box index; local 0..1.5), NaN if it holds none. */
    float solidLo(int i) {
        return solidLo(i / (sy * sz), i / sz % sy, i % sz);
    }

    /** Highest collision height inside cell i (a box index; local 0..1.5), NaN if it holds none. */
    float solidHi(int i) {
        return solidHi(i / (sy * sz), i / sz % sy, i % sz);
    }

    private float solidLo(int ix, int iy, int iz) {
        int c = ix * sz + iz, wi = c * maskWords + (iy >> 6);
        if ((solidMask[wi] & 1L << iy) == 0) return Float.NaN;
        return (fullMask[wi] & 1L << iy) != 0 ? 0 : partLo[part(c, iy)];
    }

    private float solidHi(int ix, int iy, int iz) {
        int c = ix * sz + iz, wi = c * maskWords + (iy >> 6);
        if ((solidMask[wi] & 1L << iy) == 0) return Float.NaN;
        return (fullMask[wi] & 1L << iy) != 0 ? 1 : partHi[part(c, iy)];
    }

    /** Where partial cell iy of column c is kept in partLo and partHi. */
    private int part(int c, int iy) {
        int p = solidStart[c], wi = c * maskWords;
        for (int k = 0; k < iy >> 6; k++) p += Long.bitCount(solidMask[wi + k] & ~fullMask[wi + k]);
        return p + Long.bitCount(solidMask[wi + (iy >> 6)] & ~fullMask[wi + (iy >> 6)] & (1L << iy) - 1);
    }

    /** Whether cell (ix, iy, iz) of the area (local) holds a collision box. */
    private boolean solidAt(int ix, int iy, int iz) {
        return (solidMask[(ix * sz + iz) * maskWords + (iy >> 6)] & 1L << iy) != 0;
    }

    /** Whether any cell of column (ix, iz) from height iy0 to iy1 (local, inclusive; the part outside the area ignored) holds a collision box. */
    boolean anySolid(int ix, int iz, int iy0, int iy1) {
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
    boolean fallOpen(int x, int z, double lo, double hi) {
        if (x < x0 || z < z0 || x >= x0 + sx || z >= z0 + sz) return true;
        int ix = x - x0, iz = z - z0;
        if (!anySolid(ix, iz, Mth.floor(lo) - y0, Mth.floor(hi - 1e-6) - y0)) return true;
        for (int cy = Mth.floor(lo); cy <= Mth.floor(hi - 1e-6); cy++) {
            int iy = cy - y0;
            if (iy < 0 || iy >= sy || !solidAt(ix, iy, iz) || kindAt(idx(x, cy, z)) == CLIMB) continue;
            if (cy + solidLo(ix, iy, iz) < hi && cy + solidHi(ix, iy, iz) > lo) return false;
        }
        return true;
    }

    /**
     * True when nothing solid in column x, z overlaps the heights lo to hi. A column outside the area is looked up
     * in the world itself: taken as open, a neo "around" a wall there would open a way that isn't there.
     */
    boolean openBetween(int x, int z, double lo, double hi) {
        if (x < x0 || z < z0 || x >= x0 + sx || z >= z0 + sz)
            return w.collisionBoxes(new Box(x + 1e-7, lo + 1e-7, z + 1e-7, x + 1 - 1e-7, hi - 1e-7, z + 1 - 1e-7), null).isEmpty();
        int ix = x - x0, iz = z - z0;
        if (!anySolid(ix, iz, Mth.floor(lo) - y0, Mth.floor(hi - 1e-6) - y0)) return true;
        for (int cy = Mth.floor(lo); cy <= Mth.floor(hi - 1e-6); cy++) {
            int iy = cy - y0;
            if (iy < 0 || iy >= sy || !solidAt(ix, iy, iz)) continue;
            if (cy + solidLo(ix, iy, iz) < hi && cy + solidHi(ix, iy, iz) > lo) return false;
        }
        return true;
    }

    /**
     * segmentClear skips the take-off and landing cells; a thin barrier inside them (a closed door, a pane at the
     * edge of the block) is checked here, on the line leaving a in direction (dxa, dza) and entering b in direction
     * (dxb, dzb), over the first and last half block. Thin touching boxes, so a door 0.19 thick can't slip between,
     * kept inside the end cell so they don't clip the wall beside an opening.
     */
    boolean endsClear(int ax, int az, double ah, int dxa, int dza, int bx, int bz, double bh, int dxb, int dzb) {
        for (int end = 0; end < 2; end++) {
            int x = end == 0 ? ax : bx, z = end == 0 ? az : bz;
            double base = end == 0 ? ah : bh; // near each end the feet are at about that end's height
            if (columnEmpty(x, z, base)) continue; // the usual case: open air
            int ox = end == 0 ? dxa : -dxb, oz = end == 0 ? dza : -dzb; // pointing out of the cell
            if (ox == 0 || oz == 0) {
                // along an axis (every L-shaped path): the same few answers over and over, so remember them
                int dir = ox > 0 ? 0 : ox < 0 ? 1 : oz > 0 ? 2 : 3, s = slot(idx(x, Mth.floor(base), z));
                if (s < 0) {
                    if (!lineClear(x, z, base, Integer.signum(ox), Integer.signum(oz))) return false;
                    continue;
                }
                int k = s * 4 + dir;
                if (axisEnd[k] == 0) axisEnd[k] = (byte) (lineClear(x, z, base, Integer.signum(ox), Integer.signum(oz)) ? 1 : 2);
                if (axisEnd[k] == 2) return false;
            } else {
                double len = Math.hypot(ox, oz);
                if (!lineClear(x, z, base, ox / len, oz / len)) return false;
            }
        }
        return true;
    }

    /** endsClear's answers along the axes per stand slot and direction (+x, -x, +z, -z): 0 unknown, 1 clear, 2 blocked. */
    private final byte[] axisEnd;
    /** lineClear's collision boxes per stand slot (its column from the feet block up), fetched on first use. */
    private final List<Box>[] columnBoxes;

    /** True when the thin line from the middle of cell x, z out in direction (ux, uz) is clear for half a block. */
    private boolean lineClear(int x, int z, double base, double ux, double uz) {
        // the probes stay inside this column: its boxes from the feet's block up, fetched once per stand cell
        int fb = Mth.floor(base), key = slot(idx(x, fb, z));
        List<Box> solid = key >= 0 ? columnBoxes[key] : null;
        if (solid == null) {
            solid = w.collisionBoxes(new Box(x, fb, z, x + 1, fb + 3, z + 1), null);
            if (key >= 0) columnBoxes[key] = solid;
        }
        if (solid.isEmpty()) return true;
        for (double d = 0.05; d < Body.WIDTH; d += 0.1) {
            double cx = x + 0.5 + ux * d, cz = z + 0.5 + uz * d;
            Box b = new Box(Math.max(cx - 0.05, x), base + Body.STEP, Math.max(cz - 0.05, z),
                    Math.min(cx + 0.05, x + 1), base + Body.SNEAK_HEIGHT, Math.min(cz + 0.05, z + 1));
            if (b.x0() < b.x1() && b.z0() < b.z1() && hits(solid, b)) return false;
        }
        return true;
    }

    /**
     * True when the solid cells show that World.collisionBoxes would find nothing in this region: no cell it would
     * scan (the columns the region spans, from a block under it, as fences reach 1.5 up) holds a collision box. False
     * when that can't be told: part of the scan is outside the area, or the world has shapes reaching out of their
     * block.
     */
    private boolean nothingSolid(double rx0, double ry0, double rz0, double rx1, double ry1, double rz1) {
        if (w.wide()) return false;
        double e = World.EPS;
        int cx0 = Mth.floor(rx0 - e) - x0, cx1 = Mth.floor(rx1 + e) - x0;
        int cy0 = Mth.floor(ry0 - e) - 1 - y0, cy1 = Mth.floor(ry1 + e) - y0;
        int cz0 = Mth.floor(rz0 - e) - z0, cz1 = Mth.floor(rz1 + e) - z0;
        if (cx0 < 0 || cy0 < 0 || cz0 < 0 || cx1 >= sx || cy1 >= sy || cz1 >= sz) return false;
        for (int ix = cx0; ix <= cx1; ix++)
            for (int iz = cz0; iz <= cz1; iz++)
                if (anySolid(ix, iz, cy0, cy1)) return false;
        return true;
    }

    /** Whether b overlaps any of the boxes: World.noCollision's test, for boxes already fetched around b. */
    private static boolean hits(List<Box> solid, Box b) {
        for (Box s : solid) if (s.intersects(b)) return true;
        return false;
    }

    /** True when nothing solid sits in column x, z between step-up and sneaking head height above {@code base}. */
    private boolean columnEmpty(int x, int z, double base) {
        // a column outside the area has no cells here: empty, as before the cells were kept per column
        if (x < x0 || z < z0 || x >= x0 + sx || z >= z0 + sz) return true;
        return !anySolid(x - x0, z - z0, Mth.floor(base + Body.STEP) - y0, Mth.floor(base + Body.SNEAK_HEIGHT - 1e-6) - y0);
    }

    /** True when a slim body (from step-up height to sneaking head height above {@code base}) can slide from cell a to b. */
    boolean stepClear(int ax, int az, int bx, int bz, double base) {
        return slideClear(ax, az, bx, bz, base + Body.STEP, base + Body.SNEAK_HEIGHT);
    }

    /**
     * True when a swimmer's body (Body.SWIM_HEIGHT high, its feet at {@code base}) can slide from cell a to b: under
     * water, through a gap one block high that only the swimming pose fits.
     */
    boolean swimClear(int ax, int az, int bx, int bz, double base) {
        return slideClear(ax, az, bx, bz, base + 0.01, base + Body.SWIM_HEIGHT);
    }

    /** True when a slim body from height lo to hi can slide from cell a to b. */
    private boolean slideClear(int ax, int az, int bx, int bz, double lo, double hi) {
        if (straightClear(ax, az, bx, bz, lo, hi)) return true;
        // a diagonal step past a block on one side bends round it, through the open side
        return ax != bx && az != bz
                && (straightClear(ax, az, bx, az, lo, hi) && straightClear(bx, az, bx, bz, lo, hi)
                || straightClear(ax, az, ax, bz, lo, hi) && straightClear(ax, bz, bx, bz, lo, hi));
    }

    private boolean straightClear(int ax, int az, int bx, int bz, double lo, double hi) {
        double lx = ax + 0.5 + (bx - ax) / 4.0, lz = az + 0.5 + (bz - az) / 4.0;
        double hx = ax + 0.5 + (bx - ax) * 3 / 4.0, hz = az + 0.5 + (bz - az) * 3 / 4.0;
        double rx0 = Math.min(lx, hx) - 0.25, rz0 = Math.min(lz, hz) - 0.25, rx1 = Math.max(lx, hx) + 0.25, rz1 = Math.max(lz, hz) + 0.25;
        if (nothingSolid(rx0, lo, rz0, rx1, hi, rz1)) return true;
        List<Box> solid = w.collisionBoxes(new Box(rx0, lo, rz0, rx1, hi, rz1), null);
        if (solid.isEmpty()) return true;
        for (int k = 1; k <= 3; k++) {
            double cx = ax + 0.5 + (bx - ax) * k / 4.0, cz = az + 0.5 + (bz - az) * k / 4.0;
            if (hits(solid, new Box(cx - 0.25, lo, cz - 0.25, cx + 0.25, hi, cz + 0.25))) return false;
        }
        return true;
    }

}
