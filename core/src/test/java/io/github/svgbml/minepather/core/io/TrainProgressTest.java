package io.github.svgbml.minepather.core.io;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrainProgressTest {
    @Test
    void makesAreKeptPerStationAndWorld() {
        TrainProgress t = new TrainProgress();
        assertEquals(0, t.makes("world:a", "4b"));
        t.made("world:a", "4b");
        t.made("world:a", "4b");
        t.made("world:a", "neo-1");
        t.made("server:b", "4b");
        assertEquals(2, t.makes("world:a", "4b"));
        assertTrue(t.passed("world:a", "neo-1"));
        assertFalse(t.passed("server:b", "neo-1"));
        JsonObject o = new JsonObject();
        o.addProperty("school", 3); // the other keys of the stats file stay as they are
        t.write(o);
        assertEquals(3, o.get("school").getAsInt());
        TrainProgress back = TrainProgress.read(o);
        assertEquals(2, back.makes("world:a", "4b"));
        assertEquals(1, back.makes("world:a", "neo-1"));
        assertEquals(1, back.makes("server:b", "4b"));
    }

    @Test
    void noMakesNoKey() {
        JsonObject o = new JsonObject();
        new TrainProgress().write(o);
        assertFalse(o.has("train"));
    }

    @Test
    void readsFilesWithoutIt() {
        assertEquals(0, TrainProgress.read(new JsonObject()).makes("world:a", "4b"));
        TrainProgress t = TrainProgress.read(JsonParser.parseString(
                "{\"train\": {\"world:a\": {\"4b\": 2, \"3b\": \"x\", \"2b\": -1}, \"world:b\": 7}}").getAsJsonObject());
        assertEquals(2, t.makes("world:a", "4b"));
        assertEquals(0, t.makes("world:a", "3b"));
        assertEquals(0, t.makes("world:a", "2b"));
        assertEquals(0, t.makes("world:b", "4b"));
        assertEquals(0, TrainProgress.read(JsonParser.parseString("{\"train\": []}").getAsJsonObject()).makes("world:a", "4b"));
    }

    @Test
    void theSchoolMovesOnOverLessonsMadeInOrder() {
        List<String> lessons = List.of("walk-1", "2b", "step-up", "3b", "2+1");
        TrainProgress t = new TrainProgress();
        t.made("w", "3b");
        // the school has passed 1; 2 and 3 not yet: making 3b alone doesn't skip them
        assertEquals(1, t.school("w", 1, lessons));
        t.made("w", "2b");
        assertEquals(2, t.school("w", 1, lessons));
        t.made("w", "step-up");
        assertEquals(4, t.school("w", 1, lessons), "2, 3 and then the 3b made before");
        assertEquals(4, t.school("w", 4, lessons));
        assertEquals(0, t.school("other", 0, lessons));
    }
}
