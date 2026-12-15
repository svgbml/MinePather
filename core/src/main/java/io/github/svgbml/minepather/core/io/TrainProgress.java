package io.github.svgbml.minepather.core.io;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The ground trainer's makes (#train), per world and lesson station: how many times each lesson's jump was made.
 * Kept in the stats file under {@code "train"}: {@code {world: {station: makes}}}, beside the school's
 * {@link SchoolProgress}, which it moves on ({@link #school}). Only Gson 2.8.0 calls.
 */
public final class TrainProgress {
    public static final String KEY = "train";

    private final Map<String, Map<String, Integer>> worlds = new LinkedHashMap<>();

    /** Makes of that station's jump in the world; 0 when none. */
    public int makes(String world, String station) {
        Map<String, Integer> w = worlds.get(world);
        return w == null ? 0 : w.getOrDefault(station, 0);
    }

    /** Whether that station's jump was made at least once in the world: the lesson passed in the trainer. */
    public boolean passed(String world, String station) {
        return makes(world, station) > 0;
    }

    public void made(String world, String station) {
        worlds.computeIfAbsent(world, k -> new LinkedHashMap<>()).merge(station, 1, Integer::sum);
    }

    /**
     * The school's furthest lesson passed ({@link SchoolProgress}, 1-based; {@code furthest} now) moved on over the
     * lessons after it made in the trainer, in order: a lesson made out of order counts once those before it are.
     * {@code stations} are the lessons' stations in order.
     */
    public int school(String world, int furthest, List<String> stations) {
        int n = furthest;
        while (n < stations.size() && passed(world, stations.get(n))) n++;
        return n;
    }

    /** Under {@code "train"}; a value that isn't a whole number above 0 reads as none made. */
    public static TrainProgress read(JsonObject stats) {
        TrainProgress t = new TrainProgress();
        JsonElement all = stats.get(KEY);
        if (all == null || !all.isJsonObject()) return t;
        for (Map.Entry<String, JsonElement> w : all.getAsJsonObject().entrySet()) {
            if (!w.getValue().isJsonObject()) continue;
            for (Map.Entry<String, JsonElement> s : w.getValue().getAsJsonObject().entrySet()) {
                JsonElement v = s.getValue();
                if (!v.isJsonPrimitive() || !v.getAsJsonPrimitive().isNumber()) continue;
                int n = v.getAsInt();
                if (n > 0) t.worlds.computeIfAbsent(w.getKey(), k -> new LinkedHashMap<>()).put(s.getKey(), n);
            }
        }
        return t;
    }

    /** Under {@code "train"}; a file that never had a make doesn't get the key. */
    public void write(JsonObject stats) {
        if (worlds.isEmpty() && !stats.has(KEY)) return;
        JsonObject all = new JsonObject();
        for (Map.Entry<String, Map<String, Integer>> w : worlds.entrySet()) {
            JsonObject o = new JsonObject();
            w.getValue().forEach(o::addProperty);
            all.add(w.getKey(), o);
        }
        stats.add(KEY, all);
    }
}
