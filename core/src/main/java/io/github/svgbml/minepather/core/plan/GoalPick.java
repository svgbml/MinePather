package io.github.svgbml.minepather.core.plan;

/**
 * Goals picked for you. {@link #forward}: #path forward (and a goto there), the farthest spot the forward search reaches
 * in a strip along your view: a spot you can stand on behind a wall you can't climb is no goal a goto gets to.
 */
public final class GoalPick {
    /** Blocks either side of the view line a goal may be. */
    public static final int SIDE = 3;
    public static final int DEFAULT_BLOCKS = 64;
    /** The furthest along: the strip stays inside Reach's box. */
    public static final int MAX_BLOCKS = Reach.RADIUS - SIDE - 2;

    private GoalPick() {
    }

    /**
     * The reached cell farthest along the view from (px, pz) looking at {@code yaw} (Minecraft's: 0 is +z, 90 is -x),
     * at most {@code blocks} along and {@link #SIDE} (and a half) to the side, measured from the cell's middle. Ties
     * go to the one nearer the line, then to the one with fewer ticks. Null when none is.
     */
    public static Goal.Block forward(Reach r, double px, double pz, float yaw, int blocks) {
        double rad = Math.toRadians(yaw), dx = -Math.sin(rad), dz = Math.cos(rad);
        double[] best = {Double.NEGATIVE_INFINITY, 0, 0};
        int[][] hold = new int[1][];
        r.forEach((x, y, z, feetY, ticks) -> {
            if (ticks == Float.POSITIVE_INFINITY) return;
            double mx = x + 0.5 - px, mz = z + 0.5 - pz;
            double along = mx * dx + mz * dz, side = Math.abs(mx * dz - mz * dx);
            if (along <= 1e-9 || along > blocks + 1e-9 || side > SIDE + 0.5) return;
            boolean better = along > best[0] + 1e-9
                    || along > best[0] - 1e-9 && (side < best[1] - 1e-9 || side < best[1] + 1e-9 && ticks < best[2]);
            if (!better) return;
            best[0] = along;
            best[1] = side;
            best[2] = ticks;
            hold[0] = new int[]{x, y, z};
        });
        int[] at = hold[0];
        return at == null ? null : new Goal.Block(at[0], at[1], at[2]);
    }
}
