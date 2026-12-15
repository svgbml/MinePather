package io.github.svgbml.minepather.core.view;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ZoomMathTest {
    @Test
    void scrollStepsMultiplyTheStart() {
        assertEquals(4, ZoomMath.level(4, 0), 1e-9);
        assertEquals(5, ZoomMath.level(4, 1), 1e-9);
        assertEquals(3.2, ZoomMath.level(4, -1), 1e-9);
        assertEquals(ZoomMath.level(4, 1), ZoomMath.level(4, 0.5) * Math.sqrt(ZoomMath.STEP), 1e-9); // a trackpad's half step
    }

    @Test
    void zoomStaysInItsRange() {
        assertEquals(ZoomMath.MIN, ZoomMath.level(4, -100), 1e-9);
        assertEquals(ZoomMath.MAX, ZoomMath.level(4, 100), 1e-9);
    }

    @Test
    void notSmoothJumpsStraightThere() {
        assertEquals(4, ZoomMath.ease(1, 4, 0.016, false), 1e-9);
    }

    @Test
    void smoothEasesAndArrives() {
        double z = 1;
        double last = z;
        for (int frame = 0; frame < 6; frame++) {
            z = ZoomMath.ease(z, 4, 1 / 60.0, true);
            assertTrue(z > last && z < 4, "moves toward the target without passing it: " + z);
            last = z;
        }
        // the same time in fewer, longer frames gets about as far: the easing doesn't depend on the frame rate
        double slow = ZoomMath.ease(ZoomMath.ease(1, 4, 0.05, true), 4, 0.05, true);
        assertEquals(z, slow, 1e-9);
        for (int frame = 0; frame < 120; frame++) z = ZoomMath.ease(z, 4, 1 / 60.0, true);
        assertEquals(4, z, 0);
        // zooming back out after release ends exactly at 1
        for (int frame = 0; frame < 120; frame++) z = ZoomMath.ease(z, 1, 1 / 60.0, true);
        assertEquals(1, z, 0);
    }

    @Test
    void fovMagnifiesTheMiddleOfTheScreen() {
        assertEquals(70, ZoomMath.fov(70, 1), 1e-9);
        double f = ZoomMath.fov(70, 4);
        assertEquals(Math.tan(Math.toRadians(35)) / 4, Math.tan(Math.toRadians(f / 2)), 1e-9);
        assertTrue(f < 70 / 3.0 && f > 70 / 5.0, "about a quarter of the angle: " + f);
        assertEquals(90, ZoomMath.fov(90, 0.5), 1e-9); // never wider than without zoom
    }

    @Test
    void mouseTurnsSlowerByTheZoom() {
        assertEquals(1, ZoomMath.mouse(1), 1e-9);
        assertEquals(0.25, ZoomMath.mouse(4), 1e-9);
        assertEquals(1, ZoomMath.mouse(0.5), 1e-9);
    }
}
