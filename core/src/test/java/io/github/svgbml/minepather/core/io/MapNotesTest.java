package io.github.svgbml.minepather.core.io;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.svgbml.minepather.core.io.MapNotes.Note;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Notes pinned to blocks, per world and dimension. */
class MapNotesTest {
    private static final String OW = "world:a|minecraft:overworld", NETHER = "world:a|minecraft:the_nether";

    @Test
    void pinThenNear() {
        MapNotes m = MapNotes.read(new JsonObject());
        m.pin(OW, 12, 64, -3, "jump boost plate");
        m.pin(OW, 100, 64, 0, "far");
        m.pin(OW, 0, 64, 0, "here");
        assertEquals(List.of(new Note(0, 64, 0, "here"), new Note(12, 64, -3, "jump boost plate")), m.near(OW, 0.5, 64, 0.5, 2));
        assertEquals(3, m.near(OW, 0, 0, 0, 10).size());
        assertEquals(List.of(), m.near(OW, 0, 0, 0, 0));
    }

    @Test
    void aNewNoteReplacesTheBlocksOld() {
        MapNotes m = MapNotes.read(new JsonObject());
        m.pin(OW, 1, 2, 3, "old");
        m.pin(OW, 1, 2, 3, "new");
        assertEquals(List.of(new Note(1, 2, 3, "new")), m.near(OW, 0, 0, 0, 10));
    }

    @Test
    void removeForgetsIt() {
        MapNotes m = MapNotes.read(new JsonObject());
        m.pin(OW, 1, 2, 3, "a");
        assertFalse(m.remove(OW, 1, 2, 4));
        assertTrue(m.remove(OW, 1, 2, 3));
        assertEquals(List.of(), m.near(OW, 0, 0, 0, 10));
        assertFalse(m.remove(OW, 1, 2, 3));
        assertFalse(m.remove("world:none|x", 1, 2, 3));
    }

    @Test
    void notesBelongToTheirPlace() {
        MapNotes m = MapNotes.read(new JsonObject());
        m.pin(OW, 1, 2, 3, "overworld");
        m.pin(NETHER, 1, 2, 3, "nether");
        assertEquals(List.of(new Note(1, 2, 3, "overworld")), m.near(OW, 0, 0, 0, 10));
        assertEquals(List.of(new Note(1, 2, 3, "nether")), m.near(NETHER, 0, 0, 0, 10));
        assertEquals(List.of(), m.near("world:b|minecraft:overworld", 0, 0, 0, 10));
    }

    @Test
    void textIsCut() {
        MapNotes m = MapNotes.read(new JsonObject());
        m.pin(OW, 0, 0, 0, "   " + "x".repeat(150) + "  ");
        assertEquals(MapNotes.MAX_TEXT, m.near(OW, 0, 0, 0, 1).get(0).text().length());
        m.pin(OW, 1, 0, 0, "  spaced out  ");
        assertEquals("spaced out", m.near(OW, 1.5, 0.5, 0.5, 1).get(0).text());
        // a place keeps the MAX newest
        for (int i = 0; i < MapNotes.MAX + 5; i++) m.pin(NETHER, i, 0, 0, "n" + i);
        List<Note> all = m.near(NETHER, 0, 0, 0, 10_000);
        assertEquals(MapNotes.MAX, all.size());
        assertFalse(all.contains(new Note(0, 0, 0, "n0")));
    }

    @Test
    void roundTripsThroughTheConfig() {
        MapNotes m = MapNotes.read(new JsonObject());
        m.pin(OW, 12, 64, -3, "jump boost plate");
        m.pin(NETHER, -5, 30, 7, "fortress \"entrance\"");
        JsonObject o = new JsonObject();
        m.write(o);
        String text = o.toString();
        assertTrue(text.contains("\"notes\""), text);
        MapNotes r = MapNotes.read(JsonParser.parseString(text).getAsJsonObject());
        assertEquals(m.near(OW, 0, 0, 0, 10), r.near(OW, 0, 0, 0, 10));
        assertEquals(List.of(new Note(-5, 30, 7, "fortress \"entrance\"")), r.near(NETHER, 0, 0, 0, 10));
        JsonObject again = new JsonObject();
        r.write(again);
        assertEquals(text, again.toString());
    }

    @Test
    void readsTheOldFormat() {
        assertEquals(List.of(), MapNotes.read(new JsonObject()).near(OW, 0, 0, 0, 10));
        assertEquals(List.of(), MapNotes.read(JsonParser.parseString("{\"notes\": [1]}").getAsJsonObject()).near(OW, 0, 0, 0, 10));
        String text = "{\"notes\": {\"" + OW + "\": [[1, 2, 3, \"ok\"], [1, 2, \"two numbers\"], [4, 5, 6, 7], \"x\", [7, 8, 9, \"also ok\"]],"
                + " \"" + NETHER + "\": {\"not\": \"a list\"}}}";
        MapNotes m = MapNotes.read(JsonParser.parseString(text).getAsJsonObject());
        assertEquals(List.of(new Note(1, 2, 3, "ok"), new Note(7, 8, 9, "also ok")), m.near(OW, 0, 0, 0, 10));
        assertEquals(List.of(), m.near(NETHER, 0, 0, 0, 10));
    }
}
