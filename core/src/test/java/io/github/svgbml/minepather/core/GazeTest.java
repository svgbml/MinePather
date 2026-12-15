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

    /** Sprint jumps one after another over flat ground at height 64: 12 ticks in the air, a tick on the ground. */
    static List<double[]> jumps(int ticks) {
        List<double[]> path = new ArrayList<>();
        double y = 64, vy = 0;
        for (int t = 0; t < ticks; t++) {
            if (y <= 64) {
                y = 64;
                vy = 0.42;
            }
            y += vy;
            vy = (vy - 0.08) * 0.98;
            path.add(new double[]{0, Math.max(64, y), t * 0.32});
        }
        return path;
    }

    @Test
    void sprintJumpingOverFlatGroundLeavesThePitchStill() {
        List<double[]> path = jumps(200);
        Gaze g = new Gaze(0, 0);
        float lo = Float.POSITIVE_INFINITY, hi = Float.NEGATIVE_INFINITY;
        float plo = Float.POSITIVE_INFINITY, phi = Float.NEGATIVE_INFINITY;
        Gaze old = new Gaze(0, 0);
        for (int t = 0; t < 150; t++) {
            double[] at = path.get(t);
            g.follow(at[0], at[2], 1.62, path, t);
            g.step();
            old.aim(at[0], at[1] + 1.62, at[2], Gaze.lookPoint(path, t)); // looking from the eye, as it was
            old.step();
            if (t < 60) continue; // settled
            lo = Math.min(lo, g.pitch);
            hi = Math.max(hi, g.pitch);
            plo = Math.min(plo, old.pitch);
            phi = Math.max(phi, old.pitch);
        }
        assertTrue(hi - lo < 0.5, "pitch moves " + (hi - lo) + " degrees");
        assertTrue(phi - plo > 5, "the eye's own bobbing moved it " + (phi - plo) + " degrees: this test tests nothing");
        assertTrue(lo > 15, "looks down at the floor ahead: " + lo);
    }

    @Test
    void aClimbStillTurnsThePitchUp() {
        List<double[]> path = new ArrayList<>();
        for (int t = 0; t < 120; t++) path.add(new double[]{0, 64 + Math.max(0, t - 10) * 0.12, Math.min(t, 10) * 0.1});
        Gaze g = new Gaze(0, 25);
        for (int t = 0; t < 80; t++) {
            double[] at = path.get(t);
            g.follow(at[0], at[2], 1.62, path, t);
            g.step();
        }
        assertTrue(g.pitch < 0, "looks up the ladder: " + g.pitch);
    }

    /** A swim goes where the view points (Player.travel), and plans swim level: level() looks level at once. */
    @Test
    void levelLooksLevelAtOnce() {
        Gaze g = new Gaze(30, 40);
        g.step(30, 50);
        g.level();
        assertEquals(0, g.pitch);
        assertEquals(30, g.yaw, 1e-6);
        g.step();
        assertEquals(0, g.pitch, "and stays level: no speed left over");
    }
}
