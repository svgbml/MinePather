package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The input techniques of PARKOUR_JUMPS.md section 7 that phase 6 task 6 tried, one candidate station each (feet at
 * y = 0 on the start block, the goal on the landing block), and why none became a move. A technique earns a move only
 * on a station its script ({@link JumpOracle#script}) reaches while {@link JumpOracle#find} comes back exhausted and the
 * planner makes none of ten tries; the numbers of the wider sweeps are in IDEAS.md ("Ideas found while building").
 */
class TechniqueTest {
    private static final float YAW = 0;

    private static PlayerSim settled(World w, double x, double z) {
        PlayerSim p = new PlayerSim(w, x, 0, z, YAW);
        for (int i = 0; i < 5; i++) p.tick(Inputs.none(YAW));
        return p;
    }

    private static PlanSettings settings() {
        PlanSettings s = new PlanSettings();
        s.ignoreFallDamage = true;
        s.cpuTimeBudget = true;
        return s;
    }

    // --- burst: sneak to the edge with W held, release sneak and jump on the same tick (0t) or the next (1t)

    /** A 1-block start against a back wall 2 high, a 4-block gap one down: 1bm 4-1 backwalled. */
    static World burstStart() {
        World w = new World();
        w.set(0, -1, -1, "stone");
        w.fill(0, 0, -2, 0, 1, -2, "stone");
        w.set(0, -2, 4, "stone");
        w.set(-20, -40, -20, "stone");
        return w;
    }

    static final Goal.Block BURST_GOAL = new Goal.Block(0, -1, 4);

    /** Sneak with W for {@code sneak} ticks, release it, jump {@code wait} ticks later, then hold W and sprint. */
    static IntFunction<Inputs> burst(int sneak, int wait) {
        return t -> {
            if (t < sneak) return Inputs.sprint(YAW).withSneak(true);
            return Inputs.sprint(YAW).withJump(t == sneak + wait);
        };
    }

    @Test
    void burstReachesNothingTheOracleMisses() {
        World w = burstStart();
        PlayerSim p = settled(w, 0.5, -0.5);
        // burst 1t makes the 4-1 off the backwalled block (8 ticks of sneaking bring the body to the edge)
        assertEquals(24, JumpOracle.script(w, p, BURST_GOAL, burst(8, 1), 60));
        // burst 0t doesn't: on the tick sneak is let go the sneak slowdown still holds, so the jump has no sprint
        for (int s = 1; s <= 30; s++) assertEquals(-1, JumpOracle.script(w, p, BURST_GOAL, burst(s, 0), 60), "0t after " + s);
        // and a plain run from the block, as the oracle plays it, makes it sooner
        List<Inputs> run = JumpOracle.find(w, p, BURST_GOAL, 30_000);
        assertNotNull(run);
        assertEquals(17, run.size());
    }

    // --- sneak at the end of a jump: onto a ladder, sneak until it holds you, then off it to the side

    /** A lone ladder 3 out over a pit on a wall 5 high, the landing 3 to the side and one up. */
    static World ladder() {
        World w = new World();
        w.fill(0, -1, -3, 0, -1, -1, "stone");
        w.set(0, 0, 3, "ladder[facing=north]");
        w.fill(0, -1, 4, 0, 4, 4, "stone");
        w.set(3, 0, 3, "stone");
        w.set(-20, -40, -20, "stone");
        return w;
    }

    static final Goal.Block LADDER_GOAL = new Goal.Block(3, 1, 3);

    /**
     * Sprint {@code run} ticks, jump, keep sprinting (jump held with {@code jumpHeld}) until on the ladder; with
     * {@code sneak} then sneak until the ladder holds you (the height stops changing) and {@code hold} ticks more,
     * without it hold W and jump {@code hold} ticks; then sprint at {@code yaw} with jump held, strafing left.
     */
    static IntFunction<Inputs> ladderScript(World w, PlayerSim start, int run, boolean jumpHeld, boolean sneak, int hold, float yaw) {
        PlayerSim p = start.copy();
        List<Inputs> keys = new ArrayList<>();
        java.util.function.Consumer<Inputs> play = in -> {
            keys.add(in);
            p.tick(in);
        };
        for (int t = 0; t < run; t++) play.accept(Inputs.sprint(YAW));
        play.accept(Inputs.sprint(YAW).withJump(true));
        while (!p.onClimbable() && keys.size() < 60) play.accept(Inputs.sprint(YAW).withJump(jumpHeld));
        assertTrue(p.onClimbable(), "on the ladder");
        if (sneak) {
            double before;
            do {
                before = p.y;
                play.accept(Inputs.walk(YAW).withSneak(true));
            } while (p.y != before && keys.size() < 80);
            assertTrue(p.onClimbable() && p.y == before, "held by the ladder");
            for (int t = 0; t < hold; t++) play.accept(Inputs.walk(YAW).withSneak(true));
        } else for (int t = 0; t < hold; t++) play.accept(Inputs.sprint(YAW).withJump(true));
        Inputs off = Inputs.sprint(yaw).withJump(true).withStrafe(true, false);
        return t -> t < keys.size() ? keys.get(t) : off;
    }

    @Test
    void ladderHangIsNoNewMove() {
        World w = ladder();
        PlayerSim p = settled(w, 0.5, -2.5);
        // with the sneak hang: 47 ticks
        assertEquals(47, JumpOracle.script(w, p, LADDER_GOAL, ladderScript(w, p, 9, false, true, 10, -40), 120));
        // the oracle stops at the ladder, so it finds nothing
        assertNull(JumpOracle.find(w, p, LADDER_GOAL, 60_000));
        assertTrue(JumpOracle.lastExhausted);
        // but the hang isn't what makes it: holding jump onto the ladder (climbing) does it too, in 43
        assertEquals(43, JumpOracle.script(w, p, LADDER_GOAL, ladderScript(w, p, 9, true, false, 6, -30), 120));
        // and the planner, whose sneak and climb moves work on a ladder, makes it as it is
        RouteRunner.Result r = RouteRunner.run(w, p, LADDER_GOAL, settings(), null);
        assertTrue(r.reached(), r.toString());
    }

    // --- pessi (jump held at the back of the block, W one or two ticks later) and fmm (a jam without sprint,
    // sprint one tick later, jump held)

    /** 1bm hh 3b: a 1-block run-up against a back wall under a 2-block ceiling, a 3-block gap. */
    static World headhitter() {
        World w = new World();
        w.set(0, -1, -1, "stone");
        w.fill(0, 0, -2, 0, 1, -2, "stone");
        w.set(0, 2, -1, "stone");
        w.set(0, -1, 3, "stone");
        w.set(-20, -40, -20, "stone");
        return w;
    }

    static final Goal.Block HH_GOAL = new Goal.Block(0, 0, 3);

    /**
     * Pessi or fmm from the back of the block toward the goal (yaw off by -40 to 40), keys from tick {@code after} on:
     * pessi holds jump from tick 0 and presses W (sprint) from {@code after}; fmm presses W and jump at 0 without
     * sprint and sprints from {@code after}. Jump is let go at {@code release} (never when negative). Ticks to the
     * goal of the first that reaches it, or -1.
     */
    static int timing(World w, PlayerSim p, Goal g, boolean pessi) {
        for (int off = -40; off <= 40; off += 5)
            for (int strafe = 0; strafe < 3; strafe++)
                for (int after = 1; after <= (pessi ? 3 : 4); after++)
                    for (int release = -1; release <= 30; release++) {
                        float yaw = YAW + off;
                        int a = after, rel = release, st = strafe;
                        int t = JumpOracle.script(w, p, g, k -> {
                            boolean jump = rel < 0 || k < rel;
                            if (k < a) return (pessi ? Inputs.none(yaw) : Inputs.walk(yaw)).withJump(jump);
                            return Inputs.sprint(yaw).withStrafe(st == 1, st == 2).withJump(jump);
                        }, 60);
                        if (t > 0) return t;
                    }
        return -1;
    }

    @Test
    void pessiAndFmmReachNothingTheOracleMisses() {
        World w = headhitter();
        PlayerSim p = settled(w, 0.5, -0.5);
        assertEquals(-1, timing(w, p, HH_GOAL, true), "pessi");
        assertEquals(-1, timing(w, p, HH_GOAL, false), "fmm");
        List<Inputs> run = JumpOracle.find(w, p, HH_GOAL, 30_000);
        assertNotNull(run);
        assertEquals(16, run.size());
    }

    // --- backward momentum: S for 2, 4 or 6 ticks, then sprint-jump forward

    /** A 2-block run-up with the floor behind it one lower, a 4x2 jump (4 on, 2 over). */
    static World twoBm() {
        World w = new World();
        w.fill(0, -1, -2, 0, -1, -1, "stone");
        w.fill(-1, -2, -10, 1, -2, -3, "stone");
        w.set(2, -1, 4, "stone");
        w.set(-20, -40, -20, "stone");
        return w;
    }

    static final Goal.Block BW_GOAL = new Goal.Block(2, 0, 4);

    private static Inputs back(float yaw) {
        return new Inputs(false, true, false, false, false, false, false, false, yaw);
    }

    @Test
    void backwardMomentumIsNoNewMove() {
        World w = twoBm();
        PlayerSim p = settled(w, 0.5, -1.5);
        float yaw = GuideMap.yawTo(BW_GOAL.x() + 0.5 - p.x, BW_GOAL.z() + 0.5 - p.z);
        // S for 4 ticks, then sprint 12 and jump: 29 ticks
        assertEquals(29, JumpOracle.script(w, p, BW_GOAL,
                t -> t < 4 ? back(yaw) : Inputs.sprint(yaw).withJump(t == 16), 60));
        // without backing up first, the oracle finds no way
        assertNull(JumpOracle.find(w, p, BW_GOAL, 60_000, false));
        assertTrue(JumpOracle.lastExhausted);
        // the planner makes it as it is
        RouteRunner.Result r = RouteRunner.run(w, p, BW_GOAL, settings(), null);
        assertTrue(r.reached(), r.toString());
    }
}
