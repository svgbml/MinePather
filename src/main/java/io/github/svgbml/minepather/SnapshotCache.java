package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.World;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The client world's chunk sections as {@link Snapshot} copies them, kept between plans: a replan reads from the game
 * only the sections that changed. mixin.ChunkSetBlockMixin drops the section a block changes in (a single block, a
 * section update packet, the client's own guesses), and Fabric's chunk load and unload events drop whole chunks (a
 * new chunk, one sent again in place). Another level drops it all.
 * <p>
 * Game thread only. At most {@link #MAX} sections are kept, the least recently used dropped first.
 */
public final class SnapshotCache {
    private SnapshotCache() {
    }

    /** At most this many sections, about 8 KB each. */
    static final int MAX = 4096;

    /** One section, converted: a palette index per slot, 0 for air. */
    static final class Entry {
        /** Slot order as World.putSection's: {@code (y & 15) << 8 | (z & 15) << 4 | (x & 15)}. */
        final short[] idx;
        /** Per palette index (0 is air, null): the core state, the game's state and its Block.getId. */
        final BlockState[] palette;
        final net.minecraft.world.level.block.state.BlockState[] game;
        final int[] ids;
        /** Slots holding a door, fence gate or hatch that is shut (Snapshot may copy it open). */
        final short[] doors;
        /** Slots holding a command block. */
        final short[] commands;
        /** The sum of Snapshot.mix over every block, for a section copied whole. */
        final long sum;

        Entry(short[] idx, BlockState[] palette, net.minecraft.world.level.block.state.BlockState[] game, int[] ids,
              short[] doors, short[] commands, long sum) {
            this.idx = idx;
            this.palette = palette;
            this.game = game;
            this.ids = ids;
            this.doors = doors;
            this.commands = commands;
            this.sum = sum;
        }
    }

    private static WeakReference<ClientLevel> level = new WeakReference<>(null);
    private static final Map<Long, Entry> entries = new LinkedHashMap<>(1024, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, SnapshotCache.Entry> eldest) {
            return size() > MAX;
        }
    };
    /** The game's states (not those with an offset) as core states, shared by every section. */
    private static final Map<net.minecraft.world.level.block.state.BlockState, BlockState> states = new IdentityHashMap<>();
    /**
     * When a section (by World.key) or a whole chunk (by World.key(cx, 0, cz)) last changed, as {@link #counter}
     * then: a chunk load is one entry, not one per section.
     */
    private static final Long2LongOpenHashMap sectionVersions = new Long2LongOpenHashMap(), chunkVersions = new Long2LongOpenHashMap();
    private static long counter;

    /** The section (cx, cy, cz) of level, s being the game's: the one kept, or s converted now and kept. */
    static Entry get(ClientLevel cl, int cx, int cy, int cz, LevelChunkSection s) {
        use(cl);
        long k = World.key(cx, cy, cz);
        Entry e = entries.get(k);
        if (e == null) {
            e = convert(cl, cx, cy, cz, s);
            entries.put(k, e);
        }
        return e;
    }

    /** A block in section (cx, cy, cz) is about to change. Called by mixin.ChunkSetBlockMixin. */
    public static void dirty(ClientLevel cl, int cx, int cy, int cz) {
        if (cl != level.get()) return; // nothing kept of another level
        long k = World.key(cx, cy, cz);
        entries.remove(k);
        sectionVersions.put(k, ++counter);
    }

    /** Chunk (cx, cz) was loaded, sent again or unloaded. */
    static void dropChunk(ClientLevel cl, int cx, int cz) {
        if (cl != level.get()) return;
        int lo = Compat.minY(cl) >> 4, hi = Compat.maxY(cl) >> 4;
        for (int cy = lo; cy <= hi; cy++) entries.remove(World.key(cx, cy, cz));
        chunkVersions.put(World.key(cx, 0, cz), ++counter);
    }

    /**
     * When section (cx, cy, cz) last changed: an answer worked out from it holds while this stays the same. 0 for a
     * section that hasn't changed since this level was first asked about.
     */
    static long version(ClientLevel cl, int cx, int cy, int cz) {
        use(cl);
        return Math.max(sectionVersions.get(World.key(cx, cy, cz)), chunkVersions.get(World.key(cx, 0, cz)));
    }

    /** Starts over for another level. The counter goes on, so a version is never given twice. */
    private static void use(ClientLevel cl) {
        if (cl == level.get()) return;
        level = new WeakReference<>(cl);
        entries.clear();
        states.clear();
        sectionVersions.clear();
        chunkVersions.clear();
    }

    /** The game state st at pos as a core state: shared, unless its shape moves with the position (bamboo). */
    static BlockState state(ClientLevel cl, BlockPos pos, net.minecraft.world.level.block.state.BlockState st) {
        if (Compat.hasOffset(st)) return Snapshot.build(cl, pos, st);
        BlockState c = states.get(st);
        if (c == null) states.put(st, c = Snapshot.build(cl, pos, st));
        return c;
    }

    private static Entry convert(ClientLevel cl, int cx, int cy, int cz, LevelChunkSection s) {
        short[] idx = new short[4096];
        List<BlockState> palette = new ArrayList<>();
        List<net.minecraft.world.level.block.state.BlockState> game = new ArrayList<>();
        int[] ids = new int[16];
        palette.add(null);
        game.add(null);
        Map<net.minecraft.world.level.block.state.BlockState, Integer> local = new IdentityHashMap<>();
        short[] doors = new short[16], commands = new short[0];
        int nDoors = 0;
        long sum = 0;
        var open = net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        // runs of one state are common (stone, dirt, water): the last one is looked up once
        net.minecraft.world.level.block.state.BlockState last = null;
        int lastIdx = 0;
        for (int i = 0; i < 4096; i++) {
            var st = s.getBlockState(i & 15, i >> 8, i >> 4 & 15);
            int k;
            if (st == last) {
                k = lastIdx;
            } else {
                if (st.isAir()) continue;
                boolean offset = Compat.hasOffset(st);
                Integer at = offset ? null : local.get(st);
                if (at != null) {
                    k = at;
                } else {
                    // an offset state's shape moves with the position: an entry per slot
                    k = palette.size();
                    pos.set((cx << 4) + (i & 15), (cy << 4) + (i >> 8), (cz << 4) + (i >> 4 & 15));
                    palette.add(state(cl, pos, st));
                    game.add(st);
                    if (k == ids.length) ids = java.util.Arrays.copyOf(ids, k * 2);
                    ids[k] = net.minecraft.world.level.block.Block.getId(st);
                    if (!offset) local.put(st, k);
                }
                last = offset ? null : st;
                lastIdx = k;
                if (st.hasProperty(open) && !st.getValue(open)) {
                    if (nDoors == doors.length) doors = java.util.Arrays.copyOf(doors, nDoors * 2);
                    doors[nDoors++] = (short) i;
                    last = null; // each door slot is listed
                }
                if (st.getBlock() instanceof net.minecraft.world.level.block.CommandBlock) {
                    commands = java.util.Arrays.copyOf(commands, commands.length + 1);
                    commands[commands.length - 1] = (short) i;
                    last = null;
                }
            }
            idx[i] = (short) k;
            sum += Snapshot.mix(i, ids[k]);
        }
        return new Entry(idx, palette.toArray(new BlockState[0]),
                game.toArray(new net.minecraft.world.level.block.state.BlockState[0]),
                java.util.Arrays.copyOf(ids, palette.size()), java.util.Arrays.copyOf(doors, nDoors), commands, sum);
    }
}
