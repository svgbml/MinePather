package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.plan.PortalLegs.Leg;
import io.github.svgbml.minepather.core.plan.PortalLegs.Link;
import io.github.svgbml.minepather.core.plan.PortalLegs.Portal;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static io.github.svgbml.minepather.core.plan.PortalLegs.NETHER;
import static io.github.svgbml.minepather.core.plan.PortalLegs.OVERWORLD;
import static org.junit.jupiter.api.Assertions.*;

/** The portal calculator: coordinates linked as the game links them, frames, and legs through one portal. */
class PortalLegsTest {
    private static final String END = "minecraft:the_end";

    @Test
    void linkedCoordinates() {
        assertArrayEquals(new int[]{100, 64, -200}, PortalLegs.linked(800, 64, -1600, OVERWORLD, NETHER));
        assertArrayEquals(new int[]{800, 64, -1600}, PortalLegs.linked(100, 64, -200, NETHER, OVERWORLD));
        // the game floors: -801 / 8 = -100.125 goes to -101, not -100
        assertArrayEquals(new int[]{-101, 70, -1}, PortalLegs.linked(-801, 70, -1, OVERWORLD, NETHER));
        assertArrayEquals(new int[]{-1, 5, 7}, PortalLegs.linked(-7, 5, 63, OVERWORLD, NETHER));
        // and clamps to the world border
        assertArrayEquals(new int[]{29_999_984, 64, -29_999_984}, PortalLegs.linked(4_000_000, 64, -4_000_000, NETHER, OVERWORLD));
        assertArrayEquals(new int[]{5, 64, 6}, PortalLegs.linked(5, 64, 6, OVERWORLD, OVERWORLD));
    }

    @Test
    void nearestKnownWithinTheSearchSquare() {
        assertEquals(128, PortalLegs.searchRadius(OVERWORLD));
        assertEquals(16, PortalLegs.searchRadius(NETHER));
        Portal corner = new Portal(OVERWORLD, 928, 70, -1728), out = new Portal(OVERWORLD, 929, 70, -1600);
        Portal wrongDim = new Portal(NETHER, 800, 64, -1600);
        // a corner of the square (128, 128) is in, though 181 blocks off; 129 along x is out
        assertEquals(corner, PortalLegs.nearestThere(new int[]{800, 64, -1600}, OVERWORLD, List.of(out, wrongDim, corner)));
        Portal near = new Portal(OVERWORLD, 850, 10, -1600);
        assertEquals(near, PortalLegs.nearestThere(new int[]{800, 64, -1600}, OVERWORLD, List.of(corner, near)));
        // into the nether: 16
        Portal n16 = new Portal(NETHER, -116, 40, -100), n17 = new Portal(NETHER, -117, 40, -100);
        assertEquals(n16, PortalLegs.nearestThere(new int[]{-100, 64, -100}, NETHER, List.of(n16)));
        assertNull(PortalLegs.nearestThere(new int[]{-100, 64, -100}, NETHER, List.of(n17)));
    }

    @Test
    void framesGiveTheirBottomMiddle() {
        List<Long> blocks = new ArrayList<>();
        // a 4x5 frame along x: portal blocks x 10..11, y 65..67, z 5
        for (int x = 10; x <= 11; x++) for (int y = 65; y <= 67; y++) blocks.add(World.key(x, y, 5));
        // a frame along z, wider, at negative coordinates: x -40, y 30..32, z -21..-19
        for (int z = -21; z <= -19; z++) for (int y = 30; y <= 32; y++) blocks.add(World.key(-40, y, z));
        List<Portal> f = PortalLegs.frames(blocks, NETHER);
        assertEquals(2, f.size());
        assertTrue(f.contains(new Portal(NETHER, 10, 65, 5)), f.toString());
        assertTrue(f.contains(new Portal(NETHER, -40, 30, -20)), f.toString());
        // an even width rounds toward the lower coordinate
        List<Long> even = new ArrayList<>();
        for (int z = -4; z <= -1; z++) even.add(World.key(0, 70, z));
        assertEquals(List.of(new Portal(OVERWORLD, 0, 70, -3)), PortalLegs.frames(even, OVERWORLD));
    }

    @Test
    void legsThroughOnePortal() {
        Portal here = new Portal(OVERWORLD, 812, 63, -1590);
        Goal goal = new Goal.Block(100, 64, -200);
        List<Leg> legs = PortalLegs.legs(OVERWORLD, new double[]{800, 64, -1600}, goal, NETHER, List.of(here), List.of());
        assertEquals(List.of(new Leg(OVERWORLD, new Goal.Block(812, 63, -1590), true), new Leg(NETHER, goal, false)), legs);
    }

    @Test
    void picksThePortalThatSavesTheMost() {
        // from the nether: a portal next to you that lets out 800 blocks off the goal, and one 100 blocks off whose exit
        // is at the goal (a block in the nether is 8 in the overworld)
        Portal near = new Portal(NETHER, 2, 64, 0), far = new Portal(NETHER, -10, 64, 100);
        Goal goal = new Goal.Block(-80, 64, 800);
        List<Leg> legs = PortalLegs.legs(NETHER, new double[]{0, 64, 0}, goal, OVERWORLD, List.of(near, far), List.of());
        assertEquals(new Goal.Block(-10, 64, 100), legs.get(0).goal());
        // a goal near the first one's exit: the first
        legs = PortalLegs.legs(NETHER, new double[]{0, 64, 0}, new Goal.Block(30, 64, 10), OVERWORLD, List.of(near, far), List.of());
        assertEquals(new Goal.Block(2, 64, 0), legs.get(0).goal());
        // and a portal in the other dimension is no start
        Portal there = new Portal(OVERWORLD, -80, 64, 800);
        legs = PortalLegs.legs(NETHER, new double[]{0, 64, 0}, goal, OVERWORLD, List.of(there, near), List.of());
        assertEquals(new Goal.Block(2, 64, 0), legs.get(0).goal());
    }

    @Test
    void aLinkWinsOverTheLinkedCoordinates() {
        // b's linked coordinates are at the goal, but b is known to let out far away; a lets out near the goal
        Portal a = new Portal(OVERWORLD, 0, 64, 40), b = new Portal(OVERWORLD, 0, 64, 30);
        Portal bExit = new Portal(NETHER, 500, 64, 500);
        Goal goal = new Goal.Block(0, 64, 4);
        List<Link> links = List.of(new Link(b, bExit), new Link(bExit, b));
        List<Leg> legs = PortalLegs.legs(OVERWORLD, new double[]{0, 64, 30}, goal, NETHER, List.of(a, b, bExit), links);
        assertEquals(new Goal.Block(0, 64, 40), legs.get(0).goal());
        // where no link is known, a known portal within the search square of the linked spot is the exit, not the
        // spot itself: x links to (0, 64, 3), the goal, but the game would send you out of g, 22 blocks off it; y links
        // to (0, 64, 5), out of g's square, 2 off
        Portal x = new Portal(OVERWORLD, 0, 64, 30), y = new Portal(OVERWORLD, 0, 64, 40), g = new Portal(NETHER, 16, 64, -13);
        legs = PortalLegs.legs(OVERWORLD, new double[]{0, 64, 30}, new Goal.Block(0, 64, 3), NETHER, List.of(x, y, g), List.of());
        assertEquals(new Goal.Block(0, 64, 40), legs.get(0).goal());
    }

    @Test
    void sameDimensionIsOneLeg() {
        Goal goal = new Goal.Block(5, 6, 7);
        assertEquals(List.of(new Leg(NETHER, goal, false)),
                PortalLegs.legs(NETHER, new double[]{0, 64, 0}, goal, NETHER, List.of(new Portal(NETHER, 1, 1, 1)), List.of()));
    }

    @Test
    void noPortalKnownGivesNone() {
        assertEquals(List.of(), PortalLegs.legs(OVERWORLD, new double[]{0, 64, 0}, new Goal.Block(5, 6, 7), NETHER,
                List.of(new Portal(NETHER, 1, 1, 1)), List.of()));
    }

    @Test
    void theEndIsRefused() {
        assertFalse(PortalLegs.linkable(OVERWORLD, END));
        assertFalse(PortalLegs.linkable(END, NETHER));
        assertFalse(PortalLegs.linkable(NETHER, NETHER));
        assertTrue(PortalLegs.linkable(NETHER, OVERWORLD));
        assertEquals(List.of(), PortalLegs.legs(OVERWORLD, new double[]{0, 64, 0}, new Goal.Block(5, 6, 7), END,
                List.of(new Portal(OVERWORLD, 1, 1, 1)), List.of()));
    }
}
