package io.github.svgbml.minepather.core.io;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Named settings profiles, the profile each world loads when joined, and the settings from before a world's profile
 * loaded. Kept in the config under {@code "profiles"} (name to settings), {@code "worldProfile"} (world to name) and
 * {@code "profileBefore"} (settings, only while a world's profile is loaded). Names match ignoring case.
 * <p>
 * A file without these keys (from before profiles) reads as none; an entry of the wrong kind is skipped.
 */
public final class Profiles {
    /** What to load on entering a world: a profile's settings, or (with {@code profile} null) the settings from before. */
    public record Change(SettingsMap settings, String profile) {}

    private final Map<String, SettingsMap> profiles = new LinkedHashMap<>();
    private final Map<String, String> links = new LinkedHashMap<>();
    private SettingsMap before;

    private Profiles() {
    }

    public static Profiles read(JsonObject config) {
        Profiles p = new Profiles();
        JsonObject ps = object(config, "profiles");
        if (ps != null)
            for (Map.Entry<String, JsonElement> e : ps.entrySet())
                if (e.getValue().isJsonObject()) p.save(e.getKey(), SettingsMap.of(e.getValue().getAsJsonObject()));
        JsonObject ls = object(config, "worldProfile");
        if (ls != null)
            for (Map.Entry<String, JsonElement> e : ls.entrySet())
                if (e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isString())
                    p.links.put(e.getKey(), e.getValue().getAsString());
        JsonObject b = object(config, "profileBefore");
        if (b != null) p.before = SettingsMap.of(b);
        return p;
    }

    private static JsonObject object(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }

    /** Adds the keys to {@code config}: {@code "profileBefore"} only while settings from before are held. */
    public void write(JsonObject config) {
        JsonObject ps = new JsonObject();
        for (Map.Entry<String, SettingsMap> e : profiles.entrySet()) ps.add(e.getKey(), e.getValue().toJson());
        config.add("profiles", ps);
        JsonObject ls = new JsonObject();
        for (Map.Entry<String, String> e : links.entrySet()) ls.addProperty(e.getKey(), e.getValue());
        config.add("worldProfile", ls);
        if (before != null) config.add("profileBefore", before.toJson());
        else config.remove("profileBefore");
    }

    /** The profile names, sorted ignoring case. */
    public List<String> names() {
        List<String> out = new ArrayList<>(profiles.keySet());
        out.sort(String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    /** The profile of that name, in any case; null if none. */
    public SettingsMap get(String name) {
        String k = key(name);
        return k == null ? null : profiles.get(k);
    }

    private String key(String name) {
        if (name == null) return null;
        for (String k : profiles.keySet()) if (k.equalsIgnoreCase(name)) return k;
        return null;
    }

    /** Saves a profile, replacing one of the same name in any case; the new spelling is kept. */
    public void save(String name, SettingsMap s) {
        String k = key(name);
        if (k != null) profiles.remove(k);
        profiles.put(name, s);
    }

    /** Forgets a profile, and unlinks every world linked to it. False if there was none. */
    public boolean delete(String name) {
        String k = key(name);
        if (k == null) return false;
        profiles.remove(k);
        links.values().removeIf(v -> v.equalsIgnoreCase(k));
        return true;
    }

    /** Links a world to a profile, which loads when the world is joined; a null name unlinks it. */
    public void link(String world, String name) {
        if (name == null) links.remove(world);
        else links.put(world, name);
    }

    /** The profile a world is linked to, or null. */
    public String linked(String world) {
        return links.get(world);
    }

    /**
     * What to load on entering {@code world}, with {@code now} the settings in use; null if nothing changes. A world
     * with a profile loads it, and the settings from before are held (once: a second profiled world keeps the first
     * "before"). A world without one brings back what was held.
     */
    public Change enter(String world, SettingsMap now) {
        String p = linked(world);
        SettingsMap s = get(p);
        if (s != null) {
            if (before == null) before = now;
            return new Change(s, key(p));
        }
        if (before != null) {
            Change c = new Change(before, null);
            before = null;
            return c;
        }
        return null;
    }
}
