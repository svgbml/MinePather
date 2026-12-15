package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.io.MapFile;
import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.World;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Copies a box of the client world into a core {@link World}, with the game's own collision shapes. */
final class Snapshot {
    final World world = new World();
    /** {minX, minY, minZ, maxX, maxY, maxZ} actually copied. */
    final int[] bounds;
    /** Where the hostile mobs (monster.Enemy) in the box stood, x, y, z of their feet: see PlanSettings.mobs. */
    final List<double[]> mobs = new ArrayList<>();

    /** Copies the area between two corners; unloaded chunks are left out (they read as air). */
    Snapshot(ClientLevel level, int x1, int y1, int z1, int x2, int y2, int z2) {
        this(level, x1, y1, z1, x2, y2, z2, null);
    }

    /**
     * As above; with doors (else null), every door, fence gate and hatch a hand opens and those settings let the route
     * open is copied open (see core Doors): the planner plans through them and the driver opens them on the way.
     */
    Snapshot(ClientLevel level, int x1, int y1, int z1, int x2, int y2, int z2, PlanSettings doors) {
        this(level, x1, y1, z1, x2, y2, z2, doors, java.util.Set.of());
    }

    /** As above, but the doors and gates at shut (BlockPos.asLong) stay as they are: one under a goal is stood on. */
    Snapshot(ClientLevel level, int x1, int y1, int z1, int x2, int y2, int z2, PlanSettings doors, java.util.Set<Long> shut) {
        this(level, x1, y1, z1, x2, y2, z2, doors, shut, false);
    }

    /**
     * As above; with toSurface, every column is copied up to its top block too, however high (see core
     * PlanArea.preview: a hill cut off at the box's top is a floor that isn't there). bounds then reach that high.
     * <p>
     * It copies by chunk section, from {@link SnapshotCache}: only sections that changed since they were last read
     * are read from the game. With {@code -Dminepather.checkSnapshot=true} the copy is made block by block too, and
     * the first difference is logged.
     */
    Snapshot(ClientLevel level, int x1, int y1, int z1, int x2, int y2, int z2, PlanSettings doors, java.util.Set<Long> shut,
             boolean toSurface) {
        this(level, x1, y1, z1, x2, y2, z2, doors, shut, toSurface, false);
        if (CHECK) check(perBlock(level, x1, y1, z1, x2, y2, z2, doors, shut, toSurface));
    }

    /** The copy as it was made before {@link SnapshotCache}: block by block, straight from the game. */
    static Snapshot perBlock(ClientLevel level, int x1, int y1, int z1, int x2, int y2, int z2, PlanSettings doors,
                             java.util.Set<Long> shut, boolean toSurface) {
        return new Snapshot(level, x1, y1, z1, x2, y2, z2, doors, shut, toSurface, true);
    }

    private Snapshot(ClientLevel level, int x1, int y1, int z1, int x2, int y2, int z2, PlanSettings doors, java.util.Set<Long> shut,
                     boolean toSurface, boolean perBlock) {
        int minY = Math.max(Math.min(y1, y2), Compat.minY(level));
        int maxY = Math.min(Math.max(y1, y2), Compat.maxY(level));
        bounds = new int[]{Math.min(x1, x2), minY, Math.min(z1, z2), Math.max(x1, x2), maxY, Math.max(z1, z2)};
        world.minY = Compat.minY(level);
        boolean commands = perBlock ? copyPerBlock(level, minY, maxY, doors, shut, toSurface)
                : copyBySection(level, minY, maxY, doors, shut, toSurface);
        if (commands) addTriggers(level);
        addEntities(level);
    }


    /**
     * The boxes of the entities in the box that the player bumps into like blocks (Entity.canCollideWith: boats,
     * shulkers, from 1.21.6 happy ghasts), as World.entityBoxes, after the blocks so they go into the fingerprint.
     * They are copied here, on the game's thread, as they stand: the plan sees them where they were.
     */
    private void addEntities(ClientLevel level) {
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (player == null) return;
        AABB area = new AABB(bounds[0], bounds[1], bounds[2], bounds[3] + 1, bounds[4] + 1, bounds[5] + 1);
        List<Box> boxes = new ArrayList<>();
        for (net.minecraft.world.entity.Entity e : level.getEntities(player, area, x -> true)) {
            if (player.canCollideWith(e)) {
                AABB b = e.getBoundingBox();
                boxes.add(new Box(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ));
            }
            if (e instanceof net.minecraft.world.entity.monster.Enemy && e.isAlive()) mobs.add(new double[]{e.getX(), e.getY(), e.getZ()});
        }
        world.entityBoxes(boxes);
    }

    /**
     * Hands the world the open sky over the copied columns (World.surface), from the game: for a surface goal. The
     * copy may stop below a column's top, and a hill cut off there would look like open sky.
     */
    Snapshot withSurface(ClientLevel level) {
        int sx = bounds[3] - bounds[0] + 1, sz = bounds[5] - bounds[2] + 1;
        int[] tops = new int[sx * sz];
        for (int ix = 0; ix < sx; ix++)
            for (int iz = 0; iz < sz; iz++) tops[ix * sz + iz] = surfaceY(level, bounds[0] + ix, bounds[2] + iz);
        world.surface(bounds[0], bounds[2], sx, sz, tops);
        return this;
    }

    /**
     * World.surfaceY as the game has it: the MOTION_BLOCKING heightmap, or a block lower than that where the top
     * block is lower than a full one or a fluid (the feet stand in a bottom slab or at the top of the water).
     */
    static int surfaceY(ClientLevel level, int x, int z) {
        int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        if (h <= Compat.minY(level)) return h;
        BlockPos top = new BlockPos(x, h - 1, z);
        var st = level.getBlockState(top);
        if (!st.getFluidState().isEmpty()) return h - 1;
        var shape = st.getCollisionShape(level, top);
        return !shape.isEmpty() && shape.max(net.minecraft.core.Direction.Axis.Y) < 1 ? h - 1 : h;
    }

    /** A world with no blocks whose open sky (World.surfaceY) is the game's: a goal's nearest block before a snapshot. */
    static World sky(ClientLevel level) {
        return new World() {
            @Override
            public int surfaceY(int x, int z) {
                return Snapshot.surfaceY(level, x, z);
            }
        };
    }

    /** Whether -Dminepather.checkSnapshot=true: each snapshot is checked against the block by block copy. */
    static final boolean CHECK = Boolean.getBoolean("minepather.checkSnapshot");

    /** The highest block y copied in column (x, z): maxY, or with toSurface the column's top if higher. */
    private static int top(ClientLevel level, int x, int z, int maxY, boolean toSurface) {
        return toSurface ? Math.max(maxY, Math.min(level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, Compat.maxY(level))) : maxY;
    }

    /** The copy block by block; whether a command block was copied. */
    private boolean copyPerBlock(ClientLevel level, int minY, int maxY, PlanSettings doors, java.util.Set<Long> shut,
                                 boolean toSurface) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        Map<net.minecraft.world.level.block.state.BlockState, BlockState> converted = new HashMap<>();
        // the fingerprint: every block state has its own number in the game
        long key = 1469598103934665603L;
        boolean commands = false;
        for (int x = bounds[0]; x <= bounds[3]; x++)
            for (int z = bounds[2]; z <= bounds[5]; z++) {
                if (!Compat.loaded(level, x >> 4, z >> 4)) continue;
                int top = top(level, x, z, maxY, toSurface);
                bounds[4] = Math.max(bounds[4], top);
                for (int y = minY; y <= top; y++) {
                    pos.set(x, y, z);
                    var st = level.getBlockState(pos);
                    if (st.isAir()) continue;
                    // the fingerprint below is taken of the open state too, so a door the driver opens changes nothing
                    if (doors != null && !shut.contains(pos.asLong())) st = opened(level, pos, st, doors);
                    // shapes of offset blocks (bamboo, dripstone) depend on the position, so those are never shared
                    world.set(x, y, z, Compat.hasOffset(st) ? build(level, pos, st) : converted.computeIfAbsent(st, s -> build(level, pos, s)));
                    if (st.getBlock() instanceof net.minecraft.world.level.block.CommandBlock) commands = true;
                    key = (key ^ pos.asLong()) * 1099511628211L;
                    key = (key ^ net.minecraft.world.level.block.Block.getId(st)) * 1099511628211L;
                }
            }
        world.contentKey = key == 0 ? 1 : key;
        return commands;
    }

    /**
     * The copy by chunk section: each loaded section with blocks in the box comes from SnapshotCache and goes into the
     * world whole (World.putSection), with the slots outside the box left out. Everything above a column's top is air,
     * so whole sections up to the highest top hold what the block by block copy holds; the slots above a column's own
     * top are left out all the same, so the two copies are equal even where the game's heightmap is behind.
     * <p>
     * Doors are opened here on every copy, never kept: that depends on the settings, on shut and on the block below.
     * The fingerprint is FNV-1a over each section's key and the sum of {@link #mix} over its blocks (the opened state
     * for an opened door), so it can be summed per section and patched for doors, and is still exact per state.
     * Whether a command block was copied.
     */
    private boolean copyBySection(ClientLevel level, int minY, int maxY, PlanSettings doors, java.util.Set<Long> shut,
                                  boolean toSurface) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockState[] buf = new BlockState[4096];
        int[] tops = new int[256];
        int base = Compat.minY(level) >> 4;
        long key = 1469598103934665603L;
        boolean commands = false;
        for (int cx = bounds[0] >> 4; cx <= bounds[3] >> 4; cx++)
            for (int cz = bounds[2] >> 4; cz <= bounds[5] >> 4; cz++) {
                if (!Compat.loaded(level, cx, cz)) continue;
                // the part of the chunk in the box, and each column's top
                int xa = Math.max(bounds[0], cx << 4), xb = Math.min(bounds[3], cx << 4 | 15);
                int za = Math.max(bounds[2], cz << 4), zb = Math.min(bounds[5], cz << 4 | 15);
                boolean allColumns = xa == cx << 4 && xb == (cx << 4 | 15) && za == cz << 4 && zb == (cz << 4 | 15);
                int lowTop = Integer.MAX_VALUE, highTop = Integer.MIN_VALUE;
                for (int x = xa; x <= xb; x++)
                    for (int z = za; z <= zb; z++) {
                        int t = top(level, x, z, maxY, toSurface);
                        tops[(z & 15) << 4 | (x & 15)] = t;
                        lowTop = Math.min(lowTop, t);
                        highTop = Math.max(highTop, t);
                    }
                bounds[4] = Math.max(bounds[4], highTop);
                LevelChunkSection[] sections = level.getChunk(cx, cz).getSections();
                for (int sy = minY >> 4; sy <= highTop >> 4; sy++) {
                    int i = sy - base;
                    if (i < 0 || i >= sections.length || Compat.onlyAir(sections[i])) continue;
                    SnapshotCache.Entry e = SnapshotCache.get(level, cx, sy, cz, sections[i]);
                    int y0 = sy << 4;
                    int ya = Math.max(minY, y0), yb = y0 + 15;
                    long sum;
                    if (allColumns && ya == y0 && lowTop >= yb) {
                        for (int s = 0; s < 4096; s++) buf[s] = e.palette[e.idx[s]];
                        sum = e.sum;
                    } else {
                        java.util.Arrays.fill(buf, null);
                        sum = 0;
                        for (int x = xa; x <= xb; x++)
                            for (int z = za; z <= zb; z++) {
                                int to = Math.min(yb, tops[(z & 15) << 4 | (x & 15)]);
                                for (int y = ya; y <= to; y++) {
                                    int s = (y & 15) << 8 | (z & 15) << 4 | (x & 15);
                                    int k = e.idx[s];
                                    if (k == 0) continue;
                                    buf[s] = e.palette[k];
                                    sum += mix(s, e.ids[k]);
                                }
                            }
                    }
                    if (doors != null)
                        for (short s : e.doors) {
                            if (buf[s] == null) continue; // outside the box
                            pos.set(cx << 4 | (s & 15), y0 + (s >> 8), cz << 4 | (s >> 4 & 15));
                            if (shut.contains(pos.asLong())) continue;
                            var st = e.game[e.idx[s]];
                            var o = opened(level, pos, st, doors);
                            if (o == st) continue;
                            buf[s] = SnapshotCache.state(level, pos, o);
                            sum += mix(s, net.minecraft.world.level.block.Block.getId(o)) - mix(s, e.ids[e.idx[s]]);
                        }
                    for (short s : e.commands) commands |= buf[s] != null;
                    world.putSection(cx, sy, cz, buf);
                    key = (key ^ World.key(cx, sy, cz)) * 1099511628211L;
                    key = (key ^ sum) * 1099511628211L;
                }
            }
        world.contentKey = key == 0 ? 1 : key;
        return commands;
    }

    /** A block's part of a section's fingerprint: its slot and its state's number in the game, mixed (SplitMix64). */
    static long mix(int slot, int id) {
        long z = (long) slot << 32 | (id & 0xFFFFFFFFL);
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    /** Logs the first difference between this copy and the block by block one, if any (see {@link #CHECK}). */
    private void check(Snapshot old) {
        if (!java.util.Arrays.equals(bounds, old.bounds)) {
            System.out.println("[MinePather] snapshot check: bounds " + java.util.Arrays.toString(bounds) + " by section, "
                    + java.util.Arrays.toString(old.bounds) + " block by block");
            return;
        }
        Map<Long, BlockState> a = world.blocks(), b = old.world.blocks();
        for (var e : b.entrySet()) {
            BlockState s = a.get(e.getKey());
            if (!e.getValue().equals(s)) {
                System.out.println("[MinePather] snapshot check: at " + at(e.getKey()) + " " + s + " by section, "
                        + e.getValue() + " block by block");
                return;
            }
        }
        if (a.size() != b.size())
            for (var e : a.entrySet())
                if (!b.containsKey(e.getKey())) {
                    System.out.println("[MinePather] snapshot check: at " + at(e.getKey()) + " " + e.getValue()
                            + " by section, air block by block");
                    return;
                }
    }

    private static String at(long k) {
        return World.keyX(k) + " " + World.keyY(k) + " " + World.keyZ(k);
    }

    /**
     * The map's buttons and plates that teleport or give effects (see Trigger), from what its command blocks say.
     * Only the server knows that, so this works in singleplayer, where it asks the game's own server (on its thread,
     * which takes at most a tick); on a multiplayer server the planner doesn't know about them.
     */
    private void addTriggers(ClientLevel level) {
        MapFile.addTriggers(world, commands(level, bounds));
    }

    /**
     * What the command blocks in a box say, asked of the game's own server in singleplayer (on its thread, which
     * takes at most a tick); null on a multiplayer server, which doesn't tell clients.
     */
    static List<MapFile.Command> commands(ClientLevel level, int[] b) {
        var server = net.minecraft.client.Minecraft.getInstance().getSingleplayerServer();
        var sl = server == null ? null : server.getLevel(level.dimension());
        if (sl == null) return null;
        try {
            return server.submit(() -> {
                List<MapFile.Command> out = new ArrayList<>();
                for (int cx = b[0] >> 4; cx <= b[3] >> 4; cx++)
                    for (int cz = b[2] >> 4; cz <= b[5] >> 4; cz++) {
                        var chunk = sl.getChunkSource().getChunkNow(cx, cz);
                        if (chunk == null) continue;
                        for (var be : chunk.getBlockEntities().values()) {
                            BlockPos p = be.getBlockPos();
                            if (be instanceof net.minecraft.world.level.block.entity.CommandBlockEntity cb
                                    && p.getX() >= b[0] && p.getX() <= b[3] && p.getY() >= b[1] && p.getY() <= b[4]
                                    && p.getZ() >= b[2] && p.getZ() <= b[5])
                                out.add(new MapFile.Command(p.getX(), p.getY(), p.getZ(), cb.getCommandBlock().getCommand(),
                                        cb.isAutomatic() || cb.isPowered()));
                        }
                    }
                return out;
            }).get(2, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception e) {
            return null; // no triggers then: the planner just won't use them
        }
    }

    /**
     * Reads blocks straight from the client world, with the game's own hitboxes, for exports too big to copy first.
     * Works the same in singleplayer and on a server: it only sees the chunks the client has loaded.
     * Air and unloaded chunks read as null (air). Use it on the game thread only.
     */
    static MapFile.Source source(ClientLevel level) {
        return source(level, null, java.util.Set.of());
    }

    /** As above; with doors, the doors, gates and hatches they open read open, as in the constructor, but those at shut (BlockPos.asLong) stay as they are. */
    static MapFile.Source source(ClientLevel level, PlanSettings doors, java.util.Set<Long> shut) {
        Map<net.minecraft.world.level.block.state.BlockState, BlockState> cache = new HashMap<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        return (x, y, z) -> {
            if (!Compat.loaded(level, x >> 4, z >> 4)) return null;
            var st = level.getBlockState(pos.set(x, y, z));
            if (st.isAir()) return null;
            if (doors != null && !shut.contains(pos.asLong())) st = opened(level, pos, st, doors);
            return Compat.hasOffset(st) ? build(level, pos, st) : cache.computeIfAbsent(st, s -> build(level, pos, s));
        };
    }

    /** Every kind of door, gate and hatch on: what Doors.openable says of a kind, whatever its toggle. */
    private static final PlanSettings ALL_DOORS = new PlanSettings();

    /** st (at pos) open, if it is a door, fence gate or hatch a hand opens and doors let the route open (core Doors decides). */
    static net.minecraft.world.level.block.state.BlockState opened(ClientLevel level, BlockPos pos,
                                                                   net.minecraft.world.level.block.state.BlockState st, PlanSettings doors) {
        var open = net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN;
        if (!st.hasProperty(open)) return st;
        var below = level.getBlockState(pos.below());
        BlockState mine = new BlockState(name(st), null, null), under = below.isAir() ? null : new BlockState(name(below), null, null);
        if (!io.github.svgbml.minepather.core.plan.Doors.openable(mine, under, doors)) {
            // this edition never opens one: a kind switched off (#toggle doors, gates, trapdoors) is a wall, also when it stands open
            if (st.getValue(open) && io.github.svgbml.minepather.core.plan.Doors.openable(mine, under, ALL_DOORS)) return st.setValue(open, false);
            return st;
        }
        return st.getValue(open) ? st : st.setValue(open, true);
    }

    static BlockState build(ClientLevel level, BlockPos pos, net.minecraft.world.level.block.state.BlockState st) {
        return new BlockState(name(st), props(st), boxes(st, level, pos));
    }

    static String name(net.minecraft.world.level.block.state.BlockState st) {
        return Compat.blockId(st.getBlock());
    }

    static Map<String, String> props(net.minecraft.world.level.block.state.BlockState st) {
        Map<String, String> props = new LinkedHashMap<>();
        for (Map.Entry<Property<?>, Comparable<?>> e : st.getValues().entrySet()) {
            props.put(e.getKey().getName(), valueName(e.getKey(), e.getValue()));
        }
        return props;
    }

    /** The game's collision boxes for the state at pos, local to the block. */
    static List<Box> boxes(net.minecraft.world.level.block.state.BlockState st, BlockGetter level, BlockPos pos) {
        List<Box> boxes = new ArrayList<>();
        for (AABB b : st.getCollisionShape(level, pos).toAabbs()) {
            boxes.add(new Box(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ));
        }
        return boxes;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Comparable<T>> String valueName(Property<T> p, Comparable<?> v) {
        return p.getName((T) v);
    }
}
