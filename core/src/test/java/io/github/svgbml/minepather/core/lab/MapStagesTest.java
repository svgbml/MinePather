package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.io.MapFile;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MapStagesTest {
    @Test
    void roundTrip(@TempDir Path dir) throws Exception {
        MapStages m = new MapStages("ascend.json", List.of(
                new MapStages.Stage("spiral", new double[]{10.5, 64, -3.5, 90}, new int[]{14, 70, -3}, new int[]{0, 60, -10, 20, 80, 5}, 4),
                new MapStages.Stage("drop", new double[]{1.5, 100, 1.5}, new int[]{3, 2, 3}, null, 0)));
        Path f = dir.resolve("ascend.stages.json");
        m.write(f);
        assertTrue(Files.readString(f).contains("\"minepather-stages\""));

        MapStages back = MapStages.read(f);
        assertEquals("minepather-stages", back.format());
        assertEquals(1, back.version());
        assertEquals("ascend.json", back.map());
        assertEquals(2, back.stages().size());
        MapStages.Stage a = back.stages().get(0), b = back.stages().get(1);
        assertEquals("spiral", a.name());
        assertArrayEquals(new double[]{10.5, 64, -3.5, 90}, a.start());
        assertArrayEquals(new int[]{14, 70, -3}, a.goal());
        assertArrayEquals(new int[]{0, 60, -10, 20, 80, 5}, a.area());
        assertEquals(4, a.maxFallDamage());
        assertNull(b.area());
        assertEquals(0, b.maxFallDamage());
    }

    @Test
    void refusesOtherFiles(@TempDir Path dir) throws Exception {
        Path f = Files.writeString(dir.resolve("x.stages.json"), "{\"format\":\"minepather-map\",\"version\":1}");
        assertThrows(java.io.IOException.class, () -> MapStages.read(f));
    }

    @Test
    void runsAGeneratedMap(@TempDir Path dir) throws Exception {
        // two platforms along +z with a 2-block gap between them
        World w = new World().fill(0, 0, 0, 2, 0, 4, "stone").fill(0, 0, 7, 2, 0, 10, "stone");
        MapFile.of(w, -2, 0, -2, 4, 4, 12).write(dir.resolve("gap.json"));
        new MapStages("gap.json", List.of(new MapStages.Stage("2b", new double[]{1.5, 1, 0.5, 0}, new int[]{1, 1, 9}, null, 0)))
                .write(dir.resolve("gap.stages.json"));

        Lab.MapsRun run = Lab.runMaps(dir, 2, 2000, false);
        assertEquals(2, run.attempted());
        assertEquals(2, run.made());
    }
}
