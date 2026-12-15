package io.github.svgbml.minepather.core.view;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Breadcrumbs: a point every 10 ticks in a ring of 2,000, a line broken at teleports, and the spot #back goes to. */
class TrailTest {
    private static final String OW = "minecraft:overworld", NETHER = "minecraft:the_nether";

    /** n ticks walking along x at {@code speed} blocks a tick from x0; returns the x after. */
    private static double walk(Trail t, String dim, double x0, double speed, int n) {
        double x = x0;
        for (int i = 0; i < n; i++) {
            t.tick(dim, x, 64, 0);
            x += speed;
        }
        return x;
    }

    @Test
    void samplesEveryTenTicks() {
        Trail t = new Trail();
        walk(t, OW, 0, 0.2, 25);
        List<List<double[]>> runs = t.runs(OW);
        assertEquals(1, runs.size());
        assertEquals(3, runs.get(0).size()); // ticks 0, 10 and 20
        assertArrayEquals(new double[]{0, 64, 0}, runs.get(0).get(0), 1e-9);
        assertArrayEquals(new double[]{2, 64, 0}, runs.get(0).get(1), 1e-9);
        assertArrayEquals(new double[]{4, 64, 0}, runs.get(0).get(2), 1e-9);
        assertNull(t.back());
        assertEquals(List.of(), t.runs(NETHER));
    }

    @Test
    void keepsTheLast2000() {
        Trail t = new Trail();
        walk(t, OW, 0, 0.1, Trail.EVERY * (Trail.SIZE + 50));
        List<double[]> run = t.runs(OW).get(0);
        assertEquals(Trail.SIZE, run.size());
        // the first 50 points went: the oldest kept is from tick 500
        assertEquals(50.0, run.get(0)[0], 1e-6);
        t.clear();
        assertEquals(List.of(), t.runs(OW));
    }

    @Test
    void aTeleportBreaksTheLineAndKeepsTheSpotBefore() {
        Trail t = new Trail();
        double x = walk(t, OW, 0, 0.25, 21); // last tick at x = 5
        assertEquals(5.25, x, 1e-9);
        walk(t, OW, 500, 0.25, 11);
        assertEquals(new Trail.Spot(OW, 5, 64, 0), t.back());
        List<List<double[]>> runs = t.runs(OW);
        assertEquals(2, runs.size());
        assertEquals(3, runs.get(0).size());
        assertEquals(500, runs.get(1).get(0)[0], 1e-9); // a new run starts with the spot come to
        assertEquals(2, runs.get(1).size());
    }

    @Test
    void aDeathKeepsWhereYouDied() {
        Trail t = new Trail();
        walk(t, OW, 0, 0.2, 15);
        t.died(OW, 2.8, 64, 0);
        // the respawn: far off, and no teleport; the line starts again there
        walk(t, OW, -300, 0.2, 5);
        assertEquals(new Trail.Spot(OW, 2.8, 64, 0), t.back());
        assertEquals(2, t.runs(OW).size());
        assertEquals(-300, t.runs(OW).get(1).get(0)[0], 1e-9);
    }

    @Test
    void aDimensionChangeIsATeleport() {
        Trail t = new Trail();
        walk(t, OW, 0, 0.25, 11);
        walk(t, NETHER, 0.5, 0.25, 11); // near the same coordinates, but in the nether
        assertEquals(new Trail.Spot(OW, 2.5, 64, 0), t.back());
        assertEquals(1, t.runs(OW).size());
        assertEquals(1, t.runs(NETHER).size());
        assertEquals(0.5, t.runs(NETHER).get(0).get(0)[0], 1e-9);
    }

    @Test
    void elytraSpeedIsNoTeleport() {
        Trail t = new Trail();
        walk(t, OW, 0, 3.5, 100);
        assertNull(t.back());
        assertEquals(1, t.runs(OW).size());
        assertEquals(10, t.runs(OW).get(0).size());
        // 8 a tick is still none; past 8 is
        walk(t, OW, 350, 8, 2);
        assertNull(t.back());
        walk(t, OW, 366.01, 0, 1);
        assertEquals(new Trail.Spot(OW, 358, 64, 0), t.back());
    }
}
