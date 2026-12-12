package io.github.svgbml.minepather.core;

import io.github.svgbml.minepather.core.lab.LabLogTotals;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LabLogTotalsTest {
    static final List<String> LOG = List.of(
            "# Lab log", "", "Intro.", "",
            "## 2026-12-11 17:52, jump course, code aaa1111+changes", "",
            "| jump type | jumps attempted | jumps made | % success rate |", "|---|---:|---:|---:|",
            "| 01-walk | 10 | 10 | 100% |", "| 02-gap | 10 | 5 | 50% |", "| **total** | 20 | 15 | 75% |", "",
            "## 2026-12-11 18:00, map.json, code bbb2222", "",
            "| jump type | jumps attempted | jumps made | % success rate |", "|---|---:|---:|---:|",
            "| map run | 4 | 3 | 75% |");

    @Test
    void sumsEveryRunPerVersionAndOverall() {
        List<String> out = LabLogTotals.rewrite(LOG);
        String all = String.join("\n", out);
        assertTrue(all.contains("| bbb2222 (newest) | 1 | 4 | 3 | 75% |"), all);
        assertTrue(all.contains("| aaa1111+changes | 1 | 20 | 15 | 75% |"), all);
        assertTrue(all.contains("| **all versions** | 2 | 24 | 18 | 75% |"), all);
        // the totals go after the intro, before the first entry, and the entries stay as they were
        assertTrue(out.indexOf(LabLogTotals.START) > out.indexOf("Intro."));
        assertTrue(out.indexOf(LabLogTotals.END) < out.indexOf(LOG.get(4)));
        assertEquals(LOG.subList(4, LOG.size()), out.subList(out.indexOf(LOG.get(4)), out.size()));
    }

    @Test
    void leavesControlsOutOfTheTotals() {
        // an older entry with a control in its main table, and a newer one with the controls in a table of their own
        List<String> log = List.of("# Lab log", "",
                "## 2026-12-11 17:52, jump course, code aaa1111", "",
                "| jump type | jumps attempted | jumps made | % success rate |", "|---|---:|---:|---:|",
                "| 01-walk | 10 | 10 | 100% |", "| 07-5b (control, should fail) | 10 | 0 | 0% |", "| **total** | 20 | 10 | 50% |", "",
                "## 2026-12-11 18:00, jump course, code bbb2222", "",
                "| jump type | jumps attempted | jumps made | % success rate |", "|---|---:|---:|---:|",
                "| 01-walk | 10 | 9 | 90% |", "",
                "| control (built to fail) | jumps attempted | jumps made | result |", "|---|---:|---:|---|",
                "| 07-5b | 10 | 0 | fails, as it should |");
        String all = String.join("\n", LabLogTotals.rewrite(log));
        assertTrue(all.contains("| aaa1111 | 1 | 10 | 10 | 100% |"), all);
        assertTrue(all.contains("| bbb2222 (newest) | 1 | 10 | 9 | 90% |"), all);
    }

    @Test
    void rewritingReplacesTheOldTotals() {
        List<String> once = LabLogTotals.rewrite(LOG);
        List<String> more = new ArrayList<>(once);
        more.addAll(List.of("", "## 2026-12-11 19:00, map.json, code bbb2222", "",
                "| jump type | jumps attempted | jumps made | % success rate |", "|---|---:|---:|---:|", "| map run | 6 | 6 | 100% |"));
        String all = String.join("\n", LabLogTotals.rewrite(more));
        assertEquals(1, all.split(LabLogTotals.START, -1).length - 1);
        assertTrue(all.contains("| bbb2222 (newest) | 2 | 10 | 9 | 90% |"), all);
        assertTrue(all.contains("| **all versions** | 3 | 30 | 24 | 80% |"), all);
    }
}
