package io.github.svgbml.minepather.core.view;

/** The seconds left of a route, from the ticks the plan still has. */
public final class Eta {
    private Eta() {
    }

    /**
     * "8.2 s left", or "≥ 8.2 s left" when the plan doesn't reach the goal yet ({@code whole} false); "" with nothing
     * left. Ticks / 20, to a tenth.
     */
    public static String text(int ticksLeft, boolean whole) {
        if (ticksLeft <= 0) return "";
        return (whole ? "" : "≥ ") + Splits.seconds(ticksLeft) + " s left";
    }
}
