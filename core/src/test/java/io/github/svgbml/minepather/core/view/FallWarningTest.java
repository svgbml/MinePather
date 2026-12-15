package io.github.svgbml.minepather.core.view;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class FallWarningTest {
    /** A floor at y −1 for x ≤ 0 and, {@code depth} blocks lower, {@code below} for x ≥ 1. */
    private static World ledge(int depth, String below) {
        World w = new World().fill(-5, -1, -5, 0, -1, 5, "stone");
        w.fill(1, -1 - depth, -5, 6, -1 - depth, 5, below);
        return w;
    }

    private static PlayerSim standing(World w) {
        return new PlayerSim(w, 0.5, 0, 0.5, -90);
    }

    /** The damage of stepping off at 1.31 (just past the floor's edge at x 1) from the player standing at the edge. */
    private static int stepOff(World w, PlayerSim rules) {
        return FallWarning.damageBelow(w, 1.31, 0, 0.5, rules);
    }

    @Test
    void threeBlocks() {
        World w = ledge(3, "stone");
        assertEquals(0, stepOff(w, standing(w)));
    }

    @Test
    void twentyThreeBlocks() {
        // 19, not 20: before 1.21.5 the landing tick's fall isn't counted (as PhysicsTest.fallDamageAndHazards: 10
        // blocks do 7), so 23 blocks leave half a heart and 24 are the first deadly drop at full health
        World w = ledge(23, "stone");
        assertEquals(19, stepOff(w, standing(w)));
        World deadly = ledge(24, "stone");
        assertEquals(21, stepOff(deadly, standing(deadly)));
    }

    @Test
    void water() {
        World w = ledge(24, "stone").fill(1, -24, -5, 6, -24, 5, "water");
        assertEquals(0, stepOff(w, standing(w)));
    }

    @Test
    void slime() {
        World w = ledge(23, "slime_block");
        assertEquals(0, stepOff(w, standing(w))); // not sneaking: slime takes it all
    }

    @Test
    void featherFallingAsThePlanner() {
        // as PlannerTest.bootsAllowABiggerDrop: 6 blocks with Feather Falling IV cost 2
        World w = ledge(6, "stone");
        PlayerSim boots = standing(w);
        boots.featherFalling = 4;
        assertEquals(2, stepOff(w, boots));
        assertEquals(3, stepOff(w, standing(w)));
    }

    @Test
    void ledgeWithinHalfABlock() {
        World w = ledge(5, "stone");
        double[] at = FallWarning.ledge(w, standing(w), 0.5);
        assertNotNull(at);
        assertArrayEquals(new double[]{1.31, 0, 0.5}, at, 1e-6);
        // a block further back from the edge it is out of reach
        World far = ledge(5, "stone").fill(1, -1, -5, 1, -1, 5, "stone");
        assertNull(FallWarning.ledge(far, standing(far), 0.5));
    }

    @Test
    void noLedgeInTheMiddleOfAFloor() {
        World w = new World().fill(-10, -1, -10, 10, -1, 10, "stone");
        assertNull(FallWarning.ledge(w, standing(w), 0.5));
        // a one-block step down isn't a ledge
        World step = ledge(1, "stone");
        assertNull(FallWarning.ledge(step, standing(step), 0.5));
    }
}
