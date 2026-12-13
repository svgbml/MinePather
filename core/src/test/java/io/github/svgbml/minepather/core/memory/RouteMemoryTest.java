package io.github.svgbml.minepather.core.memory;

import io.github.svgbml.minepather.core.memory.Section.Kind;
import io.github.svgbml.minepather.core.memory.Section.Pos;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The memory file: what is written reads back the same, overlapping sections replace old ones, and #forget. */
class RouteMemoryTest {
    static final LocalDate DAY = LocalDate.of(2026, 12, 12);

    /** A section along x from x1 to x2 at height y and z. */
    static Section line(Kind k, int number, int x1, int x2, int y, int z) {
        List<Pos> at = new ArrayList<>();
        for (int x = x1; x <= x2; x++) at.add(new Pos(x, y, z));
        return new Section(k, number, 0, at, at.get(0), DAY);
    }

    /** ground1 - climb1 - top platform, starting at x0. */
    static List<Section> route(int x0, int z) {
        List<Pos> climb = List.of(new Pos(x0 + 4, 1, z), new Pos(x0 + 5, 2, z), new Pos(x0 + 5, 3, z + 1), new Pos(x0 + 4, 4, z + 1));
        return List.of(line(Kind.GROUND, 1, x0, x0 + 3, 0, z),
                new Section(Kind.UP_CLIMB, 1, 0, climb, climb.get(2), DAY),
                line(Kind.TOP_PLATFORM, 1, x0 + 5, x0 + 10, 4, z + 1));
    }

    @Test
    void roundTrip(@TempDir Path dir) throws Exception {
        RouteMemory m = new RouteMemory();
        m.add(route(0, 0));
        m.add(route(100, 50));
        Path f = dir.resolve("routes").resolve("overworld.txt");
        m.write(f);
        RouteMemory back = RouteMemory.read(f);
        assertEquals(m.sections(), back.sections());
        // a route added after reading gets a number of its own
        List<Section> more = back.add(route(-200, 0));
        assertTrue(more.get(0).route() > m.sections().get(m.sections().size() - 1).route());
    }

    @Test
    void aShownRouteIsUsedButNeverWritten(@TempDir Path dir) throws Exception {
        RouteMemory m = new RouteMemory();
        m.add(route(0, 0));
        List<Section> walked = m.sections();
        assertTrue(m.addShown(route(0, 1)).isEmpty(), "sections already walked aren't added twice");
        m.addShown(route(100, 0));
        assertEquals(6, m.sections().size(), "a newer #path replaces the older shown route");
        Path f = dir.resolve("m.txt");
        m.write(f);
        assertEquals(walked, RouteMemory.read(f).sections());
        m.add(route(100, 1)); // walking the shown route keeps the walked copy
        assertEquals(6, m.sections().size());
        m.write(f);
        assertEquals(6, RouteMemory.read(f).sections().size());
    }

    @Test
    void aMissingFileIsAnEmptyMemory(@TempDir Path dir) throws Exception {
        assertTrue(RouteMemory.read(dir.resolve("none.txt")).isEmpty());
    }

    @Test
    void walkingTheSameRouteAgainKeepsOneCopyOfEach() {
        RouteMemory m = new RouteMemory();
        m.add(route(0, 0));
        List<Section> again = m.add(route(0, 1)); // a block to the side
        assertEquals(3, m.sections().size());
        assertEquals(again, m.sections(), "the newer sections replaced the older ones");
    }

    @Test
    void onlyTheSameKindIsReplaced() {
        RouteMemory m = new RouteMemory();
        m.add(List.of(line(Kind.PLATFORM, 1, 0, 9, 5, 0)));
        m.add(List.of(line(Kind.ACROSS_CLIMB, 1, 0, 9, 5, 0)));
        assertEquals(2, m.sections().size());
    }

    @Test
    void aSmallOverlapKeepsBoth() {
        RouteMemory m = new RouteMemory();
        m.add(List.of(line(Kind.PLATFORM, 1, 0, 9, 5, 0)));
        m.add(List.of(line(Kind.PLATFORM, 1, 7, 16, 5, 0))); // 4 of 10 positions near the old one
        assertEquals(2, m.sections().size());
    }

    @Test
    void forgetHereDropsOnlyTheSectionsNearby(@TempDir Path dir) throws Exception {
        RouteMemory m = new RouteMemory();
        m.add(route(0, 0));
        m.add(route(100, 0));
        m.takeChanged();
        assertEquals(3, m.forgetNear(2.5, 0, 0.5, 16));
        assertTrue(m.takeChanged());
        assertEquals(3, m.sections().size());
        assertTrue(m.sections().stream().allMatch(s -> s.start().x() >= 100));
        Path f = dir.resolve("m.txt");
        m.write(f);
        assertEquals(m.sections(), RouteMemory.read(f).sections());
        assertEquals(3, m.forget());
        assertTrue(m.isEmpty());
    }
}
