package io.github.svgbml.minepather.core.io;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HistoryIndexTest {
    private static final LocalDate D1 = LocalDate.of(2026, 12, 1), D2 = LocalDate.of(2026, 12, 5), D3 = LocalDate.of(2026, 12, 13);

    /** A date folder holding one 100-byte chunk file. */
    private static void day(Path root, LocalDate d) throws Exception {
        Path f = root.resolve(d.toString()).resolve("c0_0.json");
        Files.createDirectories(f.getParent());
        Files.write(f, new byte[100]);
    }

    @Test
    void dropsOldestOverTheCap(@TempDir Path root) throws Exception {
        for (LocalDate d : List.of(D3, D1, D2)) day(root, d);
        Files.createDirectories(root.resolve("not-a-date"));
        HistoryIndex h = new HistoryIndex(root, 250);
        assertEquals(List.of(D1, D2, D3), h.dates());
        assertEquals(300, h.size());
        assertEquals(List.of(new HistoryIndex.Day(D1, 1, 100), new HistoryIndex.Day(D2, 1, 100), new HistoryIndex.Day(D3, 1, 100)),
                h.days());

        h.dropOldest(D3);
        assertEquals(List.of(D2, D3), h.dates());
        assertEquals(200, h.size());

        // the day kept stays even when it alone is over the cap
        HistoryIndex tight = new HistoryIndex(root, 50);
        tight.dropOldest(D3);
        assertEquals(List.of(D3), tight.dates());
        assertEquals(100, tight.size());
    }
}
