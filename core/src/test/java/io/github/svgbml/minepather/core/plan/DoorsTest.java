package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which doors, fence gates and hatches the route may open, with each of the three settings on and off. */
class DoorsTest {
    static final BlockState DOOR = BlockState.parse("oak_door[half=lower,open=false]");
    static final BlockState IRON_DOOR = BlockState.parse("iron_door[half=lower,open=false]");
    static final BlockState GATE = BlockState.parse("oak_fence_gate[open=false]");
    static final BlockState HATCH = BlockState.parse("spruce_trapdoor[half=top,open=false]");
    static final BlockState IRON_HATCH = BlockState.parse("iron_trapdoor[half=top,open=false]");
    static final BlockState LADDER = BlockState.parse("ladder[facing=north]");
    static final BlockState STONE = BlockState.parse("stone");

    static PlanSettings only(boolean doors, boolean gates, boolean trapdoors) {
        PlanSettings s = new PlanSettings();
        s.useDoors = doors;
        s.useGates = gates;
        s.useTrapdoors = trapdoors;
        return s;
    }

    /** A wooden door opens when doors are on, whatever the other two say. */
    @Test
    void doorOpensWithDoors() {
        assertTrue(Doors.openable(DOOR, STONE, only(true, false, false)));
    }

    /** A wooden door stays shut when doors are off, even with gates and hatches on. */
    @Test
    void doorShutWithoutDoors() {
        assertFalse(Doors.openable(DOOR, STONE, only(false, true, true)));
    }

    /** An iron door needs redstone: never opened, all settings on. */
    @Test
    void ironDoorNever() {
        assertFalse(Doors.openable(IRON_DOOR, STONE, only(true, true, true)));
    }

    /** A fence gate opens when gates are on, whatever the other two say. */
    @Test
    void gateOpensWithGates() {
        assertTrue(Doors.openable(GATE, STONE, only(false, true, false)));
    }

    /** A fence gate stays shut when gates are off. */
    @Test
    void gateShutWithoutGates() {
        assertFalse(Doors.openable(GATE, STONE, only(true, false, true)));
    }

    /** A trapdoor over a ladder (a hatch) opens when trapdoors are on. */
    @Test
    void hatchOpensWithTrapdoors() {
        assertTrue(Doors.openable(HATCH, LADDER, only(false, false, true)));
    }

    /** A hatch stays shut when trapdoors are off. */
    @Test
    void hatchShutWithoutTrapdoors() {
        assertFalse(Doors.openable(HATCH, LADDER, only(true, true, false)));
    }

    /** A trapdoor with no ladder under it is a floor or a ceiling, never opened. */
    @Test
    void trapdoorWithoutLadderNever() {
        assertFalse(Doors.openable(HATCH, STONE, only(true, true, true)));
        assertFalse(Doors.openable(HATCH, null, only(true, true, true)));
    }

    /** An iron trapdoor over a ladder needs redstone: never opened. */
    @Test
    void ironHatchNever() {
        assertFalse(Doors.openable(IRON_HATCH, LADDER, only(true, true, true)));
    }

    /** Other blocks and air are no doors. */
    @Test
    void otherBlocksNever() {
        assertFalse(Doors.openable(STONE, STONE, only(true, true, true)));
        assertFalse(Doors.openable(null, STONE, only(true, true, true)));
    }

    /** A door already open isn't closed, so nothing is left to open. */
    @Test
    void openDoorIsNotClosed() {
        World w = new World().set(0, 0, 0, "oak_door[half=lower,open=true]");
        assertFalse(Doors.closed(w, 0, 0, 0, only(true, true, true)));
        w.set(1, 0, 0, "oak_door[half=lower,open=false]");
        assertTrue(Doors.closed(w, 1, 0, 0, only(true, true, true)));
    }

    /** A path through a door finds it once, by its lower half, and opening it opens both halves. */
    @Test
    void aheadFindsTheDoorAndOpenOpensBothHalves() {
        World w = new World().fill(-2, -1, -2, 2, -1, 5, "stone")
                .set(0, 0, 2, "oak_door[half=lower,facing=north,open=false]")
                .set(0, 1, 2, "oak_door[half=upper,facing=north,open=false]");
        List<double[]> path = List.of(new double[]{0.5, 0, 0.5}, new double[]{0.5, 0, 1.5}, new double[]{0.5, 0, 2.5});
        List<int[]> found = Doors.ahead(w, path, 0, path.size(), 0.5, 0, 0.5, only(true, true, true));
        assertEquals(1, found.size());
        assertArrayEquals(new int[]{0, 0, 2}, found.get(0));
        assertTrue(Doors.ahead(w, path, 0, path.size(), 0.5, 0, 0.5, only(false, true, true)).isEmpty());
        Doors.open(w, found.get(0));
        assertEquals("true", w.get(0, 0, 2).prop("open", "false"));
        assertEquals("true", w.get(0, 1, 2).prop("open", "false"));
    }
}
