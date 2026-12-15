package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import static io.github.svgbml.minepather.core.plan.TogglesTest.plan;
import static io.github.svgbml.minepather.core.plan.TogglesTest.settings;
import static org.junit.jupiter.api.Assertions.*;

/** The jump toggles (#toggle longjumps, diagonals, upjumps, thinlandings...; see JumpFilter). */
class JumpTogglesTest {
    /** A run-up at y 0 from x -12 to 2 at z 0, nothing else: feet at y 1. */
    private static World runUp() {
        return new World().fill(-12, 0, 0, 2, 0, 0, "stone");
    }

    private static void onlyWith(World w, Goal.Block g, java.util.function.Consumer<PlanSettings> off, String what) {
        Plan on = plan(w, w.bounds(), -10.5, 1, 0.5, g, settings());
        assertTrue(on.complete(), what + " with every jump on: " + on.text());
        PlanSettings s = settings();
        off.accept(s);
        assertFalse(JumpFilter.any(settings()), "all on by default");
        assertTrue(JumpFilter.any(s));
        assertFalse(plan(w, w.bounds(), -10.5, 1, 0.5, g, s).complete(), "no " + what + " with it off");
    }

    @Test
    void longJumps() {
        // a 4-block gap: x 3 to 6 is air
        World w = runUp().fill(7, 0, 0, 12, 0, 0, "stone");
        onlyWith(w, new Goal.Block(10, 1, 0), s -> s.allowLongJumps = false, "4b");
    }

    @Test
    void diagonalJumps() {
        // the landing 3 along and 2 to the side
        World w = runUp().fill(6, 0, 2, 12, 0, 2, "stone");
        onlyWith(w, new Goal.Block(10, 1, 2), s -> s.allowDiagonals = false, "3x2");
    }

    @Test
    void upJumps() {
        // 2 blocks across and one up
        World w = runUp().fill(5, 0, 0, 12, 1, 0, "stone");
        onlyWith(w, new Goal.Block(10, 2, 0), s -> s.allowUpJumps = false, "2+1");
    }

    @Test
    void thinLandings() {
        // a row of fence posts 2 blocks past the run-up, the goal on its far end
        World w = runUp().fill(5, 0, 0, 12, 0, 0, "oak_fence");
        onlyWith(w, new Goal.Block(12, 1, 0), s -> s.allowThinLandings = false, "a landing on a fence");
    }
}
