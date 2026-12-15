package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Mth;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import static io.github.svgbml.minepather.core.plan.TogglesTest.plan;
import static io.github.svgbml.minepather.core.plan.TogglesTest.settings;
import static org.junit.jupiter.api.Assertions.*;

/** The avoid toggles (#toggle portals, powdersnow, cobwebs, water, traps, sculk, crops; see Avoid). */
class AvoidTogglesTest {
    /**
     * A stone floor at y 0, x -2 to 16, z -1 to 1 (three wide) or z 0 only (one wide), walled in on both sides up to
     * y 4 so the way can't hang over the side: feet at y 1.
     */
    private static World floor(boolean wide) {
        int z0 = wide ? -1 : 0, z1 = wide ? 1 : 0;
        return new World().fill(-2, 0, z0, 16, 0, z1, "stone").fill(-2, 1, z0 - 1, 16, 4, z0 - 1, "stone")
                .fill(-2, 1, z1 + 1, 16, 4, z1 + 1, "stone");
    }

    private static final Goal.Block GOAL = new Goal.Block(14, 1, 0);

    /** Whether any point of the plan has the feet's block in column x, z at height y (the block's own cell). */
    private static boolean passes(Plan p, int x, int y, int z) {
        for (double[] q : p.predicted())
            if (Mth.floor(q[0]) == x && Mth.floor(q[1]) == y && Mth.floor(q[2]) == z) return true;
        return false;
    }

    @Test
    void portalsAreWalkedRound() {
        World w = floor(true).set(7, 1, 0, "nether_portal").set(7, 2, 0, "nether_portal");
        Plan off = plan(w, w.bounds(), 0.5, 1, 0.5, GOAL, noAvoid());
        assertTrue(off.complete(), off.text());
        Plan on = plan(w, w.bounds(), 0.5, 1, 0.5, GOAL, settings());
        assertTrue(on.complete(), on.text());
        assertFalse(passes(on, 7, 1, 0), "kept out of the portal");
        // the only way on is through the portal
        World narrow = floor(false).set(7, 1, 0, "nether_portal").set(7, 2, 0, "nether_portal");
        assertFalse(plan(narrow, narrow.bounds(), 0.5, 1, 0.5, GOAL, settings()).complete(), "no way but the portal");
    }

    @Test
    void waterOnlyWhenAllowed() {
        // a pool six blocks long across a one-wide path: too long to jump, so the way swims
        World w = floor(false).fill(5, -1, 0, 10, -1, 0, "stone").fill(5, 0, 0, 10, 0, 0, "water");
        assertTrue(plan(w, w.bounds(), 0.5, 1, 0.5, GOAL, settings()).complete(), "swims across by default");
        PlanSettings s = settings();
        s.avoidWater = true;
        assertFalse(plan(w, w.bounds(), 0.5, 1, 0.5, GOAL, s).complete(), "never in water");
    }

    @Test
    void cobwebsOnlyWhenAllowed() {
        World w = floor(false).set(7, 1, 0, "cobweb").set(7, 2, 0, "cobweb");
        assertTrue(plan(w, w.bounds(), 0.5, 1, 0.5, GOAL, settings()).complete(), "through the web by default");
        PlanSettings s = settings();
        s.avoidCobwebs = true;
        assertFalse(plan(w, w.bounds(), 0.5, 1, 0.5, GOAL, s).complete(), "never into a web");
    }

    @Test
    void trapsAreWalkedRoundButCheckpointPlatesStay() {
        World w = floor(true).set(7, 1, 0, "stone_pressure_plate");
        PlanSettings s = settings();
        s.avoidTraps = true;
        Plan p = plan(w, w.bounds(), 0.5, 1, 0.5, GOAL, s);
        assertTrue(p.complete(), p.text());
        assertFalse(passes(p, 7, 1, 0), "kept off the plate");
        World gold = floor(false).set(7, 1, 0, Plates.GOLD);
        assertTrue(plan(gold, gold.bounds(), 0.5, 1, 0.5, GOAL, s).complete(), "a weighted plate is a checkpoint, not a trap");
    }

    @Test
    void blocksTheToggleNames() {
        PlanSettings s = settings();
        int all = Avoid.PORTAL | Avoid.POWDER_SNOW | Avoid.COBWEB | Avoid.WATER | Avoid.TRAP | Avoid.SCULK_BIT | Avoid.CROPS;
        World w = new World().set(0, 0, 0, "powder_snow").set(1, 0, 0, "sculk_sensor").set(2, 0, 0, "turtle_egg")
                .set(3, 0, 0, "oak_pressure_plate").set(4, 0, 0, Plates.IRON).set(5, 0, 0, "end_gateway");
        assertTrue(Avoid.inside(all, w.get(0, 0, 0), false));
        assertFalse(Avoid.inside(all, w.get(0, 0, 0), true), "leather boots walk on powder snow");
        assertTrue(Avoid.inside(all, w.get(1, 0, 0), false) && Avoid.standing(all, w.get(1, 0, 0)));
        assertTrue(Avoid.standing(all, w.get(2, 0, 0)));
        assertTrue(Avoid.inside(all, w.get(3, 0, 0), false));
        assertFalse(Avoid.inside(all, w.get(4, 0, 0), false), "weighted plates are checkpoints");
        assertTrue(Avoid.inside(all, w.get(5, 0, 0), false));
        assertFalse(Avoid.inside(0, w.get(5, 0, 0), false), "nothing with every toggle off");
        assertEquals(Avoid.PORTAL | Avoid.POWDER_SNOW, Avoid.mask(s), "portals and powder snow on by default");
    }

    @Test
    void aFallOntoFarmlandTramples() {
        PlanSettings s = settings();
        s.avoidCrops = true;
        World w = new World().set(0, 0, 0, "farmland");
        PlayerSim p = new PlayerSim(w, 0.5, 0.9375, 0.5, 0);
        p.onGround = true;
        assertTrue(Avoid.hits(Avoid.mask(s), w, false, 1.2, p), "a fall of 1.2 onto farmland");
        assertFalse(Avoid.hits(Avoid.mask(s), w, false, 0.3, p), "a short hop doesn't trample");
        assertFalse(Avoid.hits(Avoid.mask(s), w, true, 0, p), "walking on it is fine");
        assertEquals(Avoid.CROPS, Avoid.present(w, new int[]{-2, -2, -2, 2, 2, 2}, Avoid.mask(s)));
        assertEquals(0, Avoid.present(w, new int[]{-2, -2, -2, 2, 2, 2}, Avoid.PORTAL), "no portal near");
    }

    private static PlanSettings noAvoid() {
        PlanSettings s = settings();
        s.avoidPortals = false;
        s.avoidPowderSnow = false;
        return s;
    }
}
