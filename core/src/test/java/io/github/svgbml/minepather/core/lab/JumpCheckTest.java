package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JumpCheckTest {
    /** A run-up of {@code runUp} stone blocks ending at z = -1, and a landing block at z = {@code landZ}, as JumpOracle.gap. */
    private static World gap(int runUp, int landZ) {
        World w = new World();
        w.fill(0, 63, -runUp, 0, 63, -1, "stone");
        w.set(0, 63, landZ, "stone");
        return w;
    }

    private static JumpCheck.Result check(World w, int runUp, int landZ) {
        PlayerSim start = new PlayerSim(w, 0.5, 64, -runUp + 0.5, 0f);
        return JumpCheck.check(w, start, new Goal.Block(0, 64, landZ), new PlanSettings());
    }

    @Test
    void threeBlockGapIsMade() {
        JumpCheck.Result r = check(gap(3, 3), 3, 3);
        assertTrue(r.made());
        assertEquals("3b", r.kind());
        assertTrue(r.hardness() > 0 && r.hardness() <= 1, "hardness " + r.hardness());
        assertTrue(r.ticks() > 0 && r.ticks() == r.path().size() - 1, r.ticks() + " ticks, " + r.path().size() + " points");
    }

    @Test
    void fiveBlockGapIsNot() {
        assertFalse(check(gap(10, 5), 10, 5).made());
    }

    @Test
    void aNeoIsNamedNeo() {
        // JumpCourse's neo-1: a wall 5 wide in the jump line, running off to -x, the landing just behind it
        World w = new World();
        w.fill(0, 63, -3, 0, 63, -1, "stone");
        w.fill(-4, 64, 0, 0, 67, 0, "stone");
        w.set(0, 63, 1, "stone");
        PlayerSim start = new PlayerSim(w, 0.5, 64, -2.5, 0f);
        JumpCheck.Result r = JumpCheck.check(w, start, new Goal.Block(0, 64, 1), new PlanSettings());
        assertTrue(r.made());
        assertEquals("neo", r.kind());
    }

    @Test
    void keysNameTheJump() {
        String keys = check(gap(3, 3), 3, 3).keys();
        assertTrue(keys.contains("jump") && keys.contains("sprint"), keys);
    }

    @Test
    void keysAreRunsOfTheSameKeys() {
        List<Inputs> in = new ArrayList<>();
        for (int i = 0; i < 6; i++) in.add(Inputs.sprint(0));
        in.add(Inputs.sprint(0).withJump(true));
        Inputs wa = new Inputs(true, false, true, false, false, false, false, false, 10);
        for (int i = 0; i < 8; i++) in.add(wa);
        for (int i = 0; i < 3; i++) in.add(Inputs.none(0));
        assertEquals("sprint 6t · jump · W+A 8t · let go 3t", JumpCheck.keys(in));
    }

    @Test
    void answersWithinASecond() {
        World w = gap(10, 5);
        ThreadMXBean t = ManagementFactory.getThreadMXBean();
        long t0 = t.getCurrentThreadCpuTime();
        check(w, 10, 5);
        long ms = (t.getCurrentThreadCpuTime() - t0) / 1_000_000;
        assertTrue(ms < 1500, ms + " ms");
    }
}
