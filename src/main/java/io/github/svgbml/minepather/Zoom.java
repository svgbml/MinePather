package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.view.ZoomMath;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * Zoom: while the zoom key (Z) is held the view narrows, by {@link #start} times at first; scrolling zooms further in
 * or out, and letting go of the key goes back to the normal view and forgets the scrolling. The mouse turns slower by
 * as much as the view is zoomed. Works in freecam too. The maths is in core's ZoomMath.
 */
final class Zoom {
    private Zoom() {
    }

    static KeyMapping key;
    /** How strong the zoom is when the key goes down (setting, minepather.json "zoom"). */
    static double start = 4;
    /** Ease in and out rather than jump (setting, "smoothZoom"). */
    static boolean smooth = true;

    /** Scroll steps since the key went down. */
    private static double steps;
    /** The zoom this frame: 1 is none. */
    private static double now = 1;
    private static long lastFrame;

    /** Whether the zoom key is held (in the game, not in a screen). */
    static boolean held(Minecraft mc) {
        return key != null && key.isDown() && mc.screen == null && mc.player != null;
    }

    /** Once a frame, before it is drawn: moves the zoom toward where the key and the scrolling put it. */
    static void frame(Minecraft mc) {
        long t = System.nanoTime();
        double seconds = lastFrame == 0 ? 0 : Math.min(0.25, (t - lastFrame) / 1e9);
        lastFrame = t;
        boolean down = held(mc);
        if (!down) steps = 0;
        now = ZoomMath.ease(now, down ? ZoomMath.level(start, steps) : 1, seconds, smooth);
    }

    /** A scroll of the mouse wheel; true if it zoomed (the key is held), so the hotbar or freecam leaves it alone. */
    static boolean scroll(Minecraft mc, double amount) {
        if (!held(mc) || amount == 0) return false;
        double before = ZoomMath.level(start, steps);
        steps += amount;
        double after = ZoomMath.level(start, steps);
        steps = Math.log(after / start) / Math.log(ZoomMath.STEP); // at a limit, scrolling back acts at once
        if (after != before)
            mc.player.displayClientMessage(Compat.text(String.format(java.util.Locale.ROOT, "Zoom %.1fx", after)), true);
        return true;
    }

    /** The field of view to draw with, from the game's; the hand's own view (useFovSetting false) stays as it is. */
    static double fov(double fov, boolean useFovSetting) {
        return useFovSetting ? ZoomMath.fov(fov, now) : fov;
    }

    /** What the mouse's turning is multiplied by now. */
    static double mouse() {
        return ZoomMath.mouse(now);
    }
}
