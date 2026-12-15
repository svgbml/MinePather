package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Hazards.Hazard;
import io.github.svgbml.minepather.core.plan.Hazards.Kind;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** #hazards: what hurts or drops you round the player, by the planner's own rules. */
class HazardsTest {
    /** Fall damage a jump may cost, as the planner works it out at full health with the default settings. */
    private static final int ALLOWED = 6;
    private static final int[] BOX = {-8, -40, -8, 8, 8, 8};

    /** A stone floor at y 0 over x and z -8 to 8: feet at 1. */
    private static World floor() {
        return new World().fill(-8, 0, -8, 8, 0, 8, "stone");
    }

    /** Ground {@code depth} below, and a floor at y 0 for x up to 3 over it: its edge drops depth blocks. */
    private static World cliff(int depth) {
        return new World().fill(-8, -depth, -8, 8, -depth, 8, "stone").fill(-8, 0, -8, 3, 0, 8, "stone");
    }

    private static PlayerSim at(World w) {
        return new PlayerSim(w, 0.5, 1, 0.5, 0);
    }

    private static List<Hazard> of(List<Hazard> hs, Kind k) {
        return hs.stream().filter(h -> h.kind() == k).toList();
    }

    @Test
    void lavaUnderAThinFloor() {
        World w = floor().set(3, -1, 0, "lava").set(5, -2, 0, "lava").set(-5, -3, 0, "lava");
        List<Hazard> hs = Hazards.scan(w, BOX, at(w), ALLOWED);
        assertEquals(List.of(new Hazard(Kind.LAVA_UNDER, 3, 0, 0), new Hazard(Kind.LAVA_UNDER, 5, 0, 0)), hs);
    }

    @Test
    void aDropPastTheLimit() {
        // the floor ends at x 3; the ground beyond is 30 blocks down
        World w = cliff(30);
        List<Hazard> hs = Hazards.scan(w, BOX, at(w), ALLOWED);
        List<Hazard> drops = of(hs, Kind.DEADLY_DROP);
        assertEquals(17, drops.size(), drops.toString());
        assertTrue(drops.contains(new Hazard(Kind.DEADLY_DROP, 4, 1, 0)), drops.toString()); // the air over the drop
        assertEquals(drops, hs);
        // the same drop into water
        w.fill(4, -30, -8, 8, -30, 8, "water");
        assertEquals(List.of(), Hazards.scan(w, BOX, at(w), ALLOWED));
        // a drop within the limit
        World low = cliff(4).fill(-8, -4, -8, 3, 0, 8, "stone");
        assertEquals(List.of(), of(Hazards.scan(low, BOX, at(low), ALLOWED), Kind.DEADLY_DROP));
    }

    @Test
    void magmaFloor() {
        World w = floor().set(2, 0, 2, "magma_block");
        PlayerSim p = at(w);
        assertEquals(List.of(new Hazard(Kind.MAGMA, 2, 0, 2)), Hazards.scan(w, BOX, p, ALLOWED));
        p.fireResistance = true;
        assertEquals(List.of(), Hazards.scan(w, BOX, p, ALLOWED));
    }

    @Test
    void powderSnow() {
        World w = floor().set(-2, 0, 1, "powder_snow").set(-2, -1, 1, "powder_snow");
        PlayerSim p = at(w);
        assertEquals(List.of(new Hazard(Kind.POWDER_SNOW, -2, 0, 1)), Hazards.scan(w, BOX, p, ALLOWED));
        p.leatherBoots = true;
        assertEquals(List.of(), Hazards.scan(w, BOX, p, ALLOWED));
    }

    @Test
    void carpetOverAHole() {
        // a carpet where the floor should be, and a shaft 30 deep under it; leaves over another
        World w = floor().set(2, 0, 0, "red_carpet").set(-3, 0, 0, "oak_leaves").fill(-8, -30, -8, 8, -30, 8, "stone");
        List<Hazard> hs = Hazards.scan(w, BOX, at(w), ALLOWED);
        assertEquals(List.of(new Hazard(Kind.HIDDEN_HOLE, 2, 0, 0), new Hazard(Kind.HIDDEN_HOLE, -3, 0, 0)), of(hs, Kind.HIDDEN_HOLE));
        // a carpet on a floor is none
        World safe = floor().set(2, 1, 0, "red_carpet");
        assertEquals(List.of(), Hazards.scan(safe, BOX, at(safe), ALLOWED));
    }

    @Test
    void safeGroundHasNone() {
        World w = floor().set(0, 1, 3, "stone").fill(-8, -1, -8, 8, -1, 8, "dirt");
        assertEquals(List.of(), Hazards.scan(w, BOX, at(w), ALLOWED));
    }

    @Test
    void ignoreFallLeavesDropsOut() {
        World w = cliff(30).set(0, 0, 4, "red_carpet").set(-3, -1, 0, "lava");
        List<Hazard> hs = Hazards.scan(w, BOX, at(w), Integer.MAX_VALUE);
        assertEquals(List.of(new Hazard(Kind.LAVA_UNDER, -3, 0, 0)), hs);
    }

    @Test
    void nearestFirstAndCapped() {
        World w = new World();
        for (int x = -40; x <= 40; x++)
            for (int z = -40; z <= 40; z++) w.set(x, 0, z, "magma_block");
        PlayerSim p = new PlayerSim(w, 0.5, 1, 0.5, 0);
        List<Hazard> hs = Hazards.scan(w, new int[]{-32, -10, -32, 32, 10, 32}, p, ALLOWED);
        assertEquals(Hazards.MAX, hs.size());
        assertEquals(new Hazard(Kind.MAGMA, 0, 0, 0), hs.get(0));
        for (Hazard h : hs) assertTrue(Math.abs(h.x()) <= 13 && Math.abs(h.z()) <= 13, h.toString());
    }

    /** Review Focus 5: the largest radius over generated terrain, under a second of CPU. */
    @Test
    void atTheCapTakesUnderASecond() {
        World w = Terrain.generate(65, 3);
        int c = 32, r = Hazards.MAX_RADIUS;
        PlayerSim p = new PlayerSim(w, c + 0.5, HardRoutes.G + 1, c + 0.5, 0);
        int[] box = {c - r, HardRoutes.G - 64, c - r, c + r, HardRoutes.G + 32, c + r};
        Hazards.scan(w, box, p, ALLOWED); // warm up
        ThreadMXBean t = ManagementFactory.getThreadMXBean();
        long t0 = t.getCurrentThreadCpuTime();
        List<Hazard> hs = Hazards.scan(w, box, p, ALLOWED);
        long ms = (t.getCurrentThreadCpuTime() - t0) / 1_000_000;
        assertTrue(ms < 1000, ms + " ms");
        assertFalse(hs.isEmpty()); // lava pools, cliffs
    }
}
