package io.github.svgbml.minepather.core.io;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import java.io.IOException;

/**
 * The stats file, {@code config/minepather-stats.json}: records that grow with play (trial bests, and later run
 * statistics, the skill profile and the school's progress), kept apart from {@code minepather.json} so profiles never
 * carry them and an older mod that rewrites the config can't drop them.
 * <p>
 * {@code {"version": 1, "trials": …, "runs": …, "skills": …, "school": …}}. Each section's class reads and writes only
 * its own key, so keys this version doesn't know stay when the file is written back. Only Gson 2.8.0 calls.
 */
public final class StatsFile {
    public static final int VERSION = 1;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private StatsFile() {
    }

    /**
     * The file's object; no text (no file yet) or blank text is a new one with the version.
     *
     * @throws IOException for text that isn't a JSON object (the caller moves the file aside, never overwrites it)
     */
    public static JsonObject read(String text) throws IOException {
        if (text == null || text.isBlank()) {
            JsonObject o = new JsonObject();
            o.addProperty("version", VERSION);
            return o;
        }
        JsonElement e;
        try {
            e = GSON.fromJson(text, JsonElement.class);
        } catch (JsonParseException ex) {
            throw new IOException("not a stats file (" + ex.getMessage() + ")");
        }
        if (e == null || !e.isJsonObject()) throw new IOException("not a stats file (not a JSON object)");
        return e.getAsJsonObject();
    }

    /** Pretty JSON, with the version set (a newer file's version is kept). */
    public static String write(JsonObject o) {
        JsonElement v = o.get("version");
        int was = v != null && v.isJsonPrimitive() && v.getAsJsonPrimitive().isNumber() ? v.getAsInt() : 0;
        o.addProperty("version", Math.max(VERSION, was));
        return GSON.toJson(o);
    }
}
