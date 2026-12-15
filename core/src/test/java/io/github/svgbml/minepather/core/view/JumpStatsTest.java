package io.github.svgbml.minepather.core.view;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JumpStatsTest {
    /** Facing +x. */
    private static final float EAST = -90;

    /** The feet after each tick and whether they were on the ground, and what JumpStats gave on each tick. */
    private record Fed(List<double[]> path, List<Boolean> ground, List<JumpStats.Stats> stats) {
        /** The tick the stats came on; -1 for none. */
        int landed() {
            for (int i = 0; i < stats.size(); i++) if (stats.get(i) != null) return i;
            return -1;
        }
    }

    /** Plays {@code script} for 60 ticks from (-6.5, 0, z) facing {@code yaw}, feeding JumpStats every tick. */
    private static Fed feed(World w, double z, float yaw, Function<PlayerSim, Inputs> script) {
        PlayerSim p = new PlayerSim(w, -6.5, 0, z, yaw);
        for (int k = 0; k < 20 && !p.onGround; k++) p.tick(Inputs.none(yaw));
        JumpStats js = new JumpStats();
        List<double[]> path = new ArrayList<>();
        List<Boolean> ground = new ArrayList<>();
        List<JumpStats.Stats> stats = new ArrayList<>();
        for (int t = 0; ; t++) {
            path.add(new double[]{p.x, p.y, p.z});
            ground.add(p.onGround);
            stats.add(js.tick(w, p.x, p.y, p.z, p.onGround, yaw));
            if (t == 60) break;
            p.tick(script.apply(p));
        }
        return new Fed(path, ground, stats);
    }

    /** How much of [lo, hi] lies within [a, b]. */
    private static double overlap(double lo, double hi, double a, double b) {
        return Math.max(0, Math.min(hi, b) - Math.max(lo, a));
    }

    @Test
    void threeBlockJump() {
        // a run-up to x = 3, a 3-block gap, a landing from x = 6, all one block wide (z 1)
        World w = new World().fill(-8, -1, 1, 2, -1, 1, "stone").fill(6, -1, 1, 20, -1, 1, "stone");
        Fed f = feed(w, 1.5, EAST, p -> Inputs.sprint(EAST).withJump(p.onGround && p.x > 2.6 && p.x < 3.3));
        int land = f.landed();
        assertTrue(land > 0, "the jump gave stats");
        JumpStats.Stats s = f.stats().get(land);
        int up = f.ground().indexOf(false) - 1;
        assertTrue(f.ground().get(land) && !f.ground().get(land - 1), "on the first tick down again");
        assertEquals(land, Jumps.landing(f.path(), up), "the landing Jumps counts");
        double[] a = f.path().get(up), before = f.path().get(up - 1), b = f.path().get(land);
        assertEquals(land - up, s.airTicks());
        assertEquals(Math.hypot(a[0] - before[0], a[2] - before[2]), s.speed(), 1e-9, "blocks a tick into the take-off point");
        assertEquals(EAST, s.angle(), 1e-6);
        assertEquals(3.0 - (a[0] - 0.3), s.takeoffOffset(), 1e-9, "from the run-up's far edge to the box's back");
        assertEquals(b[0] + 0.3 - 6.0, s.landingOffset(), 1e-9, "from the landing's near edge to the box's front");
        assertTrue(s.takeoffOffset() >= 0 && s.takeoffOffset() <= 0.6, s.toString());
        assertTrue(s.landingOffset() > 0, s.toString());
        assertEquals(Math.min(overlap(b[0] - 0.3, b[0] + 0.3, 6, 21), overlap(b[2] - 0.3, b[2] + 0.3, 1, 2)), s.margin(), 1e-9);
        for (int i = land + 1; i < f.stats().size(); i++) assertNull(f.stats().get(i), "one jump, one set of stats");
    }

    @Test
    void walkingGivesNothing() {
        // sprinting on a floor with a slab to step up on: never a jump
        World w = new World().fill(-8, -1, 0, 20, -1, 2, "stone").set(4, 0, 1, "stone_slab");
        Fed f = feed(w, 1.5, EAST, p -> Inputs.sprint(EAST));
        assertEquals(-1, f.landed());
        assertTrue(f.path().get(f.path().size() - 1)[0] > 6, "it got past the slab");
    }

    @Test
    void diagonalUsesTheLongerAxis() {
        // wide floors, a 3-block gap along x, run at yaw -70 (+x 0.94, +z 0.34)
        float yaw = -70;
        World w = new World().fill(-8, -1, -4, 2, -1, 8, "stone").fill(6, -1, -4, 20, -1, 8, "stone");
        Fed f = feed(w, 0.5, yaw, p -> Inputs.sprint(yaw).withJump(p.onGround && p.x > 2.6 && p.x < 3.3));
        int land = f.landed();
        assertTrue(land > 0, "the jump gave stats");
        JumpStats.Stats s = f.stats().get(land);
        int up = f.ground().indexOf(false) - 1;
        double[] a = f.path().get(up), b = f.path().get(land);
        assertTrue(b[2] - a[2] > 0.5, "it went some way along z too: " + (b[2] - a[2]));
        assertEquals(3.0 - (a[0] - 0.3), s.takeoffOffset(), 1e-9, "x, the longer axis");
        assertEquals(b[0] + 0.3 - 6.0, s.landingOffset(), 1e-9);
        assertEquals(yaw, s.angle(), 1e-6);
        // both axes count for the margin: x against the landing's near edge, z within the wide floor
        assertEquals(Math.min(overlap(b[0] - 0.3, b[0] + 0.3, 6, 21), overlap(b[2] - 0.3, b[2] + 0.3, -4, 9)), s.margin(), 1e-9);
    }
}
