package io.github.svgbml.minepather.core.io;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;

import java.util.List;
import java.util.Map;

/**
 * A deep copy of the settings part of {@code config/minepather.json}: every key but the saved data ({@link #DATA}).
 * Profiles keep these, so the copy owns its objects; the config's own objects change as the game runs.
 * <p>
 * Gson is the game's own at run time, 2.8.0 on 1.16.5, where {@code deepCopy} isn't public: so the copy is by hand,
 * with only 2.8.0 calls.
 */
public final class SettingsMap {
    /** Keys of the config that are never settings: the data kept per world, and the profiles themselves. */
    public static final List<String> DATA = List.of("checkpoints", "found", "profiles", "worldProfile", "profileBefore", "checkpointSets",
            "portals", "notes");

    private final JsonObject settings;
    private final String text;

    private SettingsMap(JsonObject settings) {
        this.settings = settings;
        this.text = settings.toString();
    }

    /** A deep copy of every key of {@code config} not in {@link #DATA}, in order. */
    public static SettingsMap of(JsonObject config) {
        JsonObject o = new JsonObject();
        for (Map.Entry<String, JsonElement> e : config.entrySet())
            if (!DATA.contains(e.getKey())) o.add(e.getKey(), copy(e.getValue()));
        return new SettingsMap(o);
    }

    /** A fresh deep copy, which the caller may change. */
    public JsonObject toJson() {
        return (JsonObject) copy(settings);
    }

    public boolean has(String key) {
        return settings.has(key);
    }

    public int size() {
        return settings.size();
    }

    static JsonElement copy(JsonElement e) {
        if (e == null || e.isJsonNull()) return JsonNull.INSTANCE;
        if (e.isJsonPrimitive()) return e; // immutable
        if (e.isJsonArray()) {
            JsonArray a = new JsonArray();
            JsonArray from = e.getAsJsonArray();
            for (int i = 0; i < from.size(); i++) a.add(copy(from.get(i)));
            return a;
        }
        JsonObject o = new JsonObject();
        for (Map.Entry<String, JsonElement> x : e.getAsJsonObject().entrySet()) o.add(x.getKey(), copy(x.getValue()));
        return o;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof SettingsMap s && s.text.equals(text);
    }

    @Override
    public int hashCode() {
        return text.hashCode();
    }

    @Override
    public String toString() {
        return text;
    }
}
