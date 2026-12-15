package io.github.svgbml.minepather.core.view;

import java.util.Locale;

/**
 * The colours that mean something on the route and the HUD (easy or hard, good or bad, the goal and the
 * checkpoints), in two schemes: the default yellow to red, and one for colour-blind players from the Okabe-Ito
 * palette, blue to orange. Colours are {r, g, b}, 0 to 1. Colours that only say what a thing is (red barriers, gold
 * finds, pink players) stay as they are in both.
 */
public final class Palette {
    private Palette() {
    }

    public enum Scheme { DEFAULT, COLOUR_BLIND }

    /** {@code default}, or {@code colour-blind} (also {@code color-blind}, {@code colourblind}); else null. */
    public static Scheme scheme(String s) {
        String k = s.toLowerCase(Locale.ROOT).replace("-", "").replace("_", "").replace("color", "colour");
        if (k.equals("default")) return Scheme.DEFAULT;
        if (k.equals("colourblind")) return Scheme.COLOUR_BLIND;
        return null;
    }

    /** The name {@link #scheme} reads. */
    public static String name(Scheme s) {
        return s == Scheme.COLOUR_BLIND ? "colour-blind" : "default";
    }

    private static float[] hex(int rgb) {
        return new float[]{(rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f};
    }

    private static final float[] WALK = {0.33f, 0.85f, 1f}, EASY = {1f, 0.9f, 0.2f}, HARD = {1f, 0.2f, 0.2f},
            GOAL = {0.33f, 1f, 0.4f}, CHECKPOINT = {1f, 0.85f, 0.25f};
    // Okabe-Ito; walking is a light grey, as its sky blue sits too near the easy blue
    private static final float[] CB_WALK = {0.85f, 0.85f, 0.85f}, CB_EASY = hex(0x0072B2), CB_HARD = hex(0xE69F00),
            CB_GOAL = hex(0x009E73), CB_CHECKPOINT = hex(0xF0E442), CB_GOOD = hex(0x56B4E9), CB_BAD = hex(0xD55E00);

    public static float[] walk(Scheme s) {
        return (s == Scheme.COLOUR_BLIND ? CB_WALK : WALK).clone();
    }

    /** A jump's colour, from the easiest (hardness 0) to one at the limit (1). */
    public static float[] jump(Scheme s, double hardness) {
        float t = (float) Math.max(0, Math.min(1, hardness));
        float[] a = s == Scheme.COLOUR_BLIND ? CB_EASY : EASY, b = s == Scheme.COLOUR_BLIND ? CB_HARD : HARD;
        return new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
    }

    public static float[] goal(Scheme s) {
        return (s == Scheme.COLOUR_BLIND ? CB_GOAL : GOAL).clone();
    }

    public static float[] checkpoint(Scheme s) {
        return (s == Scheme.COLOUR_BLIND ? CB_CHECKPOINT : CHECKPOINT).clone();
    }

    /** A safe landing, a good grade. */
    public static float[] good(Scheme s) {
        return s == Scheme.COLOUR_BLIND ? CB_GOOD.clone() : goal(s);
    }

    /** An unsafe landing, a bad grade. */
    public static float[] bad(Scheme s) {
        return s == Scheme.COLOUR_BLIND ? CB_BAD.clone() : jump(s, 1);
    }

    /** {r, g, b} as an opaque ARGB colour, as the HUD draws it. */
    public static int argb(float[] c) {
        int r = Math.round(255 * c[0]), g = Math.round(255 * c[1]), b = Math.round(255 * c[2]);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }
}
