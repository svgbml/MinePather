package io.github.svgbml.minepather.core.view;

import io.github.svgbml.minepather.core.io.TrialRecords;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.zip.GZIPOutputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GhostRunTest {
    /** A run of n ticks along x, 0.25 a tick, at height 64, yaw growing a degree a tick; offset shifts it along z. */
    static GhostRun run(int n, double offset) {
        GhostRun g = new GhostRun();
        for (int i = 0; i < n; i++) g.add(100 + i * 0.25, 64, 200 + offset, i);
        return g;
    }

    static GhostRun copy(GhostRun g) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        g.write(out);
        return GhostRun.read(new ByteArrayInputStream(out.toByteArray()));
    }

    static GhostRun readFile(Path p) throws IOException {
        try (InputStream in = Files.newInputStream(p)) {
            return GhostRun.read(in);
        }
    }

    @Test
    void roundTrip() throws IOException {
        GhostRun g = run(40, 0.5);
        GhostRun back = copy(g);
        assertEquals(40, back.size());
        for (int i = 0; i < 40; i++) assertArrayEquals(g.at(i), back.at(i), 1e-4);
        assertArrayEquals(new double[]{100 + 2.5 * 0.25, 64, 200.5, 2.5}, back.at(2.5), 1e-4);
        assertArrayEquals(g.at(39), back.at(1000), 1e-4, "past the end, the last");
        assertNull(new GhostRun().at(0));
    }

    @Test
    void keepsTheBest(@TempDir Path dir) throws IOException {
        TrialRecords r = new TrialRecords();
        Path file = dir.resolve("ghosts/world/course.ghost");
        LocalDate day = LocalDate.of(2026, 12, 14);
        GhostRun a = run(600, 1), b = run(640, 2), c = run(580, 3);
        assertTrue(GhostRun.keepIfBest(r, file, "w", "c", 600, new int[0], day, a));
        assertEquals(600, readFile(file).size());
        assertFalse(GhostRun.keepIfBest(r, file, "w", "c", 640, new int[0], day, b));
        assertEquals(201, readFile(file).at(0)[2], 1e-4, "ghost A stays");
        assertTrue(GhostRun.keepIfBest(r, file, "w", "c", 580, new int[0], day, c));
        assertEquals(580, readFile(file).size());
        assertEquals(203, readFile(file).at(0)[2], 1e-4);
        assertEquals(580, r.best("w", "c").ticks());
    }

    @Test
    void doesNotSlideAcrossATeleport() {
        GhostRun g = new GhostRun();
        g.add(0, 64, 0, 0);
        g.add(0.3, 64, 0, 0);
        g.add(50, 70, 50, 90); // a server set it back somewhere else
        g.add(50.3, 70, 50, 90);
        assertEquals(0.15, g.at(0.5)[0], 1e-6);
        assertArrayEquals(new double[]{50, 70, 50, 90}, g.at(1.5), 1e-6);
        assertArrayEquals(new double[]{50, 70, 50, 90}, g.at(1.01), 1e-6);
        assertEquals(50.15, g.at(2.5)[0], 1e-6);
    }

    @Test
    void yawTurnsTheShortWay() {
        GhostRun g = new GhostRun();
        g.add(0, 64, 0, 170);
        g.add(0, 64, 0, -170);
        double yaw = g.at(0.5)[3];
        assertEquals(180, Math.abs(yaw), 1e-4);
    }

    @Test
    void stopsAtTheCap() {
        GhostRun g = new GhostRun();
        for (int i = 0; i < GhostRun.MAX_TICKS; i++) assertTrue(g.add(i * 0.01, 64, 0, 0));
        assertTrue(g.complete());
        assertFalse(g.add(0, 64, 0, 0));
        assertEquals(GhostRun.MAX_TICKS, g.size());
        assertFalse(g.complete());
    }

    @Test
    void anIncompleteGhostIsNotKept(@TempDir Path dir) throws IOException {
        TrialRecords r = new TrialRecords();
        Path file = dir.resolve("a.ghost");
        LocalDate day = LocalDate.of(2026, 12, 14);
        assertTrue(GhostRun.keepIfBest(r, file, "w", "c", 600, new int[0], day, run(600, 0)));
        GhostRun full = run(GhostRun.MAX_TICKS, 0);
        full.add(0, 0, 0, 0);
        assertTrue(GhostRun.keepIfBest(r, file, "w", "c", 500, new int[0], day, full), "still a best");
        assertFalse(Files.exists(file), "the old ghost isn't the best run's any more");
    }

    @Test
    void atTheCapIsUnder400KB() throws IOException {
        GhostRun g = new GhostRun();
        double x = 1200, y = 64, z = -3400;
        float yaw = 0;
        for (int i = 0; i < GhostRun.MAX_TICKS; i++) {
            // a parkour-like run: sprinting, turning, jumping up and down
            yaw += (float) Math.sin(i / 37.0) * 3;
            x += -Math.sin(Math.toRadians(yaw)) * 0.28;
            z += Math.cos(Math.toRadians(yaw)) * 0.28;
            y = 64 + Math.abs(Math.sin(i / 6.0)) * 1.25 + (i / 400) * 0.5;
            g.add(x, y, z, yaw);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        g.write(out);
        assertTrue(out.size() < 400 * 1024, out.size() + " bytes");
        assertEquals(GhostRun.MAX_TICKS, copy(g).size());
    }

    @Test
    void rejectsANewerFile() throws IOException {
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        try (GZIPOutputStream gz = new GZIPOutputStream(raw)) {
            gz.write(new byte[]{'M', 'P', 'G', 2, 0, 0, 0, 0});
        }
        IOException e = assertThrows(IOException.class, () -> GhostRun.read(new ByteArrayInputStream(raw.toByteArray())));
        assertTrue(e.getMessage().contains("newer MinePather"), e.getMessage());
        ByteArrayOutputStream other = new ByteArrayOutputStream();
        try (GZIPOutputStream gz = new GZIPOutputStream(other)) {
            gz.write(new byte[]{'X', 'Y', 'Z', 1, 0, 0, 0, 0});
        }
        assertThrows(IOException.class, () -> GhostRun.read(new ByteArrayInputStream(other.toByteArray())));
        assertThrows(IOException.class, () -> GhostRun.read(new ByteArrayInputStream(new byte[]{1, 2, 3})));
    }
}
