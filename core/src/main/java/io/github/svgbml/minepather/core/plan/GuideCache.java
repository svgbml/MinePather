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
    private int[] area;
    private Goal areaGoal;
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
            roughRegion = PlanArea.coarseRegion(mb, p, g.nearest(w, p.bx(), p.by(), p.bz()));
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

    /**
     * The goal of a running goto moved (#follow): when g's block lies inside the last area with {@code margin} blocks
     * to spare on every side (x and z; y the whole height), the area is kept for g, so {@link #area} hands it back and
     * the stand cells found in it stay; otherwise nothing changes. A goal with no block of its own (a height, the
     * surface, an area) leaves the area as it is.
     */
    public synchronized void retarget(Goal g, int margin) {
        Goal.Block b = g instanceof Goal.Block k ? k : g instanceof Goal.Near n ? new Goal.Block(n.x(), n.y(), n.z()) : null;
        if (area == null || b == null) return;
        if (b.x() - margin < area[0] || b.x() + margin > area[3] || b.z() - margin < area[2] || b.z() + margin > area[5]
                || b.y() < area[1] || b.y() > area[4]) return;
        areaGoal = g;
    }

    /** The stand cells of w inside b by those rules: the last ones when all of that is the same. */
    private synchronized StandCells cells(World w, int[] b, StandCells.Rules rules) {
        boolean sameCells = cells != null && ((w == cellsWorld && w.version() == cellsVersion) || (w.contentKey != 0 && w.contentKey == cellsKey))
                && Arrays.equals(b, cells.bounds) && cells.rules.equals(rules);
        if (!sameCells) {
            cells = new StandCells(w, b, rules);
            cellsWorld = w;
            cellsKey = w.contentKey;
            cellsVersion = w.version();
        }
        return cells;
    }

    /** The cache whose stand cells this one uses (a {@link #side} cache), or null. */
    private final GuideCache owner;
    private GuideCache side;

    public GuideCache() {
        this(null);
    }

    private GuideCache(GuideCache owner) {
        this.owner = owner;
    }

    /**
     * A second cache beside this one that shares its stand cells: for the guide from another start in the same area,
     * after a potion's effect (Planner.toDrink), so this one's map is kept for the next plan.
     */
    public synchronized GuideCache side() {
        if (side == null) side = new GuideCache(this);
        return side;
    }

    /**
     * The guide map for p on the blocks of w inside b: the last one when all of that is the same. The remembered
     * sections that apply to the goal are part of the key: a map made with them is never reused without them, or the
     * other way round.
     */
    synchronized GuideMap get(World w, int[] b, GuideParams p) {
        RouteMemory memory = p.memory();
        boolean same = map != null && ((w == world && w.version() == version) || (w.contentKey != 0 && w.contentKey == key))
                && Arrays.equals(b, bounds) && p.sameAs(map.params)
                && (memory == null || map.applicable().equals(map.applied));
        if (!same) {
            StandCells c = owner != null ? owner.cells(w, b, p.rules()) : cells(w, b, p.rules());
            map = new GuideMap(c, p);
            world = w;
            key = w.contentKey;
            version = w.version();
            bounds = b.clone();
        }
        map.uses++;
        return map;
    }
}
