package io.github.svgbml.minepather.core;

import io.github.svgbml.minepather.core.view.Gaze;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GazeTest {
    @Test
    void turnsEaseInAndOutWithoutOvershoot() {
        Gaze g = new Gaze(0, 20);
        float last = 0, lastSpeed = 0;
        float maxSpeed = 0;
        for (int t = 0; t < 60; t++) {
            g.step(90, 20);
            float speed = g.yaw - last;
            assertTrue(speed >= -1e-4, "never turns back");
            // the tick that closes the last fraction of a degree may slow a little more
            assertTrue(Math.abs(speed - lastSpeed) <= Gaze.YAW_ACCEL * 1.1f, "speed changes gently at tick " + t);
            assertTrue(g.yaw <= 90 + 1e-3, "no overshoot");
            maxSpeed = Math.max(maxSpeed, speed);
            last = g.yaw;
            lastSpeed = speed;
        }
        assertEquals(90, g.yaw, 0.01);
        assertTrue(maxSpeed <= Gaze.MAX_YAW_SPEED + 1e-3);
    }

    @Test
    void takesTheShortWayRoundAndNeverJumpsBy360() {
        Gaze g = new Gaze(170, 0);
        for (int t = 0; t < 40; t++) {
            float before = g.yaw;
            g.step(-170, 0); // 20 degrees further round, not 340 back
            assertTrue(Math.abs(g.yaw - before) <= Gaze.MAX_YAW_SPEED + 1e-3);
        }
        assertEquals(190, g.yaw, 0.01); // unwrapped: the game blends frames between raw yaw values
    }

    @Test
    void looksAheadAlongThePathAndClampsToItsEnd() {
        List<double[]> path = new ArrayList<>();
        for (int i = 0; i < 30; i++) path.add(new double[]{0, 64, i * 0.3});
        // 0.3 blocks a tick: the first point 3.5 blocks on is 12 ticks on
        assertArrayEquals(path.get(5 + 12), Gaze.lookPoint(path, 5));
        assertArrayEquals(path.get(29), Gaze.lookPoint(path, 25));
    }

    @Test
    void goingSlowlyItStillLooksAFewBlocksAhead() {
        List<double[]> path = new ArrayList<>();
        for (int i = 0; i < 100; i++) path.add(new double[]{0, 64, i * 0.1});
        // 12 ticks would be 1.2 blocks, by the feet: it looks 3.5 blocks on instead
        assertArrayEquals(path.get(35), Gaze.lookPoint(path, 0));
        // and never more than MAX_LOOK_AHEAD ticks on
        for (int i = 0; i < 100; i++) path.set(i, new double[]{0, 64, i * 0.01});
        assertArrayEquals(path.get(Gaze.MAX_LOOK_AHEAD), Gaze.lookPoint(path, 0));
    }

    @Test
    void pitchLooksDownAtTheGroundAheadAndUpAClimb() {
        assertTrue(Gaze.pitchTo(64 + 1.62, 64, 3.6) > 15); // running on flat ground: well down at the floor ahead
        assertTrue(Gaze.pitchTo(64 + 1.62, 70, 1) < 0);    // a ladder going up: look up
        assertEquals(Gaze.MAX_DOWN, Gaze.pitchTo(100, 60, 1), 1e-4);
    }
}
