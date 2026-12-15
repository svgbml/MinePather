package io.github.svgbml.minepather.core.view;

import java.util.List;

/**
 * Practice one jump at a time (#practice): the stretch of a path from the run-up of the next jump to its landing,
 * which the coach then shows on its own.
 */
public final class Practice {
    private Practice() {
    }

    /** The longest run-up a practice stretch starts with, in path steps (one a tick). */
    public static final int RUN_UP = 20;

    /** Path points {@code from} (the run-up's start) to {@code landing}, with the jump taking off at {@code takeoff}. */
    public record Segment(int from, int takeoff, int landing) {
    }

    /**
     * The stretch around the first jump at or after path point {@code tick} that is a jump to make (hardness 0 or
     * more, or onto a ladder or vine), from {@code jumps} (the path's {@link Jumps#of}). Its run-up is
     * {@link #RUN_UP} steps, cut at the path's start and at the landing of the jump before, so it starts on the
     * ground. Null when no such jump is ahead.
     */
    public static Segment around(List<double[]> path, List<Jumps.Jump> jumps, int tick) {
        for (int k = 0; k < jumps.size(); k++) {
            Jumps.Jump j = jumps.get(k);
            if (j.takeoff() < tick || j.hardness() < 0 && !j.climb()) continue;
            int from = Math.max(0, j.takeoff() - RUN_UP);
            if (k > 0) from = Math.max(from, jumps.get(k - 1).landing());
            return new Segment(Math.min(from, j.takeoff()), j.takeoff(), Math.min(j.landing(), path.size() - 1));
        }
        return null;
    }
}
