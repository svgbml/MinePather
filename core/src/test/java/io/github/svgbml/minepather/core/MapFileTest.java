package io.github.svgbml.minepather.core;

import io.github.svgbml.minepather.core.io.MapFile;
import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class MapFileTest {
    @Test
    void roundTrip(@TempDir Path dir) throws Exception {
        World w = new World().fill(-3, -1, -3, 3, -1, 3, "stone").set(0, 0, 0, "oak_stairs[facing=east,half=top]")
                .set(1, 0, 1, new BlockState("modded:thing", Map.of(), List.of(new Box(0, 0, 0, 1, 0.25, 1))))
                .set(2, 0, 2, "water[level=3]");
        MapFile m = MapFile.of(w, -3, -1, -3, 3, 2, 3);
        m.player = new double[]{0.5, 0, 0.5, 90};
        m.goal = new int[]{2, 0, -2};
        m.write(dir.resolve("a.json"));

        MapFile back = MapFile.read(dir.resolve("a.json"));
        World v = back.toWorld();
        assertEquals(w.size(), v.size());
        for (Map.Entry<Long, BlockState> e : w.blocks().entrySet()) {
            long k = e.getKey();
            assertEquals(e.getValue(), v.get(World.keyX(k), World.keyY(k), World.keyZ(k)));
        }
        assertNull(v.get(0, 1, 0));
        assertArrayEquals(new int[]{-3, -1, -3, 3, 2, 3}, back.bounds());
        assertArrayEquals(m.goal, back.goal);
    }
}
