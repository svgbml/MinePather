package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Deep plan (#deepplan): minutes spent on one route. The weighted search returns the first route it finds and doesn't
 * improve it with more time, so the minutes go to four whole previews at difficulty 10, one per heuristic weight,
 * from greedy to near-optimal; the fastest route that reaches the goal wins. Weight 3 goes first, so something shows
 * soon; 1.2 expands far more nodes, so it gets the largest share.
 */
public final class DeepPlan {
    /** The weights, in the order they run. */
    public static final double[] WEIGHTS = {3, 2, 1.5, 1.2};
    /** Each weight's share of the minutes; time a weight leaves over goes to those after it. */
    public static final double[] SHARE = {0.20, 0.15, 0.25, 0.40};
    public static final int MAX_MINUTES = 30;

    private DeepPlan() {
    }

    /** One weight's route: its points, the keys of each tick, where each leg reached ends, and whether it gets there. */
    public record Result(double weight, List<double[]> path, List<Inputs> keys, List<Integer> legEnds, boolean made) {
        public int ticks() {
            return path.size() - 1;
        }
    }

    /** Finds the route with this weight, planning each part for at most budgetMs; stops when cancelled. Null: none. */
    public interface Run {
        Result run(double weight, long budgetMs, BooleanSupplier cancelled);
    }

    /** Whether a is a better route than b: one that gets there beats one that doesn't, then fewer ticks. */
    static boolean better(Result a, Result b) {
        if (b == null) return true;
        if (a.made() != b.made()) return a.made();
        return a.ticks() < b.ticks();
    }

    /**
     * Runs the weights in order within totalMs, each with its share of what is left, and gives each new best to
     * {@code better} as it comes. Stops when cancelled (null if nothing was found before) or when the time is up,
     * keeping the best so far.
     */
    public static Result best(Run run, long totalMs, BooleanSupplier cancelled, Consumer<Result> better) {
        long end = System.nanoTime() + totalMs * 1_000_000L;
        Result best = null;
        double shareLeft = 1;
        for (int i = 0; i < WEIGHTS.length; i++) {
            long left = (end - System.nanoTime()) / 1_000_000L;
            if (cancelled.getAsBoolean() || left <= 0) break;
            long budget = Math.max(1, Math.round(left * Math.min(1, SHARE[i] / shareLeft)));
            shareLeft -= SHARE[i];
            long until = System.nanoTime() + budget * 1_000_000L;
            Result r = run.run(WEIGHTS[i], budget, () -> cancelled.getAsBoolean() || System.nanoTime() >= until);
            if (cancelled.getAsBoolean()) return best; // stopped: what came before, not what it was cut off at
            if (r != null && r.path().size() > 1 && better(r, best)) {
                best = r;
                better.accept(r);
            }
        }
        return best;
    }

    /**
     * The real run: a whole preview (as #path makes one, through every leg) at difficulty 10 with the weight given,
     * each plan with the budget given.
     */
    public static Run previews(World w, int[] mb, PlayerSim start, List<Goal> legs, PlanSettings s) {
        return (weight, budgetMs, cancelled) -> {
            PlanSettings ps = s.copy();
            ps.difficulty = 10;
            ps.heuristicWeight = weight;
            ps.timeBudgetMs = budgetMs;
            List<Inputs> keys = new ArrayList<>();
            List<Integer> legEnds = new ArrayList<>();
            List<double[]> path = Lab.preview(w, mb, start, legs, ps, cancelled, keys, legEnds);
            double[] e = path.get(path.size() - 1);
            boolean made = legEnds.size() == legs.size()
                    || legs.get(legs.size() - 1).contains(w, (int) Math.floor(e[0]), (int) Math.floor(e[1]), (int) Math.floor(e[2]));
            return new Result(weight, path, keys, legEnds, made);
        };
    }
}
