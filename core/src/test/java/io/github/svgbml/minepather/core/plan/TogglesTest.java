package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The settings that take kinds of doors and jumps away from the route (#toggle), and #alternative's walls. */
class TogglesTest {
    static PlanSettings settings() {
        PlanSettings s = new PlanSettings();
        s.timeBudgetMs = 3000;
        s.cpuTimeBudget = true;
        return s;
    }

    static Plan plan(World w, int[] bounds, double x, double y, double z, Goal g, PlanSettings s) {
        PlayerSim start = new PlayerSim(w, x, y, z, 0);
        Plan plan = new Planner(w, bounds, g, s, 20).plan(start);
        if (plan.complete()) {
            PlayerSim p = start.copy();
            for (Inputs in : plan.inputs()) p.tick(in);
            assertTrue(g.reached(p), "replay ends at " + p.x + " " + p.y + " " + p.z);
        }
        return plan;
    }

    /** A 1-block neo: a wall across the run-up, the landing just behind it, nothing to walk round on. */
    static World neo() {
        return new World().fill(0, 63, -3, 0, 63, -1, "stone").fill(-4, 64, 0, 0, 67, 0, "stone").fill(0, 63, 1, 0, 63, 1, "stone");
    }

    static final int[] NEO_BOX = {-6, 60, -6, 4, 70, 4};

    @Test
    void neoOnlyWhenNeosAndAirTurnsAreOn() {
        Goal.Block g = new Goal.Block(0, 64, 1);
        assertTrue(plan(neo(), NEO_BOX, 0.5, 64, -2.5, g, settings()).complete(), "a neo with everything on");
        PlanSettings s = settings();
        s.allowNeos = false;
        assertFalse(plan(neo(), NEO_BOX, 0.5, 64, -2.5, g, s).complete(), "no neo with neos off");
        s = settings();
        s.allowAirTurns = false;
        assertFalse(plan(neo(), NEO_BOX, 0.5, 64, -2.5, g, s).complete(), "no neo without turns in the air");
    }

    /**
     * A tunnel 2.5 blocks high (a ceiling of top slabs) with a 2-block gap in its floor: a jump over it bumps the head
     * at its top, and a run without a jump falls in.
     */
    static World tunnel() {
        return new World().fill(-2, 0, 0, 12, 0, 0, "stone").fill(4, 0, 0, 5, 0, 0, "air")
                .fill(-2, 0, -1, 12, 4, -1, "stone").fill(-2, 0, 1, 12, 4, 1, "stone").fill(-2, 3, 0, 12, 3, 0, "stone_slab[type=top]");
    }

    @Test
    void headhitterOnlyWhenAllowed() {
        Goal.Block g = new Goal.Block(10, 1, 0);
        World w = tunnel();
        Plan on = plan(w, w.bounds(), 0.5, 1, 0.5, g, settings());
        assertTrue(on.complete(), "jumps the gap under the ceiling: " + on.text() + " " + java.util.Arrays.toString(w.bounds()) + " " + w.get(4, 0, 0));
        PlanSettings s = settings();
        s.allowHeadHitters = false;
        assertFalse(plan(w, w.bounds(), 0.5, 1, 0.5, g, s).complete(), "no jump that hits the head");
    }

    @Test
    void avoidWallsTheRouteButNotItsEnds() {
        Barriers b = new Barriers();
        List<double[]> path = new ArrayList<>();
        for (int x = 0; x <= 20; x++) path.add(new double[]{x + 0.5, 1, 0.5});
        assertTrue(b.avoid(path, 0, List.of(new double[]{0.5, 1, 0.5}, new double[]{20.5, 1, 0.5})) > 0);
        assertFalse(b.has(3, 1, 0), "spared near the start");
        assertTrue(b.has(4, 1, 0) && b.has(10, 1, -1) && b.has(10, 1, 1) && b.has(10, 4, 0));
        assertFalse(b.has(10, 1, 2), "one column either side only");
        assertFalse(b.has(17, 1, 0), "spared near the goal");
        assertEquals(0, b.avoid(path, 0, List.of(new double[]{0.5, 1, 0.5}, new double[]{20.5, 1, 0.5})), "walled already");
    }

    @Test
    void theNextRouteGoesRoundTheOldOne() {
        World w = new World().fill(-5, 0, -10, 25, 0, 10, "stone");
        Goal.Block g = new Goal.Block(20, 1, 0);
        Plan first = plan(w, w.bounds(), 0.5, 1, 0.5, g, settings());
        assertTrue(first.complete());
        Barriers b = new Barriers();
        b.avoid(first.predicted(), 0, List.of(new double[]{0.5, 1, 0.5}, new double[]{20.5, 1, 0.5}));
        World walled = new World().fill(-5, 0, -10, 25, 0, 10, "stone");
        b.apply(walled);
        PlanSettings s = settings();
        s.barriers = b;
        Plan second = plan(walled, w.bounds(), 0.5, 1, 0.5, g, s);
        assertTrue(second.complete(), second.text());
        assertTrue(second.predicted().stream().anyMatch(q -> Math.abs(q[2] - 0.5) > 2), "went round");
    }

    /** A straight route along x at z, from x = 0 to 20, one point a block. */
    private static List<double[]> line(double z) {
        List<double[]> path = new ArrayList<>();
        for (int x = 0; x <= 20; x++) path.add(new double[]{x + 0.5, 1, z});
        return path;
    }

    @Test
    void undoLiftsTheLastWalls() {
        Barriers b = new Barriers();
        int first = b.avoid(line(0.5), 0, List.of());
        long firstKey = b.cellsKey();
        int changes = b.changes();
        int second = b.avoid(line(10.5), 0, List.of());
        assertTrue(first > 0 && second > 0);
        assertEquals(first + second, b.size());
        assertTrue(b.changes() > changes);
        changes = b.changes();
        assertEquals(second, b.undo());
        assertTrue(b.changes() > changes, "an undo is a change too");
        assertEquals(first, b.size());
        assertFalse(b.has(10, 1, 10) || b.has(10, 4, 11), "the second's walls are gone");
        assertTrue(b.has(10, 1, 0) && b.has(10, 4, 1), "the first's stay");
        assertEquals(firstKey, b.cellsKey());
        assertEquals(first, b.undo());
        assertEquals(0, b.size());
        assertTrue(b.isEmpty());
        assertEquals(0, b.undo(), "nothing left to undo");
        // walls can be made again where they were lifted
        assertEquals(first, b.avoid(line(0.5), 0, List.of()));
    }

    @Test
    void undoKeepsLearnedWalls() {
        Barriers b = new Barriers();
        b.avoid(line(0.5), 0, List.of());
        List<double[]> plan = List.of(new double[]{4.5, 1, 20.5}, new double[]{5.2, 1, 20.5}, new double[]{6.0, 1, 20.5});
        b.miss(plan, 0, 4.6, 1, 20.5);
        assertArrayEquals(new int[]{5, 1, 20}, b.miss(plan, 0, 4.6, 1, 20.5));
        b.avoid(line(10.5), 0, List.of());
        assertTrue(b.undo() > 0);
        assertTrue(b.undo() > 0);
        assertEquals(0, b.undo());
        assertEquals(1, b.size());
        assertTrue(b.has(5, 1, 20) && b.has(5, 4, 20), "the learned wall stays");
        List<Long> cells = new ArrayList<>();
        b.forEach(cells::add);
        assertEquals(Barriers.HIGH, cells.size());
        assertTrue(cells.contains(World.key(5, 2, 20)));
    }

    @Test
    void undoGivesTheOldKeyBack() {
        Barriers a = new Barriers(), b = new Barriers();
        a.avoid(line(0.5), 0, List.of());
        b.avoid(line(0.5), 0, List.of());
        b.avoid(line(10.5), 0, List.of());
        assertNotEquals(a.cellsKey(), b.cellsKey());
        b.undo();
        assertEquals(a.cellsKey(), b.cellsKey());
        // and a world the walls go into is the same content as with only the first
        World wa = new World().fill(-5, 0, -5, 25, 0, 15, "stone"), wb = new World().fill(-5, 0, -5, 25, 0, 15, "stone");
        wa.contentKey = wb.contentKey = 12345;
        a.apply(wa);
        b.apply(wb);
        assertEquals(wa.contentKey, wb.contentKey);
    }
}
