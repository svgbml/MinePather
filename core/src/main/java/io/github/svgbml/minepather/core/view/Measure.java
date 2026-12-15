package io.github.svgbml.minepather.core.view;

import java.util.Locale;

/** #measure's line: between two blocks, the distance, how much of it is across and up, and the running time. */
public final class Measure {
    private Measure() {
    }

    /**
     * {@code 12.4 blocks (9.0 across, +3 up) · 3.2 s of running}; a fall reads {@code -8 down}, the same height
     * {@code level}; {@code ticks < 0} (no route found) reads {@code · no route between them}.
     */
    public static String text(int[] a, int[] b, int ticks) {
        int dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2];
        double across = Math.sqrt((double) dx * dx + (double) dz * dz), all = Math.sqrt(across * across + (double) dy * dy);
        String rise = dy > 0 ? "+" + dy + " up" : dy < 0 ? dy + " down" : "level";
        String time = ticks < 0 ? "no route between them" : String.format(Locale.ROOT, "%.1f s of running", ticks / 20.0);
        return String.format(Locale.ROOT, "%.1f blocks (%.1f across, %s) · %s", all, across, rise, time);
    }
}
