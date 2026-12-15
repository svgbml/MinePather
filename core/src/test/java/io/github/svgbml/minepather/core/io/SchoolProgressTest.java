package io.github.svgbml.minepather.core.io;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SchoolProgressTest {
    @Test
    void passedIsKeptPerWorld() {
        SchoolProgress s = new SchoolProgress();
        assertEquals(0, s.lesson("world:a"));
        s.passed("world:a", 3);
        s.passed("world:a", 2); // an earlier one again doesn't go back
        s.passed("server:b", 1);
        assertEquals(3, s.lesson("world:a"));
        assertEquals(1, s.lesson("server:b"));
        JsonObject o = new JsonObject();
        s.write(o);
        SchoolProgress back = SchoolProgress.read(o);
        assertEquals(3, back.lesson("world:a"));
        assertEquals(1, back.lesson("server:b"));
    }

    @Test
    void readsTheOldFormat() {
        assertEquals(0, SchoolProgress.read(new JsonObject()).lesson("world:a"));
        SchoolProgress s = SchoolProgress.read(JsonParser.parseString("{\"school\": {\"world:a\": 4, \"world:b\": \"x\", \"world:c\": -2}}").getAsJsonObject());
        assertEquals(4, s.lesson("world:a"));
        assertEquals(0, s.lesson("world:b"));
        assertEquals(0, s.lesson("world:c"));
        assertEquals(0, SchoolProgress.read(JsonParser.parseString("{\"school\": []}").getAsJsonObject()).lesson("world:a"));
    }
}
