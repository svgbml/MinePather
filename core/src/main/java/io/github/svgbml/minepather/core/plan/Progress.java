package io.github.svgbml.minepather.core.plan;

/**
 * How far a running search has got, for the status lines: the time used of its budget, and the guide's distance to
 * the goal from the start and from the best spot found so far.
 */
public record Progress(long usedMs, long budgetMs, double bestH, double startH) {
    /** The share of the way covered, 0 to 1 (0 when the start's distance is 0 or unknown). */
    public double share() {
        if (!(startH > 0) || Double.isInfinite(startH)) return 0;
        return Math.max(0, Math.min(1, 1 - bestH / startH));
    }
}
