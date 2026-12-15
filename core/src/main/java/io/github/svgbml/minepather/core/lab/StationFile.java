package io.github.svgbml.minepather.core.lab;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import io.github.svgbml.minepather.core.io.MapFile;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * A jump built in the game ({@code #station}), for the jump course: the blocks around it, where the player stood and
 * the goal. {@code course run} adds it as a station of its own (see {@link JumpCourse#addFromFile}).
 *
 * @param start         the player's feet and yaw: x, y, z, yaw
 * @param goal          the goal block: x, y, z
 * @param area          the planning area: minX, minY, minZ, maxX, maxY, maxZ
 * @param maxFallDamage fall damage allowed per jump
 * @param mc            the game version it was built in
 * @param player        what the player has besides where they stand ({@link PlayerSpec}, such as {@code food=6}); ""
 *                      for nothing. Optional in the file
 */
public record StationFile(String name, MapFile map, double[] start, int[] goal, int[] area, int maxFallDamage, String mc,
                          String player) {
    private static final Gson GSON = new GsonBuilder().create();

    /** A station whose player has nothing special. */
    public StationFile(String name, MapFile map, double[] start, int[] goal, int[] area, int maxFallDamage, String mc) {
        this(name, map, start, goal, area, maxFallDamage, mc, "");
    }

    /** The file's JSON: the fields in the order they are written; optional ones may be missing when read. */
    private static final class Json {
        String format;
        int version;
        String name, mc, player;
        Integer maxFallDamage;
        double[] start;
        int[] goal, area;
        MapFile map;
    }

    public void write(Path file) throws IOException {
        Json j = new Json();
        j.format = "minepather-station";
        j.version = 1;
        j.name = name;
        j.mc = mc;
        j.maxFallDamage = maxFallDamage;
        j.player = player == null || player.isEmpty() ? null : player;
        j.start = start;
        j.goal = goal;
        j.area = area;
        j.map = map;
        Path dir = file.toAbsolutePath().getParent();
        if (dir != null) Files.createDirectories(dir);
        try (Writer out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            GSON.toJson(j, out);
        }
    }

    public static StationFile read(Path file) throws IOException {
        Json j;
        try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            j = GSON.fromJson(in, Json.class);
        } catch (JsonParseException e) {
            throw new IOException("broken station " + file + ": " + e.getMessage(), e);
        }
        if (j == null || !"minepather-station".equals(j.format)) throw new IOException("not a MinePather station: " + file);
        String bad = j.name == null ? "no name"
                : j.map == null ? "no map"
                : j.start == null || j.start.length < 3 ? "start needs x, y, z"
                : j.goal == null || j.goal.length != 3 ? "goal needs x, y, z"
                : j.area == null || j.area.length != 6 ? "area needs minX, minY, minZ, maxX, maxY, maxZ"
                : j.map.validate();
        if (bad != null) throw new IOException("broken station " + file + ": " + bad);
        double[] start = j.start.length >= 4 ? j.start : Arrays.copyOf(j.start, 4); // yaw 0 when missing
        return new StationFile(j.name, j.map, start, j.goal, j.area, j.maxFallDamage == null ? 0 : j.maxFallDamage,
                j.mc != null ? j.mc : j.map.mc, j.player == null ? "" : j.player);
    }
}
