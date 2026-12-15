package io.github.svgbml.minepather.core.view;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JumpGradeTest {
    /** Facing +x. */
    private static final float EAST = -90;

    /** A replayed run: the feet after each tick (from the start) and whether they were on the ground. */
    private record Run(List<double[]> path, List<Boolean> ground) {
        /** The first point after {@code from} back on the ground. */
        int landing(int from) {
            for (int i = from + 1; i < ground.size(); i++) if (ground.get(i) && !ground.get(i - 1)) return i;
            throw new AssertionError("never landed after " + from);
        }

        /** The last point on the ground before the first one in the air. */
        int leftGround() {
            return ground.indexOf(false) - 1;
        }
    }

    /** A run-up to x = 3 at y = 0, a 2-block gap with a pit floor 3 down, and a long platform from x = 5. */
    private static World gap() {
        return new World().fill(-8, -1, 0, 2, -1, 2, "stone").fill(5, -1, 0, 20, -1, 2, "stone")
                .fill(3, -4, 0, 4, -4, 2, "stone");
    }

    /** Plays {@code script} (tick number, the player now → keys) for 50 ticks from x = -6.5, z = 1.5. */
    private static Run run(World w, BiFunction<Integer, PlayerSim, Inputs> script) {
        PlayerSim p = new PlayerSim(w, -6.5, 0, 1.5, EAST);
        for (int k = 0; k < 20 && !p.onGround; k++) p.tick(Inputs.none(EAST));
        List<double[]> path = new ArrayList<>();
        List<Boolean> ground = new ArrayList<>();
        path.add(new double[]{p.x, p.y, p.z});
        ground.add(p.onGround);
        for (int t = 0; t < 50; t++) {
            p.tick(script.apply(t, p));
            path.add(new double[]{p.x, p.y, p.z});
            ground.add(p.onGround);
        }
        return new Run(path, ground);
    }

    /** The planned take-off: the first point past x = 2.3 when sprinting. */
    private static int plannedTakeoff(World w) {
        List<double[]> path = run(w, (t, p) -> Inputs.sprint(EAST)).path();
        for (int i = 0; i < path.size(); i++) if (path.get(i)[0] > 2.3) return i;
        throw new AssertionError();
    }

    /** Sprints, jumps from point {@code at} and lets go of every key {@code letGo} ticks after (never with -1). */
    private static Run jumpAt(World w, int at, int letGo) {
        return run(w, (t, p) -> letGo >= 0 && t >= at + letGo ? Inputs.none(EAST) : Inputs.sprint(EAST).withJump(t == at));
    }

    private static double[] landingOf(Run r, int takeoff) {
        return r.path().get(r.landing(takeoff));
    }

    @Test
    void onTime() {
        World w = gap();
        int t0 = plannedTakeoff(w);
        Run plan = jumpAt(w, t0, -1);
        JumpGrade.Grade g = JumpGrade.grade(plan.path(), t0, t0, landingOf(plan, t0));
        assertEquals(new JumpGrade.Grade(0, 0, true), g);
        assertEquals(plan.landing(t0), Jumps.landing(plan.path(), t0), "the grade's landing is the jump's");
    }

    @Test
    void late() {
        World w = gap();
        int t0 = plannedTakeoff(w);
        Run plan = jumpAt(w, t0, -1), you = jumpAt(w, t0 + 2, -1);
        double[] mine = landingOf(you, t0 + 2);
        JumpGrade.Grade g = JumpGrade.grade(plan.path(), t0, t0 + 2, mine);
        assertEquals(2, g.ticksLate());
        assertTrue(g.made(), g.toString());
        assertEquals(landingOf(plan, t0)[0] - mine[0], g.landedShort(), 1e-9, "along +x");
        assertTrue(g.landedShort() < 0, "a late jump lands further: " + g);
    }

    @Test
    void early() {
        World w = gap();
        int t0 = plannedTakeoff(w);
        Run plan = jumpAt(w, t0, -1), you = jumpAt(w, t0 - 2, -1);
        double[] mine = landingOf(you, t0 - 2);
        JumpGrade.Grade g = JumpGrade.grade(plan.path(), t0, t0 - 2, mine);
        assertEquals(-2, g.ticksLate());
        assertTrue(g.made(), g.toString());
        assertEquals(landingOf(plan, t0)[0] - mine[0], g.landedShort(), 1e-9);
        assertTrue(g.landedShort() > 0, "an early jump lands nearer: " + g);
    }

    @Test
    void shortLanding() {
        // on time, but every key let go 3 ticks into the air
        World w = gap();
        int t0 = plannedTakeoff(w);
        Run plan = jumpAt(w, t0, -1), you = jumpAt(w, t0, 3);
        double[] mine = landingOf(you, t0);
        JumpGrade.Grade g = JumpGrade.grade(plan.path(), t0, t0, mine);
        assertEquals(0, g.ticksLate());
        assertTrue(g.made(), g.toString());
        assertEquals(landingOf(plan, t0)[0] - mine[0], g.landedShort(), 1e-9);
        assertTrue(g.landedShort() > 0.1, "short: " + g);
    }

    @Test
    void longLanding() {
        // the plan lets go 3 ticks into the air, you keep sprinting
        World w = gap();
        int t0 = plannedTakeoff(w);
        Run plan = jumpAt(w, t0, 3), you = jumpAt(w, t0, -1);
        double[] mine = landingOf(you, t0);
        JumpGrade.Grade g = JumpGrade.grade(plan.path(), t0, t0, mine);
        assertTrue(g.made(), g.toString());
        assertTrue(g.landedShort() < -0.1, "long: " + g);
    }

    @Test
    void missed() {
        // sprints off the edge without jumping, into the pit
        World w = gap();
        int t0 = plannedTakeoff(w);
        Run plan = jumpAt(w, t0, -1), you = run(w, (t, p) -> Inputs.sprint(EAST));
        int left = you.leftGround();
        double[] mine = landingOf(you, left);
        assertEquals(-3, mine[1], 1e-9, "in the pit");
        JumpGrade.Grade g = JumpGrade.grade(plan.path(), t0, left, mine);
        assertFalse(g.made(), g.toString());
        assertEquals(left - t0, g.ticksLate());
    }

    @Test
    void textReadsLikeTheCoach() {
        assertEquals("jumped 2 ticks late · landed 0.3 short", JumpGrade.text(new JumpGrade.Grade(2, 0.3, true)));
        assertEquals("jumped 1 tick early · landed 0.4 long", JumpGrade.text(new JumpGrade.Grade(-1, -0.4, true)));
        assertEquals("on time · landed on the spot", JumpGrade.text(new JumpGrade.Grade(0, 0.05, true)));
        assertEquals("jumped 1 tick late · landed on the spot", JumpGrade.text(new JumpGrade.Grade(1, -0.1, true)));
        assertEquals("missed: jumped 2 ticks late, fell", JumpGrade.text(new JumpGrade.Grade(2, 1.5, false)));
        assertEquals("missed: on time, fell", JumpGrade.text(new JumpGrade.Grade(0, 1.5, false)));
    }
}
