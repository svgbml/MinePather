package io.github.svgbml.minepather.core.lab;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JumpCalcTest {
    private static JumpCalc.Answer ask(int gap, int side, int level, String to, int run, boolean wall, int speed, boolean sprint) {
        return JumpCalc.answer(new JumpCalc.Spec(gap, side, level, "stone", to, run, 0, wall, speed, 0, false, sprint, "1.20.1"), 5000);
    }

    @Test
    void knownJumps() {
        assertEquals("3b", ask(3, 0, 0, "stone", 3, false, 0, true).result().kind());
        assertTrue(ask(4, 0, 0, "stone", 3, false, 0, true).result().made());
        assertTrue(ask(3, 0, 1, "stone", 3, false, 0, true).result().made());
        assertEquals("neo", ask(2, 0, 0, "stone", 3, true, 0, true).result().kind());
        assertTrue(ask(3, 0, 0, "ladder", 3, false, 0, true).result().made());
    }

    @Test
    void jumpsNobodyMakes() {
        assertFalse(ask(5, 0, 0, "stone", 12, false, 0, true).result().made());
        assertFalse(ask(4, 0, 1, "stone", 12, false, 0, true).result().made());
        assertFalse(ask(1, 0, 2, "stone", 5, false, 0, true).result().made());
        assertFalse(ask(3, 0, 0, "stone", 5, false, 0, false).result().made(), "no sprinting on 6 food");
    }

    @Test
    void speedReachesFurther() {
        assertTrue(ask(5, 0, 0, "stone", 12, false, 3, true).result().made());
    }

    @Test
    void riseCountsTheBlocksHeights() {
        assertEquals(0.5, ask(2, 0, 0, "oak_fence", 3, false, 0, true).rise(), 1e-9);
        assertEquals(-0.5, ask(3, 0, 0, "stone_slab[type=bottom]", 3, false, 0, true).rise(), 1e-9);
    }

    @Test
    void theStraightTryFindsAndRefuses() {
        JumpCalc.Spec three = new JumpCalc.Spec(3, 0, 0, "stone", "stone", 3, 0, false, 0, 0, false, true, "1.20.1");
        JumpCheck.Result r = JumpCalc.straight(JumpCalc.setup(three), three);
        assertTrue(r.made());
        assertEquals(r.ticks() + 1, r.path().size());
        double[] end = r.path().get(r.path().size() - 1);
        assertEquals(64, end[1], 1e-9);
        assertTrue(end[2] > 3 - 0.3 && end[2] < 4.3, "ends at z " + end[2]);
        JumpCalc.Spec five = new JumpCalc.Spec(5, 0, 0, "stone", "stone", 12, 0, false, 0, 0, false, true, "1.20.1");
        assertEquals(null, JumpCalc.straight(JumpCalc.setup(five), five));
    }

    @Test
    void refusesNonsense() {
        assertThrows(IllegalArgumentException.class, () -> ask(0, 0, 0, "stone", 3, false, 0, true));
        assertThrows(IllegalArgumentException.class, () -> ask(3, 1, 0, "stone", 3, true, 0, true));
        assertThrows(IllegalArgumentException.class, () -> ask(99, 0, 0, "stone", 3, false, 0, true));
    }
}
