package io.github.svgbml.minepather.core.world;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Each of BlockState's flags says what the string test the physics made before says. */
class BlockStateFlagsTest {
    /** The tests by name and properties, as PlayerSim, World and BlockState had them. */
    private static Map<Integer, Predicate<BlockState>> oldTests() {
        Map<Integer, Predicate<BlockState>> m = new LinkedHashMap<>();
        m.put(BlockState.AIR, s -> Blocks.AIR.contains(s.name));
        m.put(BlockState.FENCE, s -> Blocks.isFence(s.name));
        m.put(BlockState.WALL, s -> Blocks.isWall(s.name));
        m.put(BlockState.GATE, s -> Blocks.isGate(s.name));
        m.put(BlockState.BED, s -> Blocks.isBed(s.name));
        m.put(BlockState.SLIME, s -> s.name.equals("slime_block"));
        m.put(BlockState.HAY, s -> s.name.equals("hay_block"));
        m.put(BlockState.HONEY, s -> s.name.equals("honey_block"));
        m.put(BlockState.MAGMA, s -> s.name.equals("magma_block"));
        m.put(BlockState.LADDER, s -> s.name.equals("ladder"));
        m.put(BlockState.SCAFFOLDING, s -> s.name.equals("scaffolding"));
        m.put(BlockState.TRAPDOOR, s -> s.name.endsWith("_trapdoor"));
        m.put(BlockState.COBWEB, s -> s.name.equals("cobweb"));
        m.put(BlockState.BERRY_BUSH, s -> s.name.equals("sweet_berry_bush"));
        m.put(BlockState.POWDER_SNOW, s -> s.name.equals("powder_snow"));
        m.put(BlockState.CAMPFIRE, s -> s.name.endsWith("campfire"));
        m.put(BlockState.WATER_OR_BUBBLES, s -> s.name.equals("water") || s.name.equals("bubble_column"));
        m.put(BlockState.HAZARD_STEP, s -> Blocks.HAZARD_STEP.contains(s.name));
        m.put(BlockState.HAZARD_INSIDE, s -> Blocks.HAZARD_INSIDE.contains(s.name));
        m.put(BlockState.FLUID_WATER, s -> Blocks.WATER_BLOCKS.contains(s.name) || "true".equals(s.props.get("waterlogged")));
        m.put(BlockState.FLUID_LAVA, s -> !(Blocks.WATER_BLOCKS.contains(s.name) || "true".equals(s.props.get("waterlogged")))
                && s.name.equals("lava"));
        m.put(BlockState.ACTS_INSIDE, s -> Blocks.HAZARD_INSIDE.contains(s.name) || s.name.equals("cobweb")
                || s.name.equals("sweet_berry_bush") || s.name.equals("powder_snow") || s.name.equals("honey_block")
                || s.name.equals("bubble_column"));
        m.put(BlockState.BUBBLE, s -> s.name.equals("bubble_column"));
        m.put(BlockState.BUBBLE_DOWN, s -> s.name.equals("bubble_column") && !"false".equals(s.props.get("drag")));
        m.put(BlockState.CONTEXT_SHAPE, s -> Blocks.CONTEXT_SHAPES.contains(s.name));
        m.put(BlockState.CLIMBABLE, s -> Blocks.CLIMBABLE.contains(s.name));
        return m;
    }

    private static List<BlockState> states() {
        Set<String> names = new LinkedHashSet<>();
        names.addAll(Blocks.AIR);
        names.addAll(Blocks.CLIMBABLE);
        names.addAll(Blocks.WATER_BLOCKS);
        names.addAll(Blocks.HAZARD_INSIDE);
        names.addAll(Blocks.HAZARD_STEP);
        names.addAll(Blocks.CONTEXT_SHAPES);
        names.addAll(Blocks.FRICTION.keySet());
        names.addAll(Blocks.SPEED_FACTOR.keySet());
        names.addAll(Blocks.JUMP_FACTOR.keySet());
        names.addAll(List.of("oak_fence", "nether_brick_fence", "cobblestone_wall", "oak_fence_gate", "red_bed", "stone",
                "hay_block", "slime_block", "magma_block", "oak_trapdoor", "cobweb", "sweet_berry_bush", "lava", "fence",
                "campfire_like_thing", "minecraft:ladder", "oak_door", "oak_slab"));
        List<BlockState> out = new ArrayList<>();
        for (String n : names) out.add(new BlockState(n));
        out.add(BlockState.parse("oak_slab[type=bottom,waterlogged=true]"));
        out.add(BlockState.parse("oak_slab[type=bottom,waterlogged=false]"));
        out.add(BlockState.parse("lava[level=0]"));
        out.add(BlockState.parse("campfire[lit=false]"));
        out.add(BlockState.parse("oak_trapdoor[open=true,facing=north]"));
        out.add(BlockState.parse("bubble_column[drag=false]"));
        out.add(BlockState.parse("bubble_column[drag=true]"));
        return out;
    }

    @Test
    void eachFlagMatchesTheOldTest() {
        Map<Integer, Predicate<BlockState>> tests = oldTests();
        for (BlockState s : states())
            for (Map.Entry<Integer, Predicate<BlockState>> e : tests.entrySet())
                assertEquals(e.getValue().test(s), s.is(e.getKey()), s + ", flag " + Integer.numberOfTrailingZeros(e.getKey()));
    }

    @Test
    void theLazyAnswersReadTheFlags() {
        for (BlockState s : states()) {
            String fluid = Blocks.WATER_BLOCKS.contains(s.name) || "true".equals(s.props.get("waterlogged")) ? "water"
                    : s.name.equals("lava") ? "lava" : null;
            assertEquals(fluid, s.baseFluid(), s.toString());
            assertEquals(s.is(BlockState.ACTS_INSIDE), s.actsInside());
            assertEquals(s.is(BlockState.CONTEXT_SHAPE), s.contextShape());
            assertEquals(s.is(BlockState.CLIMBABLE), s.baseClimbable());
        }
    }
}
