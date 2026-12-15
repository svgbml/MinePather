package io.github.svgbml.minepather.core.view;

import io.github.svgbml.minepather.core.io.TrialRecords;
import io.github.svgbml.minepather.core.plan.KnownCourse;

/**
 * How much of a course pack is done in a world: a stage counts as done once a trial has reached its goal, with the
 * stage's best time (kept under the pack's key, see {@link TrialRecords#offerStage}).
 */
public final class Completion {
    private Completion() {
    }

    /**
     * @param best  each stage's best ticks, -1 where not done
     * @param share done / stages, 0 to 1
     */
    public record Done(int stages, int done, int[] best, double share) {
    }

    public static Done of(KnownCourse pack, TrialRecords r, String world) {
        int n = pack.stages().size(), done = 0;
        int[] best = new int[n];
        for (int i = 0; i < n; i++) {
            best[i] = r.stageBest(world, TrialRecords.pack(pack.id()), i + 1);
            if (best[i] >= 0) done++;
        }
        return new Done(n, done, best, n == 0 ? 0 : done / (double) n);
    }
}
