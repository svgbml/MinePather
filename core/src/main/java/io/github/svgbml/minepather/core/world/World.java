package io.github.svgbml.minepather.core.world;

import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.physics.Mth;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A block world: storage, block behaviour, collision queries and fluids. */
public class World {
    public static final double EPS = 1e-7;

    /** Optional overrides for a block name, for blocks the library doesn't know. */
    public record Custom(Shape shape, Float friction, Float speedFactor, Float jumpFactor, Boolean climbable,
                         String fluid, double[] stuck) {}

    public interface Shape {
        List<Box> boxes(World w, int x, int y, int z, BlockState st, Ctx ctx);
    }

    /** One block's collision boxes in world coordinates. */
    public record Hit(int x, int y, int z, List<Box> boxes) {}

    /** Blocks stored (not air); the blocks themselves live only in the sections below. */
    private int count;
    /** bounds(), worked out once after edits (null: not yet). */
    private volatile int[] boundsCache;
    private final Map<String, Custom> custom = new HashMap<>();
    /** Lowest y that holds blocks; falling below it is treated as the void. */
    public int minY = -64;
    /**
     * A fingerprint of the blocks, set by whoever filled the world (0: none): two worlds with the same non-zero key
     * hold the same blocks, so a guide map built on one fits the other.
     */
    public long contentKey;
    /**
     * Whether some shape may reach beyond its own block sideways, below it or more than a block above it (the built-in
     * shapes never do; a game-copied box or a custom Shape might). Until then the collision scans can skip the ring
     * of blocks around the query that no shape could reach into.
     */
    private boolean wide;
    /** Whether some stored block's shape may depend on the player, or a custom definition may. */
    private boolean contextual;
    /** Counts edits and definitions, so that an answer worked out from the blocks can tell when they changed. */
    private int version;

    /** Changes with every edit or definition of this world. */
    public int version() {
        return version;
    }

    /**
     * Whether a collision query's answer depends on the box alone (and the blocks), not on the player's Ctx: no block
     * with a player-dependent shape has been stored and nothing has been defined.
     */
    public boolean ctxFree() {
        return !contextual;
    }
    /** The map's buttons and plates that teleport you or change your effects (see Trigger). */
    public final List<Trigger> triggers = new ArrayList<>();

    /** The button or plate trigger whose box holds this feet block, or null (an area is no place to press from). */
    public Trigger triggerAt(int x, int y, int z) {
        for (Trigger t : triggers) if (!t.area() && t.contains(x, y, z)) return t;
        return null;
    }

    public static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | (y & 0xFFFL);
    }

    // --- editing ---
    public World set(int x, int y, int z, BlockState st) {
        version++;
        clearShapes(); // neighbours' shapes (fences, stairs) may change
        boolean air = st == null || Blocks.AIR.contains(st.name);
        Section sec = section(x, y, z, !air);
        if (sec != null) {
            int i = slot(x, y, z);
            if (sec.states[i] == null && !air) {
                count++;
                sec.count++;
                sec.rows[(y & 15) << 4 | (x & 15)] |= 1 << (z & 15);
            } else if (sec.states[i] != null && air) {
                count--;
                sec.count--;
                sec.rows[(y & 15) << 4 | (x & 15)] &= ~(1 << (z & 15));
            }
            sec.states[i] = air ? null : st;
            if (!air && st.boxes != null && !wide && !within(st.boxes)) wide = true;
            if (!air && !contextual && st.contextShape()) contextual = true;
            boundsCache = null;
        }
        return this;
    }

    public World set(int x, int y, int z, String spec) {
        return set(x, y, z, BlockState.parse(spec));
    }

    /** Inclusive box, like /fill. */
    public World fill(int x1, int y1, int z1, int x2, int y2, int z2, String spec) {
        BlockState st = BlockState.parse(spec);
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++)
                    set(x, y, z, st);
        return this;
    }

    public BlockState get(int x, int y, int z) {
        Section sec = section(x, y, z, false);
        return sec == null ? null : sec.states[slot(x, y, z)];
    }

    // --- the blocks, in 16x16x16 sections (a HashMap of millions of Long keys is slow and takes ~80 bytes a block) ---
    private static final class Section {
        final BlockState[] states = new BlockState[4096];
        /** Cached collision shapes, made on the first one: most sections of a big map are never touched. */
        List<Box>[] shapes;
        /** The same shapes flat (six doubles a box, shifted to nothing: local coordinates), made on first use like shapes. */
        double[][] flat;
        int count;
        /** Which blocks are there: bit z of rows[y << 4 | x] is set when the block at (x, y, z) in the section has a state. */
        final int[] rows = new int[256];
        /** The same layout: blocks whose shape is known to be the plain full cube, so scans needn't fetch it. Cleared with shapes. */
        int[] full;
    }

    /** All sections in one flat array over their bounding box, rebuilt after edits; immutable once built. */
    private record Grid(Section[] cells, int x0, int y0, int z0, int sx, int sy, int sz) {
        Section at(int cx, int cy, int cz) {
            cx -= x0;
            cy -= y0;
            cz -= z0;
            if (cx < 0 || cy < 0 || cz < 0 || cx >= sx || cy >= sy || cz >= sz) return null;
            return cells[(cx * sy + cy) * sz + cz];
        }
    }

    private final Map<Long, Section> sections = new HashMap<>();
    private volatile Grid grid;
    private boolean shapesCached;

    @SuppressWarnings("unchecked")
    private static List<Box>[] newShapes() {
        return new List[4096];
    }

    private static int slot(int x, int y, int z) {
        return (y & 15) << 8 | (z & 15) << 4 | (x & 15);
    }

    private Section section(int x, int y, int z, boolean create) {
        if (create) {
            Section sec = sections.computeIfAbsent(key(x >> 4, y >> 4, z >> 4), k -> new Section());
            grid = null;
            return sec;
        }
        Grid g = grid;
        if (g == null) g = buildGrid();
        if (g.cells == null) return sections.get(key(x >> 4, y >> 4, z >> 4)); // too spread out for one array
        return g.at(x >> 4, y >> 4, z >> 4);
    }

    private synchronized Grid buildGrid() {
        if (grid != null) return grid;
        int[] lo = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE}, hi = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (long k : sections.keySet()) {
            int[] c = {keyX(k), keyY(k), keyZ(k)};
            for (int i = 0; i < 3; i++) {
                lo[i] = Math.min(lo[i], c[i]);
                hi[i] = Math.max(hi[i], c[i]);
            }
        }
        Grid g;
        if (sections.isEmpty()) {
            g = new Grid(new Section[0], 0, 0, 0, 0, 0, 0);
        } else {
            long n = (long) (hi[0] - lo[0] + 1) * (hi[1] - lo[1] + 1) * (hi[2] - lo[2] + 1);
            if (n > 4_000_000) {
                g = new Grid(null, 0, 0, 0, 0, 0, 0);
            } else {
                g = new Grid(new Section[(int) n], lo[0], lo[1], lo[2], hi[0] - lo[0] + 1, hi[1] - lo[1] + 1, hi[2] - lo[2] + 1);
                for (Map.Entry<Long, Section> e : sections.entrySet()) {
                    long k = e.getKey();
                    g.cells[((keyX(k) - g.x0) * g.sy + keyY(k) - g.y0) * g.sz + keyZ(k) - g.z0] = e.getValue();
                }
            }
        }
        grid = g;
        return g;
    }

    private void clearShapes() {
        if (!shapesCached) return;
        for (Section sec : sections.values()) {
            sec.shapes = null;
            sec.flat = null;
            sec.full = null;
        }
        synchronized (flatOf) {
            flatOf.clear();
        }
        shapesCached = false;
    }

    public int size() {
        return count;
    }

    public static int keyX(long k) { return (int) (k >> 38); }
    public static int keyY(long k) { return (int) (k << 52 >> 52); }
    public static int keyZ(long k) { return (int) (k << 26 >> 38); }

    /** {minX, minY, minZ, maxX, maxY, maxZ} over all stored blocks (inclusive), or null when empty. */
    public int[] bounds() {
        if (count == 0) return null;
        int[] c = boundsCache;
        if (c != null) return c.clone();
        int[] b = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (Map.Entry<Long, Section> e : sections.entrySet()) {
            Section sec = e.getValue();
            if (sec.count == 0) continue;
            long k = e.getKey();
            int sx = keyX(k) << 4, sy = keyY(k) << 4, sz = keyZ(k) << 4;
            // a whole section inside what is already covered can't widen it
            if (sx >= b[0] && sx + 15 <= b[3] && sy >= b[1] && sy + 15 <= b[4] && sz >= b[2] && sz + 15 <= b[5]) continue;
            for (int i = 0; i < 4096; i++) {
                if (sec.states[i] == null) continue;
                int x = sx + (i & 15), y = sy + (i >> 8), z = sz + (i >> 4 & 15);
                b[0] = Math.min(b[0], x); b[1] = Math.min(b[1], y); b[2] = Math.min(b[2], z);
                b[3] = Math.max(b[3], x); b[4] = Math.max(b[4], y); b[5] = Math.max(b[5], z);
            }
        }
        boundsCache = b;
        return b.clone();
    }

    /** Every stored block by {@link #key}: a copy made on each call, so for small worlds and tests only. */
    public Map<Long, BlockState> blocks() {
        Map<Long, BlockState> out = new HashMap<>();
        for (Map.Entry<Long, Section> e : sections.entrySet()) {
            Section sec = e.getValue();
            if (sec.count == 0) continue;
            long k = e.getKey();
            int sx = keyX(k) << 4, sy = keyY(k) << 4, sz = keyZ(k) << 4;
            for (int i = 0; i < 4096; i++)
                if (sec.states[i] != null) out.put(key(sx + (i & 15), sy + (i >> 8), sz + (i >> 4 & 15)), sec.states[i]);
        }
        return out;
    }

    /** Boxes inside the block sideways and between its bottom and two blocks up. */
    private static boolean within(List<Box> boxes) {
        for (Box b : boxes)
            if (!(b.x0() >= 0 && b.x1() <= 1 && b.z0() >= 0 && b.z1() <= 1 && b.y0() >= 0 && b.y1() <= 2)) return false;
        return true;
    }

    public World define(String name, Custom c) {
        if (c != null && c.shape() != null) wide = true;
        contextual = true;
        version++;
        custom.put(name.startsWith("minecraft:") ? name.substring(10) : name, c);
        shapesCached = true;
        clearShapes();
        return this;
    }

    public Custom custom(String name) {
        return custom.isEmpty() ? null : custom.get(name);
    }

    // --- block behaviour ---
    public float friction(BlockState st) {
        if (st == null) return Blocks.DEFAULT_FRICTION;
        Custom c = custom(st.name);
        if (c != null && c.friction() != null) return c.friction();
        return st.baseFriction();
    }

    public float speedFactor(BlockState st) {
        if (st == null) return 1.0F;
        Custom c = custom(st.name);
        if (c != null && c.speedFactor() != null) return c.speedFactor();
        return st.baseSpeedFactor();
    }

    public float jumpFactor(BlockState st) {
        if (st == null) return 1.0F;
        Custom c = custom(st.name);
        if (c != null && c.jumpFactor() != null) return c.jumpFactor();
        return st.baseJumpFactor();
    }

    public boolean climbable(BlockState st) {
        if (st == null) return false;
        Custom c = custom(st.name);
        if (c != null && c.climbable() != null) return c.climbable();
        return st.baseClimbable();
    }

    public double[] stuck(BlockState st) {
        Custom c = st == null ? null : custom(st.name);
        return c == null ? null : c.stuck();
    }

    /** "water", "lava" or null. */
    public String fluid(BlockState st) {
        if (st == null) return null;
        Custom c = custom(st.name);
        if (c != null && c.fluid() != null) return c.fluid();
        return st.baseFluid();
    }

    public float fluidHeight(int x, int y, int z, String kind) {
        BlockState st = get(x, y, z);
        if (!kind.equals(fluid(st))) return 0.0F;
        if (kind.equals(fluid(get(x, y + 1, z)))) return 1.0F;
        int level = st.name.equals("water") || st.name.equals("lava") ? Integer.parseInt(st.prop("level", "0")) : 0;
        int amount = level >= 8 ? 8 : 8 - level;
        return (float) amount / 9.0F;
    }

    public boolean containsLiquid(Box b) {
        for (int x = Mth.floor(b.x0()); x < Mth.ceil(b.x1()); x++)
            for (int y = Mth.floor(b.y0()); y < Mth.ceil(b.y1()); y++)
                for (int z = Mth.floor(b.z0()); z < Mth.ceil(b.z1()); z++)
                    if (fluid(get(x, y, z)) != null) return true;
        return false;
    }

    // --- collision ---
    public List<Box> shape(int x, int y, int z, BlockState st, Ctx ctx) {
        return Blocks.collision(this, x, y, z, st, ctx);
    }

    /** Every block whose collision shape touches {@code region}, with its boxes in world coordinates. */
    public List<Hit> shapesIn(Box region, Ctx ctx) {
        List<Hit> out = new ArrayList<>();
        int x0 = Mth.floor(region.x0() - EPS) - 1, x1 = Mth.floor(region.x1() + EPS) + 1;
        int y0 = Mth.floor(region.y0() - EPS) - 1, y1 = Mth.floor(region.y1() + EPS) + 1;
        int z0 = Mth.floor(region.z0() - EPS) - 1, z1 = Mth.floor(region.z1() + EPS) + 1;
        for (int x = x0; x <= x1; x++)
            for (int y = y0; y <= y1; y++)
                for (int z = z0; z <= z1; z++) {
                    List<Box> local = localShape(x, y, z, ctx);
                    if (local == null || local.isEmpty()) continue;
                    List<Box> moved = new ArrayList<>(local.size());
                    boolean touches = false;
                    for (Box b : local) {
                        Box m = b.move(x, y, z);
                        moved.add(m);
                        touches |= m.intersects(region);
                    }
                    if (touches) out.add(new Hit(x, y, z, moved));
                }
        return out;
    }

    /** Collision boxes in a flat array, six doubles each (x0, y0, z0, x1, y1, z1), for queries that mustn't allocate. */
    public static final class Boxes {
        public double[] a = new double[48];
        public int n;

        void add(double x0, double y0, double z0, double x1, double y1, double z1) {
            int i = n * 6;
            if (i + 6 > a.length) a = Arrays.copyOf(a, a.length * 2);
            a[i] = x0;
            a[i + 1] = y0;
            a[i + 2] = z0;
            a[i + 3] = x1;
            a[i + 4] = y1;
            a[i + 5] = z1;
            n++;
        }
    }

    private Section sectionAt(Grid g, int cx, int cy, int cz) {
        return g.cells == null ? sections.get(key(cx, cy, cz)) : g.at(cx, cy, cz);
    }

    private Grid grid() {
        Grid g = grid;
        return g == null ? buildGrid() : g;
    }

    /** Collision boxes (world coordinates) of every block touching {@code region}. */
    public List<Box> collisionBoxes(Box region, Ctx ctx) {
        Boxes bx = new Boxes();
        collisionBoxes(region, ctx, bx);
        List<Box> out = new ArrayList<>(bx.n);
        for (int k = 0; k < bx.n; k++) {
            int i = k * 6;
            out.add(new Box(bx.a[i], bx.a[i + 1], bx.a[i + 2], bx.a[i + 3], bx.a[i + 4], bx.a[i + 5]));
        }
        return out;
    }

    /**
     * {@link #collisionBoxes(Box, Ctx)} into {@code out} (cleared first), in the same order. The scan visits only the
     * blocks whose boxes can reach {@code region}: a block's boxes lie within the block (checked when blocks are set),
     * so for a block more than one to the low side or at or past the high side no box can overlap.
     */
    public void collisionBoxes(Box region, Ctx ctx, Boxes out) {
        out.n = 0;
        double rx0 = region.x0(), ry0 = region.y0(), rz0 = region.z0(), rx1 = region.x1(), ry1 = region.y1(), rz1 = region.z1();
        int ext = wide ? 1 : 0;
        int x0 = Mth.floor(rx0 - EPS) - ext, x1 = Mth.floor(rx1 + EPS) + ext;
        int y0 = Mth.floor(ry0 - EPS) - 1, y1 = Mth.floor(ry1 + EPS) + ext;
        int z0 = Mth.floor(rz0 - EPS) - ext, z1 = Mth.floor(rz1 + EPS) + ext;
        Grid g = grid();
        Section sec = null;
        int lcx = Integer.MIN_VALUE, lcy = 0, lcz = 0;
        for (int x = x0; x <= x1; x++)
            for (int y = y0; y <= y1; y++)
                for (int zs = z0, ze; zs <= z1; zs = ze + 1) {
                    int cx = x >> 4, cy = y >> 4, cz = zs >> 4;
                    ze = Math.min(z1, (cz << 4) + 15);
                    if (cx != lcx || cy != lcy || cz != lcz) {
                        lcx = cx;
                        lcy = cy;
                        lcz = cz;
                        sec = sectionAt(g, cx, cy, cz);
                    }
                    if (sec == null) continue;
                    int m = sec.rows[(y & 15) << 4 | (x & 15)] >>> (zs & 15) & ((2 << (ze - zs)) - 1);
                    int[] fr = sec.full;
                    int fm = fr == null ? 0 : fr[(y & 15) << 4 | (x & 15)] >>> (zs & 15);
                    for (; m != 0; m &= m - 1) {
                        int t = Integer.numberOfTrailingZeros(m);
                        int z = zs + t;
                        if ((fm >>> t & 1) != 0) { // a full cube
                            if (x < rx1 && x + 1.0 > rx0 && y < ry1 && y + 1.0 > ry0 && z < rz1 && z + 1.0 > rz0)
                                out.add(x, y, z, x + 1.0, y + 1.0, z + 1.0);
                            continue;
                        }
                        double[] local = flatShape(sec, x, y, z, ctx);
                        boolean touches = false;
                        for (int k = 0; k < local.length; k += 6) {
                            if (local[k] + x < rx1 && local[k + 3] + x > rx0 && local[k + 1] + y < ry1 && local[k + 4] + y > ry0
                                    && local[k + 2] + z < rz1 && local[k + 5] + z > rz0) {
                                touches = true;
                                break;
                            }
                        }
                        if (touches)
                            for (int k = 0; k < local.length; k += 6)
                                out.add(local[k] + x, local[k + 1] + y, local[k + 2] + z, local[k + 3] + x, local[k + 4] + y, local[k + 5] + z);
                    }
                }
    }

    public boolean noCollision(Box region, Ctx ctx) {
        double rx0 = region.x0(), ry0 = region.y0(), rz0 = region.z0(), rx1 = region.x1(), ry1 = region.y1(), rz1 = region.z1();
        int ext = wide ? 1 : 0;
        int x0 = Mth.floor(rx0 - EPS) - ext, x1 = Mth.floor(rx1 + EPS) + ext;
        int y0 = Mth.floor(ry0 - EPS) - 1, y1 = Mth.floor(ry1 + EPS) + ext;
        int z0 = Mth.floor(rz0 - EPS) - ext, z1 = Mth.floor(rz1 + EPS) + ext;
        Grid g = grid();
        Section sec = null;
        int lcx = Integer.MIN_VALUE, lcy = 0, lcz = 0;
        for (int x = x0; x <= x1; x++)
            for (int y = y0; y <= y1; y++)
                for (int zs = z0, ze; zs <= z1; zs = ze + 1) {
                    int cx = x >> 4, cy = y >> 4, cz = zs >> 4;
                    ze = Math.min(z1, (cz << 4) + 15);
                    if (cx != lcx || cy != lcy || cz != lcz) {
                        lcx = cx;
                        lcy = cy;
                        lcz = cz;
                        sec = sectionAt(g, cx, cy, cz);
                    }
                    if (sec == null) continue;
                    int m = sec.rows[(y & 15) << 4 | (x & 15)] >>> (zs & 15) & ((2 << (ze - zs)) - 1);
                    int[] fr = sec.full;
                    int fm = fr == null ? 0 : fr[(y & 15) << 4 | (x & 15)] >>> (zs & 15);
                    for (; m != 0; m &= m - 1) {
                        int t = Integer.numberOfTrailingZeros(m);
                        int z = zs + t;
                        if ((fm >>> t & 1) != 0) { // a full cube
                            if (x < rx1 && x + 1.0 > rx0 && y < ry1 && y + 1.0 > ry0 && z < rz1 && z + 1.0 > rz0) return false;
                            continue;
                        }
                        double[] local = flatShape(sec, x, y, z, ctx);
                        for (int k = 0; k < local.length; k += 6) {
                            if (local[k] + x < rx1 && local[k + 3] + x > rx0 && local[k + 1] + y < ry1
                                    && local[k + 4] + y > ry0 && local[k + 2] + z < rz1 && local[k + 5] + z > rz0)
                                return false;
                        }
                    }
                }
        return true;
    }

    /**
     * The block touching {@code region} (as shapesIn finds them) nearest to (ox, oy, oz) by the distance from its
     * centre, ties to the lowest y, then z, then x: PlayerSim's supporting block. {x, y, z}, or null if none.
     */
    public int[] nearestTouching(Box region, Ctx ctx, double ox, double oy, double oz) {
        double rx0 = region.x0(), ry0 = region.y0(), rz0 = region.z0(), rx1 = region.x1(), ry1 = region.y1(), rz1 = region.z1();
        int ext = wide ? 1 : 0;
        int x0 = Mth.floor(rx0 - EPS) - ext, x1 = Mth.floor(rx1 + EPS) + ext;
        int y0 = Mth.floor(ry0 - EPS) - 1, y1 = Mth.floor(ry1 + EPS) + ext;
        int z0 = Mth.floor(rz0 - EPS) - ext, z1 = Mth.floor(rz1 + EPS) + ext;
        Grid g = grid();
        Section sec = null;
        int lcx = Integer.MIN_VALUE, lcy = 0, lcz = 0;
        boolean found = false;
        int bx = 0, by = 0, bz = 0;
        double bestD = 0;
        for (int x = x0; x <= x1; x++)
            for (int y = y0; y <= y1; y++)
                for (int zs = z0, ze; zs <= z1; zs = ze + 1) {
                    int cx = x >> 4, cy = y >> 4, cz = zs >> 4;
                    ze = Math.min(z1, (cz << 4) + 15);
                    if (cx != lcx || cy != lcy || cz != lcz) {
                        lcx = cx;
                        lcy = cy;
                        lcz = cz;
                        sec = sectionAt(g, cx, cy, cz);
                    }
                    if (sec == null) continue;
                    int m = sec.rows[(y & 15) << 4 | (x & 15)] >>> (zs & 15) & ((2 << (ze - zs)) - 1);
                    int[] fr = sec.full;
                    int fm = fr == null ? 0 : fr[(y & 15) << 4 | (x & 15)] >>> (zs & 15);
                    for (; m != 0; m &= m - 1) {
                        int t = Integer.numberOfTrailingZeros(m);
                        int z = zs + t;
                        boolean touches = false;
                        if ((fm >>> t & 1) != 0) { // a full cube
                            touches = x < rx1 && x + 1.0 > rx0 && y < ry1 && y + 1.0 > ry0 && z < rz1 && z + 1.0 > rz0;
                        } else {
                            double[] local = flatShape(sec, x, y, z, ctx);
                            for (int k = 0; k < local.length; k += 6) {
                                if (local[k] + x < rx1 && local[k + 3] + x > rx0 && local[k + 1] + y < ry1 && local[k + 4] + y > ry0
                                        && local[k + 2] + z < rz1 && local[k + 5] + z > rz0) {
                                    touches = true;
                                    break;
                                }
                            }
                        }
                        if (!touches) continue;
                        double ex = x + 0.5 - ox, ey = y + 0.5 - oy, ez = z + 0.5 - oz;
                        double d = ex * ex + ey * ey + ez * ez;
                        // Vec3i.compareTo (y, then z, then x) of the best so far against this block
                        if (!found || d < bestD || (d == bestD && (by != y ? by < y : bz != z ? bz < z : bx < x))) {
                            found = true;
                            bx = x;
                            by = y;
                            bz = z;
                            bestD = d;
                        }
                    }
                }
        return found ? new int[]{bx, by, bz} : null;
    }

    /** Whether any block in the inclusive range holds a fluid (see {@link #fluid}). */
    public boolean anyFluid(int x0, int x1, int y0, int y1, int z0, int z1) {
        return anyIn(x0, x1, y0, y1, z0, z1, false);
    }

    /** Whether any block in the inclusive range does something to a player inside it: a stuck override, or BlockState.actsInside. */
    public boolean anyInside(int x0, int x1, int y0, int y1, int z0, int z1) {
        return anyIn(x0, x1, y0, y1, z0, z1, true);
    }

    private boolean anyIn(int x0, int x1, int y0, int y1, int z0, int z1, boolean inside) {
        Grid g = grid();
        Section sec = null;
        int lcx = Integer.MIN_VALUE, lcy = 0, lcz = 0;
        for (int x = x0; x <= x1; x++)
            for (int y = y0; y <= y1; y++)
                for (int zs = z0, ze; zs <= z1; zs = ze + 1) {
                    int cx = x >> 4, cy = y >> 4, cz = zs >> 4;
                    ze = Math.min(z1, (cz << 4) + 15);
                    if (cx != lcx || cy != lcy || cz != lcz) {
                        lcx = cx;
                        lcy = cy;
                        lcz = cz;
                        sec = sectionAt(g, cx, cy, cz);
                    }
                    if (sec == null) continue;
                    int m = sec.rows[(y & 15) << 4 | (x & 15)] >>> (zs & 15) & ((2 << (ze - zs)) - 1);
                    for (; m != 0; m &= m - 1) {
                        BlockState st = sec.states[slot(x, y, zs + Integer.numberOfTrailingZeros(m))];
                        if (inside ? stuck(st) != null || st.actsInside() : fluid(st) != null) return true;
                    }
                }
        return false;
    }

    private final Map<List<Box>, double[]> flatOf = new java.util.IdentityHashMap<>();
    private static final double[] NO_BOXES = new double[0];

    /** The shape of the block at (x, y, z), which has a state, as local boxes of six doubles; cached like localShape's. */
    private double[] flatShape(Section sec, int x, int y, int z, Ctx ctx) {
        int i = slot(x, y, z);
        double[][] f = sec.flat;
        if (f != null) {
            double[] c = f[i];
            if (c != null) return c;
        }
        List<Box> l = localShape(sec, x, y, z, ctx);
        if (l == null) return NO_BOXES;
        double[] a;
        if (l.isEmpty()) a = NO_BOXES;
        else synchronized (flatOf) { // most blocks share their shape list: one array each, so the hot ones stay in the cache
            a = flatOf.get(l);
            if (a == null) {
                a = new double[l.size() * 6];
                for (int k = 0; k < a.length; k += 6) {
                    Box b = l.get(k / 6);
                    a[k] = b.x0();
                    a[k + 1] = b.y0();
                    a[k + 2] = b.z0();
                    a[k + 3] = b.x1();
                    a[k + 4] = b.y1();
                    a[k + 5] = b.z1();
                }
                if (sec.shapes != null && sec.shapes[i] == l) flatOf.put(l, a);
            }
        }
        List<Box>[] shapes = sec.shapes;
        if (shapes != null && shapes[i] == l) { // cacheable: not player-dependent
            if (f == null) sec.flat = f = new double[4096][];
            f[i] = a;
            if (l == Blocks.FULL) {
                int[] fr = sec.full;
                if (fr == null) sec.full = fr = new int[256];
                fr[(y & 15) << 4 | (x & 15)] |= 1 << (z & 15);
            }
        }
        return a;
    }

    // Shapes are cached per position, except for blocks whose shape depends on the player.
    private List<Box> localShape(int x, int y, int z, Ctx ctx) {
        Section sec = section(x, y, z, false);
        return sec == null ? null : localShape(sec, x, y, z, ctx);
    }

    private List<Box> localShape(Section sec, int x, int y, int z, Ctx ctx) {
        int i = slot(x, y, z);
        List<Box>[] shapes = sec.shapes;
        List<Box> cached = shapes == null ? null : shapes[i]; // only non-contextual shapes are ever cached; edits and define() clear them
        if (cached != null) return cached;
        BlockState st = sec.states[i];
        if (st == null) return null;
        if (Blocks.CONTEXT_SHAPES.contains(st.name) || custom(st.name) != null) {
            return Blocks.collision(this, x, y, z, st, ctx);
        }
        cached = Blocks.collision(this, x, y, z, st, ctx);
        if (shapes == null) sec.shapes = shapes = newShapes();
        shapes[i] = cached;
        shapesCached = true;
        return cached;
    }
}
