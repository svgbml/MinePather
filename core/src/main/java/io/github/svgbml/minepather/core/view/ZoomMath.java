package io.github.svgbml.minepather.core.view;

/**
 * The maths of the zoom key: how strong the zoom is after some scroll steps, how it eases there frame by frame, the
 * field of view it gives and how much slower the mouse turns. Plain functions, so they can be tested without the game.
 * A zoom of 4 makes things look 4 times as big in the middle of the screen (the field of view is narrowed so that
 * tan(fov / 2) is 4 times smaller), so the mouse turns 4 times slower to move the view as far across the screen.
 */
public final class ZoomMath {
    private ZoomMath() {
    }

    /** Weakest and strongest zoom. */
    public static final double MIN = 1, MAX = 50;
    /** One scroll step multiplies the zoom by this (up zooms in, down out). */
    public static final double STEP = 1.25;
    /** How fast a smooth zoom closes the gap: the part left after t seconds is exp(-RATE * t). */
    public static final double RATE = 14;

    /** The zoom after {@code steps} scroll steps from {@code start} (both may be fractions), kept in MIN..MAX. */
    public static double level(double start, double steps) {
        return clamp(start * Math.pow(STEP, steps));
    }

    /** The zoom one frame later, {@code seconds} after the last: straight to {@code target}, or easing toward it. */
    public static double ease(double current, double target, double seconds, boolean smooth) {
        if (!smooth || seconds <= 0 && current == target) return target;
        double left = (current - target) * Math.exp(-RATE * Math.max(0, seconds));
        // close enough to show no difference: stop there, so a zoom that ended is exactly 1 again
        return Math.abs(left) < 1e-3 * target ? target : target + left;
    }

    /** The field of view (degrees) that zooms {@code fov} by {@code zoom}. */
    public static double fov(double fov, double zoom) {
        if (zoom <= 1) return fov;
        double half = Math.toRadians(fov) / 2;
        return Math.toDegrees(2 * Math.atan(Math.tan(half) / zoom));
    }

    /** What the mouse's turning is multiplied by at this zoom. */
    public static double mouse(double zoom) {
        return 1 / Math.max(1, zoom);
    }

    public static double clamp(double zoom) {
        return Math.max(MIN, Math.min(MAX, zoom));
    }
}
