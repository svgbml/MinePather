package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.world.BlockState;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BuildTest {
    private static Build one(int x, int y, int z, String spec) {
        return new Build(List.of(new Build.Block(x, y, z, BlockState.parse(spec))), new double[]{0.5, 0, 0.5, 0}, new int[]{0, 0, 3});
    }

    @Test
    void turningFourTimesIsTheSame() {
        Build b = JumpCourse.station("neo-1");
        Build t = b.turned(4);
        assertEquals(b.blocks().size(), t.blocks().size());
        for (int i = 0; i < b.blocks().size(); i++) {
            Build.Block x = b.blocks().get(i), y = t.blocks().get(i);
            assertEquals(List.of(x.x(), x.y(), x.z(), x.state().toString()), List.of(y.x(), y.y(), y.z(), y.state().toString()));
        }
        assertArrayEquals(b.goal(), t.goal());
        assertArrayEquals(b.start(), b.turned(1).turned(3).start(), 1e-9);
    }

    @Test
    void aQuarterTurnMovesXToZ() {
        Build.Block k = one(1, 0, 0, "stone").turned(1).blocks().get(0);
        assertEquals(List.of(0, 0, 1), List.of(k.x(), k.y(), k.z()));
        Build t = one(0, 0, 0, "stone").turned(1);
        assertArrayEquals(new int[]{-3, 0, 0}, t.goal());
        assertEquals(0.5, t.start()[0], 1e-9); // the start stays in the middle of its block
        assertEquals(0.5, t.start()[2], 1e-9);
        assertEquals(90, t.start()[3], 1e-9);  // facing south turns to facing west
    }

    @Test
    void facingTurnsWithIt() {
        assertEquals("east", one(0, 0, 0, "ladder[facing=north]").turned(1).blocks().get(0).state().props.get("facing"));
        assertEquals("z", one(0, 0, 0, "oak_log[axis=x]").turned(1).blocks().get(0).state().props.get("axis"));
        assertEquals("8", one(0, 0, 0, "skeleton_skull[rotation=4]").turned(1).blocks().get(0).state().props.get("rotation"));
    }

    @Test
    void connectionsTurn() {
        BlockState st = one(0, 0, 0, "oak_fence[north=true,east=false,south=false,west=true]").turned(1).blocks().get(0).state();
        assertEquals("true", st.props.get("east"));
        assertEquals("true", st.props.get("north"));
        assertEquals("false", st.props.get("south"));
        assertEquals("false", st.props.get("west"));
    }

    @Test
    void fullBlocksComeFirst() {
        Build b = new Build(List.of(new Build.Block(0, 1, 0, BlockState.parse("ladder[facing=north]")),
                new Build.Block(0, 1, 1, BlockState.parse("stone"))), new double[]{0.5, 0, 0.5, 0}, new int[]{0, 0, 0});
        List<String> lines = b.commands();
        assertEquals(List.of("setblock 0 1 1 minecraft:stone", "setblock 0 1 0 minecraft:ladder[facing=north]"), lines);
    }

    @Test
    void clearingSplitsBigBoxes() {
        Build b = new Build(List.of(new Build.Block(0, 0, 0, BlockState.parse("stone")), new Build.Block(99, 10, 99, BlockState.parse("stone"))),
                new double[]{0.5, 0, 0.5, 0}, new int[]{0, 0, 0});
        List<String> lines = b.clearing(3);
        long total = 0;
        for (String l : lines) {
            String[] t = l.split(" ");
            long v = (long) (Integer.parseInt(t[4]) - Integer.parseInt(t[1]) + 1) * (Integer.parseInt(t[5]) - Integer.parseInt(t[2]) + 1)
                    * (Integer.parseInt(t[6]) - Integer.parseInt(t[3]) + 1);
            assertTrue(v <= 32_768, l);
            assertTrue(l.endsWith("minecraft:air"));
            total += v;
        }
        assertEquals(100L * 14 * 100, total);
        assertEquals(List.of("fill 0 0 0 0 3 0 minecraft:air"), one(0, 0, 0, "stone").clearing(3));
    }
}
