package io.github.svgbml.minepather.core.io;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProfileTest {
    /** A config as phase 8 writes it: settings, the "hud" and "looks" objects, then the data. */
    private static JsonObject config(int difficulty) {
        JsonObject o = new JsonObject();
        o.addProperty("difficulty", difficulty);
        o.addProperty("ignoreFall", false);
        o.addProperty("fallDamage", 4);
        o.addProperty("minHealth", 6);
        o.addProperty("barriers", true);
        o.addProperty("exportRadius", 48);
        JsonObject hud = new JsonObject();
        hud.addProperty("health", true);
        hud.addProperty("timer", false);
        o.add("hud", hud);
        JsonObject looks = new JsonObject();
        looks.addProperty("line", "#7fd4ff");
        looks.addProperty("width", "2.5");
        o.add("looks", looks);
        JsonObject checkpoints = new JsonObject();
        JsonArray a = new JsonArray();
        JsonArray p = new JsonArray();
        p.add(1);
        p.add(64);
        p.add(-3);
        a.add(p);
        checkpoints.add("world:New World", a);
        o.add("checkpoints", checkpoints);
        o.add("found", new JsonObject());
        return o;
    }

    private static JsonObject withoutData(JsonObject o) {
        JsonObject out = JsonParser.parseString(o.toString()).getAsJsonObject();
        for (String k : SettingsMap.DATA) out.remove(k);
        return out;
    }

    @Test
    void roundTripsASettingsMap() {
        JsonObject o = config(5);
        SettingsMap s = SettingsMap.of(o);
        assertEquals(withoutData(o), s.toJson());
        assertEquals(8, s.size());
        assertTrue(s.has("hud"));

        Profiles ps = Profiles.read(new JsonObject());
        ps.save("parkour", s);
        JsonObject file = config(2);
        ps.write(file);
        Profiles back = Profiles.read(JsonParser.parseString(file.toString()).getAsJsonObject());
        assertEquals(s, back.get("parkour"));
        assertEquals(withoutData(o), back.get("parkour").toJson());
    }

    @Test
    void aProfileLeavesTheDataOut() {
        JsonObject o = config(5);
        Profiles ps = Profiles.read(new JsonObject());
        ps.save("a", SettingsMap.of(o));
        ps.link("world:x", "a");
        ps.enter("world:x", SettingsMap.of(o));
        JsonObject sets = new JsonObject();
        sets.add("world:x", new JsonObject());
        o.add("checkpointSets", sets);
        o.add("portals", new JsonObject());
        o.add("notes", new JsonObject());
        ps.write(o);
        assertTrue(o.has("profiles") && o.has("worldProfile") && o.has("profileBefore"));
        SettingsMap s = SettingsMap.of(o);
        for (String k : List.of("checkpoints", "found", "profiles", "worldProfile", "profileBefore", "checkpointSets", "portals", "notes"))
            assertFalse(s.has(k), k);
        assertTrue(s.has("difficulty"));
    }

    @Test
    void copiesAreDeep() {
        JsonObject o = config(5);
        SettingsMap s = SettingsMap.of(o);
        o.getAsJsonObject("hud").addProperty("health", false);
        o.addProperty("difficulty", 1);
        assertTrue(s.toJson().getAsJsonObject("hud").get("health").getAsBoolean());
        assertEquals(5, s.toJson().get("difficulty").getAsInt());
        JsonObject out = s.toJson();
        out.getAsJsonObject("looks").addProperty("line", "#000000");
        out.remove("barriers");
        assertEquals("#7fd4ff", s.toJson().getAsJsonObject("looks").get("line").getAsString());
        assertTrue(s.has("barriers"));
    }

    @Test
    void readsTheOldFormat() {
        Profiles none = Profiles.read(config(5));
        assertTrue(none.names().isEmpty());
        assertNull(none.linked("world:New World"));
        assertNull(none.enter("world:New World", SettingsMap.of(config(5))));

        JsonObject wrong = config(5);
        wrong.add("profiles", new JsonArray());
        wrong.addProperty("worldProfile", 3);
        wrong.addProperty("profileBefore", "yes");
        Profiles w = Profiles.read(wrong);
        assertTrue(w.names().isEmpty());
        assertNull(w.enter("world:a", SettingsMap.of(config(5))));

        JsonObject mixed = config(5);
        JsonObject profiles = new JsonObject();
        profiles.addProperty("broken", 7);
        profiles.add("good", withoutData(config(3)));
        mixed.add("profiles", profiles);
        JsonObject links = new JsonObject();
        links.addProperty("world:a", 9);
        links.add("world:b", new JsonObject());
        links.addProperty("world:c", "good");
        mixed.add("worldProfile", links);
        Profiles m = Profiles.read(mixed);
        assertEquals(List.of("good"), m.names());
        assertEquals(3, m.get("good").toJson().get("difficulty").getAsInt());
        assertNull(m.linked("world:a"));
        assertNull(m.linked("world:b"));
        assertEquals("good", m.linked("world:c"));
    }

    @Test
    void joiningAWorldWithAProfileLoadsIt() {
        Profiles ps = Profiles.read(new JsonObject());
        SettingsMap parkour = SettingsMap.of(config(6));
        ps.save("parkour", parkour);
        ps.link("world:a", "parkour");
        Profiles.Change c = ps.enter("world:a", SettingsMap.of(config(2)));
        assertNotNull(c);
        assertEquals(parkour, c.settings());
        assertEquals("parkour", c.profile());
        // a world without a profile, and nothing held: nothing changes
        Profiles fresh = Profiles.read(new JsonObject());
        fresh.save("parkour", parkour);
        assertNull(fresh.enter("world:b", SettingsMap.of(config(2))));
    }

    @Test
    void leavingItBringsBackTheSettingsBefore() {
        Profiles ps = Profiles.read(new JsonObject());
        ps.save("parkour", SettingsMap.of(config(6)));
        ps.link("world:a", "parkour");
        SettingsMap mine = SettingsMap.of(config(2));
        ps.enter("world:a", mine);
        Profiles.Change back = ps.enter("world:b", SettingsMap.of(config(6)));
        assertNotNull(back);
        assertEquals(mine, back.settings());
        assertNull(back.profile());
        assertNull(ps.enter("world:c", mine));
    }

    @Test
    void twoProfiledWorldsInARowKeepTheFirstBefore() {
        Profiles ps = Profiles.read(new JsonObject());
        ps.save("parkour", SettingsMap.of(config(6)));
        ps.save("survival", SettingsMap.of(config(1)));
        ps.link("world:a", "parkour");
        ps.link("server:b", "survival");
        SettingsMap mine = SettingsMap.of(config(3));
        ps.enter("world:a", mine);
        Profiles.Change c = ps.enter("server:b", SettingsMap.of(config(6)));
        assertEquals("survival", c.profile());
        assertEquals(SettingsMap.of(config(1)), c.settings());
        // entering the same world again takes no second "before"
        ps.enter("server:b", SettingsMap.of(config(1)));
        assertEquals(mine, ps.enter("world:c", SettingsMap.of(config(1))).settings());
    }

    @Test
    void beforeSurvivesARestart() {
        Profiles ps = Profiles.read(new JsonObject());
        ps.save("parkour", SettingsMap.of(config(6)));
        ps.link("world:a", "parkour");
        SettingsMap mine = SettingsMap.of(config(2));
        ps.enter("world:a", mine);
        JsonObject file = config(6);
        ps.write(file);
        Profiles after = Profiles.read(JsonParser.parseString(file.toString()).getAsJsonObject());
        Profiles.Change c = after.enter("world:b", SettingsMap.of(config(6)));
        assertNotNull(c);
        assertEquals(mine, c.settings());

        // nothing held: no "profileBefore" written
        JsonObject again = config(2);
        after.write(again);
        assertFalse(again.has("profileBefore"));
    }

    @Test
    void deletingAProfileUnlinksItsWorlds() {
        Profiles ps = Profiles.read(new JsonObject());
        ps.save("parkour", SettingsMap.of(config(6)));
        ps.save("other", SettingsMap.of(config(1)));
        ps.link("world:a", "parkour");
        ps.link("world:b", "PARKOUR");
        ps.link("world:c", "other");
        assertTrue(ps.delete("Parkour"));
        assertFalse(ps.delete("parkour"));
        assertNull(ps.linked("world:a"));
        assertNull(ps.linked("world:b"));
        assertEquals("other", ps.linked("world:c"));
        assertEquals(List.of("other"), ps.names());
        ps.link("world:c", null);
        assertNull(ps.linked("world:c"));
    }

    @Test
    void namesIgnoreCase() {
        Profiles ps = Profiles.read(new JsonObject());
        ps.save("Parkour", SettingsMap.of(config(6)));
        ps.save("beta", SettingsMap.of(config(2)));
        ps.save("Alpha", SettingsMap.of(config(2)));
        assertEquals(6, ps.get("parkour").toJson().get("difficulty").getAsInt());
        ps.save("PARKOUR", SettingsMap.of(config(1)));
        assertEquals(List.of("Alpha", "beta", "PARKOUR"), ps.names());
        assertEquals(1, ps.get("Parkour").toJson().get("difficulty").getAsInt());
        assertNull(ps.get("nope"));
    }
}
