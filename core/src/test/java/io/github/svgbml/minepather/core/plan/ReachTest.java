package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/** Reach: the guide's forward search as the client sees it (#reach, #path forward). */
class ReachTest {
    static PlayerSim standing(World w, double x, double y, double z) {
        PlayerSim p = new PlayerSim(w, x, y, z, 0);
        p.onGround = true;
        return p;
    }

    @Test
    void boxIsCapped() {
        assertArrayEquals(new int[]{-86, 32, -76, 106, 96, 116}, Reach.box(10, 64, 20, -64, 319));
        // clipped to the world's height
        assertArrayEquals(new int[]{-96, -64, -96, 96, -28, 96}, Reach.box(0, -60, 0, -64, 319));
        World w = new World().fill(-200, -1, -200, 200, -1, 200, "stone");
        PlayerSim p = standing(w, 0.5, 0, 0.5);
        Reach r = Reach.of(w, new int[]{-500, -100, -500, 500, 100, 500}, p, new PlanSettings(), 20, 40);
        assertArrayEquals(new int[]{-96, -32, -96, 96, 32, 96}, r.box());
        int[] far = new int[1];
        r.forEach((x, y, z, feetY, ticks) -> {
            if (Math.abs(x) > 96 || Math.abs(z) > 96) far[0]++;
        });
        assertEquals(0, far[0]);
        assertTrue(r.reached() > 0 && r.reached() < r.cells());
        assertEquals(0, r.ticks(0, 0, 0));
        assertEquals(Float.POSITIVE_INFINITY, r.ticks(90, 0, 90)); // 40 ticks don't get that far
        assertEquals(Float.POSITIVE_INFINITY, r.ticks(0, 5, 0)); // no cell
    }

    @Test
    void lavaIsNoCell() {
        World w = new World().fill(-20, -1, -20, 20, -1, 20, "stone").set(3, 0, 0, "lava");
        PlayerSim p = standing(w, 0.5, 0, 0.5);
        Reach r = Reach.of(w, Reach.box(0, 0, 0, -64, 319), p, new PlanSettings(), 20, 200);
        r.forEach((x, y, z, feetY, ticks) -> assertFalse(x == 3 && z == 0 && y <= 1, "a cell in the lava at " + y));
        assertEquals(Float.POSITIVE_INFINITY, r.ticks(3, 0, 0));
        assertTrue(r.ticks(4, 0, 0) < Float.POSITIVE_INFINITY);
    }

    private static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();

    /** Review Focus 5: a full-size box (192 across, 64 high) on hilly terrain, 30 s of running, under a second of CPU. */
    @Test
    void atTheCapTakesUnderASecond() {
        // warm the code up on a small map first, as a game that has planned before has
        World small = Terrain.generate(64, 3);
        int[] s0 = Terrain.spots(small, 64, new Random(1), 1).get(0);
        Reach.of(small, Reach.box(s0[0], s0[1], s0[2], -64, 319), standing(small, s0[0] + 0.5, s0[1], s0[2] + 0.5), new PlanSettings(), 20, 600);

        World w = Terrain.generate(193, 11);
        List<int[]> spots = Terrain.spots(w, 193, new Random(2), 60);
        int[] mid = spots.get(0);
        for (int[] c : spots)
            if (Math.abs(c[0] - 96) + Math.abs(c[2] - 96) < Math.abs(mid[0] - 96) + Math.abs(mid[2] - 96)) mid = c;
        PlayerSim p = standing(w, mid[0] + 0.5, mid[1], mid[2] + 0.5);
        long t0 = THREADS.getCurrentThreadCpuTime();
        Reach r = Reach.of(w, Reach.box(mid[0], mid[1], mid[2], -64, 319), p, new PlanSettings(), 20, 600);
        long ms = (THREADS.getCurrentThreadCpuTime() - t0) / 1_000_000;
        System.out.println("reach at the cap: " + r.cells() + " cells, " + r.reached() + " reached, " + ms + " ms of CPU (" + r.millis() + " ms wall)");
        assertTrue(r.reached() > 1000, "reached " + r.reached());
        assertTrue(ms < 1000, ms + " ms");
    }
}
