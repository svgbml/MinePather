package io.github.svgbml.minepather.core.physics;

/** Minecraft's Mth: the sine lookup table and floor/ceil, so results match the game bit for bit. */
public final class Mth {
    private static final float[] SIN = new float[65536];

    static {
        for (int i = 0; i < SIN.length; i++) {
            SIN[i] = (float) Math.sin((double) i * Math.PI * 2.0 / 65536.0);
        }
    }

    /** 1.21.11+: the table and lookup by double angle. */
    private static final float[] SIN_D = new float[65536];

    static {
        for (int i = 0; i < SIN_D.length; i++) SIN_D[i] = (float) Math.sin(i / 10430.378350470453);
    }

    public static float sin(double v) {
        return SIN_D[(int) ((long) (v * 10430.378350470453) & 65535L)];
    }

    public static float cos(double v) {
        return SIN_D[(int) ((long) (v * 10430.378350470453 + 16384.0) & 65535L)];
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
