package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The course's staircase-boost station: 12 stairs facing up the course (+z), each one up and one on, after a 3-block
 * run-up, the goal on top of the last. A jump on stairs keeps the sprint jump's boost, so sprinting with jump pressed
 * every second tick (a stair boost) climbs them faster than walking up.
 */
class StairBoostTest {
    static final Goal.Block GOAL = new Goal.Block(0, 12, 11);

    static World stairs() {
        World w = new World().fill(0, -1, -3, 0, -1, -1, "stone");
        for (int i = 0; i < 12; i++) w.set(0, i, i, "stone_stairs[facing=south]");
        return w;
    }

    static PlayerSim start(World w) {
        return new PlayerSim(w, 0.5, 0, -2.5, 0);
    }

    /** Ticks the stair boost takes from the start to standing on top: sprint ahead, jump on every second tick. */
    static int scriptTicks() {
        World w = stairs();
        return JumpOracle.script(w, start(w), GOAL, t -> Inputs.sprint(0).withJump(t % 2 == 0), 200);
    }

    @Test
    void scriptClimbsTheStairs() {
        int t = scriptTicks();
        System.out.println("stair boost: " + t + " ticks");
        assertTrue(t > 0, "the script reaches the top");
    }

    @Test
    void planIsWithinTenPercentOfTheScript() {
        World w = stairs();
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true;
        s.stopAtGoal = false; // the script stops counting once it stands on top
        Plan plan = new Planner(w, new int[]{-8, -2, -10, 8, 20, 18}, GOAL, s, 20).plan(start(w));
        int script = scriptTicks();
        System.out.printf("stairs: plan %s, %d ticks; script %d ticks%n", plan.text(), plan.ticks(), script);
        assertTrue(plan.complete(), plan.text());
        assertTrue(plan.ticks() <= 1.1 * script, "plan " + plan.ticks() + " ticks, script " + script);
    }
}
