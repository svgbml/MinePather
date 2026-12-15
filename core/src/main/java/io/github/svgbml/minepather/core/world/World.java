package io.github.svgbml.minepather.core.world;

import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.physics.Mth;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A block world: storage, block behaviour, collision queries and fluids.
 *
 * <p>Thread rule: edits ({@code set}, {@code fill}, {@code define}...) come from one thread, with no query running.
 * Queries (collisions, fluids, {@code get}) may run on many threads at once: the shape caches they fill are made
 * under the section's lock and published with release/acquire, so a thread never sees a half-made entry.
 */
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

    /**
     * Boxes of the entities a player collides with (boats, shulkers, from 1.21.6 happy ghasts: those whose
     * canBeCollidedWith says so), six doubles each. They join the collision scans and noCollision as the game's
     * getEntityCollisions does (found within 1e-7 of the region), not the supporting-block search. Set once from a
     * snapshot, before a plan, and never changed while one runs: the array is replaced, not edited.
     */
    private volatile double[] entityBoxes = new double[0];

    /**
     * Sets the entity boxes (see the field), copied. An edit: the version changes, and a fingerprint of the blocks
     * ({@link #contentKey}, when set) takes the boxes in, so a guide map made without them isn't reused.
     */
    public World entityBoxes(List<Box> boxes) {
        double[] a = new double[boxes.size() * 6];
        long key = contentKey;
        for (int k = 0; k < boxes.size(); k++) {
            Box b = boxes.get(k);
            double[] v = {b.x0(), b.y0(), b.z0(), b.x1(), b.y1(), b.z1()};
            System.arraycopy(v, 0, a, k * 6, 6);
            for (double d : v) key = (key ^ Double.doubleToLongBits(d)) * 1099511628211L;
        }
        if (contentKey != 0 && a.length > 0) contentKey = key == 0 ? 1 : key;
        entityBoxes = a;
        version++;
        return this;
    }

    /**
     * Where it rains (Level.isRainingAt, as the client's snapshot sees it): per column (x, z), the height from which
     * rain reaches it; empty by default. Set before a plan and taken as constant while it runs: the map is replaced,
     * not edited.
     */
    private volatile Map<Long, Integer> rain = Map.of();

    /** Rain falls on column (x, z) from height y up (the block above the column's top). An edit: the version changes. */
    public World rainFrom(int x, int z, int y) {
        Map<Long, Integer> m = new HashMap<>(rain);
        m.put(columnKey(x, z), y);
        rain = Map.copyOf(m);
        if (contentKey != 0) {
            long key = ((contentKey ^ columnKey(x, z)) * 1099511628211L ^ y) * 1099511628211L;
            contentKey = key == 0 ? 1 : key;
        }
        version++;
        return this;
    }

    /**
     * {@link #rainFrom(int, int, int)} for many columns in one edit: {@code xzy} holds {x, z, y} triples, a later
     * triple of a column over an earlier one. A snapshot marks thousands of columns, which one call each would copy the
     * map for. No columns: no edit.
     */
    public World rainFrom(int[] xzy) {
        if (xzy.length % 3 != 0) throw new IllegalArgumentException(xzy.length + " numbers, not {x, z, y} triples");
        if (xzy.length == 0) return this;
        Map<Long, Integer> m = new HashMap<>(rain);
        long key = contentKey;
        for (int k = 0; k < xzy.length; k += 3) {
            long col = columnKey(xzy[k], xzy[k + 1]);
            m.put(col, xzy[k + 2]);
            key = ((key ^ col) * 1099511628211L ^ xzy[k + 2]) * 1099511628211L;
        }
        rain = Map.copyOf(m);
        if (contentKey != 0) contentKey = key == 0 ? 1 : key;
        version++;
        return this;
    }

    /** Whether it rains on block (x, y, z): rain falls on its column from y or below. */
    public boolean rainAt(int x, int y, int z) {
        Map<Long, Integer> m = rain;
        if (m.isEmpty()) return false;
        Integer from = m.get(columnKey(x, z));
        return from != null && y >= from;
    }

    private static long columnKey(int x, int z) {
        return (long) x << 32 | (z & 0xFFFFFFFFL);
    }

    /** The entity boxes (see the field). */
    public List<Box> entityBoxes() {
        double[] a = entityBoxes;
        List<Box> out = new ArrayList<>(a.length / 6);
        for (int k = 0; k < a.length; k += 6) out.add(new Box(a[k], a[k + 1], a[k + 2], a[k + 3], a[k + 4], a[k + 5]));
        return out;
    }

    /** Column tops over an area, {@link #surfaceY} per column in x-major order, and the version they were worked out at. */
    private record Tops(int x0, int z0, int sx, int sz, int[] tops, int version) {
        boolean has(int x, int z) {
            return x >= x0 && z >= z0 && x < x0 + sx && z < z0 + sz;
        }

        int at(int x, int z) {
            return tops[(x - x0) * sz + z - z0];
        }
    }

    /** The tops the game handed over ({@link #surface}), or null; and those worked out from the stored blocks. */
    private volatile Tops givenTops, storedTops;

    /**
     * Sets the surface of the columns from (x0, z0), sx by sz of them, as the game's heightmap has it (x-major,
     * copied): the world may hold only a box, and a hill's top cut off at its lid is no open sky. Set once, before a
     * plan, like {@link #entityBoxes(List)}: an edit, and the fingerprint takes the tops in.
     */
    public World surface(int x0, int z0, int sx, int sz, int[] tops) {
        if (tops.length != sx * sz) throw new IllegalArgumentException(sx + " by " + sz + " columns, not " + tops.length);
        long key = contentKey;
        for (int t : tops) key = (key ^ t) * 1099511628211L;
        if (contentKey != 0) contentKey = key == 0 ? 1 : key;
        givenTops = new Tops(x0, z0, sx, sz, tops.clone(), -1);
        version++;
        return this;
    }

    /**
     * The lowest feet block under the open sky in column (x, z): the first y above the column's highest block with a
     * collision box or a fluid, as the game's MOTION_BLOCKING heightmap has it (plants and torches don't count; glass,
     * leaves and water do), or that block's own y when it is lower than a full block or a fluid (the feet stand in a
     * bottom slab, a path block, the top of the water). From the tops {@link #surface} set where it covers the column,
     * else worked out from the stored blocks once per {@link #version}; {@link #minY} for an empty column.
     */
    public int surfaceY(int x, int z) {
        Tops g = givenTops;
        if (g != null && g.has(x, z)) return g.at(x, z);
        Tops t = storedTops;
        if (t == null || t.version != version) storedTops = t = storedTops();
        return t.has(x, z) ? t.at(x, z) : minY;
    }

    /** {@link #surfaceY} of every column in {@link #bounds}, from the stored blocks. */
    private Tops storedTops() {
        int v = version;
        int[] b = bounds();
        if (b == null) return new Tops(0, 0, 0, 0, new int[0], v);
        int sx = b[3] - b[0] + 1, sz = b[5] - b[2] + 1;
        int[] tops = new int[sx * sz];
        for (int ix = 0; ix < sx; ix++)
            for (int iz = 0; iz < sz; iz++) {
                int x = b[0] + ix, z = b[2] + iz, top = minY;
                for (int y = b[4]; y >= b[1]; y--) {
                    BlockState st = get(x, y, z);
                    if (st == null) continue;
                    if (fluid(st) != null) {
                        top = y;
                        break;
                    }
                    List<Box> boxes = Blocks.collision(this, x, y, z, st, null);
                    if (boxes.isEmpty()) continue;
                    double high = 0;
                    for (Box bx : boxes) high = Math.max(high, bx.y1());
                    top = high < 1 ? y : y + 1;
                    break;
                }
                tops[ix * sz + iz] = top;
            }
        return new Tops(b[0], b[2], sx, sz, tops, v);
    }

    /** Whether some shape may reach out of its own block (see the field): then a block's boxes don't tell its neighbours'. */
    public boolean wide() {
        return wide;
    }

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
    public final TriggerList triggers = new TriggerList();

    /** A list of triggers that counts its edits, so that the index over it knows when to rebuild. */
    public static final class TriggerList extends ArrayList<Trigger> {
        /** Changes with every edit of the list: an add, a remove, a set, a clear. */
        public int edits() {
            return modCount;
        }

        @Override
        public Trigger set(int index, Trigger t) {
            modCount++; // ArrayList.set leaves it alone
            return super.set(index, t);
        }
    }

    /** Non-area triggers with boxes bigger than this (blocks) are scanned rather than listed by block. */
    private static final int BIG_TRIGGER = 1024;

    /** The triggers by block, made from the list on first use after it changed; immutable once made. */
    private record TriggerIndex(int edits, Trigger[] all, BlockTable at, int[] big, BlockTable plates, int[] areas) {}
    // at: by block, the positions (in the list) of the non-area triggers whose box holds it, in list order; big: the
    // non-area ones too big for that; plates: by block, the plates in it (a plate's touch box lies inside its block);
    // areas: the area triggers, whose boxes can be huge

    private volatile TriggerIndex triggerIndex;

    private TriggerIndex triggerIndex() {
        TriggerIndex ix = triggerIndex;
        int edits = triggers.edits();
        if (ix != null && ix.edits == edits) return ix;
        Trigger[] all = triggers.toArray(new Trigger[0]);
        Map<Long, List<Integer>> at = new HashMap<>(), plates = new HashMap<>();
        List<Integer> big = new ArrayList<>(), areas = new ArrayList<>();
        for (int p = 0; p < all.length; p++) {
            Trigger t = all[p];
            if (t.area()) {
                areas.add(p);
                continue;
            }
            long sx = (long) t.x2() - t.x1() + 1, sy = (long) t.y2() - t.y1() + 1, sz = (long) t.z2() - t.z1() + 1;
            if (sx > 0 && sy > 0 && sz > 0) { // an empty box holds no block
                if (sx * sy * sz > BIG_TRIGGER) big.add(p);
                else for (int x = t.x1(); x <= t.x2(); x++)
                    for (int y = t.y1(); y <= t.y2(); y++)
                        for (int z = t.z1(); z <= t.z2(); z++) at.computeIfAbsent(key(x, y, z), k -> new ArrayList<>()).add(p);
            }
            if (t.button() == null) plates.computeIfAbsent(key(t.x1(), t.y1(), t.z1()), k -> new ArrayList<>()).add(p);
        }
        ix = new TriggerIndex(edits, all, new BlockTable(at), ints(big), new BlockTable(plates), ints(areas));
        triggerIndex = ix;
        return ix;
    }

    private static int[] ints(List<Integer> l) {
        int[] a = new int[l.size()];
        for (int i = 0; i < a.length; i++) a[i] = l.get(i);
        return a;
    }

    /** Block key to a list of ints, open addressing, with the bounds of the blocks held to turn most misses away. */
    private static final class BlockTable {
        private final long[] keys;
        private final int[][] vals;
        private final int x0, y0, z0, x1, y1, z1;

        BlockTable(Map<Long, List<Integer>> m) {
            int n = Integer.highestOneBit(Math.max(1, m.size()) * 2 - 1) << 1;
            keys = new long[n];
            vals = new int[n][];
            int[] b = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
            for (Map.Entry<Long, List<Integer>> e : m.entrySet()) {
                long k = e.getKey();
                int i = mix(k) & (n - 1);
                while (vals[i] != null) i = (i + 1) & (n - 1);
                keys[i] = k;
                vals[i] = ints(e.getValue());
                b[0] = Math.min(b[0], keyX(k)); b[1] = Math.min(b[1], keyY(k)); b[2] = Math.min(b[2], keyZ(k));
                b[3] = Math.max(b[3], keyX(k)); b[4] = Math.max(b[4], keyY(k)); b[5] = Math.max(b[5], keyZ(k));
            }
            x0 = b[0]; y0 = b[1]; z0 = b[2]; x1 = b[3]; y1 = b[4]; z1 = b[5];
        }

        /** The ints listed for the block, or null. */
        int[] get(int x, int y, int z) {
            if (x < x0 || x > x1 || y < y0 || y > y1 || z < z0 || z > z1) return null;
            long k = key(x, y, z);
            int mask = keys.length - 1;
            for (int i = mix(k) & mask; ; i = (i + 1) & mask) {
                int[] v = vals[i];
                if (v == null || keys[i] == k) return v;
            }
        }
    }

    /** The button or plate trigger whose box holds this feet block, or null (an area is no place to press from). */
    public Trigger triggerAt(int x, int y, int z) {
        TriggerIndex ix = triggerIndex();
        int best = Integer.MAX_VALUE;
        int[] ps = ix.at.get(x, y, z);
        if (ps != null) for (int p : ps) if (ix.all[p].contains(x, y, z)) {
            best = p;
            break;
        }
        for (int p : ix.big) {
            if (p >= best) break;
            if (ix.all[p].contains(x, y, z)) best = p;
        }
        return best == Integer.MAX_VALUE ? null : ix.all[best];
    }

    /**
     * The first map button (in list order) whose trigger box holds the feet block of a player with feet at (x, y, z)
     * and this body, and whose commands pick the player; or null.
     */
    public Trigger buttonAt(double x, double y, double z, Box body) {
        TriggerIndex ix = triggerIndex();
        int bx = Mth.floor(x), by = Mth.floor(y), bz = Mth.floor(z);
        int best = Integer.MAX_VALUE;
        int[] ps = ix.at.get(bx, by, bz);
        if (ps != null) for (int p : ps) {
            Trigger t = ix.all[p];
            if (t.button() != null && t.contains(bx, by, bz) && t.picks(x, y, z, body)) {
                best = p;
                break;
            }
        }
        for (int p : ix.big) {
            if (p >= best) break;
            Trigger t = ix.all[p];
            if (t.button() != null && t.contains(bx, by, bz) && t.picks(x, y, z, body)) best = p;
        }
        return best == Integer.MAX_VALUE ? null : ix.all[best];
    }

    /**
     * The first trigger (in list order) set off by a player with feet at (x, y, z) and this body: a plate the body
     * touches (BasePressurePlateBlock: any entity in its touch box) or an area holding the feet block, whose commands
     * pick the player; or null.
     */
    public Trigger touchedPlate(double x, double y, double z, Box body) {
        TriggerIndex ix = triggerIndex();
        int best = Integer.MAX_VALUE;
        // a plate's touch box lies inside its block, so only the blocks the body overlaps can hold one it touches
        for (int bx = Mth.floor(body.x0()); bx <= Mth.floor(body.x1()); bx++)
            for (int by = Mth.floor(body.y0()); by <= Mth.floor(body.y1()); by++)
                for (int bz = Mth.floor(body.z0()); bz <= Mth.floor(body.z1()); bz++) {
                    int[] ps = ix.plates.get(bx, by, bz);
                    if (ps == null) continue;
                    for (int p : ps) {
                        if (p >= best) break;
                        Trigger t = ix.all[p];
                        if (t.touches(body) && t.picks(x, y, z, body)) best = p;
                    }
                }
        int fx = Mth.floor(x), fy = Mth.floor(y), fz = Mth.floor(z);
        for (int p : ix.areas) {
            if (p >= best) break;
            Trigger t = ix.all[p];
            if (t.contains(fx, fy, fz) && t.picks(x, y, z, body)) best = p;
        }
        return best == Integer.MAX_VALUE ? null : ix.all[best];
    }

    public static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | (y & 0xFFFL);
    }

    // --- editing ---
    public World set(int x, int y, int z, BlockState st) {
        edited();
        boolean air = st == null || st.is(BlockState.AIR);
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
            if (!air) stored(st);
            sec.version = version;
        }
        clearShapes(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1); // neighbours' shapes (fences, stairs) may change
        return this;
    }

    /**
     * Stores the whole section (cx, cy, cz) at once, as 4096 {@link #set}s would, but with one edit: {@link #version}
     * rises by one and the shapes are cleared once.
     *
     * @param states 4096 states in slot order, {@code (y & 15) << 8 | (z & 15) << 4 | (x & 15)}; null or an air name for
     *               air. The array is copied.
     * @throws IllegalArgumentException if {@code states} doesn't hold 4096 entries
     */
    public World putSection(int cx, int cy, int cz, BlockState[] states) {
        if (states.length != 4096) throw new IllegalArgumentException("a section has 4096 blocks, not " + states.length);
        edited();
        long k = key(cx, cy, cz);
        Section sec = sections.get(k);
        if (sec == null) {
            boolean any = false;
            for (BlockState st : states) if (st != null && !st.is(BlockState.AIR)) {
                any = true;
                break;
            }
            if (!any) return this; // nothing to store, as set leaves air alone
            sec = new Section();
            sections.put(k, sec);
            grid = null;
        }
        count -= sec.count;
        sec.count = 0;
        Arrays.fill(sec.rows, 0);
        for (int i = 0; i < 4096; i++) {
            BlockState st = states[i];
            if (st != null && st.is(BlockState.AIR)) st = null;
            sec.states[i] = st;
            if (st == null) continue;
            sec.count++;
            sec.rows[(i >> 8) << 4 | (i & 15)] |= 1 << (i >> 4 & 15);
            stored(st);
        }
        count += sec.count;
        sec.version = version;
        int x0 = cx << 4, y0 = cy << 4, z0 = cz << 4;
        clearShapes(x0 - 1, y0 - 1, z0 - 1, x0 + 16, y0 + 16, z0 + 16);
        return this;
    }

    /**
     * The world's {@link #version} after the last edit that touched the section (cx, cy, cz), or 0 if it was never
     * stored: an answer worked out from one section's blocks holds while this stays the same. Definitions
     * ({@link #define}) don't change it. A subclass that overrides {@link #get} must override this too, or return -1,
     * which means "unknown, never cache".
     */
    public long sectionVersion(int cx, int cy, int cz) {
        Section sec = sections.get(key(cx, cy, cz));
        return sec == null ? 0 : sec.version;
    }

    /** What every edit does first: a new version, and the bounds worked out again. */
    private void edited() {
        version++;
        boundsCache = null;
    }

    /** Notes what a stored (non-air) state says about the world's shapes. */
    private void stored(BlockState st) {
        if (st.boxes != null && !wide && !within(st.boxes)) wide = true;
        if (!contextual && st.contextShape()) contextual = true;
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
        volatile List<Box>[] shapes;
        /** The same shapes flat (six doubles a box, shifted to nothing: local coordinates), made on first use like shapes. */
        volatile double[][] flat;
        int count;
        /** The world's version after the last edit that touched this section (see sectionVersion). */
        int version;
        /** Which blocks are there: bit z of rows[y << 4 | x] is set when the block at (x, y, z) in the section has a state. */
        final int[] rows = new int[256];
        /** The same layout: blocks whose shape is known to be the plain full cube, so scans needn't fetch it. Cleared with shapes. */
        volatile int[] full;

        @SuppressWarnings("unchecked")
        synchronized List<Box>[] shapes() {
            List<Box>[] a = shapes;
            if (a == null) shapes = a = (List<Box>[]) new List[4096];
            return a;
        }

        synchronized double[][] flat() {
            double[][] a = flat;
            if (a == null) flat = a = new double[4096][];
            return a;
        }

        /** Marks the block at slot (row, bit) a full cube. */
        synchronized void markFull(int row, int bit) {
            int[] a = full;
            if (a == null) full = a = new int[256];
            INTS.setRelease(a, row, (int) INTS.getAcquire(a, row) | bit);
        }
    }

    // array entries written by one query thread and read by others: release on write, acquire on read
    private static final java.lang.invoke.VarHandle LISTS = java.lang.invoke.MethodHandles.arrayElementVarHandle(List[].class);
    private static final java.lang.invoke.VarHandle FLATS = java.lang.invoke.MethodHandles.arrayElementVarHandle(double[][].class);
    private static final java.lang.invoke.VarHandle INTS = java.lang.invoke.MethodHandles.arrayElementVarHandle(int[].class);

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

    private final SectionMap sections = new SectionMap();

    /**
     * Sections by {@link #key} of their section coordinates: open addressing on the long keys, so a lookup boxes
     * nothing. Many threads may read it at once while no edit runs.
     */
    private static final class SectionMap {
        private long[] keys = new long[64];
        private Section[] vals = new Section[64];
        private int size;

        Section get(long k) {
            long[] ks = keys;
            Section[] vs = vals;
            int mask = vs.length - 1;
            for (int i = mix(k) & mask; ; i = (i + 1) & mask) {
                Section sec = vs[i];
                if (sec == null || ks[i] == k) return sec;
            }
        }

        /** Adds a section under a key not yet used. */
        void put(long k, Section sec) {
            if ((size + 1) * 2 > vals.length) {
                long[] ks = keys;
                Section[] vs = vals;
                keys = new long[vs.length * 2];
                vals = new Section[vs.length * 2];
                for (int i = 0; i < vs.length; i++) if (vs[i] != null) insert(ks[i], vs[i]);
            }
            insert(k, sec);
            size++;
        }

        private void insert(long k, Section sec) {
            int mask = vals.length - 1;
            int i = mix(k) & mask;
            while (vals[i] != null) i = (i + 1) & mask;
            keys[i] = k;
            vals[i] = sec;
        }

        boolean isEmpty() {
            return size == 0;
        }

        void forEach(SectionVisitor v) {
            long[] ks = keys;
            Section[] vs = vals;
            for (int i = 0; i < vs.length; i++) if (vs[i] != null) v.visit(keyX(ks[i]), keyY(ks[i]), keyZ(ks[i]), vs[i]);
        }
    }

    /** A block or section key spread over the int bits, for open addressing. */
    private static int mix(long k) {
        long h = k * 0x9E3779B97F4A7C15L;
        return (int) (h ^ h >>> 32);
    }
    private volatile Grid grid;
    private volatile boolean shapesCached;

    private static int slot(int x, int y, int z) {
        return (y & 15) << 8 | (z & 15) << 4 | (x & 15);
    }

    private Section section(int x, int y, int z, boolean create) {
        if (create) {
            long k = key(x >> 4, y >> 4, z >> 4);
            Section sec = sections.get(k);
            if (sec == null) {
                sections.put(k, sec = new Section());
                grid = null; // the grid holds the sections there were
            }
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
        sections.forEach((cx, cy, cz, sec) -> {
            int[] c = {cx, cy, cz};
            for (int i = 0; i < 3; i++) {
                lo[i] = Math.min(lo[i], c[i]);
                hi[i] = Math.max(hi[i], c[i]);
            }
        });
        Grid g;
        if (sections.isEmpty()) {
            g = new Grid(new Section[0], 0, 0, 0, 0, 0, 0);
        } else {
            long n = (long) (hi[0] - lo[0] + 1) * (hi[1] - lo[1] + 1) * (hi[2] - lo[2] + 1);
            if (n > 4_000_000) {
                g = new Grid(null, 0, 0, 0, 0, 0, 0);
            } else {
                g = new Grid(new Section[(int) n], lo[0], lo[1], lo[2], hi[0] - lo[0] + 1, hi[1] - lo[1] + 1, hi[2] - lo[2] + 1);
                Grid gg = g;
                forEachSection((cx, cy, cz, sec) -> gg.cells[((cx - gg.x0) * gg.sy + cy - gg.y0) * gg.sz + cz - gg.z0] = sec);
            }
        }
        grid = g;
        return g;
    }

    private interface SectionVisitor {
        void visit(int cx, int cy, int cz, Section sec);
    }

    /** Every stored section, with its section coordinates. */
    private void forEachSection(SectionVisitor v) {
        sections.forEach(v);
    }

    /**
     * Drops the cached shapes of the sections that hold blocks in the inclusive range. An edit clears the range one
     * block round what it changed: a cached shape reads its neighbours at most one block away (custom shapes, which
     * might read more, are never cached).
     */
    private void clearShapes(int x0, int y0, int z0, int x1, int y1, int z1) {
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++)
            for (int cy = y0 >> 4; cy <= y1 >> 4; cy++)
                for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
                    Section sec = sections.get(key(cx, cy, cz));
                    if (sec == null) continue;
                    sec.shapes = null;
                    sec.flat = null;
                    sec.full = null;
                }
        // flatOf only shares arrays between equal shape lists, so it may keep lists no section holds any more; keep it small
        if (flatOf.size() > FLAT_OF_MAX) synchronized (flatOf) {
            flatOf.clear();
        }
    }

    /** Most entries flatOf keeps before it starts over. */
    private static final int FLAT_OF_MAX = 1 << 16;

    /** Drops every cached shape: after a definition, which can change any block's shape. */
    private void clearShapes() {
        if (!shapesCached) return;
        forEachSection((cx, cy, cz, sec) -> {
            sec.shapes = null;
            sec.flat = null;
            sec.full = null;
        });
        synchronized (flatOf) {
            flatOf.clear();
        }
        shapesCached = false;
    }

    public int size() {
        return count;
    }

    /** Whether the section (cx, cy, cz) holds cached shapes: for tests. */
    boolean shapesCachedAt(int cx, int cy, int cz) {
        Section sec = sections.get(key(cx, cy, cz));
        return sec != null && sec.shapes != null;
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
        forEachSection((cx, cy, cz, sec) -> {
            if (sec.count == 0) return;
            int sx = cx << 4, sy = cy << 4, sz = cz << 4;
            // a whole section inside what is already covered can't widen it
            if (sx >= b[0] && sx + 15 <= b[3] && sy >= b[1] && sy + 15 <= b[4] && sz >= b[2] && sz + 15 <= b[5]) return;
            for (int i = 0; i < 4096; i++) {
                if (sec.states[i] == null) continue;
                int x = sx + (i & 15), y = sy + (i >> 8), z = sz + (i >> 4 & 15);
                b[0] = Math.min(b[0], x); b[1] = Math.min(b[1], y); b[2] = Math.min(b[2], z);
                b[3] = Math.max(b[3], x); b[4] = Math.max(b[4], y); b[5] = Math.max(b[5], z);
            }
        });
        boundsCache = b;
        return b.clone();
    }

    /** Every stored block by {@link #key}: a copy made on each call, so for small worlds and tests only. */
    public Map<Long, BlockState> blocks() {
        Map<Long, BlockState> out = new HashMap<>();
        forEachSection((cx, cy, cz, sec) -> {
            if (sec.count == 0) return;
            int sx = cx << 4, sy = cy << 4, sz = cz << 4;
            for (int i = 0; i < 4096; i++)
                if (sec.states[i] != null) out.put(key(sx + (i & 15), sy + (i >> 8), sz + (i >> 4 & 15)), sec.states[i]);
        });
        return out;
    }

    /**
     * The stored blocks inside the inclusive box b ({minX, minY, minZ, maxX, maxY, maxZ}) whose state {@code want}
     * takes, as {x, y, z}, in no set order. Goes through the stored sections only, so an empty box costs nothing.
     */
    public List<int[]> find(int[] b, java.util.function.Predicate<BlockState> want) {
        List<int[]> out = new ArrayList<>();
        forEachSection((cx, cy, cz, sec) -> {
            int sx = cx << 4, sy = cy << 4, sz = cz << 4;
            if (sec.count == 0 || sx > b[3] || sx + 15 < b[0] || sy > b[4] || sy + 15 < b[1] || sz > b[5] || sz + 15 < b[2]) return;
            for (int i = 0; i < 4096; i++) {
                BlockState st = sec.states[i];
                if (st == null || !want.test(st)) continue;
                int x = sx + (i & 15), y = sy + (i >> 8), z = sz + (i >> 4 & 15);
                if (x >= b[0] && x <= b[3] && y >= b[1] && y <= b[4] && z >= b[2] && z <= b[5]) out.add(new int[]{x, y, z});
            }
        });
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
        scan(region, ctx, out, true);
    }

    /**
     * The blocks' boxes alone of {@link #collisionBoxes(Box, Ctx, Boxes)}, without entities: what a ray of
     * ClipContext.Block.COLLIDER meets (a thrown item's flight, an explosion's view of you).
     */
    public void blockBoxes(Box region, Ctx ctx, Boxes out) {
        scan(region, ctx, out, false);
    }

    private void scan(Box region, Ctx ctx, Boxes out, boolean entities) {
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
        if (!entities) return;
        double[] e = entityBoxes;
        for (int k = 0; k < e.length; k += 6)
            if (touchesEntity(e, k, rx0, ry0, rz0, rx1, ry1, rz1)) out.add(e[k], e[k + 1], e[k + 2], e[k + 3], e[k + 4], e[k + 5]);
    }

    /**
     * Whether entity box k of e is found for the region (EntityGetter.getEntityCollisions: entities whose box meets the
     * region grown by 1e-7, none for a region under 1e-7 in size).
     */
    private static boolean touchesEntity(double[] e, int k, double rx0, double ry0, double rz0, double rx1, double ry1, double rz1) {
        if ((rx1 - rx0 + ry1 - ry0 + rz1 - rz0) / 3.0 < 1.0E-7) return false;
        return e[k] < rx1 + 1.0E-7 && e[k + 3] > rx0 - 1.0E-7 && e[k + 1] < ry1 + 1.0E-7 && e[k + 4] > ry0 - 1.0E-7
                && e[k + 2] < rz1 + 1.0E-7 && e[k + 5] > rz0 - 1.0E-7;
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
        double[] e = entityBoxes;
        for (int k = 0; k < e.length; k += 6)
            if (touchesEntity(e, k, rx0, ry0, rz0, rx1, ry1, rz1)) return false;
        return true;
    }

    /**
     * The block touching {@code region} (as shapesIn finds them) nearest to (ox, oy, oz) by the distance from its
     * centre, ties to the highest y, then z, then x: PlayerSim's supporting block. {x, y, z}, or null if none.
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
            double[] c = (double[]) FLATS.getAcquire(f, i);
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
                List<Box>[] sh = sec.shapes;
                if (sh != null && LISTS.getAcquire(sh, i) == l) flatOf.put(l, a);
            }
        }
        List<Box>[] shapes = sec.shapes;
        if (shapes != null && LISTS.getAcquire(shapes, i) == l) { // cacheable: not player-dependent
            if (f == null) f = sec.flat();
            FLATS.setRelease(f, i, a);
            if (l == Blocks.FULL) sec.markFull((y & 15) << 4 | (x & 15), 1 << (z & 15));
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
        @SuppressWarnings("unchecked")
        List<Box> cached = shapes == null ? null : (List<Box>) LISTS.getAcquire(shapes, i); // only non-contextual shapes are ever cached; edits and define() clear them
        if (cached != null) return cached;
        BlockState st = sec.states[i];
        if (st == null) return null;
        if (Blocks.CONTEXT_SHAPES.contains(st.name) || custom(st.name) != null) {
            return Blocks.collision(this, x, y, z, st, ctx);
        }
        cached = Blocks.collision(this, x, y, z, st, ctx);
        if (shapes == null) shapes = sec.shapes();
        LISTS.setRelease(shapes, i, cached);
        shapesCached = true;
        return cached;
    }
}
