package io.github.svgbml.minepather.core.view;

import java.util.ArrayList;
import java.util.List;

/**
 * Lengths along a drawn route (a path of feet positions, one a tick), and what the route's looks read from them: how
 * far ahead to draw, the stretch behind the player, evenly spaced points (arrows, flowing dots) and dashes. The
 * lengths are worked out once per path; everything else only reads them.
 */
public final class RouteLine {
    private RouteLine() {
    }

    /** {@code cum[i]}: the length of the path, in 3D, from point 0 to point i. */
    public static double[] lengths(List<double[]> path) {
        double[] cum = new double[path.size()];
        for (int i = 1; i < cum.length; i++) {
            double[] a = path.get(i - 1), b = path.get(i);
            double dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2];
            cum[i] = cum[i - 1] + Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
        return cum;
    }

    /**
     * The last point at most {@code blocks} along the path from point {@code from} (at least {@code from}); with
     * {@code blocks <= 0}, the last point of the path.
     */
    public static int ahead(double[] cum, int from, double blocks) {
        if (blocks <= 0) return cum.length - 1;
        int i = from;
        while (i + 1 < cum.length && cum[i + 1] - cum[from] <= blocks + 1e-9) i++;
        return i;
    }

    /** The first point at most {@code blocks} back along the path from point {@code from} (at most {@code from}). */
    public static int behind(double[] cum, int from, double blocks) {
        int i = from;
        while (i > 0 && cum[from] - cum[i - 1] <= blocks + 1e-9) i--;
        return i;
    }

    /**
     * Points at the lengths {@code offset + k·spacing} along the path that fall between point {@code from} and point
     * {@code to}, each {@code {x, y, z, dx, dy, dz}} with the unit direction of its step. The spacing is counted from
     * the start of the path, so the points don't move along as {@code from} does.
     */
    public static List<double[]> every(List<double[]> path, double[] cum, int from, int to, double spacing, double offset) {
        List<double[]> out = new ArrayList<>();
        if (spacing <= 0 || to <= from) return out;
        double lo = cum[from], hi = cum[to];
        double s = offset + Math.ceil((lo - offset) / spacing - 1e-9) * spacing;
        int i = from + 1;
        for (; s <= hi + 1e-9; s += spacing) {
            while (i < to && cum[i] < s) i++;
            double len = cum[i] - cum[i - 1];
            if (len < 1e-9) continue;
            double[] a = path.get(i - 1), b = path.get(i);
            double t = Math.max(0, Math.min(1, (s - cum[i - 1]) / len));
            double dx = (b[0] - a[0]) / len, dy = (b[1] - a[1]) / len, dz = (b[2] - a[2]) / len;
            out.add(new double[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t, dx, dy, dz});
        }
        return out;
    }

    /**
     * The parts of steps {@code from + 1 .. to} (step i goes from point i - 1 to point i) that a dashed line draws:
     * {@code on} blocks drawn, {@code off} blocks left out, the pattern counted from the start of the path so the
     * dashes stay put as {@code from} moves. Each part is {@code {ax, ay, az, bx, by, bz, step}}. With {@code off <= 0}
     * every step is one whole part, so a solid line goes the same way through the drawing code.
     */
    public static List<double[]> pieces(List<double[]> path, double[] cum, int from, int to, double on, double off) {
        List<double[]> out = new ArrayList<>();
        for (int i = Math.max(1, from + 1); i <= to; i++) {
            double[] a = path.get(i - 1), b = path.get(i);
            if (off <= 0 || on <= 0) {
                out.add(new double[]{a[0], a[1], a[2], b[0], b[1], b[2], i});
                continue;
            }
            double s0 = cum[i - 1], s1 = cum[i], len = s1 - s0;
            if (len < 1e-9) continue;
            double period = on + off;
            // the dashes that overlap [s0, s1]: dash n covers [n·period, n·period + on]
            for (long n = (long) Math.floor(s0 / period); n * period < s1; n++) {
                double d0 = Math.max(s0, n * period), d1 = Math.min(s1, n * period + on);
                if (d1 - d0 < 1e-9) continue;
                double t0 = (d0 - s0) / len, t1 = (d1 - s0) / len;
                out.add(new double[]{a[0] + (b[0] - a[0]) * t0, a[1] + (b[1] - a[1]) * t0, a[2] + (b[2] - a[2]) * t0,
                        a[0] + (b[0] - a[0]) * t1, a[1] + (b[1] - a[1]) * t1, a[2] + (b[2] - a[2]) * t1, i});
            }
        }
        return out;
    }

    /**
     * How far along (0 to {@code spacing}) points moving at {@code speed} blocks a second are, at game tick
     * {@code ticks} plus {@code partial} of a tick: the offset for {@link #every} that makes them flow.
     */
    public static double phase(long ticks, float partial, double speed, double spacing) {
        double s = ((ticks + (double) partial) / 20 * speed) % spacing;
        return s < 0 ? s + spacing : s;
    }
}
