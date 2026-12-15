package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.view.Jumps;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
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
        Goal.Block goal = new Goal.Block(8, 0, 1);
        int[] b = {-12, -8, -4, 13, 6, 9};
        Plan plan = new Planner(w, b, goal, s, 20).plan(start);
        assertTrue(plan.complete(), plan.text());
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

    // ---- landing zones: the shifts of a planned jump that still take off, clear the air and land

    /** A run-up to x = 3 at y = 0, a gap of {@code gap} blocks over the void, and a platform {@code width} long after it. */
    private static World jump(int gap, int width) {
        return new World().fill(-12, -1, 0, 2, -1, 2, "stone").fill(3 + gap, -1, 0, 2 + gap + width, -1, 2, "stone");
    }

    /** A replayed run up to the tick after its last landing (as a plan's path, feet after each tick), and its last jump. */
    private record Run(List<double[]> path, Jumps.Jump jump) {}

    /**
     * Sprints from x = -6.5 and jumps on the last tick on the run-up (the next sprint tick, about 0.28, would leave it),
     * taking off at x = 3.265. With {@code bhop} it starts at x = -8 and jumps each time it touches the run-up, for the
     * speed a 4b needs: its last take-off is at x = 3.105.
     */
    private static Run sprintJump(World w, boolean bhop) {
        PlayerSim p = new PlayerSim(w, bhop ? -8 : -6.5, 0, 1.5, -90);
        List<double[]> path = new ArrayList<>();
        path.add(new double[]{p.x, p.y, p.z});
        boolean past = false;
        for (int t = 0, after = -1; t < 80 && after < 1; t++) {
            boolean jump = p.onGround && p.x < 3.3 && (bhop || p.x > 3.0);
            p.tick(Inputs.sprint(-90).withJump(jump));
            path.add(new double[]{p.x, p.y, p.z});
            past |= p.x > 3.3;
            if (after >= 0 || past && p.onGround) after++;
        }
        List<Jumps.Jump> jumps = Jumps.of(path, Jumps.ground(w));
        assertTrue(!jumps.isEmpty() && (bhop || jumps.size() == 1), jumps.toString());
        Jumps.Jump last = jumps.get(jumps.size() - 1);
        int landing = last.landing(), takeoff = landing - 1;
        assertTrue(Math.abs(path.get(landing)[1]) < 1e-6 && path.get(landing)[0] > 3.3, "landed on the platform");
        // the hops run together into one run of height changes: the take-off is the last tick on the run-up
        while (Math.abs(path.get(takeoff)[1]) > 1e-6) takeoff--;
        return new Run(path, new Jumps.Jump(takeoff, landing, last.hardness(), false));
    }

    private static Hardness.Zone zone(World w, Run r) {
        Hardness.Zone z = Hardness.landingZone(w, r.path(), r.jump().takeoff(), r.jump().landing());
        assertNotNull(z);
        return z;
    }

    @Test
    void landingZoneOfA3bIsNarrowerThanA2b() {
        World w2 = jump(2, 10), w3 = jump(3, 10);
        Hardness.Zone z2 = zone(w2, sprintJump(w2, false)), z3 = zone(w3, sprintJump(w3, false));
        double l2 = z2.x1() - z2.x0(), l3 = z3.x1() - z3.x0();
        assertEquals(1, l2 - l3, 0.06, l2 + " " + l3);
        // straight along x, on a platform 3 wide: a block to either side, as far as the yaw shift is tried
        assertEquals(2, z3.z1() - z3.z0(), 1e-9);
    }

    @Test
    void landingZoneOfA4bIsNarrowerStill() {
        World w3 = jump(3, 10), w4 = jump(4, 10);
        Hardness.Zone z3 = zone(w3, sprintJump(w3, true)), z4 = zone(w4, sprintJump(w4, true));
        double l3 = z3.x1() - z3.x0(), l4 = z4.x1() - z4.x0();
        assertEquals(1, l3 - l4, 0.06, l3 + " " + l4);
        assertTrue(l4 < 1, "a 4b leaves under a block: " + l4);
    }

    @Test
    void zoneHoldsThePlannedLanding() {
        for (int gap = 2; gap <= 4; gap++) {
            World w = jump(gap, 10);
            Run r = sprintJump(w, gap == 4);
            Hardness.Zone z = zone(w, r);
            double[] l = r.path().get(r.jump().landing());
            assertTrue(z.x0() <= l[0] && l[0] <= z.x1() && z.z0() <= l[2] && l[2] <= z.z1(), gap + "b: " + z + " " + l[0]);
            assertEquals(l[1], z.y(), 1e-9);
            // the near end: the feet can't stand short of the platform's near edge
            assertTrue(z.x0() >= 3 + gap - 0.3 - 1e-9, gap + "b: " + z);
        }
    }

    @Test
    void zoneEndsAtANarrowLanding() {
        World w = jump(3, 1); // a single block, x = 6 to 7
        Hardness.Zone z = zone(w, sprintJump(w, false));
        assertTrue(z.x1() <= 7 + 0.3 + 1e-9, z.toString());
        assertTrue(z.x0() >= 6 - 0.3 - 1e-9, z.toString());
        assertTrue(z.x1() - z.x0() < 1.6, z.toString());
    }

    @Test
    void ceilingCutsTheZone() {
        World open = jump(2, 10);
        // a ceiling 2 blocks over the run-up, up to a block before the take-off: running under it is fine, a jump started under it isn't
        World low = jump(2, 10).fill(-12, 2, 0, 1, 2, 2, "stone");
        Run r = sprintJump(low, false);
        Hardness.Zone z = zone(low, r), free = zone(open, r);
        assertTrue(z.x1() - z.x0() < free.x1() - free.x0() - 0.1, z + " " + free);
        assertEquals(free.x1(), z.x1(), 1e-9);
    }

    @Test
    void noRunGivesNull() {
        World w = jump(2, 10);
        Run r = sprintJump(w, false);
        assertNull(Hardness.landingZone(w, r.path(), r.jump().takeoff(), r.jump().takeoff()));
        // straight up: no way along
        List<double[]> up = List.of(new double[]{0.5, 0, 0.5}, new double[]{0.5, 0.42, 0.5}, new double[]{0.5, 0, 0.5});
        assertNull(Hardness.landingZone(new World().fill(-2, -1, -2, 2, -1, 2, "stone"), up, 0, 2));
    }
}
