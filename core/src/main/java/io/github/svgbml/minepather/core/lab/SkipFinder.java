package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * The skip finder (#skips): for each pair of points of a checked course, with the checkpoints between walled off
 * ({@link MapCheck#platform}), is there a way from the one to the other, and how much faster is it than the legs
 * between as the map check ran them? Pairs are tried shortest span first, within a budget.
 */
public final class SkipFinder {
    private SkipFinder() {
    }

    /** The most points (checkpoints and the finish) it takes; the fewest ticks a skip must save. */
    public static final int MAX_POINTS = 13, MIN_SAVED = 10;

    /**
     * A skip from point {@code from} to point {@code to} (0 is the start; points are the checkpoints from 1, the last
     * the finish), its ticks, the ticks it saves on the legs it skips, and the feet at every tick.
     */
    public record Skip(int from, int to, int ticks, int saved, List<double[]> path) {
    }

    public static List<Skip> find(World w, int[] box, List<double[]> starts, List<Goal> points, List<MapCheck.LegReport> legs,
                                  PlanSettings s, long budgetMs, BooleanSupplier cancelled) {
        return find(w, box, null, starts, points, legs, s, budgetMs, cancelled);
    }

    /**
     * The skips, most saved first. {@code starts.get(i)} is where the leg from point i starts ({@code x, y, z[, yaw]}),
     * {@code legs.get(i)} the map check's report of it; {@code like} (null: a plain player) gives the player's effects.
     * A pair over a leg that wasn't made is left out: there is nothing to measure it against. Stops with what it
     * found when {@code budgetMs} is spent or {@code cancelled} turns true.
     *
     * @throws IllegalArgumentException with more than {@link #MAX_POINTS} points, or starts and legs that don't match
     */
    public static List<Skip> find(World w, int[] box, PlayerSim like, List<double[]> starts, List<Goal> points,
                                  List<MapCheck.LegReport> legs, PlanSettings s, long budgetMs, BooleanSupplier cancelled) {
        int n = points.size();
        if (n > MAX_POINTS) throw new IllegalArgumentException("more than " + MAX_POINTS + " points");
        if (starts.size() != n || legs.size() != n) throw new IllegalArgumentException("a start and a leg for every point");
        long deadline = System.nanoTime() + budgetMs * 1_000_000;
        BooleanSupplier stop = () -> cancelled.getAsBoolean() || System.nanoTime() > deadline;
        List<Skip> out = new ArrayList<>();
        for (int span = 2; span <= n && !stop.getAsBoolean(); span++)
            for (int i = 0; i + span <= n && !stop.getAsBoolean(); i++) {
                int j = i + span, through = 0;
                boolean measured = true;
                for (int k = i; k < j; k++) {
                    measured &= legs.get(k).made();
                    through += legs.get(k).ticks();
                }
                if (!measured) continue;
                double[] at = starts.get(i);
                PlayerSim from = like == null ? new PlayerSim(w, at[0], at[1], at[2], at.length > 3 ? (float) at[3] : 0f)
                        : MapCheck.placed(like.copy(), at);
                if (like != null) from.world = w;
                Goal to = points.get(j - 1);
                List<int[]> walls = new ArrayList<>();
                for (int k = i; k < j - 1; k++) if (points.get(k) instanceof Goal.Block b) walls.addAll(MapCheck.platform(w, b));
                Goal.Block aim = to.nearest(w, from.bx(), from.by(), from.bz());
                PlanSettings ps = s.copy();
                ps.timeBudgetMs = Math.max(1, Math.min(s.timeBudgetMs, (deadline - System.nanoTime()) / 1_000_000));
                List<Inputs> inputs = new ArrayList<>();
                List<double[]>[] path = new List[1];
                boolean made = MapCheck.walled(w, walls, List.of(new int[]{from.bx(), from.by(), from.bz()},
                        new int[]{aim.x(), aim.y(), aim.z()}), () -> {
                    path[0] = MapCheck.run(w, box, from, to, ps, stop, inputs);
                    return to.reached(MapCheck.end(from, path[0], inputs));
                });
                if (!made) continue;
                int ticks = path[0].size() - 1, saved = through - ticks;
                if (saved >= MIN_SAVED) out.add(new Skip(i, j, ticks, saved, path[0]));
            }
        out.sort(Comparator.comparingInt(Skip::saved).reversed());
        return out;
    }
}
