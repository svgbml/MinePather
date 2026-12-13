package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.io.MapFile;
import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.World;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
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

    private final Map<net.minecraft.world.level.block.state.BlockState, BlockState> converted = new HashMap<>();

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
     */
    Snapshot(ClientLevel level, int x1, int y1, int z1, int x2, int y2, int z2, PlanSettings doors, java.util.Set<Long> shut,
             boolean toSurface) {
        int minY = Math.max(Math.min(y1, y2), Compat.minY(level));
        int maxY = Math.min(Math.max(y1, y2), Compat.maxY(level));
        bounds = new int[]{Math.min(x1, x2), minY, Math.min(z1, z2), Math.max(x1, x2), maxY, Math.max(z1, z2)};
        world.minY = Compat.minY(level);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        // the fingerprint: every block state has its own number in the game
        long key = 1469598103934665603L;
        List<int[]> commandBlocks = new ArrayList<>();
        for (int x = bounds[0]; x <= bounds[3]; x++)
            for (int z = bounds[2]; z <= bounds[5]; z++) {
                if (!Compat.loaded(level, x >> 4, z >> 4)) continue;
                int top = toSurface ? Math.max(maxY, Math.min(level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, Compat.maxY(level))) : maxY;
                bounds[4] = Math.max(bounds[4], top);
                for (int y = minY; y <= top; y++) {
                    pos.set(x, y, z);
                    var st = level.getBlockState(pos);
                    if (st.isAir()) continue;
                    // the fingerprint below is taken of the open state too, so a door the driver opens changes nothing
                    if (doors != null && !shut.contains(pos.asLong())) st = opened(level, pos, st, doors);
                    world.set(x, y, z, convert(level, pos, st));
                    if (st.getBlock() instanceof net.minecraft.world.level.block.CommandBlock) commandBlocks.add(new int[]{x, y, z});
                    key = (key ^ pos.asLong()) * 1099511628211L;
                    key = (key ^ net.minecraft.world.level.block.Block.getId(st)) * 1099511628211L;
                }
            }
        world.contentKey = key == 0 ? 1 : key;
        if (!commandBlocks.isEmpty()) addTriggers(level, commandBlocks);
    }

    /**
     * The map's buttons and plates that teleport or give effects (see Trigger), from what its command blocks say.
     * Only the server knows that, so this works in singleplayer, where it asks the game's own server (on its thread,
     * which takes at most a tick); on a multiplayer server the planner doesn't know about them.
     */
    private void addTriggers(ClientLevel level, List<int[]> commandBlocks) {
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

    /** st (at pos) open, if it is a door, fence gate or hatch a hand opens and doors let the route open (core Doors decides). */
    static net.minecraft.world.level.block.state.BlockState opened(ClientLevel level, BlockPos pos,
                                                                   net.minecraft.world.level.block.state.BlockState st, PlanSettings doors) {
        var open = net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN;
        if (!st.hasProperty(open) || st.getValue(open)) return st;
        var below = level.getBlockState(pos.below());
        if (!io.github.svgbml.minepather.core.plan.Doors.openable(new BlockState(name(st), null, null),
                below.isAir() ? null : new BlockState(name(below), null, null), doors)) return st;
        return st.setValue(open, true);
    }

    private BlockState convert(ClientLevel level, BlockPos pos, net.minecraft.world.level.block.state.BlockState st) {
        // shapes of offset blocks (bamboo, dripstone) depend on the position, so those are never cached
        if (Compat.hasOffset(st)) return build(level, pos, st);
        return converted.computeIfAbsent(st, s -> build(level, pos, s));
    }

    private static BlockState build(ClientLevel level, BlockPos pos, net.minecraft.world.level.block.state.BlockState st) {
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
