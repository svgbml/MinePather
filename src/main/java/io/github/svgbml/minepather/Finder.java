package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.find.Hunt;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.world.World;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * #find: an easter egg hunt finder. It looks through every loaded chunk for a kind of block (player heads, a block
 * named by id, or "this": the block looked at, a head only with the same skin) or a biome, and shows what it finds:
 * a box on each block and a beam up from it that shows over the hills (PathRender), with a count in the top right.
 * A block counts as found once you touch or click it (or it vanishes while you're next to it), and stays found for
 * this world. With a cluster size it shows places where that many of the block sit together instead; an area keeps
 * the hunt inside a box. N (or #find next) goes to the nearest block still to find.
 * <p>
 * The look goes by chunk section and skips every section whose palette lacks the block, and it is spread over
 * ticks (a few milliseconds each), so a hunt for a common block doesn't freeze the game.
 */
final class Finder {
    private Finder() {
    }

    /** How far around the player it looks, in chunks (as far as any render distance loads). */
    static final int CHUNKS = 32;
    /** Time a look may take per game tick. */
    static final long NANOS_PER_TICK = 3_000_000L;
    /** Ticks between the end of one look around and the next. */
    static final int PAUSE = 20;
    /** At most this many blocks are kept: a hunt for stone is cut off here (narrow it with an area). */
    static final int MAX = 20_000;
    /** At most this many blocks are drawn, the nearest. */
    static final int SHOWN = 300;
    /** Blocks this far apart (along every axis) still count as one cluster. */
    static final int CLUSTER_GAP = 2;

    static final Hunt hunt = new Hunt();
    /** What is looked for, as said in messages ("player_head", "this head", "biome cherry_grove"); null: no hunt. */
    static String what;
    private static Set<Block> blocks;
    /** An entity hunt: the kinds looked for; null for a block or biome hunt. */
    private static Set<net.minecraft.world.entity.EntityType<?>> entityTypes;
    /** Only heads with this skin (Compat.skin), or null. */
    private static String skin;
    /** A biome hunt: the biome's plain id; null for a block hunt. */
    private static String biome;
    /** A cluster hunt: the least blocks a cluster has; 0 for a plain hunt. */
    static int clusterMin;
    static List<Hunt.Cluster> clusters = List.of();
    /** A biome hunt: the spots nearest the player where the biome is, one per loaded chunk, {x, y, z}. */
    static List<int[]> biomeSpots = List.of();
    /** A biome hunt: how many loaded chunks have it. */
    static int biomeChunks;
    /** At most this many biome spots are kept and drawn. */
    static final int BIOME_SHOWN = 16;
    /** For drawing, worked out after each look around: the nearest blocks still to find, and found ones near. */
    static List<int[]> shownLeft = List.of(), shownFound = List.of();
    /** Whether the last look around stopped at {@link #MAX}. */
    static boolean tooMany;
    /** Whether a whole look around has finished since the hunt started. */
    static boolean looked;

    /** The world and dimension the hunt's blocks belong to (for found blocks kept between sessions). */
    private static String place;
    private static ClientLevel level;
    // the look around in progress
    private static long[] passChunks;
    private static int passAt, wait;
    private static Set<Long> passSeen;
    private static LongOpenHashSet passLooked;
    private static List<int[]> passBiome;

    static boolean on() {
        return what != null;
    }


    // ---- starting and stopping

    /** Hunts the blocks whose ids match {@code names} (see Hunt.matches); returns why not, or null. */
    static String startBlocks(List<String> names, int clusterMin, String skinKey, String label) {
        Set<Block> found = new HashSet<>();
        for (Block b : Compat.blocks()) {
            String id = Compat.blockId(b);
            for (String n : names)
                if (Hunt.matches(id, n)) found.add(b);
        }
        if (found.isEmpty()) return "no block called " + String.join(" or ", names) + " (use ids like player_head or diamond_ore)";
        found.remove(net.minecraft.world.level.block.Blocks.AIR);
        if (found.isEmpty()) return "air can't be hunted";
        reset();
        blocks = found;
        skin = skinKey;
        Finder.clusterMin = clusterMin;
        what = label;
        return null;
    }

    /**
     * Hunts entities whose type ids match {@code names} (cow, armor_stand, minecraft:villager): they glow through
     * walls (see Players.glows) and the find-next key goes to the nearest. Only entities the server sends count.
     */
    static String startEntities(List<String> names) {
        Set<net.minecraft.world.entity.EntityType<?>> found = new HashSet<>();
        for (var t : Compat.entityTypes())
            for (String n : names)
                if (Hunt.plain(Compat.entityId(t)).equals(Hunt.plain(n))) found.add(t);
        if (found.isEmpty()) return "no entity called " + String.join(" or ", names) + " (use ids like cow or armor_stand)";
        reset();
        entityTypes = found;
        what = names.stream().map(Hunt::plain).collect(java.util.stream.Collectors.joining(", "));
        return null;
    }

    static boolean entityHunt() {
        return entityTypes != null;
    }

    /** Whether e is one the entity hunt looks for. */
    static boolean entityShown(net.minecraft.world.entity.Entity e) {
        return entityTypes != null && entityTypes.contains(e.getType()) && e != Minecraft.getInstance().player;
    }

    /** The entities the hunt looks for that the client knows of. */
    static List<net.minecraft.world.entity.Entity> entities(Minecraft mc) {
        List<net.minecraft.world.entity.Entity> out = new ArrayList<>();
        if (entityTypes == null || mc.level == null) return out;
        for (var e : mc.level.entitiesForRendering()) if (entityShown(e) && e.isAlive()) out.add(e);
        return out;
    }

    /** The nearest entity the hunt looks for, or null. */
    static net.minecraft.world.entity.Entity nearestEntity(Minecraft mc) {
        net.minecraft.world.entity.Entity best = null;
        for (var e : entities(mc)) if (best == null || e.distanceToSqr(mc.player) < best.distanceToSqr(mc.player)) best = e;
        return best;
    }

    /** Hunts a biome by id (cherry_grove or minecraft:cherry_grove). */
    static void startBiome(String id) {
        reset();
        biome = Hunt.plain(id);
        what = "biome " + biome;
    }

    static void stop() {
        reset();
        what = null;
    }

    private static void reset() {
        blocks = null;
        entityTypes = null;
        skin = null;
        biome = null;
        clusterMin = 0;
        clusters = List.of();
        biomeSpots = List.of();
        shownLeft = shownFound = List.of();
        tooMany = looked = false;
        passChunks = null;
        wait = 0;
        hunt.clear();
    }

    static boolean biomeHunt() {
        return biome != null;
    }

    /** Keeps the hunt to a box (null: everywhere) and looks again. */
    static void setArea(int[] corners) {
        hunt.setArea(corners);
        if (Minecraft.getInstance().player != null) refreshShown(Minecraft.getInstance());
        passChunks = null;
        wait = 0;
    }

    /** Forgets which blocks were found in this world. */
    static void forgetFound() {
        hunt.forgetFound();
        if (place != null) Config.setFound(place, Set.of());
        passChunks = null;
        wait = 0;
    }

    // ---- every tick

    static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) return;
        if (mc.level != level) {
            // another world or dimension: what was seen belongs to the old one
            level = mc.level;
            hunt.clear();
            hunt.forgetFound(); // only the found blocks of the place just joined count (below)
            shownLeft = shownFound = List.of();
            clusters = List.of();
            biomeSpots = List.of();
            looked = false;
            passChunks = null;
            String w = Config.world(mc);
            place = w == null ? null : w + "|" + Compat.dimension(mc.level);
            hunt.remember(place == null ? List.of() : Config.found(place));
        }
        if (what == null) return;
        if (entityTypes != null) {
            looked = true; // entities: nothing to look through, the client has them all
            return;
        }
        if (blocks != null) touch(mc);
        if (passChunks == null) {
            if (wait-- > 0) return;
            begin(mc);
        }
        long until = System.nanoTime() + NANOS_PER_TICK;
        while (passAt < passChunks.length && System.nanoTime() < until) {
            long c = passChunks[passAt++];
            int cx = ChunkPos.getX(c), cz = ChunkPos.getZ(c);
            if (!Compat.loaded(mc.level, cx, cz)) continue;
            if (biome == null && passSeen.size() >= MAX) {
                tooMany = true; // the rest isn't looked at: what was seen there stays
                continue;
            }
            passLooked.add(c);
            if (biome != null) lookBiome(mc.level, cx, cz);
            else lookBlocks(mc.level, cx, cz);
        }
        if (passAt >= passChunks.length) finish(mc);
    }

    /** The player's body (a little more) touches a block still to find: found. */
    private static void touch(Minecraft mc) {
        var box = mc.player.getBoundingBox().inflate(0.5);
        for (int x = (int) Math.floor(box.minX); x <= (int) Math.floor(box.maxX); x++)
            for (int y = (int) Math.floor(box.minY); y <= (int) Math.floor(box.maxY); y++)
                for (int z = (int) Math.floor(box.minZ); z <= (int) Math.floor(box.maxZ); z++)
                    if (hunt.touch(x, y, z)) foundOne(mc);
    }

    /** A click (use or attack) on a block: found, if it is one still to find. */
    static void clicked(BlockPos pos) {
        if (what == null || blocks == null) return;
        if (hunt.touch(pos.getX(), pos.getY(), pos.getZ())) foundOne(Minecraft.getInstance());
    }

    private static void foundOne(Minecraft mc) {
        if (place != null) Config.setFound(place, hunt.allFound());
        refreshShown(mc);
        int left = hunt.left();
        if (left == 0 && hunt.total() > 1) {
            Messages.show("Found them all: " + hunt.found() + " of " + hunt.total(), Screens.GREEN, Messages.RESULT);
            Compat.toast("All found!", hunt.found() + " " + what);
        } else
            Messages.show("Found! " + hunt.found() + " of " + hunt.total() + " · " + left + " to go", Screens.GREEN, Messages.RESULT);
    }

    // ---- looking around

    private static void begin(Minecraft mc) {
        int pcx = Compat.blockX(mc.player) >> 4, pcz = Compat.blockZ(mc.player) >> 4;
        int[] a = hunt.area();
        List<long[]> list = new ArrayList<>(); // {distance, chunk}
        for (int cx = pcx - CHUNKS; cx <= pcx + CHUNKS; cx++)
            for (int cz = pcz - CHUNKS; cz <= pcz + CHUNKS; cz++) {
                if (a != null && (cx << 4 > a[3] || (cx << 4) + 15 < a[0] || cz << 4 > a[5] || (cz << 4) + 15 < a[2])) continue;
                if (!Compat.loaded(mc.level, cx, cz)) continue;
                long d = (long) (cx - pcx) * (cx - pcx) + (long) (cz - pcz) * (cz - pcz);
                list.add(new long[]{d, ChunkPos.asLong(cx, cz)});
            }
        list.sort((p, q) -> Long.compare(p[0], q[0])); // nearest first: they matter most if it's cut off
        passChunks = new long[list.size()];
        for (int i = 0; i < passChunks.length; i++) passChunks[i] = list.get(i)[1];
        passAt = 0;
        passSeen = new HashSet<>();
        passLooked = new LongOpenHashSet();
        passBiome = new ArrayList<>();
        tooMany = false;
    }

    private static void lookBlocks(ClientLevel lvl, int cx, int cz) {
        LevelChunkSection[] sections = lvl.getChunk(cx, cz).getSections();
        int minY = Compat.minY(lvl), base = minY >> 4;
        int[] a = hunt.area();
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection s = sections[i];
            // before 1.18 an empty section is null; maybeHas reads only the palette
            if (s == null || !s.maybeHas(st -> blocks.contains(st.getBlock()))) continue;
            int sy = base + i;
            if (a != null && (sy << 4 > a[4] || (sy << 4) + 15 < a[1])) continue;
            for (int y = 0; y < 16; y++)
                for (int z = 0; z < 16; z++)
                    for (int x = 0; x < 16; x++) {
                        BlockState st = s.getBlockState(x, y, z);
                        if (!blocks.contains(st.getBlock())) continue;
                        int bx = (cx << 4) + x, by = (sy << 4) + y, bz = (cz << 4) + z;
                        if (!hunt.inArea(bx, by, bz)) continue;
                        if (skin != null && !skin.equals(Compat.skin(lvl.getBlockEntity(new BlockPos(bx, by, bz))))) continue;
                        passSeen.add(World.key(bx, by, bz));
                        if (passSeen.size() >= MAX) {
                            tooMany = true;
                            return;
                        }
                    }
        }
    }

    /** Biomes are stored per 4 blocks: sample every 4 across and every 12 up and down, from the surface down. */
    private static void lookBiome(ClientLevel lvl, int cx, int cz) {
        int minY = Compat.minY(lvl);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 4; i++)
            for (int j = 0; j < 4; j++) {
                int x = (cx << 4) + 2 + 4 * i, z = (cz << 4) + 2 + 4 * j;
                int top = lvl.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                for (int y = top; y >= minY; y -= 12) {
                    if (!hunt.inArea(x, y, z)) continue;
                    at.set(x, y, z);
                    if (Hunt.plain(Compat.biome(lvl, at)).equals(biome)) {
                        passBiome.add(new int[]{x, y, z});
                        return; // one spot per chunk; the surface first
                    }
                }
            }
    }

    private static void finish(Minecraft mc) {
        int px = Compat.blockX(mc.player), py = Compat.blockY(mc.player), pz = Compat.blockZ(mc.player);
        if (biome != null) {
            // a beam in each of hundreds of chunks fills the sky: the nearest few
            passBiome.sort((a, b) -> Double.compare(d2(a, px, py, pz), d2(b, px, py, pz)));
            biomeChunks = passBiome.size();
            biomeSpots = passBiome.subList(0, Math.min(BIOME_SHOWN, passBiome.size()));
        }
        else {
            int before = hunt.found();
            hunt.update(passSeen, k -> passLooked.contains(ChunkPos.asLong(World.keyX(k) >> 4, World.keyZ(k) >> 4)), px, py, pz);
            if (hunt.found() > before) foundOne(mc);
            if (clusterMin > 0) clusters = Hunt.clusters(hunt.leftKeys(), CLUSTER_GAP, clusterMin);
            refreshShown(mc);
        }
        if (!looked) {
            looked = true;
            Messages.show(summary(mc), Screens.WHITE, Messages.RESULT);
        }
        passChunks = null;
        wait = PAUSE;
    }

    private static void refreshShown(Minecraft mc) {
        double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();
        shownLeft = hunt.nearest(px, py, pz, SHOWN);
        List<int[]> f = new ArrayList<>();
        for (long k : hunt.foundKeys())
            if (hunt.inArea(World.keyX(k), World.keyY(k), World.keyZ(k))) f.add(new int[]{World.keyX(k), World.keyY(k), World.keyZ(k)});
        f.sort((a, b) -> Double.compare(d2(a, px, py, pz), d2(b, px, py, pz)));
        shownFound = f.subList(0, Math.min(SHOWN, f.size()));
    }

    private static double d2(int[] a, double px, double py, double pz) {
        double dx = a[0] + 0.5 - px, dy = a[1] + 0.5 - py, dz = a[2] + 0.5 - pz;
        return dx * dx + dy * dy + dz * dz;
    }

    // ---- what to say and where to go

    /** The spot to go to next: the nearest block still to find, cluster or biome spot; null when there is none. */
    static int[] next(Minecraft mc) {
        double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();
        if (entityTypes != null) {
            var e = nearestEntity(mc);
            return e == null ? null : new int[]{Compat.blockX(e), Compat.blockY(e), Compat.blockZ(e)};
        }
        if (biome != null) return nearestOf(biomeSpots, px, py, pz);
        if (clusterMin > 0) {
            List<int[]> centres = new ArrayList<>();
            for (Hunt.Cluster c : clusters) centres.add(c.centre());
            return nearestOf(centres, px, py, pz);
        }
        return hunt.nearest(px, py, pz);
    }

    private static int[] nearestOf(List<int[]> spots, double px, double py, double pz) {
        int[] best = null;
        for (int[] s : spots) if (best == null || d2(s, px, py, pz) < d2(best, px, py, pz)) best = s;
        return best;
    }

    /** "23 blocks NE (10 64 -3)" from the player. */
    static String where(Minecraft mc, int[] at) {
        double px = mc.player.getX(), pz = mc.player.getZ();
        long d = Math.round(Math.sqrt(d2(at, px, mc.player.getY(), pz)));
        return d + " blocks " + Hunt.compass(px, pz, at[0] + 0.5, at[2] + 0.5) + " (" + at[0] + " " + at[1] + " " + at[2] + ")";
    }

    /** One line on how the hunt stands. */
    static String summary(Minecraft mc) {
        if (what == null) return "No hunt (#find <block>, #find this, #find biome <id>)";
        if (!looked) return "Looking for " + what + "...";
        int[] n = next(mc);
        String near = n == null ? "" : " · nearest " + where(mc, n);
        if (entityTypes != null) {
            int count = entities(mc).size();
            return count == 0 ? "No " + what + " near enough for the server to send" : count + " " + what + near;
        }
        if (biome != null) return biomeSpots.isEmpty() ? "No " + what + " in the loaded chunks"
                : what + " in " + biomeChunks + " loaded chunk" + (biomeChunks == 1 ? "" : "s") + near;
        if (clusterMin > 0) return clusters.isEmpty() ? "No group of " + clusterMin + "+ " + what + " in the loaded chunks"
                : clusters.size() + " group" + (clusters.size() == 1 ? "" : "s") + " of " + clusterMin + "+ " + what
                + " (biggest " + clusters.get(0).count + ")" + near;
        if (hunt.total() == 0) return "No " + what + " in the loaded chunks" + (hunt.area() != null ? " of the area" : "");
        return what + ": " + hunt.found() + " of " + hunt.total() + " found" + (tooMany ? " (cut off at " + MAX + ")" : "") + near;
    }

    /** The count in the top right while a hunt runs. */
    static void hud(Gfx g, Minecraft mc) {
        if (what == null || mc.player == null || mc.options.hideGui || Compat.debugShown(mc)) return;
        List<String> lines = new ArrayList<>();
        int colour = Screens.WHITE;
        if (!looked) lines.add("Looking for " + what + "…");
        else if (entityTypes != null) {
            lines.add("Find " + what + ": " + entities(mc).size());
            int[] n = next(mc);
            lines.add(n == null ? "none near enough to see" : "nearest " + where(mc, n));
        } else if (biome != null || clusterMin > 0) {
            lines.add(biome != null ? "Find " + what : "Groups of " + clusterMin + "+ " + what);
            int[] n = next(mc);
            lines.add(n == null ? "none in the loaded chunks" : "nearest " + where(mc, n));
        } else {
            lines.add("Find " + what + ": " + hunt.found() + " / " + hunt.total() + (tooMany ? "+" : ""));
            int[] n = next(mc);
            if (n != null) lines.add("next " + where(mc, n));
            else if (hunt.total() > 0) {
                lines.add("all found!");
                colour = Screens.GREEN;
            } else lines.add("none in the loaded chunks");
        }
        lines.add(MinePatherClient.findNextKey.getTranslatedKeyMessage().getString() + " goes there · #find off ends it");
        int right = Compat.guiWidth(mc) - 4, y = 4, widest = 0;
        for (String s : lines) widest = Math.max(widest, mc.font.width(s));
        g.panel(right - widest - 4, y - 3, right + 3, y + 10 * lines.size() + 1);
        for (int i = 0; i < lines.size(); i++) {
            String s = lines.get(i);
            int w = mc.font.width(s);
            g.text(mc.font, s, right - w, y, i == 0 ? colour : Gfx.MUTED);
            y += 10;
        }
    }

    /**
     * Where the feet go to reach the block at {x, y, z}: on it when there's room (a head on the floor), else on the
     * floor beside it (a head on a wall), else on top of it.
     */
    static Goal.Block goalNear(ClientLevel lvl, int[] at) {
        BlockPos pos = new BlockPos(at[0], at[1], at[2]);
        BlockPos feet = MinePatherClient.feetOn(lvl, pos);
        if (MinePatherClient.room(lvl, feet)) return new Goal.Block(feet.getX(), feet.getY(), feet.getZ());
        for (Direction d : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST}) {
            BlockPos side = pos.relative(d);
            for (int k = 0; k < 3; k++, side = side.below()) {
                if (!MinePatherClient.room(lvl, side)) break;
                BlockPos under = side.below();
                if (!lvl.getBlockState(under).getCollisionShape(lvl, under).isEmpty()) {
                    BlockPos f = MinePatherClient.feetOn(lvl, under);
                    return new Goal.Block(f.getX(), f.getY(), f.getZ());
                }
            }
        }
        BlockPos top = pos.above();
        while (!MinePatherClient.room(lvl, top) && top.getY() < Compat.maxY(lvl)) top = top.above();
        return new Goal.Block(top.getX(), top.getY(), top.getZ());
    }

    /** Text for #find list: the nearest few still to find. */
    static String list(Minecraft mc, int n) {
        StringBuilder sb = new StringBuilder(summary(mc));
        if (what == null || biome != null) return sb.toString();
        if (entityTypes != null) {
            var all = entities(mc);
            all.sort(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(mc.player)));
            for (var e : all.subList(0, Math.min(n, all.size())))
                sb.append("\n").append(e.getName().getString()).append(" ")
                        .append(where(mc, new int[]{Compat.blockX(e), Compat.blockY(e), Compat.blockZ(e)}));
            return sb.toString();
        }
        if (clusterMin > 0) {
            for (int i = 0; i < Math.min(n, clusters.size()); i++) {
                Hunt.Cluster c = clusters.get(i);
                sb.append("\n").append(c.count).append(" blocks around ").append(where(mc, c.centre()));
            }
            return sb.toString();
        }
        double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();
        for (int[] at : hunt.nearest(px, py, pz, n)) sb.append("\n").append(where(mc, at));
        return sb.toString();
    }
}
