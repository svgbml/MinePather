package io.github.svgbml.minepather.core.plan;

/** Grid geometry the guide and rough maps share. */
final class Geometry {
    private Geometry() {}

    /** Whether column (x, z) has room for the body. */
    interface Column {
        boolean open(int x, int z);
    }

    /**
     * Whether every column the line from the middle of s to the middle of e crosses is open (an exact grid walk).
     * Where the line passes exactly through a corner it only touches the two columns beside it, so it is blocked
     * only if both are. The start column counts with {@code withStart}, the end column with {@code withEnd}.
     */
    static boolean segmentClear(int sx, int sz, int ex, int ez, boolean withStart, boolean withEnd, Column open) {
        int nx = Math.abs(ex - sx), nz = Math.abs(ez - sz), stepX = Integer.signum(ex - sx), stepZ = Integer.signum(ez - sz);
        int x = sx, z = sz;
        if (withStart && !open.open(x, z)) return false;
        for (int ix = 0, iz = 0; ix < nx || iz < nz; ) {
            long cx = (1 + 2L * ix) * nz, cz = (1 + 2L * iz) * nx; // which boundary comes first, scaled to integers
            if (cx == cz) {
                if (!open.open(x + stepX, z) && !open.open(x, z + stepZ)) return false;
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
            if ((withEnd || x != ex || z != ez) && !open.open(x, z)) return false;
        }
        return true;
    }
}
