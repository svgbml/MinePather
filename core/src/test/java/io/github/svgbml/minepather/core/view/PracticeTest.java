package io.github.svgbml.minepather.core.view;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PracticeTest {
    /** Facing +x. */
    private static final float EAST = -90;

    /** A run-up to x = 3, a 2-block gap, a platform from x = 5 to 8, another 2-block gap, and a floor from x = 10. */
    private static World twoGaps() {
        return new World().fill(-8, -1, 0, 2, -1, 2, "stone").fill(5, -1, 0, 7, -1, 2, "stone")
                .fill(10, -1, 0, 30, -1, 2, "stone");
    }

    /** Sprints from x = -6.5 and jumps at both edges: the feet after each tick. */
    private static List<double[]> run(World w) {
        PlayerSim p = new PlayerSim(w, -6.5, 0, 1.5, EAST);
        for (int k = 0; k < 20 && !p.onGround; k++) p.tick(Inputs.none(EAST));
        List<double[]> path = new ArrayList<>();
        path.add(new double[]{p.x, p.y, p.z});
        for (int t = 0; t < 80; t++) {
            boolean edge = p.x > 2.6 && p.x < 3.3 || p.x > 7.6 && p.x < 8.3;
            p.tick(Inputs.sprint(EAST).withJump(p.onGround && edge));
            path.add(new double[]{p.x, p.y, p.z});
        }
        return path;
    }

    private static List<Jumps.Jump> jumps(World w, List<double[]> path) {
        List<Jumps.Jump> j = Jumps.of(path, Jumps.ground(w));
        assertEquals(2, j.size(), j.toString());
        assertTrue(j.get(0).hardness() >= 0 && j.get(1).hardness() >= 0, j.toString());
        return j;
    }

    @Test
    void segmentStartsOnTheRunUp() {
        World w = twoGaps();
        List<double[]> path = run(w);
        Jumps.Jump first = jumps(w, path).get(0);
        assertTrue(first.takeoff() > 20, "a long run-up: " + first);
        Practice.Segment s = Practice.around(path, jumps(w, path), 0);
        assertEquals(new Practice.Segment(first.takeoff() - 20, first.takeoff(), first.landing()), s);
        assertEquals(0, path.get(s.from())[1], 1e-9, "on the ground");
        // from a step on the run-up, the same jump
        assertEquals(s, Practice.around(path, jumps(w, path), first.takeoff()));
    }

    @Test
    void segmentStopsAtThePreviousLanding() {
        World w = twoGaps();
        List<double[]> path = run(w);
        List<Jumps.Jump> j = jumps(w, path);
        assertTrue(j.get(1).takeoff() - j.get(0).landing() < 20, "a short platform between: " + j);
        Practice.Segment s = Practice.around(path, j, j.get(0).takeoff() + 1);
        assertNotNull(s);
        assertEquals(j.get(0).landing(), s.from());
        assertEquals(j.get(1).takeoff(), s.takeoff());
    }

    @Test
    void segmentEndsAtTheLanding() {
        World w = twoGaps();
        List<double[]> path = run(w);
        List<Jumps.Jump> j = jumps(w, path);
        Practice.Segment s = Practice.around(path, j, j.get(0).landing());
        assertEquals(j.get(1).landing(), s.landing());
        assertEquals(s.landing(), Jumps.landing(path, s.takeoff()));
        assertEquals(0, path.get(s.landing())[1], 1e-9, "down on the floor");
    }

    @Test
    void noJumpAheadGivesNull() {
        World w = twoGaps();
        List<double[]> path = run(w);
        List<Jumps.Jump> j = jumps(w, path);
        assertNull(Practice.around(path, j, j.get(1).takeoff() + 1));
        assertNull(Practice.around(path, List.of(), 0));
    }
}
