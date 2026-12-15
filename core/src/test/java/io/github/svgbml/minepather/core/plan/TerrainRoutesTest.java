package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Whole gotos on {@link Terrain} maps (hills, cliffs, a river between high banks, lakes, a village), each one a goto
 * that {@link RandomRoutes} once found missed or took many plans, run the way the driver runs them.
 */
class TerrainRoutesTest {
    @ParameterizedTest(name = "{0}")
    @CsvSource({
            // the rough map's area ended in the river, and the water there looked like a way out
            "river-at-edge,    2, 27, 71, 185, 249, 61, 79,  2",
            // the upper floor of a village house: the guide took the drop through the ladder hole for a plain fall
            // and the search tried every spot upstairs first (29 plans, missed)
            "ladder-down,      3, 332, 76, 232, 144, 66, 278, 2",
            // no way to the goal inside the rough map's area: the end of the map counted as a way out, and the player
            // walked off it
            "map-end,          5, 369, 71, 143, 215, 69, 98, 3",
            // past the guide's box h was the straight line: the search went into a river it can't leave (41 plans, missed)
            "river-past-box,   5, 73, 67, 212, 338, 72, 133, 3",
    })
    void route(String name, long seed, int sx, int sy, int sz, int gx, int gy, int gz, int maxPlans) {
        World w = Terrain.generate(384, seed);
        PlanSettings ps = new PlanSettings();
        ps.timeBudgetMs = 2000;
        ps.cpuTimeBudget = true; // the same search however busy the machine is
        RouteRunner.Result r = RouteRunner.run(w, new PlayerSim(w, sx + 0.5, sy, sz + 0.5, 0), new Goal.Block(gx, gy, gz), ps, null);
        assertTrue(r.reached(), name + ": " + r);
        assertTrue(r.plans() <= maxPlans, name + " took " + r.plans() + " plans: " + r);
    }

    /**
     * Into and out of a village house with closed doors (glass panes for windows: the doors are the only way). The
     * planner plans in the same map with its doors open, as the driver plans with doors on; playing, the doors ahead
     * are opened as the driver opens them.
     */
    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "out-downstairs,  333, 72, 233, 144, 66, 278",
            "out-upstairs,    332, 76, 232, 144, 66, 278",
            "in-downstairs,   144, 66, 278, 333, 72, 234",
    })
    void throughDoors(String name, int sx, int sy, int sz, int gx, int gy, int gz) {
        World w = Terrain.generate(384, 3, "false"), open = Terrain.generate(384, 3, "true");
        PlanSettings ps = new PlanSettings();
        ps.timeBudgetMs = 2000;
        ps.cpuTimeBudget = true;
        RouteRunner.Result r = RouteRunner.run(w, open, new PlayerSim(w, sx + 0.5, sy, sz + 0.5, 0), new Goal.Block(gx, gy, gz), ps, null);
        assertTrue(r.reached(), name + ": " + r);
        assertTrue(r.plans() <= 2, name + " took " + r.plans() + " plans: " + r);
        int opened = 0;
        for (int x = 330; x <= 336; x++)
            for (int z = 230; z <= 236; z++)
                if (w.get(x, 72, z) != null && w.get(x, 72, z).name.endsWith("_door")) {
                    assertEquals("true", w.get(x, 72, z).prop("open", "false"), "door at " + x + " 72 " + z);
                    assertEquals("true", w.get(x, 73, z).prop("open", "false"), "upper half at " + x + " 73 " + z);
                    opened++;
                }
        assertEquals(1, opened);
    }

    /** With doors off (a map whose doors can't be used) a closed door is a wall: the house has no way out. */
    @Test
    void closedDoorIsAWallWithDoorsOff() {
        World w = Terrain.generate(384, 3, "false");
        PlanSettings ps = new PlanSettings();
        ps.timeBudgetMs = 1000;
        ps.cpuTimeBudget = true;
        RouteRunner.Result r = RouteRunner.run(w, new PlayerSim(w, 333.5, 72, 233.5, 0), new Goal.Block(144, 66, 278), ps, null);
        assertFalse(r.reached(), r.toString());
        assertTrue(Math.abs(r.end()[0] - 333.5) < 3 && Math.abs(r.end()[2] - 233.5) < 3, "left the house: " + r);
    }

    /**
     * The rough map's search takes each node out of the queue once: compared as doubles against the floats it
     * keeps, a distance that rounded up passed again and again, and the copies multiplied (37 million expansions
     * for 177 thousand nodes, 10 s and out of memory on a 384 map).
     */
    @Test
    void roughMapExpandsEachNodeOnce() {
        World w = Terrain.generate(384, 1);
        Goal.Block g = new Goal.Block(72, 69, 92);
        PlayerSim p = new PlayerSim(w, 130.5, 69, 296.5, 0);
        CoarseMap c = new CoarseMap(w, w.bounds(), g, 3, p);
        assertTrue(c.reachesGoal(p));
        assertTrue(c.expansions <= c.nodes(), c.expansions + " expansions for " + c.nodes() + " nodes");
    }
}
