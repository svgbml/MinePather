package io.github.svgbml.minepather;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.svgbml.minepather.core.io.WaypointFiles;
import io.github.svgbml.minepather.core.io.WaypointFiles.Waypoint;
import io.github.svgbml.minepather.core.plan.Goal;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.levelgen.Heightmap;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * The waypoints Xaero's Minimap, JourneyMap and VoxelMap saved for the world and dimension you are in, read from
 * their files (never written), to use as a goal or a checkpoint. Their layouts, as the mods write them:
 * <ul>
 * <li>Xaero: {@code xaero/minimap/} (before mod version 24.3, {@code XaeroWaypoints/}), then the save's folder name or
 * {@code Multiplayer_<address>} (no port; {@code :} as {@code §}, {@code _} as {@code %us%}), then {@code dim%0},
 * {@code dim%-1} or {@code dim%1}, then text files with a line per waypoint (read by core WaypointFiles.parseXaero).</li>
 * <li>JourneyMap: {@code journeymap/data/sp/<save folder>/waypoints/} or {@code journeymap/data/mp/<server name, with
 * runs of other characters than letters, digits and _ as ~>[_<world id>]/waypoints/}. JourneyMap 6 (1.21) keeps them
 * all in {@code WaypointData.dat}, plain NBT ({@code waypoints: {<id>: {name, pos: {x, y, z, dimension}}}}); before,
 * a JSON file each ({@code name, x, y, z, dimensions: [...]}), with nether waypoints at overworld scale (8 times).</li>
 * <li>VoxelMap: {@code <save>/data/voxelmap/way.points} in singleplayer (newer versions), else
 * {@code voxelmap/<save folder or server address>.points}, else (old versions)
 * {@code mods/mamiyaotaru/voxelmap/<same>.points}; one file for all dimensions (read by core
 * WaypointFiles.parseVoxelMap, which notes the format).</li>
 * </ul>
 */
final class Waypoints {
    private Waypoints() {
    }

    private static final Gson GSON = new Gson();
    private static List<Waypoint> cached = List.of();
    private static String cachedFor;
    private static long cachedAt;

    /** The waypoints of this world and dimension, read again at most every few seconds (suggestions ask often). */
    static List<Waypoint> all(Minecraft mc) {
        if (mc.level == null) return List.of();
        String key = Config.world(mc) + " " + Compat.dimension(mc.level);
        if (key.equals(cachedFor) && System.currentTimeMillis() - cachedAt < 3000) return cached;
        List<Waypoint> out = new ArrayList<>();
        Path game = FabricLoader.getInstance().getGameDir();
        String dim = Compat.dimension(mc.level);
        try {
            xaero(mc, game, dim, out);
        } catch (Exception e) {
            // unreadable files: whatever was read still counts
        }
        try {
            journeyMap(mc, game, dim, out);
        } catch (Exception e) {
            // same
        }
        try {
            voxelMap(mc, game, dim, out);
        } catch (Exception e) {
            // same
        }
        cached = out;
        cachedFor = key;
        cachedAt = System.currentTimeMillis();
        return out;
    }

    /** The waypoint called name (any case), or failing that the only one whose name starts with it; else null. */
    static Waypoint find(Minecraft mc, String name) {
        Waypoint start = null;
        int starts = 0;
        for (Waypoint w : all(mc)) {
            if (w.name().equalsIgnoreCase(name)) return w;
            if (w.name().toLowerCase(Locale.ROOT).startsWith(name.toLowerCase(Locale.ROOT))) {
                start = w;
                starts++;
            }
        }
        return starts == 1 ? start : null;
    }

    /** Where the feet go: the waypoint's block, or for one without a height the top of its column (chunk loaded). */
    static Goal.Block goal(Minecraft mc, Waypoint w) {
        if (w.y() != null) return new Goal.Block(w.x(), w.y(), w.z());
        if (mc.level == null || !Compat.loaded(mc.level, w.x() >> 4, w.z() >> 4)) return null;
        return new Goal.Block(w.x(), mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, w.x(), w.z()), w.z());
    }

    // ---- Xaero's Minimap

    private static void xaero(Minecraft mc, Path game, String dim, List<Waypoint> out) throws IOException {
        String world;
        String save = Config.saveFolder(mc);
        if (save != null) world = xaeroName(save);
        else if (mc.getCurrentServer() != null) world = "Multiplayer_" + xaeroName(address(mc.getCurrentServer().ip));
        else return;
        String folder = switch (dim) {
            case "minecraft:overworld" -> "dim%0";
            case "minecraft:the_nether" -> "dim%-1";
            case "minecraft:the_end" -> "dim%1";
            default -> "dim%" + dim.replace(':', '$').replace('/', '%');
        };
        for (Path root : List.of(game.resolve("xaero").resolve("minimap"), game.resolve("XaeroWaypoints"))) {
            Path w = child(root, world);
            if (w == null || !Files.isDirectory(w.resolve(folder))) continue;
            try (Stream<Path> files = Files.list(w.resolve(folder))) {
                for (Path f : (Iterable<Path>) files::iterator)
                    if (f.getFileName().toString().endsWith(".txt"))
                        out.addAll(WaypointFiles.parseXaero(Files.readString(f, StandardCharsets.UTF_8)));
            }
            return; // the newer folder wins: the older one is what it was moved from
        }
    }

    /** A server address the way Xaero names its folder: without the port or a dot at the end. */
    private static String address(String ip) {
        String a = ip;
        int colon = a.startsWith("[") ? a.lastIndexOf("]:") + 1 : a.indexOf(':');
        if (colon > 0) a = a.substring(0, colon);
        while (a.endsWith(".")) a = a.substring(0, a.length() - 1);
        return a.replace(":", "§");
    }

    private static String xaeroName(String s) {
        return s.replace("_", "%us%").replace("/", "%fs%").replace("\\", "%bs%");
    }

    // ---- VoxelMap

    private static void voxelMap(Minecraft mc, Path game, String dim, List<Waypoint> out) throws IOException {
        List<Path> files = new ArrayList<>();
        String world;
        var sp = mc.getSingleplayerServer();
        if (sp != null) {
            files.add(sp.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("data").resolve("voxelmap")
                    .resolve("way.points"));
            world = Config.saveFolder(mc);
        } else if (mc.getCurrentServer() != null) {
            world = mc.getCurrentServer().ip;
            if (world.endsWith(":25565")) world = world.substring(0, world.length() - ":25565".length());
        } else return;
        if (world != null) {
            String name = voxelName(world) + ".points";
            for (Path dir : List.of(game.resolve("voxelmap"), game.resolve("mods").resolve("mamiyaotaru").resolve("voxelmap"))) {
                Path f = child(dir, name, false);
                if (f != null) files.add(f);
            }
        }
        for (Path f : files) {
            if (!Files.isRegularFile(f)) continue;
            out.addAll(WaypointFiles.parseVoxelMap(Files.readString(f, StandardCharsets.UTF_8), dim));
            return; // the newest place wins: VoxelMap moved the file from the older ones
        }
    }

    /** A world or server name the way VoxelMap names its file (TextUtils.scrubNameFile). */
    private static String voxelName(String s) {
        return s.replace("<", "~less~").replace(">", "~greater~").replace(":", "~colon~").replace("\"", "~quote~")
                .replace("/", "~slash~").replace("\\", "~backslash~").replace("|", "~pipe~").replace("?", "~question~")
                .replace("*", "~star~");
    }

    // ---- JourneyMap

    private static void journeyMap(Minecraft mc, Path game, String dim, List<Waypoint> out) throws IOException {
        Path data = game.resolve("journeymap").resolve("data");
        List<Path> worlds = new ArrayList<>();
        String save = Config.saveFolder(mc);
        if (save != null) {
            Path w = child(data.resolve("sp"), save);
            if (w != null) worlds.add(w);
        } else if (mc.getCurrentServer() != null && Files.isDirectory(data.resolve("mp"))) {
            var server = mc.getCurrentServer();
            String name = (server.name == null || server.name.isBlank() ? server.ip : server.name).replaceAll("\\W+", "~").toLowerCase(Locale.ROOT);
            try (Stream<Path> dirs = Files.list(data.resolve("mp"))) {
                dirs.filter(d -> {
                    String n = d.getFileName().toString().toLowerCase(Locale.ROOT);
                    return n.equals(name) || n.startsWith(name + "_");
                }).forEach(worlds::add);
            }
        }
        for (Path w : worlds) {
            Path dir = w.resolve("waypoints");
            if (!Files.isDirectory(dir)) continue;
            if (Files.exists(dir.resolve("WaypointData.dat"))) {
                journeyMapNbt(dir.resolve("WaypointData.dat"), dim, out);
                continue;
            }
            try (Stream<Path> files = Files.list(dir)) {
                for (Path f : (Iterable<Path>) files::iterator) {
                    if (!f.getFileName().toString().endsWith(".json")) continue;
                    try {
                        JsonObject o = GSON.fromJson(Files.readString(f), JsonObject.class);
                        JsonElement dims = o.get("dimensions");
                        if (dims != null && dims.isJsonArray()) {
                            boolean here = false;
                            for (JsonElement d : dims.getAsJsonArray()) here |= d.getAsString().equals(dim);
                            if (!here) continue;
                        }
                        int x = o.get("x").getAsInt(), z = o.get("z").getAsInt();
                        if (dim.equals("minecraft:the_nether")) {
                            x = Math.floorDiv(x, 8);
                            z = Math.floorDiv(z, 8);
                        }
                        out.add(new Waypoint(o.get("name").getAsString(), x, o.get("y").getAsInt(), z, "JourneyMap"));
                    } catch (Exception e) {
                        // not a waypoint file
                    }
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static void journeyMapNbt(Path file, String dim, List<Waypoint> out) throws IOException {
        Map<String, Object> root;
        try (InputStream raw = new BufferedInputStream(Files.newInputStream(file))) {
            raw.mark(2);
            boolean gzip = raw.read() == 0x1f && raw.read() == 0x8b;
            raw.reset();
            DataInputStream in = new DataInputStream(gzip ? new java.util.zip.GZIPInputStream(raw) : raw);
            if (in.readByte() != 10) return;
            in.readUTF();
            root = (Map<String, Object>) nbt(in, 10);
        }
        if (!(root.get("waypoints") instanceof Map<?, ?> all)) return;
        for (Object v : all.values()) {
            if (!(v instanceof Map<?, ?> w) || !(w.get("pos") instanceof Map<?, ?> pos)) continue;
            if (!dim.equals(pos.get("dimension")) || !(w.get("name") instanceof String name)) continue;
            if (pos.get("x") instanceof Integer x && pos.get("y") instanceof Integer y && pos.get("z") instanceof Integer z)
                out.add(new Waypoint(name, x, y, z, "JourneyMap"));
        }
    }

    /** One NBT value of the given tag type: numbers, strings, lists and compounds (as maps); arrays are skipped. */
    private static Object nbt(DataInputStream in, int type) throws IOException {
        switch (type) {
            case 1: return in.readByte();
            case 2: return in.readShort();
            case 3: return in.readInt();
            case 4: return in.readLong();
            case 5: return in.readFloat();
            case 6: return in.readDouble();
            case 7: in.readFully(new byte[in.readInt()]); return null;
            case 8: return in.readUTF();
            case 9: {
                int t = in.readByte(), n = in.readInt();
                List<Object> l = new ArrayList<>();
                for (int k = 0; k < n; k++) l.add(nbt(in, t));
                return l;
            }
            case 10: {
                Map<String, Object> m = new HashMap<>();
                for (int t = in.readByte(); t != 0; t = in.readByte()) {
                    String key = in.readUTF();
                    m.put(key, nbt(in, t));
                }
                return m;
            }
            case 11: in.readFully(new byte[in.readInt() * 4]); return null;
            case 12: in.readFully(new byte[in.readInt() * 8]); return null;
            default: throw new IOException("unknown NBT tag " + type);
        }
    }

    /** The folder in dir called name, in any case (the mods keep the case of the address as typed), or null. */
    private static Path child(Path dir, String name) throws IOException {
        return child(dir, name, true);
    }

    /** The folder (or with {@code folder} false, the file) in dir called name, in any case, or null. */
    private static Path child(Path dir, String name, boolean folder) throws IOException {
        if (!Files.isDirectory(dir)) return null;
        try (Stream<Path> dirs = Files.list(dir)) {
            return dirs.filter(d -> (folder ? Files.isDirectory(d) : Files.isRegularFile(d))
                    && d.getFileName().toString().equalsIgnoreCase(name)).findFirst().orElse(null);
        }
    }
}
