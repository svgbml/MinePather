package io.github.svgbml.minepather.core.io;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The parkour school's progress (#school), per world: the furthest lesson passed. Kept in the stats file under
 * {@code "school"}: {@code {world: lesson}}. Only Gson 2.8.0 calls.
 */
public final class SchoolProgress {
    public static final String KEY = "school";

    private final Map<String, Integer> worlds = new LinkedHashMap<>();

    /** The furthest lesson passed in the world; 0 when none. */
    public int lesson(String world) {
        return worlds.getOrDefault(world, 0);
    }

    public void passed(String world, int lesson) {
        worlds.merge(world, lesson, Math::max);
    }

    /** Under {@code "school"}; a value that isn't a whole number above 0 reads as none passed. */
    public static SchoolProgress read(JsonObject stats) {
        SchoolProgress s = new SchoolProgress();
        JsonElement all = stats.get(KEY);
        if (all == null || !all.isJsonObject()) return s;
        for (Map.Entry<String, JsonElement> w : all.getAsJsonObject().entrySet()) {
            JsonElement v = w.getValue();
            if (!v.isJsonPrimitive() || !v.getAsJsonPrimitive().isNumber()) continue;
            int n = v.getAsInt();
            if (n > 0) s.worlds.put(w.getKey(), n);
        }
        return s;
    }

    public void write(JsonObject stats) {
        JsonObject all = new JsonObject();
        for (Map.Entry<String, Integer> w : worlds.entrySet()) all.addProperty(w.getKey(), w.getValue());
        stats.add(KEY, all);
    }
}
