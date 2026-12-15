package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Body;
import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.physics.Mth;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongConsumer;

/**
 * Walls nobody can see, learned from moves that didn't work: a server that won't let you leave an area (it puts you
 * back where you came from), invisible barriers the copy of the world doesn't show, anything that keeps the player
 * off a stretch the plan runs through. When the player ends up off course twice where the plan went into the same
 * block column (once, next to a wall already learned: such walls are long), that column is taken as a wall from the
 * feet up, too high to jump over, for the rest of the goto, and the guide finds another way.
 *
 * <p>Learned on the game thread, while a plan made ahead may read {@link #touches} on the planner's threads: the maps
 * are concurrent ones.
 */
public final class Barriers {
    /** Solid, with nothing to say what it is: the planner only needs it in the way. */
    public static final BlockState WALL = new BlockState("barrier", null, List.of(new Box(0, 0, 0, 1, 1, 1)));
    /** Cells from feet height up: a jump (1.25) plus the body (1.8) stays under 4. */
    static final int HIGH = 4;
    /** Misses at one spot before it counts as a wall. */
    static final int MISSES = 2;
    /** How far ahead along the plan to look for the column it went into. */
    static final int AHEAD = 10;
    /** Half the body's width. */
    static final double BODY = 0.3;

    private final Map<Long, Integer> misses = new ConcurrentHashMap<>();
    /** Wall cells, by World.key, with their box. */
    private final Map<Long, BlockState> cells = new ConcurrentHashMap<>();
    /**
     * Wall columns with the feet height of each wall in them, for the "next to a wall" rule: a column can hold one per
     * floor, as the same edge on the floor above is another wall.
     */
    private final Map<Long, List<Integer>> columns = new ConcurrentHashMap<>();
    private int walls;
    /** The walls each #alternative made ({@link #avoid}), as the World.key of each wall's feet cell, the last on top. */
    private final Deque<long[]> avoided = new ArrayDeque<>();
    /** Raised by every wall made or lifted: a drawing of the walls is made again when it moves. */
    private volatile int changes;

    public boolean isEmpty() {
        return cells.isEmpty();
    }

    public int size() {
        return walls;
    }

    /** The wall at x, y, z, or null. */
    public BlockState at(int x, int y, int z) {
        return cells.isEmpty() ? null : cells.get(World.key(x, y, z));
    }

    /** Whether a wall cell touches the body standing at (px, py, pz). */
    public boolean touches(double px, double py, double pz) {
        double r = BODY + 0.02;
        for (int x = Mth.floor(px - r); x <= Mth.floor(px + r); x++)
            for (int z = Mth.floor(pz - r); z <= Mth.floor(pz + r); z++)
                for (int y = Mth.floor(py); y <= Mth.floor(py + Body.CROUCH_EYE); y++)
                    if (cells.containsKey(World.key(x, y, z))) return true;
        return false;
    }

    public boolean has(int x, int y, int z) {
        return !cells.isEmpty() && cells.containsKey(World.key(x, y, z));
    }

    /**
     * The player is at (px, py, pz) when the plan had it at predicted[i]: if the plan went into another block column
     * there (at most {@link #AHEAD} ticks on), counts a miss at that column, and when it is the second (or the first
     * next to a known wall), makes it a wall. Returns the column made a wall {x, feet y, z}, or null.
     */
    public int[] miss(List<double[]> predicted, int i, double px, double py, double pz) {
        int cx = Mth.floor(px), cz = Mth.floor(pz);
        for (int j = Math.max(i, 0); j < Math.min(predicted.size(), i + AHEAD); j++) {
            double[] e = predicted.get(j);
            double dx = e[0] - px, dz = e[2] - pz, d = Math.hypot(dx, dz);
            if (d < 0.1) continue;
            // only where the player fell short along the way the plan was going: off to the side (other physics,
            // a slide) says nothing about a wall ahead
            if (j > 0) {
                double[] q = predicted.get(j - 1);
                double vx = e[0] - q[0], vz = e[2] - q[2], v = Math.hypot(vx, vz);
                if (v > 0.02 && (dx * vx + dz * vz) / (d * v) < 0.5) continue;
            }
            // the body's front edge where the plan had it: the column it pushed into
            double fx = e[0] + dx / d * BODY, fz = e[2] + dz / d * BODY;
            int x = Mth.floor(fx), z = Mth.floor(fz);
            if (x == cx && z == cz) continue;
            if (x != cx && z != cz) {
                // across a corner: the side it moved toward more
                if (Math.abs(dx) >= Math.abs(dz)) z = cz;
                else x = cx;
            }
            int y = Mth.floor(Math.min(e[1], py) + 0.01);
            long col = World.key(x, 0, z);
            if (wall(x, y, z, HIGH - 1) != null) return null; // already a wall: the plan went round it some other way
            int n = misses.merge(col, 1, Integer::sum);
            if (n < MISSES && !nextToWall(x, y, z)) return null;
            add(x, y, z);
            // in line with a wall beside it (4 ways): walls like this run straight, so the next column on too
            for (int[] s : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int nx = x + s[0], nz = z + s[1];
                if (wall(x - s[0], y, z - s[1], 1) != null && wall(nx, y, nz, HIGH - 1) == null && !(nx == cx && nz == cz))
                    add(nx, y, nz);
            }
            return new int[]{x, y, z};
        }
        return null;
    }

    /**
     * Which way to step to get the body out of the walls (a server going by where you stand lets the body reach into
     * the area by its half width, so it can stand in a column just made a wall), as a yaw; NaN when it is clear.
     * A plan must not start inside a wall: the physics would let it walk on through.
     */
    public float awayYaw(double px, double py, double pz) {
        if (cells.isEmpty()) return Float.NaN;
        double sx = 0, sz = 0;
        boolean in = false;
        for (int x = Mth.floor(px - BODY); x <= Mth.floor(px + BODY); x++)
            for (int z = Mth.floor(pz - BODY); z <= Mth.floor(pz + BODY); z++)
                for (int y = Mth.floor(py); y <= Mth.floor(py + Body.CROUCH_EYE); y++)
                    if (cells.containsKey(World.key(x, y, z))) {
                        in = true;
                        sx += px - (x + 0.5);
                        sz += pz - (z + 0.5);
                    }
        if (!in) return Float.NaN;
        if (sx == 0 && sz == 0) sx = 1;
        return (float) Math.toDegrees(Math.atan2(-sx, sz));
    }

    /** #alternative: blocks within this many columns of the old route become walls, so the next one keeps clear of it. */
    static final int AVOID = 1;
    /** ... except within this many blocks of where the route starts and of its goals, or there'd be no way out or in. */
    static final int SPARE = 3;

    /**
     * A route the player can't take (it crosses an invisible border, or uses a button or door they can't): makes walls
     * along {@code path} from index {@code from} on, {@link #AVOID} columns either side at the feet height of each
     * point, except near the points in {@code keep}. Returns how many walls it made.
     */
    public int avoid(List<double[]> path, int from, List<double[]> keep) {
        int before = walls;
        List<Long> made = new ArrayList<>();
        for (int i = Math.max(from, 0); i < path.size(); i++) {
            double[] q = path.get(i);
            int y = Mth.floor(q[1] + 0.01), px = Mth.floor(q[0]), pz = Mth.floor(q[2]);
            for (int x = px - AVOID; x <= px + AVOID; x++)
                for (int z = pz - AVOID; z <= pz + AVOID; z++) {
                    if (wall(x, y, z, HIGH - 1) != null) continue;
                    boolean spared = false;
                    for (double[] k : keep)
                        if (Math.abs(x + 0.5 - k[0]) <= SPARE && Math.abs(z + 0.5 - k[2]) <= SPARE && Math.abs(y - k[1]) <= SPARE) {
                            spared = true;
                            break;
                        }
                    if (!spared) {
                        add(x, y, z);
                        made.add(World.key(x, y, z));
                    }
                }
        }
        if (!made.isEmpty()) avoided.push(made.stream().mapToLong(Long::longValue).toArray());
        return walls - before;
    }

    /**
     * #walls undo: lifts the walls of the last {@link #avoid} still standing (never a wall {@link #miss} learned).
     * Returns how many went; 0 when no #alternative is left to undo. Game thread only, as avoid.
     */
    public int undo() {
        long[] last = avoided.poll();
        if (last == null) return 0;
        for (long feet : last) {
            int x = World.keyX(feet), y = World.keyY(feet), z = World.keyZ(feet);
            for (int k = 0; k < HIGH; k++) cells.remove(World.key(x, y + k, z));
            long col = World.key(x, 0, z);
            List<Integer> ys = columns.get(col);
            if (ys != null) {
                ys.remove(Integer.valueOf(y));
                if (ys.isEmpty()) columns.remove(col);
            }
            walls--;
        }
        changes++;
        return last.length;
    }

    /** How many #alternative walls {@link #undo} can still lift, one set per #alternative. */
    public int undoable() {
        return avoided.size();
    }

    /** A count raised by every wall made or lifted: what was drawn of the walls is out of date when it moved. */
    public int changes() {
        return changes;
    }

    /** Every wall cell, as a World.key. */
    public void forEach(LongConsumer cell) {
        for (long k : cells.keySet()) cell.accept(k);
    }

    private void add(int x, int y, int z) {
        columns.computeIfAbsent(World.key(x, 0, z), k -> new ArrayList<>()).add(y);
        walls++;
        changes++;
        for (int k = 0; k < HIGH; k++) cells.put(World.key(x, y + k, z), WALL);
    }

    /** The feet height of a wall in column x, z at most {@code within} from feet height y, or null. */
    private Integer wall(int x, int y, int z, int within) {
        List<Integer> feet = columns.get(World.key(x, 0, z));
        if (feet != null) for (int f : feet) if (Math.abs(f - y) <= within) return f;
        return null;
    }

    /** A wall beside column x, z that the body at feet height y would run into too (not one on another floor). */
    private boolean nextToWall(int x, int y, int z) {
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                if ((dx != 0 || dz != 0) && wall(x + dx, y, z + dz, HIGH - 1) != null) return true;
        return false;
    }

    /** Puts the walls into w (a copy of the world to plan in), and marks it as other content than the copy without them. */
    public void apply(World w) {
        if (cells.isEmpty()) return;
        for (var e : cells.entrySet()) w.set(World.keyX(e.getKey()), World.keyY(e.getKey()), World.keyZ(e.getKey()), e.getValue());
        if (w.contentKey != 0) w.contentKey = (w.contentKey ^ cellsKey()) * 1099511628211L | 1;
    }

    /** A hash of which cells hold walls: two sets of walls of the same size give different keys. */
    long cellsKey() {
        long[] keys = cells.keySet().stream().mapToLong(Long::longValue).sorted().toArray();
        long h = 0xcbf29ce484222325L;
        for (long k : keys) h = (h ^ k) * 1099511628211L;
        return h;
    }
}
