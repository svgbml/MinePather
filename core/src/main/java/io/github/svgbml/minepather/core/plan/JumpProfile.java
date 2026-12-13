package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.PlayerSim;

/**
 * The jump and run numbers for a player's effects (split out of GuideMap). Without any they're the measured ones in
 * GuideMap; with jump boost, slow falling or levitation the jump arc is worked out tick by tick, and every distance
 * run or jumped grows with speed. That's on the generous side (in the air speed counts for less), which only means
 * the planner's search, which simulates the real thing, gets to try a little more.
 */
final class JumpProfile {
    static final JumpProfile PLAIN = new JumpProfile(new Key(0, 0, false, 0, 0));
    private static final java.util.Map<Key, JumpProfile> MADE = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * What the profile is made from: effect levels, slow falling, and levitation with the ticks it has left
     * (in tens, at most the arc's length).
     */
    record Key(int jumpBoost, int speed, boolean slowFalling, int levitation, int levitationTicks) {}

    final Key key;
    final boolean plain;
    final double peak, k, maxSpeed;
    final double[] arc = new double[400];
    /** The tick a jump comes back down to its take-off height. */
    final int land;

    static JumpProfile of(int jumpBoost, int speed) {
        return of(new Key(jumpBoost, Math.max(0, speed), false, 0, 0));
    }

    /** For this player's effects. */
    static JumpProfile of(PlayerSim p) {
        int lt = p.levitation == 0 ? 0 : p.levitationTicks < 0 ? 400 : Math.min(400, p.levitationTicks / 10 * 10);
        return of(new Key(p.jumpBoost, Math.max(0, p.speedEffect), p.slowFalling, lt == 0 ? 0 : p.levitation, lt));
    }

    private static JumpProfile of(Key key) {
        if (key.equals(PLAIN.key)) return PLAIN;
        return MADE.computeIfAbsent(key, JumpProfile::new);
    }

    private JumpProfile(Key key) {
        this.key = key;
        plain = key.equals(new Key(0, 0, false, 0, 0));
        k = 1 + 0.2 * key.speed;
        maxSpeed = GuideMap.MAX_SPEED * k;
        double y = 0, vy = 0.42 + 0.1 * key.jumpBoost, top = 0;
        int l = 0;
        for (int t = 1; t < arc.length; t++) {
            y += vy;
            // levitation pulls up while it lasts (PlayerSim.travel), slow falling falls at an eighth of gravity
            if (t <= key.levitationTicks) vy = (vy + (0.05 * key.levitation - vy) * 0.2) * 0.98;
            else vy = (vy - (vy <= 0 && key.slowFalling ? 0.01 : 0.08)) * 0.98;
            arc[t] = y;
            top = Math.max(top, y);
            if (l == 0 && y < 0) l = t;
        }
        peak = top;
        land = l == 0 ? arc.length - 1 : l;
    }

    int jumpBoost() {
        return key.jumpBoost;
    }

    int speed() {
        return key.speed;
    }

    /** Sprint-jump travel after t ticks (the measured table past the 12th tick, in proportion before it). */
    double travel(int t) {
        return k * (t >= 12 ? GuideMap.TRAVEL[Math.min(t, GuideMap.TRAVEL.length - 1)] : GuideMap.TRAVEL[12] * t / 12);
    }

    /** The tick a jump lands on a floor {@code up} blocks above take-off: the first tick past the top below it. */
    int landing(double up) {
        int t = 1;
        while (t < arc.length - 1 && (arc[t] >= up || arc[t] > arc[t - 1])) t++;
        return t;
    }

    double reach(double up) {
        if (up > peak) return 0;
        // a landing at or above take-off: scaled like the measured 5.3 blocks flat (travel 4.323 by tick 12)
        double scale = up >= 0 ? 3.7 / GuideMap.TRAVEL[12] : 1;
        return travel(landing(up)) * scale + 1.6;
    }
}
