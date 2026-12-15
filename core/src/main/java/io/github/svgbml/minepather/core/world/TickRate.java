package io.github.svgbml.minepather.core.world;

/**
 * The server's tick rate, from the time packets it sends about once a second: game ticks passed over seconds passed,
 * capped at 20, averaged over the last {@value #WINDOW} intervals. An interval more than 3 times as long as its ticks
 * should take is a pause (a hiccup in the connection) and left out, unless at least half the window is like that:
 * then the server is simply that slow. Thread-safe: packets come in on one thread, the rate is read on another.
 */
public final class TickRate {
    /** How many intervals the mean covers. */
    public static final int WINDOW = 10;

    private final long[] ticks = new long[WINDOW];
    private final long[] nanos = new long[WINDOW];
    private int n, next;
    private long lastTime, lastNanos;
    private boolean any;

    /** One time packet: the world's game time, and when it came ({@link System#nanoTime}). */
    public synchronized void add(long gameTime, long nanos) {
        if (any && gameTime < lastTime) reset(); // another world
        if (any) {
            ticks[next] = gameTime - lastTime;
            this.nanos[next] = nanos - lastNanos;
            next = (next + 1) % WINDOW;
            n = Math.min(n + 1, WINDOW);
        }
        lastTime = gameTime;
        lastNanos = nanos;
        any = true;
    }

    /** Ticks per second, 20 until two packets came. */
    public synchronized double tps() {
        if (n == 0) return 20;
        double sum = 0, all = 0;
        int kept = 0;
        for (int i = 0; i < n; i++) {
            double rate = ticks[i] <= 0 ? 0 : nanos[i] <= 0 ? 20 : Math.min(20, ticks[i] / (nanos[i] / 1e9));
            all += rate;
            if (nanos[i] / 1e9 > 3 * ticks[i] / 20.0) continue; // a pause
            sum += rate;
            kept++;
        }
        return kept * 2 > n ? sum / kept : all / n;
    }

    /** Forgets every packet, as on leaving a world. */
    public synchronized void reset() {
        n = 0;
        next = 0;
        any = false;
    }
}
