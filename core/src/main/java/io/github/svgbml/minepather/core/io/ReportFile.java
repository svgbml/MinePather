package io.github.svgbml.minepather.core.io;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.Plan;
import io.github.svgbml.minepather.core.plan.PlanSettings;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * A goto or {@code #path} saved for the lab, what {@code #report} writes: the blocks around it, where it began, its
 * checkpoints and goal, the settings it planned with and a summary line of its last plans. {@code Lab --report}
 * plans it again. The JSON is built by hand, so it reads and writes the same with the old Gson of old Minecraft versions.
 */
public final class ReportFile {
    public static final String FORMAT = "minepather-report";
    /** 2: a goal other than a block is written as its text (Goal.parse); a block is [x, y, z] as in 1. */
    public static final int VERSION = 2;

    private static final Gson GSON = new GsonBuilder().create();

    private ReportFile() {}

    /**
     * One report.
     *
     * @param start     where the goto or path began: x, y, z, yaw
     * @param goals     the checkpoints in order, then the goal
     * @param settings  the plain planner settings (see {@link #settings})
     * @param lastPlans a summary of the last plans, oldest first
     * @param mc        the Minecraft version it was made in
     */
    public record Report(MapFile map, double[] start, List<Goal> goals, JsonObject settings, List<PlanLine> lastPlans, String mc) {}

    /**
     * A plan in one line: its status (the enum name and in words), length, whether it reaches the goal, nodes,
     * time, and where it ends (x, y, z, or null for an empty plan).
     */
    public record PlanLine(String status, String text, int ticks, boolean complete, int nodes, long millis, double[] end) {
        public static PlanLine of(Plan p) {
            List<double[]> pred = p.predicted();
            double[] end = pred == null || pred.isEmpty() ? null : pred.get(pred.size() - 1).clone();
            return new PlanLine(p.status().name(), p.text(), p.ticks(), p.complete(), p.nodesExpanded(), p.millis(), end);
        }

        // the end is an array: compare what it holds
        @Override
        public boolean equals(Object o) {
            return o instanceof PlanLine l && Objects.equals(status, l.status) && Objects.equals(text, l.text)
                    && ticks == l.ticks && complete == l.complete && nodes == l.nodes && millis == l.millis
                    && Arrays.equals(end, l.end);
        }

        @Override
        public int hashCode() {
            return Objects.hash(status, text, ticks, complete, nodes, millis) * 31 + Arrays.hashCode(end);
        }

        @Override
        public String toString() {
            return "PlanLine[" + status + ", " + text + ", " + ticks + " ticks, complete " + complete + ", " + nodes
                    + " nodes, " + millis + " ms, end " + Arrays.toString(end) + "]";
        }
    }

    /**
     * The settings' plain fields (numbers, booleans and text) by name. Not the memory, guide maps, rough map,
     * barriers or dead ends: those belong to one game, and the lab makes its own.
     */
    public static JsonObject settings(PlanSettings s) {
        JsonObject o = new JsonObject();
        for (Field f : plainFields()) {
            try {
                Object v = f.get(s);
                if (v instanceof Number n) o.addProperty(f.getName(), n);
                else if (v instanceof Boolean b) o.addProperty(f.getName(), b);
                else if (v != null) o.addProperty(f.getName(), v.toString());
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        return o;
    }

    /** Sets the plain fields named in {@code o}; keys it doesn't know, or with a value of the wrong kind, are skipped. */
    public static void apply(JsonObject o, PlanSettings s) {
        if (o == null) return;
        for (Field f : plainFields()) {
            JsonElement e = o.get(f.getName());
            if (e == null || !e.isJsonPrimitive()) continue;
            JsonPrimitive p = e.getAsJsonPrimitive();
            Class<?> t = f.getType();
            try {
                if (t == boolean.class || t == Boolean.class) {
                    if (p.isBoolean()) f.set(s, p.getAsBoolean());
                } else if (t == String.class) {
                    f.set(s, p.getAsString());
                } else if (p.isNumber()) {
                    if (t == int.class || t == Integer.class) f.set(s, p.getAsInt());
                    else if (t == long.class || t == Long.class) f.set(s, p.getAsLong());
                    else if (t == double.class || t == Double.class) f.set(s, p.getAsDouble());
                    else if (t == float.class || t == Float.class) f.set(s, p.getAsFloat());
                    else if (t == short.class || t == Short.class) f.set(s, p.getAsShort());
                    else if (t == byte.class || t == Byte.class) f.set(s, p.getAsByte());
                }
            } catch (IllegalAccessException | NumberFormatException x) {
                // a value the field can't take: keep the default
            }
        }
    }

    /** The public, non-static, non-transient fields of PlanSettings that hold a number, a boolean or text. */
    private static List<Field> plainFields() {
        List<Field> out = new ArrayList<>();
        for (Field f : PlanSettings.class.getFields()) {
            int m = f.getModifiers();
            if (Modifier.isStatic(m) || Modifier.isTransient(m) || Modifier.isFinal(m)) continue;
            Class<?> t = f.getType();
            if (t.isPrimitive() || t == String.class || t == Boolean.class || Number.class.isAssignableFrom(t)) out.add(f);
        }
        return out;
    }

    public static void write(Path file, Report r) throws IOException {
        JsonObject o = new JsonObject();
        o.addProperty("format", FORMAT);
        o.addProperty("version", VERSION);
        o.addProperty("mc", r.mc());
        o.add("start", numbers(r.start()));
        JsonArray goals = new JsonArray();
        for (Goal g : r.goals()) {
            if (!(g instanceof Goal.Block b)) {
                goals.add(g.toString());
                continue;
            }
            JsonArray a = new JsonArray();
            a.add(b.x());
            a.add(b.y());
            a.add(b.z());
            goals.add(a);
        }
        o.add("goals", goals);
        o.add("settings", r.settings() == null ? new JsonObject() : r.settings());
        JsonArray plans = new JsonArray();
        if (r.lastPlans() != null) {
            for (PlanLine p : r.lastPlans()) {
                JsonObject l = new JsonObject();
                l.addProperty("status", p.status());
                l.addProperty("text", p.text());
                l.addProperty("ticks", p.ticks());
                l.addProperty("complete", p.complete());
                l.addProperty("nodes", p.nodes());
                l.addProperty("millis", p.millis());
                if (p.end() != null) l.add("end", numbers(p.end()));
                plans.add(l);
            }
        }
        o.add("lastPlans", plans);
        o.add("map", GSON.toJsonTree(r.map()));
        Path dir = file.toAbsolutePath().getParent();
        if (dir != null) Files.createDirectories(dir);
        try (Writer out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            GSON.toJson(o, out);
        }
    }

    /** Reads a report; {@code settings}, {@code lastPlans} and {@code mc} may be missing (then empty, or the map's). */
    public static Report read(Path file) throws IOException {
        try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonObject o = GSON.fromJson(in, JsonObject.class);
            if (o == null || !o.has("format") || !FORMAT.equals(o.get("format").getAsString()))
                throw new IOException("not a MinePather report: " + file);
            if (!o.has("map") || !o.get("map").isJsonObject()) throw new IOException("broken report " + file + ": no map");
            MapFile map = GSON.fromJson(o.get("map"), MapFile.class);
            String bad = map == null || !"minepather-map".equals(map.format) ? "not a map" : map.validate();
            if (bad != null) throw new IOException("broken report " + file + ": " + bad);
            double[] start = doubles(o.get("start"));
            if (start == null || start.length < 3) throw new IOException("broken report " + file + ": start needs x, y, z");
            List<Goal> goals = new ArrayList<>();
            if (o.has("goals")) {
                for (JsonElement e : o.getAsJsonArray("goals")) {
                    if (e.isJsonPrimitive()) {
                        try {
                            goals.add(Goal.parse(e.getAsString()));
                        } catch (IllegalArgumentException x) {
                            throw new IOException("broken report " + file + ": " + x.getMessage());
                        }
                        continue;
                    }
                    double[] g = doubles(e);
                    if (g == null || g.length != 3) throw new IOException("broken report " + file + ": a goal needs x, y, z");
                    goals.add(new Goal.Block((int) g[0], (int) g[1], (int) g[2]));
                }
            }
            if (goals.isEmpty()) throw new IOException("broken report " + file + ": no goals");
            JsonObject settings = o.has("settings") && o.get("settings").isJsonObject() ? o.getAsJsonObject("settings") : new JsonObject();
            List<PlanLine> plans = new ArrayList<>();
            if (o.has("lastPlans") && o.get("lastPlans").isJsonArray()) {
                for (JsonElement e : o.getAsJsonArray("lastPlans")) {
                    JsonObject l = e.getAsJsonObject();
                    plans.add(new PlanLine(text(l, "status"), text(l, "text"), l.has("ticks") ? l.get("ticks").getAsInt() : 0,
                            l.has("complete") && l.get("complete").getAsBoolean(), l.has("nodes") ? l.get("nodes").getAsInt() : 0,
                            l.has("millis") ? l.get("millis").getAsLong() : 0, doubles(l.get("end"))));
                }
            }
            String mc = o.has("mc") && !o.get("mc").isJsonNull() ? o.get("mc").getAsString() : map.mc;
            return new Report(map, start, goals, settings, plans, mc);
        } catch (JsonParseException | IllegalStateException | UnsupportedOperationException | ClassCastException
                 | NumberFormatException e) {
            throw new IOException("broken report " + file + ": " + e.getMessage(), e);
        }
    }

    private static JsonArray numbers(double[] a) {
        JsonArray out = new JsonArray();
        for (double d : a) out.add(d);
        return out;
    }

    private static double[] doubles(JsonElement e) {
        if (e == null || !e.isJsonArray()) return null;
        JsonArray a = e.getAsJsonArray();
        double[] out = new double[a.size()];
        for (int i = 0; i < out.length; i++) out[i] = a.get(i).getAsDouble();
        return out;
    }

    private static String text(JsonObject o, String key) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : null;
    }
}
