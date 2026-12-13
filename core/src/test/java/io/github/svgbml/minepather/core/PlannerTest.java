package io.github.svgbml.minepather.core;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.Plan;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.plan.Planner;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlannerTest {

    /** Plans, prints a summary, and replays the inputs in a fresh sim to prove they reach the goal. */
    static Plan solve(String name, World w, double x, double y, double z, Goal goal, PlanSettings s) {
        PlayerSim start = new PlayerSim(w, x, y, z, 0);
        int[] b = w.bounds();
        Plan plan = new Planner(w, b, goal, s, 20).plan(start);
        System.out.printf("%-14s %-30s ticks=%4d nodes=%6d %5d ms%n", name, plan.status(), plan.ticks(),
                plan.nodesExpanded(), plan.millis());
        if (plan.complete()) {
            PlayerSim p = start.copy();
            for (Inputs in : plan.inputs()) p.tick(in);
            assertTrue(goal.reached(p), name + ": replay ends at " + p.x + " " + p.y + " " + p.z);
        }
        return plan;
    }

    static Plan solve(String name, World w, double x, double y, double z, Goal goal) {
        return solve(name, w, x, y, z, goal, new PlanSettings());
    }

    static World ground(int size) {
        return new World().fill(-size, -1, -size, size, -1, size, "grass_block");
    }

    @Test
    void walksAcrossFlatGround() {
        assertTrue(solve("flat", ground(40), 0.5, 0, 0.5, new Goal(30, 0, 25)).complete());
    }

    @Test
    void neverDropsThroughTheRoofItStandsOn() {
        // a closed room with the goal inside and the player on its roof: the guide used to join roof and floor
        // (two stand cells in one column) for free, and lured the search onto roofs of a real map
        World w = ground(10).fill(-3, 0, -3, 3, 3, 3, "stone").fill(-2, 0, -2, 2, 2, 2, "air");
        PlanSettings s = new PlanSettings();
        s.ignoreFallDamage = true;
        s.timeBudgetMs = 500;
        Plan plan = solve("closed room", w, 0.5, 4, 0.5, new Goal(0, 0, 0), s);
        assertTrue(plan.status().startsWith("no route"), plan.status());
    }

    @Test
    void climbsAWaterloggedLadder() {
        // a shaft whose only way up is a ladder in water: the guide used to read the ladder as water with a lid
        // (its box) between each two cells, so nothing joined the bottom to the top
        World w = ground(10).fill(-2, 0, -2, 2, 6, 2, "stone").fill(0, 0, 0, 0, 6, 0, "air")
                .fill(0, 0, 0, 0, 5, 0, "ladder[facing=south,waterlogged=true]").fill(0, 0, 1, 0, 5, 1, "stone");
        PlanSettings s = new PlanSettings();
        s.timeBudgetMs = 2000;
        assertTrue(solve("wet ladder", w, 0.5, 0, 0.5, new Goal(0, 7, 1), s).complete());
    }

    @Test
    void goesAroundAWall() {
        World w = ground(20).fill(-20, 0, 5, 15, 2, 5, "stone");
        assertTrue(solve("wall", w, 0.5, 0, 0.5, new Goal(0, 0, 12)).complete());
    }

    @Test
    void standsOnAWindowSillUnderAPane() {
        // a window in a wall: a stair as the sill and a pane just behind it; you can only stand on the sill's
        // front 0.44 blocks, with your body sticking out of the wall (map export, building parkour room 1)
        World w = ground(10).fill(3, 0, -3, 3, 5, 3, "stone").set(1, 0, 0, "stone")
                .set(3, 1, 0, "mangrove_stairs[facing=west,half=bottom]")
                .fill(3, 2, 0, 3, 4, 0, "black_stained_glass_pane[north=true,south=true]")
                .set(3, 5, 0, "mangrove_stairs[facing=west,half=top]");
        assertTrue(solve("window sill", w, 0.5, 0, -2.5, new Goal(2, 2, 0)).complete());
    }

    @Test
    void openTrapdoorsStackedOnAWallAreNoLadder() {
        // each open trapdoor's top is a thin strip against the wall; standing on it puts you inside the one above
        World w = ground(10).fill(1, 0, -3, 1, 5, 3, "stone")
                .fill(0, 0, 0, 0, 4, 0, "oak_trapdoor[facing=west,half=bottom,open=true]");
        Plan plan = solve("trapdoor stack", w, -2.5, 0, 0.5, new Goal(1, 6, 0));
        assertFalse(plan.complete());
        assertTrue(plan.status().startsWith("no route"), plan.status());
    }

    @Test
    void climbsStepsSlabsAndStairs() {
        World w = ground(20);
        for (int i = 0; i < 5; i++) w.fill(-2, 0, 3 + i, 2, i, 3 + i, "stone");
        w.fill(-2, 5, 8, 2, 5, 8, "stone_slab").fill(-2, 5, 9, 2, 5, 9, "oak_stairs[facing=south]");
        w.fill(-2, 0, 8, 2, 4, 12, "stone").fill(-2, 5, 10, 2, 5, 12, "stone");
        assertTrue(solve("steps", w, 0.5, 0, 0.5, new Goal(0, 6, 11)).complete());
    }

    @Test
    void climbsALadder() {
        World w = ground(10).fill(-3, 0, 3, 3, 6, 5, "stone").fill(0, 0, 2, 0, 6, 2, "ladder[facing=north]");
        assertTrue(solve("ladder", w, 0.5, 0, 0.5, new Goal(0, 7, 4)).complete());
    }

    @Test
    void refusesADamagingDropButTakesTheStairs() {
        World w = ground(20).fill(-20, -6, 4, 20, -6, 20, "stone").fill(-20, -5, 4, 20, -1, 20, "air");
        // a damaging 5-block drop straight ahead, a staircase down at x = 10
        for (int i = 0; i < 5; i++) w.fill(10, -1 - i, 4 + i, 11, -1 - i, 4 + i, "stone");
        Plan p = solve("drop", w, 0.5, 0, 0.5, new Goal(0, -5, 10));
        assertTrue(p.complete());
        PlanSettings ignore = new PlanSettings();
        ignore.ignoreFallDamage = true;
        Plan direct = solve("drop-ignore", w, 0.5, 0, 0.5, new Goal(0, -5, 10), ignore);
        assertTrue(direct.complete() && direct.ticks() < p.ticks());
    }

    @Test
    void unreachableGoalFailsFast() {
        World w = ground(10).fill(5, 0, 5, 5, 3, 5, "stone");
        Plan p = solve("pillar", w, 0.5, 0, 0.5, new Goal(5, 4, 5));
        assertFalse(p.complete());
        assertTrue(p.millis() < 1000);
    }

    @Test
    void avoidsLava() {
        World w = ground(20).fill(-20, -1, 5, 20, -1, 7, "lava").fill(12, -1, 5, 12, -1, 7, "stone");
        assertTrue(solve("lava", w, 0.5, 0, 0.5, new Goal(0, 0, 12)).complete());
    }

    @Test
    void jumpsAGap() {
        World w = ground(20).fill(-20, -1, 5, 20, -1, 6, "air");
        assertTrue(solve("gap", w, 0.5, 0, 0.5, new Goal(0, 0, 12)).complete());
    }

    @Test
    void goalOutsideTheAreaGivesAPartialPlanTowardsIt() {
        World w = ground(15).fill(-15, 0, 5, 10, 2, 5, "stone");
        Plan p = solve("far", w, 0.5, 0, 0.5, new Goal(0, 0, 200));
        assertFalse(p.complete());
        double[] end = p.predicted().get(p.predicted().size() - 1);
        assertTrue(end[2] > 10, "should end near the far edge, ended at z=" + end[2]);
    }

    @Test
    void crossesWater() {
        World w = ground(20).fill(-20, -3, 4, 20, -1, 10, "water").fill(-20, -4, 4, 20, -4, 10, "stone");
        // about 7000 nodes, close to the 2 s budget on a slow CI runner: count CPU time, as the lab does
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true;
        assertTrue(solve("water", w, 0.5, 0, 0.5, new Goal(0, 0, 14), s).complete());
    }
}
