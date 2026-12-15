package io.github.svgbml.minepather.core.find;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.plan.Reach;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** A walk that asks a hint command: reading its's reply, and where to walk next. */
class HintsTest {
    @Test
    void aDistanceIsFound() {
        assertEquals(15, Hints.distance("Het dichtstbijzijnste sleebelletje ligt 15 meter van je vandaan!"), 1e-9);
        assertEquals(7.5, Hints.distance("The nearest egg is 7.5 blocks away"), 1e-9);
        assertEquals(3, Hints.distance("Nearest head: 3m"), 1e-9);
        assertEquals(120, Hints.distance("Er ligt er een op 120 blokken"), 1e-9);
    }

    @Test
    void notNearIsNoDistance() {
        assertTrue(Double.isNaN(Hints.distance("Je bent niet in de buurt van sleebelletjes die je nog niet gevonden hebt.")));
        assertTrue(Double.isNaN(Hints.distance("You found 3 of 20 bells")));
        assertTrue(Double.isNaN(Hints.distance("")));
    }

    @Test
    void coverMarksTheCellsWhollyWithinTheRadius() {
        Hints h = new Hints();
        h.cover(8, 8, 8, 48);
        assertTrue(h.covered(0, 0, 0));
        assertTrue(h.covered(24, 8, 8)); // its middle 16 off, its far corners 30
        assertTrue(h.covered(40, 8, 8)); // its middle 32 off, its far corners under 48
        assertFalse(h.covered(56, 8, 8)); // its middle 48 off: partly out
        assertFalse(h.covered(8, 56, 8)); // height counts: 48 up is out too
        assertTrue(h.covered(8, -24, 8));
    }

    @Test
    void aRadiusSmallerThanACellCoversNothing() {
        Hints h = new Hints();
        h.cover(8, 8, 8, 10);
        assertEquals(0, h.coveredCells());
    }

    static World flat() {
        return new World().fill(-60, -1, -60, 60, -1, 60, "stone");
    }

    static Reach reach(World w) {
        PlayerSim p = new PlayerSim(w, 0.5, 0, 0.5, 0);
        p.onGround = true;
        return Reach.of(w, new int[]{-60, -8, -60, 60, 8, 60}, p, new PlanSettings(), 20, 60 * 20);
    }

    @Test
    void nextIsTheNearestPlaceNotCovered() {
        World w = flat();
        Hints h = new Hints();
        h.cover(0.5, 1, 0.5, 40);
        Goal.Block g = h.next(reach(w));
        assertNotNull(g);
        assertFalse(h.covered(g.x(), g.y() + 1, g.z()));
        double d = Math.hypot(g.x() + 0.5, g.z() + 0.5);
        assertTrue(d < 48, "" + g); // the nearest uncovered cell, not a far one
    }

    @Test
    void aWallKeepsItOnItsSide() {
        // the floor ends at x = 20, with nothing under it: never a goal past the edge
        World w = new World().fill(-60, -1, -60, 20, -1, 60, "stone");
        Hints h = new Hints();
        for (int i = 0; i < 40; i++) {
            Goal.Block g = h.next(reach(w));
            if (g == null) break;
            assertTrue(g.x() <= 20, "" + g);
            h.cover(g.x() + 0.5, g.y() + 1, g.z() + 0.5, 48);
        }
    }

    @Test
    void doneWhenEverythingReachedIsCovered() {
        World w = new World().fill(-8, -1, -8, 8, -1, 8, "stone");
        Hints h = new Hints();
        h.cover(0.5, 1, 0.5, 48);
        assertNull(h.next(reach(w)));
    }

    @Test
    void aSkippedGoalIsNotPickedAgain() {
        World w = flat();
        Hints h = new Hints();
        h.cover(0.5, 1, 0.5, 40);
        Goal.Block g = h.next(reach(w));
        h.skip(g.x(), g.y() + 1, g.z());
        Goal.Block g2 = h.next(reach(w));
        assertNotNull(g2);
        assertNotEquals(Hints.cell(g.x(), g.y() + 1, g.z()), Hints.cell(g2.x(), g2.y() + 1, g2.z()));
    }
}
