package io.github.svgbml.minepather.core.physics;

/**
 * Keys held during one tick, plus the yaw to face.
 * <p>
 * An item tick ({@link #itemTick}) also names a hotbar slot, 0 to 8: that slot is selected, and {@code useItem} uses
 * its item ({@link Hotbar}), never a map's button. {@code pitch} is the aim for an item (NaN: leave the camera's pitch
 * as it is); the physics reads it only for an item's aim. Every tick of a move that uses an item carries its slot.
 * Other ticks have slot -1 and pitch NaN, and their {@code useItem} presses a map button in reach or slows you as an
 * item in use does.
 */
public record Inputs(boolean forward, boolean back, boolean left, boolean right,
                     boolean jump, boolean sneak, boolean sprint, boolean useItem, float yaw, int slot, float pitch) {

    /** Keys only: no slot, no pitch. */
    public Inputs(boolean forward, boolean back, boolean left, boolean right,
                  boolean jump, boolean sneak, boolean sprint, boolean useItem, float yaw) {
        this(forward, back, left, right, jump, sneak, sprint, useItem, yaw, -1, Float.NaN);
    }

    public static Inputs none(float yaw) {
        return new Inputs(false, false, false, false, false, false, false, false, yaw);
    }

    public static Inputs walk(float yaw) {
        return new Inputs(true, false, false, false, false, false, false, false, yaw);
    }

    public static Inputs sprint(float yaw) {
        return new Inputs(true, false, false, false, false, false, true, false, yaw);
    }

    /** No keys, slot picked and the aim set: the tick before an item's use, so the server sees that aim. */
    public static Inputs aim(int slot, float yaw, float pitch) {
        return new Inputs(false, false, false, false, false, false, false, false, yaw, slot, pitch);
    }

    /** No keys but the use key, with that slot and aim. */
    public static Inputs use(int slot, float yaw, float pitch) {
        return new Inputs(false, false, false, false, false, false, false, true, yaw, slot, pitch);
    }

    /** Whether this tick picks a hotbar slot, and so uses that slot's item rather than pressing a button. */
    public boolean itemTick() {
        return slot >= 0;
    }

    public Inputs withJump(boolean j) {
        return new Inputs(forward, back, left, right, j, sneak, sprint, useItem, yaw, slot, pitch);
    }

    public Inputs withSneak(boolean s) {
        return new Inputs(forward, back, left, right, jump, s, sprint, useItem, yaw, slot, pitch);
    }

    public Inputs withYaw(float y) {
        return new Inputs(forward, back, left, right, jump, sneak, sprint, useItem, y, slot, pitch);
    }

    /**
     * With the use key (right click). Without a slot: slows you like an item in use; aimed at a button in reach,
     * presses it. With a slot: uses that slot's item.
     */
    public Inputs withUse(boolean u) {
        return new Inputs(forward, back, left, right, jump, sneak, sprint, u, yaw, slot, pitch);
    }

    public Inputs withStrafe(boolean l, boolean r) {
        return new Inputs(forward, back, l, r, jump, sneak, sprint, useItem, yaw, slot, pitch);
    }

    /** With hotbar slot s picked (0 to 8), or -1 for no item tick. */
    public Inputs withSlot(int s) {
        return new Inputs(forward, back, left, right, jump, sneak, sprint, useItem, yaw, s, pitch);
    }

    /** With the aim's pitch (degrees, down positive, as the game's xRot), or NaN to leave it. */
    public Inputs withPitch(float p) {
        return new Inputs(forward, back, left, right, jump, sneak, sprint, useItem, yaw, slot, p);
    }
}
