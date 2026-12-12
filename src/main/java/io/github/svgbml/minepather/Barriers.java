package io.github.svgbml.minepather;

import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Show barriers: barriers, light blocks and structure voids near you get the marker the game itself shows when you
 * hold a barrier or a light block in creative (the item's icon in the middle of the block, turned to the camera), so
 * a parkour map's invisible walls and ceilings show up without holding anything. B toggles it.
 */
final class Barriers {
    private Barriers() {
    }

    /** How far around the player it looks, in blocks. */
    static final int RADIUS = 24, HEIGHT = 16;
    /** At most this many markers, so a map walled in barriers doesn't slow the game down. */
    static final int MAX = 8192;
    /** A marker particle lives 80 ticks; a new one is made a little before the old one goes. */
    private static final int RENEW = 75;

    static boolean on;
    /** The blocks found by the last look around: packed BlockPos -> the tick its marker was made (-1: not yet). */
    private static Long2IntOpenHashMap found = new Long2IntOpenHashMap();
    /** The barriers among them (light blocks and structure voids have no hitbox): PathRender gives these a faint box. */
    static LongOpenHashSet solid = new LongOpenHashSet();
    private static int ticks, wait;

    static void toggle() {
        on = !on;
        wait = 0;
        found = new Long2IntOpenHashMap();
        solid = new LongOpenHashSet();
    }

    static void tick(Minecraft mc) {
        if (!on || mc.player == null || mc.level == null) return;
        ticks++;
        if (wait-- <= 0) {
            wait = 10; // look around again twice a second
            scan(mc);
        }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (Long2IntMap.Entry e : found.long2IntEntrySet()) {
            int made = e.getIntValue();
            if (made >= 0 && ticks - made < RENEW) continue;
            p.set(e.getLongKey());
            BlockState st = mc.level.getBlockState(p);
            if (!kind(st.getBlock())) continue; // gone since the last look
            mark(mc, st, p);
            e.setValue(ticks);
        }
    }

    private static void scan(Minecraft mc) {
        int px = Compat.blockX(mc.player), py = Compat.blockY(mc.player), pz = Compat.blockZ(mc.player);
        int y0 = Math.max(Compat.minY(mc.level), py - HEIGHT), y1 = Math.min(Compat.maxY(mc.level), py + HEIGHT);
        Long2IntOpenHashMap next = new Long2IntOpenHashMap();
        LongOpenHashSet barriers = new LongOpenHashSet();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = px - RADIUS; x <= px + RADIUS && next.size() < MAX; x++)
            for (int z = pz - RADIUS; z <= pz + RADIUS && next.size() < MAX; z++)
                for (int y = y0; y <= y1; y++) {
                    Block b = mc.level.getBlockState(p.set(x, y, z)).getBlock();
                    if (!kind(b)) continue;
                    long at = p.asLong();
                    if (b == Blocks.BARRIER) barriers.add(at);
                    next.put(at, found.containsKey(at) ? found.get(at) : -1); // keep a marker that's still showing
                }
        found = next;
        solid = barriers;
    }

    private static boolean kind(Block b) {
        //? if >=1.17 {
        return b == Blocks.BARRIER || b == Blocks.LIGHT || b == Blocks.STRUCTURE_VOID;
        //?} else {
        /*return b == Blocks.BARRIER || b == Blocks.STRUCTURE_VOID;
        *///?}
    }

    /** The game's own marker in the middle of the block. */
    private static void mark(Minecraft mc, BlockState st, BlockPos p) {
        double x = p.getX() + 0.5, y = p.getY() + 0.5, z = p.getZ() + 0.5;
        //? if >=1.18 {
        mc.level.addAlwaysVisibleParticle(new net.minecraft.core.particles.BlockParticleOption(
                net.minecraft.core.particles.ParticleTypes.BLOCK_MARKER, st), x, y, z, 0, 0, 0);
        //?} else {
        /*// before 1.18 there were separate barrier and light particles, and none for structure voids
        if (st.getBlock() == Blocks.BARRIER)
            mc.level.addAlwaysVisibleParticle(net.minecraft.core.particles.ParticleTypes.BARRIER, x, y, z, 0, 0, 0);
        *///?}
        //? if >=1.17 && <1.18 {
        /*if (st.getBlock() == Blocks.LIGHT)
            mc.level.addAlwaysVisibleParticle(net.minecraft.core.particles.ParticleTypes.LIGHT, x, y, z, 0, 0, 0);
        *///?}
    }
}
