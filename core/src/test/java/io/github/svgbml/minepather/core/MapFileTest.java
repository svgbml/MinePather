package io.github.svgbml.minepather.core;

import io.github.svgbml.minepather.core.io.MapFile;
import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    @Test
    void writesOnlyTheGivenChunks() {
        World w = new World().set(1, 0, 1, "stone").set(17, 5, 2, "dirt").set(40, 0, 3, "glass") // chunks 0,0 1,0 2,0
                .set(18, 3, -5, "oak_planks"); // chunk 1,-1
        MapFile m = MapFile.ofChunks(w::get, List.of(new int[]{0, 0}, new int[]{2, 0}), -4, 10);
        assertArrayEquals(new int[]{0, -4, 0, 47, 10, 15}, m.bounds());
        assertNull(m.validate());
        World v = m.toWorld();
        assertEquals(w.get(1, 0, 1), v.get(1, 0, 1));
        assertEquals(w.get(40, 0, 3), v.get(40, 0, 3));
        assertNull(v.get(17, 5, 2)); // chunk 1,0 is inside the box but not given: air
        assertEquals(2, v.size());
    }

    /** A good little map's JSON, with one part replaced. */
    static String map(String part, String with) {
        String good = "{\"format\":\"minepather-map\",\"version\":1,\"mc\":\"1.20.1\",\"origin\":[0,0,0],\"size\":[2,1,2],"
                + "\"palette\":[{\"state\":\"air\"},{\"state\":\"stone\"}],\"data\":[1,3,0,1]}";
        assertTrue(good.contains(part), part);
        return good.replace(part, with);
    }

    @Test
    void readsAGoodMap(@TempDir Path dir) throws Exception {
        Path f = Files.writeString(dir.resolve("a.json"), map("", ""));
        assertEquals(3, MapFile.read(f).toWorld().size());
    }

    @Test
    void refusesBrokenMapsWithAnIOException(@TempDir Path dir) throws Exception {
        String[][] broken = {
                {"\"data\":[1,3,0,1]}", "\"data\":[1,3,0"}, // cut off
                {"[1,3,0,1]", "[1,3,0,2]"}, // more blocks than the size holds
                {"[1,3,0,1]", "[1,3,0]"}, // a run without its length
                {"[1,3,0,1]", "[1,3,2,1]"}, // a palette index past the end
                {"[1,3,0,1]", "[1,4,0,0]"}, // an empty run
                {"[2,1,2]", "[2,0,2]"}, // no size
                {"\"size\":[2,1,2],", ""}, // no size at all
                {"\"origin\":[0,0,0],", "\"origin\":[0,0],"},
                {"\"stone\"", "\"stone[foo]\""}, // a block spec that doesn't parse
                {"\"size\":[2,1,2]", "\"size\":\"big\""}, // the wrong type
        };
        for (String[] b : broken) {
            Path f = Files.writeString(dir.resolve("b.json"), map(b[0], b[1]));
            assertThrows(IOException.class, () -> MapFile.read(f), b[1]);
        }
    }
}
