package io.github.svgbml.minepather.core;

import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.Blocks;
import io.github.svgbml.minepather.core.world.Shapes;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.util.List;

import static io.github.svgbml.minepather.core.physics.Box.px;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Collision shapes of the built-in block library against the 1.20.1 block code (Block.box values).
 * In-game the mod copies the game's own shapes; `/pk hitboxes` checks every state there.
 */
class ShapesTest {

    static void check(String spec, Box... expected) {
        BlockState st = BlockState.parse(spec);
        List<Box> got = Blocks.collision(new World(), 0, 0, 0, st, null);
        assertTrue(Shapes.same(got, List.of(expected)), spec + " was " + got);
    }

    @Test
    void comparesFilledSpaceNotBoxSplits() {
        assertTrue(Shapes.same(List.of(px(0, 0, 0, 16, 8, 16)), List.of(px(0, 0, 0, 8, 8, 16), px(8, 0, 0, 16, 8, 16))));
        assertFalse(Shapes.same(List.of(px(0, 0, 0, 16, 8, 16)), List.of(px(0, 0, 0, 16, 9, 16))));
        assertTrue(Shapes.same(List.of(), List.of()));
    }

    @Test
    void fullBlocksAndSlabs() {
        check("stone", Box.FULL);
        check("snow_block", Box.FULL);
        check("oak_leaves", Box.FULL);
        check("stone_slab[type=bottom]", px(0, 0, 0, 16, 8, 16));
        check("stone_slab[type=top]", px(0, 8, 0, 16, 16, 16));
        check("stone_slab[type=double]", Box.FULL);
    }

    @Test
    void snowLayers() {
        check("snow[layers=1]"); // one layer has no collision
        for (int n = 2; n <= 8; n++) check("snow[layers=" + n + "]", px(0, 0, 0, 16, (n - 1) * 2, 16));
    }

    @Test
    void stairs() {
        check("oak_stairs[facing=north,half=bottom,shape=straight]", px(0, 0, 0, 16, 8, 16), px(0, 8, 0, 16, 16, 8));
        check("oak_stairs[facing=north,half=top,shape=straight]", px(0, 8, 0, 16, 16, 16), px(0, 0, 0, 16, 8, 8));
        check("oak_stairs[facing=north,half=bottom,shape=outer_left]", px(0, 0, 0, 16, 8, 16), px(0, 8, 0, 8, 16, 8));
    }

    @Test
    void trapdoorsDoorsLadders() {
        check("oak_trapdoor[half=bottom,open=false]", px(0, 0, 0, 16, 3, 16));
        check("oak_trapdoor[half=top,open=false]", px(0, 13, 0, 16, 16, 16));
        check("oak_trapdoor[facing=north,open=true]", px(0, 0, 13, 16, 16, 16));
        check("oak_door[facing=north,open=false]", px(0, 0, 13, 16, 16, 16));
        check("oak_door[facing=north,open=true,hinge=left]", px(0, 0, 0, 3, 16, 16));
        check("oak_door[facing=north,open=true,hinge=right]", px(13, 0, 0, 16, 16, 16));
        check("ladder[facing=north]", px(0, 0, 13, 16, 16, 16));
        check("vine");
        check("cobweb");
    }

    @Test
    void thinBlocks() {
        check("glass_pane", px(7, 0, 7, 9, 16, 9));
        check("glass_pane[north=true,east=false,south=false,west=false]", px(7, 0, 0, 9, 16, 9));
        check("iron_bars[east=true,west=true,north=false,south=false]", px(0, 0, 7, 16, 16, 9));
        check("oak_fence", px(6, 0, 6, 10, 24, 10));
        check("chain[axis=y]", px(6.5, 0, 6.5, 9.5, 16, 9.5));
        check("end_rod[facing=up]", px(6, 0, 6, 10, 16, 10));
        check("lightning_rod[facing=up]", px(6, 0, 6, 10, 16, 10));
    }

    @Test
    void smallBlocks() {
        check("lantern[hanging=false]", px(5, 0, 5, 11, 7, 11), px(6, 7, 6, 10, 9, 10));
        check("lantern[hanging=true]", px(5, 1, 5, 11, 8, 11), px(6, 8, 6, 10, 10, 10));
        check("skeleton_skull", px(4, 0, 4, 12, 8, 12));
        check("player_head", px(4, 0, 4, 12, 8, 12));
        check("skeleton_wall_skull[facing=north]", px(4, 4, 8, 12, 12, 16));
        check("piglin_head", px(3, 0, 3, 13, 8, 13));
        check("flower_pot", px(5, 0, 5, 11, 6, 11));
        check("white_carpet", px(0, 0, 0, 16, 1, 16));
        check("candle[candles=1]", px(7, 0, 7, 9, 6, 9));
    }

    @Test
    void badSpecsFailWhenParsedNamingTheSpec() {
        for (String spec : new String[]{"stone[foo]", "stone[=x]", "stone[facing=north", "stone]", "[a=b]", "",
                "snow[layers=x]", "snow[layers=9]", "cake[bites=-1]", "composter[level=99999999999]"}) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> BlockState.parse(spec), spec);
            assertTrue(e.getMessage().contains("\"" + spec + "\""), e.getMessage());
        }
        assertEquals("8", BlockState.parse("snow[layers=8]").prop("layers", ""));
        assertEquals("stone", BlockState.parse(" stone[] ").name);
    }
}
