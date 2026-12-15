package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Barriers;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.view.Jumps;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * The map checker (#mapcheck): plans every leg of a course (start to checkpoint 1, 1 to 2, ... to the finish) the way
 * #path does, and tells for each whether it is made, how long it takes, its hardest jump, and whether its checkpoint
 * can be skipped: with the checkpoint's platform walled off, the next one is still reached from the leg's start.
 */
public final class MapCheck {
    private MapCheck() {
    }

    /** The most legs a check takes; the platform's reach round a checkpoint; the walls' height over the feet. */
    public static final int MAX_LEGS = 32, PLATFORM = 3, HIGH = 4;

    /**
     * One leg: whether its goal was reached, its ticks, its hardest jump (0 to 1, 0 with none, -1 with only climbs) and
     * that jump's name ({@code walk} with none), whether its checkpoint can be skipped (never for the last leg), and
     * the feet at every tick from its start.
     */
    public record LegReport(boolean made, int ticks, double hardest, String hardestKind, boolean bypassable,
                            List<double[]> path) {
    }

    public static List<LegReport> check(World w, int[] box, PlayerSim start, List<Goal> legs, PlanSettings s) {
        return check(w, box, start, legs, null, s, () -> false, i -> {
        });
    }

    /**
     * The same, with a start for each leg ({@code x, y, z, yaw}; null, or a null entry: where the leg before ended, or
     * standing on its goal when it wasn't made), stopping when {@code cancelled} turns true with the legs so far, and
     * telling {@code progress} the leg (1-based) it starts on.
     *
     * @throws IllegalArgumentException with more than {@link #MAX_LEGS} legs
     */
    public static List<LegReport> check(World w, int[] box, PlayerSim start, List<Goal> legs, List<double[]> starts,
                                        PlanSettings s, BooleanSupplier cancelled, Consumer<Integer> progress) {
        if (legs.size() > MAX_LEGS) throw new IllegalArgumentException("more than " + MAX_LEGS + " legs");
        List<LegReport> out = new ArrayList<>();
        List<PlayerSim> from = new ArrayList<>();
        List<Boolean> made = new ArrayList<>();
        PlayerSim at = start;
        for (int k = 0; k < legs.size(); k++) {
            if (cancelled.getAsBoolean()) return out;
            progress.accept(k + 1);
            double[] given = starts == null ? null : starts.get(k);
            if (given != null) at = placed(start, given);
            else if (k > 0 && !made.get(k - 1)) at = standingOn(start, legs.get(k - 1));
            List<Inputs> inputs = new ArrayList<>();
            List<double[]> path = run(w, box, at, legs.get(k), s, cancelled, inputs);
            if (cancelled.getAsBoolean()) return out;
            PlayerSim ended = end(at, path, inputs);
            boolean reached = legs.get(k).reached(ended);
            from.add(at);
            made.add(reached);
            at = ended;
            // whether checkpoint k can be skipped: from this leg's start to the next goal with it walled off
            boolean bypass = false;
            if (k + 1 < legs.size() && legs.get(k) instanceof Goal.Block g) {
                PlayerSim legStart = from.get(k);
                Goal next = legs.get(k + 1);
                bypass = walled(w, platform(w, g), List.of(feet(legStart), aim(next, legStart)), () -> {
                    List<Inputs> in = new ArrayList<>();
                    List<double[]> p = run(w, box, legStart, next, s, cancelled, in);
                    return next.reached(end(legStart, p, in));
                });
            }
            Jumps.Jump hardest = JumpCheck.hardest(w, path);
            out.add(new LegReport(reached, path.size() - 1, JumpCheck.hardness(hardest), JumpCheck.kind(w, path, hardest),
                    bypass && !cancelled.getAsBoolean(), path));
        }
        return out;
    }

    /** One leg as #path plays it, stopping on its goal; the path from the settled start. */
    static List<double[]> run(World w, int[] box, PlayerSim from, Goal g, PlanSettings s, BooleanSupplier cancelled,
                              List<Inputs> inputs) {
        PlanSettings ls = s.copy();
        ls.stopAtGoal = true;
        return Lab.preview(w, box, from, List.of(g), ls, cancelled, inputs, null);
    }

    /** The player where the path ends: the start replayed with its keys, standing still from there. */
    static PlayerSim end(PlayerSim from, List<double[]> path, List<Inputs> inputs) {
        PlayerSim p = from.copy();
        Lab.settle(p, 0);
        for (Inputs in : inputs) p.tick(in);
        return p;
    }

    /** {@code like} (its effects) at {x, y, z, yaw}, standing still. */
    static PlayerSim placed(PlayerSim like, double[] at) {
        PlayerSim p = like.copy();
        p.x = at[0];
        p.y = at[1];
        p.z = at[2];
        if (at.length > 3) p.yaw = (float) at[3];
        p.vx = p.vy = p.vz = 0;
        p.onGround = false;
        p.fallDistance = 0;
        return p;
    }

    /** {@code like} standing in the middle of goal g's block, at the top of the floor under it. */
    static PlayerSim standingOn(PlayerSim like, Goal g) {
        Goal.Block b = g.nearest(like.world, like.bx(), like.by(), like.bz());
        double feet = floor(like.world, b.x(), b.y(), b.z());
        return placed(like, new double[]{b.x() + 0.5, Double.isNaN(feet) ? b.y() : feet, b.z() + 0.5, like.yaw});
    }

    private static int[] feet(PlayerSim p) {
        return new int[]{p.bx(), p.by(), p.bz()};
    }

    private static int[] aim(Goal g, PlayerSim from) {
        Goal.Block b = g.nearest(from.world, from.bx(), from.by(), from.bz());
        return new int[]{b.x(), b.y(), b.z()};
    }

    /**
     * Sets {@link Barriers#WALL} on the platforms' columns, from the feet up {@link #HIGH} blocks where nothing
     * collides, except in the columns of {@code keep} (where a leg starts and ends); runs {@code what}; sets the blocks
     * back however it ends.
     */
    static boolean walled(World w, List<int[]> platform, List<int[]> keep, java.util.function.BooleanSupplier what) {
        List<int[]> set = new ArrayList<>();
        List<BlockState> was = new ArrayList<>();
        try {
            for (int[] c : platform) {
                boolean kept = false;
                for (int[] k : keep) kept |= k[0] == c[0] && k[2] == c[2];
                if (kept) continue;
                for (int y = c[1]; y < c[1] + HIGH; y++) {
                    BlockState st = w.get(c[0], y, c[2]);
                    if (st != null && !w.shape(c[0], y, c[2], st, null).isEmpty()) continue;
                    set.add(new int[]{c[0], y, c[2]});
                    was.add(st);
                    w.set(c[0], y, c[2], Barriers.WALL);
                }
            }
            return what.getAsBoolean();
        } finally {
            for (int i = set.size() - 1; i >= 0; i--) w.set(set.get(i)[0], set.get(i)[1], set.get(i)[2], was.get(i));
        }
    }

    /**
     * The checkpoint's platform: the feet blocks {x, y, z} of the tops at its height joined to it, within
     * {@link #PLATFORM} blocks each way. Just its own block when nothing stands under it.
     */
    public static List<int[]> platform(World w, Goal.Block g) {
        double h = floor(w, g.x(), g.y(), g.z());
        List<int[]> out = new ArrayList<>();
        out.add(new int[]{g.x(), g.y(), g.z()});
        if (Double.isNaN(h)) return out;
        Set<Long> seen = new HashSet<>();
        seen.add(World.key(g.x(), g.y(), g.z()));
        ArrayDeque<int[]> todo = new ArrayDeque<>();
        todo.add(new int[]{g.x(), g.z()});
        while (!todo.isEmpty()) {
            int[] c = todo.poll();
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int x = c[0] + d[0], z = c[1] + d[1];
                if (Math.abs(x - g.x()) > PLATFORM || Math.abs(z - g.z()) > PLATFORM || !seen.add(World.key(x, g.y(), z))) continue;
                if (!(Math.abs(floor(w, x, g.y(), z) - h) < 1e-6)) continue;
                out.add(new int[]{x, g.y(), z});
                todo.add(new int[]{x, z});
            }
        }
        return out;
    }

    /**
     * The height the feet stand at in feet block (x, y, z): the top of what holds up a player in its middle, in that
     * block or the one under it; NaN for nothing.
     */
    static double floor(World w, int x, int y, int z) {
        for (int by = y; by >= y - 1; by--) {
            BlockState st = w.get(x, by, z);
            if (st == null) continue;
            double top = -1;
            for (Box b : w.shape(x, by, z, st, null))
                if (b.x0() < 0.8 && b.x1() > 0.2 && b.z0() < 0.8 && b.z1() > 0.2) top = Math.max(top, b.y1());
            if (top >= 0 && by + top >= y - 1e-6 && by + top < y + 1 - 1e-6) return by + top;
            if (by == y && top >= 0) return Double.NaN;
        }
        return Double.NaN;
    }
}
