package io.github.svgbml.minepather.core.plan;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.World;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A course pack: a parkour map a player saved (#course save), with a few marker blocks that say "this is that map", its
 * stages (each a start and a goal), the box the planner must stay inside and its fall rule. MinePather ships none: packs
 * live in {@code .minecraft/minepather/courses/}, one JSON file each.
 * <p>
 * The file: {@code {"format": "minepather-course", "version": 1, "id", "name", "ignoreFall", "area": [6 numbers],
 * "markers": [{x, y, z, block}], "stages": [{name, start: [x, y, z, yaw], goal: [x, y, z], maxFallDamage}]}}. A pack
 * from a newer MinePather is refused; fields left out read with defaults (see {@link #read}). Only Gson 2.8.0 calls.
 *
 * @param markers block name (without "minecraft:") at x y z; all must match
 * @param stages  in route order; the first one's start is where the course begins
 * @param area    x1 y1 z1 x2 y2 z2: the planner never looks outside it, so it can't take a shortcut around the map
 */
public record KnownCourse(String id, String name, List<Marker> markers, List<Stage> stages, int[] area, boolean ignoreFall) {
    public static final String FORMAT = "minepather-course";
    public static final int VERSION = 1, MAX_MARKERS = 16;
    /** How far #course save's markers may be from where the course starts, across: their chunks load on joining. */
    public static final int MARKER_REACH = 48;

    public KnownCourse {
        markers = List.copyOf(markers);
        stages = List.copyOf(stages);
        area = area.clone();
    }

    public record Marker(int x, int y, int z, String block) {
    }

    /**
     * One stage: from {@code start} (x, y, z, yaw) to the goal block.
     *
     * @param maxFallDamage the fall damage a jump of this stage may take (0: none)
     */
    public record Stage(String name, double[] start, Goal.Block goal, int maxFallDamage) {
        public Stage {
            start = start.length == 4 ? start.clone() : new double[]{start[0], start[1], start[2], 0};
        }

        @Override
        public double[] start() {
            return start.clone();
        }

        /** The block the start's feet are in. */
        public Goal.Block startBlock() {
            return new Goal.Block((int) Math.floor(start[0]), (int) Math.floor(start[1]), (int) Math.floor(start[2]));
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Stage s && name.equals(s.name) && Arrays.equals(start, s.start) && goal.equals(s.goal)
                    && maxFallDamage == s.maxFallDamage;
        }

        @Override
        public int hashCode() {
            return Objects.hash(name, Arrays.hashCode(start), goal, maxFallDamage);
        }

        @Override
        public String toString() {
            return "Stage[" + name + ", " + Arrays.toString(start) + " -> " + goal + ", " + maxFallDamage + "]";
        }
    }

    /** Block name at a position, "minecraft:" prefix allowed; null when that chunk isn't loaded. */
    public interface Blocks {
        String at(int x, int y, int z);
    }

    @Override
    public int[] area() {
        return area.clone();
    }

    /** The route: the block of stage 1's start, then every stage's goal. */
    public List<Goal> legs() {
        List<Goal> out = new ArrayList<>();
        out.add(stages.get(0).startBlock());
        for (Stage s : stages) out.add(s.goal());
        return out;
    }

    /** How many markers match; a marker in an unloaded chunk doesn't. */
    public int matches(Blocks w) {
        int n = 0;
        for (Marker m : markers) {
            String b = w.at(m.x(), m.y(), m.z());
            if (b != null && bare(b).equals(m.block())) n++;
        }
        return n;
    }

    /** Every marker matches; a pack without markers never does. */
    public boolean matchesAll(Blocks w) {
        return !markers.isEmpty() && matches(w) == markers.size();
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KnownCourse k && id.equals(k.id) && name.equals(k.name) && markers.equals(k.markers)
                && stages.equals(k.stages) && Arrays.equals(area, k.area) && ignoreFall == k.ignoreFall;
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, name, markers, stages, Arrays.hashCode(area), ignoreFall);
    }

    @Override
    public String toString() {
        return "KnownCourse[" + id + ", " + name + ", " + markers + ", " + stages + ", " + Arrays.toString(area) + ", "
                + ignoreFall + "]";
    }

    private static String bare(String block) {
        return block.startsWith("minecraft:") ? block.substring(10) : block;
    }

    // --- the file ---

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /**
     * Reads a pack file. Left out: {@code id} is {@code fallbackId} (the file's name), {@code name} the id, a stage's
     * name "stage N", its {@code maxFallDamage} 0, a start's yaw 0, {@code ignoreFall} false, and the {@code area} the box
     * round every stage start and goal, grown 8 to the sides and down and 16 up.
     *
     * @throws IOException with the reason, for a file that isn't a pack, a pack from a newer MinePather, no stages, a
     *                     stage without a start (3 or 4 numbers) or goal (3), an area that isn't 6 numbers, or more than
     *                     {@link #MAX_MARKERS} markers
     */
    public static KnownCourse read(Reader in, String fallbackId) throws IOException {
        JsonElement root;
        try {
            root = GSON.fromJson(in, JsonElement.class);
        } catch (JsonParseException e) {
            throw new IOException("not a course pack (" + e.getMessage() + ")");
        }
        if (root == null || !root.isJsonObject()) throw new IOException("not a course pack");
        JsonObject o = root.getAsJsonObject();
        if (!FORMAT.equals(string(o, "format"))) throw new IOException("not a course pack (no \"format\": \"" + FORMAT + "\")");
        JsonElement v = o.get("version");
        if (v != null && isNumber(v) && v.getAsInt() > VERSION) throw new IOException("made by a newer MinePather");
        String id = string(o, "id");
        if (id == null || id.isBlank()) id = fallbackId;
        String name = string(o, "name");
        if (name == null || name.isBlank()) name = id;
        JsonElement f = o.get("ignoreFall");
        boolean ignoreFall = f != null && f.isJsonPrimitive() && f.getAsJsonPrimitive().isBoolean() && f.getAsBoolean();

        List<Marker> markers = new ArrayList<>();
        JsonElement ms = o.get("markers");
        if (ms != null && ms.isJsonArray()) {
            if (ms.getAsJsonArray().size() > MAX_MARKERS) throw new IOException("more than " + MAX_MARKERS + " markers");
            for (JsonElement e : ms.getAsJsonArray()) {
                if (!e.isJsonObject()) throw new IOException("a marker isn't {x, y, z, block}");
                JsonObject m = e.getAsJsonObject();
                String block = string(m, "block");
                if (block == null || !isNumber(m.get("x")) || !isNumber(m.get("y")) || !isNumber(m.get("z")))
                    throw new IOException("a marker isn't {x, y, z, block}");
                markers.add(new Marker(m.get("x").getAsInt(), m.get("y").getAsInt(), m.get("z").getAsInt(), bare(block)));
            }
        }

        List<Stage> stages = new ArrayList<>();
        JsonElement ss = o.get("stages");
        if (ss == null || !ss.isJsonArray() || ss.getAsJsonArray().size() == 0) throw new IOException("no stages");
        int n = 0;
        for (JsonElement e : ss.getAsJsonArray()) {
            n++;
            if (!e.isJsonObject()) throw new IOException("stage " + n + " isn't {name, start, goal}");
            JsonObject s = e.getAsJsonObject();
            double[] start = numbers(s.get("start"));
            if (start == null || start.length < 3 || start.length > 4) throw new IOException("stage " + n + " has no start (x, y, z, yaw)");
            double[] goal = numbers(s.get("goal"));
            if (goal == null || goal.length != 3) throw new IOException("stage " + n + " has no goal (x, y, z)");
            String sn = string(s, "name");
            JsonElement fd = s.get("maxFallDamage");
            int maxFall = isNumber(fd) ? Math.max(0, fd.getAsInt()) : 0;
            stages.add(new Stage(sn == null || sn.isBlank() ? "stage " + n : sn, start,
                    new Goal.Block((int) Math.floor(goal[0]), (int) Math.floor(goal[1]), (int) Math.floor(goal[2])), maxFall));
        }

        int[] area;
        JsonElement a = o.get("area");
        if (a == null) area = around(stages);
        else {
            double[] d = numbers(a);
            if (d == null || d.length != 6) throw new IOException("the area isn't 6 numbers");
            area = new int[]{(int) Math.floor(Math.min(d[0], d[3])), (int) Math.floor(Math.min(d[1], d[4])), (int) Math.floor(Math.min(d[2], d[5])),
                    (int) Math.floor(Math.max(d[0], d[3])), (int) Math.floor(Math.max(d[1], d[4])), (int) Math.floor(Math.max(d[2], d[5]))};
        }
        return new KnownCourse(id, name, markers, stages, area, ignoreFall);
    }

    /** The box round every stage start and goal, 8 to the sides and down, 16 up: #course save's area, and a pack's without one. */
    public static int[] around(List<Stage> stages) {
        int[] b = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (Stage s : stages) {
            grow(b, s.startBlock());
            grow(b, s.goal());
        }
        return new int[]{b[0] - 8, b[1] - 8, b[2] - 8, b[3] + 8, b[4] + 16, b[5] + 8};
    }

    private static void grow(int[] b, Goal.Block p) {
        b[0] = Math.min(b[0], p.x());
        b[1] = Math.min(b[1], p.y());
        b[2] = Math.min(b[2], p.z());
        b[3] = Math.max(b[3], p.x());
        b[4] = Math.max(b[4], p.y());
        b[5] = Math.max(b[5], p.z());
    }

    private static boolean isNumber(JsonElement e) {
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber();
    }

    private static String string(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? e.getAsString() : null;
    }

    private static double[] numbers(JsonElement e) {
        if (e == null || !e.isJsonArray()) return null;
        JsonArray a = e.getAsJsonArray();
        double[] out = new double[a.size()];
        for (int i = 0; i < out.length; i++) {
            if (!isNumber(a.get(i))) return null;
            out[i] = a.get(i).getAsDouble();
        }
        return out;
    }

    /** Writes the pack as pretty JSON: format, version, id, name, ignoreFall, area, markers, stages. */
    public void write(Writer out) throws IOException {
        JsonObject o = new JsonObject();
        o.addProperty("format", FORMAT);
        o.addProperty("version", VERSION);
        o.addProperty("id", id);
        o.addProperty("name", name);
        o.addProperty("ignoreFall", ignoreFall);
        JsonArray a = new JsonArray();
        for (int v : area) a.add(v);
        o.add("area", a);
        JsonArray ms = new JsonArray();
        for (Marker m : markers) {
            JsonObject j = new JsonObject();
            j.addProperty("x", m.x());
            j.addProperty("y", m.y());
            j.addProperty("z", m.z());
            j.addProperty("block", m.block());
            ms.add(j);
        }
        o.add("markers", ms);
        JsonArray ss = new JsonArray();
        for (Stage s : stages) {
            JsonObject j = new JsonObject();
            j.addProperty("name", s.name());
            JsonArray st = new JsonArray();
            for (double v : s.start) st.add(v);
            j.add("start", st);
            JsonArray g = new JsonArray();
            g.add(s.goal().x());
            g.add(s.goal().y());
            g.add(s.goal().z());
            j.add("goal", g);
            j.addProperty("maxFallDamage", s.maxFallDamage());
            ss.add(j);
        }
        o.add("stages", ss);
        try {
            GSON.toJson(o, out);
        } catch (com.google.gson.JsonIOException e) {
            throw new IOException(e.getMessage(), e);
        }
        out.flush();
    }

    // --- markers ---

    /**
     * Markers for a pack: the rarest block names in {@code area} (air, fluids and blocks without collision left out),
     * near the course's start so their chunks are loaded on joining. A name is counted over the whole area; only blocks
     * within {@link #MARKER_REACH} of {@code near} across can be picked. Rarest name first, then nearest to {@code near},
     * then the lowest x, y, z; one marker a name, {@code n} at most.
     */
    public static List<Marker> pickMarkers(World w, int[] area, double[] near, int n) {
        Map<String, Integer> count = new HashMap<>();
        Map<String, int[]> best = new HashMap<>();
        Comparator<int[]> closer = Comparator.<int[]>comparingDouble(p -> dist2(p, near))
                .thenComparingInt(p -> p[0]).thenComparingInt(p -> p[1]).thenComparingInt(p -> p[2]);
        for (int[] p : w.find(area, st -> !st.is(BlockState.AIR))) {
            BlockState st = w.get(p[0], p[1], p[2]);
            if (st == null || w.fluid(st) != null || w.shape(p[0], p[1], p[2], st, null).isEmpty()) continue;
            count.merge(st.name, 1, Integer::sum);
            double dx = p[0] + 0.5 - near[0], dz = p[2] + 0.5 - near[2];
            if (dx * dx + dz * dz > (double) MARKER_REACH * MARKER_REACH) continue;
            int[] was = best.get(st.name);
            if (was == null || closer.compare(p, was) < 0) best.put(st.name, p);
        }
        List<String> names = new ArrayList<>(best.keySet());
        names.sort(Comparator.<String>comparingInt(count::get).thenComparing((x, y) -> closer.compare(best.get(x), best.get(y))));
        List<Marker> out = new ArrayList<>();
        for (String s : names) {
            if (out.size() >= n) break;
            int[] p = best.get(s);
            out.add(new Marker(p[0], p[1], p[2], s));
        }
        return out;
    }

    private static double dist2(int[] p, double[] near) {
        double dx = p[0] + 0.5 - near[0], dy = p[1] + 0.5 - near[1], dz = p[2] + 0.5 - near[2];
        return dx * dx + dy * dy + dz * dz;
    }
}
