package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MapCheckTest {
    private static final int[] BOX = {-8, 56, -8, 16, 72, 32};

    private static PlayerSim at(World w, double x, double z) {
        return new PlayerSim(w, x, 64, z, 0f);
    }

    /** A walkway along z at x = 0 from z = 0 to 20, and a branch along x at z = 5 out to x = 6. */
    private static World branch() {
        World w = new World();
        w.fill(0, 63, 0, 0, 63, 20, "stone");
        w.fill(1, 63, 5, 6, 63, 5, "stone");
        return w;
    }

    @Test
    void findsTheSkippableCheckpoint() {
        World w = branch();
        List<MapCheck.LegReport> r = MapCheck.check(w, BOX, at(w, 0.5, 0.5),
                List.of(new Goal.Block(6, 64, 5), new Goal.Block(0, 64, 20)), new PlanSettings());
        assertEquals(2, r.size());
        assertTrue(r.get(0).made() && r.get(1).made());
        assertTrue(r.get(0).bypassable());
        assertFalse(r.get(1).bypassable(), "the finish can't be skipped");
    }

    @Test
    void aNeededCheckpointIsNotSkippable() {
        World w = branch();
        List<MapCheck.LegReport> r = MapCheck.check(w, BOX, at(w, 0.5, 0.5),
                List.of(new Goal.Block(0, 64, 10), new Goal.Block(0, 64, 20)), new PlanSettings());
        assertTrue(r.get(0).made() && r.get(1).made());
        assertFalse(r.get(0).bypassable());
    }

    @Test
    void aMissingJumpIsNotMade() {
        World w = new World();
        w.fill(0, 63, 0, 0, 63, 3, "stone");
        w.fill(0, 63, 9, 0, 63, 14, "stone");
        List<MapCheck.LegReport> r = MapCheck.check(w, BOX, at(w, 0.5, 0.5),
                List.of(new Goal.Block(0, 64, 9), new Goal.Block(0, 64, 14)), new PlanSettings());
        assertFalse(r.get(0).made());
        assertTrue(r.get(1).made(), "the leg after runs from the goal it missed");
        assertEquals(9, (int) Math.floor(r.get(1).path().get(0)[2]));
    }

    @Test
    void hardestIsTheHardestJump() {
        World w = new World();
        w.fill(0, 63, 0, 0, 63, 5, "stone");    // a 2b to z = 8, then a run-up and a 3b to z = 16
        w.fill(0, 63, 8, 0, 63, 12, "stone");
        w.fill(0, 63, 16, 0, 63, 18, "stone");
        List<MapCheck.LegReport> r = MapCheck.check(w, BOX, at(w, 0.5, 0.5), List.of(new Goal.Block(0, 64, 18)), new PlanSettings());
        assertTrue(r.get(0).made());
        assertEquals("3b", r.get(0).hardestKind());
        assertTrue(r.get(0).hardest() > 0);
    }

    @Test
    void wallsAreTakenDownAfter() {
        World w = branch();
        List<BlockState> before = blocks(w);
        MapCheck.check(w, BOX, at(w, 0.5, 0.5), List.of(new Goal.Block(6, 64, 5), new Goal.Block(0, 64, 20)), new PlanSettings());
        assertEquals(before, blocks(w));
    }

    private static List<BlockState> blocks(World w) {
        List<BlockState> out = new ArrayList<>();
        for (int x = BOX[0]; x <= BOX[3]; x++)
            for (int y = BOX[1]; y <= BOX[4]; y++)
                for (int z = BOX[2]; z <= BOX[5]; z++) out.add(w.get(x, y, z));
        return out;
    }

    @Test
    void thePlatformIsTheTopsAtItsHeightWithin3() {
        World w = branch();
        List<int[]> p = MapCheck.platform(w, new Goal.Block(6, 64, 5));
        assertEquals(4, p.size()); // x = 3 to 6 on the branch
        for (int[] c : p) assertTrue(c[0] >= 3 && c[2] == 5 && c[1] == 64);
    }

    @Test
    void capsTheLegs() {
        World w = branch();
        List<Goal> legs = new ArrayList<>(Collections.nCopies(MapCheck.MAX_LEGS + 1, new Goal.Block(0, 64, 20)));
        assertThrows(IllegalArgumentException.class, () -> MapCheck.check(w, BOX, at(w, 0.5, 0.5), legs, new PlanSettings()));
    }

    @Test
    void stopsWhenCancelled() {
        World w = branch();
        long t0 = System.nanoTime();
        List<MapCheck.LegReport> r = MapCheck.check(w, BOX, at(w, 0.5, 0.5),
                List.of(new Goal.Block(6, 64, 5), new Goal.Block(0, 64, 20)), null, new PlanSettings(), () -> true, i -> {
                });
        assertTrue(r.isEmpty());
        assertTrue((System.nanoTime() - t0) / 1_000_000 < 500);
    }
}
