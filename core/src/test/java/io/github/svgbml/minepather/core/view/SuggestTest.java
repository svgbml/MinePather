package io.github.svgbml.minepather.core.view;

import io.github.svgbml.minepather.core.memory.Section;
import io.github.svgbml.minepather.core.memory.Section.Kind;
import io.github.svgbml.minepather.core.memory.Section.Pos;
import io.github.svgbml.minepather.core.plan.Goal;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The checkpoint suggester: the rest spots of a long #path, as checkpoints. */
class SuggestTest {
    private static final int LONG = 40 * 20;
    private static final Goal FAR = new Goal.Block(1000, 64, 1000);

    /** A section of that kind from (x, y, z), two positions along x. */
    private static Section s(Kind k, int x, int y, int z) {
        return new Section(k, 1, 0, List.of(new Pos(x, y, z), new Pos(x + 1, y, z)), new Pos(x, y, z), LocalDate.of(2026, 12, 14));
    }

    @Test
    void platformsBecomeCheckpoints() {
        List<Section> route = List.of(s(Kind.GROUND, 0, 64, 0), s(Kind.PLATFORM, 20, 66, 0), s(Kind.UP_CLIMB, 40, 66, 0),
                s(Kind.TOP_PLATFORM, 42, 80, 0), s(Kind.GROUND, 60, 80, 0), s(Kind.PLATFORM, 80, 82, 0));
        assertEquals(List.of(new Goal.Block(20, 66, 0), new Goal.Block(42, 80, 0), new Goal.Block(80, 82, 0)),
                Suggest.checkpoints(route, LONG, List.of(), FAR));
    }

    @Test
    void shortPathsGetNone() {
        List<Section> route = List.of(s(Kind.PLATFORM, 20, 66, 0), s(Kind.PLATFORM, 80, 82, 0));
        assertEquals(List.of(), Suggest.checkpoints(route, Suggest.MIN_TICKS - 1, List.of(), FAR));
        assertEquals(2, Suggest.checkpoints(route, Suggest.MIN_TICKS, List.of(), FAR).size());
    }

    @Test
    void nearOnesAreSkipped() {
        // 10 blocks after the one kept: skipped; 17 after it: kept
        List<Section> route = List.of(s(Kind.PLATFORM, 0, 64, 0), s(Kind.PLATFORM, 10, 64, 0), s(Kind.PLATFORM, 17, 64, 0));
        assertEquals(List.of(new Goal.Block(0, 64, 0), new Goal.Block(17, 64, 0)), Suggest.checkpoints(route, LONG, List.of(), FAR));
    }

    @Test
    void groundAndClimbsAreNot() {
        List<Section> route = List.of(s(Kind.GROUND, 0, 64, 0), s(Kind.UP_CLIMB, 40, 64, 0), s(Kind.ACROSS_CLIMB, 80, 64, 0));
        assertEquals(List.of(), Suggest.checkpoints(route, LONG, List.of(), FAR));
    }

    @Test
    void notNextToACheckpointOrTheGoal() {
        List<Section> route = List.of(s(Kind.PLATFORM, 0, 64, 0), s(Kind.PLATFORM, 40, 64, 0), s(Kind.PLATFORM, 80, 64, 0));
        assertEquals(List.of(new Goal.Block(40, 64, 0)),
                Suggest.checkpoints(route, LONG, List.of(new Goal.Block(5, 64, 5)), new Goal.Block(85, 66, 0)));
        // a goal that isn't a block stands for no spot
        assertEquals(3, Suggest.checkpoints(route, LONG, List.of(), new Goal.Height(64)).size());
    }
}
