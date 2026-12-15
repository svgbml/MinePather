package io.github.svgbml.minepather.core.view;

import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.physics.Mth;
import io.github.svgbml.minepather.core.plan.Hardness;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.Ctx;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * The jumps on a path of feet positions, one a tick (a plan's predicted path, or the one #path drew). The feet stay
 * at one height on the ground, so a jump is a run of steps that change height; a single one is a step up a slab or a
 * stair, no jump. Each jump is rated by how hard it is to make: the gap it crosses with nothing under the feet,
 * against the longest jump with its air time ({@link Hardness#gap}). The route's colours, the coach's grade, practice,
 * the jump card and the height profile all read this one list.
 */
public final class Jumps {
    private Jumps() {
    }

    /** What the path's blocks are, asked of the game's level or of a core {@link World}. */
    public interface Ground {
        /** Water or lava at the feet at (x, y, z), read at y + 0.01. */
        boolean fluid(double x, double y, double z);

        /** A ladder, a vine or another climbable at the feet at (x, y, z), read at y + 0.01. */
        boolean climbable(double x, double y, double z);

        /** No collision box in the body's column (x ± 0.3, z ± 0.3) from {@code lo} to {@code hi}. */
        boolean open(double x, double z, double lo, double hi);
    }

    /**
     * A jump from path point {@code takeoff} (the last on the ground before a run of steps that change height) to
     * {@code landing} (the last point of the run: the feet are steady from there). {@code hardness} is 0 to 1, or -1
     * for a step off a ledge with floor right under it, or a run that swims or climbs; {@code climb} is whether some
     * point of the run is on a climbable.
     */
    public record Jump(int takeoff, int landing, double hardness, boolean climb) {
        /** Ticks from take-off to landing. */
        public int air() {
            return landing - takeoff;
        }
    }

    private static boolean changes(List<double[]> path, int i) {
        return Math.abs(path.get(i)[1] - path.get(i - 1)[1]) >= 1e-6;
    }

    /** The jumps on {@code path}, in order: runs of 2 or more steps that change height. */
    public static List<Jump> of(List<double[]> path, Ground g) {
        List<Jump> out = new ArrayList<>();
        for (int i = 1; i < path.size(); i++) {
            if (!changes(path, i)) continue;
            int end = i;
            while (end + 1 < path.size() && changes(path, end + 1)) end++;
            int air = end - i + 1;
            if (air >= 2) {
                boolean climb = false, fluid = false;
                for (int j = i - 1; j <= end; j++) {
                    double[] q = path.get(j);
                    climb |= g.climbable(q[0], q[1], q[2]);
                    fluid |= g.fluid(q[0], q[1], q[2]);
                }
                double h = climb || fluid ? -1 : hardness(g, path, i - 1, end, air);
                out.add(new Jump(i - 1, end, h, climb));
            }
            i = end;
        }
        return out;
    }

    /**
     * The end of the run of height-changing steps that starts right after point {@code takeoff}: the landing of a
     * jump taken there; {@code takeoff} itself when the step after it doesn't change height.
     */
    public static int landing(List<double[]> path, int takeoff) {
        if (takeoff < 0 || takeoff + 1 >= path.size() || !changes(path, takeoff + 1)) return takeoff;
        int end = takeoff + 1;
        while (end + 1 < path.size() && changes(path, end + 1)) end++;
        return end;
    }

    /**
     * How hard the jump from path[from] (take-off) to path[to] (landing) is, 0 to 1; -1 for a step off a ledge with
     * floor right under it, drawn as walking. Nothing under the feet means no block in the body's column from a step
     * below the lower of the two feet heights up to the higher one (a block to land on one up counts as floor).
     */
    private static double hardness(Ground g, List<double[]> path, int from, int to, int air) {
        double[] a = path.get(from), b = path.get(to);
        double lo = Math.min(a[1], b[1]), hi = Math.max(a[1], b[1]);
        double span = Hardness.span(a[0], a[2], b[0], b[2], (x, z) -> g.open(x, z, lo - 1.05, hi - 1e-4));
        boolean rose = false;
        for (int j = from + 1; j <= to && !rose; j++) rose = path.get(j)[1] > path.get(j - 1)[1] + 1e-6;
        if (!rose && span < 0.05) return -1;
        return Hardness.gap(span, air);
    }

    /** The same three questions answered from a core world, for a standing player. */
    public static Ground ground(World w) {
        return new Ground() {
            private BlockState at(double x, double y, double z) {
                return w.get(Mth.floor(x), Mth.floor(y + 0.01), Mth.floor(z));
            }

            @Override
            public boolean fluid(double x, double y, double z) {
                return w.fluid(at(x, y, z)) != null;
            }

            @Override
            public boolean climbable(double x, double y, double z) {
                return w.climbable(at(x, y, z));
            }

            @Override
            public boolean open(double x, double z, double lo, double hi) {
                return w.noCollision(new Box(x - 0.3, lo, z - 0.3, x + 0.3, hi, z + 0.3), new Ctx(hi, false, 0));
            }
        };
    }
}
