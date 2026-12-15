package io.github.svgbml.minepather.core.plan;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DeadEndsTest {
    static final DeadEnds.Step STEP = new DeadEnds.Step(74, 105, 341, 74, 105, 346);

    static Plan noProgress() {
        return Plan.failed(Plan.Status.NO_PROGRESS, null, 1600, 2000, STEP);
    }

    static Plan nothingConnects() {
        return Plan.failed(Plan.Status.NO_ROUTE, 0, 30);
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
                false, Plan.Status.PARTIAL_HELD_BACK, "x", 100, 1000, STEP);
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

    @Test
    void aLeverThatOpensNothingIsBanned() {
        // an iron door with two levers near it: the nearer first, then the other once it is banned, then none
        io.github.svgbml.minepather.core.world.World w = new io.github.svgbml.minepather.core.world.World()
                .fill(-10, -1, -10, 10, -1, 10, "stone")
                .set(0, 0, 0, "iron_door[facing=north,half=lower,hinge=left,open=false]")
                .set(0, 1, 0, "iron_door[facing=north,half=upper,hinge=left,open=false]")
                .set(2, 1, -1, "lever[face=wall,facing=north,powered=false]")
                .set(-5, 1, -1, "lever[face=wall,facing=north,powered=false]");
        int[] b = {-10, -1, -10, 10, 3, 10};
        DeadEnds d = new DeadEnds();
        java.util.List<DeadEnds.Lever> links = Levers.links(w, b, d.leversBanned(), 0.5, 0, -5.5);
        assertEquals(java.util.List.of(new DeadEnds.Lever(2, 1, -1, 0, 0, 0)), links);
        d.banLever(links.get(0));
        assertEquals(java.util.List.of(new DeadEnds.Lever(-5, 1, -1, 0, 0, 0)), Levers.links(w, b, d.leversBanned(), 0.5, 0, -5.5));
        d.banLever(new DeadEnds.Lever(-5, 1, -1, 0, 0, 0));
        assertTrue(Levers.links(w, b, d.leversBanned(), 0.5, 0, -5.5).isEmpty());
        // a plan to a lever is played, even one with nothing to play (already in reach)
        Plan lever = Plan.failed(Plan.Status.LEVER, 0, 10).withLever(links.get(0));
        assertFalse(d.retry(lever));
    }
}
