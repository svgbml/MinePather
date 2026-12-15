package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.Terrain;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JumpFinderTest {
    private static final JumpCourse COURSE = new JumpCourse().build();

    /** The box over stations first to last (1-based), as JumpCourse lays them out along x. */
    private static int[] over(int first, int last) {
        return new int[]{(first - 1) * JumpCourse.LANE - 5, JumpCourse.Y - 8, -14, (last - 1) * JumpCourse.LANE + 5, JumpCourse.Y + 8, 14};
    }

    private static JumpCourse.Station station(String id) {
        for (JumpCourse.Station s : COURSE.stations) if (s.id.endsWith("-" + id)) return s;
        throw new AssertionError("no station " + id);
    }

    /** Whether one of the finds jumps from the station's last run-up block to its goal. */
    private static boolean findsStation(List<JumpFinder.Found> found, String id) {
        JumpCourse.Station s = station(id);
        Goal.Block from = new Goal.Block(s.goal[0], JumpCourse.Y, -1), to = new Goal.Block(s.goal[0], s.goal[1], s.goal[2]);
        for (JumpFinder.Found f : found) if (f.from().equals(from) && f.to().equals(to)) return true;
        return false;
    }

    @Test
    void fourBFindsTheFourBStation() {
        List<JumpFinder.Found> found = JumpFinder.find(COURSE.world, over(1, 10), "4b", 8, () -> false);
        assertTrue(findsStation(found, "4b"), found.toString());
        for (JumpFinder.Found f : found) assertTrue(f.result().made() && f.result().kind().equals("4b"));
    }

    @Test
    void fourBDoesNotFindTheThreeB() {
        List<JumpFinder.Found> found = JumpFinder.find(COURSE.world, over(1, 10), "4b", 8, () -> false);
        assertFalse(findsStation(found, "3b"), found.toString());
        assertFalse(findsStation(found, "3b-standing"), found.toString());
    }

    @Test
    void neoFindsTheNeoStation() {
        List<JumpFinder.Found> found = JumpFinder.find(COURSE.world, over(23, 27), "neo", 8, () -> false);
        assertTrue(findsStation(found, "neo-1"), found.toString());
    }

    @Test
    void anUnknownKindIsRefused() {
        assertFalse(JumpFinder.known("7q"));
        assertFalse(JumpFinder.known("4b+1"));
        assertTrue(JumpFinder.known("3x1+0.5"));
        assertTrue(JumpFinder.known("5-2"));
        assertTrue(JumpFinder.known("ladder"));
        assertThrows(IllegalArgumentException.class, () -> JumpFinder.find(COURSE.world, over(1, 10), "7q", 8, () -> false));
    }

    @Test
    void atTheCapMatchingTakesUnderASecond() {
        World w = Terrain.generate(97, 7);
        int[] box = {0, 63 - JumpFinder.HEIGHT, 0, 96, 63 + JumpFinder.HEIGHT, 96};
        double[] near = {48.5, 64, 48.5};
        ThreadMXBean t = ManagementFactory.getThreadMXBean();
        for (String kind : new String[]{"3b", "neo", "ladder"}) {
            long t0 = t.getCurrentThreadCpuTime();
            List<int[]> c = JumpFinder.candidates(w, box, kind, near);
            long ms = (t.getCurrentThreadCpuTime() - t0) / 1_000_000;
            assertTrue(ms < 1000, kind + ": " + ms + " ms");
            assertTrue(c.size() <= JumpFinder.CANDIDATES);
        }
    }
}
