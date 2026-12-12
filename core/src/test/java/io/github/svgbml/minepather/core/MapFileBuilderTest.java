package io.github.svgbml.minepather.core;

import io.github.svgbml.minepather.core.io.MapFile;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MapFileBuilderTest {
    static World world() {
        World w = new World().fill(0, 0, 0, 40, 2, 30, "stone");
        w.fill(5, 3, 5, 9, 6, 9, "oak_planks").set(20, 3, 20, "oak_fence").set(21, 3, 20, "water");
        return w;
    }

    @Test
    void readingInSmallStepsGivesTheSameMap() {
        World w = world();
        MapFile whole = MapFile.of(w, -2, -1, -2, 42, 8, 32);
        MapFile.Builder b = new MapFile.Builder(-2, -1, -2, 42, 8, 32);
        int steps = 0;
        while (!b.step(w::get, System.nanoTime() - 1)) steps++; // a deadline already past: 16 rows a step
        MapFile parts = b.finish();
        assertTrue(steps > 5);
        assertArrayEquals(whole.data, parts.data);
        assertEquals(whole.palette.size(), parts.palette.size());
        assertEquals(w.blocks(), parts.toWorld().blocks());
    }

    @Test
    void worldCountsAndBoundsFollowEdits() {
        World w = new World();
        assertNull(w.bounds());
        w.set(3, 4, 5, "stone").set(-20, 70, 100, "stone").set(-20, 70, 100, "stone");
        assertEquals(2, w.size());
        assertArrayEquals(new int[]{-20, 4, 5, 3, 70, 100}, w.bounds());
        w.set(-20, 70, 100, (BlockState) null);
        assertEquals(1, w.size());
        assertArrayEquals(new int[]{3, 4, 5, 3, 4, 5}, w.bounds());
    }
}
