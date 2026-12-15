package io.github.svgbml.minepather.core.view;

import java.util.List;

/** Show barriers' world border: a grid of lines on each side of the border near the player. */
public final class BorderGrid {
    private BorderGrid() {
    }

    /** A side is drawn when the player is this many blocks from it or nearer; its grid reaches this far along it. */
    public static final int REACH = 16;
    /** The grid reaches this many blocks below and above the player. */
    public static final int HEIGHT = 8;

    /**
     * The lines, {ax, ay, az, bx, by, bz}, on each side of the border from (minX, minZ) to (maxX, maxZ) that the
     * player at (px, py, pz) is within {@link #REACH} blocks of: a line up the side at each whole block within
     * {@link #REACH} of the player along it (33), from {@link #HEIGHT} below to {@link #HEIGHT} above the player's
     * block, and a line along the side at each whole block in that height (17). They sit on whole blocks, so they
     * don't move as the player walks, and stop at the border's corners.
     */
    public static List<double[]> lines(double minX, double maxX, double minZ, double maxZ, double px, double py, double pz) {
        List<double[]> out = new java.util.ArrayList<>();
        int y0 = (int) Math.floor(py) - HEIGHT, y1 = (int) Math.floor(py) + HEIGHT;
        int bx = (int) Math.floor(px), bz = (int) Math.floor(pz);
        for (double x : new double[]{minX, maxX})
            if (Math.abs(px - x) <= REACH) side(out, true, x, Math.max(minZ, bz - REACH), Math.min(maxZ, bz + REACH), y0, y1);
        for (double z : new double[]{minZ, maxZ})
            if (Math.abs(pz - z) <= REACH) side(out, false, z, Math.max(minX, bx - REACH), Math.min(maxX, bx + REACH), y0, y1);
        return out;
    }

    /** The grid on the side at {@code at} (x when {@code onX}, else z), from {@code lo} to {@code hi} along it. */
    private static void side(List<double[]> out, boolean onX, double at, double lo, double hi, int y0, int y1) {
        if (lo > hi) return;
        for (double u = Math.ceil(lo); u <= hi; u++)
            out.add(onX ? new double[]{at, y0, u, at, y1, u} : new double[]{u, y0, at, u, y1, at});
        for (int y = y0; y <= y1; y++)
            out.add(onX ? new double[]{at, y, lo, at, y, hi} : new double[]{lo, y, at, hi, y, at});
    }
}
