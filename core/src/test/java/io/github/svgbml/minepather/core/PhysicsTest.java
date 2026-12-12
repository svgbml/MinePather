package io.github.svgbml.minepather.core;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Known vanilla numbers (minecraft.wiki, parkour community). */
class PhysicsTest {

    static World flat() {
        return new World().fill(-5, -1, -5, 5, -1, 400, "stone");
    }

    static double run(PlayerSim p, Inputs in, int ticks) {
        double prevZ = p.z;
        for (int i = 0; i < ticks; i++) {
            prevZ = p.z;
            p.tick(in);
        }
        return (p.z - prevZ) * 20; // last tick's speed in m/s
    }

    @Test
    void jumpHeightsPerTick() {
        PlayerSim p = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
        double[] expected = {0.41999998688698, 0.7531999805212, 1.00133597911214, 1.16610926093821,
                1.24918707874468, 1.25220334025373, 1.17675927506424, 1.02442408821369,
                0.79673560066871, 0.49520087700592, 0.1212968405392, 0.0};
        for (int i = 0; i < expected.length; i++) {
            p.tick(Inputs.none(0).withJump(i == 0));
            assertEquals(expected[i], p.y, 1e-9, "tick " + (i + 1));
        }
    }

    @Test
    void groundSpeeds() {
        assertEquals(4.317, run(new PlayerSim(flat(), 0.5, 0, 0.5, 0), Inputs.walk(0), 100), 0.001);
        assertEquals(5.612, run(new PlayerSim(flat(), 0.5, 0, 0.5, 0), Inputs.sprint(0), 100), 0.001);
        assertEquals(1.295, run(new PlayerSim(flat(), 0.5, 0, 0.5, 0), Inputs.walk(0).withSneak(true), 100), 0.001);
    }

    @Test
    void sprintJumpAverage() {
        PlayerSim p = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
        run(p, Inputs.sprint(0).withJump(true), 100);
        double z0 = p.z;
        run(p, Inputs.sprint(0).withJump(true), 300);
        assertEquals(7.127, (p.z - z0) / 300 * 20, 0.01);
    }

    @Test
    void ladderClimb() {
        World w = flat().fill(0, 0, 1, 0, 20, 1, "stone").fill(0, 0, 0, 0, 20, 0, "ladder[facing=north]");
        PlayerSim p = new PlayerSim(w, 0.5, 0, 0.5, 0);
        double y0 = 0;
        for (int i = 0; i < 60; i++) {
            y0 = p.y;
            p.tick(Inputs.walk(0));
        }
        assertEquals(2.35, (p.y - y0) * 20, 0.01);
    }

    @Test
    void fallDamageAndHazards() {
        PlayerSim p = new PlayerSim(flat(), 0.5, 10, 0.5, 0);
        run(p, Inputs.none(0), 40);
        assertEquals(7, p.lastFallDamage);
        World w = flat().set(0, 0, 2, "cactus");
        PlayerSim q = new PlayerSim(w, 0.5, 0, 0.5, 0);
        run(q, Inputs.walk(0), 20);
        assertTrue(q.hazard);
    }

    @Test
    void speedIsReasonable() {
        PlayerSim p = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
        long t = System.nanoTime();
        for (int i = 0; i < 20000; i++) {
            if (p.z > 390) p = new PlayerSim(p.world, 0.5, 0, 0.5, 0);
            p.tick(Inputs.sprint(0).withJump(true));
        }
        double perSecond = 20000 / ((System.nanoTime() - t) / 1e9);
        System.out.printf("physics: %.0f ticks/s%n", perSecond);
        assertTrue(perSecond > 20000);
    }
}
