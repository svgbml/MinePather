package io.github.svgbml.minepather.core.plan;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DeadEndsTest {
    static final DeadEnds.Step STEP = new DeadEnds.Step(74, 105, 341, 74, 105, 346);

    static Plan noProgress() {
        return Plan.failed("no progress within the time limit", 1600, 2000, STEP);
    }

    static Plan nothingConnects() {
        return Plan.failed("no route: nothing connects to the goal", 0, 30);
    }

    /** Grows the area to the largest margin, each time asking for another plan. */
    static void growToMax(DeadEnds d) {
        while (d.margin() < DeadEnds.MAX_MARGIN) assertTrue(d.retry(nothingConnects()));
    }

    @Test
    void withoutBansNothingConnectingEndsTheGoto() {
        DeadEnds d = new DeadEnds();
        growToMax(d);
        assertFalse(d.retry(nothingConnects()));
    }

    @Test
    void bansThatCutTheOnlyWayAreLiftedAndTheStepIsTriedAgain() {
        DeadEnds d = new DeadEnds();
        assertTrue(d.retry(noProgress()));            // slow first search: again, no ban
        assertTrue(d.retry(noProgress()));            // stuck again: ban the step
        assertEquals(1, d.banned().size());
        growToMax(d);                                 // no other way, however far it looks
        assertTrue(d.retry(nothingConnects()));       // so the ban was wrong: lift it
        assertTrue(d.banned().isEmpty());
        for (int i = 0; i < DeadEnds.ONLY_WAY_TRIES; i++) {
            assertTrue(d.retry(noProgress()));        // the only way: keep trying it, never ban it again
            assertTrue(d.banned().isEmpty());
        }
        assertFalse(d.retry(noProgress()));
    }

    @Test
    void aPlanHeldBackFromAPitBansItsWayOutAndIsPlayed() {
        DeadEnds d = new DeadEnds();
        Plan held = new Plan(java.util.List.of(io.github.svgbml.minepather.core.physics.Inputs.none(0)), java.util.List.of(new double[3]),
                false, "partial (held back from a pit)", 100, 1000, STEP);
        assertFalse(d.retry(held));
        assertTrue(d.banned().contains(STEP));
        // once the bans were lifted (the pit is the only way), a hold-back bans nothing
        DeadEnds lifted = new DeadEnds();
        growToMax(lifted);
        assertTrue(lifted.retry(noProgress()));
        assertTrue(lifted.retry(noProgress()));
        assertTrue(lifted.retry(nothingConnects()));
        assertFalse(lifted.retry(held));
        assertTrue(lifted.banned().isEmpty());
    }
}
