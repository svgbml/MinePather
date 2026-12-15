package io.github.svgbml.minepather.core.io;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads the waypoint files of other map mods (never writes them): the text formats of Xaero's Minimap and VoxelMap.
 * The client finds the files and reads JourneyMap's (folders, JSON, NBT) itself; see its Waypoints.
 *
 * <p>Xaero's Minimap: a line per waypoint, {@code waypoint:name:initials:x:y:z:color:disabled:type:set:...}, with
 * {@code §§} for a colon in the name and {@code ~} for an unknown y; the death points are named by translation keys.
 *
 * <p>VoxelMap, as its WaypointManager and TextUtils read and write it (checked against the VoxelMap-Updated source,
 * December 2026):
 * <ul>
 * <li>The file: in singleplayer {@code <save>/data/voxelmap/way.points} in newer versions; else, and on servers,
 * {@code voxelmap/<world>.points}, and in old versions {@code mods/mamiyaotaru/voxelmap/<world>.points} (the newer
 * file wins when both are there). {@code <world>} is the save's folder name, or the server's address as typed without
 * a {@code :25565} at the end, with {@code < > : " / \ | ? *} written as {@code ~less~}, {@code ~greater~},
 * {@code ~colon~}, {@code ~quote~}, {@code ~slash~}, {@code ~backslash~}, {@code ~pipe~}, {@code ~question~},
 * {@code ~star~}.</li>
 * <li>Header lines {@code subworlds:}, {@code oldNorthWorlds:}, {@code seeds:} (older files also
 * {@code deathpoints:}), then a line per waypoint: {@code name:<name>,x:<x>,z:<z>,y:<y>,enabled:<bool>,red:..,
 * green:..,blue:..,suffix:<icon>,world:<subworld>,dimensions:<dim>#<dim>#}. Each pair is split at its first colon.</li>
 * <li>Names and subworlds escape {@code ,} as {@code ~comma~} and {@code :} as {@code ~colon~} (and may hold the
 * file-name escapes above, which reading undoes too).</li>
 * <li>Dimensions: the id's path for Minecraft's own ({@code overworld}, {@code the_nether}, {@code the_end}), the
 * whole id for others ({@code mymod:moon}); old files wrote {@code 0}, {@code -1} and {@code 1}. A line without
 * dimensions is taken as the overworld (VoxelMap writes it so the next time it saves).</li>
 * <li>x and z are kept at overworld scale: in the nether VoxelMap shows a waypoint at {@code (int) (x / 8)}
 * (rounded toward 0), so a waypoint can be in both.</li>
 * <li>A line it can't read is skipped, as are lines without a name.</li>
 * </ul>
 */
public final class WaypointFiles {
    private WaypointFiles() {
    }

    /** A waypoint; y is null when the mod didn't know the height. */
    public record Waypoint(String name, int x, Integer y, int z, String from) {
        @Override
        public String toString() {
            return name + ": " + x + " " + (y == null ? "?" : y) + " " + z + " (" + from + ")";
        }
    }

    /** The waypoints of one of Xaero's Minimap's waypoint files (one dimension's set). */
    public static List<Waypoint> parseXaero(String text) {
        List<Waypoint> out = new ArrayList<>();
        for (String line : text.split("\\R")) {
            String[] t = line.split(":", -1);
            if (!t[0].equals("waypoint") || t.length < 10) continue;
            try {
                String name = switch (t[1]) {
                    case "gui.xaero_deathpoint" -> "Latest Death";
                    case "gui.xaero_deathpoint_old" -> "Old Death";
                    default -> t[1].replace("§§", ":");
                };
                out.add(new Waypoint(name, Integer.parseInt(t[3]), t[4].equals("~") ? null : Integer.valueOf(t[4]),
                        Integer.parseInt(t[5]), "Xaero"));
            } catch (NumberFormatException e) {
                // a line it doesn't understand
            }
        }
        return out;
    }

    /**
     * The waypoints of a VoxelMap points file that are in {@code dimension} (an id such as
     * {@code minecraft:the_nether}), in the file's order, at that dimension's scale.
     */
    public static List<Waypoint> parseVoxelMap(String text, String dimension) {
        String here = dimension.contains(":") ? dimension : "minecraft:" + dimension;
        boolean nether = here.equals("minecraft:the_nether");
        List<Waypoint> out = new ArrayList<>();
        for (String line : text.split("\\R")) {
            String[] pairs = line.split(",");
            if (pairs.length < 2) continue;
            String name = "", world = "";
            Integer x = null, y = null, z = null;
            boolean inHere = false, anyDimension = false;
            try {
                for (String pair : pairs) {
                    int colon = pair.indexOf(':');
                    if (colon < 0) continue;
                    String key = pair.substring(0, colon).trim().toLowerCase(java.util.Locale.ROOT), value = pair.substring(colon + 1).trim();
                    switch (key) {
                        case "name" -> name = descrub(value);
                        case "x" -> x = Integer.parseInt(value);
                        case "y" -> y = Integer.parseInt(value);
                        case "z" -> z = Integer.parseInt(value);
                        case "world" -> world = descrub(value);
                        case "dimensions" -> {
                            for (String d : value.split("#")) {
                                if (d.isEmpty()) continue;
                                anyDimension = true;
                                inHere |= dimensionId(d).equals(here);
                            }
                        }
                        default -> {
                        }
                    }
                }
            } catch (NumberFormatException e) {
                continue;
            }
            if (name.isEmpty() || x == null || z == null) continue;
            if (!anyDimension) inHere = here.equals("minecraft:overworld");
            if (!inHere) continue;
            int bx = nether ? (int) (x / 8.0) : x, bz = nether ? (int) (z / 8.0) : z;
            out.add(new Waypoint(world.isEmpty() ? name : name + " (" + world + ")", bx, y, bz, "VoxelMap"));
        }
        return out;
    }

    /** A dimension as VoxelMap wrote it, as a full id: {@code -1} and {@code the_nether} are {@code minecraft:the_nether}. */
    private static String dimensionId(String d) {
        String id = switch (d.trim()) {
            case "0" -> "overworld";
            case "-1" -> "the_nether";
            case "1" -> "the_end";
            default -> d.trim();
        };
        return id.contains(":") ? id : "minecraft:" + id;
    }

    /** Undoes VoxelMap's escapes in a name (TextUtils.descrubName). */
    private static String descrub(String s) {
        return s.replace("~less~", "<").replace("~greater~", ">").replace("~colon~", ":").replace("~quote~", "\"")
                .replace("~slash~", "/").replace("~backslash~", "\\").replace("~pipe~", "|").replace("~question~", "?")
                .replace("~star~", "*").replace("~comma~", ",").replace('﹐', ',').replace('⟦', '[').replace('⟧', ']');
    }
}
