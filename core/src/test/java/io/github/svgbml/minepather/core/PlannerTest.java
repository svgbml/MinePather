package io.github.svgbml.minepather.core;

import io.github.svgbml.minepather.core.physics.Hotbar;
import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.MoveRules;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.GuideCache;
import io.github.svgbml.minepather.core.plan.ItemAct;
import io.github.svgbml.minepather.core.plan.PlanTimes;
import io.github.svgbml.minepather.core.plan.Progress;
import io.github.svgbml.minepather.core.plan.Plan;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.plan.Planner;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlannerTest {

    /** Plans, prints a summary, and replays the inputs in a fresh sim to prove they reach the goal. */
    static Plan solve(String name, World w, double x, double y, double z, Goal goal, PlanSettings s) {
        PlayerSim start = new PlayerSim(w, x, y, z, 0);
        int[] b = w.bounds();
        Plan plan = new Planner(w, b, goal, s, 20).plan(start);
        System.out.printf("%-14s %-30s ticks=%4d nodes=%6d %5d ms%n", name, plan.text(), plan.ticks(),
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
        assertTrue(solve("flat", ground(40), 0.5, 0, 0.5, new Goal.Block(30, 0, 25)).complete());
    }

    @Test
    void neverDropsThroughTheRoofItStandsOn() {
        // a closed room with the goal inside and the player on its roof: the guide used to join roof and floor
        // (two stand cells in one column) for free, and lured the search onto roofs of a real map
        World w = ground(10).fill(-3, 0, -3, 3, 3, 3, "stone").fill(-2, 0, -2, 2, 2, 2, "air");
        PlanSettings s = new PlanSettings();
        s.ignoreFallDamage = true;
        s.timeBudgetMs = 500;
        Plan plan = solve("closed room", w, 0.5, 4, 0.5, new Goal.Block(0, 0, 0), s);
        assertTrue(plan.status().noRoute(), plan.text());
    }

    @Test
    void climbsAWaterloggedLadder() {
        // a shaft whose only way up is a ladder in water: the guide used to read the ladder as water with a lid
        // (its box) between each two cells, so nothing joined the bottom to the top
        World w = ground(10).fill(-2, 0, -2, 2, 6, 2, "stone").fill(0, 0, 0, 0, 6, 0, "air")
                .fill(0, 0, 0, 0, 5, 0, "ladder[facing=south,waterlogged=true]").fill(0, 0, 1, 0, 5, 1, "stone");
        PlanSettings s = new PlanSettings();
        s.timeBudgetMs = 2000;
        assertTrue(solve("wet ladder", w, 0.5, 0, 0.5, new Goal.Block(0, 7, 1), s).complete());
    }

    @Test
    void goesAroundAWall() {
        World w = ground(20).fill(-20, 0, 5, 15, 2, 5, "stone");
        assertTrue(solve("wall", w, 0.5, 0, 0.5, new Goal.Block(0, 0, 12)).complete());
    }

    @Test
    void standsOnAWindowSillUnderAPane() {
        // a window in a wall: a stair as the sill and a pane just behind it; you can only stand on the sill's
        // front 0.44 blocks, with your body sticking out of the wall (map export, building parkour room 1)
        World w = ground(10).fill(3, 0, -3, 3, 5, 3, "stone").set(1, 0, 0, "stone")
                .set(3, 1, 0, "mangrove_stairs[facing=west,half=bottom]")
                .fill(3, 2, 0, 3, 4, 0, "black_stained_glass_pane[north=true,south=true]")
                .set(3, 5, 0, "mangrove_stairs[facing=west,half=top]");
        assertTrue(solve("window sill", w, 0.5, 0, -2.5, new Goal.Block(2, 2, 0)).complete());
    }

    @Test
    void openTrapdoorsStackedOnAWallAreNoLadder() {
        // each open trapdoor's top is a thin strip against the wall; standing on it puts you inside the one above
        World w = ground(10).fill(1, 0, -3, 1, 5, 3, "stone")
                .fill(0, 0, 0, 0, 4, 0, "oak_trapdoor[facing=west,half=bottom,open=true]");
        Plan plan = solve("trapdoor stack", w, -2.5, 0, 0.5, new Goal.Block(1, 6, 0));
        assertFalse(plan.complete());
        assertTrue(plan.status().noRoute(), plan.text());
    }

    @Test
    void climbsStepsSlabsAndStairs() {
        World w = ground(20);
        for (int i = 0; i < 5; i++) w.fill(-2, 0, 3 + i, 2, i, 3 + i, "stone");
        w.fill(-2, 5, 8, 2, 5, 8, "stone_slab").fill(-2, 5, 9, 2, 5, 9, "oak_stairs[facing=south]");
        w.fill(-2, 0, 8, 2, 4, 12, "stone").fill(-2, 5, 10, 2, 5, 12, "stone");
        assertTrue(solve("steps", w, 0.5, 0, 0.5, new Goal.Block(0, 6, 11)).complete());
    }

    @Test
    void climbsALadder() {
        World w = ground(10).fill(-3, 0, 3, 3, 6, 5, "stone").fill(0, 0, 2, 0, 6, 2, "ladder[facing=north]");
        assertTrue(solve("ladder", w, 0.5, 0, 0.5, new Goal.Block(0, 7, 4)).complete());
    }

    /**
     * A 3-block trench, 2 deep, with steps down and up at x = 10: a fed player sprint-jumps straight over it, a
     * hungry one (6 food: no sprinting, and a walking jump clears about 2 blocks) goes down the steps.
     */
    @Test
    void hungryPlayerTakesTheWalkingWay() {
        World w = ground(20).fill(-20, -3, 4, 20, -3, 6, "stone").fill(-20, -2, 4, 20, -1, 6, "air")
                .fill(10, -2, 4, 11, -2, 4, "stone").fill(10, -2, 6, 11, -2, 6, "stone");
        Goal.Block goal = new Goal.Block(0, 0, 10);
        double[] low = new double[2];
        int[] ticks = new int[2];
        for (int food : new int[]{20, 6}) {
            PlayerSim start = new PlayerSim(w, 0.5, 0, 0.5, 0);
            start.food = food;
            Plan plan = new Planner(w, w.bounds(), goal, new PlanSettings(), 20).plan(start);
            System.out.printf("food %-2d %-30s ticks=%4d nodes=%6d%n", food, plan.text(), plan.ticks(), plan.nodesExpanded());
            assertTrue(plan.complete(), "food " + food + ": " + plan.text());
            PlayerSim p = start.copy();
            double min = p.y;
            for (Inputs in : plan.inputs()) {
                p.tick(in);
                min = Math.min(min, p.y);
            }
            assertTrue(goal.reached(p));
            int k = food == 20 ? 0 : 1;
            low[k] = min;
            ticks[k] = plan.ticks();
        }
        assertEquals(0, low[0], 1e-9, "fed: jumps the trench");
        assertTrue(low[1] < -0.5, "hungry: down the steps, lowest " + low[1]);
        assertTrue(ticks[1] > ticks[0]);
    }

    /** A 5-block lava trench, 1 deep, across the way to the goal; a bridge over it far off at x = 16. */
    static World lavaTrench() {
        return ground(24).fill(-24, -2, 4, 24, -2, 8, "stone").fill(-24, -1, 4, 24, -1, 8, "lava")
                .fill(16, -1, 4, 17, -1, 8, "stone");
    }

    /** Plans from (0.5, 0, 0.5) with the start set up by {@code setup}; the replay has to arrive. */
    static Plan planFrom(World w, Goal goal, java.util.function.Consumer<PlayerSim> setup, long budgetMs) {
        PlayerSim start = new PlayerSim(w, 0.5, 0, 0.5, 0);
        setup.accept(start);
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true;
        s.timeBudgetMs = budgetMs;
        Plan plan = new Planner(w, w.bounds(), goal, s, 20).plan(start);
        System.out.printf("%-30s ticks=%4d nodes=%6d%n", plan.text(), plan.ticks(), plan.nodesExpanded());
        return plan;
    }

    /** The replay of a complete plan: whether it was ever in lava; it must reach the goal unhurt. */
    static boolean replayTouchesLava(World w, Goal goal, Plan plan, java.util.function.Consumer<PlayerSim> setup) {
        assertTrue(plan.complete(), plan.text());
        PlayerSim p = new PlayerSim(w, 0.5, 0, 0.5, 0);
        setup.accept(p);
        boolean lava = false;
        for (Inputs in : plan.inputs()) {
            p.tick(in);
            lava |= p.inLava;
            assertFalse(p.hazard, "hurt at " + p.x + " " + p.y + " " + p.z);
        }
        assertTrue(goal.reached(p));
        return lava;
    }

    /** With a minute of Fire Resistance the way is straight through the lava, far shorter than the bridge. */
    @Test
    void fireResistanceSwimsLavaWhileItLasts() {
        World w = lavaTrench();
        Goal.Block goal = new Goal.Block(0, 0, 12);
        java.util.function.Consumer<PlayerSim> res = p -> {
            p.fireResistance = true;
            p.fireResistanceTicks = 1200;
        };
        Plan through = planFrom(w, goal, res, 4000);
        assertTrue(replayTouchesLava(w, goal, through, res));
        Plan round = planFrom(w, goal, p -> {}, 4000);
        assertFalse(replayTouchesLava(w, goal, round, p -> {}));
        assertTrue(through.ticks() < round.ticks());
    }

    /**
     * Fire Resistance for 5 s: it covers the swim, but lava leaves 15 s of fire, which would outlast it, so the plan
     * takes the bridge.
     */
    @Test
    void fireResistanceRunningOutAvoidsLava() {
        World w = lavaTrench();
        Goal.Block goal = new Goal.Block(0, 0, 12);
        java.util.function.Consumer<PlayerSim> res = p -> {
            p.fireResistance = true;
            p.fireResistanceTicks = 100;
        };
        assertFalse(replayTouchesLava(w, goal, planFrom(w, goal, res, 4000), res));
    }

    /**
     * Dolphin's Grace for 2 s across 16 blocks of water: it runs out mid-swim and the plan, played in the physics,
     * still arrives; for good it is quicker, and quicker than without.
     */
    @Test
    void dolphinsGraceRunningOutMidSwim() {
        World w = ground(24).fill(-24, -3, 4, 24, -1, 19, "water").fill(-24, -4, 4, 24, -4, 19, "stone");
        Goal.Block goal = new Goal.Block(0, 0, 22);
        int[] ticks = new int[3];
        int k = 0;
        for (int grace : new int[]{-1, 40, 0}) {
            java.util.function.Consumer<PlayerSim> setup = p -> {
                p.dolphinsGrace = grace != 0;
                p.dolphinsGraceTicks = grace;
            };
            Plan plan = planFrom(w, goal, setup, 4000);
            assertTrue(plan.complete(), "grace " + grace + ": " + plan.text());
            PlayerSim p = new PlayerSim(w, 0.5, 0, 0.5, 0);
            setup.accept(p);
            for (Inputs in : plan.inputs()) p.tick(in);
            assertTrue(goal.reached(p));
            if (grace == 40) assertFalse(p.dolphinsGrace, "ran out on the way");
            ticks[k++] = plan.ticks();
        }
        assertTrue(ticks[0] < ticks[2] && ticks[1] < ticks[2], java.util.Arrays.toString(ticks));
    }

    @Test
    void refusesADamagingDropButTakesTheStairs() {
        World w = ground(20).fill(-20, -6, 4, 20, -6, 20, "stone").fill(-20, -5, 4, 20, -1, 20, "air");
        // a damaging 5-block drop straight ahead, a staircase down at x = 10
        for (int i = 0; i < 5; i++) w.fill(10, -1 - i, 4 + i, 11, -1 - i, 4 + i, "stone");
        Plan p = solve("drop", w, 0.5, 0, 0.5, new Goal.Block(0, -5, 10));
        assertTrue(p.complete());
        PlanSettings ignore = new PlanSettings();
        ignore.ignoreFallDamage = true;
        Plan direct = solve("drop-ignore", w, 0.5, 0, 0.5, new Goal.Block(0, -5, 10), ignore);
        assertTrue(direct.complete() && direct.ticks() < p.ticks());
    }

    /**
     * Damage allowed 2 and a 6-block drop straight ahead (3 damage bare), stairs down at x = 10: bare the plan takes the
     * stairs; with Feather Falling IV (3 * 0.52 = 1.56, counted as 2) it drops.
     */
    @Test
    void bootsAllowABiggerDrop() {
        World w = ground(20).fill(-20, -7, 4, 20, -7, 20, "stone").fill(-20, -6, 4, 20, -1, 20, "air");
        for (int i = 0; i < 6; i++) w.fill(10, -1 - i, 4 + i, 11, -1 - i, 4 + i, "stone");
        Goal.Block goal = new Goal.Block(0, -6, 10);
        int[] ticks = new int[2];
        for (int ff : new int[]{0, 4}) {
            PlayerSim start = new PlayerSim(w, 0.5, 0, 0.5, 0);
            start.featherFalling = ff;
            PlanSettings s = new PlanSettings();
            s.maxFallDamagePerJump = 2;
            Plan plan = new Planner(w, w.bounds(), goal, s, 20).plan(start.copy());
            System.out.printf("boots ff=%d %-30s ticks=%4d nodes=%6d%n", ff, plan.text(), plan.ticks(), plan.nodesExpanded());
            assertTrue(plan.complete(), plan.text());
            PlayerSim p = start.copy();
            for (Inputs in : plan.inputs()) p.tick(in);
            assertTrue(goal.reached(p));
            assertTrue(p.totalFallDamage <= 2, "damage " + p.totalFallDamage);
            ticks[ff == 0 ? 0 : 1] = plan.ticks();
        }
        assertTrue(ticks[1] < ticks[0], java.util.Arrays.toString(ticks));
    }

    @Test
    void planCountsItsFallDamage() {
        // a pillar top (feet at 0) in a pit 6 deep: the only way to the goal is the drop
        World w = new World().fill(-12, -7, -12, 12, -7, 12, "stone").fill(-1, -6, -1, 1, -1, 1, "stone");
        Goal.Block goal = new Goal.Block(8, -6, 0);
        PlayerSim start = new PlayerSim(w, 0.5, 0, 0.5, 0);
        PlanSettings s = new PlanSettings();
        s.maxFallDamagePerJump = 3;
        Plan plan = new Planner(w, w.bounds(), goal, s, 20).plan(start.copy());
        assertTrue(plan.complete(), plan.text());
        PlayerSim p = start.copy();
        int landing = -1;
        for (int k = 0; k < plan.ticks(); k++) {
            int before = p.totalFallDamage;
            p.tick(plan.inputs().get(k));
            if (p.totalFallDamage > before) landing = k;
        }
        assertTrue(p.totalFallDamage > 0);
        assertEquals(p.totalFallDamage, plan.fallDamage());
        assertEquals(1, plan.falls().size());
        assertEquals(landing, plan.falls().get(0).tick());
        assertEquals(p.totalFallDamage, plan.fallDamageFrom(landing));
        assertEquals(0, plan.fallDamageFrom(landing + 1));
        assertEquals(plan.falls(), plan.withFallsFrom(start.copy()).falls());
    }

    @Test
    void joinedPlansKeepTheirFalls() {
        java.util.List<Inputs> five = java.util.Collections.nCopies(5, Inputs.none(0)), three = java.util.Collections.nCopies(3, Inputs.none(0));
        java.util.List<double[]> at5 = java.util.Collections.nCopies(5, new double[3]), at3 = java.util.Collections.nCopies(3, new double[3]);
        Plan a = new Plan(five, at5, false, Plan.Status.PARTIAL_TIME, null, 10, 4, null, null, null, java.util.List.of(new Plan.Fall(2, 1)));
        Plan b = new Plan(three, at3, true, Plan.Status.FOUND, null, 7, 3, null, null, null, java.util.List.of(new Plan.Fall(0, 2), new Plan.Fall(2, 3)));
        Plan j = Plan.join(a, b);
        assertEquals(8, j.ticks());
        assertEquals(java.util.List.of(new Plan.Fall(2, 1), new Plan.Fall(5, 2), new Plan.Fall(7, 3)), j.falls());
        assertEquals(6, j.fallDamage());
        assertEquals(5, j.fallDamageFrom(3));
        assertTrue(j.complete());
        assertEquals(Plan.Status.FOUND, j.status());
        assertEquals(17, j.nodesExpanded());
        assertEquals(7, j.millis());
        // keys and positions changed by with keep the falls
        assertEquals(j.falls(), j.with(j.inputs(), j.predicted(), false, Plan.Status.LEVER, null).falls());
    }

    @Test
    void unreachableGoalFailsFast() {
        World w = ground(10).fill(5, 0, 5, 5, 3, 5, "stone");
        Plan p = solve("pillar", w, 0.5, 0, 0.5, new Goal.Block(5, 4, 5));
        assertFalse(p.complete());
        assertTrue(p.millis() < 1000);
    }

    @Test
    void avoidsLava() {
        World w = ground(20).fill(-20, -1, 5, 20, -1, 7, "lava").fill(12, -1, 5, 12, -1, 7, "stone");
        assertTrue(solve("lava", w, 0.5, 0, 0.5, new Goal.Block(0, 0, 12)).complete());
    }

    @Test
    void jumpsAGap() {
        World w = ground(20).fill(-20, -1, 5, 20, -1, 6, "air");
        assertTrue(solve("gap", w, 0.5, 0, 0.5, new Goal.Block(0, 0, 12)).complete());
    }

    /**
     * A pit 9 blocks across and 8 deep with a slime floor, the far side 4 blocks lower: too far to jump, and a fall
     * into the pit has no way out but the bounce (about 6 of the 9 blocks fallen). The route has to drop onto the
     * slime and bounce across.
     */
    @Test
    void slimeBounceCrossesAGap() {
        World w = new World().fill(-4, -10, -4, 4, -1, 20, "stone")
                .fill(-4, -8, 2, 4, -1, 10, "air")
                .fill(-4, -9, 2, 4, -9, 10, "slime_block")
                .fill(-4, -4, 11, 4, -1, 20, "air");
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true;
        s.timeBudgetMs = 5000;
        Goal.Block goal = new Goal.Block(0, -4, 14);
        Plan plan = solve("slime bounce", w, 0.5, 0, 0.5, goal, s);
        assertTrue(plan.complete(), plan.text());
        PlayerSim p = new PlayerSim(w, 0.5, 0, 0.5, 0);
        boolean bounced = false;
        for (Inputs in : plan.inputs()) {
            p.tick(in);
            if (p.onGround && p.y < -7.99) {
                assertEquals("slime_block", w.get(p.bx(), p.by() - 1, p.bz()).name);
                bounced = true;
            }
        }
        assertTrue(bounced, "the route never touches the slime");
        assertTrue(goal.reached(p));
        // the same pit floored with stone: no way across
        w.fill(-4, -9, 2, 4, -9, 10, "stone");
        s.timeBudgetMs = 1000;
        assertFalse(solve("stone pit", w, 0.5, 0, 0.5, goal, s).complete());
    }

    @Test
    void goalOutsideTheAreaGivesAPartialPlanTowardsIt() {
        World w = ground(15).fill(-15, 0, 5, 10, 2, 5, "stone");
        Plan p = solve("far", w, 0.5, 0, 0.5, new Goal.Block(0, 0, 200));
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
        assertTrue(solve("water", w, 0.5, 0, 0.5, new Goal.Block(0, 0, 14), s).complete());
    }

    /**
     * A lake 21 across and 5 deep: the plan dives and sprint-swims across at 0.196 a tick, held level by the swim
     * (no sinking to the bottom and climbing back out). Before sprint swimming this took 142 ticks.
     */
    @Test
    void sprintSwimsAcrossALake() {
        World w = ground(30).fill(-30, -5, 4, 30, -1, 24, "water").fill(-30, -6, 4, 30, -6, 24, "stone");
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true;
        Plan p = solve("lake", w, 0.5, 0, 0.5, new Goal.Block(0, 0, 28), s);
        assertTrue(p.complete(), p.text());
        assertTrue(p.ticks() < 142, "ticks " + p.ticks());
    }

    /**
     * Under water, a vent one block high and four long is the only way on: only the swimming pose (0.6 high) fits,
     * so the guide links water to water through it for a player who can sprint, and the plan sprint-swims it. At 6
     * food nobody swims, and there is no way.
     */
    @Test
    void sprintSwimsThroughAVent() {
        World w = ground(10).fill(-1, -1, 2, 1, 2, 18, "glass").fill(-1, 3, 2, 1, 3, 14, "glass")
                .fill(0, 0, 3, 0, 2, 17, "water").fill(0, 1, 7, 0, 2, 10, "stone").set(0, 2, 18, "stone");
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true;
        Plan p = solve("swim vent", w, 0.5, 0, 3.5, new Goal.Block(0, 3, 18), s);
        assertTrue(p.complete(), p.text());
        PlayerSim hungry = new PlayerSim(w, 0.5, 0, 3.5, 0);
        hungry.food = 6;
        Plan none = new Planner(w, w.bounds(), new Goal.Block(0, 3, 18), s, 20).plan(hungry);
        assertFalse(none.complete(), none.text());
    }

    /**
     * A player crawling in a vent one block high and 6 long, its far end open, with the goal just behind its closed
     * end: the way out is to crawl away from the goal and walk round. The guide links crawl cells to crawl cells at
     * crawl speed, so it knows; the moves hold forward 8 ticks while crawling.
     */
    @Test
    void crawlsThroughAVent() {
        World w = ground(10).fill(-1, 0, 1, 1, 1, 8, "glass").fill(0, 0, 2, 0, 0, 8, "air");
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true;
        Plan p = solve("crawl vent", w, 0.5, 0, 2.5, new Goal.Block(0, 0, -1), s);
        assertTrue(p.complete(), p.text());
        assertTrue(p.ticks() < 200, "ticks " + p.ticks());
    }

    /**
     * A tower 20 high with a shaft beside it, a honey wall on the shaft's far side from 3 over the ground up, and no
     * fall damage allowed: the only way down is to drop into the shaft pressed against the honey, which holds the fall
     * at 0.1274 a tick and keeps the fall distance at 0. The guide knows the shaft's floor as a HONEY_WALL cell.
     */
    @Test
    void slidesDownAHoneyWall() {
        World w = ground(10).fill(-2, 0, -6, 2, 19, -1, "stone").fill(0, 3, 1, 0, 19, 1, "honey_block");
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true;
        s.timeBudgetMs = 4000;
        PlayerSim start = new PlayerSim(w, 0.5, 20, -3.5, 0);
        Goal.Block goal = new Goal.Block(3, 0, 2);
        Plan p = new Planner(w, w.bounds(), goal, s, 20).plan(start.copy());
        System.out.printf("honey wall     %-30s ticks=%4d nodes=%6d %5d ms%n", p.text(), p.ticks(), p.nodesExpanded(), p.millis());
        assertTrue(p.complete(), p.text());
        PlayerSim q = start.copy();
        for (Inputs in : p.inputs()) q.tick(in);
        assertTrue(goal.reached(q));
        assertEquals(0, q.totalFallDamage);
    }

    /**
     * In leather boots, powder snow 5 high against a platform as high, the goal on it: the guide climbs it (CLIMB cells, a floor
     * on top) and the moves hold jump inside it. Without the boots there is no way up.
     */
    @Test
    void climbsPowderSnowInLeatherBoots() {
        World w = ground(10).fill(-1, 0, 2, 1, 4, 4, "stone").fill(0, 0, 1, 0, 4, 1, "powder_snow");
        Goal.Block goal = new Goal.Block(0, 5, 3);
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true;
        for (boolean boots : new boolean[]{true, false}) {
            PlayerSim start = new PlayerSim(w, 0.5, 0, -2.5, 0);
            start.leatherBoots = boots;
            Plan p = new Planner(w, w.bounds(), goal, s, 20).plan(start.copy());
            System.out.printf("powder boots=%-5b %-30s ticks=%4d nodes=%6d%n", boots, p.text(), p.ticks(), p.nodesExpanded());
            assertEquals(boots, p.complete(), p.text());
            if (!boots) continue;
            PlayerSim q = start.copy();
            for (Inputs in : p.inputs()) q.tick(in);
            assertTrue(goal.reached(q));
        }
    }

    /**
     * Two tunnels 1 wide and 2 high through a block too high to jump, a boat (1.375 by 0.5625, World.entityBoxes) in
     * the straight one: 0.5625 + 1.8 doesn't fit under its roof and the boat is no step, so the plan takes the other.
     */
    @Test
    void goesAroundABoatInATunnel() {
        World w = ground(12).fill(-5, 0, 2, 5, 2, 10, "stone").fill(0, 0, 2, 0, 1, 10, "air").fill(4, 0, 2, 4, 1, 10, "air");
        Goal.Block goal = new Goal.Block(0, 0, 12);
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true;
        int open = solve("tunnel", w, 0.5, 0, 0.5, goal, s).ticks();
        w.entityBoxes(java.util.List.of(new io.github.svgbml.minepather.core.physics.Box(-0.1875, 0, 5.8, 1.1875, 0.5625, 7.175)));
        Plan p = solve("boat tunnel", w, 0.5, 0, 0.5, goal, s);
        assertTrue(p.complete(), p.text());
        assertTrue(p.ticks() > open, p.ticks() + " vs " + open);
    }

    /**
     * A wall with two gaps, a zombie in the straight one: mobs don't block, so by default the plan goes past it; with
     * avoidMobs each move that comes within 3 blocks of it costs 20 ticks more, and the plan takes the other gap.
     */
    @Test
    void avoidMobsTakesTheLongerWay() {
        World w = ground(12).fill(-12, 0, 6, 12, 2, 6, "stone").fill(0, 0, 6, 0, 2, 6, "air").fill(6, 0, 6, 6, 2, 6, "air");
        Goal.Block goal = new Goal.Block(0, 0, 12);
        double[] zombie = {0.5, 0, 6.5};
        double[] near = new double[2];
        for (boolean avoid : new boolean[]{false, true}) {
            PlanSettings s = new PlanSettings();
            s.cpuTimeBudget = true;
            // the guide map doesn't know the mob, so the search finds the detour itself: some 5,000 nodes, close to
            // the 2 s default on a slow machine (CI timed out at 4,416). This test is about the detour, not speed.
            s.timeBudgetMs = 10_000;
            s.avoidMobs = avoid;
            s.mobs = java.util.List.of(zombie);
            PlayerSim start = new PlayerSim(w, 0.5, 0, 0.5, 0);
            Plan p = new Planner(w, w.bounds(), goal, s, 20).plan(start.copy());
            System.out.printf("mobs avoid=%-5b %-30s ticks=%4d nodes=%6d%n", avoid, p.text(), p.ticks(), p.nodesExpanded());
            assertTrue(p.complete(), p.text());
            PlayerSim q = start.copy();
            double closest = Double.MAX_VALUE;
            for (Inputs in : p.inputs()) {
                q.tick(in);
                closest = Math.min(closest, Math.hypot(q.x - zombie[0], q.z - zombie[2]));
            }
            assertTrue(goal.reached(q));
            near[avoid ? 1 : 0] = closest;
        }
        assertTrue(near[0] < 1, "past it by default: " + near[0]);
        assertTrue(near[1] > 3, "kept away: " + near[1]);
    }

    /**
     * A soul sand bubble column in a glass tube, 10 up, the only way out: it lifts at about 0.55 blocks a tick where
     * swimming up makes 0.135, so the plan rides it out the top onto the rim in well under 45 ticks.
     */
    @Test
    void ridesABubbleColumnUp() {
        World w = ground(10).fill(-1, 0, 2, 1, 9, 4, "glass").set(0, -1, 3, "soul_sand")
                .fill(0, 0, 3, 0, 9, 3, "bubble_column[drag=false]");
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true;
        Plan p = solve("bubble lift", w, 0.5, 0.2, 3.5, new Goal.Block(0, 10, 4), s);
        assertTrue(p.complete(), p.text());
        assertTrue(p.ticks() < 45, "ticks " + p.ticks());
    }

    /** Each stage's time is there and not negative; a plan whose guide map came from the cache spent none on it. */
    @Test
    void planReportsItsStageTimes() {
        World w = ground(20);
        PlanSettings s = new PlanSettings();
        s.guides = new GuideCache();
        Goal.Block g = new Goal.Block(12, 0, 3);
        Plan first = new Planner(w, w.bounds(), g, s, 20).plan(new PlayerSim(w, 0.5, 0, 0.5, 0));
        PlanTimes t = first.times();
        assertTrue(t.standMs() >= 0 && t.guideMs() >= 0 && t.searchMs() >= 0, t.text());
        assertEquals(first.nodesExpanded(), t.nodes());
        Plan again = new Planner(w, w.bounds(), g, s, 20).plan(new PlayerSim(w, 0.5, 0, 0.5, 0));
        assertEquals(0, again.times().standMs(), "the cache reused the stand cells");
        assertEquals(0, again.times().guideMs(), "and the guide map");
        assertTrue(again.times().text().matches("snap 0 · rough 0 · stand 0 · guide 0 · search \\d+ ms · [\\d,]+ nodes"),
                again.times().text());
    }

    /** Sampled while a long search runs, the share of the way and the time used never go down. */
    @Test
    void progressMovesTowardTheGoal() throws Exception {
        World w = ground(60);
        PlanSettings s = new PlanSettings();
        s.timeBudgetMs = 1500;
        Planner pl = new Planner(w, w.bounds(), new Goal.Block(55, 0, -50), s, 20);
        java.util.concurrent.CompletableFuture<Plan> f =
                java.util.concurrent.CompletableFuture.supplyAsync(() -> pl.plan(new PlayerSim(w, -50.5, 0, 50.5, 0)));
        java.util.List<Progress> seen = new java.util.ArrayList<>();
        while (!f.isDone()) {
            Progress p = pl.progress();
            if (p != null && (seen.isEmpty() || seen.get(seen.size() - 1) != p)) seen.add(p);
            Thread.sleep(2);
        }
        f.get();
        assertTrue(seen.size() >= 3, "samples: " + seen.size());
        for (int i = 1; i < seen.size(); i++) {
            assertTrue(seen.get(i).share() >= seen.get(i - 1).share(), seen.toString());
            assertTrue(seen.get(i).usedMs() >= seen.get(i - 1).usedMs(), seen.toString());
        }
        assertEquals(1500, seen.get(0).budgetMs());
    }

    /** Where a complete plan leaves the player. */
    static double[] end(Plan plan) {
        return plan.predicted().get(plan.predicted().size() - 1);
    }

    /** Two staircases up to platforms 5 high, one 8 blocks off and one 13: a height goal ends on the nearer. */
    @Test
    void reachesAnyCellAtHeight() {
        World w = ground(30);
        for (int i = 0; i < 5; i++) {
            w.fill(3 + i, 0, -1, 3 + i, i, 1, "stone");
            w.fill(-8 - i, 0, -1, -8 - i, i, 1, "stone");
        }
        w.fill(8, 0, -1, 10, 4, 1, "stone").fill(-15, 0, -1, -13, 4, 1, "stone");
        Plan plan = solve("height 5", w, 0.5, 0, 0.5, new Goal.Height(5));
        assertTrue(plan.complete(), plan.text());
        double[] e = end(plan);
        assertEquals(5, (int) Math.floor(e[1] + 1e-6), "ends 5 up");
        assertTrue(e[0] > 0, "on the nearer platform: " + e[0]);
    }

    /** A cave under a roof 6 thick, its only way out a tunnel 20 long: the surface goal goes out through it. */
    @Test
    void leavesACaveForTheSurface() {
        World w = ground(30).fill(-6, 0, -6, 24, 5, 6, "stone").fill(-4, 0, -4, 4, 2, 4, "air")
                .fill(5, 0, 0, 24, 1, 0, "air");
        PlanSettings s = new PlanSettings();
        s.timeBudgetMs = 3000;
        Plan plan = solve("cave", w, 0.5, 0, 0.5, new Goal.Surface(), s);
        assertTrue(plan.complete(), plan.text());
        double[] e = end(plan);
        assertTrue(e[0] >= 25, "out of the tunnel: " + e[0]);
        assertTrue(w.surfaceY((int) Math.floor(e[0]), (int) Math.floor(e[2])) <= Math.floor(e[1] + 1e-6));
    }

    /** An area past a 3-block gap: the plan ends at its near edge. */
    @Test
    void reachesAnArea() {
        World w = new World().fill(-10, -1, -10, 10, -1, 0, "stone").fill(-10, -1, 4, 10, -1, 20, "stone");
        Plan plan = solve("area", w, 0.5, 0, -5.5, new Goal.Area(-5, 8, 5, 15));
        assertTrue(plan.complete(), plan.text());
        double[] e = end(plan);
        assertTrue(e[2] >= 8 && e[2] < 10, "at the near edge: " + e[2]);
    }

    /**
     * Plans along a walkway at x 0 whose top is at y 20, from its start at z 0 to z {@code z1}, with careful mode on
     * or off, without stopping at the end, so the stop's own sneak is left out of the inputs.
     */
    static Plan walkway(String name, World w, int z1, boolean careful) {
        PlanSettings s = new PlanSettings();
        s.careful = careful;
        s.stopAtGoal = false;
        return solve(name, w, 0.5, 20, 0.5, new Goal.Block(0, 20, z1), s);
    }

    /**
     * The ticks of the replay of {@code plan} from (0.5, 20, 0.5) that start on the ground and don't jump, each as its
     * inputs and the height it ends at.
     */
    static java.util.List<Object[]> groundTicks(World w, Plan plan) {
        java.util.List<Object[]> out = new java.util.ArrayList<>();
        PlayerSim p = new PlayerSim(w, 0.5, 20, 0.5, 0);
        for (Inputs in : plan.inputs()) {
            boolean ground = p.onGround && !in.jump();
            p.tick(in);
            if (ground) out.add(new Object[]{in, p.y});
        }
        return out;
    }

    /** A walkway 1 wide and 10 long over a 20-block drop: every ground tick on it is within 0.3 of an edge, so each sneaks. */
    @Test
    void carefulModeSneaksAlongADeadlyEdge() {
        World w = ground(6).fill(0, 19, 0, 0, 19, 9, "stone");
        Plan plan = walkway("careful", w, 9, true);
        assertTrue(plan.complete(), plan.text());
        java.util.List<Object[]> ticks = groundTicks(w, plan);
        assertFalse(ticks.isEmpty(), "walks part of the way");
        for (Object[] t : ticks) {
            assertTrue(((Inputs) t[0]).sneak(), "sneaks at the edge: " + t[0]);
            assertTrue((double) t[1] > 19.9, "never falls: " + t[1]);
        }
        // careful off: the only sneaking is the planner's own sneak move (a walk, without the sprint key that careful
        // mode keeps when it sneaks a run)
        Plan off = walkway("careless", w, 9, false);
        assertTrue(off.complete(), off.text());
        for (Inputs in : off.inputs()) assertFalse(in.sneak() && in.sprint(), "careful off: no run sneaks");
    }

    /** The same walkway with a floor 2 below it on both sides: a fall there doesn't hurt, so careful mode changes nothing. */
    @Test
    void carefulModeLeavesSafeDropsAlone() {
        World w = ground(6).fill(-3, 17, -3, 3, 17, 12, "stone").fill(0, 19, 0, 0, 19, 9, "stone");
        Plan plan = walkway("careful 2 down", w, 9, true);
        assertTrue(plan.complete(), plan.text());
        assertEquals(walkway("careless 2 down", w, 9, false).inputs(), plan.inputs(), "the same plan as careful off");
    }

    /** A 2-block gap in the walkway: careful mode still jumps it (a jump is never sneaked). */
    @Test
    void carefulModeKeepsJumps() {
        World w = ground(6).fill(0, 19, 0, 0, 19, 4, "stone").fill(0, 19, 7, 0, 19, 12, "stone");
        Plan plan = walkway("careful gap", w, 12, true);
        assertTrue(plan.complete(), plan.text());
        assertTrue(plan.inputs().stream().anyMatch(Inputs::jump), "jumps the gap");
        assertTrue(groundTicks(w, plan).stream().anyMatch(t -> ((Inputs) t[0]).sneak()), "sneaks on the walkway");
    }

    /**
     * A room shut by an iron door in its south wall (z 5), the goal inside; a lever on the wall outside, 3 blocks along
     * from the door, or none. {@code closet}: a wall just behind the door, so it opens onto a closet and the room is shut.
     */
    static World leverRoom(boolean closet) {
        World w = ground(20).fill(-3, 0, 5, 3, 2, 11, "stone").fill(-2, 0, 6, 2, 1, 10, "air")
                .set(0, 0, 5, "iron_door[facing=north,half=lower,hinge=left,open=false]")
                .set(0, 1, 5, "iron_door[facing=north,half=upper,hinge=left,open=false]")
                .set(3, 1, 4, "lever[face=wall,facing=north,powered=false]");
        if (closet) w.fill(-2, 0, 7, 2, 1, 7, "stone");
        return w;
    }

    @Test
    void flipsTheLeverBeforeTheIronDoor() {
        World w = leverRoom(false);
        PlanSettings s = new PlanSettings();
        s.useLevers = true;
        Goal goal = new Goal.Block(0, 0, 9);
        Plan first = solve("to the lever", w, 0.5, 0, -5.5, goal, s);
        assertEquals(Plan.Status.LEVER, first.status(), first.text());
        assertFalse(first.complete());
        assertEquals(new io.github.svgbml.minepather.core.plan.DeadEnds.Lever(3, 1, 4, 0, 0, 5), first.lever());
        double[] e = end(first);
        double dx = 3.5 - e[0], dy = 1.5 - (e[1] + 1.62), dz = 4.5 - e[2];
        assertTrue(Math.sqrt(dx * dx + dy * dy + dz * dz) <= 4.5 + 0.75, "within reach of the lever: " + e[0] + " " + e[1] + " " + e[2]);
        // without levers the door is a wall
        PlanSettings off = new PlanSettings();
        assertTrue(solve("no levers", w, 0.5, 0, -5.5, goal, off).status().noRoute());
        // "wired": the lever opens the door, and the next plan goes through it
        io.github.svgbml.minepather.core.plan.Levers.flip(w, first.lever());
        assertEquals("true", w.get(3, 1, 4).prop("powered", "false"));
        assertEquals("true", w.get(0, 1, 5).prop("open", "false"));
        Plan second = solve("through the door", w, e[0], e[1], e[2], goal, s);
        assertEquals(Plan.Status.FOUND, second.status(), second.text());
    }

    @Test
    void leverThatOpensNothingUsefulIsIgnored() {
        PlanSettings s = new PlanSettings();
        s.useLevers = true;
        s.timeBudgetMs = 1000;
        Plan plan = solve("closet", leverRoom(true), 0.5, 0, -5.5, new Goal.Block(0, 0, 9), s);
        assertEquals(Plan.Status.NO_ROUTE, plan.status(), plan.text());
        assertTrue(plan.lever() == null);
    }

    // --- items: eating at 6 food (Planner.toEat)

    /** A 3-block gap along +z: floor up to z 2, landing from z 6; the goal on it at z 9. */
    static World gap3() {
        return new World().fill(-6, -1, -8, 6, -1, 2, "stone").fill(-6, -1, 6, 6, -1, 14, "stone");
    }

    static PlanSettings eating() {
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true;
        s.eat = true;
        return s;
    }

    /**
     * Roadmap 12.2: at 6 food with bread in the hotbar, standing, the first plan stops and eats (Plan.Status.ITEM);
     * after the act the player has 11 food, may sprint, and the next plan sprint-jumps the 3-block gap.
     */
    @Test
    void eatsBeforeASprintJump() {
        World w = gap3();
        Goal.Block g = new Goal.Block(0, 0, 9);
        PlayerSim start = new PlayerSim(w, 0.5, 0, -3.5, 0);
        start.food = 6;
        start.hotbar = Hotbar.of(null, null, null, Hotbar.parse("bread*4"));
        Plan first = new Planner(w, w.bounds(), g, eating(), 20).plan(start.copy());
        assertEquals(Plan.Status.ITEM, first.status(), first.text());
        assertEquals(ItemAct.Kind.EAT, first.item().kind());
        assertEquals(3, first.item().slot());
        assertEquals(32, first.item().ticks());
        assertTrue(first.ticks() <= 10, "only brakes: " + first.ticks());
        PlayerSim p = start.copy();
        for (Inputs in : first.inputs()) p.tick(in);
        p = ItemAct.apply(p, first.item(), null);
        assertEquals(11, p.food);
        assertEquals(3, p.hotbar.get(3).count());
        Plan next = new Planner(w, w.bounds(), g, eating(), 20).plan(p.copy());
        assertEquals(Plan.Status.FOUND, next.status(), next.text());
        assertTrue(next.inputs().stream().anyMatch(in -> in.sprint() && in.jump()), "a sprint jump");
        for (Inputs in : next.inputs()) p.tick(in);
        assertTrue(g.reached(p));
    }

    /** Eating needs safe ground: not mid-jump, and with mobs kept away from, not next to one. */
    @Test
    void eatsOnlyStandingOnSafeGround() {
        World w = gap3();
        Goal.Block g = new Goal.Block(0, 0, 9);
        PlayerSim start = new PlayerSim(w, 0.5, 0, -3.5, 0);
        start.food = 6;
        start.hotbar = Hotbar.of(null, null, null, Hotbar.parse("bread*4"));
        PlayerSim air = start.copy();
        air.tick(Inputs.walk(0).withJump(true));
        for (int k = 0; k < 3; k++) air.tick(Inputs.walk(0));
        assertFalse(air.onGround);
        PlanSettings s = eating();
        s.timeBudgetMs = 500;
        Plan mid = new Planner(w, w.bounds(), g, s, 20).plan(air);
        assertTrue(mid.status() != Plan.Status.ITEM && mid.item() == null, mid.text());
        PlanSettings mobs = eating();
        mobs.timeBudgetMs = 500;
        mobs.avoidMobs = true;
        mobs.mobs = java.util.List.of(new double[]{1.5, 0, -3.5});
        Plan near = new Planner(w, w.bounds(), g, mobs, 20).plan(start.copy());
        assertTrue(near.status() != Plan.Status.ITEM, near.text());
    }

    /** With eat on and nothing to eat, the plan is the one without eat: the hungry way round. */
    @Test
    void withoutFoodItWalks() {
        World w = ground(20).fill(-20, -3, 4, 20, -3, 6, "stone").fill(-20, -2, 4, 20, -1, 6, "air")
                .fill(10, -2, 4, 11, -2, 4, "stone").fill(10, -2, 6, 11, -2, 6, "stone");
        Goal.Block goal = new Goal.Block(0, 0, 10);
        Plan[] plans = new Plan[2];
        for (int k = 0; k < 2; k++) {
            PlayerSim start = new PlayerSim(w, 0.5, 0, 0.5, 0);
            start.food = 6;
            start.hotbar = Hotbar.of(null, Hotbar.parse("stick"));
            PlanSettings s = new PlanSettings();
            s.cpuTimeBudget = true;
            s.timeBudgetMs = 20_000;
            s.eat = k == 1;
            plans[k] = new Planner(w, w.bounds(), goal, s, 20).plan(start);
        }
        assertTrue(plans[0].complete(), plans[0].text());
        assertEquals(plans[0].status(), plans[1].status());
        assertEquals(plans[0].inputs(), plans[1].inputs());
    }

    /** At 7 food the player may sprint: nothing is eaten. */
    @Test
    void fedPlayerDoesntEat() {
        World w = gap3();
        Goal.Block g = new Goal.Block(0, 0, 9);
        PlayerSim start = new PlayerSim(w, 0.5, 0, -3.5, 0);
        start.food = 7;
        start.hotbar = Hotbar.of(Hotbar.parse("bread*4"));
        Plan plan = new Planner(w, w.bounds(), g, eating(), 20).plan(start);
        assertEquals(Plan.Status.FOUND, plan.status(), plan.text());
        assertTrue(plan.item() == null);
        assertTrue(plan.inputs().stream().noneMatch(Inputs::itemTick));
    }

    // --- items: drinking what the route needs (Planner.toDrink)

    /** A floor, and a ledge 2 up across the way at z 3 to 6; the goal on it. Jump boost II rises about 2.5. */
    static World ledge2() {
        return new World().fill(-6, -1, -8, 6, -1, 8, "stone").fill(-3, 0, 3, 3, 1, 6, "stone");
    }

    static PlanSettings drinking() {
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true;
        s.drink = true;
        return s;
    }

    /** The player at (0.5, 0, -1.5) facing the ledge, with {@code potion} in slot 0. */
    static PlayerSim ledgeStart(World w, String potion) {
        PlayerSim p = new PlayerSim(w, 0.5, 0, -1.5, 0);
        p.hotbar = Hotbar.of(Hotbar.parse(potion));
        return p;
    }

    /** Roadmap 12.3: a ledge only jump boost reaches, and the potion: the first plan drinks it, the next one climbs. */
    @Test
    void drinksJumpBoostForAHighLedge() {
        World w = ledge2();
        Goal.Block g = new Goal.Block(0, 2, 4);
        PlayerSim start = ledgeStart(w, "potion:jump_boost:1:1800");
        PlanSettings off = drinking();
        off.drink = false;
        off.timeBudgetMs = 500;
        assertTrue(new Planner(w, w.bounds(), g, off, 20).plan(start.copy()).status().noRoute(), "too high without it");
        Plan first = new Planner(w, w.bounds(), g, drinking(), 20).plan(start.copy());
        assertEquals(Plan.Status.ITEM, first.status(), first.text());
        assertEquals(ItemAct.Kind.DRINK, first.item().kind());
        assertEquals(0, first.item().slot());
        assertEquals(32, first.item().ticks());
        PlayerSim p = start.copy();
        for (Inputs in : first.inputs()) p.tick(in);
        p = ItemAct.apply(p, first.item(), null);
        assertEquals(2, p.jumpBoost);
        assertEquals(1800, p.jumpTicks);
        assertTrue(p.hotbar.isEmpty(), "the potion is drunk");
        Plan next = new Planner(w, w.bounds(), g, drinking(), 20).plan(p.copy());
        assertEquals(Plan.Status.FOUND, next.status(), next.text());
        for (Inputs in : next.inputs()) p.tick(in);
        assertTrue(g.reached(p));
    }

    /**
     * Review Focus 4: a potion whose effect ends one tick before the ledge jump's take-off is not drunk. The effect
     * comes at the end of the drink with its full ticks (PotionItem.finishUsingItem) and counts down at the start of
     * each tick, so with T ticks the last boosted tick is T - 1, counted from the drink's end. A ceiling 2 up over the
     * way keeps every climbing jump to the last block before the ledge, so there is a walk-up first. The shortest
     * potion that is drunk climbs with its take-off on that last boosted tick; one tick shorter, the effect would end
     * before it, and it is not drunk; longer ones are.
     */
    @Test
    void jumpBoostEndingBeforeTheLedgeIsNotDrunk() {
        World w = ledge2().fill(-3, 2, -8, 3, 2, 1, "stone");
        Goal.Block g = new Goal.Block(0, 2, 4);
        PlanSettings s = drinking();
        s.timeBudgetMs = 1000;
        int shortest = -1;
        for (int t = 2; t <= 30 && shortest < 0; t++) {
            Plan p = new Planner(w, w.bounds(), g, s, 20).plan(ledgeStart(w, "potion:jump_boost:1:" + t));
            if (p.status() == Plan.Status.ITEM) shortest = t;
            else assertEquals(Plan.Status.NO_ROUTE, p.status(), t + ": " + p.text());
        }
        assertTrue(shortest > 4, "a walk-up first: " + shortest);
        PlayerSim start = ledgeStart(w, "potion:jump_boost:1:" + shortest);
        Plan first = new Planner(w, w.bounds(), g, s, 20).plan(start.copy());
        assertEquals(ItemAct.Kind.DRINK, first.item().kind());
        PlayerSim p = start.copy();
        for (Inputs in : first.inputs()) p.tick(in);
        p = ItemAct.apply(p, first.item(), null);
        Plan climb = new Planner(w, w.bounds(), g, s, 20).plan(p.copy());
        assertTrue(climb.complete(), climb.text());
        int takeOff = -1;
        for (int k = 0; k < climb.ticks(); k++) {
            double y0 = p.y;
            p.tick(climb.inputs().get(k));
            if (climb.inputs().get(k).jump() && y0 < 0.5 && p.vy > 0.3 && p.y > y0) takeOff = k + 1; // the last jump off the floor
        }
        assertTrue(g.reached(p), "the replay climbs, the effect counting down");
        assertEquals(shortest - 1, takeOff, "the take-off is on the last boosted tick");
        assertEquals(Plan.Status.ITEM, new Planner(w, w.bounds(), g, s, 20).plan(ledgeStart(w, "potion:jump_boost:1:" + (shortest + 2))).status());
    }

    /** Effects drunk already, as strong or stronger: nothing to drink. */
    @Test
    void anActiveEffectIsNotDrunkAgain() {
        World w = ledge2();
        Goal.Block g = new Goal.Block(0, 2, 4);
        PlayerSim start = ledgeStart(w, "potion:jump_boost:1:1800");
        start.jumpBoost = 2;
        start.jumpTicks = 1800;
        Plan plan = new Planner(w, w.bounds(), g, drinking(), 20).plan(start);
        assertEquals(Plan.Status.FOUND, plan.status(), plan.text());
        assertTrue(plan.item() == null);
    }

    /**
     * The drink must make the route a fifth faster, its own 32 ticks counted. Speed speeds up running, not the air of
     * a sprint jump: on a 40-block flat run Speed I cuts the guide's estimate by a sixth (and the plan is no faster),
     * and a 4-block walk saves less than the drink takes, so neither is drunk. Where Speed III opens a 5-block gap
     * that saves a long way round, it is.
     */
    @Test
    void speedIsDrunkOnlyWhenItSavesAFifth() {
        World run = new World().fill(-2, -1, -2, 2, -1, 42, "stone");
        for (int len : new int[]{4, 40}) {
            PlayerSim p = new PlayerSim(run, 0.5, 0, 0.5, 0);
            p.hotbar = Hotbar.of(Hotbar.parse("potion:speed:0:3600"), Hotbar.parse("potion:speed:1:1800"));
            PlanSettings s = drinking();
            s.timeBudgetMs = 4000;
            Plan plan = new Planner(run, run.bounds(), new Goal.Block(0, 0, len), s, 20).plan(p);
            assertEquals(Plan.Status.FOUND, plan.status(), len + ": " + plan.text());
            assertTrue(plan.item() == null, len + " blocks: not drunk");
        }
        // a 5-block gap straight on, or about 80 blocks round by a side path
        World w = new World().fill(-2, -1, -8, 2, -1, 2, "stone").fill(-2, -1, 8, 2, -1, 14, "stone")
                .fill(3, -1, -8, 30, -1, -8, "stone").fill(29, -1, -8, 30, -1, 14, "stone").fill(3, -1, 14, 30, -1, 14, "stone");
        Goal.Block g = new Goal.Block(0, 0, 11);
        PlayerSim p = new PlayerSim(w, 0.5, 0, -4.5, 0);
        p.hotbar = Hotbar.of(Hotbar.parse("potion:speed:2:1800"));
        PlanSettings s = drinking();
        s.timeBudgetMs = 4000;
        Plan first = new Planner(w, w.bounds(), g, s, 20).plan(p.copy());
        assertEquals(Plan.Status.ITEM, first.status(), first.text());
        assertEquals(ItemAct.Kind.DRINK, first.item().kind());
        PlayerSim q = p.copy();
        for (Inputs in : first.inputs()) q.tick(in);
        q = ItemAct.apply(q, first.item(), null);
        assertEquals(3, q.speedEffect);
        Plan next = new Planner(w, w.bounds(), g, s, 20).plan(q.copy());
        assertEquals(Plan.Status.FOUND, next.status(), next.text());
        for (Inputs in : next.inputs()) q.tick(in);
        assertTrue(g.reached(q));
        assertTrue(q.z - p.z < 20 && Math.abs(q.x) < 3, "straight over the gap");
    }
    /**
     * An elytra worn: a jump pressed again in the air starts a glide, in the game and in the physics, so a plan may
     * differ from one without it, but its replay still follows the path it predicted, glides included.
     */
    @Test
    void elytraWornPlanStillReplays() {
        World w = new World().fill(-3, -1, -10, 3, -1, 0, "stone").fill(-3, -1, 4, 3, -1, 14, "stone");
        Goal goal = new Goal.Block(0, 0, 10);
        PlayerSim start = new PlayerSim(w, 0.5, 0, -6.5, 0);
        start.elytra = true;
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true;
        s.timeBudgetMs = 4000;
        Plan plan = new Planner(w, w.bounds(), goal, s, 20).plan(start);
        assertEquals(Plan.Status.FOUND, plan.status(), plan.text());
        PlayerSim p = start.copy();
        int off = plan.predicted().size() - plan.inputs().size();
        for (int i = 0; i < plan.inputs().size(); i++) {
            p.tick(plan.inputs().get(i));
            double[] e = plan.predicted().get(i + off);
            assertEquals(e[0], p.x, 1e-9, "x, tick " + i);
            assertEquals(e[1], p.y, 1e-9, "y, tick " + i);
            assertEquals(e[2], p.z, 1e-9, "z, tick " + i);
        }
        assertTrue(goal.reached(p));
    }

    /** A floor up to z = 0, a ledge 5 up from z = 1 to 3 (the goal on it at z 2), and nothing else. */
    static World windLedge() {
        return new World().fill(-6, -1, -6, 6, -1, 0, "stone").fill(-3, 0, 1, 3, 4, 3, "stone");
    }

    static final Goal.Block WIND_GOAL = new Goal.Block(0, 5, 2);

    static PlanSettings winds() {
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true;
        s.windCharges = true;
        return s;
    }

    /** The player at (0.5, 0, -0.5) facing the ledge on the rules of {@code version}, four wind charges in slot 0. */
    static PlayerSim windStart(World w, String version) {
        PlayerSim p = new PlayerSim(w, 0.5, 0, -0.5, 0);
        p.rules = MoveRules.of(version);
        p.hotbar = Hotbar.of(Hotbar.parse("wind_charge*4"));
        return p;
    }

    /**
     * Roadmap 12.4: a ledge 5 up, which no jump reaches: on 1.21.1 the plan stands, throws a wind charge straight
     * down and steers onto the ledge, spending one; on 1.20.1 there are no wind charges and no route.
     */
    @Test
    void windChargeUpALedge() {
        World w = windLedge();
        PlayerSim start = windStart(w, "1.21.1");
        Plan plan = new Planner(w, w.bounds(), WIND_GOAL, winds(), 20).plan(start.copy());
        assertEquals(Plan.Status.FOUND, plan.status(), plan.text());
        assertTrue(plan.inputs().stream().anyMatch(in -> in.itemTick() && in.useItem() && in.pitch() == 90), "a throw down");
        PlayerSim p = start.copy();
        for (Inputs in : plan.inputs()) p.tick(in);
        assertTrue(WIND_GOAL.reached(p));
        assertEquals(3, p.hotbar.get(0).count());
        PlanSettings old = winds();
        old.timeBudgetMs = 500;
        assertTrue(new Planner(w, w.bounds(), WIND_GOAL, old, 20).plan(windStart(w, "1.20.1")).status().noRoute());
    }

    /**
     * Review Focus 3: a plan made in mid-launch, rising a block a tick after the knock (as after a setback during the
     * wait), steers onto the ledge.
     */
    @Test
    void plansOnFromMidLaunch() {
        World w = windLedge();
        PlayerSim p = windStart(w, "1.21.1");
        p.tick(Inputs.aim(0, 0, 90));
        p.tick(Inputs.use(0, 0, 90));
        p.tick(Inputs.none(0));
        p.tick(Inputs.none(0));
        assertTrue(p.vy > 0.8 && !p.onGround, "rising: " + p.vy);
        Plan plan = new Planner(w, w.bounds(), WIND_GOAL, winds(), 20).plan(p.copy());
        assertEquals(Plan.Status.FOUND, plan.status(), plan.text());
        for (Inputs in : plan.inputs()) p.tick(in);
        assertTrue(WIND_GOAL.reached(p));
        assertEquals(3, p.hotbar.get(0).count(), "no second charge");
    }

    /** Under a ceiling 3 up there is no room for a launch: no throw, and no way up. */
    @Test
    void noWindChargeWithoutRoom() {
        World w = windLedge().fill(-6, 3, -6, 6, 3, 0, "stone");
        PlanSettings s = winds();
        s.timeBudgetMs = 500;
        Plan plan = new Planner(w, w.bounds(), WIND_GOAL, s, 20).plan(windStart(w, "1.21.1"));
        assertTrue(plan.status().noRoute(), plan.text());
        assertFalse(plan.inputs().stream().anyMatch(in -> in.itemTick() && in.useItem()), "no throw");
    }

    /**
     * A stone basin with water 1 deep at y 0 (x -1..1, z -3..-1; its rim 1 up all round, to z 0), nothing for 8 blocks,
     * then a ledge from z 9 to 30 whose top is 2 up (the goal on it at z 26): a riptide III carries 22 to 28 blocks. Over dry stone instead of water: {@code dry}.
     */
    static World riptideGap(boolean dry) {
        World w = new World().fill(-2, -1, -4, 2, 0, 0, "stone").fill(-1, 0, -3, 1, 0, -1, dry ? "air" : "water")
                .fill(-2, 0, 9, 2, 1, 30, "stone");
        return w;
    }

    static final Goal.Block RIPTIDE_GOAL = new Goal.Block(0, 2, 26);

    static PlanSettings riptides() {
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true;
        s.riptide = true;
        return s;
    }

    /** The player standing in the pool at (0.5, 0, -1.5) facing the ledge, a Riptide III trident in slot 0. */
    static PlayerSim riptideStart(World w) {
        PlayerSim p = new PlayerSim(w, 0.5, 0, -1.5, 0);
        p.hotbar = Hotbar.of(Hotbar.parse("trident:riptide:3"));
        p.tick(Inputs.none(0));
        return p;
    }

    /**
     * Roadmap 12.5: no jump crosses 8 blocks onto a ledge 2 up; from the pool a Riptide III trident held 10 ticks and
     * let go does, with one release.
     */
    @Test
    void riptideAcrossAGap() {
        World w = riptideGap(false);
        PlayerSim start = riptideStart(w);
        Plan plan = new Planner(w, w.bounds(), RIPTIDE_GOAL, riptides(), 20).plan(start.copy());
        assertEquals(Plan.Status.FOUND, plan.status(), plan.text());
        PlayerSim p = start.copy();
        int releases = 0;
        for (Inputs in : plan.inputs()) {
            int spin = p.spinTicks;
            p.tick(in);
            if (p.spinTicks == 20 && spin != 20) releases++;
        }
        assertEquals(1, releases, "one release");
        assertTrue(RIPTIDE_GOAL.reached(p));
        assertEquals(0, p.failedUses);
    }

    /** The same gap from a dry basin: the trident does nothing out of water and rain, and there is no route. */
    @Test
    void noRiptideOnDryLand() {
        World w = riptideGap(true);
        PlanSettings s = riptides();
        s.timeBudgetMs = 500;
        Plan plan = new Planner(w, w.bounds(), RIPTIDE_GOAL, s, 20).plan(riptideStart(w));
        assertTrue(plan.status().noRoute(), plan.text());
        assertFalse(plan.inputs().stream().anyMatch(in -> in.itemTick() && in.useItem()), "no riptide");
    }

    /**
     * A ledge from z -4 to 0 (top at 0), then a drop of {@code drop} onto a floor of {@code floor} from z 1 to 12; the
     * goal on the floor at z 8. Nothing else leads down.
     */
    static World bucketDrop(int drop, String floor) {
        return new World().fill(-3, -1, -4, 3, -1, 0, "stone").fill(-3, -1 - drop, 1, 3, -1 - drop, 12, floor);
    }

    static PlanSettings buckets() {
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true;
        s.bucket = true;
        s.timeBudgetMs = 2000;
        return s;
    }

    /** Standing on the ledge at (0.5, 0, -2.5) facing the drop, a water bucket in slot 0, full health. */
    static PlayerSim bucketStart(World w) {
        PlayerSim p = new PlayerSim(w, 0.5, 0, -2.5, 0);
        p.hotbar = Hotbar.of(Hotbar.parse("water_bucket"));
        return p;
    }

    /**
     * Roadmap 12.6: a 30-block drop is the only way down. With the bucket on, the plan walks off, places water in
     * reach just before the landing and ends with picking it up (ITEM / PICK_UP); the replay lands with no damage, the
     * pick-up fills the bucket again, and the next plan reaches the goal. With the bucket off there is no route.
     */
    @Test
    void bucketLandingTakesABigDrop() {
        World w = bucketDrop(30, "stone");
        Goal.Block g = new Goal.Block(0, -30, 8);
        PlayerSim start = bucketStart(w);
        Plan plan = new Planner(w, w.bounds(), g, buckets(), 20).plan(start.copy());
        assertEquals(Plan.Status.ITEM, plan.status(), plan.text());
        assertEquals(ItemAct.Kind.PICK_UP, plan.item().kind());
        PlayerSim p = start.copy();
        for (Inputs in : plan.inputs()) p.tick(in);
        assertEquals(0, p.totalFallDamage);
        assertEquals(0, p.failedUses);
        assertArrayEquals(plan.item().cell(), p.placedWater);
        for (Inputs in : plan.item().inputs()) p.tick(in);
        assertNull(p.placedWater);
        assertEquals(Hotbar.Kind.WATER_BUCKET, p.hotbar.get(0).kind());
        for (int k = 0; k < 10; k++) p.tick(Inputs.none(p.yaw));
        Plan next = new Planner(w, w.bounds(), g, buckets(), 20).plan(p.copy());
        assertEquals(Plan.Status.FOUND, next.status(), next.text());
        for (Inputs in : next.inputs()) p.tick(in);
        assertTrue(g.reached(p));
        assertEquals(0, p.totalFallDamage);
        PlanSettings off = buckets();
        off.bucket = false;
        off.timeBudgetMs = 500;
        Plan refused = new Planner(w, w.bounds(), g, off, 20).plan(bucketStart(w));
        assertTrue(refused.status().noRoute(), refused.text());
    }

    /** A 3-block drop hurts nobody: no bucket. */
    @Test
    void bucketIsNotUsedOnASafeDrop() {
        World w = bucketDrop(3, "stone");
        Goal.Block g = new Goal.Block(0, -3, 8);
        Plan plan = new Planner(w, w.bounds(), g, buckets(), 20).plan(bucketStart(w));
        assertEquals(Plan.Status.FOUND, plan.status(), plan.text());
        assertFalse(plan.inputs().stream().anyMatch(Inputs::itemTick), "no bucket");
    }

    /** Water doesn't go on a slab (it takes it in): the 30-block drop onto slabs is refused. */
    @Test
    void noBucketOntoSlabs() {
        World w = bucketDrop(30, "stone_slab");
        Goal g = new Goal.Block(0, -31, 8);
        PlanSettings s = buckets();
        s.timeBudgetMs = 500;
        Plan plan = new Planner(w, w.bounds(), g, s, 20).plan(bucketStart(w));
        assertTrue(plan.status().noRoute(), plan.text());
    }

    /** A platform from z -3 to 0, nothing for {@code gap} blocks, then an island level with it, 7 long; the goal 3 onto it. */
    static World pearlIsland(int gap) {
        return new World().fill(-3, -1, -3, 3, -1, 0, "stone").fill(-3, -1, gap + 1, 3, -1, gap + 7, "stone");
    }

    static PlanSettings pearls() {
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true;
        s.pearls = true;
        s.timeBudgetMs = 3000;
        return s;
    }

    /** Standing on the platform at (0.5, 0, -1.5) facing the island, four ender pearls in slot 0. */
    static PlayerSim pearlStart(World w) {
        PlayerSim p = new PlayerSim(w, 0.5, 0, -1.5, 0);
        p.hotbar = Hotbar.of(Hotbar.parse("ender_pearl*4"));
        return p;
    }

    /**
     * Roadmap 12.7: an island 20 blocks over the void, level with you, health 20: the plan aims and ends with a pearl
     * (ITEM / PEARL); with each corner of the spread the throw lands you on the island, and the next plan reaches the
     * goal.
     */
    @Test
    void pearlToAnIsland() {
        World w = pearlIsland(20);
        Goal.Block g = new Goal.Block(0, 0, 24);
        PlayerSim start = pearlStart(w);
        Plan plan = new Planner(w, w.bounds(), g, pearls(), 20).plan(start.copy());
        assertEquals(Plan.Status.ITEM, plan.status(), plan.text());
        assertEquals(ItemAct.Kind.PEARL, plan.item().kind());
        PlayerSim p = start.copy();
        for (Inputs in : plan.inputs()) p.tick(in);
        for (double[] spread : io.github.svgbml.minepather.core.physics.Pearl.spreadCorners(p.rules)) {
            PlayerSim q = ItemAct.apply(p, plan.item(), spread);
            for (int k = 0; k < 20; k++) q.tick(Inputs.none(q.yaw));
            assertTrue(q.onGround && q.z > 21 && Math.abs(q.y) < 1e-6, "on the island: " + q.x + " " + q.y + " " + q.z);
            assertEquals(5, q.totalFallDamage);
            assertEquals(3, q.hotbar.get(0).count());
            Plan next = new Planner(w, w.bounds(), g, pearls(), 20).plan(q.copy());
            assertEquals(Plan.Status.FOUND, next.status(), next.text());
        }
    }

    /** At 7 health (half-hearts) a pearl's 5 is too dear: no route. */
    @Test
    void noPearlAtLowHealth() {
        World w = pearlIsland(20);
        PlanSettings s = pearls();
        s.timeBudgetMs = 500;
        Plan plan = new Planner(w, w.bounds(), new Goal.Block(0, 0, 24), s, 7).plan(pearlStart(w));
        assertTrue(plan.status().noRoute(), plan.text());
    }

    /** Where a jump connects (a 3-block gap) no pearl is thrown. */
    @Test
    void noPearlWhenAJumpConnects() {
        World w = pearlIsland(3);
        Plan plan = new Planner(w, w.bounds(), new Goal.Block(0, 0, 7), pearls(), 20).plan(pearlStart(w));
        assertEquals(Plan.Status.FOUND, plan.status(), plan.text());
        assertTrue(plan.item() == null && plan.inputs().stream().noneMatch(Inputs::itemTick), "no pearl");
    }
}
