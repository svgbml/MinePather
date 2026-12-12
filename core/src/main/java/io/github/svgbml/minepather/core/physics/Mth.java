package io.github.svgbml.minepather.core.physics;

/** Minecraft's Mth: the sine lookup table and floor/ceil, so results match the game bit for bit. */
public final class Mth {
    private static final float[] SIN = new float[65536];

    static {
        for (int i = 0; i < SIN.length; i++) {
            SIN[i] = (float) Math.sin((double) i * Math.PI * 2.0 / 65536.0);
        }
    }

    /** (float)Math.PI / 180F */
    public static final float DEG = (float) Math.PI / 180F;

    private Mth() {}

    public static float sin(float v) {
        return SIN[(int) (v * 10430.378F) & 65535];
    }

    public static float cos(float v) {
        return SIN[(int) (v * 10430.378F + 16384.0F) & 65535];
    }

    public static int floor(double d) {
        int i = (int) d;
        return d < i ? i - 1 : i;
    }

    public static int ceil(double d) {
        int i = (int) d;
        return d > i ? i + 1 : i;
    }

    public static boolean equal(double a, double b) {
        return Math.abs(b - a) < 1.0E-5F;
    }
}
