package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GroundTrialTest {
    /** Where the stations go: the feet block of their start; the ground's top is at y = 64. */
    private static final int[] AT = {10, 64, -20};

    /** The planned keys and path of each station placed at AT unturned, planned once. */
    private static final Map<String, GroundTrial.Plan> PLANS = new HashMap<>();

    private static synchronized GroundTrial.Plan plan(String station) {
        return PLANS.computeIfAbsent(station, n -> {
            GroundTrial t = new GroundTrial(JumpCourse.station(n), AT, 0);
            GroundTrial.Plan p = GroundTrial.plan(t.placed(), new PlanSettings(), 3000);
            assertNotNull(p, n + " has no plan");
            return p;
        });
    }

    /** A trial of the station at AT turned q quarters, started at the station's own start (standing). */
    private static GroundTrial trial(Build station, int[] at, int q) {
        GroundTrial t = new GroundTrial(station, at, q);
        double[] s = t.placed().start();
        t.start(new PlayerSim(t.world(), s[0], s[1], s[2], (float) s[3]));
        return t;
    }

    /** Feeds keys (turned q quarters) until a verdict or the keys run out, then lets go for up to 60 ticks more. */
    private static GroundTrial.Verdict run(GroundTrial t, List<Inputs> keys, int q) {
        for (Inputs in : keys) {
            t.step(in.withYaw(in.yaw() + 90 * q));
            if (t.verdict() != null) return t.verdict();
        }
        for (int i = 0; i < 60 && t.verdict() == null; i++) t.step(Inputs.none(t.sim().yaw));
        return t.verdict();
    }

    /** The keys with their first jump {@code late} ticks later: that many ticks of the same keys without jump first. */
    private static List<Inputs> late(List<Inputs> keys, int late) {
        int j = 0;
        while (!keys.get(j).jump()) j++;
        List<Inputs> out = new ArrayList<>(keys.subList(0, j));
        for (int i = 0; i < late; i++) out.add(keys.get(j).withJump(false));
        out.addAll(keys.subList(j, keys.size()));
        return out;
    }

    private static boolean air(World w, int x, int y, int z) {
        BlockState st = w.get(x, y, z);
        return st == null || st.name.equals("air");
    }

    @Test
    void aSprintJumpScriptMakesThe3b() {
        GroundTrial.Plan p = plan("3b");
        assertTrue(p.keys().stream().anyMatch(Inputs::jump), JumpCheck.keys(p.keys()));
        GroundTrial t = trial(JumpCourse.station("3b"), AT, 0);
        t.plan(p.path());
        GroundTrial.Verdict v = run(t, p.keys(), 0);
        assertNotNull(v);
        assertTrue(v.made(), v.text());
        assertNotNull(v.grade());
        assertEquals(0, v.grade().ticksLate(), v.text());
        assertEquals("on time · landed on the spot", v.text());
    }

    @Test
    void jumpingThreeTicksLateMisses4b() {
        GroundTrial.Plan p = plan("4b");
        GroundTrial made = trial(JumpCourse.station("4b"), AT, 0);
        assertTrue(run(made, p.keys(), 0).made(), "the planned keys make the 4b");
        GroundTrial t = trial(JumpCourse.station("4b"), AT, 0);
        t.plan(p.path());
        GroundTrial.Verdict v = run(t, late(p.keys(), 3), 0);
        assertNotNull(v);
        assertFalse(v.made(), v.text());
        assertTrue(v.text().startsWith("missed"), v.text());
    }

    @Test
    void anEarlyJumpIsGradedAgainstThePlan() {
        GroundTrial.Plan p = plan("4b");
        List<Inputs> keys = new ArrayList<>(p.keys());
        int j = 0;
        while (!keys.get(j).jump()) j++;
        keys.set(j, keys.get(j).withJump(false));
        keys.set(j - 2, keys.get(j - 2).withJump(true));
        GroundTrial t = trial(JumpCourse.station("4b"), AT, 0);
        t.plan(p.path());
        GroundTrial.Verdict v = run(t, keys, 0);
        assertNotNull(v);
        assertTrue(v.jumped());
        assertNotNull(v.grade());
        assertEquals(-2, v.grade().ticksLate(), v.text());
        assertEquals(v.made(), v.grade().made());
        assertTrue(v.text().contains("jumped 2 ticks early"), v.text());
    }

    @Test
    void standingStillNeverEnds() {
        GroundTrial t = trial(JumpCourse.station("3b"), AT, 0);
        for (int i = 0; i < 400; i++) {
            GroundTrial.Step s = t.step(Inputs.none(0));
            assertEquals(GroundTrial.State.RUNNING, s.state());
            assertTrue(s.onGround());
        }
        assertNull(t.verdict());
    }

    @Test
    void theGapHasNoFloor() {
        GroundTrial t = trial(JumpCourse.station("3b"), AT, 0);
        List<Inputs> walk = new ArrayList<>();
        for (int i = 0; i < 80; i++) walk.add(Inputs.walk(0));
        GroundTrial.Verdict v = run(t, walk, 0);
        assertNotNull(v);
        assertFalse(v.made());
        assertFalse(v.jumped());
        assertEquals("missed: walked off without jumping, fell", v.text());
        // it fell where the gap is: over the take-off's line, past the run-up's last block
        assertTrue(t.sim().z > AT[2] + 3, "z " + t.sim().z);
        // the trial's world has no floor in the gap, and the real ground the gap is over is listed to mark
        assertTrue(air(t.world(), AT[0], AT[1] - 1, AT[2] + 4));
        assertTrue(t.gap().stream().anyMatch(c -> c[0] == AT[0] && c[1] == AT[1] - 1 && c[2] == AT[2] + 4 && c[3] == 0));
        // the run-up, the landing and the ground behind and around the station are floor
        assertFalse(air(t.world(), AT[0], AT[1] - 1, AT[2]));
        assertFalse(air(t.world(), AT[0], AT[1] - 1, AT[2] - 3));
        assertFalse(air(t.world(), AT[0] + 4, AT[1] - 1, AT[2] + 4));
    }

    /** The 4b with a ceiling two blocks over its run-up, as the hh station has. */
    private static Build ceiling4b() {
        Build b = JumpCourse.station("4b");
        List<Build.Block> blocks = new ArrayList<>(b.blocks());
        for (int z = 0; z <= 3; z++) blocks.add(new Build.Block(0, 2, z, new BlockState("stone")));
        return new Build(blocks, b.start(), b.goal());
    }

    @Test
    void headhitterCeilingStopsTheJump() {
        List<Inputs> keys = plan("4b").keys();
        GroundTrial open = trial(JumpCourse.station("4b"), AT, 0);
        assertTrue(run(open, keys, 0).made());
        GroundTrial t = trial(ceiling4b(), AT, 0);
        double top = Double.NEGATIVE_INFINITY;
        GroundTrial.Verdict v = null;
        for (Inputs in : keys) {
            t.step(in);
            top = Math.max(top, t.sim().y);
            if ((v = t.verdict()) != null) break;
        }
        assertNotNull(v);
        assertFalse(v.made(), v.text());
        // the ceiling's underside is 2 over the feet and the body 1.8 tall: the jump rose no more than 0.2
        assertTrue(top <= AT[1] + 0.2 + 1e-6, "rose to " + (top - AT[1]));
        // the hh station's own keys make it under its own ceiling
        GroundTrial.Plan hh = plan("hh");
        GroundTrial made = trial(JumpCourse.station("hh"), AT, 0);
        assertTrue(run(made, hh.keys(), 0).made());
    }

    @Test
    void turnedStationsJudgeTheSame() {
        List<Inputs> made = plan("3b").keys(), missed = late(plan("4b").keys(), 3), walk = new ArrayList<>();
        for (int i = 0; i < 80; i++) walk.add(Inputs.walk(0));
        int[][] at = {{10, 64, -20}, {-7, 70, 33}, {0, 64, 0}, {123, 64, -456}};
        for (int q = 0; q < 4; q++) {
            GroundTrial.Verdict a = run(trial(JumpCourse.station("3b"), at[q], q), made, q);
            assertTrue(a.made(), "3b turned " + q + ": " + a.text());
            GroundTrial.Verdict b = run(trial(JumpCourse.station("4b"), at[q], q), missed, q);
            assertFalse(b.made() || b.jumped(), "4b late, turned " + q);
            GroundTrial.Verdict c = run(trial(JumpCourse.station("3b"), at[q], q), walk, q);
            assertFalse(c.made() || c.jumped(), "walk, turned " + q);
            // the station's start, goal and gap turn with it
            GroundTrial t = new GroundTrial(JumpCourse.station("3b"), at[q], q);
            // on the lane: the 3 blocks of the gap and the one past the landing
            assertEquals(4, t.gap().stream().filter(k -> k[3] == 0 && isGapOfTheLane(t, k)).count());
        }
    }

    /** A gap cell on the station's lane itself (not beside it): the gap's 3 blocks for a 3b. */
    private static boolean isGapOfTheLane(GroundTrial t, int[] k) {
        double[] l = t.local(k[0] + 0.5, k[2] + 0.5);
        return Math.abs(l[0] - 0.5) < 1e-9;
    }

    /** Sprints at +z and jumps on the last tick before the feet would pass {@code edge} (a world z). */
    private static GroundTrial.Verdict edgeJump(GroundTrial t, double edge) {
        for (int i = 0; i < 80 && t.verdict() == null; i++) {
            PlayerSim s = t.sim();
            t.step(Inputs.sprint(0).withJump(s.onGround && s.z + s.vz > edge));
        }
        return t.verdict();
    }

    @Test
    void followsYourStartSpeed() {
        // from the back of the 4b's last run-up block: standing, the jump at the edge falls short; sprinting, it makes it
        double edge = AT[2] + 3 + 0.3;
        GroundTrial still = new GroundTrial(JumpCourse.station("4b"), AT, 0);
        still.start(new PlayerSim(still.world(), AT[0] + 0.5, AT[1], AT[2] + 2.0, 0));
        GroundTrial.Verdict a = edgeJump(still, edge);
        assertFalse(a.made(), a.text());
        assertTrue(a.jumped());
        GroundTrial moving = new GroundTrial(JumpCourse.station("4b"), AT, 0);
        PlayerSim q = new PlayerSim(moving.world(), AT[0] + 0.5, AT[1], AT[2] + 2.0, 0);
        q.vz = 0.2806;
        q.sprinting = q.airSprint = true;
        q.speed = (float) (0.1 * 1.3);
        moving.start(q);
        GroundTrial.Verdict b = edgeJump(moving, edge);
        assertTrue(b.made(), b.text());
    }

    @Test
    void madeOnFlatGroundIsJudgedByTheSim() {
        // the real player runs the 3b's keys on flat ground from 2 blocks behind the station and never falls; the
        // trial starts where they stand, with their speed, and judges from the sim alone
        World flat = new World().fill(AT[0] - 20, AT[1] - 1, AT[2] - 20, AT[0] + 20, AT[1] - 1, AT[2] + 30, "stone");
        GroundTrial t = new GroundTrial(JumpCourse.station("3b"), AT, 0);
        PlayerSim real = new PlayerSim(flat, AT[0] + 0.5, AT[1], AT[2] - 1.5, 0);
        List<Inputs> keys = new ArrayList<>();
        for (int i = 0; i < 40; i++) keys.add(Inputs.sprint(0));
        GroundTrial.Verdict v = null;
        boolean jumped = false;
        t.start(real);
        for (Inputs in : keys) {
            // jump on the run-up's last tick before its edge, judged by the real feet (as a player would)
            Inputs now = !jumped && real.z + real.vz > AT[2] + 3 - 0.3 ? in.withJump(jumped = true) : in;
            real.tick(now);
            // as the client does after the game's tick: clear of the station and on the ground, a new start
            if (t.clear(real.x, real.z) && real.onGround) t.start(real);
            else t.step(now);
            if ((v = t.verdict()) != null) break;
        }
        assertNotNull(v);
        assertTrue(v.made(), v.text());
        assertTrue(real.y >= AT[1] - 1e-6, "the real player stays on the ground");
        // with no jump at all the real player still walks on, but the sim falls
        GroundTrial u = new GroundTrial(JumpCourse.station("3b"), AT, 0);
        PlayerSim r2 = new PlayerSim(flat, AT[0] + 0.5, AT[1], AT[2] - 1.5, 0);
        GroundTrial.Verdict w = null;
        u.start(r2);
        for (Inputs in : keys) {
            r2.tick(in);
            if (u.clear(r2.x, r2.z) && r2.onGround) u.start(r2);
            else u.step(in);
            if ((w = u.verdict()) != null) break;
        }
        assertNotNull(w);
        assertFalse(w.made());
        assertTrue(r2.y >= AT[1] - 1e-6);
    }

    @Test
    void aWallThatStopsYouIsAMiss() {
        // neo-1's wall stands across the run-up's end: running into it without going round is a miss
        GroundTrial t = trial(JumpCourse.station("neo-1"), AT, 0);
        List<Inputs> keys = new ArrayList<>();
        for (int i = 0; i < 80; i++) keys.add(Inputs.sprint(0));
        GroundTrial.Verdict v = run(t, keys, 0);
        assertNotNull(v);
        assertFalse(v.made());
        assertEquals("missed: ran into the wall", v.text());
    }

    @Test
    void aLowerLandingIsNotAFall() {
        // the 4-1 lands a block below the take-off: coming down to it is no miss
        GroundTrial.Plan p = plan("4-1");
        GroundTrial t = trial(JumpCourse.station("4-1"), AT, 0);
        GroundTrial.Verdict v = run(t, p.keys(), 0);
        assertNotNull(v);
        assertTrue(v.made(), v.text());
        // its gap marks the landing's column as floor one block down
        assertTrue(t.gap().stream().anyMatch(c -> c[2] == AT[2] + 7 && c[0] == AT[0] && c[3] == 1));
    }

    @Test
    void noFloorUnderTheStationsLane() {
        // beside the lane, over the whole station, there is no floor either: walking round the gap is no way past it
        GroundTrial t = new GroundTrial(JumpCourse.station("3b"), AT, 0);
        for (int z = 0; z <= 7; z++)
            for (int dx = -1; dx <= 1; dx += 2) assertTrue(air(t.world(), AT[0] + dx, AT[1] - 1, AT[2] + z));
        assertTrue(air(t.world(), AT[0], AT[1] - 1, AT[2] + 7), "nor just past the landing");
        assertFalse(t.clear(AT[0] + 1.5, AT[2] + 3));
        assertTrue(t.clear(AT[0] + 0.5, AT[2] - 0.5));
        assertTrue(t.clear(AT[0] + 3, AT[2] + 3), "well clear of the lane, on real ground again");
        assertTrue(t.distance(AT[0] + 0.5, AT[1], AT[2] - 20) > 16);
        // the ground to check for flat: the 3 wide, 8 long columns with no ground and 2 rows behind them
        List<int[]> f = t.footprint(2);
        assertEquals(3 * 10, f.size());
        assertTrue(f.stream().anyMatch(c -> c[0] == AT[0] - 1 && c[1] == AT[2] - 2));
        assertTrue(f.stream().anyMatch(c -> c[0] == AT[0] + 1 && c[1] == AT[2] + 7));
        assertEquals(0, t.distance(AT[0] + 0.5, AT[1], AT[2] + 3), 1e-9);
    }
}
