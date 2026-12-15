package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Goals often sit on the edge of a building. A plan that ends the moment the feet enter the goal block leaves the
 * player at a sprint there, and with the keys let go they slide on and off the edge. A plan must end with the player
 * standing still in the goal block.
 */
class GoalStopTest {
    /** A roof 3 wide along +z ending at z 10, high above the ground; and, for "pillar", a 1x1 pillar past a 3-block gap. */
    static World roof(boolean pillar) {
        World w = new World().fill(-3, -20, -2, 5, -20, 20, "stone");
        w.fill(0, -1, 0, 2, -1, pillar ? 6 : 10, "stone");
        if (pillar) w.fill(1, -1, 10, 1, -1, 10, "stone");
        return w;
    }

    @ParameterizedTest
    @ValueSource(strings = {"roof edge", "pillar"})
    void theGoalOnAnEdgeIsReachedStandingStill(String what) {
        World w = roof(what.equals("pillar"));
        Goal.Block g = new Goal.Block(1, 0, 10);
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true;
        PlayerSim start = new PlayerSim(w, 1.5, 0, 0.5, 0);
        Plan plan = new Planner(w, new int[]{-3, -20, -2, 5, 4, 20}, g, s, 20).plan(start);
        assertTrue(plan.complete(), what + ": " + plan.text());
        assertEquals(Plan.Status.FOUND, plan.status(), what);
        PlayerSim p = start.copy();
        for (Inputs in : plan.inputs()) p.tick(in);
        assertTrue(g.reached(p), what + ": the plan ends at " + p.x + " " + p.y + " " + p.z);
        // the driver lets go of the keys at the end: the player stays where they are
        for (int t = 0; t < 40; t++) p.tick(Inputs.none(p.yaw));
        assertTrue(g.reached(p), what + ": slid on to " + p.x + " " + p.y + " " + p.z);
    }
}
