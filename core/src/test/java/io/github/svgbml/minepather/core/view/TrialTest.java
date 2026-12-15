package io.github.svgbml.minepather.core.view;

import io.github.svgbml.minepather.core.io.TrialRecords;
import io.github.svgbml.minepather.core.plan.Goal;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrialTest {
    static final Goal.Block START = new Goal.Block(0, 64, 0), CP1 = new Goal.Block(5, 64, 0), CP2 = new Goal.Block(10, 65, 0),
            FINISH = new Goal.Block(15, 66, 0);

    static Trial trial() {
        return new Trial(START, List.of(CP1, CP2), FINISH);
    }

    static Trial.Event at(Trial t, Goal.Block b) {
        return t.tick(b.x(), b.y(), b.z());
    }

    /** A tick somewhere along the way, in none of the blocks. */
    static Trial.Event away(Trial t) {
        return t.tick(2, 64, 3);
    }

    @Test
    void armsInTheStartAndStartsWhenTheFeetLeave() {
        Trial t = trial();
        assertNull(away(t));
        assertFalse(t.running());
        assertEquals(Trial.Kind.ARMED, at(t, START).kind());
        assertNull(at(t, START));
        assertFalse(t.running());
        Trial.Event e = away(t);
        assertEquals(Trial.Kind.STARTED, e.kind());
        assertEquals(0, e.ticks());
        assertTrue(t.running());
        for (int i = 0; i < 9; i++) assertNull(away(t));
        assertEquals(9, t.ticks());
    }

    @Test
    void splitsInOrder() {
        Trial t = trial();
        at(t, START);
        away(t);
        for (int i = 0; i < 4; i++) away(t);
        assertNull(at(t, CP2), "checkpoint 2 before 1 doesn't split");
        assertEquals(0, t.next());
        Trial.Event e = at(t, CP1);
        assertEquals(Trial.Kind.SPLIT, e.kind());
        assertEquals(1, e.leg());
        assertEquals(6, e.ticks());
        assertNull(at(t, CP1), "standing on it splits once");
        assertEquals(1, t.next());
        e = at(t, CP2);
        assertEquals(Trial.Kind.SPLIT, e.kind());
        assertEquals(2, e.leg());
        assertArrayEquals(new int[]{6, 8}, t.splits());
    }

    @Test
    void finishNeedsEveryCheckpoint() {
        Trial t = trial();
        at(t, START);
        away(t);
        at(t, CP1);
        assertNull(at(t, FINISH), "checkpoint 2 is missed");
        assertTrue(t.early());
        assertTrue(t.running());
        away(t);
        assertFalse(t.early());
        at(t, CP2);
        Trial.Event e = at(t, FINISH);
        assertEquals(Trial.Kind.FINISHED, e.kind());
        assertEquals(3, e.leg());
        assertEquals(t.ticks(), e.ticks());
        assertFalse(t.running());
        assertNull(at(t, FINISH));
        assertEquals(e.ticks(), t.ticks(), "the time stays");
        assertArrayEquals(new int[]{1, 4}, t.splits());
    }

    @Test
    void backOnTheStartResets() {
        Trial t = trial();
        at(t, START);
        away(t);
        at(t, CP1);
        away(t);
        assertEquals(Trial.Kind.RESET, at(t, START).kind());
        assertFalse(t.running());
        assertEquals(0, t.next());
        assertEquals(0, t.splits().length);
        assertEquals(Trial.Kind.STARTED, away(t).kind());
        // a teleport somewhere else (a server's checkpoint) keeps the clock running
        t.tick(100, 80, 100);
        assertTrue(t.running());
        // after a finish, the start arms it again
        at(t, CP1);
        at(t, CP2);
        assertEquals(Trial.Kind.FINISHED, at(t, FINISH).kind());
        assertEquals(Trial.Kind.ARMED, at(t, START).kind());
    }

    @Test
    void aLoopFinishesWhereItStarted() {
        Trial t = new Trial(START, List.of(CP1), START);
        at(t, START);
        away(t);
        assertEquals(Trial.Kind.RESET, at(t, START).kind(), "back before the checkpoint restarts");
        away(t);
        at(t, CP1);
        away(t);
        Trial.Event e = at(t, START);
        assertEquals(Trial.Kind.FINISHED, e.kind());
        assertEquals(3, e.ticks());
        assertNull(at(t, START), "still standing there");
        assertEquals(Trial.Kind.STARTED, away(t).kind(), "leaving starts the next lap");
    }

    @Test
    void bestIsKeptPerCourseAndWorld() {
        TrialRecords r = new TrialRecords();
        LocalDate d1 = LocalDate.of(2026, 12, 1), d2 = LocalDate.of(2026, 12, 2), d3 = LocalDate.of(2026, 12, 3);
        assertNull(r.best("world:a", "hand:0,64,0>15,66,0"));
        assertTrue(r.offer("world:a", "hand:0,64,0>15,66,0", 600, new int[]{200, 400}, d1));
        assertFalse(r.offer("world:a", "hand:0,64,0>15,66,0", 640, new int[]{190, 420}, d2));
        assertEquals(600, r.best("world:a", "hand:0,64,0>15,66,0").ticks());
        assertTrue(r.offer("world:a", "hand:0,64,0>15,66,0", 580, new int[]{195, 390}, d3));
        TrialRecords.Best b = r.best("world:a", "hand:0,64,0>15,66,0");
        assertEquals(580, b.ticks());
        assertArrayEquals(new int[]{195, 390}, b.splits());
        assertEquals("2026-12-03", b.date());
        assertNull(r.best("world:b", "hand:0,64,0>15,66,0"));
        assertTrue(r.offer("world:b", "hand:0,64,0>15,66,0", 700, new int[]{250, 500}, d1));
        assertEquals(580, r.best("world:a", "hand:0,64,0>15,66,0").ticks());
        assertEquals(List.of("hand:0,64,0>15,66,0"), r.courses("world:a"));
        assertEquals(List.of(), r.courses("world:c"));
    }

    @Test
    void timesAreWrittenAsTheSplitsWriteThem() {
        assertEquals("8.2", Trial.seconds(163));
        assertEquals("0:08.2", Trial.clock(163));
        assertEquals("1:23.4", Trial.clock(1668));
        assertEquals("12:00.0", Trial.clock(14400));
        assertEquals("−0.6", Trial.gap(-12));
        assertEquals("+0.8", Trial.gap(16));
        assertEquals("+0.0", Trial.gap(0));
    }
}
