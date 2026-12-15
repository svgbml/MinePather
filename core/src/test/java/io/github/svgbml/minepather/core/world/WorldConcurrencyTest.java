package io.github.svgbml.minepather.core.world;

import io.github.svgbml.minepather.core.physics.Box;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The shape caches are filled by whichever planning thread asks first: every thread must still see the same boxes. */
class WorldConcurrencyTest {
    private static final String[] SPECS = {"stone", "stone", "oak_fence", "oak_stairs[facing=east,half=bottom]",
            "oak_slab[type=top]", "cobblestone_wall", "glass_pane", "oak_trapdoor[half=top,open=false]", "chest"};
    private static final Ctx CTX = new Ctx(0, false, 0);

    private static World fresh(long seed) {
        Random r = new Random(seed);
        World w = new World();
        for (int x = 0; x < 64; x++)
            for (int y = 0; y < 64; y++)
                for (int z = 0; z < 64; z++)
                    if (r.nextInt(4) == 0) w.set(x, y, z, SPECS[r.nextInt(SPECS.length)]);
        return w;
    }

    /** One answer per region: the boxes as text, in the scan's order. */
    private static List<String> answers(World w, List<Box> regions) {
        List<String> out = new ArrayList<>(regions.size());
        World.Boxes buf = new World.Boxes();
        for (Box b : regions) {
            w.collisionBoxes(b, CTX, buf);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < buf.n * 6; i++) sb.append(buf.a[i]).append(' ');
            out.add(sb.toString());
        }
        return out;
    }

    private static List<Box> regions(long seed) {
        Random r = new Random(seed);
        List<Box> out = new ArrayList<>();
        for (int i = 0; i < 4000; i++) {
            double x = r.nextDouble() * 62, y = r.nextDouble() * 62, z = r.nextDouble() * 62;
            out.add(new Box(x, y, z, x + 0.6, y + 1.8, z + 0.6));
        }
        return out;
    }

    @Test
    void fourThreadsSeeTheSameCollisions() throws Exception {
        List<Box> regions = regions(7);
        List<String> expected = answers(fresh(1), regions);
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            for (int round = 0; round < 50; round++) {
                World w = fresh(1); // empty caches: the threads race to fill them
                List<Future<List<String>>> runs = new ArrayList<>();
                for (int t = 0; t < 4; t++) {
                    List<Box> mine = new ArrayList<>(regions);
                    java.util.Collections.rotate(mine, t * regions.size() / 4); // each starts somewhere else
                    int shift = t * regions.size() / 4;
                    runs.add(pool.submit(() -> {
                        List<String> got = answers(w, mine);
                        java.util.Collections.rotate(got, -shift);
                        return got;
                    }));
                }
                for (Future<List<String>> f : runs) assertEquals(expected, f.get(), "round " + round);
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
