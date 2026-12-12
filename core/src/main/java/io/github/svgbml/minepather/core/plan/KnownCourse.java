package io.github.svgbml.minepather.core.plan;

import java.util.List;

/**
 * A test scenario: a parkour the mod knows by heart, run with the chat command #id (deliberately not a word a
 * player would type by accident). It has a few marker blocks that say "this is that map", the route through it (start,
 * checkpoints, finish) and the box the planner must stay inside.
 *
 * @param markers block name (without "minecraft:") at x y z; all must match
 * @param legs    start first, then the checkpoints, the finish last
 * @param area    x1 y1 z1 x2 y2 z2: the planner never looks outside it, so it can't take a shortcut around the map
 */
public record KnownCourse(String id, String name, List<Marker> markers, List<Goal> legs, int[] area, boolean ignoreFall) {

    public record Marker(int x, int y, int z, String block) {
    }

    /** Block name at a position, "minecraft:" prefix allowed; null when that chunk isn't loaded. */
    public interface Blocks {
        String at(int x, int y, int z);
    }

    public static final List<KnownCourse> ALL = List.of(
            // the Christmas map (map-20261211-162005): three rooms, finish on the corner stairs in room 3
            new KnownCourse("testscen1", "Christmas parkour",
                    List.of(new Marker(867, 65, 405, "iron_block"), new Marker(867, 68, 386, "spruce_slab"),
                            new Marker(860, 76, 380, "carved_pumpkin"), new Marker(856, 68, 421, "soul_lantern"),
                            new Marker(870, 65, 385, "oak_fence_gate"), new Marker(865, 69, 398, "iron_trapdoor")),
                    List.of(new Goal(860, 65, 380), new Goal(865, 69, 398), new Goal(862, 75, 380)),
                    new int[]{845, 60, 373, 880, 90, 430}, true));

    /** How many markers match; a marker in an unloaded chunk doesn't. */
    public int matches(Blocks w) {
        int n = 0;
        for (Marker m : markers) {
            String b = w.at(m.x(), m.y(), m.z());
            if (b != null && b.replace("minecraft:", "").equals(m.block())) n++;
        }
        return n;
    }

    public boolean matchesAll(Blocks w) {
        return matches(w) == markers.size();
    }
}
