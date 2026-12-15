package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** #path forward's goal: the farthest spot the forward search reaches, in a strip along the view. */
class GoalPickTest {
    static Goal.Block pick(World w, float yaw, int blocks) {
        PlayerSim p = new PlayerSim(w, 0.5, 0, 0.5, yaw);
        p.onGround = true;
        Reach r = Reach.of(w, Reach.box(0, 0, 0, -64, 319), p, new PlanSettings(), 20, blocks * 20);
        return GoalPick.forward(r, p.x, p.z, yaw, blocks);
    }

    static World flat() {
        return new World().fill(-100, -1, -100, 100, -1, 100, "grass_block");
    }

    @Test
    void forwardOnFlatGround() {
        Goal.Block g = pick(flat(), 0, 64);
        assertNotNull(g);
        assertTrue(g.z() >= 62 && g.z() <= 64, "" + g);
        assertTrue(Math.abs(g.x()) <= 3, "" + g);
        assertEquals(0, g.y());
    }

    @Test
    void forwardFollowsTheYaw() {
        // yaw 90 looks along -x
        Goal.Block g = pick(flat(), 90, 64);
        assertNotNull(g);
        assertTrue(g.x() <= -62 && g.x() >= -64, "" + g);
        assertTrue(Math.abs(g.z()) <= 3, "" + g);
    }

    @Test
    void forwardStopsBeforeACliffItCantClimb() {
        // a wall 10 high right across the view, 30 blocks ahead, with floor behind it
        World w = flat().fill(-100, 0, 30, 100, 9, 30, "stone");
        Goal.Block g = pick(w, 0, 64);
        assertNotNull(g);
        assertTrue(g.z() <= 29, "" + g);
        assertTrue(g.z() >= 27, "" + g);
    }

    @Test
    void forwardTakesTheFarSideOfAGap() {
        // a gap 3 blocks wide at 20 is jumped
        World w = flat().fill(-100, -1, 20, 100, -1, 22, "air");
        Goal.Block g = pick(w, 0, 64);
        assertNotNull(g);
        assertTrue(g.z() > 22, "" + g);
        assertTrue(g.z() >= 62, "" + g);
    }

    @Test
    void nothingAheadIsNull() {
        // the floor ends at your feet
        World w = new World().fill(-100, -1, -100, 100, -1, 0, "grass_block");
        assertNull(pick(w, 0, 64));
    }
}
