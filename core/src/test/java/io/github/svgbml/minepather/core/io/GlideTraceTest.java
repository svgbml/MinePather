package io.github.svgbml.minepather.core.io;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The glide file, and every glide recorded in game (test resources, glides/) replayed through the physics. */
class GlideTraceTest {
    @Test
    void roundTrip() throws IOException {
        GlideTrace t = new GlideTrace("1.20.1", List.of(
                new GlideTrace.Tick(0.5, 100, 0.5, 0, -0.08, 0.1, 0F, 10.5F, false, false, false),
                new GlideTrace.Tick(0.5, 99.9, 0.6123456789012345, 1e-9, -0.1, 0.2, -179.9F, -12.25F, true, false, true),
                new GlideTrace.Tick(0.5, 64, 9.25, 0, 0, 0, 33.3F, 0F, false, true, false)));
        GlideTrace back = GlideTrace.read(t.write());
        assertEquals("1.20.1", back.mc);
        assertEquals(t.ticks, back.ticks);
    }

    @Test
    void rejectsANewerFile() {
        IOException e = assertThrows(IOException.class,
                () -> GlideTrace.read("{\"version\": 2, \"mc\": \"1.20.1\", \"ticks\": []}"));
        assertTrue(e.getMessage().contains("2"), e.getMessage());
        assertThrows(IOException.class, () -> GlideTrace.read("not json"));
        assertThrows(IOException.class, () -> GlideTrace.read("{\"version\": 1, \"mc\": \"1.20.1\"}"));
    }

    /** One test per recorded glide; none until recordings are put in the test resources. */
    @TestFactory
    List<DynamicTest> matchesTheGame() throws Exception {
        List<DynamicTest> tests = new ArrayList<>();
        URL dir = GlideTraceTest.class.getResource("/glides");
        if (dir == null) return tests;
        List<Path> files;
        try (Stream<Path> s = Files.list(Paths.get(dir.toURI()))) {
            files = s.filter(f -> f.toString().endsWith(".json")).sorted().toList();
        }
        for (Path f : files) {
            tests.add(DynamicTest.dynamicTest(f.getFileName().toString(), () -> {
                GlideTrace t = GlideTrace.read(Files.readString(f, StandardCharsets.UTF_8));
                GlideTrace.Replay r = t.replay();
                System.out.println(f.getFileName() + ": " + r.message());
                assertTrue(r.compared() > 0, r.message());
                assertEquals(-1, r.mismatchAt(), r.message());
            }));
        }
        return tests;
    }

    /** A made-up glide whose tick 30 jumps 2 blocks back against its motion: the replay stops there and says so. */
    @Test
    void stopsAtASetback() {
        PlayerSim p = new PlayerSim(new World(), 0.5, 100, 0.5, 0);
        p.elytra = true;
        p.fallFlying = true;
        p.pose = PlayerSim.Pose.FALL_FLYING;
        p.pitch = 5;
        p.vy = 0;
        p.vz = 0.8;
        List<GlideTrace.Tick> ticks = new ArrayList<>();
        ticks.add(tick(p, 0));
        for (int t = 1; t <= 60; t++) {
            p.tick(Inputs.none(0).withPitch(5));
            ticks.add(tick(p, t >= 30 ? -2 : 0));
        }
        GlideTrace.Replay r = new GlideTrace("1.20.1", ticks).replay();
        assertEquals(30, r.setbackAt(), r.message());
        assertEquals(29, r.compared(), r.message());
        assertEquals(-1, r.mismatchAt(), r.message());
        assertTrue(r.message().contains("server correction at tick 30"), r.message());
        // the same glide without the jump is compared to its end
        List<GlideTrace.Tick> clean = new ArrayList<>(ticks.subList(0, 30));
        GlideTrace.Replay all = new GlideTrace("1.20.1", clean).replay();
        assertEquals(29, all.compared(), all.message());
        assertEquals(-1, all.setbackAt());
    }

    private static GlideTrace.Tick tick(PlayerSim p, double dz) {
        return new GlideTrace.Tick(p.x, p.y, p.z + dz, p.vx, p.vy, p.vz, p.yaw, p.pitch, p.fallFlying, p.onGround, false);
    }
}
