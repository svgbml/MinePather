package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The jump and run numbers the guide map plans with, without effects, with jump boost II and with speed II. */
class JumpProfileTest {
    /** Without effects: the measured jump, 1.2522 high, back down on tick 12, 5.3 blocks flat, 0.36 a tick at most. */
    @Test
    void plain() {
        JumpProfile p = JumpProfile.of(0, 0);
        assertSame(JumpProfile.PLAIN, p);
        assertTrue(p.plain);
        assertEquals(1.2522, p.peak, 1e-4);
        assertEquals(GuideMap.JUMP_PEAK, p.peak, 1e-3);
        assertEquals(12, p.land);
        assertEquals(GuideMap.MAX_SPEED, p.maxSpeed, 1e-12);
        assertEquals(5.3, p.reach(0), 1e-9);
        assertEquals(0, p.reach(1.3)); // higher than the jump: no reach at all
        assertTrue(p.reach(1) < p.reach(0) && p.reach(-2) > p.reach(0));
        assertEquals(peakInSim(0), p.peak, 1e-4);
    }

    /** Jump boost II starts the jump at 0.62: twice as high, longer in the air, so further; running is no faster. */
    @Test
    void jumpBoostTwo() {
        JumpProfile p = JumpProfile.of(2, 0);
        assertTrue(!p.plain);
        assertEquals(2, p.jumpBoost());
        assertEquals(2.5168, p.peak, 1e-4);
        assertEquals(16, p.land);
        assertEquals(GuideMap.MAX_SPEED, p.maxSpeed, 1e-12);
        assertTrue(p.peak > JumpProfile.PLAIN.peak);
        assertTrue(p.reach(0) > JumpProfile.PLAIN.reach(0));
        assertTrue(p.reach(2) > 0); // a two-block step up, out of reach without the boost
        assertEquals(0, JumpProfile.PLAIN.reach(2));
        assertEquals(peakInSim(2), p.peak, 1e-4);
    }

    /** Speed II: 40% faster running and 40% more travel per jump, but the jump is no higher. */
    @Test
    void speedTwo() {
        JumpProfile p = JumpProfile.of(0, 2);
        assertEquals(2, p.speed());
        assertEquals(1.4, p.k, 1e-12);
        assertEquals(0.36 * 1.4, p.maxSpeed, 1e-12);
        assertEquals(JumpProfile.PLAIN.peak, p.peak, 1e-12);
        assertEquals(JumpProfile.PLAIN.land, p.land);
        assertEquals(1.4 * 3.7 + 1.6, p.reach(0), 1e-9);
        assertEquals(1.4 * JumpProfile.PLAIN.travel(20), p.travel(20), 1e-9);
    }

    /** The same effects give the same profile, and a player's effects pick it. */
    @Test
    void sharedPerEffects() {
        assertSame(JumpProfile.of(2, 0), JumpProfile.of(2, 0));
        PlayerSim s = new PlayerSim(new World(), 0.5, 0, 0.5, 0);
        s.jumpBoost = 2;
        assertSame(JumpProfile.of(2, 0), JumpProfile.of(s));
        assertSame(JumpProfile.PLAIN, JumpProfile.of(0, -1)); // a negative speed counts as none
    }

    /**
     * At 6 food or less (or with sprinting off) the travel table is the physics' walking jump: about 2 blocks by the
     * landing tick, so a 2-block gap (1.4 of travel) is in reach and a 3-block one (2.4) is not.
     */
    @Test
    void walkingIsItsOwnProfile() {
        PlayerSim s = new PlayerSim(new World(), 0.5, 0, 0.5, 0);
        s.food = 6;
        JumpProfile walk = JumpProfile.of(s, false);
        assertTrue(!walk.plain);
        assertTrue(walk.key.walk());
        assertSame(walk, JumpProfile.of(s, false));
        s.food = 20;
        assertSame(walk, JumpProfile.of(s, true)); // sprinting turned off walks the same
        assertSame(JumpProfile.PLAIN, JumpProfile.of(s, false));
        assertEquals(JumpProfile.PLAIN.peak, walk.peak, 1e-12);
        assertEquals(2.0, walk.travel(12), 0.1);
        assertTrue(walk.maxSpeed < GuideMap.MAX_SPEED && walk.maxSpeed >= 0.2159, "" + walk.maxSpeed);
        assertTrue(walk.reach(0) >= 3 && walk.reach(0) < 4, "" + walk.reach(0));
        assertTrue(walk.travel(30) > walk.travel(20) && walk.travel(30) < JumpProfile.PLAIN.travel(30));
    }

    /** The top of a standing jump in the physics, with jump boost at {@code level}. */
    private static double peakInSim(int level) {
        PlayerSim p = new PlayerSim(new World().fill(-2, -1, -2, 2, -1, 2, "stone"), 0.5, 0, 0.5, 0);
        p.jumpBoost = level;
        double top = 0;
        for (int i = 0; i < 30; i++) {
            p.tick(Inputs.none(0).withJump(i == 0));
            top = Math.max(top, p.y);
        }
        return top;
    }
}
