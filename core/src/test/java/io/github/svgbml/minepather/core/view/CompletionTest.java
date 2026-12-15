package io.github.svgbml.minepather.core.view;

import io.github.svgbml.minepather.core.io.TrialRecords;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.KnownCourse;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class CompletionTest {
    /** A made-up pack of three stages. */
    static final KnownCourse PACK = new KnownCourse("steps", "Steps", List.of(),
            List.of(new KnownCourse.Stage("one", new double[]{0.5, 64, 0.5, 0}, new Goal.Block(0, 64, 10), 0),
                    new KnownCourse.Stage("two", new double[]{0.5, 64, 10.5, 0}, new Goal.Block(0, 66, 20), 0),
                    new KnownCourse.Stage("three", new double[]{0.5, 66, 20.5, 0}, new Goal.Block(0, 68, 30), 0)),
            new int[]{-8, 56, -8, 8, 84, 38}, false);
    static final String KEY = TrialRecords.pack("steps");

    @Test
    void nothingDoneIsZero() {
        Completion.Done d = Completion.of(PACK, new TrialRecords(), "world:a");
        assertEquals(3, d.stages());
        assertEquals(0, d.done());
        assertEquals(0, d.share(), 1e-9);
        assertArrayEquals(new int[]{-1, -1, -1}, d.best());
    }

    @Test
    void aSplitMarksItsStageDone() {
        TrialRecords r = new TrialRecords();
        r.offerStage("world:a", KEY, 1, 200);
        r.offerStage("world:a", KEY, 3, 260);
        Completion.Done d = Completion.of(PACK, r, "world:a");
        assertEquals(2, d.done());
        assertEquals(2 / 3.0, d.share(), 1e-9);
        assertArrayEquals(new int[]{200, -1, 260}, d.best());
    }

    @Test
    void aStageBestNeverGetsWorse() {
        TrialRecords r = new TrialRecords();
        r.offerStage("world:a", KEY, 2, 300);
        r.offerStage("world:a", KEY, 2, 340);
        assertEquals(300, r.stageBest("world:a", KEY, 2));
        r.offerStage("world:a", KEY, 2, 280);
        assertEquals(280, r.stageBest("world:a", KEY, 2));
        assertEquals(-1, r.stageBest("world:a", KEY, 1));
        assertEquals(-1, r.stageBest("world:a", KEY, 9));
    }

    @Test
    void anotherWorldIsNotDone() {
        TrialRecords r = new TrialRecords();
        r.offerStage("world:a", KEY, 1, 200);
        assertEquals(0, Completion.of(PACK, r, "world:b").done());
        assertEquals(1, Completion.of(PACK, r, "world:a").done());
    }
}
