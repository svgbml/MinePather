package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DeepPlanTest {
    /** A result of so many ticks, made or not, for the fakes. */
    private static DeepPlan.Result fake(double weight, int ticks, boolean made) {
        List<double[]> path = new ArrayList<>();
        for (int i = 0; i <= ticks; i++) path.add(new double[]{i, 0, 0});
        return new DeepPlan.Result(weight, path, List.of(), List.of(), made);
    }

    /** Each weight's result from the map, ticks and made. */
    private static DeepPlan.Run fakes(Map<Double, DeepPlan.Result> by) {
        return (weight, budgetMs, cancelled) -> by.get(weight);
    }

    @Test
    void keepsTheFastest() {
        var run = fakes(Map.of(3.0, fake(3, 300, true), 2.0, fake(2, 250, true), 1.5, fake(1.5, 200, false), 1.2, fake(1.2, 280, true)));
        List<Integer> seen = new ArrayList<>();
        DeepPlan.Result best = DeepPlan.best(run, 60_000, () -> false, r -> seen.add(r.ticks()));
        assertEquals(250, best.ticks());
        assertEquals(2.0, best.weight());
        assertEquals(List.of(300, 250), seen);
    }

    @Test
    void aMadeRouteBeatsAShorterUnmadeOne() {
        var run = fakes(Map.of(3.0, fake(3, 100, false), 2.0, fake(2, 400, true), 1.5, fake(1.5, 90, false), 1.2, fake(1.2, 401, true)));
        List<Integer> seen = new ArrayList<>();
        DeepPlan.Result best = DeepPlan.best(run, 60_000, () -> false, r -> seen.add(r.ticks()));
        assertEquals(400, best.ticks());
        assertTrue(best.made());
        assertEquals(List.of(100, 400), seen, "an unmade route shows until a made one comes");
    }

    @Test
    void weightsRunInOrderWithTheirShares() {
        List<Double> weights = new ArrayList<>();
        List<Long> budgets = new ArrayList<>();
        DeepPlan.best((weight, budgetMs, cancelled) -> {
            weights.add(weight);
            budgets.add(budgetMs);
            return fake(weight, 10, true);
        }, 100_000, () -> false, r -> { });
        assertEquals(List.of(3.0, 2.0, 1.5, 1.2), weights);
        // the first gets its 20 %; one that finishes early leaves its time to those after it
        assertEquals(20_000, budgets.get(0), 200);
        for (int i = 1; i < 4; i++) assertTrue(budgets.get(i) >= DeepPlan.SHARE[i] * 100_000, budgets.toString());
    }

    /** Review focus 5: a run that only ends when told to; best with 2 s gives what it had within 2.5 s. */
    @Test
    void stopsAtItsBudget() {
        long t0 = System.nanoTime();
        DeepPlan.Result best = DeepPlan.best((weight, budgetMs, cancelled) -> {
            if (weight != 3) {
                while (!cancelled.getAsBoolean()) Thread.onSpinWait();
                return null; // cut off before it found anything
            }
            return fake(weight, 120, true);
        }, 2000, () -> false, r -> { });
        long ms = (System.nanoTime() - t0) / 1_000_000;
        assertTrue(ms < 2500, "took " + ms + " ms");
        assertNotNull(best);
        assertEquals(120, best.ticks());
    }

    @Test
    void cancelledStopsAtOnce() {
        boolean[] stop = {false};
        List<Double> weights = new ArrayList<>();
        DeepPlan.Result best = DeepPlan.best((weight, budgetMs, cancelled) -> {
            weights.add(weight);
            stop[0] = true; // the player stopped it during the first weight
            return fake(weight, 50, true);
        }, 60_000, () -> stop[0], r -> fail("nothing is shown once stopped"));
        assertNull(best);
        assertEquals(List.of(3.0), weights);
    }

    // ---------------------------------------------------------------- a real map

    static final int G = 63, F = G + 1;

    /**
     * HardRoutes' house-to-roof: a two-floor house, stairs inside, a window onto a balcony, and the goal on a shed
     * roof 3 blocks south of it. At difficulty 10, weights 3 and 2 take 117 ticks and 1.5 takes 102; 1.2 finds 97.
     */
    static World houseToRoof() {
        World w = new World().fill(-15, G - 1, -15, 25, G, 25, "grass_block");
        w.fill(0, F, 0, 8, F + 9, 8, "oak_planks").fill(1, F, 1, 7, F + 3, 7, "air").fill(1, F + 5, 1, 7, F + 8, 7, "air");
        w.fill(4, F, 0, 4, F + 1, 0, "air"); // doorway on the north side
        for (int i = 0; i < 5; i++) w.fill(6, F, 2 + i, 7, F + i, 2 + i, "oak_planks"); // stairs up along the east wall
        w.fill(6, F + 4, 2, 7, F + 4, 6, "air").fill(6, F + 4, 7, 7, F + 4, 7, "oak_planks");
        w.fill(6, F + 4, 3, 7, F + 4, 7, "air"); // the hole in the first floor over the stairs
        for (int i = 0; i < 5; i++) w.fill(6, F, 2 + i, 7, F + i, 2 + i, "oak_planks");
        w.fill(3, F + 5, 8, 4, F + 6, 8, "air"); // window in the south wall of the first floor
        w.fill(2, F + 4, 9, 5, F + 4, 10, "oak_planks"); // the balcony
        w.fill(1, F, 14, 6, F + 4, 19, "stone_bricks"); // the shed, walls all round, no door
        return w;
    }

    @Test
    void weightOnePointTwoFindsTheShorterWay() {
        World w = houseToRoof();
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true; // the same search however busy the machine is
        List<Goal> legs = List.of(new Goal.Block(3, F + 5, 16));
        List<DeepPlan.Result> all = new ArrayList<>();
        DeepPlan.Run each = DeepPlan.previews(w, w.bounds(), new PlayerSim(w, 4.5, F, -5.5, 0), legs, s);
        DeepPlan.Result best = DeepPlan.best((weight, budgetMs, cancelled) -> {
            DeepPlan.Result r = each.run(weight, budgetMs, cancelled);
            all.add(r);
            return r;
        }, 120_000, () -> false, r -> { });
        assertEquals(4, all.size());
        for (DeepPlan.Result r : all) assertTrue(r.made(), "weight " + r.weight() + " made it");
        assertEquals(1.2, best.weight(), "ticks by weight: " + all.stream().map(r -> r.weight() + "=" + r.ticks()).toList());
        for (DeepPlan.Result r : all) assertTrue(best.ticks() <= r.ticks());
        assertTrue(best.ticks() <= all.get(1).ticks() - 5, "1.2 is at least 5 ticks shorter than 2");
        assertEquals(best.path().size() - 1, best.keys().size(), "a key a tick, for #walk and the coach");
        assertEquals(List.of(best.ticks()), best.legEnds());
    }
}
