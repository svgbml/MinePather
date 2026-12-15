package io.github.svgbml.minepather.core.world;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TickRateTest {
    private static final long SECOND = 1_000_000_000L;

    @Test
    void steadyTwentyTpsGivesTwenty() {
        TickRate r = new TickRate();
        assertEquals(20, r.tps(), 0.01);
        for (int k = 0; k < 30; k++) r.add(1000 + 20L * k, 5 * SECOND + k * SECOND);
        assertEquals(20, r.tps(), 0.01);
    }

    @Test
    void packetsTwoSecondsApartGiveTen() {
        TickRate r = new TickRate();
        for (int k = 0; k < 30; k++) r.add(20L * k, 2 * k * SECOND);
        assertEquals(10, r.tps(), 0.01);
    }

    @Test
    void oneLatePacketIsAPauseNotASlowdown() {
        TickRate r = new TickRate();
        long last = 0;
        for (int k = 0; k < 30; k++) {
            long at = k * SECOND + (k == 20 ? 3 * SECOND : 0);
            last = Math.max(last, at); // the packets after it can't arrive before it: they come in a burst
            r.add(20L * k, last);
        }
        assertTrue(r.tps() > 18, "tps " + r.tps());
    }
}
