package io.github.svgbml.minepather.core.physics;

import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.Plan;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.plan.Planner;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * MinePather+'s fence jump (MoveRules.withFenceJump, as the Jump Over Fences mod does it): a jump beside a fence, wall
 * or fence gate starts at 0.47 instead of 0.42, so it tops out at 1.5376 and clears a fence (1.5 high).
 */
class FenceJumpTest {
    static final MoveRules OFF = MoveRules.of("1.20.1"), ON = OFF.withFenceJump(true);

    static World ground() {
        return new World().fill(-12, -1, -12, 12, -1, 12, "grass_block");
    }

    /** The highest the feet get in one standing jump from (0.5, 0, 0.5). */
    static double peak(World w, MoveRules rules) {
        PlayerSim p = new PlayerSim(w, 0.5, 0, 0.5, 0);
        p.rules = rules;
        double top = 0;
        for (int i = 0; i < 20; i++) {
            p.tick(Inputs.none(0).withJump(i == 0));
            top = Math.max(top, p.y);
        }
        return top;
    }

    @Test
    void besideAFenceTheJumpGoesHigher() {
        World w = ground().set(1, 0, 1, "oak_fence"); // diagonal, in the 3 × 3 around the feet
        assertEquals(1.2522, peak(w, OFF), 1e-4);
        assertEquals(1.5376, peak(w, ON), 1e-4);
    }

    @Test
    void wallsAndGatesCountToo() {
        assertEquals(1.5376, peak(ground().set(-1, 0, 0, "cobblestone_wall"), ON), 1e-4);
        assertEquals(1.5376, peak(ground().set(0, 0, -1, "oak_fence_gate"), ON), 1e-4);
    }

    @Test
    void noFenceNearNoLift() {
        assertEquals(1.2522, peak(ground(), ON), 1e-4);
        assertEquals(1.2522, peak(ground().set(2, 0, 0, "oak_fence"), ON), 1e-4); // two blocks off: outside the 3 × 3
        assertEquals(1.2522, peak(ground().set(1, 1, 0, "oak_fence"), ON), 1e-4); // a block up: not at the feet
    }

    @Test
    void withFenceJumpKeepsTheVersion() {
        assertTrue(ON.fenceJump());
        assertFalse(OFF.fenceJump());
        assertEquals(OFF.version, ON.version);
        assertSame(ON, ON.withFenceJump(true));
        assertFalse(ON.withFenceJump(false).fenceJump());
    }

    /** A pen of fence around the player: no way out without the lift, a jump over it with. */
    @Test
    void plansOutOfAFencedPen() {
        World w = ground();
        for (int i = -3; i <= 3; i++) {
            w.set(i, 0, -3, "oak_fence").set(i, 0, 3, "oak_fence").set(-3, 0, i, "oak_fence").set(3, 0, i, "oak_fence");
        }
        Goal goal = new Goal.Block(0, 0, 7);
        MoveRules before = MoveRules.current;
        try {
            MoveRules.current = OFF;
            assertFalse(plan(w, goal).complete(), "no lift: the pen holds");
            MoveRules.current = ON;
            Plan plan = plan(w, goal);
            assertTrue(plan.complete(), plan.text());
            PlayerSim p = new PlayerSim(w, 0.5, 0, 0.5, 0);
            for (Inputs in : plan.inputs()) p.tick(in);
            assertTrue(goal.reached(p), "replay ends at " + p.x + " " + p.y + " " + p.z);
        } finally {
            MoveRules.current = before;
        }
    }

    static Plan plan(World w, Goal goal) {
        PlanSettings s = new PlanSettings();
        s.fenceJump = MoveRules.current.fenceJump();
        s.timeBudgetMs = 3000;
        return new Planner(w, w.bounds(), goal, s, 20).plan(new PlayerSim(w, 0.5, 0, 0.5, 0));
    }
}
