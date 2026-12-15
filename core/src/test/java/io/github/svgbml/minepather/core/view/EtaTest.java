package io.github.svgbml.minepather.core.view;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EtaTest {
    @Test
    void wholePlanCountsDown() {
        assertEquals("8.2 s left", Eta.text(164, true));
        assertEquals("8.1 s left", Eta.text(162, true));
    }

    @Test
    void partialPlanIsAtLeast() {
        assertEquals("≥ 8.2 s left", Eta.text(164, false));
    }

    @Test
    void roundsToATenth() {
        assertEquals("8.2 s left", Eta.text(163, true)); // 8.15 s, half up
        assertEquals("0.1 s left", Eta.text(1, true));    // 0.05 s
        assertEquals("12.0 s left", Eta.text(240, true));
    }

    @Test
    void nothingLeftIsEmpty() {
        assertEquals("", Eta.text(0, true));
        assertEquals("", Eta.text(-3, false));
    }
}
