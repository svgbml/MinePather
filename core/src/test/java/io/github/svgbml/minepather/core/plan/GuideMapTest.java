package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** The guide's forward search: the same step cost as the backward one, from the player out. */
class GuideMapTest {
    static final int[] BOUNDS = {-30, -3, -30, 30, 8, 30};

    /** A map with no backward search, for a forward one from the start's block. */
    static GuideMap forwardMap(World w, int[] bounds, PlayerSim start, double maxDrop) {
        GuideParams p = GuideParams.of(new Goal.Block(start.bx(), start.by(), start.bz()), maxDrop, Set.of());
        return new GuideMap(new StandCells(w, bounds, p.rules()), p, false);
    }

    static PlayerSim standing(World w, double x, double y, double z) {
        PlayerSim p = new PlayerSim(w, x, y, z, 0);
        p.onGround = true;
        return p;
    }

    /** The forward ticks at the stand cell of feet block (x, y, z), +inf where there is none. */
    static float at(GuideMap m, float[] ticks, int x, int y, int z) {
        int s = m.cells.slot(m.cells.idx(x, y, z));
        return s < 0 ? Float.POSITIVE_INFINITY : ticks[s];
    }

    @Test
    void forwardReachesNearCellsFirst() {
        World w = new World().fill(-30, -1, -30, 30, -1, 30, "grass_block");
        PlayerSim p = standing(w, 0.5, 0, 0.5);
        GuideMap m = forwardMap(w, BOUNDS, p, 3);
        float[] t = m.forward(p, 200);
        float near = at(m, t, 4, 0, 0), far = at(m, t, 20, 0, 0);
        assertTrue(near < far, near + " vs " + far);
        assertEquals(20 / 0.36, far, 20 / 0.36 * 0.1);
        for (float v : t) assertTrue(v == Float.POSITIVE_INFINITY || v <= 200, "" + v);
        assertEquals(0, at(m, t, 0, 0, 0));
    }

    @Test
    void forwardRespectsOneWayDrops() {
        // a ledge 3 high: the top (feet at 3) for x below 0, the bottom (feet at 0) from 0 on
        World w = new World().fill(-12, -1, -6, 12, -1, 6, "stone").fill(-12, 0, -6, -1, 2, 6, "stone");
        PlayerSim top = standing(w, -4.5, 3, 0.5), low = standing(w, 4.5, 0, 0.5);
        GuideMap fromTop = forwardMap(w, BOUNDS, top, 3);
        assertTrue(at(fromTop, fromTop.forward(top, 400), 4, 0, 0) < Float.POSITIVE_INFINITY);
        GuideMap fromLow = forwardMap(w, BOUNDS, low, 3);
        assertEquals(Float.POSITIVE_INFINITY, at(fromLow, fromLow.forward(low, 400), -4, 3, 0));
    }

    /** The same cost run the other way: forward from A at B is the backward map toward B at A. */
    @Test
    void forwardMatchesTheBackwardMap() {
        World w = Terrain.generate(64, 7);
        int[] b = w.bounds();
        List<int[]> spots = Terrain.spots(w, 64, new Random(5), 40);
        int pairs = 0;
        for (int i = 0; i + 1 < spots.size() && pairs < 5; i += 2) {
            int[] a = spots.get(i), c = spots.get(i + 1);
            PlayerSim pa = standing(w, a[0] + 0.5, a[1], a[2] + 0.5);
            GuideMap back = new GuideMap(w, b, GuideParams.of(new Goal.Block(c[0], c[1], c[2]), 3, Set.of()));
            float want = (float) back.h(pa);
            if (want == Float.POSITIVE_INFINITY || want > 2000) continue;
            GuideMap fwd = forwardMap(w, b, pa, 3);
            float got = at(fwd, fwd.forward(pa, 100_000), c[0], c[1], c[2]);
            assertEquals(want, got, 0.01, "from " + a[0] + " " + a[1] + " " + a[2] + " to " + c[0] + " " + c[1] + " " + c[2]);
            pairs++;
        }
        assertEquals(5, pairs);
    }

    @Test
    void forwardStopsAtMaxTicks() {
        World w = new World().fill(-30, -1, -30, 30, -1, 30, "grass_block");
        PlayerSim p = standing(w, 0.5, 0, 0.5);
        GuideMap m = forwardMap(w, BOUNDS, p, 3);
        float[] t = m.forward(p, 20);
        assertTrue(at(m, t, 4, 0, 0) < 20);
        assertEquals(Float.POSITIVE_INFINITY, at(m, t, 20, 0, 0));
        for (float v : t) assertTrue(v == Float.POSITIVE_INFINITY || v <= 20, "" + v);
    }

    @Test
    void forwardFromNoCellReachesNothing() {
        // standing on nothing: the floor starts 5 blocks off
        World w = new World().fill(5, -1, -30, 30, -1, 30, "grass_block");
        PlayerSim p = standing(w, 0.5, 0, 0.5);
        GuideMap m = forwardMap(w, BOUNDS, p, 3);
        for (float v : m.forward(p, 200)) assertEquals(Float.POSITIVE_INFINITY, v);
    }
}
