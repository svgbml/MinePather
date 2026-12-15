package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Hotbar;
import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.MoveRules;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Pieces of the Planner: the merge key, the hardness of a jump, a start in a hazard. */
class PlannerPartsTest {
    static final int[] BOUNDS = {-40, -8, -40, 40, 8, 40};

    static World floor() {
        return new World().fill(-40, -1, -40, 40, -1, 40, "stone");
    }

    static Planner planner(World w, PlanSettings s) {
        return new Planner(w, BOUNDS, new Goal.Block(30, 0, 0), s, 20);
    }

    /** Two states the old hashed key (factor 31) put in one cell: 1 up and 31 on in -z, a quarter up and 7.75 on. */
    @Test
    void positionsTheOldHashMixedUpGetTheirOwnCells() {
        World w = floor();
        Planner pl = planner(w, new PlanSettings());
        // all in the air, at rest: only the position differs
        PlayerSim a = new PlayerSim(w, 0.5, 4, 0.5, 0);
        assertNotEquals(pl.cell(a), pl.cell(new PlayerSim(w, 0.5, 5, 0.5 - 31, 0)));
        assertNotEquals(pl.cell(a), pl.cell(new PlayerSim(w, 0.5, 4.25, 0.5 - 7.75, 0)));
        assertEquals(pl.cell(a), pl.cell(new PlayerSim(w, 0.6, 4.1, 0.7, 0)), "the same quarter block");
    }

    /** Hardness is indexed by the tick a jump lands on, 12 for a flat one, as the guide charges it. */
    @Test
    void aFlatJumpIsChargedAsLandingOnTheTwelfthTick() {
        World w = floor();
        PlanSettings s = new PlanSettings();
        s.difficulty = 0;
        Planner.Jumps j = planner(w, s).new Jumps();
        PlayerSim p = new PlayerSim(w, -30.5, 0, 0.5, -90);
        for (int k = 0; k < 5; k++) p.tick(Inputs.none(-90));
        Inputs run = Inputs.sprint(-90);
        for (int k = 0; k < 20; k++) {
            boolean was = p.onGround;
            double bx = p.x, bz = p.z;
            p.tick(run);
            j.after(was, bx, bz, p);
        }
        assertEquals(0, j.units, "running is no jump");
        double tx = p.x, tz = p.z;
        int air = 0;
        Inputs in = run.withJump(true);
        do {
            boolean was = p.onGround;
            double bx = p.x, bz = p.z;
            p.tick(in);
            j.after(was, bx, bz, p);
            in = run;
            air++;
        } while (!p.onGround && air < 40);
        assertEquals(12, air, "a flat jump lands on its 12th tick");
        double travel = Math.hypot(p.x - tx, p.z - tz);
        assertTrue(Hardness.jump(travel, 12) > 0, "a running jump of " + travel + " is not an easy one");
        assertEquals(Hardness.jump(travel, 12) + Hardness.landing(w, p, p.x - tx, p.z - tz), j.units, 1e-9);
    }

    /**
     * Standing in a berry bush at the start: the physics' hazard flag is already on, and stays on; still the player
     * may walk out of it (avoidHazards is about going in).
     */
    @Test
    void aStartInABerryBushWalksOut() {
        World w = floor().set(0, 0, 0, "sweet_berry_bush[age=3]");
        PlayerSim start = new PlayerSim(w, 0.5, 0, 0.5, 0);
        for (int k = 0; k < 5; k++) start.tick(Inputs.none(0));
        assertTrue(start.hazard, "in the bush");
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true;
        Goal.Block g = new Goal.Block(6, 0, 0);
        Plan plan = new Planner(w, BOUNDS, g, s, 20).plan(start);
        assertTrue(plan.complete(), plan.text());
        PlayerSim p = start.copy();
        for (Inputs in : plan.inputs()) p.tick(in);
        assertTrue(g.reached(p));
    }

    /**
     * A goal in a room with no way in, inside the box: the guide leads to the floors nearest it (the rough map found
     * it cut off). The plan ends where that way ends, instead of searching on round there until its time is up.
     */
    @Test
    void aPlanToAGoalNothingConnectsToEndsWhereTheGuideDoes() {
        World w = new World().fill(-60, 0, -60, 60, 0, 60, "stone");
        w.fill(10, 1, 10, 16, 5, 16, "stone");
        w.fill(11, 1, 11, 15, 3, 15, "air");
        Goal.Block g = new Goal.Block(13, 1, 13);
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true;
        PlayerSim p = new PlayerSim(w, -10.5, 1, -10.5, 0);
        int[] mb = w.bounds();
        s.guides = new GuideCache();
        s.coarse = s.guides.coarse(w, mb, p, g, s.maxSafeDrop(20));
        assertTrue(s.coarse.approaches());
        Plan plan = new Planner(w, PlanArea.box(mb, p, g, 48, s.coarse), g, s, 20).plan(p);
        assertEquals(Plan.Status.PARTIAL_NEAR_GOAL, plan.status());
        double[] e = plan.predicted().get(plan.ticks() - 1);
        assertTrue(Math.hypot(e[0] - 13.5, e[2] - 13.5) < 6, "ends by the room: " + e[0] + " " + e[2]);
    }

    /**
     * The physics swims: a plan through deep water may hold sprint under water, and where it does the replay swims
     * (in the 0.6-high pose) and still reaches the goal. Before sprint swimming the key was taken off under water.
     */
    @Test
    void sprintKeyInWaterSwims() {
        World w = floor().fill(3, -4, -40, 9, -4, 40, "stone").fill(3, -3, -40, 9, -1, 40, "water");
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true;
        PlayerSim start = new PlayerSim(w, 0.5, 0, 0.5, 0);
        Goal.Block g = new Goal.Block(12, 0, 0);
        Plan plan = new Planner(w, BOUNDS, g, s, 20).plan(start);
        assertTrue(plan.complete(), plan.text());
        PlayerSim p = start.copy();
        boolean wet = false, swam = false;
        for (Inputs in : plan.inputs()) {
            wet |= p.inWater;
            p.tick(in);
            swam |= p.swimming;
            if (p.swimming) assertEquals(PlayerSim.Pose.SWIMMING, p.pose);
        }
        assertTrue(wet, "the plan went through the water");
        assertTrue(swam, "and swam");
        assertTrue(g.reached(p));
    }

    /**
     * The moves of a node simulated on more than one core give the same plan as on one: the children are offered in
     * move order whatever thread made them. With time to spare, so the deadline never cuts a search short.
     */
    @Test
    void threadsGiveTheSamePlan() {
        int nodes = 0;
        for (String name : new String[]{"neo-chain", "house-to-roof", "pillar-line"}) {
            HardRoutes.Scenario sc = HardRoutes.named(name);
            Plan[] plans = new Plan[2];
            int[] threads = {1, 3};
            for (int k = 0; k < 2; k++) {
                World w = sc.world().get();
                PlayerSim p = sc.player(w);
                PlanSettings s = sc.settings();
                s.timeBudgetMs = 60_000;
                s.cpuTimeBudget = false;
                s.threads = threads[k];
                plans[k] = new Planner(w, RouteRunner.area(w.bounds(), p, sc.goal(), 48), sc.goal(), s, 20).plan(p);
            }
            Plan one = plans[0], three = plans[1];
            assertEquals(one.status(), three.status(), name);
            assertEquals(one.nodesExpanded(), three.nodesExpanded(), name);
            assertEquals(one.inputs(), three.inputs(), name);
            assertEquals(one.predicted().size(), three.predicted().size(), name);
            for (int i = 0; i < one.predicted().size(); i++)
                assertArrayEquals(one.predicted().get(i), three.predicted().get(i), name + " tick " + i);
            nodes += one.nodesExpanded();
        }
        assertTrue(nodes > 100, "searches worth splitting: " + nodes + " nodes");
        assertTrue(Thread.getAllStackTraces().keySet().stream().anyMatch(t -> t.getName().startsWith("MinePather sim")),
                "the moves were shared out");
    }

    /**
     * The move log notes every simulated move, and marks those on the plan's path: played one after another from the
     * start, they end where the plan ends. Logging changes nothing: the plan is the same with the log and without.
     * The triple neo takes an edge hop, whose jump jam is simulated with it.
     */
    @Test
    void moveLogMarksThePath() {
        for (String name : new String[]{"neo-chain", "triple-neo"}) {
            HardRoutes.Scenario sc = HardRoutes.named(name);
            Plan[] plans = new Plan[2];
            MoveLog log = new MoveLog();
            for (int k = 0; k < 2; k++) {
                World w = sc.world().get();
                PlayerSim p = sc.player(w);
                PlanSettings s = sc.settings();
                s.timeBudgetMs = 60_000;
                if (k == 1) s.moveLog = log;
                plans[k] = new Planner(w, RouteRunner.area(w.bounds(), p, sc.goal(), 48), sc.goal(), s, 20).plan(p);
            }
            Plan without = plans[0], with = plans[1];
            assertTrue(with.complete(), name + ": " + with.text());
            assertEquals(without.status(), with.status(), name);
            assertEquals(without.nodesExpanded(), with.nodesExpanded(), name);
            assertEquals(without.inputs(), with.inputs(), name);
            assertEquals(1, log.searches(), name);
            java.util.List<MoveLog.Row> rows = log.rows();
            assertTrue(rows.size() > with.nodesExpanded(), name + ": " + rows.size() + " moves for " + with.nodesExpanded() + " nodes");
            java.util.List<Inputs> path = new java.util.ArrayList<>();
            int marked = 0;
            for (MoveLog.Row r : rows) {
                assertEquals(MoveLog.FEATURES.size(), r.features.length);
                if (!r.onPath) continue;
                assertFalse(r.failed);
                assertEquals(r.ticks, r.steps.size());
                path.addAll(r.steps);
                marked++;
            }
            assertTrue(marked > 1, name + ": " + marked + " moves on the path");
            assertEquals(with.inputs(), path, name);
            World w = sc.world().get();
            PlayerSim p = sc.player(w);
            for (Inputs in : path) p.tick(in);
            double[] end = with.predicted().get(with.predicted().size() - 1);
            assertArrayEquals(end, new double[]{p.x, p.y, p.z}, 1e-9, name);
            assertTrue(sc.goal().reached(p), name);
            if (name.equals("triple-neo"))
                assertTrue(rows.stream().anyMatch(r -> r.onPath && r.kind == MoveLog.Kind.EDGE_HOP), "the edge hop is on the path");
        }
    }

    /** A worker's exception is thrown again on the planning thread, and the crew goes on working after it. */
    @Test
    void aWorkersExceptionIsThrownOnThePlanner() {
        Planner.Crew crew = Planner.Crew.take(2);
        assertNotNull(crew);
        try {
            IllegalStateException e = assertThrows(IllegalStateException.class, () -> crew.run(40, 2, i -> {
                try {
                    Thread.sleep(1);
                } catch (InterruptedException x) {
                    throw new AssertionError(x);
                }
                if (Thread.currentThread().getName().startsWith("MinePather sim")) throw new IllegalStateException("job " + i);
            }));
            assertTrue(e.getMessage().startsWith("job "));
            int[] ran = new int[10];
            crew.run(ran.length, 2, i -> ran[i] = i + 1);
            for (int i = 0; i < ran.length; i++) assertEquals(i + 1, ran[i]);
        } finally {
            crew.release();
        }
    }

    /**
     * A move whose ticks use an item needs it (Review Focus 6): apply drops a move whose ticks raise the physics'
     * failed uses, so an empty slot or an item that does nothing there is never planned on. Here a run that eats on
     * the way: kept with bread in the slot and room to eat, dropped without it or with a stick.
     */
    @Test
    void anItemMoveNeedsTheItem() {
        World w = floor();
        Planner pl = planner(w, new PlanSettings());
        java.util.List<Inputs> eatOnTheRun = new java.util.ArrayList<>();
        for (int k = 0; k < 6; k++) eatOnTheRun.add(Inputs.walk(-90));
        for (int k = 0; k < 6; k++) eatOnTheRun.add(Inputs.walk(-90).withUse(true).withSlot(0));
        PlayerSim start = new PlayerSim(w, 0.5, 0, 0.5, -90);
        start.food = 10;
        assertNull(pl.tryScript(start, eatOnTheRun), "an empty hotbar");
        start.hotbar = Hotbar.of(Hotbar.parse("bread"));
        PlayerSim kept = pl.tryScript(start, eatOnTheRun);
        assertNotNull(kept, "bread, and room to eat");
        assertEquals(0, kept.using, "still eating where the move ends");
        assertEquals(-1, start.using, "the start is not changed");
        start.hotbar = Hotbar.of(Hotbar.parse("stick"));
        assertNull(pl.tryScript(start, eatOnTheRun), "a stick does nothing");
        // the same run without a slot (a plain use, as before items) is kept with any hotbar
        java.util.List<Inputs> plain = eatOnTheRun.stream().map(in -> in.withSlot(-1)).toList();
        assertNotNull(pl.tryScript(start, plain));
    }

    /** A player at (0.5, 0, 0.5) on the rules of {@code version}, with four wind charges in slot 0. */
    static PlayerSim windStart(World w, String version) {
        PlayerSim p = new PlayerSim(w, 0.5, 0, 0.5, 0);
        p.rules = MoveRules.of(version);
        p.hotbar = Hotbar.of(Hotbar.parse("wind_charge*4"));
        return p;
    }

    /**
     * Roadmap 12.4: a ledge 5 up and 1 out, over a jump's reach: with launches the guide counts a wind charge's climb
     * onto it from the start, and says the step needs the launch; without, it has no way up.
     */
    @Test
    void guideCountsAWindChargeClimb() {
        World w = floor().fill(-3, 0, 1, 3, 4, 3, "stone");
        Goal.Block g = new Goal.Block(0, 5, 2);
        PlayerSim start = windStart(w, "1.21.1");
        PlanSettings s = new PlanSettings();
        s.windCharges = true;
        Launches l = Launches.of(start, s);
        assertNotNull(l);
        assertNull(Launches.of(start, new PlanSettings()), "the flag off");
        assertNull(Launches.of(windStart(w, "1.20.1"), s), "no wind charges before 1.21");
        PlayerSim empty = windStart(w, "1.21.1");
        empty.hotbar = Hotbar.EMPTY;
        assertNull(Launches.of(empty, s), "none in the hotbar");
        assertEquals(Double.POSITIVE_INFINITY, new GuideMap(w, BOUNDS, GuideParams.of(g, 3, java.util.Set.of())).h(start));
        GuideMap on = new GuideMap(w, BOUNDS, GuideParams.of(g, 3, java.util.Set.of()).withLaunches(l));
        assertTrue(on.h(start) < Double.POSITIVE_INFINITY);
        int[] n = on.launchNext(start);
        assertNotNull(n);
        assertEquals(5, n[1]);
        assertTrue(n[2] >= 1 && n[2] <= 3, "onto the ledge: z " + n[2]);
        assertEquals(Launches.GROUND, n[3]);
    }

    /** A launch reaches less far the higher it lands, and nowhere above its apex. */
    @Test
    void launchReachFallsWithHeight() {
        PlanSettings s = new PlanSettings();
        s.windCharges = true;
        Launches l = Launches.of(windStart(floor(), "1.21.1"), s);
        Launches.Kind k = l.wind();
        assertEquals(6.08, k.apex(), 0.05);
        assertTrue(l.reach(k, 0) >= l.reach(k, 3) && l.reach(k, 3) >= l.reach(k, 5), "falls with height");
        assertTrue(l.reach(k, 5) > 2, "5 up still lands 2 out: " + l.reach(k, 5));
        assertTrue(l.reach(k, 6.5) < 0, "above the apex");
        assertSame(l, Launches.of(windStart(floor(), "1.21.1"), s), "made once per rules and effects");
    }

    /** As PlannerTest.riptideGap: a pool 1 deep in a basin up to z 0, a gap of 8, a ledge 2 up from z 9 to 30. */
    static World riptideGap(boolean dry) {
        return new World().fill(-2, -1, -4, 2, 0, 0, "stone").fill(-1, 0, -3, 1, 0, -1, dry ? "air" : "water")
                .fill(-2, 0, 9, 2, 1, 30, "stone");
    }

    /** Standing in the pool at (0.5, 0, -1.5), a Riptide III trident in slot 0. */
    static PlayerSim riptideStart(World w) {
        PlayerSim p = new PlayerSim(w, 0.5, 0, -1.5, 0);
        p.hotbar = Hotbar.of(Hotbar.parse("trident:riptide:3"));
        p.tick(Inputs.none(0));
        return p;
    }

    /**
     * Roadmap 12.5: a riptide's launch from a pool 1 deep carries across a gap of 8 onto a ledge 2 up: the guide counts
     * it from the pool, and says the step needs it; a dry basin has none, and rain over it gives one back.
     */
    @Test
    void guideCountsARiptide() {
        World w = riptideGap(false);
        Goal.Block g = new Goal.Block(0, 2, 26);
        PlayerSim start = riptideStart(w);
        PlanSettings s = new PlanSettings();
        s.riptide = true;
        Launches l = Launches.of(start, s);
        assertNotNull(l);
        assertNull(l.wind());
        assertEquals(2, l.count(), "from water and from rain");
        assertTrue(l.far() > 10, "far: " + l.far());
        int[] bounds = {-6, -4, -6, 6, 8, 14};
        assertEquals(Double.POSITIVE_INFINITY, new GuideMap(w, bounds, GuideParams.of(g, 3, java.util.Set.of())).h(start));
        GuideMap on = new GuideMap(w, bounds, GuideParams.of(g, 3, java.util.Set.of()).withLaunches(l));
        assertTrue(on.h(start) < Double.POSITIVE_INFINITY);
        int[] n = on.launchNext(start);
        assertNotNull(n, "the step from the pool is the riptide");
        assertEquals(Launches.WATER, n[3]);
        World dry = riptideGap(true);
        PlayerSim drySt = riptideStart(dry);
        assertEquals(Double.POSITIVE_INFINITY, new GuideMap(dry, bounds, GuideParams.of(g, 3, java.util.Set.of()).withLaunches(l)).h(drySt));
        for (int x = -1; x <= 1; x++)
            for (int z = -3; z <= -1; z++) dry.rainFrom(x, z, 0);
        GuideMap rain = new GuideMap(dry, bounds, GuideParams.of(g, 3, java.util.Set.of()).withLaunches(l));
        assertTrue(rain.h(drySt) < Double.POSITIVE_INFINITY, "in the rain");
        assertEquals(Launches.RAIN, rain.launchNext(drySt)[3]);
    }
}
