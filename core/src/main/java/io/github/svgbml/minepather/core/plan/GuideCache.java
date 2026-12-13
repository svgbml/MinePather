package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.memory.RouteMemory;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;

import java.util.Arrays;
import java.util.Set;

/**
 * Keeps the last guide map, so a replan for the same goal in the same area (same blocks) skips building it again,
 * and its stand cells ({@link StandCells}), so a new goal, a new ban or new effects in the same area only search again.
 * It also keeps the search box from shrinking as the player gets closer: a box that still fits in the last one
 * gets the last one, and with it the guide already built. One per goto; not for planners running side by side.
 */
public final class GuideCache {
    private GuideMap map;
    /** The stand cells of the last map, kept on their own: they depend on the blocks and the area alone. */
    private StandCells cells;
    private World cellsWorld;
    private long cellsKey;
    private int cellsVersion;
    private World world;
    private long key;
    /** World.version() of {@link #world} when the map was made: a world edited in place is another world. */
    private int version;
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
    private int roughVersion;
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
                && rough.pf == JumpProfile.of(p)
                && ((w == roughWorld && w.version() == roughVersion) || (w.contentKey != 0 && w.contentKey == roughKey))
                && (p.x >= r[0] + keep || r[0] <= mb[0]) && (p.x <= r[3] - keep || r[3] >= mb[3])
                && (p.z >= r[2] + keep || r[2] <= mb[2]) && (p.z <= r[5] - keep || r[5] >= mb[5])
                // near the bottom or top of the world the area can't reach further: as with x and z at the map's edge
                && (p.y >= r[1] + 8 || r[1] <= mb[1]) && (p.y <= r[4] - 8 || r[4] >= mb[4]);
        if (!same) {
            if (!build) return null;
            roughRegion = PlanArea.coarseRegion(mb, p, g);
            rough = new CoarseMap(w, roughRegion, mb, g, drop, p);
            roughWorld = w;
            roughKey = w.contentKey;
            roughVersion = w.version();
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
        return get(w, b, g, drop, d, jumpBoost, speed, c, hardCost, true);
    }

    /** With whether the planner keeps out of hazards (PlanSettings.avoidHazards; see GuideMap). */
    synchronized GuideMap get(World w, int[] b, Goal g, double drop, Set<DeadEnds.Step> d, int jumpBoost, int speed, CoarseMap c,
                              double hardCost, boolean avoidHazards) {
        return get(w, b, g, drop, d, jumpBoost, speed, c, hardCost, avoidHazards, null);
    }

    /** With the route memory (null for none; see below). */
    synchronized GuideMap get(World w, int[] b, Goal g, double drop, Set<DeadEnds.Step> d, int jumpBoost, int speed, CoarseMap c,
                              double hardCost, boolean avoidHazards, RouteMemory memory) {
        return get(w, b, g, drop, d, JumpProfile.of(jumpBoost, speed), c, hardCost, avoidHazards, memory);
    }

    /**
     * For a player with these effects (JumpProfile), with the route memory (null for none). The remembered sections
     * that apply to the goal are part of the key: a map made with them is never reused without them, or the other
     * way round.
     */
    synchronized GuideMap get(World w, int[] b, Goal g, double drop, Set<DeadEnds.Step> d, JumpProfile pf, CoarseMap c,
                              double hardCost, boolean avoidHazards, RouteMemory memory) {
        return get(w, b, g, drop, d, pf, c, hardCost, avoidHazards, memory, true, true);
    }

    /** With whether jumps may go round a wall's end and round a corner (see GuideMap). */
    synchronized GuideMap get(World w, int[] b, Goal g, double drop, Set<DeadEnds.Step> d, JumpProfile pf, CoarseMap c,
                              double hardCost, boolean avoidHazards, RouteMemory memory, boolean neos, boolean airTurns) {
        boolean same = map != null && ((w == world && w.version() == version) || (w.contentKey != 0 && w.contentKey == key))
                && Arrays.equals(b, bounds) && g.equals(goal) && drop == maxDrop && d.equals(dead)
                && map.pf == pf && c == coarseMap && map.hardCost == hardCost
                && map.avoidHazards == avoidHazards && map.neos == neos && map.airTurns == airTurns
                && map.memory == memory && (memory == null || map.applicable().equals(map.applied));
        if (!same) {
            boolean sameCells = cells != null && ((w == cellsWorld && w.version() == cellsVersion) || (w.contentKey != 0 && w.contentKey == cellsKey))
                    && Arrays.equals(b, cells.bounds) && cells.avoidHazards == avoidHazards;
            if (!sameCells) {
                cells = new StandCells(w, b, avoidHazards);
                cellsWorld = w;
                cellsKey = w.contentKey;
                cellsVersion = w.version();
            }
            map = new GuideMap(cells, g, drop, d, pf, c, hardCost, memory, neos, airTurns);
            coarseMap = c;
            world = w;
            key = w.contentKey;
            version = w.version();
            bounds = b.clone();
            goal = g;
            maxDrop = drop;
            dead = Set.copyOf(d);
        }
        return map;
    }
}
