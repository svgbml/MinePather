package io.github.svgbml.minepather.core.plan;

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
 */
final class StandCells {
    static final byte NONE = GuideMap.NONE, GROUND = GuideMap.GROUND, WATER = GuideMap.WATER, CLIMB = GuideMap.CLIMB;
    static final byte SOFT = GuideMap.SOFT, ICE = GuideMap.ICE, BLUE_ICE = GuideMap.BLUE_ICE, BOUNCE = GuideMap.BOUNCE;

    final int x0, y0, z0, sx, sy, sz;
    final float[] stand;   // feet height of the cell, NaN if you can't stand there
    final byte[] kind;
    final byte[] floor;
    final float[] solidLo, solidHi; // lowest/highest collision height inside each cell (local 0..1.5), NaN if empty
    /** Whether hazard cells are left out (see mark). */
    final boolean avoidHazards;
    final World w;
    int standCells;
    /** The bounds it was made for. */
    final int[] bounds;

    StandCells(World w, int[] bounds, boolean avoidHazards) {
        this.w = w;
        this.bounds = bounds.clone();
        this.avoidHazards = avoidHazards;
        this.x0 = bounds[0];
        this.y0 = bounds[1];
        this.z0 = bounds[2];
        this.sx = bounds[3] - bounds[0] + 1;
        this.sy = bounds[4] - bounds[1] + 3; // room to stand on the top layer
        this.sz = bounds[5] - bounds[2] + 1;
        int n = sx * sy * sz;
        stand = new float[n];
        kind = new byte[n];
        floor = new byte[n];
        edgeSpot = new boolean[n];
        solidLo = new float[n];
        solidHi = new float[n];
        Arrays.fill(solidLo, Float.NaN);
        Arrays.fill(solidHi, Float.NaN);
        Arrays.fill(stand, Float.NaN);
        maskWords = (sy + 63) >> 6;
        solidMask = new long[sx * sz * maskWords];
        hazards = new ArrayList<>();
        findStandCells(w);
        indexColumns();
        axisEnd = new byte[n * 4];
        @SuppressWarnings("unchecked") List<Box>[] cb = new List[n];
        columnBoxes = cb;
    }

    /** A copy of c whose stand cells may still change (forGoal); what's solid, and the room checks, are shared. */
    private StandCells(StandCells c) {
        w = c.w;
        bounds = c.bounds;
        avoidHazards = c.avoidHazards;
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
        solidLo = c.solidLo;
        solidHi = c.solidHi;
        maskWords = c.maskWords;
        solidMask = c.solidMask;
        hazards = c.hazards;
        standCells = c.standCells;
        axisEnd = c.axisEnd;
        columnBoxes = c.columnBoxes;
    }

    /**
     * These cells as a search toward goal g sees them: the goal's own cell counts even in a hazard (a berry bush
     * someone clicked on), as the planner gets there. The same cells unless a hazard was left out right there.
     */
    StandCells forGoal(Goal g) {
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

    int idx(int x, int y, int z) {
        int ix = x - x0, iy = y - y0, iz = z - z0;
        if (ix < 0 || iy < 0 || iz < 0 || ix >= sx || iy >= sy || iz >= sz) return -1;
        return (ix * sy + iy) * sz + iz;
    }

    /** Ground cells marked only by markEdge: the body stands on the edge of a box in a neighbouring column. */
    private final boolean[] edgeSpot;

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
        if (avoidHazards && (x != goalX || y != goalY || z != goalZ) && hazard(x, z, h, k)) {
            hazards.add(new float[]{x, y, z, h, k, edge ? 1 : 0});
            return;
        }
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

    /** The body standing at feet height h in column x, z is in lava, fire or the like, or on a lit campfire. */
    private boolean hazard(int x, int z, float h, byte k) {
        for (int hy = Mth.floor(h); hy <= Mth.floor(h + 1.79); hy++) {
            BlockState st = w.get(x, hy, z);
            if (st != null && Blocks.HAZARD_INSIDE.contains(st.name) && !out(st)) return true;
        }
        // on a lit campfire too (the block the physics steps on, 0.2 under the feet), whichever set has it. Magma
        // stays: sneaking across it is safe, and the planner sneaks
        BlockState on = k == GROUND ? w.get(x, Mth.floor(h - 0.2), z) : null;
        return on != null && Blocks.HAZARD_STEP.contains(on.name) && !on.name.equals("magma_block") && !out(on);
    }

    /** A campfire that isn't lit: it doesn't burn. */
    private static boolean out(BlockState st) {
        return st.name.endsWith("campfire") && "false".equals(st.prop("lit", "true"));
    }

    /** The goal's own cell: it counts even in a hazard (a berry bush someone clicked on), as the search reaches it. */
    private int goalX = Integer.MIN_VALUE, goalY, goalZ;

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


    /** Per column (x, z): the local y of every stand cell in it, so the search skips the empty heights. */
    int[][] columns;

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
    boolean openBetween(int x, int z, double lo, double hi) {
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
    boolean endsClear(int ax, int az, double ah, int dxa, int dza, int bx, int bz, double bh, int dxb, int dzb) {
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
    boolean stepClear(int ax, int az, int bx, int bz, double base) {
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

}
