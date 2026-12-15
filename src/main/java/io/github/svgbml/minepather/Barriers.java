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
 * invisible walls and ceilings show up without holding anything; light blocks get a yellow one and structure voids a
 * grey one, and the world border shows as a grid where you are near it. B toggles it.
 * <p>
 * The look around goes by chunk section and skips every section whose palette has none of the three, so it can reach
 * far. A block stays shown until a look around that covers it finds it gone, or it is well out of range: the edge of
 * the range doesn't follow you around, and a wall you run along stays where it is.
 */
final class Barriers {
    private Barriers() {
    }

    /** How far around the player it looks, in blocks (whole chunk sections, so a little further at the corners). */
    static final int RADIUS = 64, HEIGHT = 48;
    /** At most this many boxes (the nearest, of the three kinds together), so a map walled in barriers doesn't slow the game down. */
    static final int MAX = 8192;

    private static final Predicate<BlockState> BARRIER = s -> s.getBlock() == Blocks.BARRIER;
    private static final Predicate<BlockState> VOID = s -> s.getBlock() == Blocks.STRUCTURE_VOID;
    /** What one look around finds: barriers, light blocks and structure voids, split by kind afterwards. */
    private static final Predicate<BlockState> INVISIBLE = s -> BARRIER.test(s) || Compat.isLight(s) || VOID.test(s);

    static boolean on;
    /** The barriers, light blocks and structure voids shown, as packed BlockPos. */
    static LongOpenHashSet solid = new LongOpenHashSet(), lights = new LongOpenHashSet(), voids = new LongOpenHashSet();
    /** What PathRender draws of each, built by each look around that finds them changed; null with none. */
    static Shape shape, lightShape, voidShape;
    private static int wait;

    static void toggle() {
        on = !on;
        wait = 0;
        solid = new LongOpenHashSet();
        lights = new LongOpenHashSet();
        voids = new LongOpenHashSet();
        shape = lightShape = voidShape = null;
    }

    static void tick(Minecraft mc) {
        if (!on || mc.player == null || mc.level == null) return;
        if (wait-- <= 0) {
            wait = 10; // look around again twice a second
            LongOpenHashSet before = new LongOpenHashSet(solid);
            before.addAll(lights);
            before.addAll(voids);
            LongOpenHashSet found = scan(mc, INVISIBLE, before, RADIUS, HEIGHT, RADIUS + 32);
            LongOpenHashSet b = new LongOpenHashSet(), l = new LongOpenHashSet(), v = new LongOpenHashSet();
            BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
            for (long p : found) {
                BlockState st = mc.level.getBlockState(at.set(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p)));
                if (BARRIER.test(st)) b.add(p);
                else if (Compat.isLight(st)) l.add(p);
                else if (VOID.test(st)) v.add(p);
                // kept from before, in a chunk no longer loaded: it stays what it was
                else if (lights.contains(p)) l.add(p);
                else if (voids.contains(p)) v.add(p);
                else b.add(p);
            }
            int ox = Compat.blockX(mc.player), oy = Compat.blockY(mc.player), oz = Compat.blockZ(mc.player);
            if (shape == null || !b.equals(solid)) shape = b.isEmpty() ? null : Shape.of(b, ox, oy, oz);
            if (lightShape == null || !l.equals(lights)) lightShape = l.isEmpty() ? null : Shape.of(l, ox, oy, oz);
            if (voidShape == null || !v.equals(voids)) voidShape = v.isEmpty() ? null : Shape.of(v, ox, oy, oz);
            solid = b;
            lights = l;
            voids = v;
        }
    }

    /**
     * The barriers as lines and see-through faces, ready to draw: built once per look around rather than every frame.
     * Coordinates are offsets from the block (ox, oy, oz), so floats stay exact near the player; PathRender adds the
     * way from the camera to it.
     *
     * @param faces the faces with no barrier beyond them, so a wall glows as one wall: four corners of three floats
     *              each, a hair outside the block
     * @param edges the outline: two ends of three floats each, only where the barriers' surface bends, so a wall has
     *              no lines between its blocks
     */
    record Shape(int ox, int oy, int oz, float[] faces, float[] edges) {
        /** How far outside the block the faces and lines are, so they don't flicker against the world. */
        static final float E = 0.002f;

        static Shape of(LongOpenHashSet solid, int ox, int oy, int oz) {
            it.unimi.dsi.fastutil.floats.FloatArrayList faces = new it.unimi.dsi.fastutil.floats.FloatArrayList();
            it.unimi.dsi.fastutil.floats.FloatArrayList edges = new it.unimi.dsi.fastutil.floats.FloatArrayList();
            // which of the 27 blocks round a barrier are barriers too, by (dx + 1) * 9 + (dy + 1) * 3 + dz + 1
            // (the eight corners are never needed: an edge's blocks all touch it)
            boolean[] near = new boolean[27];
            boolean[] f = new boolean[4];
            int[] at = new int[3], d = new int[3];
            float[] lo = new float[3], hi = new float[3], end = new float[6];
            for (long p : solid) {
                at[0] = BlockPos.getX(p);
                at[1] = BlockPos.getY(p);
                at[2] = BlockPos.getZ(p);
                for (int i = 0; i < 27; i++) {
                    int dx = i / 9 - 1, dy = i / 3 % 3 - 1, dz = i % 3 - 1;
                    near[i] = i == 13 || dx * dy * dz == 0 && solid.contains(BlockPos.asLong(at[0] + dx, at[1] + dy, at[2] + dz));
                }
                lo[0] = at[0] - ox - E;
                lo[1] = at[1] - oy - E;
                lo[2] = at[2] - oz - E;
                for (int a = 0; a < 3; a++) hi[a] = lo[a] + 1 + 2 * E;
                float x0 = lo[0], y0 = lo[1], z0 = lo[2], x1 = hi[0], y1 = hi[1], z1 = hi[2];
                if (!near[10]) add(faces, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1); // bottom
                if (!near[16]) add(faces, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0); // top
                if (!near[12]) add(faces, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0); // north
                if (!near[14]) add(faces, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1); // south
                if (!near[4]) add(faces, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0); // west
                if (!near[22]) add(faces, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1); // east
                // the 12 edges: along axis a, at corner (db, dc) of the other two axes b and c
                for (int a = 0; a < 3; a++) {
                    int b = (a + 1) % 3, c = (a + 2) % 3;
                    for (int db = 0; db < 2; db++)
                        for (int dc = 0; dc < 2; dc++) {
                            // the four blocks round the edge, f[i * 2 + j]: i and j 0 below the edge on b and c, 1 above
                            int n = 0, first = -1;
                            for (int k = 0; k < 4; k++) {
                                d[a] = 0;
                                d[b] = db - 1 + (k >> 1);
                                d[c] = dc - 1 + (k & 1);
                                f[k] = near[(d[0] + 1) * 9 + (d[1] + 1) * 3 + d[2] + 1];
                                if (f[k]) {
                                    n++;
                                    if (first < 0) first = k;
                                }
                            }
                            // a flat stretch (two side by side) or no surface (four) has no line; each line once, by
                            // the first of its blocks
                            boolean diagonal = n == 2 && f[0] == f[3];
                            if (!(n == 1 || n == 3 || diagonal) || first != (1 - db) * 2 + (1 - dc)) continue;
                            float ob = diagonal ? 0 : side(f[0] || f[1], f[2] || f[3], !(f[2] && f[3]));
                            float oc = diagonal ? 0 : side(f[0] || f[2], f[1] || f[3], !(f[1] && f[3]));
                            end[a] = lo[a];
                            end[a + 3] = hi[a];
                            end[b] = end[b + 3] = (db == 0 ? lo[b] + E : hi[b] - E) + ob;
                            end[c] = end[c + 3] = (dc == 0 ? lo[c] + E : hi[c] - E) + oc;
                            edges.addElements(edges.size(), end, 0, 6);
                        }
                }
            }
            return new Shape(ox, oy, oz, faces.toFloatArray(), edges.toFloatArray());
        }

        private static void add(it.unimi.dsi.fastutil.floats.FloatArrayList l, float... v) {
            l.addElements(l.size(), v);
        }

        /**
         * Which way a line moves off the grid on one axis, so it lies on the faces a hair outside the blocks: away from
         * the blocks when they are all on one side (below: up), toward the empty block when three are there.
         */
        private static float side(boolean below, boolean above, boolean emptyAbove) {
            if (below && !above) return E;
            if (above && !below) return -E;
            return emptyAbove ? E : -E;
        }
    }

    /**
     * The blocks that {@code match} within {@code radius} blocks of the player across and {@code height} up and down,
     * in loaded chunks (sections whose palette has none skipped), plus those of {@code before} outside the sections
     * looked at, or in chunks no longer loaded, that are still within {@code keep}; at most {@link #MAX}, the nearest.
     */
    static LongOpenHashSet scan(Minecraft mc, Predicate<BlockState> match, LongOpenHashSet before, int radius, int height, int keep) {
        int px = Compat.blockX(mc.player), py = Compat.blockY(mc.player), pz = Compat.blockZ(mc.player);
        int minY = Compat.minY(mc.level), base = minY >> 4;
        int sy0 = Math.max(minY, py - height) >> 4, sy1 = Math.min(Compat.maxY(mc.level), py + height) >> 4;
        int cx0 = (px - radius) >> 4, cx1 = (px + radius) >> 4, cz0 = (pz - radius) >> 4, cz1 = (pz + radius) >> 4;
        LongOpenHashSet next = new LongOpenHashSet();
        // keep what was found before outside the sections looked at now, while it is near enough
        for (long at : before) {
            int x = BlockPos.getX(at), y = BlockPos.getY(at), z = BlockPos.getZ(at);
            boolean looked = (x >> 4) >= cx0 && (x >> 4) <= cx1 && (z >> 4) >= cz0 && (z >> 4) <= cz1
                    && (y >> 4) >= sy0 && (y >> 4) <= sy1 && Compat.loaded(mc.level, x >> 4, z >> 4);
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
