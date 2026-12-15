package io.github.svgbml.minepather.core.view;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** #measure's line: how far, how far across and up, and the running time between two blocks. */
class MeasureTest {
    @Test
    void textNamesDistanceRiseAndTime() {
        assertEquals("9.5 blocks (9.0 across, +3 up) · 3.2 s of running", Measure.text(new int[]{10, 64, -3}, new int[]{19, 67, -3}, 64));
        assertEquals("5.0 blocks (5.0 across, level) · 1.0 s of running", Measure.text(new int[]{0, 64, 0}, new int[]{3, 64, 4}, 20));
    }

    @Test
    void downIsMinus() {
        assertEquals("12.8 blocks (10.0 across, -8 down) · 0.5 s of running", Measure.text(new int[]{0, 70, 0}, new int[]{-6, 62, 8}, 10));
    }

    @Test
    void noRouteSaysSo() {
        assertEquals("4.0 blocks (4.0 across, level) · no route between them", Measure.text(new int[]{0, 64, 0}, new int[]{0, 64, -4}, -1));
    }
}
