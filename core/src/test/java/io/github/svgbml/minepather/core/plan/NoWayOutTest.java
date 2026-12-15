package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The dripstone cave of the map batch (lab log, 2026-12-12): #goto dropped the player 3 blocks into a mineshaft whose
 * only way out was a jump the search couldn't make in time, and the player was stuck there. Here the pit's way out is
 * a sprint jump of 3 over lava under a ceiling two blocks up: the guide, which doesn't follow the jump arc, takes it
 * for a plain 3-block gap, but the head hits the ceiling and nobody clears it. The other way, round a chasm on the
 * plain, is longer, so the guide points into the pit.
 */
class NoWayOutTest {
    /**
     * A stone plain (stand height 3) with a chasm across it at z 9 to 13, except a bridge at x -12 to -10. The pit is
     * a corridor x 0 to 2, from z 4 on, 3 blocks below the plain; it goes on under the chasm (lava at z 9 to 11, a
     * ceiling at height 2 over it, a pillar up to 6 from the plain) and comes back up to the plain by steps at z 15 to 17.
     */
    static World pit() {
        World w = new World().fill(-12, -4, -2, 4, 2, 24, "stone");
        w.fill(-9, -4, 9, 4, 2, 13, "air");      // the chasm
        w.fill(0, -4, 9, 2, -1, 14, "stone");    // the pit's floor goes on under it
        w.fill(0, 0, 4, 2, 2, 16, "air");        // the pit
        w.fill(0, 0, 9, 2, 0, 11, "lava");
        w.fill(0, 2, 9, 2, 5, 11, "stone");      // the ceiling over the lava, too tall to stand on from the plain
        w.fill(0, 0, 15, 2, 0, 16, "stone");     // steps back up: 1, 2, then the plain at z 17
        w.fill(0, 1, 16, 2, 1, 16, "stone");
        return w;
    }

    static final Goal.Block GOAL = new Goal.Block(1, 3, 21);

    @Test
    void theGuideLeadsIntoThePit() {
        World w = pit();
        PlayerSim p = new PlayerSim(w, 1.5, 3, 0.5, 0);
        GuideMap m = new GuideMap(w, w.bounds(), GuideParams.of(GOAL, 3, java.util.Set.of()));
        // the first steps of the guide's route go down into the pit, not round by the bridge
        boolean down = m.route(p).stream().anyMatch(c -> c[1] < 1 && c[2] > 3 && c[2] < 9);
        assertTrue(down, "the guide doesn't go through the pit, so this test tests nothing");
    }

    @Test
    void gotoDoesNotDropIntoAPitItCantLeave() {
        World w = pit();
        PlanSettings ps = new PlanSettings();
        ps.timeBudgetMs = 1000;
        ps.cpuTimeBudget = true;
        RouteRunner.Result r = RouteRunner.run(w, new PlayerSim(w, 1.5, 3, 0.5, 0), GOAL, ps, System.out);
        System.out.println(r);
        assertTrue(r.reached(), r.toString());
    }
}
