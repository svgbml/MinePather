package io.github.svgbml.minepather.core.plan;

import java.util.Locale;

/**
 * Where a plan's time went, in milliseconds of the wall clock: the copy of the world and the rough map (made by the
 * game client, 0 in the lab), the stand cells and the guide map (0 when a cached map was reused), and the search.
 */
public record PlanTimes(long snapshotMs, long roughMs, long standMs, long guideMs, long searchMs, int nodes) {
    public static final PlanTimes ZERO = new PlanTimes(0, 0, 0, 0, 0, 0);

    /** The same, with the two stages the client runs before the planner. */
    public PlanTimes withClient(long snapshotMs, long roughMs) {
        return new PlanTimes(snapshotMs, roughMs, standMs, guideMs, searchMs, nodes);
    }

    /** The same, with another node count. */
    public PlanTimes withNodes(int nodes) {
        return new PlanTimes(snapshotMs, roughMs, standMs, guideMs, searchMs, nodes);
    }

    /** As the timing line shows it: {@code snap 12 · rough 90 · stand 30 · guide 120 · search 640 ms · 8,412 nodes}. */
    public String text() {
        return String.format(Locale.ROOT, "snap %d · rough %d · stand %d · guide %d · search %d ms · %,d nodes",
                snapshotMs, roughMs, standMs, guideMs, searchMs, nodes);
    }
}
