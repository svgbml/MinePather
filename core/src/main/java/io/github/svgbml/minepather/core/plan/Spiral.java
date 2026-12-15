package io.github.svgbml.minepather.core.plan;

import java.util.Set;

/**
 * #explore's way out: square rings of chunks round the start chunk, {@link #STEP} chunks apart, each walked round from
 * its east side counter-clockwise on the map (east, north, west, south) in steps of {@link #STEP} chunks, before the
 * next ring out. The next target is the first point not seen yet; past {@link #MAX_RING} rings (2,048 blocks) there is
 * none.
 */
public final class Spiral {
    public static final int STEP = 4, MAX_RING = 32;

    private Spiral() {
    }

    /** One chunk as a key for the seen set. */
    public static long key(int cx, int cz) {
        return (long) cx << 32 | (cz & 0xffffffffL);
    }

    /** The first point of the rings round chunk (cx, cz) whose chunk isn't in seen, {cx, cz}; null past the last ring. */
    public static int[] next(int cx, int cz, Set<Long> seen) {
        for (int k = 1; k <= MAX_RING; k++) {
            int r = STEP * k;
            // east side, up to the north-east corner (north is -z)
            for (int z = 0; z >= -r; z -= STEP) if (!seen.contains(key(cx + r, cz + z))) return new int[]{cx + r, cz + z};
            for (int x = r - STEP; x >= -r; x -= STEP) if (!seen.contains(key(cx + x, cz - r))) return new int[]{cx + x, cz - r};
            for (int z = -r + STEP; z <= r; z += STEP) if (!seen.contains(key(cx - r, cz + z))) return new int[]{cx - r, cz + z};
            for (int x = -r + STEP; x <= r; x += STEP) if (!seen.contains(key(cx + x, cz + r))) return new int[]{cx + x, cz + r};
            for (int z = r - STEP; z >= STEP; z -= STEP) if (!seen.contains(key(cx + r, cz + z))) return new int[]{cx + r, cz + z};
        }
        return null;
    }

    /** Which ring point (cx, cz) lies on round the start (sx, sz): its distance in chunks over STEP, the larger axis. */
    public static int ring(int sx, int sz, int cx, int cz) {
        return Math.max(Math.abs(cx - sx), Math.abs(cz - sz)) / STEP;
    }
}
