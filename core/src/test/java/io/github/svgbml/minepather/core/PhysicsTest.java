package io.github.svgbml.minepather.core;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.Blocks;
import io.github.svgbml.minepather.core.world.Ctx;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
    void slowFallingLandsWithoutDamage() {
        PlayerSim p = new PlayerSim(flat(), 0.5, 30, 0.5, 0);
        p.slowFalling = true;
        for (int i = 0; i < 2000 && !p.onGround; i++) p.tick(Inputs.none(0));
        assertTrue(p.onGround);
        assertEquals(0, p.totalFallDamage);
    }

    @Test
    void slownessStopsYouButNeverTurnsYouRound() {
        for (int level : new int[]{7, 10, 256}) {
            PlayerSim p = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
            p.slowness = level;
            run(p, Inputs.walk(0), 20);
            assertEquals(0.5, p.z, 1e-9, "slowness " + level);
        }
    }

    @Test
    void litCampfireHurtsAnyBodyOverItsBlock() {
        // standing on a slab beside the campfire, hanging over its block but not on it
        for (String lit : new String[]{"true", "false"}) {
            World w = flat().set(-1, 0, 0, "stone_slab").set(0, 0, 0, "campfire[lit=" + lit + "]");
            PlayerSim p = new PlayerSim(w, -0.2, 0.5, 0.5, 0);
            run(p, Inputs.none(0), 5);
            assertEquals(0.5, p.y, 1e-9);
            assertEquals(lit.equals("true"), p.hazard, "lit=" + lit);
        }
    }

    @Test
    void underWaterIsOneTickBehindTheEye() {
        World w = flat().fill(-2, 0, -2, 2, 3, 2, "water");
        PlayerSim p = new PlayerSim(w, 0.5, 5, 0.5, 0);
        int eye = -1, under = -1;
        for (int t = 1; t <= 400 && under < 0; t++) {
            p.tick(Inputs.none(0));
            if (eye < 0 && p.eyeInWater) eye = t;
            if (p.underWater) under = t;
        }
        assertTrue(eye > 0);
        assertEquals(eye + 1, under);
    }

    @Test
    void lavaIsNoticedAtTheStartOfTheNextTick() {
        // checkFallDamage looks at water again mid-move, not lava: in lava means where the tick started
        World w = flat().fill(-2, 0, -2, 2, 0, 2, "lava");
        double top = w.fluidHeight(0, 0, 0, "lava");
        PlayerSim p = new PlayerSim(w, 0.5, 1.5, 0.5, 0);
        double before = p.y;
        for (int t = 0; t < 40 && !p.inLava; t++) {
            before = p.y;
            p.tick(Inputs.none(0));
        }
        assertTrue(p.inLava);
        assertTrue(before + 0.001 <= top, "the tick began above the lava, at " + before);
    }

    @Test
    void hangingScaffoldingHasItsBottomForAnyoneAboveItsBase() {
        BlockState st = BlockState.parse("scaffolding[distance=1,bottom=true]");
        assertFalse(Blocks.collision(new World(), 0, 0, 0, st, new Ctx(0.05, false, 0)).isEmpty());
        assertFalse(Blocks.collision(new World(), 0, 0, 0, st, new Ctx(0, false, 0)).isEmpty());
        assertTrue(Blocks.collision(new World(), 0, 0, 0, st, new Ctx(-0.5, false, 0)).isEmpty());
    }

    @Test
    void onlyThePlantRootsArePassable() {
        for (String n : new String[]{"crimson_roots", "warped_roots", "hanging_roots"}) assertTrue(Blocks.noCollision(n), n);
        for (String n : new String[]{"mangrove_roots", "muddy_mangrove_roots"}) assertFalse(Blocks.noCollision(n), n);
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
