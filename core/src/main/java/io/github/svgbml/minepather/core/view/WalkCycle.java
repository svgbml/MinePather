package io.github.svgbml.minepather.core.view;

import java.util.List;

/**
 * The coach's ghost swinging its arms and legs as the game's players do: the game moves a walk cycle on by
 * min(1, 4 × the blocks moved level) each tick, and swings the limbs by that much, at {@link #PHASE} radians a unit.
 * Along a planned path of feet positions a tick apart, each step is a tick.
 */
public final class WalkCycle {
    private WalkCycle() {
    }

    /** Radians of the swing per unit of the walk cycle (the game's 0.6662). */
    public static final double PHASE = 0.6662;

    /** How fully the limbs swing on step i of the path (from point i − 1 to i), 0 to 1; 0 before the start or past the end. */
    public static double swing(List<double[]> path, int i) {
        if (i < 1 || i >= path.size()) return 0;
        double[] a = path.get(i - 1), b = path.get(i);
        return Math.min(1, 4 * Math.hypot(b[0] - a[0], b[2] - a[2]));
    }

    /** The walk cycle at each point of the path: c[0] is 0, and each step adds its {@link #swing}. */
    public static double[] cycle(List<double[]> path) {
        double[] c = new double[path.size()];
        for (int i = 1; i < c.length; i++) c[i] = c[i - 1] + swing(path, i);
        return c;
    }

    /**
     * The swing's angle, in radians before the cosine, at {@code along} (0 to 1) of the way from point g to g + 1;
     * {@code c} is {@link #cycle} of the path. Past the last point it stays where it is.
     */
    public static double limb(double[] c, int g, double along) {
        if (c.length == 0) return 0;
        g = Math.max(0, Math.min(c.length - 1, g));
        double next = c[Math.min(c.length - 1, g + 1)];
        return (c[g] + along * (next - c[g])) * PHASE;
    }
}
