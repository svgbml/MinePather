package io.github.svgbml.minepather.core.view;

import io.github.svgbml.minepather.core.plan.Goal;

import java.util.Arrays;
import java.util.List;

/**
 * A time trial's rules, fed the feet block once a game tick (while the game isn't paused):
 * <ul>
 *     <li>it arms while the feet are in the start block, and starts on the first tick they are out of it;</li>
 *     <li>checkpoints count only in order;</li>
 *     <li>the finish counts only once every checkpoint is reached ({@link #early()} says when the feet are on it too
 *     soon);</li>
 *     <li>feet back in the start block restart it, so a server that sets you back there after a fall restarts it too; a
 *     teleport anywhere else keeps the clock running;</li>
 *     <li>when the start is also the finish (a loop), the finish is checked first.</li>
 * </ul>
 * The time counts ticks from the first tick out of the start: the {@code STARTED} tick is 0.
 */
public final class Trial {
    public enum Kind { ARMED, STARTED, SPLIT, FINISHED, RESET }

    /** What a tick did; {@code leg} is 1-based for a split, the checkpoint count + 1 for the finish, 0 otherwise. */
    public record Event(Kind kind, int leg, int ticks) {
    }

    private enum State { IDLE, ARMED, RUNNING, FINISHED }

    private final Goal.Block start, finish;
    private final List<Goal.Block> checkpoints;
    private State state = State.IDLE;
    private int ticks, next;
    private final int[] splits;
    private boolean early;

    public Trial(Goal.Block start, List<Goal.Block> checkpoints, Goal.Block finish) {
        this.start = start;
        this.finish = finish;
        this.checkpoints = List.copyOf(checkpoints);
        this.splits = new int[this.checkpoints.size()];
    }

    public Goal.Block start() {
        return start;
    }

    public Goal.Block finish() {
        return finish;
    }

    public List<Goal.Block> checkpoints() {
        return checkpoints;
    }

    private static boolean in(Goal.Block b, int x, int y, int z) {
        return b.x() == x && b.y() == y && b.z() == z;
    }

    /** One game tick with the feet in block (x, y, z); null when nothing happened. */
    public Event tick(int x, int y, int z) {
        early = false;
        boolean onStart = in(start, x, y, z);
        switch (state) {
            case IDLE, FINISHED -> {
                if (!onStart) return null;
                arm();
                return new Event(Kind.ARMED, 0, 0);
            }
            case ARMED -> {
                if (onStart) return null;
                state = State.RUNNING;
                ticks = 0;
                next = 0;
                finishedLap = false;
                Arrays.fill(splits, 0);
                return new Event(Kind.STARTED, 0, 0);
            }
            default -> {
                ticks++;
                if (in(finish, x, y, z)) {
                    if (next == checkpoints.size()) {
                        // a loop: standing where it finished is the start of the next lap, already armed
                        state = onStart ? State.ARMED : State.FINISHED;
                        finishedLap = onStart;
                        return new Event(Kind.FINISHED, checkpoints.size() + 1, ticks);
                    }
                    early = true;
                }
                if (onStart) {
                    arm();
                    return new Event(Kind.RESET, 0, 0);
                }
                if (next < checkpoints.size() && in(checkpoints.get(next), x, y, z)) {
                    splits[next++] = ticks;
                    return new Event(Kind.SPLIT, next, ticks);
                }
                return null;
            }
        }
    }

    /** After a loop's finish the state is armed for the next lap, but the time shown stays the finished one. */
    private boolean finishedLap;

    private void arm() {
        state = State.ARMED;
        ticks = 0;
        next = 0;
        finishedLap = false;
        Arrays.fill(splits, 0);
    }

    /** Started and not yet finished or reset. */
    public boolean running() {
        return state == State.RUNNING;
    }

    /** Armed: the feet are in the start (or a loop just finished there) and leaving starts the clock. */
    public boolean armed() {
        return state == State.ARMED;
    }

    /** Finished (a loop's finish stays readable until the next lap starts). */
    public boolean finished() {
        return state == State.FINISHED || state == State.ARMED && finishedLap;
    }

    /** The ticks since the start, or the time it finished in; 0 while armed. */
    public int ticks() {
        return state == State.ARMED && !finishedLap ? 0 : ticks;
    }

    /** The 0-based index of the next checkpoint; the checkpoint count once all are reached. */
    public int next() {
        return next;
    }

    /** The split of each checkpoint reached, in order. */
    public int[] splits() {
        return Arrays.copyOf(splits, next);
    }

    /** On this tick the feet were on the finish with checkpoint {@link #next()} still to reach. */
    public boolean early() {
        return early;
    }

    /** Ticks as seconds with one decimal, as the splits write them: 163 is "8.2". */
    public static String seconds(int ticks) {
        return Splits.seconds(ticks);
    }

    /** Ticks as a clock, minutes and seconds to a tenth: 1668 is "1:23.4", 163 "0:08.2". */
    public static String clock(int ticks) {
        long tenths = Math.round(ticks / 2.0);
        long s = tenths / 10;
        return (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60) + "." + (tenths % 10);
    }

    /** A gap to a best in seconds, signed: "−0.6" ahead, "+0.8" behind. */
    public static String gap(int ticks) {
        return (ticks < 0 ? "−" : "+") + Splits.seconds(Math.abs(ticks));
    }
}
