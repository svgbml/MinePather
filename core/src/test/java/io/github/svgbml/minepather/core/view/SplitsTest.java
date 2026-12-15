package io.github.svgbml.minepather.core.view;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SplitsTest {
    @Test
    void ahead() {
        Splits s = new Splits(3);
        s.plan(1, 120);
        s.plan(2, 140);
        Splits.Split sp = s.reached(2, 248);
        assertEquals(new Splits.Split(2, 260, 248), sp);
        assertEquals(-12, sp.delta());
        assertEquals("checkpoint 2 · 12.4 s (−0.6)", Splits.text(sp, 3));
    }

    @Test
    void behind() {
        Splits s = new Splits(1);
        s.plan(1, 578);
        Splits.Split sp = s.reached(1, 602);
        assertEquals(24, sp.delta());
        assertEquals("goal · 30.1 s (+1.2)", Splits.text(sp, 1));
    }

    @Test
    void noPlan() {
        Splits s = new Splits(3);
        s.plan(1, 120); // leg 2 has none: the sum to leg 2 is unknown
        Splits.Split sp = s.reached(2, 248);
        assertEquals(-1, sp.plannedTicks());
        assertEquals(0, sp.delta());
        assertEquals("checkpoint 2 · 12.4 s", Splits.text(sp, 3));
    }

    @Test
    void firstPlanOfALegCounts() {
        Splits s = new Splits(2);
        s.plan(1, 100);
        s.plan(1, 300); // a replan after a setback: the first plan stays the yardstick
        assertEquals(100, s.reached(1, 100).plannedTicks());
        assertEquals("checkpoint 1 · 5.0 s (+0.0)", Splits.text(s.reached(1, 100), 2));
    }

    @Test
    void lastLegIsTheGoal() {
        Splits s = new Splits(2);
        s.plan(1, 40);
        s.plan(2, 60);
        assertEquals("goal · 5.0 s (+0.0)", Splits.text(s.reached(2, 100), 2));
        assertEquals("checkpoint 1 · 2.0 s (+0.0)", Splits.text(s.reached(1, 40), 2));
    }
}
