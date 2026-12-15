package io.github.svgbml.minepather.core.view;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RouteLineTest {
    /** A straight path along +x, one point a block, {@code n} steps long. */
    private static List<double[]> straight(int n) {
        List<double[]> p = new ArrayList<>();
        for (int i = 0; i <= n; i++) p.add(new double[]{i, 64, 0});
        return p;
    }

    @Test
    void lengthsAddUpTheSteps() {
        List<double[]> p = List.of(new double[]{0, 0, 0}, new double[]{3, 0, 4}, new double[]{3, 2, 4}, new double[]{3, 2, 4});
        assertArrayEquals(new double[]{0, 5, 7, 7}, RouteLine.lengths(p), 1e-9);
        assertArrayEquals(new double[]{0}, RouteLine.lengths(List.of(new double[]{1, 2, 3})), 1e-9);
    }

    @Test
    void aheadStopsAtTheLength() {
        double[] cum = RouteLine.lengths(straight(40));
        assertEquals(18, RouteLine.ahead(cum, 2, 16));
        assertEquals(18, RouteLine.ahead(cum, 2, 16.5));
        assertEquals(40, RouteLine.ahead(cum, 30, 16));
        assertEquals(7, RouteLine.ahead(cum, 7, 0.5));
    }

    @Test
    void aheadZeroIsTheWholeRoute() {
        double[] cum = RouteLine.lengths(straight(40));
        assertEquals(40, RouteLine.ahead(cum, 3, 0));
        assertEquals(40, RouteLine.ahead(cum, 0, -1));
    }

    @Test
    void behindGoesBackTenBlocks() {
        double[] cum = RouteLine.lengths(straight(40));
        assertEquals(15, RouteLine.behind(cum, 25, 10));
        assertEquals(0, RouteLine.behind(cum, 4, 10));
        assertEquals(25, RouteLine.behind(cum, 25, 0));
    }

    @Test
    void everyPlacesPointsAtTheSpacing() {
        List<double[]> p = straight(10);
        double[] cum = RouteLine.lengths(p);
        List<double[]> pts = RouteLine.every(p, cum, 0, 10, 2, 0.5);
        assertEquals(5, pts.size());
        for (int k = 0; k < 5; k++) {
            double[] q = pts.get(k);
            assertEquals(0.5 + 2 * k, q[0], 1e-9);
            assertEquals(64, q[1], 1e-9);
            assertEquals(0, q[2], 1e-9);
            assertArrayEquals(new double[]{1, 0, 0}, new double[]{q[3], q[4], q[5]}, 1e-9);
        }
    }

    @Test
    void everyStaysPutAsYouWalk() {
        // anchored at the route's start, like the dashes: arrows don't jump forward as the player's step moves
        List<double[]> p = straight(20);
        double[] cum = RouteLine.lengths(p);
        List<double[]> fromStart = RouteLine.every(p, cum, 0, 20, 4, 2);
        List<double[]> fromSeven = RouteLine.every(p, cum, 7, 20, 4, 2);
        List<Double> later = new ArrayList<>();
        for (double[] q : fromStart) if (q[0] >= 7) later.add(q[0]);
        assertEquals(later.size(), fromSeven.size());
        for (int k = 0; k < later.size(); k++) assertEquals(later.get(k), fromSeven.get(k)[0], 1e-9);
    }

    @Test
    void dashesStayPutAsYouWalk() {
        List<double[]> p = straight(20);
        double[] cum = RouteLine.lengths(p);
        List<double[]> all = RouteLine.pieces(p, cum, 0, 20, 0.5, 0.35);
        List<double[]> later = RouteLine.pieces(p, cum, 7, 20, 0.5, 0.35);
        List<double[]> expect = new ArrayList<>();
        for (double[] d : all) if (d[6] > 7) expect.add(d);
        assertEquals(expect.size(), later.size());
        for (int k = 0; k < expect.size(); k++) assertArrayEquals(expect.get(k), later.get(k), 1e-9);
        // each dash is at most 0.5 long, and the first starts where the route does
        for (double[] d : all) assertTrue(Math.abs(d[3] - d[0]) <= 0.5 + 1e-9);
        assertEquals(0, all.get(0)[0], 1e-9);
        assertEquals(0.5, all.get(0)[3], 1e-9);
        // the second starts 0.85 in: a gap of 0.35
        assertEquals(0.85, all.get(1)[0], 1e-9);
    }

    @Test
    void noGapIsWholeSteps() {
        List<double[]> p = straight(6);
        double[] cum = RouteLine.lengths(p);
        List<double[]> s = RouteLine.pieces(p, cum, 2, 5, 0, 0);
        assertEquals(3, s.size());
        for (int k = 0; k < 3; k++) {
            double[] d = s.get(k);
            assertArrayEquals(new double[]{2 + k, 64, 0, 3 + k, 64, 0, 3 + k}, d, 1e-9);
        }
    }

    @Test
    void phaseMovesFourBlocksASecond() {
        double p0 = RouteLine.phase(100, 0, 4, 2);
        assertEquals(p0, RouteLine.phase(120, 0, 4, 2), 1e-9);
        assertEquals((p0 + 1) % 2, RouteLine.phase(105, 0, 4, 2), 1e-9);
        assertEquals((p0 + 0.1) % 2, RouteLine.phase(100, 0.5f, 4, 2), 1e-6);
    }
}
