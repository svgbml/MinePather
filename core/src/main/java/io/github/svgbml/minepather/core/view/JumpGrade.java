package io.github.svgbml.minepather.core.view;

import java.util.List;
import java.util.Locale;

/**
 * The coach's grade for a jump you made yourself, against the planned one: how many ticks late you took off, how far
 * short of the planned landing you came down, and whether you made it at all.
 */
public final class JumpGrade {
    private JumpGrade() {
    }

    /** Within this of the planned landing (blocks) a landing is "on the spot". */
    static final double ON_THE_SPOT = 0.1;
    /** Landing more than this below the planned landing (blocks) is a fall. */
    static final double FELL = 0.5;

    /**
     * {@code ticksLate}: your take-off against the planned one, in path steps (negative: early). {@code landedShort}:
     * how far the planned landing is ahead of yours along the jump's horizontal direction (negative: you went
     * further). {@code made}: you landed no more than half a block below the planned landing.
     */
    public record Grade(int ticksLate, double landedShort, boolean made) {
    }

    /**
     * Grades a jump: {@code plannedTakeoff} and {@code actualTakeoff} are indices into {@code planned} (yours is the
     * coach's step at your last tick on the ground), {@code actualLanding} your feet on the first tick down again.
     * The planned landing is where the planned jump's run of height-changing steps ends ({@link Jumps#landing}), so a
     * grade and the route's colours agree on where a jump ends.
     */
    public static Grade grade(List<double[]> planned, int plannedTakeoff, int actualTakeoff, double[] actualLanding) {
        double[] from = planned.get(plannedTakeoff), to = planned.get(Jumps.landing(planned, plannedTakeoff));
        double dx = to[0] - from[0], dz = to[2] - from[2], len = Math.sqrt(dx * dx + dz * dz);
        double ahead = len < 1e-9 ? 0 : ((to[0] - actualLanding[0]) * dx + (to[2] - actualLanding[2]) * dz) / len;
        return new Grade(actualTakeoff - plannedTakeoff, ahead, actualLanding[1] >= to[1] - FELL);
    }

    /**
     * As the coach says it: "jumped 2 ticks late · landed 0.3 short", "on time · landed on the spot", or for a jump
     * not made "missed: jumped 2 ticks late, fell".
     */
    public static String text(Grade g) {
        int n = Math.abs(g.ticksLate());
        String when = n == 0 ? "on time"
                : "jumped " + n + (n == 1 ? " tick " : " ticks ") + (g.ticksLate() > 0 ? "late" : "early");
        if (!g.made()) return "missed: " + when + ", fell";
        double s = g.landedShort();
        String where = Math.abs(s) <= ON_THE_SPOT + 1e-9 ? "landed on the spot"
                : String.format(Locale.ROOT, "landed %.1f %s", Math.abs(s), s > 0 ? "short" : "long");
        return when + " · " + where;
    }
}
