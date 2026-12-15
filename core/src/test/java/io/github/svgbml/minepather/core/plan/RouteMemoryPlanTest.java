package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.memory.RouteMemory;
import io.github.svgbml.minepather.core.memory.Section;
import io.github.svgbml.minepather.core.memory.Section.Kind;
import io.github.svgbml.minepather.core.memory.Section.Pos;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Route memory at the planner: a tree (a staircase of logs) between two roofs, and a second way up next to the
 * first roof. A remembered climb up the tree makes plans to both roofs go up it; a section leading away from the
 * goal changes nothing; a section whose blocks are gone is dropped.
 */
class RouteMemoryPlanTest {
    static final int[] BOUNDS = {-6, -2, -14, 26, 12, 14};
    /** On the first roof; on the second roof. */
    static final Goal.Block ROOF1 = new Goal.Block(16, 6, -6), ROOF2 = new Goal.Block(16, 6, 5);

    static World world() {
        World w = new World().fill(-6, -1, -14, 26, -1, 14, "stone");
        // the tree: up along x at z 0, feet from 1 to 6
        for (int k = 0; k < 6; k++) w.set(8 + k, k, 0, "oak_log");
        // the roofs, feet at 6: one on each side of the tree, three blocks of air between
        w.fill(12, 5, -9, 20, 5, -4, "bricks");
        w.fill(12, 5, 4, 20, 5, 9, "bricks");
        // the second, harder way up: stone steps with a gap between each, along x at z -11, a jump short of the
        // first roof's far side
        for (int k = 0; k < 6; k++) w.set(2 + 2 * k, k, -11, "stone");
        return w;
    }

    /** The tree's climb, as a goto up it would have remembered it. */
    static Section treeClimb() {
        List<Pos> at = new ArrayList<>();
        for (int k = 0; k < 6; k++) at.add(new Pos(8 + k, k + 1, 0));
        return new Section(Kind.UP_CLIMB, 1, 0, at, at.get(0), LocalDate.of(2026, 12, 12));
    }

    static RouteMemory remembering(Section... s) {
        RouteMemory m = new RouteMemory();
        m.add(List.of(s));
        return m;
    }

    static Plan plan(World w, Goal g, RouteMemory m) {
        PlanSettings s = new PlanSettings();
        s.timeBudgetMs = 4000;
        s.cpuTimeBudget = true;
        s.memory = m;
        return new Planner(w, BOUNDS, g, s, 20).plan(new PlayerSim(w, 0.5, 0, 0.5, 0));
    }

    /** The plan stood somewhere on the tree, at least three blocks up. */
    static boolean upTheTree(Plan p) {
        for (double[] e : p.predicted())
            if (Math.abs(e[2] - 0.5) < 0.9 && e[0] >= 8 && e[0] < 14 && e[1] >= 3) return true;
        return false;
    }

    static String where(Plan p) {
        StringBuilder sb = new StringBuilder(p.text());
        for (int i = 0; i < p.predicted().size(); i += 10) {
            double[] e = p.predicted().get(i);
            sb.append(String.format(java.util.Locale.ROOT, " (%.1f %.1f %.1f)", e[0], e[1], e[2]));
        }
        return sb.toString();
    }

    @Test
    void withoutMemoryTheFirstRoofIsReachedTheOtherWay() {
        Plan p = plan(world(), ROOF1, null);
        assertTrue(p.complete(), where(p));
        assertFalse(upTheTree(p), where(p));
        assertFalse(RouteMemory.follows(p.predicted(), List.of(treeClimb())));
    }

    @Test
    void aRememberedClimbTakesPlansToBothRoofsUpTheTree() {
        World w = world();
        for (Goal.Block g : new Goal.Block[]{ROOF1, ROOF2}) {
            RouteMemory m = remembering(treeClimb());
            Plan p = plan(w, g, m);
            assertTrue(p.complete(), g + ": " + where(p));
            assertTrue(upTheTree(p), g + ": " + where(p));
            List<Section> applied = m.applied(new Pos(g.x(), g.y(), g.z()));
            assertEquals(1, applied.size());
            assertTrue(RouteMemory.follows(p.predicted(), applied), "the plan leans on memory");
        }
    }

    @Test
    void aRememberedClimbDoesntSlowTheSearch() {
        // only the tree: the same way with or without memory, so the search should take about as long
        World w = world();
        for (int k = 0; k < 6; k++) w.set(2 + 2 * k, k, -11, "air");
        Plan without = plan(w, ROOF1, null), with = plan(w, ROOF1, remembering(treeClimb()));
        assertTrue(with.complete(), where(with));
        assertTrue(with.nodesExpanded() <= 2 * without.nodesExpanded() + 20,
                with.nodesExpanded() + " nodes with memory, " + without.nodesExpanded() + " without");
    }

    @Test
    void aSectionLeadingAwayFromTheGoalChangesNothing() {
        World w = world();
        Goal.Block away = new Goal.Block(-4, 0, 8); // on the ground, back past the start: the tree's top is further from it
        RouteMemory m = remembering(treeClimb());
        Plan with = plan(w, away, m), without = plan(w, away, null);
        assertTrue(with.complete(), where(with));
        assertTrue(m.applied(new Pos(away.x(), away.y(), away.z())).isEmpty());
        assertEquals(without.inputs(), with.inputs());
    }

    @Test
    void aStaleSectionIsDroppedAndThePlanStillSucceeds() {
        World w = world();
        for (int k = 0; k < 6; k++) w.set(8 + k, k, 0, "air"); // the tree was cut down
        RouteMemory m = remembering(treeClimb());
        Plan p = plan(w, ROOF1, m);
        assertTrue(p.complete(), where(p));
        assertTrue(m.isEmpty(), "the climb is gone from memory");
        assertTrue(m.takeChanged());
    }

    @Test
    void theCacheNeverMixesMapsWithAndWithoutMemory() {
        World w = world();
        GuideCache c = new GuideCache();
        RouteMemory m = new RouteMemory();
        GuideMap plain = c.get(w, BOUNDS, GuideParams.of(ROOF1, 3, Set.of()));
        GuideMap empty = c.get(w, BOUNDS, GuideParams.of(ROOF1, 3, Set.of()).withMemory(m));
        assertNotSame(plain, empty);
        assertSame(empty, c.get(w, BOUNDS, GuideParams.of(ROOF1, 3, Set.of()).withMemory(m)));
        m.add(List.of(treeClimb())); // now a section applies: a new map
        GuideMap biased = c.get(w, BOUNDS, GuideParams.of(ROOF1, 3, Set.of()).withMemory(m));
        assertNotSame(empty, biased);
        assertEquals(1, biased.applied.size());
        assertSame(biased, c.get(w, BOUNDS, GuideParams.of(ROOF1, 3, Set.of()).withMemory(m)));
        assertNotSame(biased, c.get(w, BOUNDS, GuideParams.of(ROOF1, 3, Set.of())));
        // the biased map rates the tree better than the plain one does
        PlayerSim onTree = new PlayerSim(w, 10.5, 3, 0.5, 0);
        assertTrue(biased.h(onTree) < plain.h(onTree));
    }
}
