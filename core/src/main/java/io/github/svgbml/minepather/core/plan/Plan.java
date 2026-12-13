package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Inputs;

import java.util.List;

/**
 * Result of a search: the inputs for every tick and where the physics says the player will be after each one.
 *
 * @param inputs    one entry per tick
 * @param predicted {x, y, z} after each tick
 * @param complete  true if it ends at the goal; false for a partial plan (timeout) that gets you closer
 * @param status    short human-readable outcome
 * @param stuckOn   for "no progress": the guide's next step from the start, which the search couldn't make; for a
 *                  plan held back from a pit: the pit's way out; else null
 */
public record Plan(List<Inputs> inputs, List<double[]> predicted, boolean complete, String status,
                   int nodesExpanded, long millis, DeadEnds.Step stuckOn) {

    public static Plan failed(String status, int nodes, long millis) {
        return failed(status, nodes, millis, null);
    }

    public static Plan failed(String status, int nodes, long millis, DeadEnds.Step stuckOn) {
        return new Plan(List.of(), List.of(), false, status, nodes, millis, stuckOn);
    }

    public boolean isEmpty() {
        return inputs.isEmpty();
    }

    public int ticks() {
        return inputs.size();
    }
}
