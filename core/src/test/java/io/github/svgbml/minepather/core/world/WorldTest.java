package io.github.svgbml.minepather.core.world;

import io.github.svgbml.minepather.core.physics.Box;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** World's storage: whole sections stored at once, and the section versions that say when one changed. */
class WorldTest {
    private static final String[] SPECS = {"stone", "oak_fence", "stone_slab[type=bottom]", "water", "ladder[facing=north]",
            "bamboo", "air"};

    /** The section (1, 4, -1) filled at random, in slot order: (y & 15) << 8 | (z & 15) << 4 | (x & 15). */
    private static BlockState[] randomSection(Random r) {
        BlockState[] parsed = new BlockState[SPECS.length];
        for (int k = 0; k < SPECS.length; k++) parsed[k] = BlockState.parse(SPECS[k]);
        BlockState[] out = new BlockState[4096];
        for (int i = 0; i < 4096; i++) {
            int k = r.nextInt(SPECS.length + 3);
            out[i] = k < SPECS.length ? parsed[k] : null; // some null air, some named air
        }
        return out;
    }

    /** A ring of blocks round the section (1, 4, -1), set per block. */
    private static World ring(Random r) {
        World w = new World();
        for (int x = 15; x <= 32; x++)
            for (int y = 63; y <= 80; y++)
                for (int z = -17; z <= 0; z++) {
                    boolean inside = x >= 16 && x <= 31 && y >= 64 && y <= 79 && z >= -16 && z <= -1;
                    if (!inside && r.nextInt(3) == 0) w.set(x, y, z, SPECS[r.nextInt(SPECS.length - 1)]);
                }
        return w;
    }

    @Test
    void putSectionAnswersLikeSetPerBlock() {
        Random r = new Random(5);
        BlockState[] sec = randomSection(r);
        World perBlock = ring(new Random(9)), whole = ring(new Random(9));
        // shapes cached first, so the stored section must clear them too
        Box probe = new Box(15, 63, -17, 33, 81, 1);
        perBlock.collisionBoxes(probe, null);
        whole.collisionBoxes(probe, null);
        for (int i = 0; i < 4096; i++) perBlock.set(16 + (i & 15), 64 + (i >> 8), -16 + (i >> 4 & 15), sec[i]);
        int v = whole.version();
        whole.putSection(1, 4, -1, sec);
        assertEquals(v + 1, whole.version());

        assertEquals(perBlock.size(), whole.size());
        assertArrayEquals(perBlock.bounds(), whole.bounds());
        for (int x = 14; x <= 33; x++)
            for (int y = 62; y <= 81; y++)
                for (int z = -18; z <= 1; z++) {
                    assertEquals(perBlock.get(x, y, z), whole.get(x, y, z), x + " " + y + " " + z);
                    assertEquals(perBlock.fluidHeight(x, y, z, "water"), whole.fluidHeight(x, y, z, "water"));
                }
        Random q = new Random(11);
        for (int k = 0; k < 500; k++) {
            double x = 14 + q.nextDouble() * 20, y = 62 + q.nextDouble() * 20, z = -18 + q.nextDouble() * 20;
            double wd = q.nextDouble() * 1.5 + 0.01, h = q.nextDouble() * 2.5 + 0.01;
            Box b = new Box(x - wd, y, z - wd, x + wd, y + h, z + wd);
            assertEquals(perBlock.collisionBoxes(b, null), whole.collisionBoxes(b, null), b.toString());
        }
    }

    @Test
    void putSectionReplacesASection() {
        World w = new World().fill(0, 0, 0, 3, 3, 3, "stone").fill(20, 0, 0, 20, 0, 0, "stone");
        assertEquals(65, w.size());
        BlockState[] some = new BlockState[4096];
        some[0] = new BlockState("dirt");
        some[1] = new BlockState("air");
        some[4095] = new BlockState("dirt");
        w.putSection(0, 0, 0, some);
        assertEquals(3, w.size());
        assertEquals(new BlockState("dirt"), w.get(0, 0, 0));
        assertEquals(null, w.get(1, 0, 0));
        assertEquals(new BlockState("dirt"), w.get(15, 15, 15));
        assertArrayEquals(new int[]{0, 0, 0, 20, 15, 15}, w.bounds());

        some[4095] = new BlockState("stone");
        assertEquals(new BlockState("dirt"), w.get(15, 15, 15), "the array is copied");

        w.putSection(0, 0, 0, new BlockState[4096]);
        assertEquals(1, w.size());
        w.putSection(1, 0, 0, new BlockState[4096]);
        assertEquals(0, w.size());
        assertEquals(null, w.bounds());

        assertThrows(IllegalArgumentException.class, () -> w.putSection(0, 0, 0, new BlockState[4095]));
    }

    @Test
    void sectionVersionFollowsEdits() {
        World w = new World().fill(0, 0, 0, 40, 0, 0, "stone");
        long a = w.sectionVersion(0, 0, 0), b = w.sectionVersion(1, 0, 0), c = w.sectionVersion(2, 0, 0);
        assertNotEquals(0, a);
        w.set(17, 0, 0, "dirt");
        assertEquals(a, w.sectionVersion(0, 0, 0));
        assertNotEquals(b, w.sectionVersion(1, 0, 0));
        assertEquals(c, w.sectionVersion(2, 0, 0));
        assertEquals(w.version(), w.sectionVersion(1, 0, 0));

        BlockState[] s = new BlockState[4096];
        Arrays.fill(s, new BlockState("stone"));
        w.putSection(2, 0, 0, s);
        assertEquals(w.version(), w.sectionVersion(2, 0, 0));
        assertNotEquals(c, w.sectionVersion(2, 0, 0));

        assertEquals(0, w.sectionVersion(5, 5, 5));
        assertEquals(0, w.sectionVersion(0, 1, 0));
    }

    /** A random button, plate or area in a 40 x 10 x 40 patch, some picking you only near their command block. */
    private static Trigger randomTrigger(Random r) {
        int x = r.nextInt(40), y = r.nextInt(10), z = r.nextInt(40);
        List<Trigger.Zone> where = r.nextInt(3) > 0 ? List.of()
                : List.of(new Trigger.Zone(x + 0.5, y + 0.5, z + 0.5, 0, 1 + r.nextInt(3), null));
        List<Trigger.Effect> fx = List.of(new Trigger.Effect("speed", 1, 40));
        return switch (r.nextInt(3)) {
            case 0 -> new Trigger(x, y, z, x, y, z, null, null, fx, where, false);
            case 1 -> new Trigger(x - 2, y - 1, z - 2, x + 2, y + 1, z + 2, new int[]{x, y, z}, null, fx, where, false);
            default -> new Trigger(x, y, z, x + r.nextInt(12), y + r.nextInt(4), z + r.nextInt(12), null, null, fx, where, true);
        };
    }

    // the list scans the index replaces, as PlayerSim and World had them

    private static Trigger scanTriggerAt(World w, int x, int y, int z) {
        for (Trigger t : w.triggers) if (!t.area() && t.contains(x, y, z)) return t;
        return null;
    }

    private static Trigger scanButton(World w, double x, double y, double z, Box b) {
        int bx = (int) Math.floor(x), by = (int) Math.floor(y), bz = (int) Math.floor(z);
        for (Trigger t : w.triggers)
            if (t.button() != null && t.contains(bx, by, bz) && t.picks(x, y, z, b)) return t;
        return null;
    }

    private static Trigger scanPlate(World w, double x, double y, double z, Box b) {
        int bx = (int) Math.floor(x), by = (int) Math.floor(y), bz = (int) Math.floor(z);
        for (Trigger t : w.triggers)
            if (t.button() == null && (t.area() ? t.contains(bx, by, bz) : t.touches(b)) && t.picks(x, y, z, b)) return t;
        return null;
    }

    @Test
    void triggerIndexMatchesTheListScan() {
        Random r = new Random(3);
        World w = new World();
        for (int k = 0; k < 200; k++) w.triggers.add(randomTrigger(r));
        for (int k = 0; k < 10_000; k++) {
            if (k % 1000 == 999) w.triggers.add(randomTrigger(r)); // an added trigger shows up
            if (k == 5000) w.triggers.set(7, randomTrigger(r)); // and a replaced one
            double x = r.nextDouble() * 46 - 3, y = r.nextDouble() * 14 - 2, z = r.nextDouble() * 46 - 3;
            if (r.nextInt(4) == 0) { // on block edges
                x = Math.floor(x) + (r.nextBoolean() ? 0.3 : 0.7);
                y = Math.floor(y) + (r.nextBoolean() ? 0 : 0.25);
            }
            Box b = new Box(x - 0.3, y, z - 0.3, x + 0.3, y + 1.8, z + 0.3);
            int bx = (int) Math.floor(x), by = (int) Math.floor(y), bz = (int) Math.floor(z);
            assertSame(scanTriggerAt(w, bx, by, bz), w.triggerAt(bx, by, bz));
            assertSame(scanButton(w, x, y, z, b), w.buttonAt(x, y, z, b));
            assertSame(scanPlate(w, x, y, z, b), w.touchedPlate(x, y, z, b));
        }
        w.triggers.clear();
        assertSame(null, w.triggerAt(5, 5, 5));
    }

    @Test
    void setClearsOnlyNearbyShapes() {
        World w = new World().fill(0, 0, 0, 70, 0, 20, "stone").set(15, 1, 5, "oak_fence").set(60, 1, 5, "oak_fence");
        Box near = new Box(13, 1, 3, 19, 3, 8), far = new Box(58, 1, 3, 62, 3, 8);
        w.collisionBoxes(near, null);
        w.collisionBoxes(far, null);
        assertTrue(w.shapesCachedAt(3, 0, 0));
        // a fence across the section border from the first: both now reach toward each other
        w.set(16, 1, 5, "oak_fence");
        World fresh = new World().fill(0, 0, 0, 70, 0, 20, "stone").set(15, 1, 5, "oak_fence").set(60, 1, 5, "oak_fence")
                .set(16, 1, 5, "oak_fence");
        assertEquals(fresh.collisionBoxes(near, null), w.collisionBoxes(near, null));
        assertTrue(w.shapesCachedAt(3, 0, 0), "a far section keeps its shapes");
        assertEquals(fresh.collisionBoxes(far, null), w.collisionBoxes(far, null));
        // and taken away again, from the other side of the border
        w.set(16, 1, 5, (BlockState) null);
        fresh.set(16, 1, 5, (BlockState) null);
        assertEquals(new World().fill(0, 0, 0, 70, 0, 20, "stone").set(15, 1, 5, "oak_fence").collisionBoxes(near, null),
                w.collisionBoxes(near, null));
        assertTrue(w.shapesCachedAt(3, 0, 0));
    }

    /**
     * Rain columns (Level.isRainingAt, as the client's snapshot sees it): rain falls on a column from a height up, none
     * by default; setting a column again moves its height; a change is an edit.
     */
    @Test
    void rainColumns() {
        World w = new World().fill(0, 0, 0, 3, 0, 3, "stone");
        assertTrue(!w.rainAt(2, 5, 3), "no rain by default");
        int v = w.version();
        w.rainFrom(2, 3, 5);
        assertNotEquals(v, w.version());
        assertTrue(w.rainAt(2, 5, 3));
        assertTrue(w.rainAt(2, 100, 3));
        assertTrue(!w.rainAt(2, 4, 3), "below where it falls from");
        assertTrue(!w.rainAt(3, 5, 3), "another column");
        w.rainFrom(2, 3, 1);
        assertTrue(w.rainAt(2, 1, 3));
    }

    /**
     * Many rain columns at once ({x, z, y} triples, as the client's snapshot hands them over): the same as one call
     * each, in one edit, and a column set before keeps its height unless it is among them.
     */
    @Test
    void rainColumnsAtOnce() {
        World one = new World().fill(0, 0, 0, 3, 0, 3, "stone");
        World many = new World().fill(0, 0, 0, 3, 0, 3, "stone");
        one.rainFrom(0, 0, 9);
        many.rainFrom(0, 0, 9);
        int[] cols = {1, 2, 4, -3, 7, 2, 1, 2, 3};
        for (int k = 0; k < cols.length; k += 3) one.rainFrom(cols[k], cols[k + 1], cols[k + 2]);
        int v = many.version();
        many.rainFrom(cols);
        assertNotEquals(v, many.version());
        for (int x = -4; x <= 2; x++)
            for (int z = -1; z <= 8; z++)
                for (int y = 0; y <= 10; y++) assertEquals(one.rainAt(x, y, z), many.rainAt(x, y, z), x + " " + y + " " + z);
        assertTrue(many.rainAt(1, 3, 2), "the last of a column's triples counts");
        assertTrue(!many.rainAt(1, 2, 2));
        v = many.version();
        many.rainFrom(new int[0]);
        assertEquals(v, many.version(), "no columns: no edit");
    }
}
