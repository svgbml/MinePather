package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlatesTest {
    static final int[] BOX = {-64, 32, -64, 64, 96, 64};

    @Test
    void orderFollowsTheCourse() {
        // an S: out along z, across, and back along z; by distance from the start the far leg's end would come early
        List<Goal.Block> course = List.of(new Goal.Block(0, 64, 5), new Goal.Block(0, 64, 10), new Goal.Block(0, 64, 15),
                new Goal.Block(5, 64, 15), new Goal.Block(10, 64, 15), new Goal.Block(10, 64, 10), new Goal.Block(10, 64, 5),
                new Goal.Block(10, 64, 0), new Goal.Block(15, 64, 0), new Goal.Block(20, 64, 0));
        World w = new World();
        w.fill(-5, 63, -5, 25, 63, 20, "stone");
        for (Goal.Block b : course) w.set(b.x(), b.y(), b.z(), Plates.IRON);
        List<Goal.Block> found = Plates.find(w, BOX, null);
        assertEquals(course.size(), found.size());
        assertEquals(course, Plates.order(found, new double[]{0.5, 64, 0.5}));
    }

    @Test
    void onlyOneKind() {
        World w = new World();
        w.fill(-5, 63, -5, 25, 63, 20, "stone");
        w.set(1, 64, 1, Plates.GOLD);
        w.set(3, 64, 1, Plates.GOLD);
        w.set(5, 64, 1, Plates.IRON);
        w.set(7, 64, 1, Plates.IRON);
        w.set(9, 64, 1, Plates.IRON);
        w.set(11, 64, 1, "stone_pressure_plate");
        assertEquals(List.of(new Goal.Block(1, 64, 1), new Goal.Block(3, 64, 1)), Plates.find(w, BOX, Plates.GOLD));
        List<Goal.Block> common = Plates.find(w, BOX, null);
        assertEquals(List.of(new Goal.Block(5, 64, 1), new Goal.Block(7, 64, 1), new Goal.Block(9, 64, 1)), common);
        assertTrue(Plates.find(w, new int[]{-64, 32, -64, 4, 96, 64}, Plates.IRON).isEmpty(), "only inside the box");
    }

    @Test
    void theStartPlateIsLeftOut() {
        List<Goal.Block> plates = List.of(new Goal.Block(0, 64, 0), new Goal.Block(0, 64, 2), new Goal.Block(0, 64, 6));
        List<Goal.Block> order = Plates.order(plates, new double[]{0.5, 64, 0.5});
        assertEquals(List.of(new Goal.Block(0, 64, 6)), order);
        assertFalse(order.contains(new Goal.Block(0, 64, 0)));
    }

    @Test
    void keepsAtMost64() {
        World w = new World();
        w.fill(-64, 63, -64, 64, 63, 64, "stone");
        for (int i = 0; i < 100; i++) w.set(-40 + (i % 10) * 8, 64, -40 + (i / 10) * 8, Plates.GOLD);
        List<Goal.Block> found = Plates.find(w, BOX, null);
        assertEquals(100, found.size());
        List<Goal.Block> order = Plates.order(found, new double[]{-60.5, 64, -60.5});
        assertEquals(Plates.MAX, order.size());
        List<Goal.Block> seen = new ArrayList<>();
        for (Goal.Block b : order) {
            assertFalse(seen.contains(b));
            seen.add(b);
        }
    }
}
