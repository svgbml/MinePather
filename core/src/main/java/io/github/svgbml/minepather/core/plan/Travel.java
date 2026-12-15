package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.Blocks;
import io.github.svgbml.minepather.core.world.World;

/**
 * Long-distance travel (#travel): the next leg toward a far goal, at most {@link #LEG} blocks on, along the straight
 * line, on the surface of a loaded chunk. A leg on the surface keeps the goto that walks it out of caves; the next leg
 * is picked once this one is reached, from the chunks loaded by then.
 */
public final class Travel {
    /** The longest leg, in blocks; and how far across the line a leg's column may be. */
    public static final int LEG = 96, SIDE = 8;
    /** The shortest leg looked for. */
    static final int MIN = 8;

    /** Whether chunk (cx, cz) is loaded: its blocks are there to read. */
    public interface Loaded {
        boolean chunk(int cx, int cz);
    }

    private Travel() {
    }

    /** Within one leg of the goal: the goal itself is the next leg. */
    public static boolean last(double px, double pz, int tx, int tz) {
        return Math.hypot(tx + 0.5 - px, tz + 0.5 - pz) <= LEG;
    }

    /**
     * The next leg from (px, pz) toward column (tx, tz): the points of the line every block, from {@code min(LEG,
     * distance)} back to {@link #MIN}; the first whose chunk is loaded and has a column within {@link #SIDE} across
     * the line whose surface stands ({@link #stands}) gives the leg, the column nearest the line. Its feet block, or
     * null when no point has one.
     */
    public static Goal.Block next(World w, Loaded loaded, double px, double pz, int tx, int tz) {
        double dx = tx + 0.5 - px, dz = tz + 0.5 - pz, d = Math.hypot(dx, dz);
        if (d < 1e-9) return null;
        double ux = dx / d, uz = dz / d;
        for (int k = (int) Math.min(LEG, Math.floor(d)); k >= MIN; k--) {
            double ax = px + ux * k, az = pz + uz * k;
            int cx = (int) Math.floor(ax), cz = (int) Math.floor(az);
            if (!loaded.chunk(cx >> 4, cz >> 4)) continue;
            for (int o = 0; o <= 2 * SIDE; o++) {
                int off = (o + 1) / 2 * (o % 2 == 0 ? -1 : 1); // 0, 1, -1, 2, -2, ...
                int x = (int) Math.floor(ax - uz * off), z = (int) Math.floor(az + ux * off);
                if (Math.hypot(x + 0.5 - px, z + 0.5 - pz) > LEG || !loaded.chunk(x >> 4, z >> 4)) continue;
                int y = stands(w, x, z);
                if (y != Integer.MIN_VALUE) return new Goal.Block(x, y, z);
            }
        }
        return null;
    }

    /**
     * The feet height on column (x, z)'s surface ({@link World#surfaceY}) when it stands: a floor with a collision box
     * or water under the feet (or at them: a slab, the top of the water), and not leaves (the top of a tree), lava or
     * fire. {@link Integer#MIN_VALUE} when it doesn't, or the column is empty.
     */
    static int stands(World w, int x, int z) {
        int y = w.surfaceY(x, z);
        if (y <= w.minY) return Integer.MIN_VALUE;
        BlockState feet = w.get(x, y, z), top = feet != null && solidOrFluid(w, x, y, z, feet) ? feet : w.get(x, y - 1, z);
        if (top == null || top.name.endsWith("leaves") || top.is(BlockState.FLUID_LAVA) || top.is(BlockState.FIRE)
                || top.is(BlockState.HAZARD_INSIDE)) return Integer.MIN_VALUE;
        int ty = top == feet ? y : y - 1;
        return top.is(BlockState.FLUID_WATER) || solidOrFluid(w, x, ty, z, top) ? y : Integer.MIN_VALUE;
    }

    private static boolean solidOrFluid(World w, int x, int y, int z, BlockState st) {
        return st.is(BlockState.FLUID_WATER) || st.is(BlockState.FLUID_LAVA) || !Blocks.collision(w, x, y, z, st, null).isEmpty();
    }
}
