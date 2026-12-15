package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;

import java.util.Set;

/**
 * Every place you can stand within a box round you, with the ticks of running it takes to get there: the guide map's
 * forward search ({@link GuideMap#forward}), on the guide's own step cost, so a drop goes one way only. For the reach
 * map (#reach) and the spot #path forward picks. It measures time alone (no hardness), and leaves out the remembered
 * sections, teleports and dead ends: it shows the blocks, not a route. Planned with the start's effects, as the guide
 * is; a sketch, which the goto that follows plans tick by tick.
 */
public final class Reach {
    /** The largest box: this far across from the start, and down and up. */
    public static final int RADIUS = 96, DOWN = 32, UP = 32;

    private final GuideMap map;
    private final float[] ticks;
    private final int[] box;
    private final long millis;
    private final int cells, reached;

    private Reach(GuideMap map, float[] ticks, int[] box, long millis) {
        this.map = map;
        this.ticks = ticks;
        this.box = box;
        this.millis = millis;
        int n = 0, r = 0;
        for (int s = 0; s < ticks.length; s++) {
            if (map.kind[s] == GuideMap.NONE) continue;
            n++;
            if (ticks[s] != Float.POSITIVE_INFINITY) r++;
        }
        this.cells = n;
        this.reached = r;
    }

    /** The largest box round (x, y, z): RADIUS across, DOWN and UP, clipped to the world's height minY to maxY. */
    public static int[] box(int x, int y, int z, int minY, int maxY) {
        return new int[]{x - RADIUS, Math.max(minY, y - DOWN), z - RADIUS, x + RADIUS, Math.min(maxY, y + UP), z + RADIUS};
    }

    /**
     * Where the player can get within {@code maxTicks}, on the blocks of w inside box (clipped to the largest box
     * round the start), with the settings' fall limit for this health, their turns and hazards, and the start's
     * effects.
     */
    public static Reach of(World w, int[] box, PlayerSim start, PlanSettings s, int health, int maxTicks) {
        long t0 = System.nanoTime();
        int[] cap = box(start.bx(), start.by(), start.bz(), Integer.MIN_VALUE, Integer.MAX_VALUE);
        int[] b = {Math.max(box[0], cap[0]), Math.max(box[1], cap[1]), Math.max(box[2], cap[2]),
                Math.min(box[3], cap[3]), Math.min(box[4], cap[4]), Math.min(box[5], cap[5])};
        Goal.Block here = new Goal.Block(start.bx(), start.by(), start.bz());
        GuideParams p = new GuideParams(here, here, s.maxSafeDrop(health, start.fallReduction()), Set.of(),
                JumpProfile.of(start, !s.allowSprint), null, 0, s.avoidHazards, null, s.allowNeos && s.allowAirTurns,
                s.allowAirTurns, Planner.fireProof(start), start.leatherBoots, Launches.of(start, s), Planner.bucketDrop(start, s),
                Avoid.mask(s));
        GuideMap m = new GuideMap(new StandCells(w, b, p.rules()), p, false);
        float[] t = m.forward(start, maxTicks);
        return new Reach(m, t, b, (System.nanoTime() - t0) / 1_000_000);
    }

    /** One stand cell: its feet block, its feet height, and the ticks to it (+inf where not reached). */
    public interface Cell {
        void at(int x, int y, int z, float feetY, float ticks);
    }

    /** Every stand cell in the box, reached or not. */
    public void forEach(Cell c) {
        int sy = map.sy, sz = map.sz;
        for (int s = 0; s < ticks.length; s++) {
            if (map.kind[s] == GuideMap.NONE) continue;
            int i = map.cells.key(s);
            c.at(i / (sy * sz) + map.x0, (i / sz) % sy + map.y0, i % sz + map.z0, map.stand[s], ticks[s]);
        }
    }

    /** The ticks to the stand cell of feet block (x, y, z): +inf where there is none or it isn't reached. */
    public float ticks(int x, int y, int z) {
        int s = map.cells.slot(map.cells.idx(x, y, z));
        return s < 0 || map.kind[s] == GuideMap.NONE ? Float.POSITIVE_INFINITY : ticks[s];
    }

    /** The box it looked in: the one asked for, clipped to the largest. */
    public int[] box() {
        return box.clone();
    }

    /** Stand cells in the box. */
    public int cells() {
        return cells;
    }

    /** Stand cells reached within the ticks asked. */
    public int reached() {
        return reached;
    }

    /** Milliseconds it took, stand cells and all. */
    public long millis() {
        return millis;
    }
}
