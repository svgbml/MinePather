package io.github.svgbml.minepather.core.plan;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The guide map's Dijkstra queue of longs: smallest first, duplicates kept, growing past its first array. */
class LongHeapTest {
    /** A new heap is empty, and is empty again once everything added has come out. */
    @Test
    void empty() {
        GuideMap.LongHeap h = new GuideMap.LongHeap();
        assertTrue(h.isEmpty());
        h.add(3);
        assertFalse(h.isEmpty());
        assertEquals(3, h.poll());
        assertTrue(h.isEmpty());
    }

    /** Values come out sorted, duplicates and all, also past the 1024 it starts with. */
    @Test
    void order() {
        Random r = new Random(2);
        long[] in = new long[5000];
        GuideMap.LongHeap h = new GuideMap.LongHeap();
        for (int i = 0; i < in.length; i++) {
            in[i] = r.nextInt(2000) - 1000;
            h.add(in[i]);
        }
        long[] out = new long[in.length];
        for (int i = 0; i < out.length; i++) out[i] = h.poll();
        Arrays.sort(in);
        assertArrayEquals(in, out);
        assertTrue(h.isEmpty());
    }

    /**
     * The queue has no decrease-key: Dijkstra adds the cell again with the smaller distance (GuideMap.entry), and the
     * smaller entry comes out first, the stale one later.
     */
    @Test
    void decreaseKey() {
        GuideMap.LongHeap h = new GuideMap.LongHeap();
        long stale = GuideMap.entry(7, 5.0F), other = GuideMap.entry(3, 2.5F), better = GuideMap.entry(7, 1.0F);
        h.add(stale);
        h.add(other);
        h.add(better);
        assertEquals(better, h.poll());
        assertEquals(other, h.poll());
        assertEquals(stale, h.poll());
        assertTrue(h.isEmpty());
        assertEquals(7, (int) better);
    }

    /** Adding and polling in turn keeps the order. */
    @Test
    void interleaved() {
        GuideMap.LongHeap h = new GuideMap.LongHeap();
        h.add(5);
        h.add(1);
        assertEquals(1, h.poll());
        h.add(3);
        h.add(8);
        assertEquals(3, h.poll());
        assertEquals(5, h.poll());
        h.add(0);
        assertEquals(0, h.poll());
        assertEquals(8, h.poll());
    }
}
