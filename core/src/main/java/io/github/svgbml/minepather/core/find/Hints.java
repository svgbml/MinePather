package io.github.svgbml.minepather.core.find;

import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.Reach;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A walk over the map that asks a server's hint command (such as {@code /hint}) every few seconds
 * how far the nearest block still to find is, and stops once the answer is a distance. The map is cut into cubes of
 * {@link #CELL} blocks; where the answer was "not near", the cubes wholly within the hint's radius of where it was asked
 * count as covered (the radius is in three dimensions: a block high above or far below can be out of it), and the walk
 * goes on to the nearest place it can get to (by running time, {@link Reach}) in a cube not covered yet.
 */
public final class Hints {
    /** A cell's side, in blocks. */
    public static final int CELL = 16;
    /** From a cell's middle to its corners. */
    private static final double HALF_DIAGONAL = CELL * Math.sqrt(3) / 2;

    /**
     * A number followed by a unit of distance ("15 meter", "7.5 blocks", "3m", "120 blokken"): the hint's answer when
     * something is near. Anything else in reply (a "you're not near any" line) means walk on.
     */
    private static final Pattern DISTANCE = Pattern.compile(
            "(\\d+(?:[.,]\\d+)?)\\s*(?:meters?|metres?|m|blocks?|blokken|blok)(?![a-z])");

    private final Set<Long> covered = new HashSet<>();
    private final Set<Long> skipped = new HashSet<>();

    /** The distance a hint reply gives, NaN when it gives none. */
    public static double distance(String reply) {
        Matcher m = DISTANCE.matcher(reply.toLowerCase(Locale.ROOT));
        return m.find() ? Double.parseDouble(m.group(1).replace(',', '.')) : Double.NaN;
    }

    /** The cell of block (x, y, z). */
    public static long cell(int x, int y, int z) {
        long cx = Math.floorDiv(x, CELL) & 0x1fffffL, cy = Math.floorDiv(y, CELL) & 0x1fffffL, cz = Math.floorDiv(z, CELL) & 0x1fffffL;
        return cx << 42 | cy << 21 | cz;
    }

    /**
     * The hint found nothing within {@code radius} of (x, y, z): every cell wholly inside that ball is covered (its
     * middle at most the radius less half its diagonal off).
     */
    public void cover(double x, double y, double z, double radius) {
        double r = radius - HALF_DIAGONAL;
        if (r < 0) return;
        int c0x = (int) Math.floor((x - r) / CELL), c1x = (int) Math.floor((x + r) / CELL);
        int c0y = (int) Math.floor((y - r) / CELL), c1y = (int) Math.floor((y + r) / CELL);
        int c0z = (int) Math.floor((z - r) / CELL), c1z = (int) Math.floor((z + r) / CELL);
        for (int cx = c0x; cx <= c1x; cx++)
            for (int cy = c0y; cy <= c1y; cy++)
                for (int cz = c0z; cz <= c1z; cz++) {
                    double mx = cx * CELL + CELL / 2.0 - x, my = cy * CELL + CELL / 2.0 - y, mz = cz * CELL + CELL / 2.0 - z;
                    if (mx * mx + my * my + mz * mz <= r * r + 1e-9) covered.add(cell(cx * CELL, cy * CELL, cz * CELL));
                }
    }

    /** Whether the cell of block (x, y, z) is covered. */
    public boolean covered(int x, int y, int z) {
        return covered.contains(cell(x, y, z));
    }

    /** Cells covered so far. */
    public int coveredCells() {
        return covered.size();
    }

    /** The cell of block (x, y, z) is given up on (no route there): it isn't picked again. */
    public void skip(int x, int y, int z) {
        skipped.add(cell(x, y, z));
    }

    /**
     * The next place to walk to: of the places reached, the one with the fewest ticks in a cell neither covered nor
     * skipped, nearer its cell's middle on a tie; null when every reached place is in one.
     */
    public Goal.Block next(Reach r) {
        double[] best = {Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY};
        int[][] hold = new int[1][];
        r.forEach((x, y, z, feetY, ticks) -> {
            if (ticks == Float.POSITIVE_INFINITY) return;
            // the cell of where the head is when standing there
            long c = cell(x, y + 1, z);
            if (covered.contains(c) || skipped.contains(c)) return;
            double mx = Math.floorMod(x, CELL) + 0.5 - CELL / 2.0, mz = Math.floorMod(z, CELL) + 0.5 - CELL / 2.0;
            double off = mx * mx + mz * mz;
            if (ticks < best[0] - 1e-6 || ticks < best[0] + 1e-6 && off < best[1]) {
                best[0] = ticks;
                best[1] = off;
                hold[0] = new int[]{x, y, z};
            }
        });
        int[] at = hold[0];
        return at == null ? null : new Goal.Block(at[0], at[1], at[2]);
    }
}
