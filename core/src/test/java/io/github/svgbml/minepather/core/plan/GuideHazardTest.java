package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The planner never lets the body into lava, fire or the like (PlanSettings.avoidHazards), so the guide must not
 * stand anyone there either: a guide route through lava sent #goto into a lava-floored mineshaft it couldn't leave.
 */
class GuideHazardTest {
    static final int[] BOUNDS = {-10, -3, -3, 10, 5, 3};

    /** A corridor one block wide along x, with a roof, so there is no way round or over what lies in it. */
    static World corridor() {
        World w = new World().fill(-10, -1, -2, 10, 3, 2, "stone");
        w.fill(-10, 0, 0, 10, 1, 0, "air");
        return w;
    }

    @Test
    void lavaAcrossTheCorridorCutsIt() {
        World w = corridor();
        w.fill(-3, 0, 0, 3, 0, 0, "lava[level=6]");
        Goal.Block g = new Goal.Block(8, 0, 0);
        GuideMap m = new GuideMap(w, BOUNDS, GuideParams.of(g, 3, Set.of()));
        assertEquals(Double.POSITIVE_INFINITY, m.h(new PlayerSim(w, -7.5, 0, 0.5, 0)));
    }

    @Test
    void aGoalInABerryBushStillConnects() {
        // someone clicks on a berry bush: the search gets there, so the guide must too
        World w = corridor();
        w.fill(8, 0, 0, 8, 0, 0, "sweet_berry_bush[age=3]");
        Goal.Block g = new Goal.Block(8, 0, 0);
        GuideMap m = new GuideMap(w, BOUNDS, GuideParams.of(g, 3, Set.of()));
        assertTrue(m.h(new PlayerSim(w, -7.5, 0, 0.5, 0)) < Double.POSITIVE_INFINITY);
    }

    @Test
    void withHazardsAllowedTheLavaIsAFloorLikeAny() {
        // PlanSettings.avoidHazards off: the planner walks through, so the guide must lead there
        World w = corridor();
        w.fill(-3, 0, 0, 3, 0, 0, "lava[level=6]");
        Goal.Block g = new Goal.Block(8, 0, 0);
        GuideMap m = new GuideMap(w, BOUNDS, GuideParams.of(g, 3, Set.of()).withAvoidHazards(false));
        assertTrue(m.h(new PlayerSim(w, -7.5, 0, 0.5, 0)) < Double.POSITIVE_INFINITY);
        // and the cache tells the two apart
        GuideCache c = new GuideCache();
        GuideMap on = c.get(w, BOUNDS, GuideParams.of(g, 3, Set.of()));
        assertNotSame(on, c.get(w, BOUNDS, GuideParams.of(g, 3, Set.of()).withAvoidHazards(false)));
    }

    @Test
    void aLitCampfireFloorCutsTheCorridorAndAnOutOneOrMagmaDoesNot() {
        Goal.Block g = new Goal.Block(8, 0, 0);
        PlayerSim p = new PlayerSim(corridor(), -7.5, 0, 0.5, 0);
        for (String floor : new String[]{"campfire[lit=true]", "campfire[lit=false]", "magma_block"}) {
            // the floor of the corridor itself, from x -3 to 3: no way past without standing on it
            World w = corridor();
            w.fill(-3, -1, 0, 3, -1, 0, floor);
            p.world = w;
            double h = new GuideMap(w, BOUNDS, GuideParams.of(g, 3, Set.of())).h(p);
            // magma is safe to sneak over, and the planner sneaks
            if (floor.equals("campfire[lit=true]")) assertEquals(Double.POSITIVE_INFINITY, h, floor);
            else assertTrue(h < Double.POSITIVE_INFINITY, floor);
        }
    }

    @Test
    void anOpenCorridorConnects() {
        World w = corridor();
        Goal.Block g = new Goal.Block(8, 0, 0);
        GuideMap m = new GuideMap(w, BOUNDS, GuideParams.of(g, 3, Set.of()));
        assertTrue(m.h(new PlayerSim(w, -7.5, 0, 0.5, 0)) < Double.POSITIVE_INFINITY);
    }
}
