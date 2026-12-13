package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PreviewTest {
    private static final World FLAT = new World().fill(-40, -1, -40, 40, -1, 40, "grass_block");

    private static int[] block(double[] p) {
        return new int[]{(int) Math.floor(p[0]), (int) Math.floor(p[1]), (int) Math.floor(p[2])};
    }

    @Test
    void endsOnTheLastGoalAfterItsCheckpoint() {
        Goal via = new Goal(10, 0, -12), goal = new Goal(25, 0, 20);
        List<double[]> path = Lab.preview(FLAT, FLAT.bounds(), new PlayerSim(FLAT, 0.5, 0, 0.5, 0),
                List.of(via, goal), new PlanSettings(), () -> false);
        assertTrue(path.stream().anyMatch(p -> java.util.Arrays.equals(block(p), new int[]{10, 0, -12})), "passes the checkpoint");
        assertEquals(List.of(25, 0, 20), java.util.Arrays.stream(block(path.get(path.size() - 1))).boxed().toList());
    }

    @Test
    void stepsReplayThePreviewToItsEnd() {
        PlayerSim start = new PlayerSim(FLAT, 0.5, 0, 0.5, 0);
        List<io.github.svgbml.minepather.core.physics.Inputs> keys = new java.util.ArrayList<>();
        List<double[]> path = Lab.preview(FLAT, FLAT.bounds(), start, List.of(new Goal(25, 0, 20)), new PlanSettings(), () -> false, keys);
        var steps = Lab.previewSteps(start, keys);
        var last = steps.get(steps.size() - 1);
        assertEquals(java.util.Arrays.stream(block(path.get(path.size() - 1))).boxed().toList(), List.of(last.x(), last.y(), last.z()));
        assertTrue(steps.stream().allMatch(s -> s.y() == 0), "every step on the flat ground");
    }

    @Test
    void cancelledStopsAtTheStart() {
        List<double[]> path = Lab.preview(FLAT, FLAT.bounds(), new PlayerSim(FLAT, 0.5, 0, 0.5, 0),
                List.of(new Goal(25, 0, 20)), new PlanSettings(), () -> true);
        assertEquals(1, path.size());
    }
}
