package io.github.svgbml.minepather.core.io;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Map notes: short texts pinned to blocks, kept per world and dimension ({@code world|dimension}, as #find's found
 * blocks are) in the config under {@code "notes"}: {@code {"<world|dimension>": [[x, y, z, "text"], …]}}. One note a
 * block; at most {@link #MAX} a place, the oldest goes first.
 * <p>
 * A file without the key reads as none; a place that isn't a list, or a note that isn't three numbers and a text, is
 * skipped and the rest still loads.
 */
public final class MapNotes {
    public static final int MAX_TEXT = 100, MAX = 500;

    public record Note(int x, int y, int z, String text) {
    }

    private final Map<String, List<Note>> places = new LinkedHashMap<>();

    private MapNotes() {
    }

    public static MapNotes read(JsonObject config) {
        MapNotes m = new MapNotes();
        JsonElement all = config.get("notes");
        if (all == null || !all.isJsonObject()) return m;
        for (Map.Entry<String, JsonElement> p : all.getAsJsonObject().entrySet()) {
            if (!p.getValue().isJsonArray()) continue;
            for (JsonElement e : p.getValue().getAsJsonArray()) {
                Note n = note(e);
                if (n != null) m.pin(p.getKey(), n.x(), n.y(), n.z(), n.text());
            }
        }
        return m;
    }

    private static Note note(JsonElement e) {
        if (!e.isJsonArray() || e.getAsJsonArray().size() != 4) return null;
        JsonArray a = e.getAsJsonArray();
        int[] xyz = new int[3];
        for (int i = 0; i < 3; i++) {
            JsonElement n = a.get(i);
            if (!n.isJsonPrimitive() || !n.getAsJsonPrimitive().isNumber()) return null;
            xyz[i] = n.getAsInt();
        }
        JsonElement t = a.get(3);
        if (!t.isJsonPrimitive() || !t.getAsJsonPrimitive().isString()) return null;
        return new Note(xyz[0], xyz[1], xyz[2], t.getAsString());
    }

    public void write(JsonObject config) {
        JsonObject all = new JsonObject();
        for (Map.Entry<String, List<Note>> p : places.entrySet()) {
            JsonArray list = new JsonArray();
            for (Note n : p.getValue()) {
                JsonArray a = new JsonArray();
                a.add(n.x());
                a.add(n.y());
                a.add(n.z());
                a.add(n.text());
                list.add(a);
            }
            all.add(p.getKey(), list);
        }
        config.add("notes", all);
    }

    /** Pins text to the block, in place of a note it had; the text is trimmed and cut to {@link #MAX_TEXT}. */
    public void pin(String place, int x, int y, int z, String text) {
        String t = text.trim();
        if (t.length() > MAX_TEXT) t = t.substring(0, MAX_TEXT).trim();
        List<Note> notes = places.computeIfAbsent(place, k -> new ArrayList<>());
        notes.removeIf(n -> n.x() == x && n.y() == y && n.z() == z);
        notes.add(new Note(x, y, z, t));
        while (notes.size() > MAX) notes.remove(0);
    }

    /** Forgets the block's note; false if it had none. */
    public boolean remove(String place, int x, int y, int z) {
        List<Note> notes = places.get(place);
        if (notes == null || !notes.removeIf(n -> n.x() == x && n.y() == y && n.z() == z)) return false;
        if (notes.isEmpty()) places.remove(place);
        return true;
    }

    /** The n notes of the place nearest (x, y, z) (to the block's middle), nearest first. */
    public List<Note> near(String place, double x, double y, double z, int n) {
        List<Note> notes = places.get(place);
        if (notes == null || n <= 0) return List.of();
        List<Note> out = new ArrayList<>(notes);
        out.sort(Comparator.comparingDouble(t -> dist2(t, x, y, z)));
        return out.size() > n ? new ArrayList<>(out.subList(0, n)) : out;
    }

    /** The squared distance from (x, y, z) to the middle of the note's block. */
    public static double dist2(Note t, double x, double y, double z) {
        double dx = t.x() + 0.5 - x, dy = t.y() + 0.5 - y, dz = t.z() + 0.5 - z;
        return dx * dx + dy * dy + dz * dz;
    }
}
