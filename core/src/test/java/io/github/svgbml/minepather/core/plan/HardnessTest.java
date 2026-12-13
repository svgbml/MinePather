package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HardnessTest {
    /**
     * A run-up, then a 4-block gap to the goal's platform over the void; or round by a bridge that bends out to the
     * side, about eight blocks further and no jump at all.
     */
    static World gapOrBridge() {
        return new World()
                .fill(-8, -1, 0, 2, -1, 2, "stone")     // run-up
                .fill(7, -1, 0, 9, -1, 2, "stone")      // goal platform, 4 blocks of gap
                .fill(2, -1, 3, 2, -1, 5, "stone")      // the bridge out
                .fill(2, -1, 5, 7, -1, 5, "stone")      // across
                .fill(7, -1, 3, 7, -1, 5, "stone");     // and back in
    }

    static Plan plan(World w, int difficulty) {
        PlanSettings s = new PlanSettings();
        s.difficulty = difficulty;
        s.cpuTimeBudget = true;
        s.timeBudgetMs = 3000;
        PlayerSim start = new PlayerSim(w, -6.5, 0, 1.5, -90);
        Goal goal = new Goal(8, 0, 1);
        int[] b = {-12, -8, -4, 13, 6, 9};
        Plan plan = new Planner(w, b, goal, s, 20).plan(start);
        assertTrue(plan.complete(), plan.status());
        PlayerSim p = start.copy();
        for (Inputs in : plan.inputs()) p.tick(in);
        assertTrue(goal.reached(p), "the replay ends at " + p.x + " " + p.y + " " + p.z);
        return plan;
    }

    static boolean viaBridge(Plan plan) {
        for (double[] q : plan.predicted()) if (q[2] > 4) return true;
        return false;
    }

    @Test
    void atTheTopTheGapIsJumped() {
        assertTrue(!viaBridge(plan(gapOrBridge(), PlanSettings.MAX_DIFFICULTY)));
    }

    @Test
    void atTheBottomTheBridgeIsTaken() {
        assertTrue(viaBridge(plan(gapOrBridge(), 0)));
    }

    @Test
    void jumpsGetHarderTowardsTheLimit() {
        assertEquals(0, Hardness.jump(2.0, 12));
        assertTrue(Hardness.jump(3.5, 12) > 0);
        assertTrue(Hardness.jump(4.3, 12) > 0.9);
        // the same distance is harder onto a higher landing (less time in the air)
        assertTrue(Hardness.jump(3.0, 9) > Hardness.jump(3.0, 12));
    }

    @Test
    void aLandingInTheMiddleOfAFloorIsEasyAndOnAnIronBarOrTheEdgeIsNot() {
        World w = new World().fill(-3, -1, -3, 3, -1, 3, "stone").set(10, -1, 0, "iron_bars");
        assertEquals(0, Hardness.landing(w, new PlayerSim(w, 0.5, 0, 0.5, 0), 1, 0));
        PlayerSim bar = new PlayerSim(w, 10.5, 0, 0.5, 0);
        assertEquals(1, Hardness.landing(w, bar, 1, 0), 1e-9);
        // right at the far edge of the floor: no room forward, plenty back and to the sides
        PlayerSim edge = new PlayerSim(w, 4.2, 0, 0.5, 0);
        assertEquals(0.5, Hardness.landing(w, edge, 1, 0), 1e-9);
    }

    /**
     * Rated by the gap crossed: the measured slack of docs/JUMP_DIFFICULTY.md has 1- to 3-block gaps easy on flat
     * ground (100%), a 4-block gap at the limit (22%), 3 blocks up one hard (33 to 44%), 5 down two at the limit.
     * A gap of g blocks leaves g - 0.6 with nothing under the feet (the body is 0.6 wide). Air ticks: 12 flat, 10 up
     * one, 16 down two.
     */
    @Test
    void aJumpIsRatedByTheGapItCrosses() {
        assertEquals(0, Hardness.gap(0, 12), "no gap: a jump along the floor");
        assertEquals(0, Hardness.gap(0.4, 12), "1-block gap");
        assertEquals(0, Hardness.gap(1.4, 12), "2-block gap");
        assertTrue(Hardness.gap(2.4, 12) < 0.3, "3-block gap");
        assertTrue(Hardness.gap(3.4, 12) > 0.9, "4-block gap");
        assertTrue(Hardness.gap(2.4, 10) > 0.4, "3 blocks up one");
        assertTrue(Hardness.gap(4.4, 16) > 0.75, "5 blocks down two");
        assertTrue(Hardness.gap(1.4, 10) < Hardness.gap(2.4, 10));
    }

    @Test
    void theSpanIsTheLongestStretchWithNothingUnder() {
        // floor up to x 1, a gap to x 3.6, floor again: from 0.5 to 4.2 the open stretch is 2.6
        Hardness.Unsupported open = (x, z) -> x > 1 && x < 3.6;
        assertEquals(2.6, Hardness.span(0.5, 0, 4.2, 0, open), 0.06);
        assertEquals(0, Hardness.span(0.5, 0, 0.9, 0, open));
        // two gaps: the longer counts
        Hardness.Unsupported two = (x, z) -> (x > 1 && x < 2) || (x > 3 && x < 6);
        assertEquals(3, Hardness.span(0, 0, 7, 0, two), 0.06);
    }
}
