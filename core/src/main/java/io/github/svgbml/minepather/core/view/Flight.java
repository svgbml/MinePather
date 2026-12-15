package io.github.svgbml.minepather.core.view;

/**
 * How the free camera flies: through blocks, with no gravity, moving along the ground the way it faces (looking up or
 * down doesn't tilt the flight), up and down on its own keys, faster while sprinting. It speeds up and slows down over
 * a short moment rather than at once, so it doesn't jerk. Yaw as in Minecraft: degrees, 0 looks toward +z, 90 toward
 * -x. Plain functions, so they can be tested without the game.
 */
public final class Flight {
    private Flight() {
    }

    /** Slowest and fastest flight, blocks a second. */
    public static final double MIN_SPEED = 0.25, MAX_SPEED = 200;
    /** One scroll step multiplies the speed by this (up faster, down slower). */
    public static final double STEP = 1.25;
    /** Sprinting multiplies the speed by this. */
    public static final double SPRINT = 2.5;
    /** How fast the camera reaches the speed the keys ask for: the part left after t seconds is exp(-RATE * t). */
    public static final double RATE = 12;

    /** The speed after {@code steps} scroll steps from {@code start}, kept in MIN_SPEED..MAX_SPEED. */
    public static double speed(double start, double steps) {
        return Math.max(MIN_SPEED, Math.min(MAX_SPEED, start * Math.pow(STEP, steps)));
    }

    /**
     * The velocity (blocks a second, x y z) the keys ask for. {@code forward} is 1 for forward, -1 for back, 0 for
     * both or neither; {@code left} likewise (1 left, -1 right) and {@code up} (1 up, -1 down). Going diagonally is
     * no faster than straight on.
     */
    public static double[] wanted(int forward, int left, int up, boolean sprint, float yaw, double speed) {
        double s = speed * (sprint ? SPRINT : 1);
        double r = Math.toRadians(yaw), sin = Math.sin(r), cos = Math.cos(r);
        double x = left * cos - forward * sin, z = forward * cos + left * sin, y = up;
        double len = Math.sqrt(x * x + y * y + z * z);
        if (len < 1e-9) return new double[]{0, 0, 0};
        return new double[]{x / len * s, y / len * s, z / len * s};
    }

    /** The velocity {@code seconds} later, part of the way from {@code v} to {@code wanted}. */
    public static double[] ease(double[] v, double[] wanted, double seconds) {
        double keep = Math.exp(-RATE * Math.max(0, seconds));
        double[] out = new double[3];
        for (int i = 0; i < 3; i++) {
            out[i] = wanted[i] + (v[i] - wanted[i]) * keep;
            if (Math.abs(out[i] - wanted[i]) < 1e-3) out[i] = wanted[i];
        }
        return out;
    }
}
