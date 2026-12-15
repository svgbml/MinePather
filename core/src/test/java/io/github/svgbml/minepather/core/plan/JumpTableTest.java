package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JumpTableTest {
    private static PlayerSim plain() {
        return new PlayerSim(new World(), 0, 64, 0, 0f);
    }

    private static int longest(List<JumpTable.Row> rows, String name) {
        for (JumpTable.Row r : rows) if (r.name().equals(name)) return r.longest();
        throw new AssertionError("no row " + name + " in " + rows);
    }

    @Test
    void tableOnFlatIs4() {
        List<JumpTable.Row> rows = JumpTable.table(plain(), "stone");
        assertEquals(4, longest(rows, "flat"), JumpTable.text(rows));
        assertEquals(3, longest(rows, "+1"), JumpTable.text(rows));
        assertEquals(List.of("flat", "+1", "-1", "+0.5", "-2"), rows.stream().map(JumpTable.Row::name).toList());
    }

    @Test
    void tableWithJumpBoostIsLonger() {
        PlayerSim p = plain();
        p.jumpBoost = 2;
        assertTrue(longest(JumpTable.table(p, "stone"), "flat") > 4);
    }

    @Test
    void iceIsLonger() {
        List<JumpTable.Row> rows = JumpTable.table(plain(), "packed_ice");
        assertTrue(longest(rows, "flat") >= 5, JumpTable.text(rows));
    }

    @Test
    void downIsNoShorter() {
        List<JumpTable.Row> rows = JumpTable.table(plain(), "stone");
        assertTrue(longest(rows, "-2") >= longest(rows, "-1"), JumpTable.text(rows));
        assertTrue(longest(rows, "-1") >= longest(rows, "flat"), JumpTable.text(rows));
    }

    @Test
    void anEffectAboutToEndCountsAsGone() {
        PlayerSim p = plain();
        p.jumpBoost = 2;
        p.jumpTicks = 5;
        assertEquals(JumpTable.text(JumpTable.table(plain(), "stone")), JumpTable.text(JumpTable.table(p, "stone")));
    }

    @Test
    void textNamesEveryRow() {
        List<JumpTable.Row> rows = List.of(new JumpTable.Row("flat", 0, 4), new JumpTable.Row("+1", 1, 3),
                new JumpTable.Row("-1", -1, 4), new JumpTable.Row("+0.5", 0.5, 3), new JumpTable.Row("-2", -2, 5));
        assertEquals("flat 4 · +1 3 · −1 4 · +0.5 3 · −2 5", JumpTable.text(rows));
    }
}
