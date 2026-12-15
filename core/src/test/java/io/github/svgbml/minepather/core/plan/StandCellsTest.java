package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class StandCellsTest {
    /**
     * A bed is a floor that halves a fall (floor bit HALF), powder snow catches any (SOFT), and a stalagmite hurts
     * whatever the fall (left out like a hazard).
     */
    @Test
    void bedIsHalfAndDripstoneIsAHazard() {
        World w = new World().fill(0, 0, 0, 6, 0, 0, "stone").set(2, 1, 0, "red_bed[facing=south,part=foot]")
                .set(4, 1, 0, "powder_snow").set(6, 1, 0, "pointed_dripstone[vertical_direction=up,thickness=tip]");
        StandCells c = new StandCells(w, new int[]{0, 0, 0, 6, 4, 0}, true);
        int bed = c.slot(c.idx(2, 1, 0)), stone = c.slot(c.idx(0, 1, 0));
        assertEquals(GuideMap.HALF, c.floor[bed] & GuideMap.HALF);
        assertEquals(0, c.floor[stone] & GuideMap.HALF);
        // powder snow holds you only from a fall: its floor is the cell it fills, soft
        int snow = c.slot(c.idx(4, 1, 0));
        assertEquals(GuideMap.SOFT, c.floor[snow] & GuideMap.SOFT);
        assertEquals(GuideMap.NONE, c.kindAt(c.idx(6, 2, 0)));
        assertEquals(GuideMap.GROUND, c.kindAt(c.idx(5, 1, 0)));
    }

    /**
     * In leather boots a powder snow column is a climb (CLIMB in each block) with a floor on top; without them it is
     * still only a soft landing at its foot.
     */
    @Test
    void powderSnowInLeatherBoots() {
        World w = new World().fill(0, 0, 0, 2, 0, 0, "stone").fill(1, 1, 0, 1, 5, 0, "powder_snow");
        int[] box = {0, 0, 0, 2, 7, 0};
        StandCells boots = new StandCells(w, box, new StandCells.Rules(true, false, true, 0));
        for (int y = 1; y <= 5; y++) assertEquals(GuideMap.CLIMB, boots.kindAt(boots.idx(1, y, 0)), "y " + y);
        int top = boots.idx(1, 6, 0);
        assertEquals(GuideMap.GROUND, boots.kindAt(top));
        assertEquals(6f, boots.stand[boots.slot(top)]);
        StandCells bare = new StandCells(w, box, true);
        assertEquals(GuideMap.GROUND, bare.kindAt(bare.idx(1, 1, 0)));
        assertEquals(GuideMap.SOFT, bare.floor[bare.slot(bare.idx(1, 1, 0))] & GuideMap.SOFT);
        assertEquals(GuideMap.NONE, bare.kindAt(top));
    }

    /**
     * A floor beside a honey face that comes down to 3 or less over it is a HONEY_WALL cell (a slide down the face
     * ends there with no fall); a face that stops higher, or no face, isn't.
     */
    @Test
    void honeyWallCells() {
        World w = new World().fill(0, 0, 0, 4, 0, 0, "stone").fill(1, 4, 1, 1, 20, 1, "honey_block")
                .fill(3, 5, 1, 3, 20, 1, "honey_block");
        StandCells c = new StandCells(w, new int[]{0, 0, 0, 4, 21, 1}, true);
        assertEquals(GuideMap.HONEY_WALL, c.floor[c.slot(c.idx(1, 1, 0))] & GuideMap.HONEY_WALL);
        assertEquals(0, c.floor[c.slot(c.idx(3, 1, 0))] & GuideMap.HONEY_WALL);
        assertEquals(0, c.floor[c.slot(c.idx(0, 1, 0))] & GuideMap.HONEY_WALL);
    }

    /** A bubble column over soul sand is a climb up (LIFT); one over magma drags you to the floor: a hazard. */
    @Test
    void liftingColumnClimbsDraggingOneIsAHazard() {
        World w = new World().fill(0, 0, 0, 2, 0, 0, "stone").set(0, 0, 0, "soul_sand").set(2, 0, 0, "magma_block")
                .fill(0, 1, 0, 0, 4, 0, "bubble_column[drag=false]").fill(2, 1, 0, 2, 4, 0, "bubble_column[drag=true]");
        StandCells c = new StandCells(w, new int[]{0, 0, 0, 2, 5, 0}, true);
        for (int y = 1; y <= 4; y++) {
            int s = c.slot(c.idx(0, y, 0));
            assertEquals(GuideMap.CLIMB, c.kindAt(c.idx(0, y, 0)), "y " + y);
            assertEquals(GuideMap.LIFT, (byte) (c.floor[s] & GuideMap.LIFT), "y " + y);
            assertEquals(GuideMap.NONE, c.kindAt(c.idx(2, y, 0)), "y " + y);
        }
        StandCells open = new StandCells(w, new int[]{0, 0, 0, 2, 5, 0}, false);
        assertEquals(GuideMap.WATER, open.kindAt(open.idx(2, 3, 0)));
    }

    /**
     * Under a lid one block over the floor nobody walks (the step check wants room up to 1.5), but a swimmer's body,
     * 0.6 high, slides through; a lid half a block over the floor (a slab) stops that too.
     */
    @Test
    void swimmerSlidesUnderALowLid() {
        World w = new World().fill(0, -1, 0, 4, -1, 0, "stone").set(1, 1, 0, "stone").set(3, 0, 0, "stone_slab[type=top]");
        StandCells c = new StandCells(w, new int[]{0, -1, 0, 4, 3, 0}, true);
        assertFalse(c.stepClear(0, 0, 1, 0, 0));
        assertTrue(c.swimClear(0, 0, 1, 0, 0));
        assertFalse(c.swimClear(2, 0, 3, 0, 0));
    }

    /**
     * A floor with 0.6 to 1.5 of room over it is a crawl cell (floor bit CRAWL): only the swimming pose fits. With 1.5
     * a sneak fits, a plain stand cell; under 0.6 nobody gets in.
     */
    @Test
    void crawlCells() {
        World w = new World().fill(0, 0, 0, 6, 0, 0, "stone").set(0, 2, 0, "stone").set(2, 2, 0, "stone_slab[type=top]")
                .set(4, 1, 0, "stone_slab[type=top]").set(6, 3, 0, "stone");
        StandCells c = new StandCells(w, new int[]{0, 0, 0, 6, 4, 0}, true);
        int vent = c.slot(c.idx(0, 1, 0));
        assertEquals(GuideMap.GROUND, c.kindAt(c.idx(0, 1, 0)));
        assertEquals(GuideMap.CRAWL, c.floor[vent] & GuideMap.CRAWL);
        int sneak = c.slot(c.idx(2, 1, 0));
        assertEquals(GuideMap.GROUND, c.kindAt(c.idx(2, 1, 0)));
        assertEquals(0, c.floor[sneak] & GuideMap.CRAWL);
        assertEquals(GuideMap.NONE, c.kindAt(c.idx(4, 1, 0)));
        assertEquals(0, c.floor[c.slot(c.idx(6, 1, 0))] & GuideMap.CRAWL);
    }

    /**
     * A box as high as the game's (140 blocks) over one floor is nearly all air: what the stand cells and the guide map
     * keep must follow the cells one can stand in, and the columns, not the box.
     */
    @Test
    void memoryFollowsTheCellsNotTheBox() {
        World w = new World().fill(0, 0, 0, 255, 0, 255, "stone");
        GuideMap m = new GuideMap(w, new int[]{0, -69, 0, 255, 70, 255}, GuideParams.of(new Goal.Block(128, 1, 128), 3, Set.of()));
        int columns = m.sx * m.sz, limit = 4 * Math.max(m.standCells, columns);
        assertEquals(256 * 256, m.standCells);
        m.arrayLengths().forEach((name, length) -> assertTrue(length <= limit, name + " has " + length + " entries, over " + limit));
    }
}
