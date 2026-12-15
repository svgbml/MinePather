package io.github.svgbml.minepather.core.plan;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** #explore's spiral: square rings of chunks round the start, 4 chunks apart, each walked round before the next. */
class SpiralTest {
    @Test
    void firstRingIsFourChunksOut() {
        assertArrayEquals(new int[]{4, 0}, Spiral.next(0, 0, Set.of()));
        assertArrayEquals(new int[]{14, -3}, Spiral.next(10, -3, Set.of()));
    }

    @Test
    void goesRoundBeforeGoingOut() {
        Set<Long> seen = new HashSet<>();
        int[][] want = {{4, 0}, {4, -4}, {0, -4}, {-4, -4}, {-4, 0}, {-4, 4}, {0, 4}, {4, 4}, {8, 0}, {8, -4}};
        for (int[] w : want) {
            int[] at = Spiral.next(0, 0, seen);
            assertArrayEquals(w, at);
            seen.add(Spiral.key(at[0], at[1]));
        }
    }

    @Test
    void skipsSeenChunks() {
        Set<Long> seen = new HashSet<>(Set.of(Spiral.key(4, 0), Spiral.key(4, -4)));
        assertArrayEquals(new int[]{0, -4}, Spiral.next(0, 0, seen));
        // a chunk seen that isn't on the ring changes nothing
        seen.add(Spiral.key(1, 1));
        assertArrayEquals(new int[]{0, -4}, Spiral.next(0, 0, seen));
    }

    @Test
    void givesUpPastTheCap() {
        Set<Long> seen = new HashSet<>();
        int r = Spiral.STEP * Spiral.MAX_RING;
        for (int x = -r; x <= r; x++)
            for (int z = -r; z <= r; z++) seen.add(Spiral.key(x, z));
        assertNull(Spiral.next(0, 0, seen));
    }

    /** Review Focus 5: with every chunk of rings 1 to 31 seen (about 63,000), the answer comes within 50 ms. */
    @Test
    void atTheCapItAnswersFast() {
        Set<Long> seen = new HashSet<>();
        int r = Spiral.STEP * (Spiral.MAX_RING - 1);
        for (int x = -r; x <= r; x++)
            for (int z = -r; z <= r; z++) seen.add(Spiral.key(x, z));
        assertTrue(seen.size() > 60_000);
        Spiral.next(0, 0, seen); // warm up
        long t0 = System.nanoTime();
        int[] at = Spiral.next(0, 0, seen);
        long ms = (System.nanoTime() - t0) / 1_000_000;
        assertArrayEquals(new int[]{Spiral.STEP * Spiral.MAX_RING, 0}, at);
        assertTrue(ms < 50, ms + " ms");
    }
}
