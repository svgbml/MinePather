package io.github.svgbml.minepather.core;

import io.github.svgbml.minepather.core.lab.LabLogTotals;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LabLogTotalsTest {
    static final List<String> RUN1 = List.of("## 2026-11-30 17:52, jump course, code aaa1111+changes", "",
            "| jump type | jumps attempted | jumps made | % success rate |", "|---|---:|---:|---:|",
            "| 01-walk | 10 | 10 | 100% |", "| 02-gap | 10 | 5 | 50% |", "| **total** | 20 | 15 | 75% |");
    static final List<String> RUN2 = List.of("## 2026-12-11 18:00, map.json, code bbb2222", "",
            "| jump type | jumps attempted | jumps made | % success rate |", "|---|---:|---:|---:|",
            "| map run | 4 | 3 | 75% |");
    static final List<String> RUN3 = List.of("## 2026-12-11 19:00, map.json, code bbb2222", "",
            "| jump type | jumps attempted | jumps made | % success rate |", "|---|---:|---:|---:|", "| map run | 6 | 6 | 100% |");

    /** A log the old way: intro, totals, then the runs themselves. */
    static List<String> oldLog(List<List<String>> runs) {
        List<String> log = new ArrayList<>(List.of("# Lab log", "", "Intro.", "",
                "<!-- totals: rebuilt from the entries below after every run -->", "## Totals", "",
                "| code version | runs | jumps attempted | jumps made | % success rate |", "|---|---:|---:|---:|---:|",
                "| zzz | 1 | 1 | 1 | 100% |", "<!-- end of totals -->"));
        for (List<String> r : runs) {
            log.add("");
            log.addAll(r);
        }
        return log;
    }

    static String read(Path p) throws Exception {
        return String.join("\n", Files.readAllLines(p));
    }

    @Test
    void movesOldRunsIntoMonthFilesAndSumsThem(@TempDir Path dir) throws Exception {
        Path log = dir.resolve("LAB_LOG.md");
        Files.write(log, oldLog(List.of(RUN1, RUN2)));
        assertEquals(2, LabLogTotals.update(log));
        String all = read(log);
        assertTrue(all.contains("| bbb2222 (newest) | 1 | 4 | 3 | 75% |"), all);
        assertTrue(all.contains("| aaa1111+changes | 1 | 20 | 15 | 75% |"), all);
        assertTrue(all.contains("| **all versions** | 2 | 24 | 18 | 75% |"), all);
        assertTrue(all.startsWith("# Lab log\n\nIntro.\n\n" + LabLogTotals.START), all);
        assertFalse(all.contains("| zzz |"), all);
        assertFalse(all.contains("## 2026-"), all); // the runs left the log
        assertTrue(all.contains("- [2026-11](lab-log/2026-11.md): 1 run"), all);
        assertTrue(all.contains("- [2026-12](lab-log/2026-12.md): 1 run"), all);
        assertEquals(List.of(RUN1), LabLogTotals.entries(Files.readAllLines(dir.resolve("lab-log/2026-11.md"))));
        assertEquals(List.of(RUN2), LabLogTotals.entries(Files.readAllLines(dir.resolve("lab-log/2026-12.md"))));
        // nothing left to move: the same files again
        assertEquals(0, LabLogTotals.update(log));
        assertEquals(all, read(log));
    }

    @Test
    void appendAddsToTheMonthAndRebuildsTheTotals(@TempDir Path dir) throws Exception {
        Path log = dir.resolve("LAB_LOG.md");
        assertEquals(dir.resolve("lab-log/2026-12.md"), LabLogTotals.append(log, RUN2));
        LabLogTotals.append(log, RUN3);
        assertEquals(List.of(RUN2, RUN3), LabLogTotals.entries(Files.readAllLines(dir.resolve("lab-log/2026-12.md"))));
        String all = read(log);
        assertTrue(all.contains("| bbb2222 (newest) | 2 | 10 | 9 | 90% |"), all);
        assertTrue(all.contains("- [2026-12](lab-log/2026-12.md): 2 runs"), all);
    }

    @Test
    void mergingAnOldBranchAddsOnlyItsNewRuns(@TempDir Path dir) throws Exception {
        // the month file has RUN2 already; a branch from before the split logged RUN3 the old way, and git left
        // conflict markers between our short log and the branch's long one
        Path log = dir.resolve("LAB_LOG.md");
        LabLogTotals.append(log, RUN2);
        List<String> ours = Files.readAllLines(log);
        List<String> merged = new ArrayList<>(ours.subList(0, 4));
        merged.add("<<<<<<< HEAD");
        merged.addAll(ours.subList(4, ours.size()));
        merged.add("=======");
        merged.addAll(oldLog(List.of(RUN2, RUN3)).subList(4, oldLog(List.of(RUN2, RUN3)).size()));
        merged.add(">>>>>>> old-branch");
        Files.write(log, merged);
        assertEquals(1, LabLogTotals.update(log));
        assertEquals(List.of(RUN2, RUN3), LabLogTotals.entries(Files.readAllLines(dir.resolve("lab-log/2026-12.md"))));
        String all = read(log);
        assertFalse(all.contains("<<<<<<<") || all.contains("=======") || all.contains(">>>>>>>"), all);
        assertTrue(all.contains("| **all versions** | 2 | 10 | 9 | 90% |"), all);
    }

    @Test
    void aConflictThatSplitsARunKeepsItWhole(@TempDir Path dir) throws Exception {
        // git can match a blank line of the branch's run with one of ours, so the run ends up in two conflicts
        Path log = dir.resolve("LAB_LOG.md");
        List<String> merged = new ArrayList<>(List.of("# Lab log", "", "Intro.", "",
                "<<<<<<< HEAD", "## Runs by month", "=======", RUN3.get(0), ">>>>>>> old-branch", RUN3.get(1),
                "<<<<<<< HEAD", "- [2026-12](lab-log/2026-12.md): 0 runs", "||||||| base", "old", "======="));
        merged.addAll(RUN3.subList(2, RUN3.size()));
        merged.add(">>>>>>> old-branch");
        Files.write(log, merged);
        assertEquals(1, LabLogTotals.update(log));
        assertEquals(List.of(RUN3), LabLogTotals.entries(Files.readAllLines(dir.resolve("lab-log/2026-12.md"))));
        assertTrue(read(log).startsWith("# Lab log\n\nIntro.\n\n" + LabLogTotals.START), read(log));
    }

    @Test
    void keepsTwoEqualRunsAndTimeOrder(@TempDir Path dir) throws Exception {
        Path log = dir.resolve("LAB_LOG.md");
        LabLogTotals.append(log, RUN3);
        // two runs alike in the same minute are both real runs; an older one moved in goes before the newer
        Files.write(log, oldLog(List.of(RUN3, RUN3, RUN2)));
        assertEquals(2, LabLogTotals.update(log));
        assertEquals(List.of(RUN2, RUN3, RUN3), LabLogTotals.entries(Files.readAllLines(dir.resolve("lab-log/2026-12.md"))));
    }

    @Test
    void leavesControlsOutOfTheTotals() {
        // an older entry with a control in its main table, and a newer one with the controls in a table of their own
        List<String> runs = List.of(
                "## 2026-12-11 17:52, jump course, code aaa1111", "",
                "| jump type | jumps attempted | jumps made | % success rate |", "|---|---:|---:|---:|",
                "| 01-walk | 10 | 10 | 100% |", "| 07-5b (control, should fail) | 10 | 0 | 0% |", "| **total** | 20 | 10 | 50% |", "",
                "## 2026-12-11 18:00, jump course, code bbb2222", "",
                "| jump type | jumps attempted | jumps made | % success rate |", "|---|---:|---:|---:|",
                "| 01-walk | 10 | 9 | 90% |", "",
                "| control (built to fail) | jumps attempted | jumps made | result |", "|---|---:|---:|---|",
                "| 07-5b | 10 | 0 | fails, as it should |");
        String all = String.join("\n", LabLogTotals.totals(runs));
        assertTrue(all.contains("| aaa1111 | 1 | 10 | 10 | 100% |"), all);
        assertTrue(all.contains("| bbb2222 (newest) | 1 | 10 | 9 | 90% |"), all);
    }
}
