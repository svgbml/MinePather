package io.github.svgbml.minepather.core.view;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CompassTest {
    @Test
    void aheadIsZero() {
        assertEquals(0, Compass.offset(0, 0, 5), 1e-4);      // yaw 0 faces +z
        assertEquals(0, Compass.offset(90, -5, 0), 1e-4);    // yaw 90 faces -x
        assertEquals(0, Compass.offset(-90 + 720, 5, 0), 1e-4); // yaw past a full turn
    }

    @Test
    void rightIsPositive() {
        // facing +z (south), -x (west) is on the right, as the coach's "Turn right" (yaw grows to the right)
        assertEquals(90, Compass.offset(0, -5, 0), 1e-4);
        assertEquals(-90, Compass.offset(0, 5, 0), 1e-4);
        assertEquals(45, Compass.offset(0, -3, 3), 1e-4);
    }

    @Test
    void behindIsAHalfTurn() {
        assertEquals(180, Compass.offset(0, 0, -5), 1e-4);
        assertEquals(180, Compass.offset(90, 5, 0), 1e-4);
    }

    @Test
    void wrapsPastSouth() {
        // yaw 170, a target at bearing -170: 20 to the right, not 340 to the left
        double r = Math.toRadians(-170);
        assertEquals(20, Compass.offset(170, -Math.sin(r), Math.cos(r)), 1e-3);
        assertEquals(-20, Compass.offset(-170, -Math.sin(Math.toRadians(170)), Math.cos(Math.toRadians(170))), 1e-3);
    }
}
