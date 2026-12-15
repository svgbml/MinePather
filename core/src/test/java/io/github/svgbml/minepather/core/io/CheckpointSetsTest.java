package io.github.svgbml.minepather.core.io;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.svgbml.minepather.core.plan.Goal;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CheckpointSetsTest {
    private static final List<Goal.Block> COURSE = List.of(new Goal.Block(1, 64, -3), new Goal.Block(-20, 70, 5), new Goal.Block(0, 0, 0));

    @Test
    void saveThenLoad() {
        CheckpointSets s = CheckpointSets.read(new JsonObject());
        List<Goal.Block> points = new ArrayList<>(COURSE);
        s.save("world:a", "course1", points);
        points.clear();
        assertEquals(COURSE, s.load("world:a", "course1"));
        assertEquals(COURSE, s.load("world:a", "COURSE1"));
        s.load("world:a", "course1").clear();
        assertEquals(COURSE, s.load("world:a", "course1"));
        assertNull(s.load("world:a", "course2"));
    }

    @Test
    void savingAgainReplaces() {
        CheckpointSets s = CheckpointSets.read(new JsonObject());
        s.save("world:a", "course1", COURSE);
        s.save("world:a", "Course1", List.of(new Goal.Block(5, 5, 5)));
        assertEquals(List.of("Course1"), s.names("world:a"));
        assertEquals(List.of(new Goal.Block(5, 5, 5)), s.load("world:a", "course1"));
    }

    @Test
    void setsBelongToTheirWorld() {
        CheckpointSets s = CheckpointSets.read(new JsonObject());
        s.save("world:a", "b", COURSE);
        s.save("world:a", "A", COURSE);
        s.save("server:x", "c", COURSE.subList(0, 1));
        assertEquals(List.of("A", "b"), s.names("world:a"));
        assertEquals(List.of("c"), s.names("server:x"));
        assertTrue(s.names("world:other").isEmpty());
        assertNull(s.load("server:x", "b"));
    }

    @Test
    void deleteForgetsIt() {
        CheckpointSets s = CheckpointSets.read(new JsonObject());
        s.save("world:a", "one", COURSE);
        s.save("world:a", "two", COURSE);
        assertTrue(s.delete("world:a", "ONE"));
        assertFalse(s.delete("world:a", "one"));
        assertEquals(List.of("two"), s.names("world:a"));
        assertTrue(s.delete("world:a", "two"));
        JsonObject o = new JsonObject();
        s.write(o);
        assertFalse(o.getAsJsonObject("checkpointSets").has("world:a"));
    }

    @Test
    void moveUpAndDown() {
        List<String> l = new ArrayList<>(List.of("a", "b", "c"));
        CheckpointSets.move(l, 2, 0);
        assertEquals(List.of("c", "a", "b"), l);
        CheckpointSets.move(l, 0, 2);
        assertEquals(List.of("a", "b", "c"), l);
        CheckpointSets.move(l, 1, 1);
        assertEquals(List.of("a", "b", "c"), l);
        assertThrows(IndexOutOfBoundsException.class, () -> CheckpointSets.move(l, 3, 0));
        assertThrows(IndexOutOfBoundsException.class, () -> CheckpointSets.move(l, 0, 3));
        assertThrows(IndexOutOfBoundsException.class, () -> CheckpointSets.move(l, -1, 0));
        assertEquals(List.of("a", "b", "c"), l);
    }

    @Test
    void roundTripsThroughTheConfig() {
        CheckpointSets s = CheckpointSets.read(new JsonObject());
        s.save("world:a", "course1", COURSE);
        s.save("server:x", "c", COURSE.subList(1, 3));
        JsonObject o = new JsonObject();
        o.addProperty("difficulty", 3);
        s.write(o);
        assertEquals("[[1,64,-3],[-20,70,5],[0,0,0]]", o.getAsJsonObject("checkpointSets").getAsJsonObject("world:a").get("course1").toString());
        CheckpointSets back = CheckpointSets.read(JsonParser.parseString(o.toString()).getAsJsonObject());
        assertEquals(COURSE, back.load("world:a", "course1"));
        assertEquals(COURSE.subList(1, 3), back.load("server:x", "c"));
    }

    @Test
    void readsTheOldFormat() {
        JsonObject old = new JsonObject();
        old.addProperty("difficulty", 3);
        old.add("checkpoints", new JsonObject());
        assertTrue(CheckpointSets.read(old).names("world:a").isEmpty());

        JsonObject wrong = new JsonObject();
        wrong.add("checkpointSets", new JsonArray());
        assertTrue(CheckpointSets.read(wrong).names("world:a").isEmpty());

        JsonObject o = JsonParser.parseString("{\"checkpointSets\": {"
                + "\"world:a\": {\"good\": [[1, 2, 3], [4, 5], \"x\", [7, 8, 9]], \"object\": {\"x\": 1}, \"also\": [[0, 0, 0]]},"
                + "\"world:b\": 5}}").getAsJsonObject();
        CheckpointSets s = CheckpointSets.read(o);
        assertEquals(List.of("also", "good"), s.names("world:a"));
        assertEquals(List.of(new Goal.Block(1, 2, 3), new Goal.Block(7, 8, 9)), s.load("world:a", "good"));
        assertTrue(s.names("world:b").isEmpty());
    }
}
