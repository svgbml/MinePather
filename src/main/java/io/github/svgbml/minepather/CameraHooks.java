package io.github.svgbml.minepather;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/** What the zoom and freecam mixins call into (the classes behind them aren't public). */
public final class CameraHooks {
    private CameraHooks() {
    }

    /** Guards {@link #turn} against the turn it makes itself. */
    private static boolean turning;

    /** Once a frame, before it is drawn (MouseHandlerMixin). */
    public static void frame() {
        Minecraft mc = Minecraft.getInstance();
        Zoom.frame(mc);
        Freecam.frame(mc);
    }

    /** Whether MinePather's freecam is on. */
    public static boolean freecam() {
        return Freecam.on();
    }

    /** Whether to draw this client's player while the world is drawn: in freecam, once the camera is out of it. */
    public static boolean showBody() {
        Minecraft mc = Minecraft.getInstance();
        Entity cam = Freecam.camera();
        if (cam == null || mc.player == null) return false;
        return !mc.player.getBoundingBox().inflate(0.3).contains(cam.getEyePosition(Compat.partialTick(mc)));
    }

    /** Whether p is the player freecam leaves behind (it still counts as the one the game controls). */
    public static boolean freecamOwns(Entity p) {
        return Freecam.on() && p == Minecraft.getInstance().player;
    }

    /**
     * The mouse turns an entity (Entity.turn, which only the mouse calls for the player): in freecam the camera turns
     * instead, and while zoomed it turns slower. During a route flythrough the flythrough steers the camera, so the
     * turn is dropped (the player doesn't turn either). True if this took the turn, so the game's own is skipped.
     */
    public static boolean turn(Entity e, double dx, double dy) {
        Minecraft mc = Minecraft.getInstance();
        if (turning || e != mc.player) return false;
        if (Freecam.flying()) return true;
        double s = Zoom.mouse();
        Entity cam = Freecam.camera();
        if (cam == null && s == 1) return false;
        turning = true;
        try {
            (cam != null ? cam : e).turn(dx * s, dy * s);
        } finally {
            turning = false;
        }
        return true;
    }

    /**
     * Minecraft.pauseGame was called (FlythroughMixin): Esc or F3+Esc in the game, or the window losing focus. With
     * the window active and no screen open (a key, not focus loss) it ends a route flythrough instead of opening the
     * pause menu; true if it did, so the pause is skipped. A second Esc then pauses as usual.
     */
    public static boolean escape() {
        Minecraft mc = Minecraft.getInstance();
        return mc.isWindowActive() && mc.screen == null && Freecam.endFlythrough(mc, null);
    }

    /** A scroll of the mouse wheel in the game (no screen open); true if zoom (Z held) or freecam (speed) took it. */
    public static boolean scroll(double amount) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || mc.player == null) return false;
        return Zoom.scroll(mc, amount) || Freecam.scroll(mc, amount);
    }

    /** Whether a key press is freecam's to fly with, so it doesn't reach the movement key bindings. */
    public static boolean flies(com.mojang.blaze3d.platform.InputConstants.Key key) {
        return Freecam.flies(Minecraft.getInstance(), key);
    }

    /** Before (true) and after (false) the game sets every key binding from the keyboard: see Freecam.keep. */
    public static void keepMovementKeys(boolean before) {
        Freecam.keep(Minecraft.getInstance(), before);
    }

    /** Right before the game acts on a click (attack or use); true drops it. See FreecamClicks. */
    public static boolean click(boolean attack) {
        return FreecamClicks.click(Minecraft.getInstance(), attack);
    }

    /** The field of view the game draws with, zoomed. */
    public static double fov(double fov, boolean useFovSetting) {
        return Zoom.fov(fov, useFovSetting);
    }
}
