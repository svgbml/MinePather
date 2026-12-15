package io.github.svgbml.minepather.core.view;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BorderGridTest {
    /** A border 50 wide round 0 0, as /worldborder set 50 makes it. */
    private static final double MIN = -25, MAX = 25;

    @Test
    void nothingFarFromTheBorder() {
        assertTrue(BorderGrid.lines(MIN, MAX, MIN, MAX, 0, 64, 0).isEmpty());
        assertTrue(BorderGrid.lines(MIN, MAX, MIN, MAX, 8.9, 64, -8.9).isEmpty()); // 16.1 from two sides
    }

    @Test
    void aSideWithinReachHasItsGrid() {
        // 10 blocks from the east side (x = 25), well away from its ends
        List<double[]> l = BorderGrid.lines(MIN, MAX, MIN, MAX, 15.3, 64.5, 0.7);
        assertEquals(33 + 17, l.size());
        int up = 0, along = 0;
        for (double[] s : l) {
            assertEquals(MAX, s[0], 1e-9);
            assertEquals(MAX, s[3], 1e-9);
            if (s[2] == s[5]) { // up the side: a block apart in z, from 8 below to 8 above
                up++;
                assertEquals(56, s[1], 1e-9);
                assertEquals(72, s[4], 1e-9);
                assertEquals(Math.rint(s[2]), s[2], 1e-9);
                assertTrue(s[2] >= -16 && s[2] <= 16);
            } else { // along it: a block apart in y, 33 blocks long
                along++;
                assertEquals(s[1], s[4], 1e-9);
                assertEquals(-16, s[2], 1e-9);
                assertEquals(16, s[5], 1e-9);
            }
        }
        assertEquals(33, up);
        assertEquals(17, along);
    }

    @Test
    void theGridStaysPutAsYouWalk() {
        // half a block further along the side: the same lines (they sit on whole blocks)
        List<double[]> a = BorderGrid.lines(MIN, MAX, MIN, MAX, 15, 64.2, 0.2), b = BorderGrid.lines(MIN, MAX, MIN, MAX, 15, 64.7, 0.7);
        assertEquals(a.size(), b.size());
        for (int i = 0; i < a.size(); i++) assertEquals(List.of(box(a.get(i))), List.of(box(b.get(i))));
    }

    @Test
    void theGridEndsAtTheCorner() {
        // 5 from the north side (z = -25) near its west end: its lines go no further west than x = -25
        List<double[]> l = BorderGrid.lines(MIN, MAX, MIN, MAX, -20, 64, -20);
        java.util.Set<Double> ups = new java.util.TreeSet<>();
        int along = 0, west = 0;
        for (double[] s : l) {
            if (s[0] == MIN && s[3] == MIN) west++;
            if (s[2] != MIN || s[5] != MIN) continue;
            if (s[0] == s[3]) ups.add(s[0]);
            else {
                along++;
                assertEquals(MIN, Math.min(s[0], s[3]), 1e-9);
                assertEquals(-4, Math.max(s[0], s[3]), 1e-9);
            }
        }
        assertEquals(17, along);
        // up the north side from x = -25 to -4
        assertEquals(22, ups.size());
        assertEquals(MIN, ups.iterator().next(), 1e-9);
        assertTrue(west > 0, "the west side is near too");
    }

    private static String box(double[] s) {
        return java.util.Arrays.toString(s);
    }
}
