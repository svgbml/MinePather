package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Glides: the fan of simulated glides behind #glide, and the best glide to a goal. */
class GlidesTest {
    private static final Glides.Options PLAIN = new Glides.Options(0, 1, -1);

    /** Flat stone round the origin, with a pillar of {@code h} at (0, 0): stand on it at y = h. */
    static World pillar(int h) {
        World w = new World().fill(-140, -1, -140, 140, -1, 140, "stone");
        if (h > 0) w.fill(0, 0, 0, 0, h - 1, 0, "stone");
        return w;
    }

    static PlayerSim wearing(World w, double x, double y, double z) {
        PlayerSim p = new PlayerSim(w, x, y, z, 0);
        p.elytra = true;
        return p;
    }

    static Glides fan(World w, PlayerSim p, Glides.Options o) {
        return Glides.of(w, Glides.box(p.bx(), p.by(), p.bz(), -64, 319), p, o);
    }

    /** The horizontal distance of the farthest safe landing block from (0.5, 0.5). */
    static double farthest(Glides g) {
        double[] m = {0};
        g.forEach((x, y, z, feetY, ticks) -> m[0] = Math.max(m[0], Math.hypot(x + 0.5 - 0.5, z + 0.5 - 0.5)));
        return m[0];
    }

    /**
     * Higher glides further. From the plan's 30 and 60 up the far glides (about 10 to 1) leave the 128-block box, so the
     * farthest landing in it is the box's edge either way: 5 and 10 up keep them in.
     */
    @Test
    void higherStartGlidesFurther() {
        double low = farthest(fan(pillar(5), wearing(pillar(5), 0.5, 5, 0.5), PLAIN));
        double high = farthest(fan(pillar(10), wearing(pillar(10), 0.5, 10, 0.5), PLAIN));
        System.out.printf("farthest landing from 5 up %.1f, from 10 up %.1f%n", low, high);
        assertTrue(low > 10, "from 5 up " + low);
        assertTrue(high >= 1.6 * low, low + " vs " + high);
    }

    @Test
    void wallStopsTheGlidesBehindIt() {
        World w = pillar(10).fill(-20, 0, 30, 19, 39, 30, "stone");
        Glides g = fan(w, wearing(w, 0.5, 10, 0.5), PLAIN);
        assertTrue(g.cells() > 100);
        g.forEach((x, y, z, feetY, ticks) -> {
            double angle = Math.toDegrees(Math.atan2(x + 0.5 - 0.5, z + 0.5 - 0.5));
            assertFalse(z > 30 && Math.abs(angle) <= 10, "a landing behind the wall at " + x + " " + y + " " + z);
        });
    }

    @Test
    void rocketsReachFurther() {
        World w = pillar(5);
        double none = farthest(fan(w, wearing(w, 0.5, 5, 0.5), PLAIN));
        Glides one = fan(w, wearing(w, 0.5, 5, 0.5), new Glides.Options(1, 1, -1));
        assertTrue(farthest(one) > none + 10, none + " vs " + farthest(one));
        Glides.Glide g = one.glide(0, 0);
        assertEquals(1, g.rocketAt().length);
    }

    /**
     * From 60 up the pitch-40 dives that land (the diagonal ones; the straight ones leave the box at 128 blocks) are
     * hurt, so with no damage allowed none of them is safe, and none gives a cell.
     */
    @Test
    void hardLandingIsNotSafe() {
        World w = pillar(60);
        Glides g = fan(w, wearing(w, 0.5, 60, 0.5), new Glides.Options(0, 1, 0));
        List<Glides.Glide> landed = new ArrayList<>();
        for (int i = 0; i < 72; i++) {
            Glides.Glide d = g.glide(i * 5F, 40);
            assertFalse(d.safe(), "yaw " + i * 5);
            if (!d.leftTheBox()) landed.add(d);
        }
        assertFalse(landed.isEmpty());
        for (Glides.Glide d : landed) {
            assertTrue(d.damage() > 0, "yaw " + d.yaw());
            double[] e = d.end();
            g.forEach((x, y, z, feetY, ticks) -> assertFalse(x == Math.floor(e[0]) && z == Math.floor(e[2]) && ticks == d.ticks(),
                    "a cell from the dive at yaw " + d.yaw()));
        }
        // with damage allowed, they land
        Glides any = fan(w, wearing(w, 0.5, 60, 0.5), PLAIN);
        assertTrue(any.glide(45, 40).safe());
    }

    @Test
    void noElytraNoGlides() {
        World w = pillar(10);
        PlayerSim p = new PlayerSim(w, 0.5, 10, 0.5, 0);
        Glides g = fan(w, p, PLAIN);
        assertEquals(0, g.glides());
        assertEquals(0, g.cells());
        assertNull(g.best(new Goal.Block(0, 0, 40)));
    }

    /** A 5 × 5 platform 40 blocks out and 20 lower, over nothing: the best glide lands on it. */
    @Test
    void bestLandsInTheGoal() {
        World w = new World().fill(-2, -1, -3, 2, -1, 0, "stone").fill(-2, -21, 38, 2, -21, 42, "stone");
        Glides g = fan(w, wearing(w, 0.5, 0, -1.5), PLAIN);
        Glides.Glide b = g.best(new Goal.Area(-2, 38, 2, 42));
        assertNotNull(b);
        assertTrue(b.safe());
        double[] e = b.end();
        assertTrue(e[0] >= -2 && e[0] < 3 && e[2] >= 38 && e[2] < 43 && Math.abs(e[1] + 20) < 1e-6,
                "lands at " + e[0] + " " + e[1] + " " + e[2]);
        System.out.println("best glide to the platform: yaw " + b.yaw() + ", pitch " + b.pitch() + ", " + b.ticks() + " ticks");
    }

    @Test
    void bestIsNearestWhenNoneLandsInIt() {
        World w = pillar(10);
        Glides g = fan(w, wearing(w, 0.5, 10, 0.5), PLAIN);
        Goal far = new Goal.Block(40, 0, 1000);
        Glides.Glide b = g.best(far);
        assertNotNull(b);
        double bd = Math.hypot(40.5 - b.end()[0], 1000.5 - b.end()[2]);
        for (int i = 0; i < 72; i++)
            for (int j = 0; j < 13; j++) {
                Glides.Glide o = g.glide(i * 5F, -20 + j * 5F);
                if (o.safe()) assertTrue(Math.hypot(40.5 - o.end()[0], 1000.5 - o.end()[2]) >= bd - 1e-9);
            }
        assertTrue(b.end()[2] > 30, "toward the goal: " + b.end()[2]);
    }

    @Test
    void startsFromAGlide() {
        World w = pillar(5);
        double standing = farthest(fan(w, wearing(w, 0.5, 5, 0.5), PLAIN));
        World air = pillar(0);
        PlayerSim p = wearing(air, 0.5, 5, 0.5);
        p.fallFlying = true;
        p.pose = PlayerSim.Pose.FALL_FLYING;
        p.vy = 0;
        p.vz = 1;
        double gliding = farthest(fan(air, p, PLAIN));
        assertTrue(gliding > standing + 10, standing + " vs " + gliding);
    }

    /** Review Focus 4: slow falling with 40 ticks left is counted down along each glide, not kept or dropped. */
    @Test
    void slowFallingEndingMidGlideIsCounted() {
        World w = pillar(5);
        double[] far = new double[3];
        for (int k = 0; k < 3; k++) {
            PlayerSim p = wearing(w, 0.5, 5, 0.5);
            if (k > 0) {
                p.slowFalling = true;
                p.slowFallingTicks = k == 1 ? 40 : -1;
            }
            far[k] = farthest(fan(w, p, PLAIN));
        }
        assertTrue(far[0] < far[1] && far[1] < far[2], far[0] + " < " + far[1] + " < " + far[2]);
    }

    @Test
    void boxIsCapped() {
        assertArrayEquals(new int[]{-118, -32, -108, 138, 96, 148}, Glides.box(10, 64, 20, -64, 319));
        assertArrayEquals(new int[]{-128, -64, -128, 128, 0, 128}, Glides.box(0, -32, 0, -64, 0));
        World w = pillar(10);
        Glides g = Glides.of(w, new int[]{-500, -500, -500, 500, 500, 500}, wearing(w, 0.5, 10, 0.5), PLAIN);
        assertArrayEquals(new int[]{-128, -86, -128, 128, 42, 128}, g.box());
        g.forEach((x, y, z, feetY, ticks) -> assertTrue(Math.abs(x) <= 128 && Math.abs(z) <= 128));
        assertEquals(936, g.glides());
    }

    private static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();

    /** Review Focus 5: hilly terrain, a full box, the start 80 above the ground, one rocket: under 2 s of CPU. */
    @Test
    void atTheCapTakesUnderTwoSeconds() {
        // warm the code up first, as a game that has glided before has
        World small = pillar(10);
        fan(small, wearing(small, 0.5, 10, 0.5), new Glides.Options(1, 1, -1));

        World w = Terrain.generate(257, 13);
        int ground = 319;
        while (ground > -64) {
            BlockState b = w.get(128, ground, 128);
            if (b != null && !b.is(BlockState.AIR)) break;
            ground--;
        }
        PlayerSim p = wearing(w, 128.5, ground + 81, 128.5);
        long t0 = THREADS.getCurrentThreadCpuTime();
        Glides g = fan(w, p, new Glides.Options(1, 1, -1));
        long ms = (THREADS.getCurrentThreadCpuTime() - t0) / 1_000_000;
        System.out.println("glides at the cap: " + g.glides() + " glides, " + g.cells() + " landing spots, "
                + g.leftTheBox() + " left the box, " + ms + " ms of CPU (" + g.millis() + " ms wall)");
        assertEquals(936, g.glides());
        assertTrue(ms < 2000, ms + " ms");
        // the long case: slow falling 40 up, no rockets; most glides hover (their sink is under the 0.003 the game
        // zeroes) for all 600 ticks
        PlayerSim slow = wearing(w, 128.5, ground + 41, 128.5);
        slow.slowFalling = true;
        t0 = THREADS.getCurrentThreadCpuTime();
        Glides h = fan(w, slow, PLAIN);
        ms = (THREADS.getCurrentThreadCpuTime() - t0) / 1_000_000;
        System.out.println("hovering glides: " + h.cells() + " landing spots, " + h.leftTheBox() + " left the box, " + ms + " ms of CPU");
        assertTrue(ms < 2000, ms + " ms");
    }
}
