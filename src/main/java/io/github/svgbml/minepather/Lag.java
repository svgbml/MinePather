package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.world.TickRate;

import java.util.Locale;

/** The server's tick rate, fed by {@code TimePacketMixin} from the time packets the server sends about once a second. */
public final class Lag {
    private Lag() {}

    /** Shown in the status line below this. */
    static final double SHOW_BELOW = 19;

    static final TickRate RATE = new TickRate();

    /** One time packet with the world's game time, as it comes in. */
    public static void time(long gameTime) {
        RATE.add(gameTime, System.nanoTime());
    }

    /** " · server 14.2 tps" while the server runs slow, else "". */
    static String tag() {
        double tps = RATE.tps();
        return tps < SHOW_BELOW ? String.format(Locale.ROOT, " · server %.1f tps", tps) : "";
    }
}
