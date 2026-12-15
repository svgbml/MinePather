package io.github.svgbml.minepather.core.view;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlightTest {
    private static final double E = 1e-9;

    @Test
    void forwardFollowsMinecraftsYaw() {
        assertArrayEquals(new double[]{0, 0, 10}, Flight.wanted(1, 0, 0, false, 0, 10), E); // yaw 0 faces +z
        assertArrayEquals(new double[]{-10, 0, 0}, Flight.wanted(1, 0, 0, false, 90, 10), E); // 90 faces -x
        assertArrayEquals(new double[]{0, 0, -10}, Flight.wanted(-1, 0, 0, false, 0, 10), E);
    }

    @Test
    void strafeIsSideways() {
        assertArrayEquals(new double[]{10, 0, 0}, Flight.wanted(0, 1, 0, false, 0, 10), E); // facing +z, left is +x
        assertArrayEquals(new double[]{-10, 0, 0}, Flight.wanted(0, -1, 0, false, 0, 10), E);
        assertArrayEquals(new double[]{0, 0, 10}, Flight.wanted(0, 1, 0, false, 90, 10), E); // facing -x, left is +z
    }

    @Test
    void upAndDownAreStraight() {
        assertArrayEquals(new double[]{0, 10, 0}, Flight.wanted(0, 0, 1, false, 37, 10), E);
        assertArrayEquals(new double[]{0, -10, 0}, Flight.wanted(0, 0, -1, false, 37, 10), E);
    }

    @Test
    void diagonalIsNoFasterAndSprintIsFaster() {
        double[] v = Flight.wanted(1, 1, 1, false, 12, 10);
        assertEquals(10, Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]), E);
        double[] s = Flight.wanted(1, 0, 0, true, 0, 10);
        assertEquals(10 * Flight.SPRINT, s[2], E);
        assertArrayEquals(new double[]{0, 0, 0}, Flight.wanted(0, 0, 0, true, 0, 10), E);
    }

    @Test
    void scrollChangesSpeedWithinLimits() {
        assertEquals(12.5, Flight.speed(10, 1), E);
        assertEquals(8, Flight.speed(10, -1), E);
        assertEquals(Flight.MIN_SPEED, Flight.speed(10, -100), E);
        assertEquals(Flight.MAX_SPEED, Flight.speed(10, 100), E);
    }

    @Test
    void speedBuildsUpAndStops() {
        double[] want = {0, 0, 10};
        double[] v = {0, 0, 0};
        v = Flight.ease(v, want, 1 / 60.0);
        assertTrue(v[2] > 0 && v[2] < 10, "part of the way after a frame: " + v[2]);
        for (int i = 0; i < 120; i++) v = Flight.ease(v, want, 1 / 60.0);
        assertArrayEquals(want, v, 0);
        for (int i = 0; i < 120; i++) v = Flight.ease(v, new double[3], 1 / 60.0);
        assertArrayEquals(new double[3], v, 0); // letting go stops it dead in the end, not creeping on
        // frame-rate independent: two half frames get as far as one whole
        double[] a = Flight.ease(Flight.ease(new double[3], want, 0.05), want, 0.05);
        double[] b = Flight.ease(new double[3], want, 0.1);
        assertArrayEquals(b, a, E);
    }
}
