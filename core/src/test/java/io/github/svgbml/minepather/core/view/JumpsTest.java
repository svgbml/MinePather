package io.github.svgbml.minepather.core.view;

import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Hardness;
import io.github.svgbml.minepather.core.world.Ctx;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JumpsTest {
    /** Facing +x. */
    private static final float EAST = -90;

    /** A replayed run: the feet after each tick (from the start) and whether they were on the ground. */
    private record Run(List<double[]> path, List<Boolean> ground) {}

    /** Plays {@code script} (the keys for the player as it is now) for {@code ticks} ticks from x = -6.5, z = 1.5. */
    private static Run run(World w, int ticks, Function<PlayerSim, Inputs> script) {
        PlayerSim p = new PlayerSim(w, -6.5, 0, 1.5, EAST);
        for (int k = 0; k < 20 && !p.onGround; k++) p.tick(Inputs.none(EAST));
        List<double[]> path = new ArrayList<>();
        List<Boolean> ground = new ArrayList<>();
        path.add(new double[]{p.x, p.y, p.z});
        ground.add(p.onGround);
        for (int t = 0; t < ticks; t++) {
            p.tick(script.apply(p));
            path.add(new double[]{p.x, p.y, p.z});
            ground.add(p.onGround);
        }
        return new Run(path, ground);
    }

    /** A run-up to x = 3 at y = 0, a 3-block gap over the void, and a long platform from x = 6. */
    private static World gap() {
        return new World().fill(-8, -1, 0, 2, -1, 2, "stone").fill(6, -1, 0, 20, -1, 2, "stone");
    }

    /** Sprints, jumps at the edge of the run-up, and keeps sprinting. */
    private static Run sprintJump(World w) {
        return run(w, 50, p -> Inputs.sprint(EAST).withJump(p.onGround && p.x > 2.6 && p.x < 3.3));
    }

    @Test
    void flatRunHasNoJumps() {
        World w = new World().fill(-8, -1, 0, 20, -1, 2, "stone");
        assertEquals(List.of(), Jumps.of(run(w, 40, p -> Inputs.sprint(EAST)).path(), Jumps.ground(w)));
    }

    @Test
    void threeBlockGapIsOneJump() {
        World w = gap();
        Run r = sprintJump(w);
        List<Jumps.Jump> jumps = Jumps.of(r.path(), Jumps.ground(w));
        assertEquals(1, jumps.size(), jumps.toString());
        Jumps.Jump j = jumps.get(0);
        int left = r.ground().indexOf(false);
        assertEquals(left - 1, j.takeoff(), "the last tick on the ground");
        assertEquals(r.ground().subList(left, r.ground().size()).indexOf(true) + left, j.landing(), "the first tick down again");
        assertEquals(j.landing() - j.takeoff(), j.air());
        assertFalse(j.climb());
        assertTrue(j.hardness() >= 0, "a jump over a gap: " + j);
        assertEquals(j.landing(), Jumps.landing(r.path(), j.takeoff()));
    }

    @Test
    void hardnessIsTheGapAgainstAirTime() {
        World w = gap();
        Run r = sprintJump(w);
        Jumps.Jump j = Jumps.of(r.path(), Jumps.ground(w)).get(0);
        double[] a = r.path().get(j.takeoff()), b = r.path().get(j.landing());
        double lo = Math.min(a[1], b[1]), hi = Math.max(a[1], b[1]);
        double span = Hardness.span(a[0], a[2], b[0], b[2], (x, z) ->
                w.noCollision(new Box(x - 0.3, lo - 1.05, z - 0.3, x + 0.3, hi - 1e-4, z + 0.3), new Ctx(hi, false, 0)));
        assertTrue(span > 2, "the gap is crossed: " + span + " " + java.util.Arrays.toString(a) + " " + java.util.Arrays.toString(b));
        assertEquals(Hardness.gap(span, j.air()), j.hardness(), 1e-12);
    }

    @Test
    void slabStepIsNoJump() {
        World w = new World().fill(-8, -1, 0, 20, -1, 2, "stone").fill(2, 0, 0, 3, 0, 2, "oak_slab[type=bottom]")
                .fill(4, 0, 0, 20, 0, 2, "stone");
        Run r = run(w, 80, p -> Inputs.walk(EAST));
        assertTrue(r.path().get(r.path().size() - 1)[1] > 0.99, "walked up the slab onto the block");
        assertEquals(List.of(), Jumps.of(r.path(), Jumps.ground(w)));
    }

    @Test
    void stepOffALedgeIsWalking() {
        World w = new World().fill(-8, -2, 0, 20, -2, 2, "stone").fill(-8, -1, 0, 2, -1, 2, "stone");
        Run r = run(w, 80, p -> Inputs.walk(EAST));
        assertTrue(r.path().get(r.path().size() - 1)[1] < -0.99, "stepped down");
        List<Jumps.Jump> jumps = Jumps.of(r.path(), Jumps.ground(w));
        assertEquals(1, jumps.size(), jumps.toString());
        assertEquals(-1, jumps.get(0).hardness());
        assertFalse(jumps.get(0).climb());
    }

    @Test
    void ladderIsAClimb() {
        World w = new World().fill(-8, -1, 0, 8, -1, 2, "stone").fill(4, 0, 0, 4, 9, 2, "stone")
                .fill(3, 0, 0, 3, 9, 2, "ladder[facing=west]");
        Run r = run(w, 100, p -> Inputs.walk(EAST));
        assertTrue(r.path().get(r.path().size() - 1)[1] > 1, "climbed");
        List<Jumps.Jump> jumps = Jumps.of(r.path(), Jumps.ground(w));
        assertEquals(1, jumps.size(), jumps.toString());
        assertTrue(jumps.get(0).climb());
        assertEquals(-1, jumps.get(0).hardness());
    }

    @Test
    void swimIsNoHardJump() {
        World w = new World().fill(-8, -3, 0, 20, -3, 2, "stone").fill(-8, -2, 0, 2, -1, 2, "stone")
                .fill(3, -2, 0, 20, -1, 2, "water");
        Run r = run(w, 100, p -> Inputs.walk(EAST));
        assertTrue(r.path().get(r.path().size() - 1)[1] < -0.5, "in the water");
        List<Jumps.Jump> jumps = Jumps.of(r.path(), Jumps.ground(w));
        assertFalse(jumps.isEmpty());
        for (Jumps.Jump j : jumps) {
            assertEquals(-1, j.hardness(), j.toString());
            assertFalse(j.climb());
        }
    }
}
