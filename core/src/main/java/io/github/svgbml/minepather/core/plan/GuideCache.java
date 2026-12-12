package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;

import java.util.Arrays;
import java.util.Set;

/**
 * Keeps the last guide map, so a replan for the same goal in the same area (same blocks) skips building it again.
 * It also keeps the search box from shrinking as the player gets closer: a box that still fits in the last one
 * gets the last one, and with it the guide already built. One per goto; not for planners running side by side.
 */
public final class GuideCache {
    private GuideMap map;
    private World world;
    private long key;
    private int[] bounds;
    private Goal goal;
    private double maxDrop;
    private Set<DeadEnds.Step> dead;
    private int[] area;
    private Goal areaGoal;
    private CoarseMap coarseMap;
    private CoarseMap rough;
    private World roughWorld;
    private long roughKey;
    private int[] roughRegion;

    /**
     * The rough map toward goal g for a player at p, on world w with map bounds mb (see PlanArea.coarseRegion): the
     * last one while goal and blocks stay the same and the player is still well inside its area, else a new one.
     */
    public synchronized CoarseMap coarse(World w, int[] mb, PlayerSim p, Goal g, double drop) {
        return coarse(w, mb, p, g, drop, true);
    }

    /** As above; with build false, null instead of building a new one (building takes up to a second). */
    public synchronized CoarseMap coarse(World w, int[] mb, PlayerSim p, Goal g, double drop, boolean build) {
        int[] r = roughRegion;
        int keep = PlanArea.COARSE_RADIUS / 2;
        boolean same = rough != null && rough.goal.equals(g) && rough.maxDrop() == drop
                && (w == roughWorld || (w.contentKey != 0 && w.contentKey == roughKey))
                && (p.x >= r[0] + keep || r[0] <= mb[0]) && (p.x <= r[3] - keep || r[3] >= mb[3])
                && (p.z >= r[2] + keep || r[2] <= mb[2]) && (p.z <= r[5] - keep || r[5] >= mb[5])
                && p.y >= r[1] + 8 && p.y <= r[4] - 8;
        if (!same) {
            if (!build) return null;
            roughRegion = PlanArea.coarseRegion(mb, p, g);
            rough = new CoarseMap(w, roughRegion, mb, g, drop, p);
            roughWorld = w;
            roughKey = w.contentKey;
        }
        return rough;
    }

    /** The box to plan in toward goal g: the last one for g if {@code box} fits inside it, else {@code box}. */
    public synchronized int[] area(int[] box, Goal g) {
        if (area == null || !g.equals(areaGoal) || box[0] < area[0] || box[1] < area[1] || box[2] < area[2] || box[3] > area[3]
                || box[4] > area[4] || box[5] > area[5]) {
            area = box.clone();
            areaGoal = g;
        }
        return area.clone();
    }

    synchronized GuideMap get(World w, int[] b, Goal g, double drop, Set<DeadEnds.Step> d) {
        return get(w, b, g, drop, d, 0, 0);
    }

    /** For a player with these jump boost and speed levels. */
    synchronized GuideMap get(World w, int[] b, Goal g, double drop, Set<DeadEnds.Step> d, int jumpBoost, int speed) {
        return get(w, b, g, drop, d, jumpBoost, speed, null);
    }

    /** With the rough map that rates the ways out when the goal lies outside the box (see GuideMap). */
    synchronized GuideMap get(World w, int[] b, Goal g, double drop, Set<DeadEnds.Step> d, int jumpBoost, int speed, CoarseMap c) {
        return get(w, b, g, drop, d, jumpBoost, speed, c, 0);
    }

    /** With the ticks a unit of {@link Hardness} costs (see GuideMap). */
    synchronized GuideMap get(World w, int[] b, Goal g, double drop, Set<DeadEnds.Step> d, int jumpBoost, int speed, CoarseMap c,
                              double hardCost) {
        boolean same = map != null && (w == world || (w.contentKey != 0 && w.contentKey == key))
                && Arrays.equals(b, bounds) && g.equals(goal) && drop == maxDrop && d.equals(dead)
                && map.jumpBoost == jumpBoost && map.speed == speed && c == coarseMap && map.hardCost == hardCost;
        if (!same) {
            map = new GuideMap(w, b, g, drop, d, jumpBoost, speed, c, hardCost);
            coarseMap = c;
            world = w;
            key = w.contentKey;
            bounds = b.clone();
            goal = g;
            maxDrop = drop;
            dead = Set.copyOf(d);
        }
        return map;
    }
}
