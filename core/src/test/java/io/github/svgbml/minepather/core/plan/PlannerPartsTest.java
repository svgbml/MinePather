package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Inputs;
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
        return new Planner(w, BOUNDS, new Goal(30, 0, 0), s, 20);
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
        Goal g = new Goal(6, 0, 0);
        Plan plan = new Planner(w, BOUNDS, g, s, 20).plan(start);
        assertTrue(plan.complete(), plan.status());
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
        Goal g = new Goal(13, 1, 13);
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true;
        PlayerSim p = new PlayerSim(w, -10.5, 1, -10.5, 0);
        int[] mb = w.bounds();
        s.guides = new GuideCache();
        s.coarse = s.guides.coarse(w, mb, p, g, s.maxSafeDrop(20));
        assertTrue(s.coarse.approaches());
        Plan plan = new Planner(w, PlanArea.box(mb, p, g, 48, s.coarse), g, s, 20).plan(p);
        assertEquals("partial (near a goal nothing connects to)", plan.status());
        double[] e = plan.predicted().get(plan.ticks() - 1);
        assertTrue(Math.hypot(e[0] - 13.5, e[2] - 13.5) < 6, "ends by the room: " + e[0] + " " + e[2]);
    }

    /** The physics has no swimming: a plan through deep water never holds sprint under water. */
    @Test
    void noSprintKeyInWater() {
        World w = floor().fill(3, -4, -40, 9, -4, 40, "stone").fill(3, -3, -40, 9, -1, 40, "water");
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true;
        PlayerSim start = new PlayerSim(w, 0.5, 0, 0.5, 0);
        Goal g = new Goal(12, 0, 0);
        Plan plan = new Planner(w, BOUNDS, g, s, 20).plan(start);
        assertTrue(plan.complete(), plan.status());
        PlayerSim p = start.copy();
        boolean wet = false;
        for (Inputs in : plan.inputs()) {
            wet |= p.inWater;
            if (p.underWater) assertFalse(in.sprint(), "sprint held under water at " + p.x + " " + p.y);
            p.tick(in);
        }
        assertTrue(wet, "the plan went through the water");
        assertTrue(g.reached(p));
    }
}
