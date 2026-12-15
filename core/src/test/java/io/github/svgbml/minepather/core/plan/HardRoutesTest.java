package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Whole gotos on the {@link HardRoutes} maps, run the way the driver runs them (plan, play in the physics, replan),
 * so a goto that arrives is one the game can play. Each has a cap on the plans it may take: the long ways round
 * took several slow plans, or never arrived, with the box around player and goal alone.
 */
class HardRoutesTest {
    static RouteRunner.Result run(String name) {
        HardRoutes.Scenario s = HardRoutes.named(name);
        World w = s.world().get();
        PlanSettings ps = s.settings();
        ps.timeBudgetMs = 2000;
        ps.cpuTimeBudget = true; // the same search however busy the machine is
        return RouteRunner.run(w, s.player(w), s.goal(), ps, null);
    }

    /** Priority 1: tight jumps, neos, single-block landings, and a guide that is wrong about a jump. */
    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "neo-chain,      2",
            "pillar-line,    2",
            "spiral-tower,   2",
            "house-to-roof,  2",
            "ravine-bridge,  2",
            // three tunnels with pits the guide map thinks a jump clears: the goto bans the jump and goes round
            "tunnel-lies,    8",
    })
    void hardJumps(String name, int maxPlans) {
        RouteRunner.Result r = run(name);
        assertTrue(r.reached(), name + ": " + r);
        assertTrue(r.plans() <= maxPlans, name + " took " + r.plans() + " plans: " + r);
    }

    /**
     * Priority 2: long ways round, start and goal close together or far apart. Before the rough map, basement-140
     * found no way at all, far-wall gave up after 40 plans, and wall-120 took 3 plans and 4 s of planning.
     */
    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "wall-60,       2",
            "wall-120,      2",
            "basement-70,   2",
            "basement-140,  2",
            "far-wall,      3",
            "switchbacks,   2",
            "forest-200,    3",
    })
    void longWaysRound(String name, int maxPlans) {
        RouteRunner.Result r = run(name);
        assertTrue(r.reached(), name + ": " + r);
        assertTrue(r.plans() <= maxPlans, name + " took " + r.plans() + " plans: " + r);
    }

    /** A lake 30 across, 3 deep, from shore to shore: a swim the whole way, in one plan. */
    @Test
    void swimsAcrossALake() {
        RouteRunner.Result r = run("lake");
        assertTrue(r.reached(), "lake: " + r);
        assertTrue(r.plans() <= 2, "lake took " + r.plans() + " plans: " + r);
    }
}
