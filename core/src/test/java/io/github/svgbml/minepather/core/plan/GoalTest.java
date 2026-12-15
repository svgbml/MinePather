package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The kinds of goal: a block, a height, the surface, an area. */
class GoalTest {
    static World ground() {
        return new World().fill(-10, -1, -10, 10, -1, 10, "stone");
    }

    /** A player at (x, y, z) after a few ticks with no keys: standing, if there's a floor. */
    static PlayerSim settled(World w, double x, double y, double z) {
        PlayerSim p = new PlayerSim(w, x, y, z, 0);
        for (int t = 0; t < 5; t++) p.tick(Inputs.none(0));
        return p;
    }

    @Test
    void blockReachedOnlyStandingInIt() {
        World w = ground();
        Goal.Block g = new Goal.Block(2, 0, 3);
        assertTrue(g.reached(settled(w, 2.5, 0, 3.5)));
        assertFalse(g.reached(settled(w, 3.5, 0, 3.5)), "the block beside it");
        assertFalse(g.reached(new PlayerSim(w, 2.5, 0.5, 3.5, 0)), "in the air over it");
        assertTrue(g.contains(w, 2, 0, 3));
        assertFalse(g.contains(w, 2, 1, 3));
    }

    @Test
    void heightAnyColumn() {
        World w = ground();
        Goal g = new Goal.Height(0);
        for (int x = -10; x <= 10; x += 5) assertTrue(g.contains(w, x, 0, -x));
        assertFalse(g.contains(w, 0, 1, 0));
        assertFalse(g.contains(w, 0, -1, 0));
        assertTrue(g.reached(settled(w, 7.5, 0, -4.5)));
        assertFalse(new Goal.Height(1).reached(settled(w, 7.5, 0, -4.5)));
    }

    @Test
    void surfaceNeedsOpenSky() {
        // a glass roof 3 up over part of the ground: not sky under it
        World w = ground().fill(-10, 3, -10, 0, 3, 10, "glass");
        assertEquals(4, w.surfaceY(-5, 0));
        assertEquals(0, w.surfaceY(5, 0));
        Goal g = new Goal.Surface();
        assertFalse(g.contains(w, -5, 0, 0), "under the roof");
        assertTrue(g.contains(w, -5, 4, 0), "on the roof");
        assertTrue(g.contains(w, 5, 0, 0), "under the sky");
        assertTrue(g.contains(w, 5, 9, 0), "in the air above it");
        assertTrue(g.reached(settled(w, 5.5, 0, 0.5)));
        assertFalse(g.reached(settled(w, -5.5, 0, 0.5)));
        // a plant is no roof (MOTION_BLOCKING: no collision, no fluid)
        w.set(6, 0, 0, "short_grass");
        assertEquals(0, w.surfaceY(6, 0));
        // water and a slab are, but the feet stand in their own block
        w.set(7, 0, 0, "water").set(8, 0, 0, "stone_slab[type=bottom]").set(9, 0, 0, "stone_slab[type=top]");
        assertEquals(0, w.surfaceY(7, 0));
        assertEquals(0, w.surfaceY(8, 0));
        assertEquals(1, w.surfaceY(9, 0));
        // tops handed over from the game win over what the stored blocks say
        w.surface(5, -1, 2, 2, new int[]{20, 21, 22, 23});
        assertEquals(20, w.surfaceY(5, -1));
        assertEquals(23, w.surfaceY(6, 0));
        assertEquals(4, w.surfaceY(-5, 0));
    }

    @Test
    void areaCornersInAnyOrder() {
        World w = ground();
        Goal a = new Goal.Area(5, 6, -3, -4), b = new Goal.Area(-3, -4, 5, 6);
        assertEquals(a, b);
        assertEquals("area -3 -4 5 6", a.toString());
        for (int[] in : List.of(new int[]{-3, -4}, new int[]{5, 6}, new int[]{0, 0}, new int[]{-3, 6}))
            assertTrue(a.contains(w, in[0], 77, in[1]), in[0] + " " + in[1]);
        assertFalse(a.contains(w, 6, 0, 0));
        assertFalse(a.contains(w, 0, 0, -5));
    }

    @Test
    void nearestOfEachKind() {
        World w = ground().fill(-10, 3, -10, 0, 3, 10, "glass");
        assertEquals(new Goal.Block(1, 2, 3), new Goal.Block(1, 2, 3).nearest(w, 40, 50, 60));
        assertEquals(new Goal.Block(40, 7, 60), new Goal.Height(7).nearest(w, 40, 50, 60));
        assertEquals(new Goal.Block(-5, 4, 2), new Goal.Surface().nearest(w, -5, 0, 2));
        assertEquals(new Goal.Block(5, 0, 2), new Goal.Surface().nearest(w, 5, -3, 2));
        Goal area = new Goal.Area(0, 0, 10, 10);
        assertEquals(new Goal.Block(0, 50, 10), area.nearest(w, -20, 50, 30));
        assertEquals(new Goal.Block(4, 50, 6), area.nearest(w, 4, 50, 6));
    }

    @Test
    void parseRoundTrips() {
        for (Goal g : List.of(new Goal.Block(1, -2, 3), new Goal.Height(100), new Goal.Surface(), new Goal.Area(-1, 2, 30, -40))) {
            assertEquals(g, Goal.parse(g.toString()), g.toString());
        }
        assertEquals(new Goal.Height(64), Goal.parse("y 64"));
        assertEquals(new Goal.Surface(), Goal.parse(" surface "));
        assertEquals(new Goal.Block(4, 5, 6), Goal.parse("4 5 6"));
        for (String bad : List.of("", "1 2", "y", "area 1 2 3", "y up", "sky"))
            assertThrows(IllegalArgumentException.class, () -> Goal.parse(bad), bad);
    }
}
