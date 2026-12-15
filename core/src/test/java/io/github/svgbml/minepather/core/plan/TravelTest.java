package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/** #travel: legs of at most 96 blocks toward a far goal, each on the surface of a loaded chunk. */
class TravelTest {
    static final Travel.Loaded ALL = (cx, cz) -> true;

    /** Grass at y 0 from x -10 to x, z -20 to 20: feet at 1. */
    static World flat(int toX) {
        return new World().fill(-10, 0, -20, toX, 0, 20, "grass_block");
    }

    @Test
    void legsFollowTheLine() {
        World w = flat(1000);
        double px = 0.5, pz = 0.5;
        int legs = 0;
        while (!Travel.last(px, pz, 1000, 0)) {
            Goal.Block g = Travel.next(w, ALL, px, pz, 1000, 0);
            assertNotNull(g, "leg " + (legs + 1));
            double d = Math.hypot(g.x() + 0.5 - px, g.z() + 0.5 - pz);
            assertTrue(d >= 90 && d <= 96, "leg " + (legs + 1) + " is " + d);
            assertTrue(Math.abs(g.z()) <= 1, "" + g);
            assertEquals(1, g.y());
            px = g.x() + 0.5;
            pz = g.z() + 0.5;
            legs++;
        }
        // the last travel leg ends within 96 of the goal; the goal itself is the 11th leg
        assertEquals(10, legs);
        assertTrue(Math.hypot(1000 - px, 0 - pz) <= 96);
    }

    @Test
    void aLegStopsAtTheLoadedEdge() {
        Goal.Block g = Travel.next(flat(1000), (cx, cz) -> cx <= 3, 0.5, 0.5, 1000, 0);
        assertNotNull(g);
        assertTrue(g.x() <= 63 && g.x() >= 60, "" + g);
    }

    @Test
    void aLegStepsAroundLava() {
        World w = flat(1000).set(96, 0, 0, "lava");
        Goal.Block g = Travel.next(w, ALL, 0.5, 0.5, 1000, 0);
        assertNotNull(g);
        assertFalse(g.x() == 96 && g.z() == 0, "" + g);
        assertTrue(Math.abs(g.z()) <= 8, "" + g);
        assertTrue(g.x() >= 90, "" + g);
    }

    @Test
    void aLegSkipsLeafTops() {
        World w = flat(1000).set(96, 1, 0, "oak_leaves");
        Goal.Block g = Travel.next(w, ALL, 0.5, 0.5, 1000, 0);
        assertNotNull(g);
        assertFalse(g.x() == 96 && g.z() == 0, "" + g);
        assertTrue(Math.abs(g.z()) <= 8, "" + g);
        // water is a surface to swim to
        World sea = flat(1000).set(96, 1, 0, "water");
        assertEquals(new Goal.Block(96, 1, 0), Travel.next(sea, ALL, 0.5, 0.5, 1000, 0));
    }

    @Test
    void nothingLoadedAheadIsNull() {
        assertNull(Travel.next(flat(1000), (cx, cz) -> cx == 0 && cz == 0, 15.5, 0.5, 1000, 0));
    }

    /** Review Focus 5: no leg is longer than 96 blocks, whatever the start and goal. */
    @Test
    void aLegIsAtMost96Blocks() {
        World w = new World().fill(-300, 0, -300, 300, 0, 300, "grass_block");
        Random r = new Random(4);
        int made = 0;
        for (int i = 0; i < 200; i++) {
            double px = r.nextInt(500) - 250 + 0.5, pz = r.nextInt(500) - 250 + 0.5;
            int tx = r.nextInt(4000) - 2000, tz = r.nextInt(4000) - 2000;
            if (Travel.last(px, pz, tx, tz)) continue;
            Goal.Block g = Travel.next(w, ALL, px, pz, tx, tz);
            if (g == null) continue;
            made++;
            assertTrue(Math.hypot(g.x() + 0.5 - px, g.z() + 0.5 - pz) <= Travel.LEG + 1e-9, "from " + px + " " + pz + " to " + g);
        }
        assertTrue(made > 150, "" + made);
    }
}
