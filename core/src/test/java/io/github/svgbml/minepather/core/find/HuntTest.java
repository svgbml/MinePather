package io.github.svgbml.minepather.core.find;

import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class HuntTest {
    @Test
    void aNameMatchesItselfAndItsWallKind() {
        assertTrue(Hunt.matches("minecraft:player_head", "player_head"));
        assertTrue(Hunt.matches("minecraft:player_wall_head", "player_head"));
        assertTrue(Hunt.matches("minecraft:wall_torch", "minecraft:torch"));
        assertTrue(Hunt.matches("minecraft:oak_wall_sign", "OAK_SIGN"));
        assertFalse(Hunt.matches("minecraft:player_head", "player_wall_head"), "the wall kind doesn't find the floor kind");
        assertFalse(Hunt.matches("minecraft:redstone_torch", "torch"));
        assertFalse(Hunt.matches("minecraft:diamond_ore", "deepslate_diamond_ore"));
    }

    @Test
    void anEggTouchedOrCollectedNearbyCountsAsFound() {
        Hunt h = new Hunt();
        Set<Long> seen = Set.of(World.key(0, 64, 0), World.key(5, 64, 0), World.key(100, 64, 0));
        h.update(seen, k -> true, 0, 64, 0);
        assertEquals(3, h.total());
        assertEquals(0, h.found());
        assertTrue(h.touch(5, 64, 0));
        assertFalse(h.touch(5, 64, 0), "already found");
        assertFalse(h.touch(7, 64, 0), "not one of the hunt's");
        // the egg at 0 64 0 is taken away while the player stands by it; the far one is gone too, but not found
        h.update(Set.of(World.key(5, 64, 0)), k -> true, 1, 64, 1);
        assertEquals(2, h.found());
        assertEquals(0, h.left());
        assertTrue(h.isFound(0, 64, 0));
        assertFalse(h.isFound(100, 64, 0));
    }

    @Test
    void eggsInChunksNotLookedAtStay() {
        Hunt h = new Hunt();
        h.update(Set.of(World.key(0, 64, 0), World.key(500, 64, 0)), k -> true, 0, 64, 0);
        // the chunk at x 500 unloads: the next scan doesn't look there
        h.update(Set.of(World.key(0, 64, 0)), k -> World.keyX(k) < 100, 0, 64, 0);
        assertEquals(2, h.left());
        assertArrayEquals(new int[]{0, 64, 0}, h.nearest(10, 64, 0));
        assertArrayEquals(new int[]{500, 64, 0}, h.nearest(400, 64, 0));
        assertEquals(List.of(500, 0), h.nearest(400, 64, 0, 5).stream().map(p -> p[0]).toList());
    }

    @Test
    void theAreaKeepsTheHuntInside() {
        Hunt h = new Hunt();
        h.update(Set.of(World.key(0, 64, 0), World.key(50, 64, 0)), k -> true, 0, 64, 0);
        h.setArea(new int[]{10, 0, 10, -10, 100, -10});
        assertEquals(1, h.left());
        h.update(Set.of(World.key(0, 64, 0), World.key(50, 64, 0)), k -> true, 0, 64, 0);
        assertEquals(1, h.left(), "a block outside the box isn't taken in");
        h.setArea(null);
        h.update(Set.of(World.key(0, 64, 0), World.key(50, 64, 0)), k -> true, 0, 64, 0);
        assertEquals(2, h.left());
    }

    @Test
    void foundEggsFromAnEarlierSessionStayFound() {
        Hunt h = new Hunt();
        h.remember(List.of(World.key(1, 2, 3), World.key(70, 2, 3)));
        assertEquals(0, h.found(), "not counted before a scan sees them: they may be other blocks");
        h.update(Set.of(World.key(1, 2, 3), World.key(4, 5, 6)), k -> true, 0, 0, 0);
        assertEquals(1, h.found());
        assertEquals(1, h.left());
        assertEquals(3, h.allFound().size() + h.left(), "the remembered one far off is kept for saving");
        h.forgetFound();
        h.update(Set.of(World.key(1, 2, 3), World.key(4, 5, 6)), k -> true, 0, 0, 0);
        assertEquals(0, h.found());
        assertEquals(2, h.left());
    }

    /** #find this after #find player_head: the heads found in the first hunt still count in the second. */
    @Test
    void aNewHuntKeepsWhatWasFound() {
        Hunt h = new Hunt();
        h.update(Set.of(World.key(1, 2, 3), World.key(4, 5, 6)), k -> true, 50, 0, 0);
        h.touch(1, 2, 3);
        h.clear();
        assertEquals(0, h.total());
        h.update(Set.of(World.key(1, 2, 3), World.key(4, 5, 6)), k -> true, 50, 0, 0);
        assertEquals(1, h.found());
        assertEquals(1, h.left());
    }

    @Test
    void theSkinUrlIgnoresTheTimestamp() {
        String a = b64("{\"timestamp\":1,\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/abc\"}}}");
        String b = b64("{\"timestamp\":2,\"textures\":{\"SKIN\":{\"url\":\"https://textures.minecraft.net/texture/abc\"}}}");
        assertEquals(Hunt.skinUrl(a), Hunt.skinUrl(b));
        assertNotEquals(Hunt.skinUrl(a), Hunt.skinUrl(b64("{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/def\"}}}")));
        assertNull(Hunt.skinUrl("not base64 !"));
        assertNull(Hunt.skinUrl(b64("{}")));
    }

    @Test
    void clustersGroupBlocksThatSitTogether() {
        // a vein of 5 in a row, a pair 3 apart from each other, and one alone far off
        List<Long> keys = List.of(World.key(0, 10, 0), World.key(1, 10, 0), World.key(2, 11, 0), World.key(3, 11, 1),
                World.key(4, 11, 1), World.key(40, 10, 0), World.key(43, 10, 0), World.key(-60, 5, 9));
        var all = Hunt.clusters(keys, 1, 1);
        assertEquals(List.of(5, 1, 1, 1), all.stream().map(c -> c.count).toList());
        assertArrayEquals(new int[]{0, 10, 0, 4, 11, 1}, all.get(0).box);
        var wide = Hunt.clusters(keys, 3, 2);
        assertEquals(List.of(5, 2), wide.stream().map(c -> c.count).toList());
        assertArrayEquals(new int[]{41, 10, 0}, wide.get(1).centre());
    }

    @Test
    void compassWaysFollowTheGame() {
        assertEquals("N", Hunt.compass(0, 0, 0, -10));
        assertEquals("E", Hunt.compass(0, 0, 10, 0));
        assertEquals("SW", Hunt.compass(0, 0, -10, 10));
    }

    private static String b64(String s) {
        return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }
}
