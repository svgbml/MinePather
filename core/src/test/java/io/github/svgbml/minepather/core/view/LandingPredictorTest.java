package io.github.svgbml.minepather.core.view;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LandingPredictorTest {
    /** Facing +x. */
    private static final float EAST = -90;

    /** A player standing at (x, 0, 1.5) facing east. */
    private static PlayerSim standing(World w, double x) {
        PlayerSim p = new PlayerSim(w, x, 0, 1.5, EAST);
        for (int k = 0; k < 20 && !p.onGround; k++) p.tick(Inputs.none(EAST));
        return p;
    }

    /**
     * Sprints from {@code p} and jumps at the edge (x 2.6 to 3.3), then holds {@code held} in the air: the copy
     * {@code inAir} ticks after leaving the ground, and the replay's landing {x, y, z, fall damage taken} (the first
     * tick on the ground, in water or on a climbable after it).
     */
    private static PlayerSim jump(PlayerSim p, Inputs held, int inAir, double[] landing) {
        PlayerSim copy = null;
        int air = 0, before = p.totalFallDamage;
        for (int t = 0; t < 200; t++) {
            p.tick(air == 0 ? Inputs.sprint(EAST).withJump(p.onGround && p.x > 2.6 && p.x < 3.3) : held);
            if (!p.onGround) air++;
            if (air == inAir && copy == null) copy = p.copy();
            if (air > 0 && (p.onGround || p.inWater || p.onClimbable())) {
                landing[0] = p.x;
                landing[1] = p.y;
                landing[2] = p.z;
                landing[3] = p.totalFallDamage - before;
                return copy;
            }
        }
        throw new AssertionError("never landed");
    }

    @Test
    void threeBlockGapLandsAtTheKnownSpot() {
        // a run-up to x = 3, a 3-block gap, a landing from x = 6
        World w = new World().fill(-8, -1, 0, 2, -1, 2, "stone").fill(6, -1, 0, 20, -1, 2, "stone");
        Inputs held = Inputs.sprint(EAST);
        double[] replay = new double[4];
        PlayerSim copy = jump(standing(w, -6.5), held, 4, replay);
        assertNotNull(copy);
        assertEquals(0, replay[1], 1e-9, "the replay lands on the far side");
        assertTrue(replay[0] > 6 - 0.3, "past the gap: " + replay[0]);
        double[] at = LandingPredictor.land(copy, held, 40);
        assertNotNull(at);
        for (int k = 0; k < 4; k++) assertEquals(replay[k], at[k], 1e-9, "component " + k);
        assertEquals(0, at[3], "no fall damage on a flat jump");
    }

    @Test
    void shortJumpLandsBelow() {
        // a 3-deep pit from x = 3 to 9: a walking jump falls short into it, onto its floor (y -3)
        World w = new World().fill(-8, -1, 0, 2, -1, 2, "stone").fill(3, -4, 0, 8, -4, 2, "stone")
                .fill(9, -1, 0, 20, -1, 2, "stone");
        Inputs held = Inputs.walk(EAST);
        double[] replay = new double[4];
        PlayerSim p = standing(w, -6.5);
        PlayerSim copy = null;
        int air = 0;
        for (int t = 0; t < 200 && copy == null; t++) {
            p.tick(air == 0 ? Inputs.walk(EAST).withJump(p.onGround && p.x > 2.6) : held);
            if (!p.onGround) air++;
            if (air == 2) copy = p.copy();
        }
        assertNotNull(copy);
        double[] at = LandingPredictor.land(copy, held, 40);
        assertNotNull(at);
        // the replay, on from the same copy
        PlayerSim r = copy.copy();
        int before = r.totalFallDamage;
        do r.tick(held); while (!r.onGround && !r.inWater && !r.onClimbable());
        assertEquals(-3, r.y, 1e-9, "the replay lands on the pit's floor");
        assertEquals(r.x, at[0], 1e-9);
        assertEquals(-3, at[1], 1e-9, "lower: the pit's floor");
        assertEquals(r.z, at[2], 1e-9);
        assertEquals(r.totalFallDamage - before, at[3], 1e-9);
        assertTrue(at[0] < 9 - 0.3, "short of the far side: " + at[0]);
    }

    @Test
    void nothingUnderGivesNull() {
        // off the end of a run-up, nothing below for 64 blocks
        World w = new World().fill(-8, -1, 0, 2, -1, 2, "stone");
        Inputs held = Inputs.sprint(EAST);
        PlayerSim p = standing(w, -6.5);
        for (int t = 0; t < 200 && p.onGround; t++) p.tick(Inputs.sprint(EAST).withJump(p.x > 2.6));
        assertTrue(!p.onGround);
        assertNull(LandingPredictor.land(p, held, 40));
    }
}
