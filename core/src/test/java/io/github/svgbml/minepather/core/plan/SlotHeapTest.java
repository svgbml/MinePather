package io.github.svgbml.minepather.core.plan;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The guide map's heap of slots: smallest key first, each slot in it once, a push that lowers a key moves it up. */
class SlotHeapTest {
    /** A new heap is empty, and is empty again once everything pushed has come out. */
    @Test
    void empty() {
        GuideMap.SlotHeap h = new GuideMap.SlotHeap(4);
        assertTrue(h.isEmpty());
        h.push(2, 7);
        assertFalse(h.isEmpty());
        assertEquals(2, h.poll());
        assertTrue(h.isEmpty());
    }

    /** Slots come out in the order of their keys, whatever order they went in. */
    @Test
    void order() {
        int n = 500;
        GuideMap.SlotHeap h = new GuideMap.SlotHeap(n);
        Random r = new Random(1);
        for (int s = 0; s < n; s++) h.push(s, r.nextInt(1000));
        long last = Long.MIN_VALUE;
        int count = 0;
        while (!h.isEmpty()) {
            int s = h.poll();
            assertTrue(h.key(s) >= last, "slot " + s + " out of order");
            last = h.key(s);
            count++;
        }
        assertEquals(n, count);
    }

    /** Pushing a slot again with a smaller key moves it ahead; with a larger key changes nothing; it comes out once. */
    @Test
    void decreaseKey() {
        GuideMap.SlotHeap h = new GuideMap.SlotHeap(4);
        h.push(0, 10);
        h.push(1, 20);
        h.push(2, 30);
        h.push(2, 5); // lower: now first
        h.push(0, 50); // higher: ignored
        assertEquals(5, h.key(2));
        assertEquals(10, h.key(0));
        List<Integer> out = new ArrayList<>();
        while (!h.isEmpty()) out.add(h.poll());
        assertEquals(List.of(2, 0, 1), out);
    }

    /** A slot polled can be pushed again, with any key. */
    @Test
    void pushAgainAfterPoll() {
        GuideMap.SlotHeap h = new GuideMap.SlotHeap(2);
        h.push(0, 1);
        h.push(1, 2);
        assertEquals(0, h.poll());
        h.push(0, 9);
        assertEquals(1, h.poll());
        assertEquals(0, h.poll());
        assertEquals(9, h.key(0));
        assertTrue(h.isEmpty());
    }
}
