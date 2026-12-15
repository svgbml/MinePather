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
        Goal.Block via = new Goal.Block(10, 0, -12), goal = new Goal.Block(25, 0, 20);
        List<double[]> path = Lab.preview(FLAT, FLAT.bounds(), new PlayerSim(FLAT, 0.5, 0, 0.5, 0),
                List.of(via, goal), new PlanSettings(), () -> false);
        assertTrue(path.stream().anyMatch(p -> java.util.Arrays.equals(block(p), new int[]{10, 0, -12})), "passes the checkpoint");
        assertEquals(List.of(25, 0, 20), java.util.Arrays.stream(block(path.get(path.size() - 1))).boxed().toList());
    }

    @Test
    void legEndsMarkEachCheckpoint() {
        Goal.Block via = new Goal.Block(10, 0, -12), goal = new Goal.Block(25, 0, 20);
        List<Integer> legEnds = new java.util.ArrayList<>();
        List<double[]> path = Lab.preview(FLAT, FLAT.bounds(), new PlayerSim(FLAT, 0.5, 0, 0.5, 0),
                List.of(via, goal), new PlanSettings(), () -> false, null, legEnds);
        assertEquals(2, legEnds.size(), legEnds.toString());
        assertEquals(List.of(10, 0, -12), java.util.Arrays.stream(block(path.get(legEnds.get(0)))).boxed().toList());
        assertEquals(path.size() - 1, legEnds.get(1));
    }

    @Test
    void stepsReplayThePreviewToItsEnd() {
        PlayerSim start = new PlayerSim(FLAT, 0.5, 0, 0.5, 0);
        List<io.github.svgbml.minepather.core.physics.Inputs> keys = new java.util.ArrayList<>();
        List<double[]> path = Lab.preview(FLAT, FLAT.bounds(), start, List.of(new Goal.Block(25, 0, 20)), new PlanSettings(), () -> false, keys);
        var steps = Lab.previewSteps(start, keys);
        var last = steps.get(steps.size() - 1);
        assertEquals(java.util.Arrays.stream(block(path.get(path.size() - 1))).boxed().toList(), List.of(last.x(), last.y(), last.z()));
        assertTrue(steps.stream().allMatch(s -> s.y() == 0), "every step on the flat ground");
    }

    @Test
    void cancelledStopsAtTheStart() {
        List<double[]> path = Lab.preview(FLAT, FLAT.bounds(), new PlayerSim(FLAT, 0.5, 0, 0.5, 0),
                List.of(new Goal.Block(25, 0, 20)), new PlanSettings(), () -> true);
        assertEquals(1, path.size());
    }
}
