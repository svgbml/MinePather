package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.physics.Mth;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.Blocks;
import io.github.svgbml.minepather.core.world.Ctx;
import io.github.svgbml.minepather.core.world.World;

import java.math.BigDecimal;
import java.util.List;

/**
 * The name a parkour runner gives a jump on a path ({@code docs/PARKOUR_JUMPS.md}): {@code ladder}, {@code water},
 * {@code slime}, {@code neo}, {@code headhitter}, {@code momentum}, or the notation {@code 4b}, {@code 3x1},
 * {@code 3+1}, {@code 6-5}. The jump card reads it from the path's points and the blocks around them.
 */
public final class JumpKind {
    private JumpKind() {
    }

    /** Half the player's width, and the height the body's line is checked up to for a neo. */
    static final double HALF = 0.3, BODY = 1.7;
    /** A ceiling this high or lower over the take-off block makes a headhitter (2bc, tdhh). */
    static final double HEADHITTER = 2.0;
    /**
     * A gap this long or longer taken within {@link #NO_RUN_UP} ticks of the landing before it: a momentum jump. A
     * sprinting player's box stays on a lone block about 5 ticks (1.6 blocks of feet travel at 0.28 a tick).
     */
    static final int MOMENTUM_GAP = 4, NO_RUN_UP = 5;

    /**
     * The name of the jump from {@code path[takeoff]} (the last point on the ground) to {@code path[landing]} (where
     * the feet are steady again), in world {@code w}. The first rule that holds wins: a point of the run on a
     * climbable is {@code ladder}; a landing in water {@code water}; a bounce off the top of a slime block
     * {@code slime}; a straight line from the take-off block to the landing block through a block at body height
     * {@code neo}; a ceiling 2 blocks or less over the take-off block {@code headhitter}; a gap of 4 or more taken with
     * no run-up after the landing before {@code momentum}; else the notation: the gap ({@code 4b}), the offset to the
     * side ({@code 3x1}) and the height to 1/16 ({@code 3+1}, {@code 6-5}, {@code 3+0.5}; a gap of 0 gives just
     * {@code +1}).
     * <p>
     * The take-off block is the block the take-off feet stand on that is furthest along the jump. The last point on
     * the ground can hang past the edge for a tick with nothing under it, so the take-off is read at the last point
     * before it that has floor under it.
     */
    public static String classify(World w, List<double[]> path, int takeoff, int landing) {
        double[] a = path.get(takeoff), b = path.get(landing);
        for (int i = takeoff; i <= landing; i++) {
            double[] p = path.get(i);
            if (w.climbable(at(w, p))) return "ladder";
        }
        if ("water".equals(w.fluid(at(w, b)))) return "water";
        for (int i = takeoff + 1; i < landing; i++) {
            double[] p = path.get(i);
            for (World.Hit h : support(w, p))
                if (w.get(h.x(), h.y(), h.z()).name.equals("slime_block")) return "slime";
        }
        double[] standA = standing(w, path, takeoff, -1), standB = standing(w, path, landing, 1);
        boolean alongX = Math.abs(b[0] - a[0]) >= Math.abs(b[2] - a[2]);
        int[] from = pick(w, standA, b, alongX), to = pick(w, standB, a, alongX);
        if (neo(w, from, to, a[1], b[1])) return "neo";
        if (!w.noCollision(new Box(from[0], a[1] + 1.8, from[1], from[0] + 1, a[1] + HEADHITTER + 1e-4, from[1] + 1),
                new Ctx(a[1], false, 0))) return "headhitter";
        int[] gap = gap(from, to, alongX);
        if (gap[0] >= MOMENTUM_GAP && noRunUp(path, takeoff)) return "momentum";
        String base = gap[1] > 0 ? gap[0] + "x" + gap[1] : gap[0] + "b";
        double h = Math.round((b[1] - a[1]) * 16) / 16.0;
        if (Math.abs(b[1] - a[1]) < 0.05) return base;
        String height = (h > 0 ? "+" : "-") + new BigDecimal(Math.abs(h)).stripTrailingZeros().toPlainString();
        if (gap[0] == 0 && gap[1] == 0) return height;
        return (gap[1] > 0 ? base : String.valueOf(gap[0])) + height;
    }

    /**
     * The measures of a ground-to-ground jump the planner's jump toggles go by (see JumpFilter): the gap and the
     * offset to the side in whole blocks, as {@link #classify} finds them, the height from take-off to landing,
     * whether it goes round a wall ({@code neo}), whether a ceiling 2 blocks or less over the take-off stops the head,
     * and whether that ceiling is a closed trapdoor (a trapdoor headhitter, 1.8125 blocks of room), and the block
     * landed on.
     */
    public record Shape(int gap, int side, double height, boolean neo, boolean headhitter, boolean trapdoor,
                        String landedOn) {
    }

    /** The {@link Shape} of the jump from {@code path[takeoff]} to {@code path[landing]}, read as classify does. */
    public static Shape measure(World w, List<double[]> path, int takeoff, int landing) {
        double[] a = path.get(takeoff), b = path.get(landing);
        double[] standA = standing(w, path, takeoff, -1), standB = standing(w, path, landing, 1);
        boolean alongX = Math.abs(b[0] - a[0]) >= Math.abs(b[2] - a[2]);
        int[] from = pick(w, standA, b, alongX), to = pick(w, standB, a, alongX);
        boolean neo = neo(w, from, to, a[1], b[1]);
        boolean hh = !w.noCollision(new Box(from[0], a[1] + 1.8, from[1], from[0] + 1, a[1] + HEADHITTER + 1e-4, from[1] + 1),
                new Ctx(a[1], false, 0));
        boolean td = false;
        if (hh) {
            BlockState c = w.get(from[0], Mth.floor(a[1] + 1.9), from[1]);
            td = c != null && c.name.endsWith("_trapdoor") && "top".equals(c.prop("half", "bottom"))
                    && !"true".equals(c.prop("open", "false"));
        }
        int[] gap = gap(from, to, alongX);
        // the block landed on: under the feet, or the one below it for a block taller than a block (a fence, a wall)
        BlockState on = w.get(to[0], Mth.floor(standB[1] - 0.01), to[1]);
        if (on == null || Blocks.noCollision(on.name))
            on = w.get(to[0], Mth.floor(standB[1] - 0.01) - 1, to[1]);
        return new Shape(gap[0], gap[1], b[1] - a[1], neo, hh, td, on == null ? "air" : on.name);
    }

    private static BlockState at(World w, double[] p) {
        return w.get(Mth.floor(p[0]), Mth.floor(p[1] + 0.01), Mth.floor(p[2]));
    }

    /**
     * How far round the feet {@link #pick} looks for the block when none is under them: the game moves the body up or
     * down before sideways, so on the tick it lands (or leaves) it can stand on a block and end the tick past its edge,
     * by up to a sprint jump's travel in a tick.
     */
    static final double SLIP = 0.4;

    /** The blocks whose collision boxes the box at feet p stands on. */
    private static List<World.Hit> support(World w, double[] p) {
        return support(w, p, HALF);
    }

    /** The blocks whose collision boxes the box at feet p, {@code half} wide each way, stands on. */
    private static List<World.Hit> support(World w, double[] p, double half) {
        Box under = new Box(p[0] - half, p[1] - 0.01, p[2] - half, p[0] + half, p[1], p[2] + half);
        List<World.Hit> hits = w.shapesIn(under, new Ctx(p[1], false, 0));
        hits.removeIf(h -> {
            for (Box k : h.boxes()) if (k.intersects(under)) return false;
            return true;
        });
        return hits;
    }

    /**
     * Whether the straight line from the middle of the take-off block to the middle of the landing block runs into a
     * block at a body height both ends share (from the higher feet + 0.1 to the lower feet + {@link #BODY}, every
     * 0.1): the jump goes around a wall. Block to block, not feet to feet: a neo is taken from the run-up's side, so
     * the feet's own line can miss the wall's end by a hair.
     */
    private static boolean neo(World w, int[] from, int[] to, double ya, double yb) {
        double ax = from[0] + 0.5, az = from[1] + 0.5, dx = to[0] - from[0], dz = to[1] - from[1];
        int n = Math.max(1, (int) Math.ceil(Math.hypot(dx, dz) / 0.05));
        double lo = Math.max(ya, yb) + 0.1, hi = Math.min(ya, yb) + BODY;
        for (double y = lo; y <= hi + 1e-9; y += 0.1)
            for (int k = 0; k <= n; k++) {
                double t = (double) k / n, x = ax + dx * t, z = az + dz * t;
                if (!w.noCollision(new Box(x - 1e-3, y - 1e-3, z - 1e-3, x + 1e-3, y + 1e-3, z + 1e-3), new Ctx(y, false, 0)))
                    return true;
            }
        return false;
    }

    /**
     * {gap, side}: the blocks between the take-off block (of those the take-off feet stand on, the one furthest
     * along) and the landing block (the nearest), along the longer axis, less one; and the offset along the other.
     */
    private static int[] gap(int[] from, int[] to, boolean alongX) {
        int dx = to[0] - from[0], dz = to[1] - from[1];
        int along = Math.abs(alongX ? dx : dz), side = Math.abs(alongX ? dz : dx);
        if (side > along) {
            int s = side;
            side = along;
            along = s;
        }
        return new int[]{Math.max(0, along - 1), side};
    }

    /**
     * {x, z} of the block under the feet p that is furthest towards {@code other} (for the take-off, the block
     * furthest along the jump; for the landing, the nearest); ties go to the block nearest {@code other} on the other axis. The feet's own column when nothing
     * is under them.
     */
    private static int[] pick(World w, double[] p, double[] other, boolean alongX) {
        double dir = Math.signum(alongX ? other[0] - p[0] : other[2] - p[2]);
        int[] best = {Mth.floor(p[0]), Mth.floor(p[2])};
        double bestKey = Double.NaN;
        List<World.Hit> under = support(w, p);
        // nothing under the feet: the block it stood on a moment before, past whose edge the tick ended (see SLIP),
        // the one nearest the feet
        boolean near = under.isEmpty();
        if (near) under = support(w, p, HALF + SLIP);
        for (World.Hit h : under) {
            double along = (alongX ? h.x() : h.z()) * dir;
            double side = Math.abs((alongX ? h.z() + 0.5 - other[2] : h.x() + 0.5 - other[0]));
            double key = near ? -Math.hypot(h.x() + 0.5 - p[0], h.z() + 0.5 - p[2]) : along * 1000 - side;
            if (Double.isNaN(bestKey) || key > bestKey) {
                bestKey = key;
                best = new int[]{h.x(), h.z()};
            }
        }
        return best;
    }

    /**
     * The feet at {@code path[i]}, or, when nothing is under them there, at the nearest point that has floor under it
     * at the same height, stepping {@code dir} (−1: back from a take-off, whose last point on the ground can hang past
     * the edge for a tick; +1: on from a landing).
     */
    private static double[] standing(World w, List<double[]> path, int i, int dir) {
        double y = path.get(i)[1];
        for (int j = i; j >= 0 && j < path.size() && Math.abs(path.get(j)[1] - y) < 1e-6; j += dir)
            if (!support(w, path.get(j)).isEmpty()) return path.get(j);
        return path.get(i);
    }

    /** Whether the take-off comes within {@link #NO_RUN_UP} ticks of the landing of a jump before it. */
    private static boolean noRunUp(List<double[]> path, int takeoff) {
        int j = takeoff;
        while (j > 0 && Math.abs(path.get(j)[1] - path.get(j - 1)[1]) < 1e-6) j--;
        return j > 1 && takeoff - j <= NO_RUN_UP && Math.abs(path.get(j - 1)[1] - path.get(j - 2)[1]) >= 1e-6;
    }
}
