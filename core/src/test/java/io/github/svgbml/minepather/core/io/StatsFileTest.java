package io.github.svgbml.minepather.core.io;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StatsFileTest {
    @Test
    void readsTheOldFormat() throws IOException {
        for (String text : new String[]{null, "", "  \n", "{}", "{\"version\": 1}", "{\"version\": 1, \"trials\": 5}",
                "{\"trials\": {\"world:a\": 3, \"world:b\": {\"c\": \"x\", \"d\": {\"best\": \"fast\"}}}}"}) {
            JsonObject o = StatsFile.read(text);
            TrialRecords r = TrialRecords.read(o);
            assertTrue(r.courses("world:a").isEmpty(), String.valueOf(text));
            assertNull(r.best("world:b", "c"), String.valueOf(text));
            assertNull(r.best("world:b", "d"), String.valueOf(text));
        }
        assertEquals(StatsFile.VERSION, StatsFile.read(null).get("version").getAsInt());
    }

    @Test
    void keepsKeysItDoesntKnow() throws IOException {
        JsonObject o = StatsFile.read("{\"version\": 1, \"school\": {\"lesson\": 4}, \"future\": [1, 2],"
                + " \"trials\": {\"world:a\": {\"pack:x\": {\"best\": 400, \"splits\": [100], \"date\": \"2026-12-01\", \"medal\": \"gold\"}}}}");
        TrialRecords r = TrialRecords.read(o);
        r.offer("world:a", "hand:1,2,3>4,5,6", 300, new int[]{150}, LocalDate.of(2026, 12, 2));
        r.write(o);
        JsonObject back = StatsFile.read(StatsFile.write(o));
        assertEquals(4, back.getAsJsonObject("school").get("lesson").getAsInt());
        assertEquals(2, back.getAsJsonArray("future").size());
        TrialRecords again = TrialRecords.read(back);
        assertEquals(400, again.best("world:a", "pack:x").ticks());
        assertEquals(300, again.best("world:a", "hand:1,2,3>4,5,6").ticks());
    }

    @Test
    void brokenTextThrows() {
        assertThrows(IOException.class, () -> StatsFile.read("{\"version\": 1, "));
        assertThrows(IOException.class, () -> StatsFile.read("[1, 2]"));
        assertThrows(IOException.class, () -> StatsFile.read("\"text\""));
    }

    @Test
    void roundTripsTrials() throws IOException {
        TrialRecords r = new TrialRecords();
        r.offer("world:a", "pack:steps", 900, new int[]{300, 620}, LocalDate.of(2026, 12, 14));
        r.offerStage("world:a", "pack:steps", 1, 300);
        r.offerStage("world:a", "pack:steps", 3, 280);
        r.offer("server:example.org", "hand:0,64,0>9,64,9", 120, new int[0], LocalDate.of(2026, 12, 13));
        JsonObject o = StatsFile.read(null);
        r.write(o);
        String text = StatsFile.write(o);
        TrialRecords back = TrialRecords.read(StatsFile.read(text));
        TrialRecords.Best b = back.best("world:a", "pack:steps");
        assertEquals(900, b.ticks());
        assertArrayEquals(new int[]{300, 620}, b.splits());
        assertEquals("2026-12-14", b.date());
        assertEquals(300, back.stageBest("world:a", "pack:steps", 1));
        assertEquals(-1, back.stageBest("world:a", "pack:steps", 2));
        assertEquals(280, back.stageBest("world:a", "pack:steps", 3));
        assertEquals(120, back.best("server:example.org", "hand:0,64,0>9,64,9").ticks());
        assertEquals(text, StatsFile.write(StatsFile.read(text)), "the same records write the same text");
    }
}
