package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Body;
import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.physics.Mth;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.Blocks;
import io.github.svgbml.minepather.core.world.World;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A rough map of a large area (several hundred blocks across) for long routes: per column only the heights you can
 * stand at, joined by steps, short jumps in the eight compass directions, drops, swimming and climbing, and a
 * backward search from the goal over them. It ignores the shape of thin blocks and the jump arc, so it is optimistic
 * like the {@link GuideMap}, but it costs a few bytes per column instead of per block, so it reaches much further.
 * <p>
 * The planner uses it for two things a straight line gets wrong: where to put the planning box (along the rough
 * route, so a way that winds far from both start and goal is inside it), and how good each way out of the box is
 * when the goal lies beyond it (a long wall across the way sends you round its end, not into it).
 */
public final class CoarseMap {
    static final byte GROUND = 1, WATER = 2, CLIMB = 3;
    /** Furthest jump looked at, in blocks along an axis (diagonals one less). */
    static final int JUMP = 5;
    /** Furthest jump looked at off the lines: 1 across and 4 on, 2 and 3 (the longest jumps are along the lines). */
    static final double KNIGHT = 4.3;

    /** The jump directions in the order the search tries them: every neighbour, the eight compass lines and the offsets between them. */
    private static final int[] DX, DZ;
    private static final double[] HD, SPAN;
    private static final int DIRS;
    private static final int REACH_SLOTS = 1024;

    static {
        int[] tx = new int[(2 * JUMP + 1) * (2 * JUMP + 1)], tz = new int[tx.length];
        int k = 0;
        for (int dx = -JUMP; dx <= JUMP; dx++)
            for (int dz = -JUMP; dz <= JUMP; dz++) {
                if (dx == 0 && dz == 0) continue;
                int adx = Math.abs(dx), adz = Math.abs(dz);
                boolean line = dx == 0 || dz == 0 || adx == adz;
                // off the eight lines (one across and three on, ...): as far as the lines reach
                if (!line && Math.max(adx, adz) > 1 && Math.hypot(adx, adz) > KNIGHT) continue;
                if (adx == adz && adx > JUMP - 1) continue;
                tx[k] = dx;
                tz[k++] = dz;
            }
        DIRS = k;
        DX = Arrays.copyOf(tx, k);
        DZ = Arrays.copyOf(tz, k);
        HD = new double[k];
        SPAN = new double[k];
        for (int d = 0; d < k; d++) {
            int adx = Math.abs(DX[d]), adz = Math.abs(DZ[d]);
            HD[d] = Math.sqrt(DX[d] * DX[d] + DZ[d] * DZ[d]);
            SPAN[d] = adx >= 1 && adz >= 1 ? Math.hypot(adx - 1, adz - 1) + 1 : HD[d];
        }
    }

    public final int x0, z0, sx, sz, yLo, yHi;
    /** Per column (x * sz + z): its floors are first[c] .. first[c + 1] - 1, lowest first. */
    private final int[] first;
    private final float[] feet;
    private final byte[] kind;
    private final float[] dist;
    private final int[] next;
    /** The column of each node. */
    private final int[] col;
    /**
     * Thin panels along a block's side (a door, an open trapdoor), per column * height + (y - yLo): the sides they
     * stand on ({@link #N} ...). They aren't solid: the rest of the block is room to stand in and to walk along
     * them, but nothing gets across the side they're on. Few, so kept by key; panelCol says which columns have any.
     */
    private final java.util.HashMap<Integer, Integer> panels = new java.util.HashMap<>();
    private final boolean[] panelCol;
    static final int N = 1, S = 2, W = 4, E = 8;
    /** Blocks with any collision box, as bits per (column, y - yLo). */
    private final long[] solid;
    /**
     * Of those, the low ones: nothing higher than half a block (snow layers, a carpet, a bottom slab). In the cell the
     * body's bottom is in, they are under it when it is half a block up or more ({@link #lowCell}).
     */
    private final long[] low;
    /** The cell index (from yLo) the clearance checks may pass low blocks in, or -1; set per pair of nodes. */
    private int lowCell = -1;
    private final int height, words;
    private final double maxDrop;
    /** The jump and run numbers of the player it was made for (jump boost, speed), as the guide map uses them. */
    final JumpProfile pf;
    private final int[] limits;
    /** Nodes the searches took out of the queue to go on from: each at most once per search. */
    int expansions;
    /** Whether the player had no way to the goal (or the goal's side) in this area, so every side counts as a way out. */
    private boolean viaEdges, approach;
    final Goal goal;
    /**
     * The block that stands in for the goal (Goal.nearest of the player, or of the area's middle without one): the
     * straight line from the ways out ends there. The goal itself for a block.
     */
    final Goal.Block aim;
    /** The node the backward search started from (the goal's floor), or -1 when the goal is outside. */
    private final int goalNode;
    /** For a goal other than a block: every node it holds, where the backward search starts (null for a block). */
    private java.util.BitSet goalNodes;

    /**
     * @param bounds {minX, minY, minZ, maxX, maxY, maxZ}: the area to map (inclusive)
     * @param maxDrop the highest drop allowed, as in the guide map
     */
    public CoarseMap(World w, int[] bounds, Goal goal, double maxDrop) {
        this(w, bounds, goal, maxDrop, null);
    }

    /**
     * For a player at {@code from}: when the goal lies outside the area and no way out on its sides connects to the
     * player, the other sides count too (the way may lead out sideways first).
     */
    public CoarseMap(World w, int[] bounds, Goal goal, double maxDrop, PlayerSim from) {
        this(w, bounds, null, goal, maxDrop, from);
    }

    /**
     * As above, in a map that ends at {@code limits} ({minX, minY, minZ, maxX, maxY, maxZ}, or null for none): a side
     * of the area on a limit is no way out, there is nothing past it.
     */
    public CoarseMap(World w, int[] bounds, int[] limits, Goal goal, double maxDrop, PlayerSim from) {
        this.limits = limits;
        this.x0 = bounds[0];
        this.z0 = bounds[2];
        this.sx = bounds[3] - bounds[0] + 1;
        this.sz = bounds[5] - bounds[2] + 1;
        this.yLo = bounds[1];
        this.yHi = bounds[4] + 2;
        this.height = yHi - yLo + 1;
        this.maxDrop = maxDrop;
        this.goal = goal;
        this.aim = from != null ? goal.nearest(w, from.bx(), from.by(), from.bz())
                : goal.nearest(w, x0 + sx / 2, (yLo + yHi) / 2, z0 + sz / 2);
        this.pf = from == null ? JumpProfile.PLAIN : JumpProfile.of(from);
        words = (height + 63) >> 6;
        solid = new long[sx * sz * words];
        low = new long[sx * sz * words];
        panelCol = new boolean[sx * sz];
        first = new int[sx * sz + 1];
        // pass 1: solid blocks, and the floors per column into growing arrays
        float[] fb = new float[sx * sz * 2];
        byte[] kb = new byte[fb.length];
        int n = 0;
        Map<BlockState, Info> infos = new HashMap<>();
        float[] colFeet = new float[height + 1];
        byte[] colKind = new byte[height + 1];
        // each block is read once: the later steps use what this one saw
        Info[] cell = new Info[height];
        BlockState lastSt = null;
        Info lastInfo = null;
        for (int ix = 0; ix < sx; ix++)
            for (int iz = 0; iz < sz; iz++) {
                int c = ix * sz + iz, x = ix + x0, z = iz + z0;
                first[c] = n;
                for (int i = 0; i < height; i++) {
                    BlockState st = w.get(x, yLo + i, z);
                    Info t = null;
                    if (st != null) {
                        if (st == lastSt) t = lastInfo;
                        else {
                            t = infos.get(st);
                            if (t == null) infos.put(st, t = info(w, st));
                            lastSt = st;
                            lastInfo = t;
                        }
                    }
                    cell[i] = t;
                    if (t != null && t.top > 0 && !t.edge) {
                        solid[c * words + (i >> 6)] |= 1L << (i & 63);
                        if (t.top <= 0.5f) low[c * words + (i >> 6)] |= 1L << (i & 63);
                    }
                    if (t != null && t.edge && t.sides != 0) {
                        panels.merge(c * height + i, (int) t.sides, (p0, p1) -> p0 | p1);
                        panelCol[c] = true;
                    }
                }
                int m = 0;
                // bottom-up, so the floors come out lowest first; a floor needs about two blocks of room above it
                for (int i = 0; i < height; i++) {
                    Info t = cell[i];
                    if (t == null) continue;
                    if (t.climb) {
                        colFeet[m] = yLo + i;
                        colKind[m++] = CLIMB;
                    } else if (t.water && t.top == 0) {
                        boolean upWater = i + 1 < height ? cell[i + 1] != null && cell[i + 1].water
                                : "water".equals(w.fluid(w.get(x, yHi + 1, z)));
                        // the surface, and the bottom of the water if you can stand there (it joins the surface)
                        if (!upWater || i == 0 || cell[i - 1] == null || !cell[i - 1].water) {
                            colFeet[m] = yLo + i;
                            colKind[m++] = WATER;
                        }
                    }
                }
                // floors on top of solid blocks: room for the body above the top
                for (int i = 0; i < height; i++) {
                    Info t = cell[i];
                    if (t == null || t.top <= 0 || !t.floor) continue; // not solid, or not a floor (a ladder's thin top)
                    int y = yLo + i;
                    double top = y + t.top;
                    boolean room = true;
                    for (int k = Mth.floor(top + 1e-6); k <= Mth.floor(top + Body.CROUCH_EYE); k++)
                        if (k != y && k <= yHi && isSolid(c, words, k)) {
                            room = false;
                            break;
                        }
                    if (!room) continue;
                    colFeet[m] = (float) top;
                    colKind[m++] = GROUND;
                }
                // lowest first, as the search expects
                sortFloors(colFeet, colKind, m);
                if (n + m > fb.length) {
                    fb = Arrays.copyOf(fb, Math.max(fb.length * 2, n + m));
                    kb = Arrays.copyOf(kb, fb.length);
                }
                System.arraycopy(colFeet, 0, fb, n, m);
                System.arraycopy(colKind, 0, kb, n, m);
                n += m;
            }
        first[sx * sz] = n;
        feet = Arrays.copyOf(fb, n);
        kind = Arrays.copyOf(kb, n);
        dist = new float[n];
        next = new int[n];
        Arrays.fill(dist, Float.POSITIVE_INFINITY);
        Arrays.fill(next, -1);
        col = new int[n];
        for (int c = 0; c < sx * sz; c++) for (int i = first[c]; i < first[c + 1]; i++) col[i] = c;
        int gi = search(w, goal, false);
        // only when the player stands on a node of this map: on none (high in the air, a crawl space) nothing says
        // they are cut off
        if (from != null && under(from) >= 0 && dist(from) == Double.POSITIVE_INFINITY) {
            // cut off from the goal's side (or, with the goal inside, from the goal itself): the way may lead out of
            // this area first, on any side, so every edge counts too
            Arrays.fill(dist, Float.POSITIVE_INFINITY);
            Arrays.fill(next, -1);
            search(w, goal, true);
            viaEdges = true;
        }
        goalNode = gi;
    }

    /** What the map needs to know about a block state, looked up once per state. */
    private static final class Info {
        /** Height of the top of the block's boxes, 0 when it has no collision. */
        float top;
        /** Whether that top is a floor. */
        boolean floor;
        boolean climb, water;
        /**
         * Only thin panels along the sides (a door, open or closed, an open trapdoor): no box in the middle of the
         * block, so it is no solid block; {@link #sides} says which sides they block. Ladders stay solid.
         */
        boolean edge;
        /** The sides of the block a panel stands on, for an edge block. */
        byte sides;
    }

    private static Info info(World w, BlockState st) {
        Info r = new Info();
        // a bubble column that lifts is climbed like a ladder (GuideMap's LIFT cells)
        r.climb = w.climbable(st) || st.is(BlockState.BUBBLE) && !st.is(BlockState.BUBBLE_DOWN);
        r.water = "water".equals(w.fluid(st));
        List<Box> boxes = Blocks.collision(w, 0, 0, 0, st, null);
        if (boxes.isEmpty()) return r;
        double t = 0;
        boolean middle = false;
        for (Box b : boxes) {
            t = Math.max(t, b.y1());
            if (b.x0() < 0.75 && b.x1() > 0.25 && b.z0() < 0.75 && b.z1() > 0.25) middle = true;
        }
        r.edge = !middle && !r.climb;
        if (r.edge)
            for (Box b : boxes) {
                if (b.z1() <= 0.25) r.sides |= N;
                if (b.z0() >= 0.75) r.sides |= S;
                if (b.x1() <= 0.25) r.sides |= W;
                if (b.x0() >= 0.75) r.sides |= E;
            }
        // anything with a top you can stand on; a thin pole (a pane, bars, an end rod) too, as the guide allows. Not
        // a ladder's or vine's thin top: you climb those (the guide has no floor there either)
        r.top = (float) t;
        r.floor = !r.climb;
        return r;
    }

    private static void sortFloors(float[] f, byte[] k, int m) {
        for (int i = 1; i < m; i++)
            for (int j = i; j > 0 && f[j] < f[j - 1]; j--) {
                float tf = f[j];
                f[j] = f[j - 1];
                f[j - 1] = tf;
                byte tk = k[j];
                k[j] = k[j - 1];
                k[j - 1] = tk;
            }
    }

    /** Added to a way out of the map in water: taken only when no dry one is near. */
    static final float WET_EXIT = 400;

    /** Whether node i of column c is in water: a water node itself, or ground under the surface. */
    private boolean wet(int c, int i) {
        if (kind[i] == WATER) return true;
        for (int j = first[c]; j < first[c + 1]; j++)
            if (kind[j] == WATER && feet[j] >= feet[i] - 0.5f && feet[j] <= feet[i] + 2) return true;
        return false;
    }

    private boolean isSolid(int c, int words, int y) {
        if (y < yLo || y > yHi) return false;
        return (solid[c * words + ((y - yLo) >> 6)] >>> ((y - yLo) & 63) & 1) != 0;
    }

    private boolean isSolid(int c, int y) {
        return isSolid(c, (height + 63) >> 6, y);
    }

    double maxDrop() {
        return maxDrop;
    }

    public int nodes() {
        return feet.length;
    }

    private int column(int x, int z) {
        int ix = x - x0, iz = z - z0;
        if (ix < 0 || iz < 0 || ix >= sx || iz >= sz) return -1;
        return ix * sz + iz;
    }

    /** The node at or just under feet height y in column x, z (a floor up to a step above, as on a slab's edge), or -1. */
    int node(int x, double y, int z) {
        int c = column(x, z);
        if (c < 0) return -1;
        int best = -1;
        for (int i = first[c]; i < first[c + 1]; i++)
            if (feet[i] <= y + Body.STEP && feet[i] >= y - 2.5) best = i;
        return best;
    }

    /** Rough ticks to the goal from feet height y in column x, z; +inf if unknown or cut off. */
    public double dist(int x, double y, int z) {
        int i = node(x, y, z);
        return i < 0 ? Double.POSITIVE_INFINITY : dist[i];
    }

    /** The node under the player, the lowest-distance one among the columns under the body. */
    int under(PlayerSim p) {
        int best = -1;
        for (int x = Mth.floor(p.x - 0.3); x <= Mth.floor(p.x + 0.3); x++)
            for (int z = Mth.floor(p.z - 0.3); z <= Mth.floor(p.z + 0.3); z++) {
                int i = node(x, p.y + 1e-3, z);
                if (i >= 0 && (best < 0 || dist[i] < dist[best])) best = i;
            }
        return best;
    }

    public double dist(PlayerSim p) {
        int i = under(p);
        return i < 0 ? Double.POSITIVE_INFINITY : dist[i];
    }

    private int nx(int i) {
        return col[i] / sz + x0;
    }

    private int nz(int i) {
        return col[i] % sz + z0;
    }

    /**
     * The rough route from the player: {x, feet y, z} per node, until it has left a box of {@code maxSpan} blocks
     * across around its start, or reaches the goal. Empty when the player isn't on the map or nothing connects.
     */
    public List<double[]> route(PlayerSim p, int maxSpan) {
        List<double[]> out = new java.util.ArrayList<>();
        int i = under(p);
        if (i < 0 || dist[i] == Float.POSITIVE_INFINITY) return out;
        int lx = nx(i), hx = lx, lz = nz(i), hz = lz;
        for (int guard = 0; i >= 0 && guard < 100_000; guard++) {
            int x = nx(i), z = nz(i);
            lx = Math.min(lx, x);
            hx = Math.max(hx, x);
            lz = Math.min(lz, z);
            hz = Math.max(hz, z);
            if (hx - lx > maxSpan || hz - lz > maxSpan) break;
            out.add(new double[]{x, feet[i], z});
            i = next[i];
        }
        return out;
    }

    /**
     * Whether the player's way leads out of this area first: it found none to the goal (or, with the goal outside,
     * to the goal's side) in it, so it rated the ways out on every side.
     */
    public boolean viaEdges() {
        return viaEdges;
    }

    /**
     * Whether the floors near the goal were rated as ends too, by {@link #near}: the goal is in this map, but cut off
     * from where the player is.
     */
    public boolean approaches() {
        return approach;
    }

    /** How far round a goal that can't be reached floors count as ends. */
    static final int NEAR = 24;

    /**
     * The rating of a floor at dx, dy, dz from a goal that can't be reached from it: more than a way out of the map at
     * that distance from the goal (past an edge something may still lead on).
     */
    static double near(double dx, double dy, double dz) {
        if (Math.abs(dx) > NEAR || Math.abs(dz) > NEAR) return Double.POSITIVE_INFINITY;
        // twice the straight line: walking nearer must pay, or any floor on the way would do as the end
        return 2 * Math.sqrt(dx * dx + dz * dz) / GuideMap.MAX_SPEED + Math.abs(dy) * 2 + 100;
    }

    /** Whether the rough route from the player reaches the goal itself (not just a way out of the map). */
    public boolean reachesGoal(PlayerSim p) {
        int i = under(p);
        for (int guard = 0; i >= 0 && guard < 100_000; guard++) {
            if (i == goalNode || goalNodes != null && goalNodes.get(i)) return true;
            i = next[i];
        }
        return false;
    }

    // ---- the backward search

    private int search(World w, Goal g0, boolean allSides) {
        Goal.Block g = aim;
        GuideMap.LongHeap open = new GuideMap.LongHeap();
        int gi = -1;
        long[] reachKey = new long[REACH_SLOTS];
        double[] reachVal = new double[REACH_SLOTS];
        boolean[] reachSet = new boolean[REACH_SLOTS];
        // per (window, line direction): the stamp tells which node the cached runs belong to
        int[] stamp = new int[height * 4 * 2 * 9], run1 = new int[stamp.length], run2 = new int[stamp.length];
        double rise = pf.peak + 0.0077;
        boolean block = g0 instanceof Goal.Block;
        if (block) {
            if (column(g.x(), g.z()) >= 0) gi = node(g.x(), g.y(), g.z());
            if (gi >= 0) {
                dist[gi] = 0;
                open.add(GuideMap.entry(gi, 0));
            }
        } else {
            // every node the goal holds, by the block the feet are in
            goalNodes = new java.util.BitSet(feet.length);
            for (int i = 0; i < feet.length; i++) {
                if (!g0.contains(w, nx(i), Mth.floor(feet[i] + 1e-3), nz(i))) continue;
                goalNodes.set(i);
                dist[i] = 0;
                open.add(GuideMap.entry(i, 0));
                if (gi < 0) gi = i;
            }
        }
        if (gi < 0 || allSides) {
            // the goal is off this map: every floor on its edge toward the goal is a way out, rated by the straight
            // line (the other sides lead back, or off the end of the world). With the goal right above or below, or
            // when asked, every side
            boolean beyondX = g.x() < x0 || g.x() >= x0 + sx, beyondZ = g.z() < z0 || g.z() >= z0 + sz;
            // the sides at the end of the map lead nowhere
            boolean lowX = limits != null && x0 <= limits[0], highX = limits != null && x0 + sx - 1 >= limits[3];
            boolean lowZ = limits != null && z0 <= limits[2], highZ = limits != null && z0 + sz - 1 >= limits[5];
            for (int ix = 0; ix < sx; ix++)
                for (int iz = 0; iz < sz; iz++) {
                    boolean e0 = ix == 0 && !lowX, e1 = ix == sx - 1 && !highX, e2 = iz == 0 && !lowZ, e3 = iz == sz - 1 && !highZ;
                    if (!e0 && !e1 && !e2 && !e3) continue;
                    boolean facing = (e0 && g.x() < x0) || (e1 && g.x() >= x0 + sx) || (e2 && g.z() < z0) || (e3 && g.z() >= z0 + sz);
                    if (!facing && !allSides && (beyondX || beyondZ)) continue;
                    int c = ix * sz + iz;
                    for (int i = first[c]; i < first[c + 1]; i++) {
                        if (i == gi || !block && goalNodes.get(i)) continue;
                        double dx = g.x() - (ix + x0), dy = g.y() - feet[i], dz = g.z() - (iz + z0);
                        // nothing is known past the edge: like the guide's own fallback, the straight line and a bit
                        // water at the edge is a poor bet: a river cut lengthwise by the edge looks like a way out
                        // all along, while its banks may be too high to climb out anywhere past it
                        dist[i] = (float) (Math.sqrt(dx * dx + dz * dz) / GuideMap.MAX_SPEED + Math.abs(dy) * 2 + (gi >= 0 ? 40 : 0)
                                + (wet(c, i) ? WET_EXIT : 0));
                        open.add(GuideMap.entry(i, dist[i]));
                    }
                }
            // with the goal inside this map but cut off from it, the floors near the goal count too: the nearest
            // place to it is where the planner tries what this map doesn't know (a neo, a odd jump). Rated by the
            // edges alone, a map centred on the player sends them to its far side, and from there, centred anew,
            // back again
            if (block && column(g.x(), g.z()) >= 0) {
                approach = true;
                for (int ix = Math.max(0, g.x() - x0 - NEAR); ix <= Math.min(sx - 1, g.x() - x0 + NEAR); ix++)
                    for (int iz = Math.max(0, g.z() - z0 - NEAR); iz <= Math.min(sz - 1, g.z() - z0 + NEAR); iz++) {
                        int c = ix * sz + iz;
                        for (int i = first[c]; i < first[c + 1]; i++) {
                            if (i == gi) continue;
                            double r = near(g.x() - (ix + x0), g.y() - feet[i], g.z() - (iz + z0));
                            if (r >= dist[i]) continue;
                            dist[i] = (float) r;
                            open.add(GuideMap.entry(i, dist[i]));
                        }
                    }
            }
        }
        while (!open.isEmpty()) {
            long cur = open.poll();
            int b = (int) cur;
            float bd = Float.intBitsToFloat((int) (cur >>> 32));
            if (bd > dist[b]) continue;
            expansions++;
            int bc = col[b], bix = bc / sz, biz = bc % sz;
            float bh = feet[b];
            byte bk = kind[b];
            double drop = bk == WATER ? Falls.SCAN_DOWN : Math.min(maxDrop, Falls.SCAN_UP);
            // the same column: up and down a ladder or through water
            for (int a = first[bc]; a < first[bc + 1]; a++) {
                if (a == b) continue;
                float ah = feet[a];
                boolean ok = false;
                if (kind[a] == CLIMB && Math.abs(ah - bh) <= 1.01) ok = true;                   // along the ladder
                if (bk == CLIMB && kind[a] == GROUND && ah <= bh + 0.01 && bh - ah <= 1.01) ok = true; // onto it from its foot
                if (kind[a] == CLIMB && bk == GROUND && bh >= ah && bh - ah <= 1.6) ok = true;  // off its top
                if (kind[a] == WATER && bk != CLIMB && bh < ah && waterBetween(bc, bh, ah)) ok = true;  // dive down
                if (bk == WATER && ah < bh && waterBetween(bc, ah, bh)) ok = true;              // swim up
                if (!ok) continue;
                relax(open, a, bd + Math.abs(ah - bh) * 8, b);
            }
            for (int d = 0; d < DIRS; d++) {
                int dx = DX[d], dz = DZ[d], adx = Math.abs(dx), adz = Math.abs(dz);
                int aix = bix + dx, aiz = biz + dz;
                if (aix < 0 || aiz < 0 || aix >= sx || aiz >= sz) continue;
                int ac = aix * sz + aiz;
                int a0 = first[ac], a1 = first[ac + 1];
                if (a0 == a1) continue;
                double hd = HD[d];
                double fastest = hd / Math.max(pf.maxSpeed, pf.swimSpeed);
                boolean step = adx <= 1 && adz <= 1;
                for (int a = a0; a < a1; a++) {
                    // already as near as this edge could make it (it costs at least the distance at top speed): skip
                    if (dist[a] <= bd + fastest) continue;
                    float ah = feet[a];
                    double up = bh - ah;
                    byte ak = kind[a];
                    // as high as a jump gets (1.26 plain; more with jump boost), a block more off a ladder
                    if (up > rise + (ak == CLIMB ? 1.04 : 0)) continue;
                    if (-up > drop) continue;
                    float hi = Math.max(ah, bh);
                    int lo = Mth.floor(hi + Body.STEP) - yLo, top = Mth.floor(hi + Body.CROUCH_EYE) - yLo;
                    boolean lowOk = hi + Body.STEP - Mth.floor(hi + Body.STEP) >= 0.5;
                    lowCell = lowOk ? Math.max(lo, 0) : -1;
                    if (!step) {
                        if (ak == CLIMB && up > rise) continue;
                        // a jump: within reach for the height, and nothing in the way at body height
                        // plainReach walks a table, and only a few dozen heights differences occur: remember them
                        long bits = Double.doubleToLongBits(up);
                        int h = (int) (bits ^ bits >>> 29 ^ bits >>> 47) & (REACH_SLOTS - 1);
                        if (reachKey[h] != bits || !reachSet[h]) {
                            reachKey[h] = bits;
                            reachSet[h] = true;
                            double r = pf.plain ? GuideMap.plainReach(up) : pf.reach(up);
                            reachVal[h] = up < 0 && -up > 1.3 ? Math.max(r, 4.3) : r;
                        }
                        if (SPAN[d] > reachVal[h] + GuideMap.DIAGONAL) continue;
                        // the clear stretch from b along the line depends only on the heights, so it is kept per window
                        if (lo < 0) lo = 0;
                        if (top >= height) top = height - 1;
                        if (adx != 0 && adz != 0 && adx != adz) {
                            // straight, or round one corner with a leg of one block (as the guide)
                            boolean clear = segmentClear(bix, biz, aix, aiz, lo, top, false);
                            if (!clear && Math.min(adx, adz) == 1)
                                clear = segmentClear(bix, biz, aix, biz, lo, top, true) && segmentClear(aix, biz, aix, aiz, lo, top, false)
                                        || segmentClear(bix, biz, bix, aiz, lo, top, true) && segmentClear(bix, aiz, aix, aiz, lo, top, false);
                            if (!clear) continue;
                        } else if (lo > top || top - lo > 3) {
                            if (!lineClear(aix, aiz, dx, dz, lo, top)) continue;
                        } else {
                            int at = (((lo << 2 | top - lo) << 1 | (lowOk ? 1 : 0)) * 9) + (Integer.signum(dx) + 1) * 3 + Integer.signum(dz) + 1;
                            if (stamp[at] != b + 1) {
                                stamp[at] = b + 1;
                                run1[at] = clearRun(bix, biz, Integer.signum(dx), Integer.signum(dz), lo, top, false);
                                run2[at] = adx == adz ? clearRun(bix, biz, Integer.signum(dx), Integer.signum(dz), lo, top, true) : JUMP;
                            }
                            int len = Math.max(adx, adz);
                            if (run1[at] < len - 1 || run2[at] < len) continue;
                        }
                    } else if (!clearAt(ac, lo, top) || !clearAt(bc, lo, top)
                            || (adx == 1 && adz == 1 && !corner(aix, aiz, -dx, -dz, lo, top))) continue;
                    // down onto a lower floor the body falls through b's column, not just past a's height: open from
                    // the head at the landing up, or a roof over b is fallen through; else the column beside b on a's
                    // side, to slip in under the ledge (as the guide's fallOpen)
                    if (-up > 0.3 && !fallOpen(bc, bh + 1.8, ah + 1.5)) {
                        int sx1 = bix + Integer.signum(dx), sz1 = biz + Integer.signum(dz);
                        if (!(dx != 0 && fallOpen(sx1 * sz + biz, bh, ah + 1.5)) && !(dz != 0 && fallOpen(bix * sz + sz1, bh, ah + 1.5)))
                            continue;
                    }
                    if (panelBetween(bc, ac, Integer.signum(dx), Integer.signum(dz), lo, top)) continue;
                    double speed = ak == WATER || bk == WATER ? pf.swimSpeed : pf.maxSpeed;
                    double c = hd / speed + Math.max(up, 0) * 2;
                    relax(open, a, bd + c, b);
                }
            }
        }
        lowCell = -1;
        return gi;
    }

    private void relax(GuideMap.LongHeap open, int a, double d, int b) {
        // compared as stored: a double just under a float that rounded up would pass again and again, and each copy
        // of a node in the queue would push copies of its neighbours in turn
        float f = (float) d;
        if (f < dist[a]) {
            dist[a] = f;
            next[a] = b;
            open.add(GuideMap.entry(a, dist[a]));
        }
    }

    /** Nothing solid in column c from height lo to hi but a ladder or vine, which you climb down (GuideMap.fallOpen). */
    private boolean fallOpen(int c, double lo, double hi) {
        for (int y = Mth.floor(lo); y <= Mth.floor(hi - 1e-6); y++)
            if (isSolid(c, y) && !climbAt(c, y)) return false;
        return true;
    }

    /** A ladder or vine in column c at block y. */
    private boolean climbAt(int c, int y) {
        for (int i = first[c]; i < first[c + 1]; i++) if (kind[i] == CLIMB && feet[i] == y) return true;
        return false;
    }

    /** Only water (no solid block) in column c between feet heights lo and hi. */
    private boolean waterBetween(int c, double lo, double hi) {
        for (int y = Mth.floor(lo); y < Mth.floor(hi); y++) if (isSolid(c, y) && y > Mth.floor(lo)) return false;
        return true;
    }

    /** Room to pass through column c at heights lo..hi (indexes from yLo) on a line: nothing solid, and no panel either. */
    private boolean passAt(int c, int lo, int hi) {
        return clearAt(c, lo, hi) && panelSides(c, lo, hi) == 0;
    }

    /** The sides of column c with a panel at heights lo..hi (indexes from yLo), or 0. */
    private int panelSides(int c, int lo, int hi) {
        if (!panelCol[c]) return 0;
        int out = 0;
        for (int i = Math.max(lo, 0); i <= Math.min(hi, height - 1); i++) {
            Integer v = panels.get(c * height + i);
            if (v != null) out |= v;
        }
        return out;
    }

    /**
     * A panel at body height between columns b and a, a being (sdx, sdz) from b: on b's side toward a or a's side
     * toward b (a diagonal crosses one side of each axis).
     */
    private boolean panelBetween(int bc, int ac, int sdx, int sdz, int lo, int hi) {
        int pb = panelSides(bc, lo, hi), pa = panelSides(ac, lo, hi);
        if (pb == 0 && pa == 0) return false;
        int toward = (sdx > 0 ? E : sdx < 0 ? W : 0) | (sdz > 0 ? S : sdz < 0 ? N : 0);
        int back = (sdx > 0 ? W : sdx < 0 ? E : 0) | (sdz > 0 ? N : sdz < 0 ? S : 0);
        return (pb & toward) != 0 || (pa & back) != 0;
    }

    /** Room for the body in column c: no solid block at heights lo..hi (as indexes from yLo). */
    private boolean clearAt(int c, int lo, int hi) {
        if (lo < 0) lo = 0;
        if (hi >= height) hi = height - 1;
        if (lo > hi) return true;
        if (lo == lowCell) {
            // the body's bottom is half a block or more up this cell: a low block in it is under the body
            int w0 = c * words + (lo >> 6);
            if (((solid[w0] & ~low[w0]) >>> (lo & 63) & 1) != 0) return false;
            if (++lo > hi) return true;
        }
        if (words == 1) {
            int len = hi - lo + 1;
            return (solid[c] & ((len == 64 ? -1L : (1L << len) - 1) << lo)) == 0;
        }
        for (int i = lo; i <= hi; i++) if ((solid[c * words + (i >> 6)] >>> (i & 63) & 1) != 0) return false;
        return true;
    }

    /**
     * Room at body height in the columns strictly between a and a - (dx, dz) (that is, b); a diagonal line also
     * passes the corner between each two of them, where one of the two columns beside it must be open.
     */
    private boolean lineClear(int aix, int aiz, int dx, int dz, int lo, int hi) {
        int n = Math.max(Math.abs(dx), Math.abs(dz)), sx1 = -Integer.signum(dx), sz1 = -Integer.signum(dz);
        for (int k = 1; k < n; k++) {
            int ix = aix + sx1 * k, iz = aiz + sz1 * k; // from a back toward b
            if (!passAt(ix * sz + iz, lo, hi)) return false;
        }
        if (sx1 != 0 && sz1 != 0)
            for (int k = 0; k < n; k++) if (!corner(aix + sx1 * k, aiz + sz1 * k, sx1, sz1, lo, hi)) return false;
        return true;
    }

    /**
     * How many columns from b outward along (sdx, sdz) have room at body height lo..hi (or, with corners, an open
     * corner on the way): a line to a floor that many columns away (one more for the corners) is clear.
     */
    private int clearRun(int bix, int biz, int sdx, int sdz, int lo, int hi, boolean corners) {
        int m = 0;
        while (m < JUMP) {
            int ix = bix + sdx * (m + 1), iz = biz + sdz * (m + 1);
            if (ix < 0 || iz < 0 || ix >= sx || iz >= sz) break;
            if (!(corners ? corner(ix, iz, -sdx, -sdz, lo, hi) : passAt(ix * sz + iz, lo, hi))) break;
            m++;
        }
        return m;
    }

    /**
     * A jump off the eight lines: room at body height lo..hi (nothing solid, no panel) in every column the line from
     * the middle of b to the middle of a crosses, ends left out; where it passes exactly through a corner, one of
     * the two columns beside it is enough (as GuideMap's segmentClear). With {@code toEnd}, a's column too (a
     * corner the jump goes round, not where it lands).
     */
    private boolean segmentClear(int bix, int biz, int aix, int aiz, int lo, int hi, boolean toEnd) {
        return Geometry.segmentClear(bix, biz, aix, aiz, false, toEnd, (x, z) -> passAt(x * sz + z, lo, hi));
    }

    /** The diagonal step from column (ix, iz) by (sx1, sz1) passes a corner: one of the two columns beside it must be open. */
    private boolean corner(int ix, int iz, int sx1, int sz1, int lo, int hi) {
        int ax = ix + sx1, bz = iz + sz1;
        boolean a = ax >= 0 && ax < sx && passAt(ax * sz + iz, lo, hi);
        boolean b = bz >= 0 && bz < sz && passAt(ix * sz + bz, lo, hi);
        return a || b;
    }
}
