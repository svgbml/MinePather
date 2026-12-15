package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BarriersTest {
    static World ground() {
        return new World().fill(-30, 0, -30, 40, 0, 30, "stone");
    }

    @Test
    void twoMissesAtOneColumnMakeAWallAndTheNextOneNeedsOne() {
        Barriers b = new Barriers();
        List<double[]> plan = List.of(new double[]{4.5, 1, 0.5}, new double[]{5.2, 1, 0.5}, new double[]{6.0, 1, 0.5});
        assertNull(b.miss(plan, 0, 4.6, 1, 0.5), "one miss is not a wall yet");
        assertArrayEquals(new int[]{5, 1, 0}, b.miss(plan, 0, 4.6, 1, 0.5));
        assertTrue(b.has(5, 1, 0) && b.has(5, 4, 0) && !b.has(5, 5, 0) && !b.has(5, 0, 0));
        // beside it: once is enough
        List<double[]> beside = List.of(new double[]{5.3, 1, 1.5});
        assertArrayEquals(new int[]{5, 1, 1}, b.miss(beside, 0, 4.6, 1, 1.5));
        World w = ground();
        long key = w.contentKey = 7;
        b.apply(w);
        assertEquals(Barriers.WALL, w.get(5, 2, 1));
        assertNotEquals(key, w.contentKey);
    }

    /** The same edge a floor up is another wall: learned there too, from its own misses. */
    @Test
    void aWallOnTheFloorAboveIsLearnedToo() {
        Barriers b = new Barriers();
        List<double[]> plan = List.of(new double[]{4.5, 1, 0.5}, new double[]{5.2, 1, 0.5}, new double[]{6.0, 1, 0.5});
        b.miss(plan, 0, 4.6, 1, 0.5);
        assertArrayEquals(new int[]{5, 1, 0}, b.miss(plan, 0, 4.6, 1, 0.5));
        assertNull(b.miss(plan, 0, 4.6, 1, 0.5), "already a wall there");
        List<double[]> upstairs = List.of(new double[]{4.5, 10, 0.5}, new double[]{5.2, 10, 0.5}, new double[]{6.0, 10, 0.5});
        int[] wall = b.miss(upstairs, 0, 4.6, 10, 0.5);
        if (wall == null) wall = b.miss(upstairs, 0, 4.6, 10, 0.5);
        assertArrayEquals(new int[]{5, 10, 0}, wall);
        assertTrue(b.has(5, 10, 0) && b.has(5, 13, 0) && b.has(5, 1, 0));
        assertEquals(2, b.size());
    }

    /**
     * A server area the player may not enter, which the copy of the world doesn't show: a step into x 10 to 11 for
     * z -8 to 8 puts you back (the server goes by where you stand, not by your body). The goto learns the line as a wall and goes round its end.
     */
    @Test
    void anAreaTheServerKeepsYouOutOfIsLearnedAndWalkedRound() {
        World w = ground(), pw = ground();
        PlayerSim start = new PlayerSim(w, 0.5, 1, 0.5, 0);
        Goal.Block g = new Goal.Block(25, 1, 0);
        PlanSettings ps = new PlanSettings();
        ps.timeBudgetMs = 2000;
        ps.cpuTimeBudget = true;
        RouteRunner.Result r = RouteRunner.run(w, pw, start, g, ps, System.out,
                p -> p.x >= 10 && p.x < 11 && p.z >= -8 && p.z < 8);
        System.out.println(r);
        assertTrue(r.reached(), r.toString());
        assertTrue(r.path().stream().anyMatch(q -> Math.abs(q[2]) > 8), "went round the end");
    }

    /** Two sets of walls of the same size in other places must not share a key: a guide map made for one isn't for the other. */
    @Test
    void sameSizeDifferentWallsDifferentKey() {
        List<double[]> plan = List.of(new double[]{4.5, 1, 0.5}, new double[]{5.2, 1, 0.5}, new double[]{6.0, 1, 0.5});
        Barriers a = new Barriers(), b = new Barriers();
        a.miss(plan, 0, 4.6, 1, 0.5);
        a.miss(plan, 0, 4.6, 1, 0.5);
        List<double[]> other = List.of(new double[]{4.5, 1, 10.5}, new double[]{5.2, 1, 10.5}, new double[]{6.0, 1, 10.5});
        b.miss(other, 0, 4.6, 1, 10.5);
        b.miss(other, 0, 4.6, 1, 10.5);
        assertTrue(a.has(5, 1, 0) && b.has(5, 1, 10));
        World wa = ground(), wb = ground();
        wa.contentKey = wb.contentKey = 7;
        a.apply(wa);
        b.apply(wb);
        assertNotEquals(wa.contentKey, wb.contentKey);
    }
}
