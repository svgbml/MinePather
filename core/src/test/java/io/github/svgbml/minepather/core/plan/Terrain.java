package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;

/**
 * Seeded test terrain that looks like a Minecraft map: layered hills with cliffs, a meandering river with
 * bridges, lakes, caves, trees, a small village and lava pools. Ground level is {@link HardRoutes#G}; stone goes
 * down to G-20. Same size and seed give the same world. {@link #main} prints a top-down map.
 */
public final class Terrain {
    private static final int G = HardRoutes.G;
    private static final int FLOOR = G - 20;

    // zone flags per column while building
    private static final int VILLAGE = 1, LAVA = 2, KEEP = 4;
    // marks kept for spots() and the map
    private static final int HOUSE = 1, BRIDGE = 2, ENTRANCE = 4;

    private static final BlockState AIR = BlockState.parse("air");
    private static final BlockState STONE = BlockState.parse("stone");
    private static final BlockState DIRT = BlockState.parse("dirt");
    private static final BlockState GRASS = BlockState.parse("grass_block");
    private static final BlockState SAND = BlockState.parse("sand");
    private static final BlockState GRAVEL = BlockState.parse("gravel");
    private static final BlockState WATER = BlockState.parse("water");
    private static final BlockState LAVA_BLOCK = BlockState.parse("lava");

    private Terrain() {}

    /** What generate() remembers about a world, for spots() and the map. */
    static final class Info {
        final byte[][] mark;
        final List<int[]> caveFloors = new ArrayList<>(); // {x, floorY (feet), z}
        final List<int[]> houseSpots = new ArrayList<>();

        Info(int size) {
            mark = new byte[size][size];
        }
    }

    private static final Map<World, Info> INFO = Collections.synchronizedMap(new WeakHashMap<>());

    static Info info(World w) {
        return INFO.get(w);
    }

    // ---------------------------------------------------------------- noise

    private static double smooth(double t) {
        return t * t * (3 - 2 * t);
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static double hash(long seed, int x, int z) {
        long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (z * 0xC2B2AE3D27D4EB4FL);
        h ^= h >>> 33;
        h *= 0xff51afd7ed558ccdL;
        h ^= h >>> 33;
        h *= 0xc4ceb9fe1a85ec53L;
        h ^= h >>> 33;
        return (h >>> 11) * (1.0 / (1L << 53));
    }

    /** Smooth value noise in 0..1; one lattice cell per unit. */
    private static double vnoise(long seed, double x, double z) {
        int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
        double fx = smooth(x - ix), fz = smooth(z - iz);
        return lerp(lerp(hash(seed, ix, iz), hash(seed, ix + 1, iz), fx),
                lerp(hash(seed, ix, iz + 1), hash(seed, ix + 1, iz + 1), fx), fz);
    }

    /** Octaves of value noise, the first with cells of {@code scale} blocks, normalised to 0..1. */
    private static double fbm(long seed, double x, double z, double scale, int octaves) {
        double sum = 0, amp = 1, tot = 0;
        for (int o = 0; o < octaves; o++) {
            sum += amp * vnoise(seed + o * 131L, x / scale, z / scale);
            tot += amp;
            amp *= 0.5;
            scale *= 0.5;
        }
        return sum / tot;
    }

    // ---------------------------------------------------------------- generate

    public static World generate(int size, long seed) {
        return generate(size, seed, null);
    }

    /**
     * With {@code doors} "false" or "true", the houses get oak doors, closed or open (the same map otherwise); with
     * null plain doorways.
     */
    static World generate(int size, long seed, String doors) {
        Random r = new Random(seed);
        long[] s = new long[16];
        for (int i = 0; i < s.length; i++) s[i] = r.nextLong();
        int[][] h = new int[size][size];
        int[][] wl = new int[size][size]; // water surface y, 0 = dry
        byte[][] zone = new byte[size][size];
        Info inf = new Info(size);

        hills(h, size, s);
        River rv = size >= 48 ? river(h, wl, size, s, r) : null;
        lakes(h, size, rv, r);
        for (int x = 0; x < size; x++)
            for (int z = 0; z < size; z++)
                if (h[x][z] < G - 3 && wl[x][z] == 0) wl[x][z] = G - 3;
        int[] vil = size >= 64 ? villageSite(h, wl, zone, size, r) : null;
        List<int[]> lavas = size >= 48 ? lavaSites(h, wl, zone, size, r) : List.of();

        World w = new World();
        boolean[][] grass = build(w, h, wl, size, s);
        if (rv != null) bridges(w, inf, rv, size);
        for (int[] l : lavas) lava(w, inf, l[0], l[1], l[2], r);
        if (vil != null) village(w, inf, vil[0], vil[1], vil[2], r, doors);
        if (size >= 48) caves(w, inf, h, wl, zone, size, r, Math.max(2, size / 80));
        trees(w, h, grass, zone, size, s[9], r);
        INFO.put(w, inf);
        return w;
    }

    // ---------------------------------------------------------------- ground

    private static void hills(int[][] h, int size, long[] s) {
        // rank the noise so the height spread does not depend on how the octaves happen to add up
        double[][] n = new double[size][size];
        double[] sorted = new double[size * size];
        for (int x = 0; x < size; x++)
            for (int z = 0; z < size; z++) sorted[x * size + z] = n[x][z] = fbm(s[0], x, z, 110, 4);
        java.util.Arrays.sort(sorted);
        for (int x = 0; x < size; x++)
            for (int z = 0; z < size; z++) {
                double u = (double) java.util.Arrays.binarySearch(sorted, n[x][z]) / sorted.length;
                u = clamp(u, 0, 1);
                // about 3% of the map below the water line, a few peaks at +25
                double f = u < 0.03 ? -10 + 7 * (u / 0.03) : -3 + 28 * Math.pow((u - 0.03) / 0.97, 3.2);
                // cliffs: a step of 2..8 along the contours of a second noise, fading out where the mask is low
                double n2 = fbm(s[1], x, z, 70, 2);
                double mask = clamp((vnoise(s[2], x / 120.0, z / 120.0) - 0.45) * 6, 0, 1);
                double k = 2 + 6 * vnoise(s[3], x / 60.0, z / 60.0);
                if (n2 > 0.5) f += Math.round(k * mask);
                if (n2 > 0.64) f += Math.round(k * mask * 0.7);
                h[x][z] = G + (int) Math.round(clamp(f, -12, 34));
            }
    }

    private static final class River {
        double[] cx, half;
        int[] bed;
        boolean[] stepL, stepR;
        int[] bridgeZ, bridgeW;
    }

    private static River river(int[][] h, int[][] wl, int size, long[] s, Random r) {
        River rv = new River();
        rv.cx = new double[size];
        rv.half = new double[size];
        rv.bed = new int[size];
        rv.stepL = new boolean[size];
        rv.stepR = new boolean[size];
        double phase = r.nextDouble() * 6.28;
        for (int z = 0; z < size; z++) {
            double wide = 5 + 5 * clamp((vnoise(s[4], z / 40.0, 0) - 0.25) * 2, 0, 1);
            rv.half[z] = wide / 2;
            double c = size * 0.5 + (vnoise(s[5], z / 90.0, 0) - 0.5) * size * 0.5 + Math.min(10, size / 10.0) * Math.sin(z / 23.0 + phase);
            rv.cx[z] = clamp(c, rv.half[z] + 16, size - rv.half[z] - 16);
            rv.bed[z] = G - 1 - (vnoise(s[6], z / 35.0, 0) > 0.5 ? 4 : 3);
            rv.stepL[z] = vnoise(s[7], z / 30.0, 0) > 0.6;
            rv.stepR[z] = vnoise(s[8], z / 30.0, 5) > 0.6;
        }
        int n = size >= 160 ? 2 : 1;
        rv.bridgeZ = new int[n];
        rv.bridgeW = new int[n];
        int span = Math.max(1, size - 40);
        rv.bridgeZ[0] = 20 + r.nextInt(span / (n == 2 ? 2 : 1));
        if (n == 2) rv.bridgeZ[1] = 20 + span / 2 + r.nextInt(span / 2);
        for (int i = 0; i < n; i++) rv.bridgeW[i] = 1 + r.nextInt(3);
        for (int x = 0; x < size; x++)
            for (int z = 0; z < size; z++) {
                double d = Math.abs(x - rv.cx[z]), hf = rv.half[z];
                if (d <= hf) {
                    h[x][z] = rv.bed[z];
                    wl[x][z] = G - 1;
                    continue;
                }
                boolean step = (x < rv.cx[z] ? rv.stepL[z] : rv.stepR[z]) && !nearBridge(rv, z);
                int bank = G + (step ? 1 : 0); // G+1 is a 2-block climb out of the water
                double e = d - hf;
                if (e <= 3) h[x][z] = bank;
                else if (e <= 13) h[x][z] = (int) Math.round(lerp(bank, h[x][z], smooth((e - 3) / 10)));
            }
        return rv;
    }

    private static boolean nearBridge(River rv, int z) {
        for (int i = 0; i < rv.bridgeZ.length; i++)
            if (z >= rv.bridgeZ[i] - 5 && z <= rv.bridgeZ[i] + rv.bridgeW[i] + 4) return true;
        return false;
    }

    private static void lakes(int[][] h, int size, River rv, Random r) {
        int want = Math.max(2, size / 150);
        List<int[]> got = new ArrayList<>();
        // the lowest of a handful of random places, away from the river and from each other
        for (int pick = 0; pick < want; pick++) {
            int bx = -1, bz = -1, bh = Integer.MAX_VALUE;
            for (int t = 0; t < 40; t++) {
                int x = 14 + r.nextInt(Math.max(1, size - 28)), z = 14 + r.nextInt(Math.max(1, size - 28));
                if (x >= size || z >= size) continue;
                if (rv != null && Math.abs(x - rv.cx[z]) < rv.half[z] + 28) continue;
                boolean far = true;
                for (int[] g : got) if (Math.hypot(g[0] - x, g[1] - z) < 45) far = false;
                if (far && h[x][z] < bh) {
                    bh = h[x][z];
                    bx = x;
                    bz = z;
                }
            }
            if (bx < 0) continue;
            got.add(new int[]{bx, bz});
            double rad = 6 + r.nextDouble() * 6;
            int reach = (int) rad + 8;
            for (int x = Math.max(0, bx - reach); x <= Math.min(size - 1, bx + reach); x++)
                for (int z = Math.max(0, bz - reach); z <= Math.min(size - 1, bz + reach); z++) {
                    double d = Math.hypot(x - bx, z - bz);
                    if (d > rad + 7) continue;
                    double target = G - 4 - 4 * Math.max(0, 1 - (d / rad) * (d / rad));
                    double t = d <= rad ? 1 : smooth(1 - (d - rad) / 7);
                    h[x][z] = (int) Math.round(lerp(h[x][z], target, t));
                }
        }
    }

    /** Fills the ground and the water; returns which columns have grass on top (for trees). */
    private static boolean[][] build(World w, int[][] h, int[][] wl, int size, long[] s) {
        boolean[][] grass = new boolean[size][size];
        for (int x = 0; x < size; x++)
            for (int z = 0; z < size; z++) {
                int top = h[x][z];
                int steep = 0;
                if (x > 0) steep = Math.max(steep, top - h[x - 1][z]);
                if (x < size - 1) steep = Math.max(steep, top - h[x + 1][z]);
                if (z > 0) steep = Math.max(steep, top - h[x][z - 1]);
                if (z < size - 1) steep = Math.max(steep, top - h[x][z + 1]);
                int soil; // blocks of top soil including the surface
                BlockState surf;
                if (wl[x][z] > 0) {
                    soil = 2;
                    surf = hash(s[10], x / 3, z / 3) > 0.6 ? GRAVEL : SAND;
                } else if (top <= G - 2) {
                    soil = 2;
                    surf = SAND;
                } else if (top >= G + 19 || steep >= 3) {
                    soil = 0;
                    surf = STONE;
                } else {
                    soil = 4;
                    surf = GRASS;
                    grass[x][z] = true;
                }
                for (int y = FLOOR; y <= top - soil; y++) w.set(x, y, z, STONE);
                for (int y = Math.max(FLOOR, top - soil + 1); y < top; y++) w.set(x, y, z, soil == 4 ? DIRT : surf);
                w.set(x, top, z, surf);
                for (int y = top + 1; y <= wl[x][z]; y++) w.set(x, y, z, WATER);
            }
        return grass;
    }

    // ---------------------------------------------------------------- bridges

    private static void bridges(World w, Info inf, River rv, int size) {
        BlockState planks = BlockState.parse("oak_planks");
        for (int i = 0; i < rv.bridgeZ.length; i++)
            for (int z = rv.bridgeZ[i]; z < rv.bridgeZ[i] + rv.bridgeW[i] && z < size; z++) {
                int x0 = (int) Math.floor(rv.cx[z] - rv.half[z]) - 1, x1 = (int) Math.ceil(rv.cx[z] + rv.half[z]) + 1;
                for (int x = Math.max(0, x0); x <= Math.min(size - 1, x1); x++) {
                    w.set(x, G, z, planks);
                    inf.mark[x][z] |= BRIDGE;
                }
            }
    }

    // ---------------------------------------------------------------- lava

    /** Flat dry places with room for a pool; flattens the ground there and returns {x, z, y}. */
    private static List<int[]> lavaSites(int[][] h, int[][] wl, byte[][] zone, int size, Random r) {
        List<int[]> out = new ArrayList<>();
        for (int t = 0; t < 400 && out.size() < 2; t++) {
            int cx = 10 + r.nextInt(Math.max(1, size - 20)), cz = 10 + r.nextInt(Math.max(1, size - 20));
            if (cx >= size - 8 || cz >= size - 8) continue;
            int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
            boolean ok = true;
            for (int x = cx - 8; x <= cx + 8 && ok; x++)
                for (int z = cz - 8; z <= cz + 8; z++) {
                    if (wl[x][z] > 0 || zone[x][z] != 0) {
                        ok = false;
                        break;
                    }
                    lo = Math.min(lo, h[x][z]);
                    hi = Math.max(hi, h[x][z]);
                }
            if (!ok || hi - lo > 5 || h[cx][cz] < G || h[cx][cz] > G + 14) continue;
            for (int[] o : out) if (Math.hypot(o[0] - cx, o[1] - cz) < 40) ok = false;
            if (!ok) continue;
            int y = h[cx][cz];
            for (int x = cx - 8; x <= cx + 8; x++)
                for (int z = cz - 8; z <= cz + 8; z++) {
                    double d = Math.hypot(x - cx, z - cz);
                    if (d <= 5) h[x][z] = y;
                    else h[x][z] = (int) Math.round(lerp(y, h[x][z], smooth((d - 5) / 4)));
                    if (d <= 8) zone[x][z] |= LAVA | KEEP;
                }
            out.add(new int[]{cx, cz, y});
        }
        return out;
    }

    /** A pool flush with the ground, 2 deep in stone, with a ring of stone round it. */
    private static void lava(World w, Info inf, int cx, int cz, int y, Random r) {
        double rad = 1.6 + r.nextDouble() * 0.6;
        for (int x = cx - 4; x <= cx + 4; x++)
            for (int z = cz - 4; z <= cz + 4; z++) {
                double d = Math.hypot(x - cx, z - cz);
                if (d <= rad) {
                    w.set(x, y - 2, z, STONE).set(x, y - 1, z, STONE).set(x, y, z, LAVA_BLOCK);
                } else if (d <= rad + 1.6) {
                    w.set(x, y - 1, z, STONE).set(x, y, z, STONE);
                }
            }
    }

    // ---------------------------------------------------------------- village

    private static final int VW = 44, VD = 40;

    /** The flattest dry 44x40 patch among some tries; flattens it and returns {x0, z0, groundY}. */
    private static int[] villageSite(int[][] h, int[][] wl, byte[][] zone, int size, Random r) {
        if (size < VW + 16 || size < VD + 16) return null;
        int[] best = null;
        double bestCost = Double.MAX_VALUE;
        for (int t = 0; t < 150; t++) {
            int x0 = 8 + r.nextInt(size - VW - 15), z0 = 8 + r.nextInt(size - VD - 15);
            double sum = 0;
            int n = 0;
            boolean ok = true;
            for (int x = x0 - 6; x < x0 + VW + 6 && ok; x += 2)
                for (int z = z0 - 6; z < z0 + VD + 6; z += 2) {
                    if (x < 0 || z < 0 || x >= size || z >= size || wl[x][z] > 0 || h[x][z] < G - 1) {
                        ok = false;
                        break;
                    }
                    sum += h[x][z];
                    n++;
                }
            if (!ok) continue;
            int level = (int) clamp(Math.round(sum / n), G, G + 8);
            double cost = 0;
            for (int x = x0; x < x0 + VW; x += 2)
                for (int z = z0; z < z0 + VD; z += 2) cost += Math.abs(h[x][z] - level);
            if (cost < bestCost) {
                bestCost = cost;
                best = new int[]{x0, z0, level};
            }
        }
        if (best == null) return null;
        int x0 = best[0], z0 = best[1], level = best[2];
        for (int x = x0 - 6; x < x0 + VW + 6; x++)
            for (int z = z0 - 6; z < z0 + VD + 6; z++) {
                int e = Math.max(Math.max(x0 - x, x - (x0 + VW - 1)), Math.max(z0 - z, z - (z0 + VD - 1)));
                if (e <= 0) {
                    h[x][z] = level;
                    zone[x][z] |= VILLAGE | KEEP;
                } else {
                    h[x][z] = (int) Math.round(lerp(level, h[x][z], smooth(e / 6.0)));
                    if (e <= 3) zone[x][z] |= KEEP;
                }
            }
        return best;
    }

    private static void village(World w, Info inf, int x0, int z0, int L, Random r, String doors) {
        // main street along x, two wide, and gravel from each door to it
        w.fill(x0 + 1, L, z0 + 19, x0 + VW - 2, L, z0 + 20, "gravel");
        // {x, z, northRow, twoFloor}: north row doors face south, south row doors face north
        int[][] plan = {{x0 + 15, z0 + 9, 1, 1}, {x0 + 3, z0 + 9, 1, 0}, {x0 + 3, z0 + 24, 0, 0}, {x0 + 27, z0 + 9, 1, 0}, {x0 + 36, z0 + 24, 0, 0}};
        int n = 3 + r.nextInt(3);
        for (int i = 0; i < n; i++) {
            int[] p = plan[i];
            boolean north = p[2] == 1;
            int doorX = p[0] + 3;
            if (north) w.fill(doorX, L, p[1] + 7, doorX, L, z0 + 18, "gravel");
            else w.fill(doorX, L, z0 + 21, doorX, L, p[1] - 1, "gravel");
            house(w, inf, p[0], p[1], L, i % 2 == 0 ? "oak_planks" : "cobblestone", p[3] == 1, north, i % 2 == 0, doors);
        }
        // a fenced field with one gap in the north side
        int fx0 = x0 + 14, fx1 = x0 + 28, fz0 = z0 + 24, fz1 = z0 + 33;
        for (int x = fx0; x <= fx1; x++)
            for (int z = fz0; z <= fz1; z++) {
                boolean edge = x == fx0 || x == fx1 || z == fz0 || z == fz1;
                boolean gap = z == fz0 && x == fx0 + 7;
                if (edge && !gap) w.set(x, L + 1, z, BlockState.parse("oak_fence"));
                else if (!edge) w.set(x, L, z, BlockState.parse("farmland"));
            }
        w.fill(fx0 + 7, L, z0 + 21, fx0 + 7, L, fz0, "gravel");
    }

    private static void house(World w, Info inf, int x0, int z0, int L, String wall, boolean twoFloor, boolean doorSouth, boolean stairs, String doors) {
        int wallTop = twoFloor ? L + 8 : L + 4, roofY = wallTop + 1;
        int x1 = x0 + 6, z1 = z0 + 6;
        w.fill(x0, L + 1, z0, x1, L + 1, z1, "oak_planks");
        w.fill(x0, L + 2, z0, x1, wallTop, z1, wall);
        w.fill(x0 + 1, L + 2, z0 + 1, x1 - 1, wallTop, z1 - 1, "air");
        w.fill(x0, roofY, z0, x1, roofY, z1, "oak_planks");
        int doorZ = doorSouth ? z1 : z0, backZ = doorSouth ? z0 : z1, doorX = x0 + 3;
        w.fill(doorX, L + 2, doorZ, doorX, L + 3, doorZ, "air");
        if (doors != null) {
            String d = "oak_door[facing=" + (doorSouth ? "south" : "north") + ",hinge=left,open=" + doors + ",half=";
            w.set(doorX, L + 2, doorZ, d + "lower]").set(doorX, L + 3, doorZ, d + "upper]");
        }
        for (int fl = 0; fl < (twoFloor ? 2 : 1); fl++) {
            int wy = L + 3 + fl * 4;
            w.set(x1, wy, z0 + 3, "glass_pane").set(doorX, wy, backZ, "glass_pane");
            if (!twoFloor) w.set(x0, wy, z0 + 3, "glass_pane"); // the ladder stands on the west wall
        }
        if (twoFloor) {
            w.fill(x0 + 1, L + 5, z0 + 1, x1 - 1, L + 5, z1 - 1, "oak_planks");
            w.fill(x0 + 1, L + 2, z0 + 3, x0 + 1, L + 6, z0 + 3, "ladder[facing=east]");
        }
        // a step in front of the door: the floor is one block above the street
        int stepZ = doorSouth ? z1 + 1 : z0 - 1;
        if (stairs) w.set(doorX, L + 1, stepZ, "oak_stairs[facing=" + (doorSouth ? "north" : "south") + ",half=bottom]");
        else w.set(doorX, L + 1, stepZ, "oak_slab[type=bottom]");
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                inf.mark[x][z] |= HOUSE;
                if (x > x0 && x < x1 && z > z0 && z < z1) {
                    inf.houseSpots.add(new int[]{x, L + 2, z});
                    if (twoFloor) inf.houseSpots.add(new int[]{x, L + 6, z});
                }
            }
    }

    // ---------------------------------------------------------------- caves

    private static void caves(World w, Info inf, int[][] h, int[][] wl, byte[][] zone, int size, Random r, int count) {
        int made = 0;
        for (int tries = 0; tries < 3000 && made < count; tries++) {
            int sx = 12 + r.nextInt(Math.max(1, size - 24)), sz = 12 + r.nextInt(Math.max(1, size - 24));
            if (sx >= size - 12 || sz >= size - 12 || h[sx][sz] < G + 5 || wl[sx][sz] != 0 || zone[sx][sz] != 0) continue;
            // face uphill, so the tunnel soon has rock above it
            double best = -1e9, yaw = 0;
            for (int k = 0; k < 16; k++) {
                double a = k * Math.PI / 8;
                int px = (int) clamp(sx + Math.round(Math.cos(a) * 8), 0, size - 1), pz = (int) clamp(sz + Math.round(Math.sin(a) * 8), 0, size - 1);
                if (h[px][pz] - h[sx][sz] > best) {
                    best = h[px][pz] - h[sx][sz];
                    yaw = a;
                }
            }
            if (best < 4) continue;
            int n = tunnel(w, inf, h, wl, zone, size, r, sx, sz, h[sx][sz], yaw, 70 + r.nextInt(60), true, 0);
            if (n >= 40) {
                inf.mark[sx][sz] |= ENTRANCE;
                made++;
            }
        }
    }

    /** Can a 3x3 tunnel section with its floor at fy sit at (cx, cz) with rock above it? */
    private static boolean fits(int[][] h, int[][] wl, byte[][] zone, int size, int cx, int cz, int fy, boolean needRoof) {
        if (fy < G - 17) return false;
        for (int x = cx - 1; x <= cx + 1; x++)
            for (int z = cz - 1; z <= cz + 1; z++) {
                if (x < 1 || z < 1 || x >= size - 1 || z >= size - 1) return false;
                if (wl[x][z] != 0 || (zone[x][z] & (VILLAGE | LAVA)) != 0) return false;
                if (needRoof && h[x][z] < fy + 5) return false;
            }
        return true;
    }

    /** Winds a tunnel from (px, pz); returns the number of sections carved. Branches now and then. */
    private static int tunnel(World w, Info inf, int[][] h, int[][] wl, byte[][] zone, int size, Random r,
                              double px, double pz, int fy, double yaw, int len, boolean ramp, int depth) {
        int carved = 0, lastX = Integer.MIN_VALUE, lastZ = 0, sinceDy = 0, rampSteps = 0, stuck = 0;
        boolean inRamp = ramp;
        for (int i = 0; i < len; i++) {
            yaw += (r.nextDouble() - 0.5) * 0.4;
            double nx = px + Math.cos(yaw), nz = pz + Math.sin(yaw);
            int cx = (int) Math.round(nx), cz = (int) Math.round(nz);
            int nfy = fy;
            if (inRamp) {
                if (rampSteps++ % 2 == 1) nfy--; // down one block every 2 steps, so it can be walked
            } else if (sinceDy >= 3 && r.nextInt(8) == 0) {
                nfy += r.nextBoolean() ? 1 : -1;
            }
            if (inRamp) {
                if (!fits(h, wl, zone, size, cx, cz, nfy, false) || rampSteps > 45) break;
                if (fits(h, wl, zone, size, cx, cz, nfy, true)) inRamp = false; // roofed from here on
            } else if (!fits(h, wl, zone, size, cx, cz, nfy, true)) {
                // no rock above or something in the way: dip if possible, else turn; give up when stuck
                if (sinceDy >= 2 && fits(h, wl, zone, size, cx, cz, fy - 1, true)) nfy = fy - 1;
                else {
                    yaw += (r.nextBoolean() ? 1 : -1) * 0.9;
                    if (++stuck > 12) break;
                    continue;
                }
            }
            if (nfy != fy) sinceDy = 0;
            else sinceDy++;
            if (cx != lastX || cz != lastZ) {
                for (int x = cx - 1; x <= cx + 1; x++)
                    for (int z = cz - 1; z <= cz + 1; z++) {
                        w.fill(x, nfy, z, x, nfy + 2, z, "air");
                        if (inRamp) for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) if (x + a >= 0 && z + b >= 0 && x + a < size && z + b < size) zone[x + a][z + b] |= KEEP;
                    }
                inf.caveFloors.add(new int[]{cx, nfy, cz});
                carved++;
            }
            lastX = cx;
            lastZ = cz;
            px = nx;
            pz = nz;
            fy = nfy;
            if (depth < 2 && !inRamp && i > 15 && i % 20 == 0 && r.nextInt(3) == 0)
                carved += tunnel(w, inf, h, wl, zone, size, r, px, pz, fy, yaw + (r.nextBoolean() ? 1 : -1) * (0.9 + r.nextDouble() * 0.6),
                        25 + r.nextInt(25), false, depth + 1);
        }
        return carved;
    }

    // ---------------------------------------------------------------- trees

    private static void trees(World w, int[][] h, boolean[][] grass, byte[][] zone, int size, long seed, Random r) {
        for (int x = 3; x < size - 3; x++)
            for (int z = 3; z < size - 3; z++) {
                if (!grass[x][z] || zone[x][z] != 0 || h[x][z] > G + 18) continue;
                double dens = 0.002 + 0.03 * Math.pow(fbm(seed, x, z, 45, 2), 3) * 2; // in clumps
                if (r.nextDouble() < dens) HardRoutes.tree(w, x, h[x][z], z);
            }
    }

    // ---------------------------------------------------------------- queries

    /**
     * The y of the highest block in the column that is not air, leaves or a log. Water and lava count: a water
     * column returns the water's surface y (check {@code w.get(x, y, z)} to tell), and a column with nothing
     * returns G - 21.
     */
    static int top(World w, int x, int z) {
        for (int y = G + 45; y > G - 21; y--) {
            BlockState st = w.get(x, y, z);
            if (st != null && !st.name.endsWith("_leaves") && !st.name.endsWith("_log")) return y;
        }
        return G - 21;
    }

    /** Feet at (x, y, z) rest on a solid block with air at y, y+1 and y+2. */
    private static boolean standable(World w, int x, int y, int z) {
        BlockState below = w.get(x, y - 1, z);
        if (below == null) return false;
        String n = below.name;
        if (n.equals("water") || n.equals("lava") || n.endsWith("_leaves") || n.endsWith("_log") || n.endsWith("_fence")
                || n.endsWith("_pane") || n.equals("ladder") || n.endsWith("_stairs") || n.endsWith("_slab") || n.equals("farmland")) return false;
        return w.get(x, y, z) == null && w.get(x, y + 1, z) == null && w.get(x, y + 2, z) == null;
    }

    /** n random standable spots {x, feetY, z}: mostly open ground, some in houses, caves and on hilltops. */
    static List<int[]> spots(World w, int size, Random r, int n) {
        Info inf = info(w);
        List<int[]> out = new ArrayList<>();
        for (int tries = 0; out.size() < n && tries < 400 * n + 2000; tries++) {
            double u = r.nextDouble();
            int[] c = null;
            if (inf != null && u < 0.12 && !inf.houseSpots.isEmpty()) c = inf.houseSpots.get(r.nextInt(inf.houseSpots.size()));
            else if (inf != null && u < 0.30 && !inf.caveFloors.isEmpty()) c = inf.caveFloors.get(r.nextInt(inf.caveFloors.size()));
            else {
                int x = r.nextInt(size), z = r.nextInt(size);
                int t = top(w, x, z);
                if (u < 0.42 && t < G + 12) continue; // hilltop wanted
                c = new int[]{x, t + 1, z};
            }
            if (standable(w, c[0], c[1], c[2])) out.add(new int[]{c[0], c[1], c[2]});
        }
        return out;
    }

    // ---------------------------------------------------------------- map

    public static void main(String[] args) {
        long seed = args.length > 0 ? Long.parseLong(args[0]) : 1;
        int size = args.length > 1 ? Integer.parseInt(args[1]) : 384;
        long t0 = System.nanoTime();
        World w = generate(size, seed);
        long ms = (System.nanoTime() - t0) / 1_000_000;
        System.out.println("size " + size + " seed " + seed + ": built in " + ms + " ms, " + w.size() + " blocks");
        Info inf = info(w);
        StringBuilder sb = new StringBuilder();
        for (int cz = 0; cz < size / 4; cz++) {
            for (int cx = 0; cx < size / 4; cx++) {
                int marks = 0;
                boolean lava = false;
                for (int x = cx * 4; x < cx * 4 + 4; x++)
                    for (int z = cz * 4; z < cz * 4 + 4; z++) {
                        marks |= inf.mark[x][z];
                        BlockState st = w.get(x, top(w, x, z), z);
                        if (st != null && st.name.equals("lava")) lava = true;
                    }
                int x = cx * 4 + 2, z = cz * 4 + 2, t = top(w, x, z);
                BlockState st = w.get(x, t, z);
                char ch;
                if ((marks & BRIDGE) != 0) ch = '=';
                else if ((marks & ENTRANCE) != 0) ch = 'c';
                else if ((marks & HOUSE) != 0) ch = '#';
                else if (lava) ch = 'L';
                else if (st != null && st.name.equals("water")) ch = '~';
                else if (t > G + 10) ch = '^';
                else ch = '.';
                sb.append(ch);
            }
            sb.append('\n');
        }
        System.out.print(sb);
    }
}
