package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.io.MapFile;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class StationFileTest {
    /**
     * A 3-block gap at made-up coordinates near x = 5000: a stone run-up ending at z = 299, air at z = 300 to 302,
     * a stone landing at z = 303 with the goal on it, and a command block under the run-up.
     */
    static StationFile gap(String name) {
        World w = new World().fill(4999, 79, 294, 5001, 79, 299, "stone").fill(4999, 79, 303, 5001, 79, 305, "stone")
                .set(5000, 77, 296, "command_block[facing=up]");
        int[] area = {4992, 71, 286, 5008, 88, 313};
        MapFile m = MapFile.of(w, area[0], area[1], area[2], area[3], area[4], area[5]);
        m.commands = List.of(new MapFile.Command(5000, 77, 296, "say hi"));
        return new StationFile(name, m, new double[]{5000.5, 80, 294.5, 0}, new int[]{5000, 80, 304}, area, 3, "1.20.1");
    }

    @Test
    void roundTrip(@TempDir Path dir) throws IOException {
        StationFile f = gap("gap3");
        f.write(dir.resolve("gap3.json"));
        assertTrue(Files.readString(dir.resolve("gap3.json")).contains("\"format\":\"minepather-station\""));

        StationFile back = StationFile.read(dir.resolve("gap3.json"));
        assertEquals("gap3", back.name());
        assertArrayEquals(f.start(), back.start());
        assertArrayEquals(f.goal(), back.goal());
        assertArrayEquals(f.area(), back.area());
        assertEquals(3, back.maxFallDamage());
        assertEquals("1.20.1", back.mc());
        assertEquals(1, back.map().commands.size());
        World a = f.map().toWorld(), b = back.map().toWorld();
        assertEquals(a.size(), b.size());
        for (Map.Entry<Long, BlockState> e : a.blocks().entrySet()) {
            long k = e.getKey();
            assertEquals(e.getValue(), b.get(World.keyX(k), World.keyY(k), World.keyZ(k)));
        }
    }

    @Test
    void readsWithoutTheOptionalFields(@TempDir Path dir) throws IOException {
        gap("gap3").write(dir.resolve("gap3.json"));
        String json = Files.readString(dir.resolve("gap3.json")).replace("\"maxFallDamage\":3,", "")
                .replaceFirst("\"mc\":\"1.20.1\",", "");
        Path f = Files.writeString(dir.resolve("old.json"), json);
        StationFile back = StationFile.read(f);
        assertEquals(0, back.maxFallDamage());
        assertEquals("1.20.1", back.mc()); // the map's
    }

    @Test
    void keepsThePlayerSpec(@TempDir Path dir) throws IOException {
        StationFile f = gap("hungry");
        f = new StationFile(f.name(), f.map(), f.start(), f.goal(), f.area(), f.maxFallDamage(), f.mc(), "food=6");
        f.write(dir.resolve("hungry.json"));
        assertEquals("food=6", StationFile.read(dir.resolve("hungry.json")).player());
        gap("gap3").write(dir.resolve("gap3.json"));
        assertFalse(Files.readString(dir.resolve("gap3.json")).contains("player"));
        assertEquals("", StationFile.read(dir.resolve("gap3.json")).player());
    }

    @Test
    void refusesOtherFiles(@TempDir Path dir) throws IOException {
        gap("gap3").map().write(dir.resolve("map.json"));
        assertThrows(IOException.class, () -> StationFile.read(dir.resolve("map.json")));
        Path broken = Files.writeString(dir.resolve("broken.json"), "{\"format\":\"minepather-station\",");
        assertThrows(IOException.class, () -> StationFile.read(broken));
    }
}
