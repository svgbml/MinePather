package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class GuideCacheTest {
    static final int[] BOUNDS = {-10, -3, -10, 10, 5, 10};

    static World ground(int size) {
        return new World().fill(-size, -1, -size, size, -1, size, "grass_block");
    }

    @Test
    void sameInputsReuseTheMap() {
        GuideCache c = new GuideCache();
        World w = ground(12);
        Goal g = new Goal(5, 0, 5);
        GuideMap a = c.get(w, BOUNDS, g, 3, Set.of());
        assertSame(a, c.get(w, BOUNDS.clone(), g, 3, Set.of()));
        assertNotSame(a, c.get(w, BOUNDS, new Goal(-5, 0, 5), 3, Set.of()));
    }

    @Test
    void otherBoundsBuildANewMap() {
        GuideCache c = new GuideCache();
        World w = ground(12);
        Goal g = new Goal(5, 0, 5);
        GuideMap a = c.get(w, BOUNDS, g, 3, Set.of());
        assertNotSame(a, c.get(w, new int[]{-9, -3, -10, 10, 5, 10}, g, 3, Set.of()));
    }

    @Test
    void sameContentKeyReusesAcrossWorlds() {
        GuideCache c = new GuideCache();
        Goal g = new Goal(5, 0, 5);
        World w1 = ground(12), w2 = ground(12);
        w1.contentKey = 42;
        w2.contentKey = 42;
        GuideMap a = c.get(w1, BOUNDS, g, 3, Set.of());
        assertSame(a, c.get(w2, BOUNDS, g, 3, Set.of()));
        World w3 = ground(12); // contentKey 0: never matched by key
        assertNotSame(a, c.get(w3, BOUNDS, g, 3, Set.of()));
    }

    @Test
    void areaKeepsTheBiggerBoxUntilItNoLongerFits() {
        GuideCache c = new GuideCache();
        Goal g = new Goal(40, 0, 0);
        int[] big = {-10, -3, -10, 10, 5, 10};
        assertArrayEquals(big, c.area(big, g));
        assertArrayEquals(big, c.area(new int[]{-5, -2, -5, 5, 4, 5}, g)); // fits: keep the old box
        int[] wider = {-5, -2, -5, 12, 4, 5};
        assertArrayEquals(wider, c.area(wider, g)); // sticks out: new box
        int[] small = {-1, 0, -1, 1, 1, 1};
        assertArrayEquals(small, c.area(small, new Goal(0, 0, 40))); // other goal: reset
    }

    @Test
    void onlyTheSideFacingTheGoalIsAnExit() {
        World w = ground(12);
        Goal g = new Goal(40, 0, 0);
        GuideMap m = new GuideMap(w, BOUNDS, g, 3, Set.of());
        PlayerSim back = new PlayerSim(w, -9.5, 0, 0.5, 0), front = new PlayerSim(w, 9.5, 0, 0.5, 0);
        assertTrue(m.h(back, g) > m.h(front, g), "back " + m.h(back, g) + " front " + m.h(front, g));
        PlayerSim backEdge = new PlayerSim(w, -9.5 - 0.5, 0, 0.5, 0); // column x=-10, the -x side
        PlayerSim frontEdge = new PlayerSim(w, 10.5, 0, 0.5, 0); // column x=10, the +x side
        assertFalse(m.atExit(backEdge, g));
        assertTrue(m.atExit(frontEdge, g));
    }

    @Test
    void planHeadsForTheGoalSide() {
        World w = ground(12);
        Goal g = new Goal(40, 0, 0);
        Plan plan = new Planner(w, BOUNDS, g, new PlanSettings(), 20).plan(new PlayerSim(w, -8.5, 0, 0.5, 0));
        List<double[]> pred = plan.predicted();
        assertFalse(pred.isEmpty(), plan.status());
        assertTrue(pred.get(pred.size() - 1)[0] > 0, plan.status() + " ends at x=" + pred.get(pred.size() - 1)[0]);
    }
}
