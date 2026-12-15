package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SkipFinderTest {
    private static final int[] BOX = {-8, 56, -8, 16, 72, 60};

    /** Quick searches: the ways a skip can't take are given up on sooner. */
    private static PlanSettings settings() {
        PlanSettings s = new PlanSettings();
        s.timeBudgetMs = 500;
        return s;
    }

    /** The start of every leg as the map check had it: where its path begins. */
    private static List<double[]> starts(List<MapCheck.LegReport> legs) {
        List<double[]> out = new ArrayList<>();
        for (MapCheck.LegReport l : legs) out.add(l.path().get(0).clone());
        return out;
    }

    private static List<SkipFinder.Skip> skips(World w, List<Goal> points) {
        List<MapCheck.LegReport> legs = MapCheck.check(w, BOX, new PlayerSim(w, 0.5, 64, 0.5, 0f), points, settings());
        for (MapCheck.LegReport l : legs) assertTrue(l.made());
        return SkipFinder.find(w, BOX, starts(legs), points, legs, settings(), 60_000, () -> false);
    }

    @Test
    void findsTheShortcut() {
        // a U: up x = 0, across z = 10, down x = 4 to the finish, which lies 3 blocks across from checkpoint 1
        World w = new World();
        w.fill(0, 63, 0, 0, 63, 10, "stone");
        w.fill(1, 63, 10, 4, 63, 10, "stone");
        w.fill(4, 63, 4, 4, 63, 9, "stone");
        List<Goal> points = List.of(new Goal.Block(0, 64, 4), new Goal.Block(2, 64, 10), new Goal.Block(4, 64, 8),
                new Goal.Block(4, 64, 4));
        List<MapCheck.LegReport> legs = MapCheck.check(w, BOX, new PlayerSim(w, 0.5, 64, 0.5, 0f), points, settings());
        List<SkipFinder.Skip> found = SkipFinder.find(w, BOX, starts(legs), points, legs, settings(), 60_000, () -> false);
        SkipFinder.Skip skip = found.stream().filter(k -> k.from() == 1 && k.to() == 4).findFirst().orElseThrow(() -> new AssertionError(found.toString()));
        assertEquals(legs.get(1).ticks() + legs.get(2).ticks() + legs.get(3).ticks() - skip.ticks(), skip.saved());
        assertTrue(skip.saved() >= SkipFinder.MIN_SAVED);
        assertEquals(skip.ticks(), skip.path().size() - 1);
    }

    @Test
    void noSkipOnAStraightCourse() {
        World w = new World();
        w.fill(0, 63, 0, 0, 63, 24, "stone");
        assertTrue(skips(w, List.of(new Goal.Block(0, 64, 8), new Goal.Block(0, 64, 16), new Goal.Block(0, 64, 24))).isEmpty());
    }

    @Test
    void sortedBySaving() {
        // a walkway along z with two branches off to +x, a checkpoint at the end of each: both can be skipped
        World w = new World();
        w.fill(0, 63, 0, 0, 63, 24, "stone");
        w.fill(1, 63, 5, 7, 63, 5, "stone");
        w.fill(1, 63, 17, 5, 63, 17, "stone");
        List<SkipFinder.Skip> found = skips(w, List.of(new Goal.Block(7, 64, 5), new Goal.Block(0, 64, 11),
                new Goal.Block(5, 64, 17), new Goal.Block(0, 64, 24)));
        assertTrue(found.size() >= 2, found.toString());
        for (int i = 1; i < found.size(); i++) assertTrue(found.get(i - 1).saved() >= found.get(i).saved());
    }

    @Test
    void stopsAtItsBudget() {
        World w = new World();
        w.fill(0, 63, 0, 0, 63, 52, "stone");
        List<Goal> points = new ArrayList<>();
        List<MapCheck.LegReport> legs = new ArrayList<>();
        List<double[]> starts = new ArrayList<>();
        for (int k = 1; k <= SkipFinder.MAX_POINTS; k++) {
            points.add(new Goal.Block(0, 64, 4 * k));
            starts.add(new double[]{0.5, 64, 4 * (k - 1) + 0.5, 0});
            legs.add(new MapCheck.LegReport(true, 20, 0, "walk", false, List.of(starts.get(k - 1))));
        }
        long t0 = System.nanoTime();
        List<SkipFinder.Skip> found = SkipFinder.find(w, new int[]{-8, 56, -8, 8, 72, 60}, starts, points, legs, new PlanSettings(), 1000, () -> false);
        long ms = (System.nanoTime() - t0) / 1_000_000;
        assertTrue(ms < 3000, ms + " ms");
        assertTrue(found.isEmpty());
        points.add(new Goal.Block(0, 64, 56));
        assertThrows(IllegalArgumentException.class, () -> SkipFinder.find(w, BOX, starts, points, legs, new PlanSettings(), 1000, () -> false));
    }
}
