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
        Goal.Block g = new Goal.Block(5, 0, 5);
        GuideMap a = c.get(w, BOUNDS, GuideParams.of(g, 3, Set.of()));
        assertSame(a, c.get(w, BOUNDS.clone(), GuideParams.of(g, 3, Set.of())));
        assertNotSame(a, c.get(w, BOUNDS, GuideParams.of(new Goal.Block(-5, 0, 5), 3, Set.of())));
    }

    /** A new goal, a ban or new effects search again, on the stand cells already found; a changed block finds them again. */
    @Test
    void theStandCellsAreKeptWhileTheBlocksAndTheAreaStay() {
        GuideCache c = new GuideCache();
        World w = ground(12);
        GuideMap a = c.get(w, BOUNDS, GuideParams.of(new Goal.Block(5, 0, 5), 3, Set.of()));
        GuideMap b = c.get(w, BOUNDS, GuideParams.of(new Goal.Block(-5, 0, 5), 3, Set.of()));
        assertNotSame(a, b);
        assertSame(a.cells, b.cells);
        GuideMap banned = c.get(w, BOUNDS, GuideParams.of(new Goal.Block(-5, 0, 5), 3, Set.of(new DeadEnds.Step(0, 0, 0, 1, 0, 0))));
        assertSame(a.cells, banned.cells);
        assertSame(a.cells, c.get(w, BOUNDS, GuideParams.of(new Goal.Block(-5, 0, 5), 3, Set.of()).withEffects(2, 0)).cells);
        // the same answers as a map made from scratch
        GuideMap fresh = new GuideMap(w, BOUNDS, GuideParams.of(new Goal.Block(-5, 0, 5), 3, Set.of()));
        assertArrayEquals(fresh.dist, b.dist);
        w.set(2, 0, 2, "stone");
        assertNotSame(a.cells, c.get(w, BOUNDS, GuideParams.of(new Goal.Block(-5, 0, 5), 3, Set.of())).cells);
        assertNotSame(a.cells, c.get(ground(12), new int[]{-9, -3, -10, 10, 5, 10}, GuideParams.of(new Goal.Block(-5, 0, 5), 3, Set.of())).cells);
    }

    /** #follow moves the goal every second: while the new goal fits in the last area, the area stays. */
    @Test
    void retargetKeepsTheArea() {
        GuideCache c = new GuideCache();
        int[] first = {0, 0, 0, 100, 50, 100};
        assertArrayEquals(first, c.area(first, new Goal.Block(50, 10, 50)));
        Goal.Block b = new Goal.Block(60, 10, 60);
        c.retarget(b, 8);
        assertArrayEquals(first, c.area(new int[]{10, 0, 10, 90, 40, 90}, b));
    }

    @Test
    void retargetToAFarGoalTakesANewArea() {
        GuideCache c = new GuideCache();
        int[] first = {0, 0, 0, 100, 50, 100};
        c.area(first, new Goal.Block(50, 10, 50));
        // within the area, but not 8 blocks inside its edge
        Goal.Block far = new Goal.Block(97, 10, 50);
        c.retarget(far, 8);
        int[] smaller = {50, 0, 10, 140, 40, 90};
        assertArrayEquals(smaller, c.area(smaller, far));
        // and one outside it
        Goal.Block out = new Goal.Block(300, 10, 50);
        c.retarget(out, 8);
        int[] there = {250, 0, 0, 350, 50, 100};
        assertArrayEquals(there, c.area(there, out));
    }

    @Test
    void otherBoundsBuildANewMap() {
        GuideCache c = new GuideCache();
        World w = ground(12);
        Goal.Block g = new Goal.Block(5, 0, 5);
        GuideMap a = c.get(w, BOUNDS, GuideParams.of(g, 3, Set.of()));
        assertNotSame(a, c.get(w, new int[]{-9, -3, -10, 10, 5, 10}, GuideParams.of(g, 3, Set.of())));
    }

    @Test
    void sameContentKeyReusesAcrossWorlds() {
        GuideCache c = new GuideCache();
        Goal.Block g = new Goal.Block(5, 0, 5);
        World w1 = ground(12), w2 = ground(12);
        w1.contentKey = 42;
        w2.contentKey = 42;
        GuideMap a = c.get(w1, BOUNDS, GuideParams.of(g, 3, Set.of()));
        assertSame(a, c.get(w2, BOUNDS, GuideParams.of(g, 3, Set.of())));
        World w3 = ground(12); // contentKey 0: never matched by key
        assertNotSame(a, c.get(w3, BOUNDS, GuideParams.of(g, 3, Set.of())));
    }

    /** A world changed in place (a door opened, walls put in) is another world: the maps made on it are rebuilt. */
    @Test
    void aWorldEditedInPlaceBuildsNewMaps() {
        GuideCache c = new GuideCache();
        World w = ground(12);
        Goal.Block g = new Goal.Block(5, 0, 5);
        PlayerSim p = new PlayerSim(w, 0.5, 0, 0.5, 0);
        int[] mb = {-12, -64, -12, 12, 319, 12};
        GuideMap a = c.get(w, BOUNDS, GuideParams.of(g, 3, Set.of()));
        CoarseMap r = c.coarse(w, mb, p, g, 3);
        assertSame(a, c.get(w, BOUNDS, GuideParams.of(g, 3, Set.of())));
        assertSame(r, c.coarse(w, mb, p, g, 3));
        w.set(2, 0, 2, "stone");
        assertNotSame(a, c.get(w, BOUNDS, GuideParams.of(g, 3, Set.of())));
        assertNotSame(r, c.coarse(w, mb, p, g, 3));
    }

    /** Near the bottom of the world (or its top) the rough map's area can't reach further down: it is kept all the same. */
    @Test
    void theRoughMapIsKeptNearTheBottomOfTheWorld() {
        GuideCache c = new GuideCache();
        World w = new World().fill(-12, -64, -12, 12, -64, 12, "bedrock");
        Goal.Block g = new Goal.Block(5, -63, 5);
        PlayerSim p = new PlayerSim(w, 0.5, -63, 0.5, 0);
        int[] mb = {-12, -64, -12, 12, 319, 12};
        CoarseMap r = c.coarse(w, mb, p, g, 3);
        assertSame(r, c.coarse(w, mb, p, g, 3));
        assertSame(r, c.coarse(w, mb, p, g, 3, false));
    }

    /** With more jump boost the rough map is another one: it reaches other floors. */
    @Test
    void theRoughMapIsMadeForTheJumpBoost() {
        GuideCache c = new GuideCache();
        World w = ground(12);
        Goal.Block g = new Goal.Block(5, 0, 5);
        PlayerSim p = new PlayerSim(w, 0.5, 0, 0.5, 0);
        int[] mb = {-12, -64, -12, 12, 319, 12};
        CoarseMap r = c.coarse(w, mb, p, g, 3);
        p.jumpBoost = 2;
        assertNotSame(r, c.coarse(w, mb, p, g, 3));
    }

    /** Standing on a block's edge, the middle of the body over nothing: the guide's route starts under the feet all the same. */
    @Test
    void theRouteStartsUnderTheBodyOnABlocksEdge() {
        World w = new World().fill(0, -1, -2, 8, -1, 2, "stone");
        Goal.Block g = new Goal.Block(6, 0, 0);
        GuideMap m = new GuideMap(w, BOUNDS, GuideParams.of(g, 3, Set.of()));
        PlayerSim p = new PlayerSim(w, -0.2, 0, 0.5, 0); // the middle over column -1, the body on column 0
        for (int k = 0; k < 3; k++) p.tick(io.github.svgbml.minepather.core.physics.Inputs.none(0));
        assertTrue(p.onGround);
        List<double[]> r = m.route(p);
        assertFalse(r.isEmpty());
        assertEquals(0, r.get(0)[0]);
        assertEquals(6, r.get(r.size() - 1)[0]);
    }

    @Test
    void areaKeepsTheBiggerBoxUntilItNoLongerFits() {
        GuideCache c = new GuideCache();
        Goal.Block g = new Goal.Block(40, 0, 0);
        int[] big = {-10, -3, -10, 10, 5, 10};
        assertArrayEquals(big, c.area(big, g));
        assertArrayEquals(big, c.area(new int[]{-5, -2, -5, 5, 4, 5}, g)); // fits: keep the old box
        int[] wider = {-5, -2, -5, 12, 4, 5};
        assertArrayEquals(wider, c.area(wider, g)); // sticks out: new box
        int[] small = {-1, 0, -1, 1, 1, 1};
        assertArrayEquals(small, c.area(small, new Goal.Block(0, 0, 40))); // other goal: reset
    }

    @Test
    void onlyTheSideFacingTheGoalIsAnExit() {
        World w = ground(12);
        Goal.Block g = new Goal.Block(40, 0, 0);
        GuideMap m = new GuideMap(w, BOUNDS, GuideParams.of(g, 3, Set.of()));
        PlayerSim back = new PlayerSim(w, -9.5, 0, 0.5, 0), front = new PlayerSim(w, 9.5, 0, 0.5, 0);
        assertTrue(m.h(back) > m.h(front), "back " + m.h(back) + " front " + m.h(front));
        PlayerSim backEdge = new PlayerSim(w, -9.5 - 0.5, 0, 0.5, 0); // column x=-10, the -x side
        PlayerSim frontEdge = new PlayerSim(w, 10.5, 0, 0.5, 0); // column x=10, the +x side
        assertFalse(m.atExit(backEdge));
        assertTrue(m.atExit(frontEdge));
    }

    @Test
    void planHeadsForTheGoalSide() {
        World w = ground(12);
        Goal.Block g = new Goal.Block(40, 0, 0);
        Plan plan = new Planner(w, BOUNDS, g, new PlanSettings(), 20).plan(new PlayerSim(w, -8.5, 0, 0.5, 0));
        List<double[]> pred = plan.predicted();
        assertFalse(pred.isEmpty(), plan.text());
        assertTrue(pred.get(pred.size() - 1)[0] > 0, plan.text() + " ends at x=" + pred.get(pred.size() - 1)[0]);
    }
}
