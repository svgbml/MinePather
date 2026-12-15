package io.github.svgbml.minepather.core.io;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Time trial records, per world ({@code world:<save>} or {@code server:<address>}) and course: the best time with its
 * splits and day, and the best of each stage of a course pack. Kept in the stats file under {@code "trials"}:
 * {@code {world: {course: {"best": ticks, "splits": [ticks], "date": "yyyy-MM-dd", "stages": [ticks or -1]}}}}.
 * <p>
 * A course key is {@code pack:<id>} for a whole course pack ({@link #pack}), {@code pack:<id>/<n>} for one stage of it
 * ({@link #stage}), or {@code hand:x,y,z>x,y,z} for a trial set by hand ({@link #hand}). A stage's best is kept under
 * the pack's key, whichever trial reached it.
 * <p>
 * A missing section, or an entry that isn't what it should be, reads as no record. Only Gson 2.8.0 calls.
 */
public final class TrialRecords {
    public static final String KEY = "trials";

    /** A best time: its ticks, the split of each checkpoint, and the day it was set ({@code yyyy-MM-dd}). */
    public record Best(int ticks, int[] splits, String date) {
        public Best {
            splits = splits.clone();
        }

        @Override
        public int[] splits() {
            return splits.clone();
        }
    }

    private static final class Entry {
        Best best;
        int[] stages = new int[0];
    }

    private final Map<String, Map<String, Entry>> worlds = new LinkedHashMap<>();

    public TrialRecords() {
    }

    public static String pack(String id) {
        return "pack:" + id;
    }

    public static String stage(String id, int stage) {
        return "pack:" + id + "/" + stage;
    }

    public static String hand(int[] start, int[] finish) {
        return "hand:" + start[0] + "," + start[1] + "," + start[2] + ">" + finish[0] + "," + finish[1] + "," + finish[2];
    }

    public static TrialRecords read(JsonObject stats) {
        TrialRecords r = new TrialRecords();
        JsonElement all = stats.get(KEY);
        if (all == null || !all.isJsonObject()) return r;
        for (Map.Entry<String, JsonElement> w : all.getAsJsonObject().entrySet()) {
            if (!w.getValue().isJsonObject()) continue;
            for (Map.Entry<String, JsonElement> c : w.getValue().getAsJsonObject().entrySet()) {
                if (!c.getValue().isJsonObject()) continue;
                JsonObject o = c.getValue().getAsJsonObject();
                Entry e = new Entry();
                int best = number(o.get("best"));
                if (best >= 0) {
                    int[] splits = numbers(o.get("splits"));
                    JsonElement d = o.get("date");
                    String date = d != null && d.isJsonPrimitive() && d.getAsJsonPrimitive().isString() ? d.getAsString() : "";
                    e.best = new Best(best, splits == null ? new int[0] : splits, date);
                }
                int[] stages = numbers(o.get("stages"));
                if (stages != null) e.stages = stages;
                if (e.best != null || stages != null) r.worlds.computeIfAbsent(w.getKey(), k -> new LinkedHashMap<>()).put(c.getKey(), e);
            }
        }
        return r;
    }

    /** A whole number at least 0, or -1. */
    private static int number(JsonElement e) {
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) return -1;
        return Math.max(-1, e.getAsInt());
    }

    private static int[] numbers(JsonElement e) {
        if (e == null || !e.isJsonArray()) return null;
        JsonArray a = e.getAsJsonArray();
        int[] out = new int[a.size()];
        for (int i = 0; i < out.length; i++) {
            JsonElement n = a.get(i);
            if (!n.isJsonPrimitive() || !n.getAsJsonPrimitive().isNumber()) return null;
            out[i] = Math.max(-1, n.getAsInt());
        }
        return out;
    }

    /** Writes the {@code "trials"} key; the other keys of {@code stats} stay as they are. */
    public void write(JsonObject stats) {
        JsonObject all = new JsonObject();
        for (Map.Entry<String, Map<String, Entry>> w : worlds.entrySet()) {
            JsonObject courses = new JsonObject();
            for (Map.Entry<String, Entry> c : w.getValue().entrySet()) {
                Entry e = c.getValue();
                JsonObject o = new JsonObject();
                if (e.best != null) {
                    o.addProperty("best", e.best.ticks());
                    JsonArray s = new JsonArray();
                    for (int t : e.best.splits) s.add(t);
                    o.add("splits", s);
                    o.addProperty("date", e.best.date());
                }
                if (e.stages.length > 0) {
                    JsonArray s = new JsonArray();
                    for (int t : e.stages) s.add(t);
                    o.add("stages", s);
                }
                courses.add(c.getKey(), o);
            }
            all.add(w.getKey(), courses);
        }
        stats.add(KEY, all);
    }

    /** The best time on the course in the world, or null. */
    public Best best(String world, String course) {
        Entry e = entry(world, course, false);
        return e == null ? null : e.best;
    }

    /** The courses with a record in the world, in the order they were first timed. */
    public List<String> courses(String world) {
        Map<String, Entry> m = worlds.get(world);
        return m == null ? List.of() : new ArrayList<>(m.keySet());
    }

    /** A finished run: true when it is a new best (strictly faster, or the first). */
    public boolean offer(String world, String course, int ticks, int[] splits, LocalDate day) {
        Entry e = entry(world, course, true);
        if (e.best != null && e.best.ticks() <= ticks) return false;
        e.best = new Best(ticks, splits, day.toString());
        return true;
    }

    /** Stage {@code stage} (1-based) reached in {@code ticks}; kept when it beats the stage's best. */
    public void offerStage(String world, String course, int stage, int ticks) {
        if (stage < 1 || ticks < 0) return;
        Entry e = entry(world, course, true);
        if (e.stages.length < stage) {
            int was = e.stages.length;
            e.stages = Arrays.copyOf(e.stages, stage);
            Arrays.fill(e.stages, was, stage, -1);
        }
        if (e.stages[stage - 1] < 0 || ticks < e.stages[stage - 1]) e.stages[stage - 1] = ticks;
    }

    /** Stage {@code stage}'s (1-based) best, or -1 when it isn't done. */
    public int stageBest(String world, String course, int stage) {
        Entry e = entry(world, course, false);
        return e == null || stage < 1 || stage > e.stages.length ? -1 : e.stages[stage - 1];
    }

    private Entry entry(String world, String course, boolean make) {
        Map<String, Entry> m = make ? worlds.computeIfAbsent(world, k -> new LinkedHashMap<>()) : worlds.get(world);
        if (m == null) return null;
        return make ? m.computeIfAbsent(course, k -> new Entry()) : m.get(course);
    }
}
