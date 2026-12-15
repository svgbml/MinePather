package io.github.svgbml.minepather.core.world;

import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * World queries the physics and the planner lean on, timed. Args: a mode, then its numbers.
 * <ul>
 * <li>{@code triggers [ticks] [reps]}: 64 players run about a floor with 400 plates and buttons, ticks/s per rep.</li>
 * <li>{@code edit [edits] [reps]}: blocks set on 256 x 256 terrain, each followed by a collision test, ns per pair.</li>
 * <li>{@code far [calls] [reps]}: collision boxes in two clusters 80,000 blocks apart, ns per call.</li>
 * <li>{@code copy [reps]}: the client's snapshot of a 256 x 256 box, played on a core world standing in for the game's:
 * block by block (set), and by section (putSection) from kept sections (warm) and from sections read now (cold); ms
 * each.</li>
 * </ul>
 */
final class WorldBench {
    public static void main(String[] a) {
        String mode = a.length > 0 ? a[0] : "triggers";
        switch (mode) {
            case "triggers" -> triggers(a.length > 1 ? Integer.parseInt(a[1]) : 200_000, a.length > 2 ? Integer.parseInt(a[2]) : 5);
            case "edit" -> edit(a.length > 1 ? Integer.parseInt(a[1]) : 10_000, a.length > 2 ? Integer.parseInt(a[2]) : 5);
            case "far" -> far(a.length > 1 ? Integer.parseInt(a[1]) : 1_000_000, a.length > 2 ? Integer.parseInt(a[2]) : 5);
            case "copy" -> copy(a.length > 1 ? Integer.parseInt(a[1]) : 10);
            default -> throw new IllegalArgumentException("modes: triggers, edit, far, copy");
        }
    }

    /**
     * A 128 x 128 stone floor with 400 triggers: plates that give speed for two seconds, and floor buttons that send
     * you elsewhere on the floor. 64 players sprint about it, turning now and then, jumping and pressing the use key
     * now and then, each tick on its own.
     */
    static void triggers(int ticks, int reps) {
        World w = new World().fill(0, 63, 0, 127, 63, 127, "stone");
        Random r = new Random(1);
        for (int k = 0; k < 400; k++) {
            int x = 2 + r.nextInt(124), z = 2 + r.nextInt(124);
            if (k % 2 == 0) {
                w.triggers.add(new Trigger(x, 64, z, x, 64, z, null, null, List.of(new Trigger.Effect("speed", 1, 40))));
            } else {
                double[] to = {2 + r.nextInt(124) + 0.5, 64, 2 + r.nextInt(124) + 0.5};
                w.triggers.add(new Trigger(x - 2, 63, z - 2, x + 2, 65, z + 2, new int[]{x, 64, z}, to, List.of()));
            }
        }
        for (int rep = 0; rep < reps; rep++) {
            Random q = new Random(2);
            List<PlayerSim> players = new ArrayList<>();
            float[] yaws = new float[64];
            for (int i = 0; i < 64; i++) {
                yaws[i] = q.nextInt(360);
                players.add(new PlayerSim(w, 2 + q.nextInt(124) + 0.5, 64, 2 + q.nextInt(124) + 0.5, yaws[i]));
            }
            int fired = 0;
            long t0 = System.nanoTime();
            for (int t = 0; t < ticks; t++) {
                int i = t & 63;
                PlayerSim p = players.get(i);
                if (q.nextInt(20) == 0) yaws[i] += q.nextInt(90) - 45;
                p.tick(new Inputs(true, false, false, false, q.nextInt(15) == 0, false, true, q.nextInt(10) == 0, yaws[i]));
                if (p.y < 60) { // off the edge: back onto the floor
                    p = new PlayerSim(w, 2 + q.nextInt(124) + 0.5, 64, 2 + q.nextInt(124) + 0.5, yaws[i]);
                    players.set(i, p);
                }
            }
            long ns = System.nanoTime() - t0;
            for (PlayerSim p : players) fired += p.triggered;
            System.out.printf(Locale.ROOT, "  %d ticks in %.0f ms = %.0f ticks/s (%d set off)%n", ticks, ns / 1e6, ticks * 1e9 / ns, fired);
        }
    }

    /** The generated terrain of the planner's tests (Terrain is package-private in another package). */
    static World terrain(int size, long seed) {
        try {
            java.lang.reflect.Method gen = Class.forName("io.github.svgbml.minepather.core.plan.Terrain")
                    .getDeclaredMethod("generate", int.class, long.class);
            gen.setAccessible(true);
            return (World) gen.invoke(null, size, seed);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * What a map that changes while you plan costs: on 256 x 256 terrain whose shapes are all cached, a block set on
     * the ground (stone, a fence or air), then a player-sized collision test beside it, over and over.
     */
    static void edit(int edits, int reps) {
        World w = terrain(256, 1);
        int[][] top = new int[256][256];
        for (int x = 0; x < 256; x++)
            for (int z = 0; z < 256; z++) {
                int y = 63 + 45;
                while (y > 63 - 21 && w.get(x, y, z) == null) y--;
                top[x][z] = y;
            }
        BlockState[] put = {BlockState.parse("stone"), BlockState.parse("oak_fence"), null};
        for (int rep = 0; rep < reps; rep++) {
            // every shape cached, as after a plan over the whole map
            for (int x = 0; x < 256; x += 2)
                for (int z = 0; z < 256; z += 2) w.noCollision(new Box(x, top[x][z] - 1, z, x + 2, top[x][z] + 2, z + 2), null);
            Random q = new Random(rep);
            int free = 0;
            long t0 = System.nanoTime();
            for (int k = 0; k < edits; k++) {
                int x = 8 + q.nextInt(240), z = 8 + q.nextInt(240), y = top[x][z] + 1;
                w.set(x, y, z, put[q.nextInt(3)]);
                double px = x + q.nextDouble() * 2 - 0.5, pz = z + q.nextDouble() * 2 - 0.5;
                if (w.noCollision(new Box(px - 0.3, y, pz - 0.3, px + 0.3, y + 1.8, pz + 0.3), null)) free++;
            }
            long ns = System.nanoTime() - t0;
            System.out.printf(Locale.ROOT, "  %d edits in %.0f ms = %.0f ns per edit and test (%d free)%n", edits, ns / 1e6, (double) ns / edits, free);
        }
    }

    /**
     * Two clusters of blocks 80,000 blocks apart on both x and z, so the sections are too spread out for one array:
     * collision boxes of random player boxes in either.
     */
    static void far(int calls, int reps) {
        World w = new World();
        Random r = new Random(5);
        String[] tops = {"oak_fence", "stone_slab[type=bottom]", "oak_stairs[facing=east,half=bottom]", "stone"};
        for (int c = 0; c < 2; c++) {
            int ox = c * 80_000, oz = c * 80_000;
            w.fill(ox, 60, oz, ox + 63, 63, oz + 63, "stone");
            for (int x = 0; x < 64; x++)
                for (int z = 0; z < 64; z++) if (r.nextInt(5) == 0) w.set(ox + x, 64, oz + z, tops[r.nextInt(tops.length)]);
        }
        World.Boxes out = new World.Boxes();
        for (int rep = 0; rep < reps; rep++) {
            Random q = new Random(rep);
            long boxes = 0;
            long t0 = System.nanoTime();
            for (int k = 0; k < calls; k++) {
                int o = (k & 1) * 80_000;
                double x = o + 1 + q.nextDouble() * 62, z = o + 1 + q.nextDouble() * 62, y = 63.5 + q.nextDouble() * 2;
                w.collisionBoxes(new Box(x - 0.3, y, z - 0.3, x + 0.3, y + 1.8, z + 0.3), null, out);
                boxes += out.n;
            }
            long ns = System.nanoTime() - t0;
            System.out.printf(Locale.ROOT, "  %d calls in %.0f ms = %.1f ns per call (%d boxes)%n", calls, ns / 1e6, (double) ns / calls, boxes);
        }
    }

    /**
     * What the client's Snapshot does, on 256 x 256 terrain standing in for the game's world: {@code src.get} stands in
     * for reading a block from the game, and a lookup in an identity map for turning the game's state into a core
     * state. Block by block is the copy before SnapshotCache: every block read, converted and set. Cold reads every
     * section into a palette and indices, then puts it; warm puts the sections kept from before, so it reads nothing.
     * The game's reads cost more than src.get, so the game gains more than this shows.
     */
    static void copy(int reps) {
        World src = terrain(256, 1);
        int y0 = 32, y1 = 127;
        java.util.Map<BlockState, BlockState> conv = new java.util.IdentityHashMap<>();
        Object[][] kept = new Object[16 * 16 * 8][];
        double[][] ms = new double[3][reps];
        for (int rep = 0; rep < reps; rep++) {
            System.gc(); // each copy makes a world of 1.5 million blocks: the last one's garbage shouldn't count
            long t0 = System.nanoTime();
            World a = new World();
            long key = 1469598103934665603L;
            for (int x = 0; x < 256; x++)
                for (int z = 0; z < 256; z++)
                    for (int y = y0; y <= y1; y++) {
                        BlockState st = src.get(x, y, z);
                        if (st == null) continue;
                        a.set(x, y, z, conv.computeIfAbsent(st, s -> s));
                        key = (key ^ World.key(x, y, z)) * 1099511628211L;
                        key = (key ^ st.hashCode()) * 1099511628211L;
                    }
            long t1 = System.nanoTime();
            System.gc();
            long t2 = System.nanoTime();
            World b = copyBySection(src, y0, y1, new Object[kept.length][], conv);
            long t3 = System.nanoTime();
            if (rep == 0) copyBySection(src, y0, y1, kept, conv);
            System.gc();
            long t4 = System.nanoTime();
            World c = copyBySection(src, y0, y1, kept, conv);
            long t5 = System.nanoTime();
            if (rep == 0 && (!a.blocks().equals(b.blocks()) || !a.blocks().equals(c.blocks()))) throw new IllegalStateException("copies differ");
            ms[0][rep] = (t1 - t0) / 1e6;
            ms[1][rep] = (t3 - t2) / 1e6;
            ms[2][rep] = (t5 - t4) / 1e6;
            System.out.printf(Locale.ROOT, "  block by block %.1f ms, by section cold %.1f ms, warm %.1f ms (%d blocks, key %x)%n",
                    ms[0][rep], ms[1][rep], ms[2][rep], a.size(), key);
        }
        for (double[] m : ms) java.util.Arrays.sort(m);
        System.out.printf(Locale.ROOT, "median: block by block %.1f ms, by section cold %.1f ms, warm %.1f ms%n",
                ms[0][reps / 2], ms[1][reps / 2], ms[2][reps / 2]);
    }

    /** One copy by section, with the sections in {@code kept} ({short[] idx, BlockState[] palette}) read when missing. */
    private static World copyBySection(World src, int y0, int y1, Object[][] kept, java.util.Map<BlockState, BlockState> conv) {
        World w = new World();
        BlockState[] buf = new BlockState[4096];
        for (int cx = 0; cx < 16; cx++)
            for (int cz = 0; cz < 16; cz++)
                for (int cy = y0 >> 4; cy <= y1 >> 4; cy++) {
                    int n = (cx * 16 + cz) * 8 + cy - (y0 >> 4);
                    Object[] e = kept[n];
                    if (e == null) {
                        short[] idx = new short[4096];
                        java.util.List<BlockState> pal = new ArrayList<>();
                        pal.add(null);
                        java.util.Map<BlockState, Integer> local = new java.util.IdentityHashMap<>();
                        BlockState last = null;
                        int lastIdx = 0;
                        for (int i = 0; i < 4096; i++) {
                            BlockState st = src.get(cx << 4 | (i & 15), cy << 4 | i >> 8, cz << 4 | (i >> 4 & 15));
                            if (st == null) continue;
                            if (st != last) {
                                Integer k = local.get(st);
                                if (k == null) {
                                    local.put(st, k = pal.size());
                                    pal.add(conv.computeIfAbsent(st, s -> s));
                                }
                                last = st;
                                lastIdx = k;
                            }
                            idx[i] = (short) lastIdx;
                        }
                        kept[n] = e = new Object[]{idx, pal.toArray(new BlockState[0])};
                    }
                    short[] idx = (short[]) e[0];
                    BlockState[] pal = (BlockState[]) e[1];
                    if (pal.length == 1) continue; // only air
                    for (int i = 0; i < 4096; i++) buf[i] = pal[idx[i]];
                    w.putSection(cx, cy, cz, buf);
                }
        return w;
    }
}
