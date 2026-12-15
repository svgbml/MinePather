package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.plan.PortalLegs;
import io.github.svgbml.minepather.core.plan.PortalLegs.Portal;
import io.github.svgbml.minepather.core.world.World;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Nether portals: the ones in the loaded chunks (looked for when asked, not every tick), and the ones walked through,
 * remembered per world in the config (Config.portals) with where each let out. #portal works out where a portal here
 * would let out (core PortalLegs).
 */
final class Portals {
    /** How many chunks round the player a scan looks through, as #find does. */
    static final int CHUNKS = Finder.CHUNKS;
    /** After a world change from a portal, how long to wait for the player to stand in the exit, in ticks. */
    static final int EXIT_WAIT = 40;

    private Portals() {
    }

    /** The portals in the loaded chunks round the player; each is remembered for this world. */
    static List<Portal> scan(Minecraft mc) {
        List<Portal> out = new ArrayList<>();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) return out;
        List<Long> blocks = new ArrayList<>();
        int pcx = Compat.blockX(mc.player) >> 4, pcz = Compat.blockZ(mc.player) >> 4, base = Compat.minY(level) >> 4;
        for (int cx = pcx - CHUNKS; cx <= pcx + CHUNKS; cx++)
            for (int cz = pcz - CHUNKS; cz <= pcz + CHUNKS; cz++) {
                if (!Compat.loaded(level, cx, cz)) continue;
                LevelChunkSection[] sections = level.getChunk(cx, cz).getSections();
                for (int i = 0; i < sections.length; i++) {
                    LevelChunkSection s = sections[i];
                    // before 1.18 an empty section is null; maybeHas reads only the palette
                    if (s == null || !s.maybeHas(st -> st.getBlock() == Blocks.NETHER_PORTAL)) continue;
                    int sy = base + i;
                    for (int y = 0; y < 16; y++)
                        for (int z = 0; z < 16; z++)
                            for (int x = 0; x < 16; x++)
                                if (s.getBlockState(x, y, z).getBlock() == Blocks.NETHER_PORTAL)
                                    blocks.add(World.key((cx << 4) + x, (sy << 4) + y, (cz << 4) + z));
                }
            }
        String dim = Compat.dimension(level), world = Config.world(mc);
        for (Portal p : PortalLegs.frames(blocks, dim)) out.add(world == null ? p : Config.portals.saw(world, p));
        return out;
    }

    /** The portals known in this world, scanned now and remembered. */
    static List<Portal> known(Minecraft mc) {
        scan(mc);
        String world = Config.world(mc);
        return world == null ? List.of() : Config.portals.seen(world);
    }

    // ---- the portals walked through

    private static ClientLevel lastLevel;
    /** The portal the player stood in last tick, null when none. */
    private static Portal lastIn;
    /** A world change from a portal: the portal, and the ticks left to find the player in the exit. */
    private static Portal from;
    private static int fromWait;

    /** Every tick: the portal the player stands in, and after a world change through one, the pair it made. */
    static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) {
            lastLevel = null;
            lastIn = null;
            from = null;
            return;
        }
        if (level != lastLevel) {
            from = lastIn != null && !lastIn.dimension().equals(Compat.dimension(level)) ? lastIn : null;
            fromWait = EXIT_WAIT;
            lastLevel = level;
        }
        Portal in = standingIn(mc);
        String world = Config.world(mc);
        if (in != null && world != null && (lastIn == null || !PortalLegs.near(in, lastIn))) in = Config.portals.saw(world, in);
        lastIn = in;
        if (from != null) {
            if (in != null && world != null) {
                Config.portals.link(world, from, in);
                from = null;
            } else if (--fromWait <= 0) from = null;
        }
    }

    /** The portal the player's feet or head are in, null if none. */
    static Portal standingIn(Minecraft mc) {
        ClientLevel level = mc.level;
        BlockPos feet = mc.player.blockPosition();
        BlockPos at = level.getBlockState(feet).getBlock() == Blocks.NETHER_PORTAL ? feet
                : level.getBlockState(feet.above()).getBlock() == Blocks.NETHER_PORTAL ? feet.above() : null;
        return at == null ? null : frame(level, at);
    }

    /** The portal whose frame holds portal block at: its connected portal blocks (a frame is at most 21 by 21). */
    private static Portal frame(ClientLevel level, BlockPos at) {
        Set<Long> blocks = new HashSet<>();
        ArrayDeque<BlockPos> todo = new ArrayDeque<>();
        todo.add(at);
        blocks.add(World.key(at.getX(), at.getY(), at.getZ()));
        while (!todo.isEmpty() && blocks.size() < 21 * 21) {
            BlockPos p = todo.poll();
            for (BlockPos n : new BlockPos[]{p.east(), p.west(), p.above(), p.below(), p.south(), p.north()}) {
                if (Math.abs(n.getX() - at.getX()) > 21 || Math.abs(n.getY() - at.getY()) > 21 || Math.abs(n.getZ() - at.getZ()) > 21) continue;
                long k = World.key(n.getX(), n.getY(), n.getZ());
                if (blocks.contains(k) || level.getBlockState(n).getBlock() != Blocks.NETHER_PORTAL) continue;
                blocks.add(k);
                todo.add(n);
            }
        }
        return PortalLegs.frames(blocks, Compat.dimension(level)).get(0);
    }

    // ---- #portal

    /** A dimension as said in messages: "overworld", "the nether", else its id. */
    static String name(String dimension) {
        if (PortalLegs.OVERWORLD.equals(dimension)) return "overworld";
        if (PortalLegs.NETHER.equals(dimension)) return "the nether";
        if ("minecraft:the_end".equals(dimension)) return "the end";
        return dimension;
    }

    /** A dimension after "in": "the overworld", "the nether", "the end", else its id. */
    static String place(String dimension) {
        return PortalLegs.OVERWORLD.equals(dimension) ? "the overworld" : name(dimension);
    }

    /** #portal: where a portal where you stand would let out, the portal there, and the nearest portal here. */
    static List<String> calculator(Minecraft mc) {
        List<String> out = new ArrayList<>();
        String here = Compat.dimension(mc.level);
        String there = PortalLegs.OVERWORLD.equals(here) ? PortalLegs.NETHER : PortalLegs.NETHER.equals(here) ? PortalLegs.OVERWORLD : null;
        if (there == null) {
            out.add("minecraft:the_end".equals(here) ? "the end links to no other place" : name(here) + " links to no other place by a nether portal");
            return out;
        }
        int x = Compat.blockX(mc.player), y = Compat.blockY(mc.player), z = Compat.blockZ(mc.player);
        int[] l = PortalLegs.linked(x, y, z, here, there);
        out.add(String.format(Locale.ROOT, "here %d %d %d (%s) → in %s %d %d %d", x, y, z, name(here), name(there), l[0], l[1], l[2]));
        List<Portal> known = known(mc);
        Portal exit = PortalLegs.nearestThere(l, there, known);
        if (exit != null)
            out.add(String.format(Locale.ROOT, "a portal known there: %s, %d blocks off: you come out of it", exit,
                    Math.round(Math.hypot(exit.x() - l[0], exit.z() - l[2]))));
        else out.add("none known within " + PortalLegs.searchRadius(there) + ": the game builds one near there");
        Portal near = null;
        double best = Double.MAX_VALUE;
        for (Portal p : known) {
            if (!p.dimension().equals(here)) continue;
            double d = Math.sqrt(mc.player.distanceToSqr(p.x() + 0.5, p.y(), p.z() + 0.5));
            if (d < best) {
                best = d;
                near = p;
            }
        }
        out.add(near == null ? "no portal known here (none in the loaded chunks)"
                : String.format(Locale.ROOT, "nearest portal here: %s (%d blocks)", near, Math.round(best)));
        return out;
    }
}
