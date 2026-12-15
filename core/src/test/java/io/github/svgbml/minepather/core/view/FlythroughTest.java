package io.github.svgbml.minepather.core.view;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlythroughTest {
    private static final double DT = 0.05;

    /** A straight path along +z from (x, y, z), {@code n} points {@code step} apart. */
    private static List<double[]> straight(double x, double y, double z, int n, double step) {
        List<double[]> p = new ArrayList<>();
        for (int i = 0; i < n; i++) p.add(new double[]{x, y, z + i * step});
        return p;
    }

    /** Minecraft's yaw (degrees) looking along (dx, dz). */
    private static double yawOf(double dx, double dz) {
        return Math.toDegrees(Math.atan2(-dx, dz));
    }

    private static double angle(double a, double b) {
        double d = (a - b) % 360;
        if (d > 180) d -= 360;
        if (d < -180) d += 360;
        return Math.abs(d);
    }

    @Test
    void startsFourBehindAndThreeAbove() {
        Flythrough f = new Flythrough(straight(0.5, 64, 0.5, 60, 0.28));
        Flythrough.Pose q = f.pose();
        assertEquals(0.5, q.x(), 1e-9);
        assertEquals(67, q.y(), 1e-9);
        assertEquals(-3.5, q.z(), 1e-9);
        assertEquals(0, angle(q.yaw(), 0), 1e-6);
        // looks at (0.5, 65, 0.5): 2 down over 4 along
        assertEquals(Math.toDegrees(Math.atan2(2, 4)), q.pitch(), 1e-4);
    }

    @Test
    void movesEightBlocksASecond() {
        Flythrough f = new Flythrough(straight(0.5, 64, 0.5, 100, 0.28));
        Flythrough.Pose q = null;
        for (int i = 0; i < 20; i++) q = f.step(DT);
        assertEquals(8, f.along(), 1e-9);
        assertEquals(8.5, q.point()[2], 1e-9);
        assertEquals(0.5, q.point()[0], 1e-9);
    }

    @Test
    void looksAtTheRoute() {
        List<double[]> p = new ArrayList<>();
        for (int i = 0; i < 400; i++) {
            double t = i * 0.1;
            p.add(new double[]{6 * Math.sin(t / 4), 64 + Math.sin(t) * 0.5, t * 1.5});
        }
        Flythrough f = new Flythrough(p);
        while (!f.done()) {
            Flythrough.Pose q = f.step(DT);
            double dx = q.point()[0] - q.x(), dy = q.point()[1] + Flythrough.LOOK_UP - q.y(), dz = q.point()[2] - q.z();
            double yaw = yawOf(dx, dz), pitch = -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
            assertTrue(angle(q.yaw(), yaw) < 0.01, "yaw " + q.yaw() + " against " + yaw);
            assertEquals(pitch, q.pitch(), 0.01);
        }
    }

    @Test
    void turnsSmoothlyAtACorner() {
        List<double[]> p = new ArrayList<>();
        for (int i = 0; i <= 80; i++) p.add(new double[]{0, 64, i * 0.25});
        for (int i = 1; i <= 120; i++) p.add(new double[]{i * 0.25, 64, 20});
        Flythrough f = new Flythrough(p);
        float last = f.pose().yaw();
        double passed = -1;
        while (!f.done()) {
            Flythrough.Pose q = f.step(DT);
            assertTrue(angle(q.yaw(), last) <= 12, "turned " + angle(q.yaw(), last) + " in one step");
            last = q.yaw();
            if (passed < 0 && f.along() > 20) passed = 0;
            else if (passed >= 0) passed += DT;
            if (passed >= 2.5 - 1e-9 && passed < 2.5 + DT / 2) assertTrue(angle(q.yaw(), -90) < 1, "yaw " + q.yaw());
        }
        assertTrue(passed >= 2.5);
    }

    @Test
    void jumpsDontBobTheCamera() {
        // run 4 blocks, then a sprint jump's arc (the game's 0.42 jump, gravity 0.08, drag 0.98), then run on
        List<double[]> p = new ArrayList<>();
        double z = 0, y = 64;
        for (int i = 0; i < 15; i++, z += 0.28) p.add(new double[]{0.5, 64, z});
        double vy = 0.42, top = 64;
        do {
            p.add(new double[]{0.5, y, z});
            y += vy;
            vy = (vy - 0.08) * 0.98;
            z += 0.33;
            top = Math.max(top, y);
        } while (y > 64);
        for (int i = 0; i < 40; i++, z += 0.28) p.add(new double[]{0.5, 64, z});
        assertTrue(top - 64 > 1.2);
        Flythrough f = new Flythrough(p);
        double lo = f.pose().y(), hi = lo;
        while (!f.done()) {
            double cy = f.step(DT).y();
            lo = Math.min(lo, cy);
            hi = Math.max(hi, cy);
        }
        assertTrue(hi - lo < 0.05, "the camera bobbed " + (hi - lo));
    }

    @Test
    void aStepUpRaisesTheCamera() {
        List<double[]> p = new ArrayList<>();
        for (int i = 0; i <= 40; i++) p.add(new double[]{0.5, 64, i * 0.25});
        for (int i = 1; i <= 100; i++) p.add(new double[]{0.5, 65, 10 + i * 0.25});
        Flythrough f = new Flythrough(p);
        while (f.along() < 10.5) f.step(DT);
        for (int i = 0; i < 40; i++) f.step(DT);
        assertEquals(68, f.pose().y(), 0.05);
    }

    @Test
    void ladderKeepsTheHeading() {
        List<double[]> p = new ArrayList<>();
        for (int i = 0; i <= 40; i++) p.add(new double[]{i * 0.25, 64, 0.5}); // along +x: yaw -90
        for (int i = 1; i <= 50; i++) p.add(new double[]{10, 64 + i * 0.1, 0.5}); // 5 up a ladder
        Flythrough f = new Flythrough(p);
        while (f.along() < 10) f.step(DT);
        while (!f.done()) {
            Flythrough.Pose q = f.step(DT);
            assertTrue(angle(q.heading(), -90) < 1, "heading " + q.heading());
        }
    }

    @Test
    void doneAtTheEnd() {
        List<double[]> p = straight(0.5, 64, 0.5, 50, 0.3);
        Flythrough f = new Flythrough(p);
        assertEquals(f.length() / 8, f.seconds(), 1e-9);
        double t = 0;
        while (t < f.seconds() - 1e-9) {
            assertFalse(f.done());
            f.step(DT);
            t += DT;
        }
        assertTrue(f.done());
        double[] end = p.get(p.size() - 1);
        assertEquals(end[2], f.pose().point()[2], 1e-9);
        assertEquals(p.size() - 1, f.pose().step());
    }

    @Test
    void scrollSpeedIsBounded() {
        Flythrough f = new Flythrough(straight(0, 64, 0, 40, 0.3));
        f.speed(0.1);
        assertEquals(1, f.speed(), 1e-9);
        f.speed(500);
        assertEquals(64, f.speed(), 1e-9);
        assertEquals(f.length() / 64, f.seconds(), 1e-9);
    }

    @Test
    void tooShortIsDoneAtOnce() {
        assertTrue(new Flythrough(straight(0, 64, 0, 1, 0.3)).done());
        assertTrue(new Flythrough(straight(0, 64, 0, 2, 0.5)).done());
        assertFalse(new Flythrough(straight(0, 64, 0, 5, 0.5)).done());
    }

    @Test
    void stepZeroChangesNothing() {
        Flythrough f = new Flythrough(straight(0, 64, 0, 60, 0.3));
        f.step(0.4);
        Flythrough.Pose a = f.pose(), b = f.step(0);
        assertEquals(a.x(), b.x(), 0);
        assertEquals(a.y(), b.y(), 0);
        assertEquals(a.z(), b.z(), 0);
        assertEquals(a.yaw(), b.yaw(), 0);
    }

    @Test
    void aLongRouteStepsFast() {
        List<double[]> p = new ArrayList<>();
        for (int i = 0; i < 4000; i++) p.add(new double[]{Math.sin(i / 50.0) * 20, 64 + (i % 37) * 0.05, i * 0.3});
        ThreadMXBean bean = ManagementFactory.getThreadMXBean();
        Flythrough warm = new Flythrough(p);
        for (int i = 0; i < 2000; i++) warm.step(0.01);
        long start = bean.getCurrentThreadCpuTime();
        Flythrough f = new Flythrough(p);
        for (int i = 0; i < 10_000; i++) f.step(0.01);
        long ms = (bean.getCurrentThreadCpuTime() - start) / 1_000_000;
        assertTrue(ms < 50, ms + " ms");
    }
}
