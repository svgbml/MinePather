package io.github.svgbml.minepather.core.memory;

import io.github.svgbml.minepather.core.memory.Section.Kind;
import io.github.svgbml.minepather.core.memory.Section.Pos;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** The memory file: what is written reads back the same, overlapping sections replace old ones, #forget, repair, and merging another memory in. */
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

    /** The route with a token on every position: under name "u" plus the x, feet "air". */
    static List<Section> withBlocks(List<Section> route) {
        return route.stream().map(s -> s.withBlocks(s.at().stream().map(p -> Section.token("u" + p.x(), "air")).toList())).toList();
    }

    /** The lines of a file that the v1 reader reads (it skips # lines). */
    static List<String> v1Lines(Path f) throws Exception {
        return Files.readAllLines(f).stream().map(String::trim).filter(l -> !l.isEmpty() && !l.startsWith("#")).toList();
    }

    @Test
    void readsTheOldFormat(@TempDir Path dir) throws Exception {
        Path f = dir.resolve("old.txt");
        Files.writeString(f, """
                # MinePather route memory: one section per line
                # kind number route walked, the block stood on most (x y z), then the positions in walking order
                ground 1 1 2026-12-12 0 0 0 0 0 0 1 0 0 2 0 0
                up-climb 1 1 2026-12-12 5 3 1 4 1 0 5 2 0 5 3 1
                """);
        List<Section> s = RouteMemory.read(f).sections();
        assertEquals(2, s.size());
        assertEquals(Kind.UP_CLIMB, s.get(1).kind());
        assertEquals(List.of(new Pos(4, 1, 0), new Pos(5, 2, 0), new Pos(5, 3, 1)), s.get(1).at());
        assertTrue(s.stream().allMatch(x -> x.blocks().isEmpty()));
        assertNull(s.get(0).under(0));
        assertNull(s.get(0).feet(0));
    }

    @Test
    void roundTripKeepsBlocks(@TempDir Path dir) throws Exception {
        RouteMemory m = new RouteMemory();
        m.add(withBlocks(route(0, 0)));
        List<Pos> one = List.of(new Pos(50, 0, 0), new Pos(51, 0, 0));
        m.add(List.of(new Section(Kind.GROUND, 2, 0, one, one.get(0), DAY, List.of(Section.token(null, "air"), Section.token("oak_log", null)))));
        m.add(route(100, 50)); // without blocks
        Path f = dir.resolve("m.txt");
        m.write(f);
        assertEquals("# version 2", Files.readAllLines(f).get(0));
        RouteMemory back = RouteMemory.read(f);
        assertEquals(m.sections(), back.sections());
        Section s = back.sections().get(3);
        assertEquals(List.of("?/air", "oak_log/?"), s.blocks());
        assertNull(s.under(0));
        assertEquals("air", s.feet(0));
        assertEquals("oak_log", s.under(1));
        assertNull(s.feet(1));
        assertEquals("u0", back.sections().get(0).under(0));
        assertTrue(back.sections().get(4).blocks().isEmpty());
    }

    @Test
    void v2IsReadableAsV1(@TempDir Path dir) throws Exception {
        RouteMemory v2 = new RouteMemory(), v1 = new RouteMemory();
        v2.add(withBlocks(route(0, 0)));
        v2.add(withBlocks(route(100, 50)));
        v1.add(route(0, 0));
        v1.add(route(100, 50));
        Path f2 = dir.resolve("v2.txt"), f1 = dir.resolve("v1.txt");
        v2.write(f2);
        v1.write(f1);
        assertTrue(Files.readAllLines(f2).stream().anyMatch(l -> l.startsWith("#b ")));
        assertEquals(v1Lines(f1), v1Lines(f2));
        assertEquals(6, v1Lines(f2).size());
    }

    @Test
    void blocksMustMatchPositions() {
        List<Pos> at = List.of(new Pos(0, 0, 0), new Pos(1, 0, 0), new Pos(2, 0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> new Section(Kind.GROUND, 1, 0, at, at.get(0), DAY, List.of("stone/air", "stone/air")));
        Section s = new Section(Kind.GROUND, 1, 0, at, at.get(0), DAY);
        assertThrows(IllegalArgumentException.class, () -> s.withBlocks(List.of("stone/air")));
        assertEquals(new Section(Kind.GROUND, 1, 0, at, at.get(0), DAY, List.of()), s);
    }

    @Test
    void replaceSwapsOneSection() {
        RouteMemory m = new RouteMemory();
        List<Section> stored = m.add(route(0, 0));
        int id = stored.get(1).route();
        m.takeChanged();
        Section a = line(Kind.UP_CLIMB, 1, 4, 5, 1, 0), b = line(Kind.PLATFORM, 1, 6, 7, 2, 0);
        assertTrue(m.replace(stored.get(1), List.of(a, b)));
        assertTrue(m.takeChanged());
        List<Section> now = m.sections();
        assertEquals(List.of(stored.get(0), a.withRoute(id), b.withRoute(id), stored.get(2)), now);
        assertFalse(m.replace(stored.get(1), List.of(a)), "the old section is no longer there");
        assertFalse(m.takeChanged());
        assertTrue(m.replace(now.get(1), List.of()));
        assertEquals(List.of(stored.get(0), b.withRoute(id), stored.get(2)), m.sections());
    }

    /** The sections without their route ids, to compare memories whose ids differ. */
    static List<Section> noIds(List<Section> s) {
        return s.stream().map(x -> x.withRoute(0)).toList();
    }

    @Test
    void mergeKeepsOneCopyOfEach(@TempDir Path dir) throws Exception {
        RouteMemory a = new RouteMemory();
        a.add(route(0, 0));
        a.add(route(100, 50));
        Path f = dir.resolve("a.txt");
        a.write(f);
        RouteMemory own = RouteMemory.read(f);
        assertEquals(0, own.merge(a), "a memory merged into one read from its own file adds nothing");
        assertEquals(a.sections(), own.sections());

        RouteMemory b = new RouteMemory();
        b.add(route(100, 50)); // also in a
        b.add(route(-300, 20));
        a.takeChanged();
        assertEquals(3, a.merge(b));
        assertTrue(a.takeChanged());
        assertEquals(9, a.sections().size());
        Set<Section> once = new HashSet<>();
        for (Section s : noIds(a.sections())) assertTrue(once.add(s), "twice: " + s);
        assertTrue(noIds(a.sections()).containsAll(noIds(b.sections())));
        assertEquals(0, a.merge(b), "a second merge adds nothing");
        assertFalse(a.takeChanged());
    }

    @Test
    void mergeKeepsOurCopy() {
        RouteMemory ours = new RouteMemory();
        ours.add(List.of(line(Kind.PLATFORM, 1, 0, 9, 5, 0)));
        List<Section> before = ours.sections();
        RouteMemory theirs = new RouteMemory();
        theirs.add(List.of(line(Kind.PLATFORM, 1, 1, 10, 5, 1))); // the same platform, a block over and to the side
        assertEquals(0, ours.merge(theirs));
        assertEquals(before, ours.sections());
        // either way round: their short piece lies inside our long one
        theirs = new RouteMemory();
        theirs.add(List.of(line(Kind.PLATFORM, 1, 2, 4, 5, 0)));
        assertEquals(0, ours.merge(theirs));
        // another kind in the same place is added
        theirs = new RouteMemory();
        theirs.add(List.of(line(Kind.ACROSS_CLIMB, 1, 0, 9, 5, 0)));
        assertEquals(1, ours.merge(theirs));
        assertEquals(before.get(0), ours.sections().get(0));
    }

    @Test
    void mergeGivesTheImportedRoutesNewIds() {
        RouteMemory ours = new RouteMemory();
        ours.add(route(0, 0));
        ours.add(route(0, 30));
        RouteMemory theirs = new RouteMemory();
        theirs.add(route(100, 0)); // their route 1 and 2, the same ids as ours
        theirs.add(route(100, 30));
        Set<Integer> ourIds = new HashSet<>();
        for (Section s : ours.sections()) ourIds.add(s.route());
        assertEquals(6, ours.merge(theirs));
        List<Section> added = ours.sections().subList(6, 12);
        for (Section s : added) assertFalse(ourIds.contains(s.route()), "an imported section kept an id of ours");
        assertEquals(added.get(0).route(), added.get(2).route(), "one imported route keeps one id");
        assertEquals(added.get(3).route(), added.get(5).route());
        assertNotEquals(added.get(0).route(), added.get(3).route(), "two imported routes keep two ids");
        // a route added afterwards gets an id of its own
        int next = ours.add(route(500, 0)).get(0).route();
        for (Section s : ours.sections().subList(0, 12)) assertNotEquals(next, s.route());
    }

    @Test
    void mergeKeepsBlocks() {
        RouteMemory ours = new RouteMemory(), theirs = new RouteMemory();
        theirs.add(withBlocks(route(0, 0)));
        assertEquals(3, ours.merge(theirs));
        assertEquals(theirs.sections().stream().map(Section::blocks).toList(), ours.sections().stream().map(Section::blocks).toList());
        assertEquals("u1", ours.sections().get(0).under(1));
    }

    @Test
    void mergeReadsAFormat1File(@TempDir Path dir) throws Exception {
        Path f = dir.resolve("friend.txt");
        Files.writeString(f, """
                # MinePather route memory: one section per line
                # kind number route walked, the block stood on most (x y z), then the positions in walking order
                ground 1 7 2026-12-01 0 0 0 0 0 0 1 0 0 2 0 0
                up-climb 1 7 2026-12-01 5 3 1 4 1 0 5 2 0 5 3 1
                """);
        RouteMemory ours = new RouteMemory();
        ours.add(route(100, 0));
        assertEquals(2, ours.merge(RouteMemory.read(f)));
        List<Section> added = ours.sections().subList(3, 5);
        assertEquals(Kind.GROUND, added.get(0).kind());
        assertEquals(List.of(new Pos(4, 1, 0), new Pos(5, 2, 0), new Pos(5, 3, 1)), added.get(1).at());
        assertEquals(LocalDate.of(2026, 12, 1), added.get(1).walked());
        assertTrue(added.stream().allMatch(s -> s.blocks().isEmpty()));
        Path out = dir.resolve("ours.txt");
        ours.write(out);
        assertEquals(ours.sections(), RouteMemory.read(out).sections());
    }

    @Test
    void mergeLeavesShownOut() {
        RouteMemory theirs = new RouteMemory();
        theirs.add(route(0, 0));
        theirs.addShown(route(100, 0)); // #path showed it; never walked
        RouteMemory ours = new RouteMemory();
        assertEquals(3, ours.merge(theirs));
        assertTrue(ours.sections().stream().allMatch(s -> s.start().x() < 100));
    }

    /** A random walk of 20 positions somewhere in a 4000-block square. */
    static Section randomSection(Random r) {
        int x = r.nextInt(4000) - 2000, y = r.nextInt(100), z = r.nextInt(4000) - 2000;
        List<Pos> at = new ArrayList<>();
        for (int k = 0; k < 20; k++) {
            at.add(new Pos(x, y, z));
            switch (r.nextInt(4)) {
                case 0 -> x++;
                case 1 -> z++;
                case 2 -> x--;
                default -> y++;
            }
        }
        return new Section(Kind.values()[r.nextInt(Kind.values().length)], 1, 0, at, at.get(0), DAY);
    }

    @Test
    void mergeOf5000SectionsTakesUnderASecond() {
        Random r = new Random(9);
        RouteMemory ours = new RouteMemory(), theirs = new RouteMemory();
        List<Section> a = new ArrayList<>(), b = new ArrayList<>();
        for (int k = 0; k < 5000; k++) a.add(randomSection(r));
        for (int k = 0; k < 5000; k++) b.add(randomSection(r));
        ours.add(a); // one route each, so add compares nothing and all 5,000 stay
        theirs.add(b);
        int kept = ours.sections().size(), offered = theirs.sections().size();
        assertEquals(5000, kept);
        int[] added = new int[1];
        assertTimeout(Duration.ofSeconds(1), () -> added[0] = ours.merge(theirs));
        assertTrue(added[0] > 0 && added[0] <= offered);
        assertEquals(kept + added[0], ours.sections().size());
        assertEquals(0, ours.merge(theirs));
    }
}
