package io.github.svgbml.minepather.core.view;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WalkCycleTest {
    /** A straight path along x, {@code step} blocks a tick, {@code n} points. */
    private static List<double[]> straight(int n, double step) {
        List<double[]> p = new ArrayList<>();
        for (int i = 0; i < n; i++) p.add(new double[]{i * step, 64, 0});
        return p;
    }

    @Test
    void runningSwingsFully() {
        List<double[]> p = straight(10, 0.28);
        assertEquals(1, WalkCycle.swing(p, 3), 1e-9);
    }

    @Test
    void walkingSwingsFullyToo() {
        // the game's walk cycle swings fully from a quarter block a tick: walking (0.216) is a little under
        assertEquals(0.864, WalkCycle.swing(straight(10, 0.216), 3), 1e-9);
    }

    @Test
    void standingStillDoesNotSwing() {
        List<double[]> p = straight(5, 0);
        assertEquals(0, WalkCycle.swing(p, 2), 1e-9);
        assertEquals(0, WalkCycle.limb(WalkCycle.cycle(p), 3, 0.5), 1e-9);
    }

    @Test
    void theEndOfTheRouteStandsStill() {
        List<double[]> p = straight(5, 0.28);
        assertEquals(0, WalkCycle.swing(p, 5), 1e-9);
        assertEquals(0, WalkCycle.swing(p, 0), 1e-9);
    }

    @Test
    void falling() {
        // straight down: no swing, however fast
        List<double[]> p = List.of(new double[]{0, 64, 0}, new double[]{0, 63, 0});
        assertEquals(0, WalkCycle.swing(p, 1), 1e-9);
    }

    @Test
    void theCycleGoesATickAStepWhenRunning() {
        double[] c = WalkCycle.cycle(straight(10, 0.28));
        assertEquals(0, c[0], 1e-9);
        assertEquals(4, c[4], 1e-9);
        assertEquals(4.5 * WalkCycle.PHASE, WalkCycle.limb(c, 4, 0.5), 1e-9);
        // walking: 0.864 a tick
        assertEquals(4 * 0.864, WalkCycle.cycle(straight(10, 0.216))[4], 1e-9);
    }

    @Test
    void pastTheEndTheCycleStops() {
        double[] c = WalkCycle.cycle(straight(3, 0.28));
        assertEquals(2 * WalkCycle.PHASE, WalkCycle.limb(c, 2, 0.7), 1e-9);
    }
}
