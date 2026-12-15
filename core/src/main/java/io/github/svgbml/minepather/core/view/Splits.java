package io.github.svgbml.minepather.core.view;

/**
 * Split times: the time a run took to each checkpoint and to the goal, against the time the plan for it took. Both
 * count from the start of the run. The first plan of a leg is its yardstick; a replan after a setback doesn't move it.
 */
public final class Splits {
    /**
     * Leg {@code leg} (1-based) reached after {@code actualTicks}, where the plans said {@code plannedTicks} (-1:
     * some leg up to it had no plan).
     */
    public record Split(int leg, int plannedTicks, int actualTicks) {
        /** Ticks behind the plan (negative: ahead); 0 without a plan. */
        public int delta() {
            return plannedTicks < 0 ? 0 : actualTicks - plannedTicks;
        }
    }

    /** Each leg's own planned ticks; -1 until planned. */
    private final int[] planned;

    public Splits(int legs) {
        planned = new int[Math.max(0, legs)];
        java.util.Arrays.fill(planned, -1);
    }

    /** Leg {@code leg}'s (1-based) own planned ticks; a second plan for the same leg is ignored. */
    public void plan(int leg, int ticks) {
        if (leg >= 1 && leg <= planned.length && planned[leg - 1] < 0) planned[leg - 1] = ticks;
    }

    /** Leg {@code leg} reached {@code actualTicks} after the run began: planned is the sum of legs 1..leg. */
    public Split reached(int leg, int actualTicks) {
        int sum = 0;
        for (int i = 0; i < leg; i++) {
            if (i >= planned.length || planned[i] < 0) {
                sum = -1;
                break;
            }
            sum += planned[i];
        }
        return new Split(leg, sum, actualTicks);
    }

    /** "checkpoint 2 · 12.4 s (−0.6)", "goal · 30.1 s (+1.2)", or without the bracket when there was no plan. */
    public static String text(Split s, int legs) {
        String name = s.leg() >= legs ? "goal" : "checkpoint " + s.leg();
        String out = name + " · " + seconds(s.actualTicks()) + " s";
        if (s.plannedTicks() < 0) return out;
        int d = s.delta();
        return out + " (" + (d < 0 ? "−" : "+") + seconds(Math.abs(d)) + ")";
    }

    /** Ticks as seconds with one decimal, half up: 163 is "8.2". */
    static String seconds(int ticks) {
        long tenths = Math.round(ticks / 2.0);
        return (tenths / 10) + "." + Math.abs(tenths % 10);
    }
}
