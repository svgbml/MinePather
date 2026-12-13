package io.github.svgbml.minepather;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.function.Predicate;

/**
 * Show barriers: barrier blocks near you get a faint red box on their hitbox (drawn by PathRender), so a parkour map's
 * invisible walls and ceilings show up without holding anything. B toggles it.
 * <p>
 * The look around goes by chunk section and skips every section whose palette has no barrier, so it can reach far.
 * A barrier stays shown until a look around that covers it finds it gone, or it is well out of range: the edge of
 * the range doesn't follow you around, and a wall you run along stays where it is.
 */
final class Barriers {
    private Barriers() {
    }

    /** How far around the player it looks, in blocks (whole chunk sections, so a little further at the corners). */
    static final int RADIUS = 64, HEIGHT = 48;
    /** At most this many boxes (the nearest), so a map walled in barriers doesn't slow the game down. */
    static final int MAX = 8192;

    private static final Predicate<BlockState> BARRIER = s -> s.getBlock() == Blocks.BARRIER;

    static boolean on;
    /** The barriers shown, as packed BlockPos: PathRender draws a box on each. */
    static LongOpenHashSet solid = new LongOpenHashSet();
    private static int wait;

    static void toggle() {
        on = !on;
        wait = 0;
        solid = new LongOpenHashSet();
    }

    static void tick(Minecraft mc) {
        if (!on || mc.player == null || mc.level == null) return;
        if (wait-- <= 0) {
            wait = 10; // look around again twice a second
            solid = scan(mc, BARRIER, solid, RADIUS, HEIGHT);
        }
    }

    /**
     * The blocks that {@code match} within {@code radius} blocks of the player across and {@code height} up and down,
     * in loaded chunks (sections whose palette has none skipped), plus those of {@code before} outside the sections
     * looked at that are still within radius + 32; at most {@link #MAX}, the nearest.
     */
    static LongOpenHashSet scan(Minecraft mc, Predicate<BlockState> match, LongOpenHashSet before, int radius, int height) {
        int keep = radius + 32;
        int px = Compat.blockX(mc.player), py = Compat.blockY(mc.player), pz = Compat.blockZ(mc.player);
        int minY = Compat.minY(mc.level), base = minY >> 4;
        int sy0 = Math.max(minY, py - height) >> 4, sy1 = Math.min(Compat.maxY(mc.level), py + height) >> 4;
        int cx0 = (px - radius) >> 4, cx1 = (px + radius) >> 4, cz0 = (pz - radius) >> 4, cz1 = (pz + radius) >> 4;
        LongOpenHashSet next = new LongOpenHashSet();
        // keep what was found before outside the sections looked at now, while it is near enough
        for (long at : before) {
            int x = BlockPos.getX(at), y = BlockPos.getY(at), z = BlockPos.getZ(at);
            boolean looked = (x >> 4) >= cx0 && (x >> 4) <= cx1 && (z >> 4) >= cz0 && (z >> 4) <= cz1
                    && (y >> 4) >= sy0 && (y >> 4) <= sy1;
            if (!looked && Math.abs(x - px) <= keep && Math.abs(z - pz) <= keep && Math.abs(y - py) <= keep)
                next.add(at);
        }
        for (int cx = cx0; cx <= cx1; cx++)
            for (int cz = cz0; cz <= cz1; cz++) {
                if (!Compat.loaded(mc.level, cx, cz)) continue;
                LevelChunkSection[] sections = mc.level.getChunk(cx, cz).getSections();
                for (int sy = sy0; sy <= sy1; sy++) {
                    int i = sy - base;
                    if (i < 0 || i >= sections.length) continue;
                    LevelChunkSection s = sections[i];
                    // before 1.18 an empty section is null; maybeHas reads only the palette
                    if (s == null || !s.maybeHas(match)) continue;
                    for (int y = 0; y < 16; y++)
                        for (int z = 0; z < 16; z++)
                            for (int x = 0; x < 16; x++)
                                if (match.test(s.getBlockState(x, y, z)))
                                    next.add(BlockPos.asLong((cx << 4) + x, (sy << 4) + y, (cz << 4) + z));
                }
            }
        return next.size() > MAX ? nearest(next, px, py, pz) : next;
    }

    /** The {@link #MAX} of these nearest to px py pz. */
    private static LongOpenHashSet nearest(LongOpenHashSet all, int px, int py, int pz) {
        long[] at = all.toLongArray();
        // sort keys: the squared distance above, the index below
        long[] key = new long[at.length];
        for (int i = 0; i < at.length; i++) {
            long dx = BlockPos.getX(at[i]) - px, dy = BlockPos.getY(at[i]) - py, dz = BlockPos.getZ(at[i]) - pz;
            key[i] = (dx * dx + dy * dy + dz * dz) << 32 | i;
        }
        java.util.Arrays.sort(key);
        LongOpenHashSet kept = new LongOpenHashSet(MAX);
        for (int i = 0; i < MAX; i++) kept.add(at[(int) key[i]]);
        return kept;
    }
}
