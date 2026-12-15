package io.github.svgbml.minepather.core.lab;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * The stages of a real map, for {@code maps run}: a {@code <name>.stages.json} next to the map file it names. Each
 * stage is run like a station of the jump course.
 *
 * @param map    the map file, relative to the stages file's folder
 * @param stages the stages, in the order they are run
 */
public record MapStages(String format, int version, String map, List<Stage> stages) {
    public static final String FORMAT = "minepather-stages";
    public static final int VERSION = 1;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public MapStages(String map, List<Stage> stages) {
        this(FORMAT, VERSION, map, stages);
    }

    /**
     * One stage: from {@code start} (x, y, z and maybe yaw) to standing in block {@code goal}, planned inside
     * {@code area} (minX, minY, minZ, maxX, maxY, maxZ; null: the whole map), with up to {@code maxFallDamage} fall
     * damage per drop.
     */
    public record Stage(String name, double[] start, int[] goal, int[] area, int maxFallDamage) {}

    public void write(Path file) throws IOException {
        Path dir = file.toAbsolutePath().getParent();
        if (dir != null) Files.createDirectories(dir);
        try (Writer out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            GSON.toJson(this, out);
        }
    }

    /** Reads a stages file; a missing {@code stages} list reads as none, a stage without a start or goal fails. */
    public static MapStages read(Path file) throws IOException {
        MapStages m;
        try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            m = GSON.fromJson(in, MapStages.class);
        } catch (JsonParseException e) {
            throw new IOException("broken stages file " + file + ": " + e.getMessage(), e);
        }
        if (m == null || !FORMAT.equals(m.format)) throw new IOException("not a MinePather stages file: " + file);
        if (m.map == null) throw new IOException("broken stages file " + file + ": no map");
        if (m.stages == null) return new MapStages(m.format, m.version, m.map, List.of());
        for (Stage s : m.stages) {
            String bad = s == null ? "an empty stage"
                    : s.name == null ? "a stage without a name"
                    : s.start == null || s.start.length < 3 ? s.name + ": start needs x, y, z"
                    : s.goal == null || s.goal.length != 3 ? s.name + ": goal needs x, y, z"
                    : s.area != null && s.area.length != 6 ? s.name + ": area needs x1 y1 z1 x2 y2 z2" : null;
            if (bad != null) throw new IOException("broken stages file " + file + ": " + bad);
        }
        return m;
    }
}
