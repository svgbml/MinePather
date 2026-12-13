package io.github.svgbml.minepather.core.find;

import io.github.svgbml.minepather.core.world.World;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A hunt (#find): the blocks of one kind seen so far, which of them the player found, and the box the hunt is kept
 * to. The mod scans the loaded chunks and hands in what it saw; this keeps the count ("3 of 12 found") and picks the
 * nearest one still to find. Plain Java, so it is tested without Minecraft.
 * <p>
 * A block counts as found when the player touches or clicks it, or when it vanishes while the player is near
 * (a hunt map that takes an egg away once it's collected). Found blocks stay counted when they're gone.
 */
public final class Hunt {
    /** A block that vanishes this close to the player (blocks, any axis) was collected. */
    public static final int COLLECT_NEAR = 6;

    /** Packed positions (World.key) of the blocks seen and not yet found. */
    private final Set<Long> left = new HashSet<>();
    /** Packed positions of the blocks found. */
    private final Set<Long> found = new HashSet<>();
    /** Blocks found in an earlier session (or another hunt) in this world: they count as found once seen. */
    private final Set<Long> foundBefore = new HashSet<>();
    /** {x0, y0, z0, x1, y1, z1} inclusive, or null: no box. */
    private int[] area;

    public int left() {
        return left.size();
    }

    public int found() {
        return found.size();
    }

    public int total() {
        return left.size() + found.size();
    }

    public boolean isFound(int x, int y, int z) {
        return found.contains(World.key(x, y, z));
    }

    public Collection<Long> leftKeys() {
        return left;
    }

    public Collection<Long> foundKeys() {
        return found;
    }

    public int[] area() {
        return area;
    }

    /** Keeps the hunt to the box between two corners (null: everywhere); what lies outside is dropped. */
    public void setArea(int[] corners) {
        area = corners == null ? null : new int[]{Math.min(corners[0], corners[3]), Math.min(corners[1], corners[4]),
                Math.min(corners[2], corners[5]), Math.max(corners[0], corners[3]), Math.max(corners[1], corners[4]),
                Math.max(corners[2], corners[5])};
        if (area != null) left.removeIf(k -> !inArea(World.keyX(k), World.keyY(k), World.keyZ(k)));
    }

    public boolean inArea(int x, int y, int z) {
        return area == null || x >= area[0] && x <= area[3] && y >= area[1] && y <= area[4] && z >= area[2] && z <= area[5];
    }

    /**
     * Found blocks from an earlier session (the mod keeps them per world): such a block counts as found once a scan
     * sees it, so a block of another kind found there before doesn't add to this hunt's count.
     */
    public void remember(Collection<Long> keys) {
        foundBefore.addAll(keys);
        for (long k : keys) if (left.remove(k)) found.add(k);
    }

    /** Every block found in this world as far as this hunt knows: this session's and the remembered ones. */
    public Set<Long> allFound() {
        Set<Long> all = new HashSet<>(foundBefore);
        all.addAll(found);
        return all;
    }

    /** Starts over: nothing seen (blocks found, now or before, count as found once seen again). The box stays. */
    public void clear() {
        foundBefore.addAll(found);
        left.clear();
        found.clear();
    }

    /** Forgets what was found, this session and before: every block is to find again. */
    public void forgetFound() {
        foundBefore.clear();
        found.clear();
    }

    /**
     * A scan of the chunk sections {@code looked} (a test on a packed position: was it looked at now?) saw
     * {@code seen}. Blocks seen before inside what was looked at and not seen now vanished: found when the player
     * (px, py, pz) is within {@link #COLLECT_NEAR}, else just gone. Blocks outside what was looked at stay (their
     * chunk may be unloaded; the egg is still there). Returns how many were found by vanishing.
     */
    public int update(Collection<Long> seen, java.util.function.LongPredicate looked, int px, int py, int pz) {
        int collected = 0;
        var it = left.iterator();
        while (it.hasNext()) {
            long k = it.next();
            if (!looked.test(k) || seen.contains(k)) continue;
            it.remove();
            if (near(k, px, py, pz, COLLECT_NEAR)) {
                found.add(k);
                collected++;
            }
        }
        for (long k : seen) {
            if (found.contains(k) || !inArea(World.keyX(k), World.keyY(k), World.keyZ(k))) continue;
            if (foundBefore.contains(k)) found.add(k);
            else left.add(k);
        }
        return collected;
    }

    /** The player touched or clicked the block at x y z: found, if it is one of the hunt's. */
    public boolean touch(int x, int y, int z) {
        long k = World.key(x, y, z);
        if (!left.remove(k)) return false;
        found.add(k);
        return true;
    }

    /** The block still to find nearest to (px, py, pz), as {x, y, z}, or null when none is left. */
    public int[] nearest(double px, double py, double pz) {
        long best = 0;
        double bestD = Double.MAX_VALUE;
        for (long k : left) {
            double dx = World.keyX(k) + 0.5 - px, dy = World.keyY(k) + 0.5 - py, dz = World.keyZ(k) + 0.5 - pz;
            double d = dx * dx + dy * dy + dz * dz;
            if (d < bestD) {
                bestD = d;
                best = k;
            }
        }
        return bestD == Double.MAX_VALUE ? null : new int[]{World.keyX(best), World.keyY(best), World.keyZ(best)};
    }

    /** The {@code n} blocks still to find nearest to (px, py, pz), nearest first, each {x, y, z}. */
    public List<int[]> nearest(double px, double py, double pz, int n) {
        List<int[]> all = new ArrayList<>();
        for (long k : left) all.add(new int[]{World.keyX(k), World.keyY(k), World.keyZ(k)});
        all.sort((a, b) -> Double.compare(dist2(a, px, py, pz), dist2(b, px, py, pz)));
        return all.subList(0, Math.min(n, all.size()));
    }

    private static double dist2(int[] a, double px, double py, double pz) {
        double dx = a[0] + 0.5 - px, dy = a[1] + 0.5 - py, dz = a[2] + 0.5 - pz;
        return dx * dx + dy * dy + dz * dz;
    }

    private static boolean near(long k, int px, int py, int pz, int r) {
        return Math.abs(World.keyX(k) - px) <= r && Math.abs(World.keyY(k) - py) <= r && Math.abs(World.keyZ(k) - pz) <= r;
    }

    // ---- what counts as the block looked for

    /**
     * Whether block id {@code id} (like minecraft:player_wall_head) is what {@code wanted} names (like player_head):
     * the same name, with or without "minecraft:", or its wall-mounted kind (player_head and player_wall_head,
     * torch and wall_torch, oak_sign and oak_wall_sign), since a hunt for heads wants the ones on walls too.
     */
    public static boolean matches(String id, String wanted) {
        String a = plain(id), b = plain(wanted);
        return a.equals(b) || a.equals(wallKind(b));
    }

    /** The wall-mounted kind of a block name: "wall_" before its last word (player_head: player_wall_head). */
    public static String wallKind(String name) {
        int i = name.lastIndexOf('_');
        return i < 0 ? "wall_" + name : name.substring(0, i + 1) + "wall_" + name.substring(i + 1);
    }

    /** The name without the minecraft: namespace, lower case. */
    public static String plain(String id) {
        String s = id.toLowerCase(Locale.ROOT).trim();
        return s.startsWith("minecraft:") ? s.substring("minecraft:".length()) : s;
    }

    private static final Pattern URL = Pattern.compile("\"url\"\\s*:\\s*\"([^\"]+)\"");

    /**
     * What tells one player head's look from another's: the skin's URL in the head's "textures" property (base64
     * JSON). Two heads placed from the same item carry the same URL, though the encoded value also has a timestamp
     * that differs. Null when the value has no URL.
     */
    public static String skinUrl(String texturesBase64) {
        if (texturesBase64 == null) return null;
        try {
            String json = new String(Base64.getDecoder().decode(texturesBase64.trim()), StandardCharsets.UTF_8);
            Matcher m = URL.matcher(json);
            if (!m.find()) return null;
            String url = m.group(1);
            // the same skin is served on http and https
            return url.replaceFirst("^https?://", "");
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    // ---- clusters: places where many of the block sit together

    /** A group of blocks: how many, and the box around them {x0, y0, z0, x1, y1, z1} inclusive. */
    public static final class Cluster {
        public final int count;
        public final int[] box;

        Cluster(int count, int[] box) {
            this.count = count;
            this.box = box;
        }

        /** The middle of the box, {x, y, z}. */
        public int[] centre() {
            return new int[]{(box[0] + box[3]) >> 1, (box[1] + box[4]) >> 1, (box[2] + box[5]) >> 1};
        }
    }

    /**
     * The groups of at least {@code min} blocks among {@code keys} (packed positions) where each block is at most
     * {@code gap} blocks (along every axis) from another of the group; biggest first.
     */
    public static List<Cluster> clusters(Collection<Long> keys, int gap, int min) {
        // a grid of cells gap wide: a block's neighbours within gap lie in its own cell or the 26 around it
        int cell = Math.max(1, gap);
        Map<Long, List<Long>> grid = new HashMap<>();
        for (long k : keys)
            grid.computeIfAbsent(World.key(Math.floorDiv(World.keyX(k), cell), Math.floorDiv(World.keyY(k), cell),
                    Math.floorDiv(World.keyZ(k), cell)), c -> new ArrayList<>()).add(k);
        Set<Long> done = new HashSet<>();
        List<Cluster> out = new ArrayList<>();
        ArrayList<Long> stack = new ArrayList<>();
        for (long start : keys) {
            if (!done.add(start)) continue;
            int n = 0;
            int[] box = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
            stack.add(start);
            while (!stack.isEmpty()) {
                long k = stack.remove(stack.size() - 1);
                int x = World.keyX(k), y = World.keyY(k), z = World.keyZ(k);
                n++;
                box[0] = Math.min(box[0], x);
                box[1] = Math.min(box[1], y);
                box[2] = Math.min(box[2], z);
                box[3] = Math.max(box[3], x);
                box[4] = Math.max(box[4], y);
                box[5] = Math.max(box[5], z);
                int cx = Math.floorDiv(x, cell), cy = Math.floorDiv(y, cell), cz = Math.floorDiv(z, cell);
                for (int dx = -1; dx <= 1; dx++)
                    for (int dy = -1; dy <= 1; dy++)
                        for (int dz = -1; dz <= 1; dz++) {
                            List<Long> in = grid.get(World.key(cx + dx, cy + dy, cz + dz));
                            if (in == null) continue;
                            for (long o : in) {
                                if (done.contains(o)) continue;
                                if (Math.abs(World.keyX(o) - x) <= gap && Math.abs(World.keyY(o) - y) <= gap
                                        && Math.abs(World.keyZ(o) - z) <= gap) {
                                    done.add(o);
                                    stack.add(o);
                                }
                            }
                        }
            }
            if (n >= min) out.add(new Cluster(n, box));
        }
        out.sort((a, b) -> Integer.compare(b.count, a.count));
        return out;
    }

    // ---- directions

    /** The compass way from (px, pz) to (x, z) as N, NE, E ... (north is -z, as in the game). */
    public static String compass(double px, double pz, double x, double z) {
        double a = Math.toDegrees(Math.atan2(x - px, -(z - pz)));
        String[] ways = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        return ways[(int) Math.floorMod(Math.round(a / 45), 8)];
    }
}
