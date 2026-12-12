package io.github.svgbml.minepather.core.physics;

/** Keys held during one tick, plus the yaw to face. */
public record Inputs(boolean forward, boolean back, boolean left, boolean right,
                     boolean jump, boolean sneak, boolean sprint, boolean useItem, float yaw) {

    public static Inputs none(float yaw) {
        return new Inputs(false, false, false, false, false, false, false, false, yaw);
    }

    public static Inputs walk(float yaw) {
        return new Inputs(true, false, false, false, false, false, false, false, yaw);
    }

    public static Inputs sprint(float yaw) {
        return new Inputs(true, false, false, false, false, false, true, false, yaw);
    }

    public Inputs withJump(boolean j) {
        return new Inputs(forward, back, left, right, j, sneak, sprint, useItem, yaw);
    }

    public Inputs withSneak(boolean s) {
        return new Inputs(forward, back, left, right, jump, s, sprint, useItem, yaw);
    }

    public Inputs withYaw(float y) {
        return new Inputs(forward, back, left, right, jump, sneak, sprint, useItem, y);
    }

    /** With the use key (right click): slows you like an item in use; aimed at a button in reach, presses it. */
    public Inputs withUse(boolean u) {
        return new Inputs(forward, back, left, right, jump, sneak, sprint, u, yaw);
    }

    public Inputs withStrafe(boolean l, boolean r) {
        return new Inputs(forward, back, l, r, jump, sneak, sprint, useItem, yaw);
    }
}
