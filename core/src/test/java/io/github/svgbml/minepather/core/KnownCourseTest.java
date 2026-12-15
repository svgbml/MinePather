package io.github.svgbml.minepather.core;

import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.KnownCourse;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Course packs. The fixture is a made-up map for this test: no third-party map is ever committed (roadmap global
 * constraint), so the pack MinePather once knew by heart left the code.
 */
class KnownCourseTest {
    /** A made-up three-room map: three stages, six markers. */
    static final KnownCourse HOLLOW = new KnownCourse("lantern-hollow", "Lantern Hollow parkour",
            List.of(new KnownCourse.Marker(107, 65, 225, "iron_block"), new KnownCourse.Marker(107, 68, 206, "spruce_slab"),
                    new KnownCourse.Marker(100, 76, 200, "carved_pumpkin"), new KnownCourse.Marker(96, 68, 241, "soul_lantern"),
                    new KnownCourse.Marker(110, 65, 205, "oak_fence_gate"), new KnownCourse.Marker(105, 69, 218, "iron_trapdoor")),
            List.of(new KnownCourse.Stage("room 1", new double[]{100.5, 65, 200.5, 90}, new Goal.Block(105, 69, 218), 0),
                    new KnownCourse.Stage("room 2", new double[]{105.5, 69, 218.5, 0}, new Goal.Block(98, 72, 230), 0),
                    new KnownCourse.Stage("room 3", new double[]{98.5, 72, 230.5, 0}, new Goal.Block(102, 75, 200), 0)),
            new int[]{85, 60, 193, 120, 90, 250}, true);

    /** Blocks of the map at its markers, air everywhere else; `wrong` marker replaced by stone. */
    static KnownCourse.Blocks hollowExcept(int wrong) {
        return (x, y, z) -> {
            for (int k = 0; k < HOLLOW.markers().size(); k++) {
                KnownCourse.Marker m = HOLLOW.markers().get(k);
                if (m.x() == x && m.y() == y && m.z() == z) return k == wrong ? "minecraft:stone" : "minecraft:" + m.block();
            }
            return "minecraft:air";
        };
    }

    static KnownCourse read(String json) throws IOException {
        return KnownCourse.read(new StringReader(json), "fallback");
    }

    @Test
    void recognisesTheMapByItsMarkers() {
        assertEquals("lantern-hollow", HOLLOW.id());
        assertTrue(HOLLOW.matchesAll(hollowExcept(-1)));
    }

    @Test
    void oneWrongMarkerIsNotTheMap() {
        assertFalse(HOLLOW.matchesAll(hollowExcept(2)));
        assertEquals(HOLLOW.markers().size() - 1, HOLLOW.matches(hollowExcept(2)));
    }

    @Test
    void unloadedChunksDontMatch() {
        assertFalse(HOLLOW.matchesAll((x, y, z) -> null));
    }

    static final String PACK = """
            {
              "format": "minepather-course",
              "version": 1,
              "id": "frost",
              "name": "Frost Steps",
              "ignoreFall": true,
              "area": [0, 60, 0, 40, 90, 40],
              "markers": [
                {"x": 1, "y": 64, "z": 2, "block": "gold_block"},
                {"x": 3, "y": 65, "z": 4, "block": "minecraft:lantern"}
              ],
              "stages": [
                {"name": "the steps", "start": [0.5, 65, 0.5, 90], "goal": [10, 66, 10], "maxFallDamage": 3},
                {"name": "the roof", "start": [10.5, 66, 10.5, -45], "goal": [20, 70, 20]}
              ]
            }""";

    @Test
    void readsAPackFile() throws IOException {
        KnownCourse k = read(PACK);
        assertEquals("frost", k.id());
        assertEquals("Frost Steps", k.name());
        assertTrue(k.ignoreFall());
        assertArrayEquals(new int[]{0, 60, 0, 40, 90, 40}, k.area());
        assertEquals(List.of(new KnownCourse.Marker(1, 64, 2, "gold_block"), new KnownCourse.Marker(3, 65, 4, "lantern")), k.markers());
        assertEquals(2, k.stages().size());
        KnownCourse.Stage s = k.stages().get(0);
        assertEquals("the steps", s.name());
        assertArrayEquals(new double[]{0.5, 65, 0.5, 90}, s.start());
        assertEquals(new Goal.Block(10, 66, 10), s.goal());
        assertEquals(3, s.maxFallDamage());
        assertEquals("the roof", k.stages().get(1).name());
        assertArrayEquals(new double[]{10.5, 66, 10.5, -45}, k.stages().get(1).start());
        assertEquals(0, k.stages().get(1).maxFallDamage());
    }

    @Test
    void roundTrips() throws IOException {
        for (KnownCourse k : List.of(HOLLOW, read(PACK))) {
            StringWriter out = new StringWriter();
            k.write(out);
            String text = out.toString();
            assertTrue(text.indexOf("\"format\"") < text.indexOf("\"version\"") && text.indexOf("\"version\"") < text.indexOf("\"id\"")
                    && text.indexOf("\"markers\"") < text.indexOf("\"stages\""), text);
            KnownCourse back = read(text);
            assertEquals(k, back);
            assertEquals(k.hashCode(), back.hashCode());
        }
    }

    @Test
    void recognisesByMarkers() throws IOException {
        KnownCourse k = read(PACK);
        assertTrue(k.matchesAll((x, y, z) -> x == 1 && y == 64 && z == 2 ? "minecraft:gold_block"
                : x == 3 && y == 65 && z == 4 ? "lantern" : "stone"));
        assertFalse(k.matchesAll((x, y, z) -> x == 1 && y == 64 && z == 2 ? "minecraft:gold_block" : "stone"));
        assertFalse(k.matchesAll((x, y, z) -> x == 1 && y == 64 && z == 2 ? "minecraft:gold_block"
                : x == 3 && y == 65 && z == 4 ? null : "stone"));
    }

    @Test
    void noMarkersNeverMatch() throws IOException {
        KnownCourse k = read(PACK.replaceAll("(?s)\"markers\": \\[.*?],", "\"markers\": [],"));
        assertTrue(k.markers().isEmpty());
        assertFalse(k.matchesAll((x, y, z) -> "stone"));
    }

    @Test
    void readsTheOldFormat() throws IOException {
        KnownCourse k = read("""
                {"format": "minepather-course", "version": 1,
                 "stages": [{"start": [0.5, 65, 0.5], "goal": [10, 66, 10]}, {"start": [10.5, 66, 10.5], "goal": [20, 64, 30]}]}""");
        assertEquals("fallback", k.id());
        assertEquals("fallback", k.name());
        assertFalse(k.ignoreFall());
        assertTrue(k.markers().isEmpty());
        assertEquals("stage 1", k.stages().get(0).name());
        assertEquals("stage 2", k.stages().get(1).name());
        assertArrayEquals(new double[]{0.5, 65, 0.5, 0}, k.stages().get(0).start());
        // the box round the starts and goals (0..20, 64..66, 0..30), 8 to the sides and down, 16 up
        assertArrayEquals(new int[]{-8, 56, -8, 28, 82, 38}, k.area());
        assertEquals("fallback", read("{\"format\": \"minepather-course\", \"version\": 1, \"name\": \"Only a name\","
                + "\"stages\": [{\"start\": [0, 65, 0], \"goal\": [1, 65, 1]}]}").id());
    }

    @Test
    void rejectsANewerPack() {
        IOException e = assertThrows(IOException.class, () -> read(PACK.replace("\"version\": 1", "\"version\": 2")));
        assertTrue(e.getMessage().contains("made by a newer MinePather"), e.getMessage());
    }

    @Test
    void rejectsBrokenPacks() {
        String[][] cases = {
                {"not json at all", "not a course pack"},
                {"[1, 2]", "not a course pack"},
                {PACK.replace("minepather-course", "something-else"), "not a course pack"},
                {PACK.replaceAll("(?s)\"stages\": \\[.*]", "\"stages\": []"), "no stages"},
                {PACK.replace("\"start\": [0.5, 65, 0.5, 90], ", ""), "stage 1 has no start"},
                {PACK.replace("[0.5, 65, 0.5, 90]", "[0.5, 65]"), "stage 1 has no start"},
                {PACK.replace("\"goal\": [20, 70, 20]", "\"goal\": [20, 70]"), "stage 2 has no goal"},
                {PACK.replace("[0, 60, 0, 40, 90, 40]", "[0, 60, 0, 40, 90]"), "the area isn't 6 numbers"},
                {PACK.replace("{\"x\": 1, \"y\": 64, \"z\": 2, \"block\": \"gold_block\"}", markers(17)), "more than 16 markers"},
        };
        for (String[] c : cases) {
            IOException e = assertThrows(IOException.class, () -> read(c[0]), c[1]);
            assertTrue(e.getMessage().contains(c[1]), c[1] + " / " + e.getMessage());
        }
    }

    private static String markers(int n) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < n; i++) out.add("{\"x\": " + i + ", \"y\": 64, \"z\": 0, \"block\": \"stone\"}");
        return String.join(", ", out);
    }

    @Test
    void legsAreTheStartThenTheGoals() {
        assertEquals(List.of(new Goal.Block(100, 65, 200), new Goal.Block(105, 69, 218), new Goal.Block(98, 72, 230),
                new Goal.Block(102, 75, 200)), HOLLOW.legs());
    }

    @Test
    void picksRareBlocks() {
        World w = new World();
        w.fill(-70, 63, -10, 10, 63, 10, "stone");
        w.set(2, 64, 1, "gold_block");
        w.set(4, 64, -3, "oak_fence");
        w.set(-5, 64, 5, "lantern");
        w.set(6, 64, 6, "lantern");
        w.set(-3, 64, 0, "water");
        w.set(0, 64, 3, "torch");
        w.set(-60, 64, 0, "diamond_block");
        int[] area = {-70, 60, -10, 10, 70, 10};
        double[] near = {0.5, 64, 0.5};
        List<KnownCourse.Marker> m = KnownCourse.pickMarkers(w, area, near, 3);
        assertEquals(List.of(new KnownCourse.Marker(2, 64, 1, "gold_block"), new KnownCourse.Marker(4, 64, -3, "oak_fence"),
                new KnownCourse.Marker(-5, 64, 5, "lantern")), m);
        List<KnownCourse.Marker> six = KnownCourse.pickMarkers(w, area, near, 6);
        assertEquals(4, six.size(), six.toString()); // gold, fence, lantern, stone: one a name, no water, torch or diamond
        assertTrue(six.stream().noneMatch(k -> k.block().equals("diamond_block") || k.block().equals("water")
                || k.block().equals("torch")));
    }
}
