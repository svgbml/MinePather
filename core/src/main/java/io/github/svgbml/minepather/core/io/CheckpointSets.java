package io.github.svgbml.minepather.core.io;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.svgbml.minepather.core.plan.Goal;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Named checkpoint lists, per world. Kept in the config under {@code "checkpointSets"}:
 * {@code {"<world>": {"<name>": [[x, y, z], …]}}}. Names match ignoring case.
 * <p>
 * A file without the key (from before checkpoint sets) reads as none; a set that isn't a list, or a point that isn't
 * three numbers, is skipped and the rest still loads.
 */
public final class CheckpointSets {
    private final Map<String, Map<String, List<Goal.Block>>> worlds = new LinkedHashMap<>();

    private CheckpointSets() {
    }

    public static CheckpointSets read(JsonObject config) {
        CheckpointSets s = new CheckpointSets();
        JsonElement all = config.get("checkpointSets");
        if (all == null || !all.isJsonObject()) return s;
        for (Map.Entry<String, JsonElement> w : all.getAsJsonObject().entrySet()) {
            if (!w.getValue().isJsonObject()) continue;
            for (Map.Entry<String, JsonElement> set : w.getValue().getAsJsonObject().entrySet()) {
                if (!set.getValue().isJsonArray()) continue;
                JsonArray a = set.getValue().getAsJsonArray();
                List<Goal.Block> points = new ArrayList<>();
                for (int i = 0; i < a.size(); i++) {
                    Goal.Block b = block(a.get(i));
                    if (b != null) points.add(b);
                }
                s.save(w.getKey(), set.getKey(), points);
            }
        }
        return s;
    }

    private static Goal.Block block(JsonElement e) {
        if (!e.isJsonArray()) return null;
        JsonArray p = e.getAsJsonArray();
        if (p.size() != 3) return null;
        int[] xyz = new int[3];
        for (int i = 0; i < 3; i++) {
            JsonElement n = p.get(i);
            if (!n.isJsonPrimitive() || !n.getAsJsonPrimitive().isNumber()) return null;
            xyz[i] = n.getAsInt();
        }
        return new Goal.Block(xyz[0], xyz[1], xyz[2]);
    }

    public void write(JsonObject config) {
        JsonObject all = new JsonObject();
        for (Map.Entry<String, Map<String, List<Goal.Block>>> w : worlds.entrySet()) {
            JsonObject sets = new JsonObject();
            for (Map.Entry<String, List<Goal.Block>> set : w.getValue().entrySet()) {
                JsonArray a = new JsonArray();
                for (Goal.Block b : set.getValue()) {
                    JsonArray p = new JsonArray();
                    p.add(b.x());
                    p.add(b.y());
                    p.add(b.z());
                    a.add(p);
                }
                sets.add(set.getKey(), a);
            }
            all.add(w.getKey(), sets);
        }
        config.add("checkpointSets", all);
    }

    /** The world's set names, sorted ignoring case. */
    public List<String> names(String world) {
        Map<String, List<Goal.Block>> sets = worlds.get(world);
        List<String> out = sets == null ? new ArrayList<>() : new ArrayList<>(sets.keySet());
        out.sort(String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    /** Saves a copy of {@code points}, replacing a set of the same name in any case; the new spelling is kept. */
    public void save(String world, String name, List<Goal.Block> points) {
        Map<String, List<Goal.Block>> sets = worlds.computeIfAbsent(world, k -> new LinkedHashMap<>());
        String k = key(sets, name);
        if (k != null) sets.remove(k);
        sets.put(name, new ArrayList<>(points));
    }

    /** A copy of the set of that name, in any case; null if none. */
    public List<Goal.Block> load(String world, String name) {
        Map<String, List<Goal.Block>> sets = worlds.get(world);
        String k = sets == null ? null : key(sets, name);
        return k == null ? null : new ArrayList<>(sets.get(k));
    }

    /** Forgets a set; a world left without sets is removed. False if there was none. */
    public boolean delete(String world, String name) {
        Map<String, List<Goal.Block>> sets = worlds.get(world);
        String k = sets == null ? null : key(sets, name);
        if (k == null) return false;
        sets.remove(k);
        if (sets.isEmpty()) worlds.remove(world);
        return true;
    }

    private static String key(Map<String, ?> m, String name) {
        for (String k : m.keySet()) if (k.equalsIgnoreCase(name)) return k;
        return null;
    }

    /** Moves the element at {@code from} to {@code to} (0-based); either out of range throws and changes nothing. */
    public static <T> void move(List<T> list, int from, int to) {
        Objects.checkIndex(from, list.size());
        Objects.checkIndex(to, list.size());
        list.add(to, list.remove(from));
    }
}
