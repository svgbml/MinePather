package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.Ctx;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds jumps of a kind round you (#findjump): pairs of block tops that look like the kind, nearest first, each proven
 * with {@link JumpCheck}, and kept only when the jump made is named the kind asked for. A 4b the planner takes as a
 * 3x1 is no find.
 * <p>
 * The kinds: the notation ({@code 4b}, {@code 3x1}, {@code 3+1}, {@code 5-2}, {@code 3x1+0.5}) by its gap, offset to
 * the side and height; {@code neo} (a block at body height on the line between the two tops), {@code headhitter} (a
 * ceiling 2 blocks or less over the take-off) and {@code ladder} (a climbable over the gap or at the landing).
 */
public final class JumpFinder {
    private JumpFinder() {
    }

    /** Blocks round you the finder looks, across and up and down; and the pairs it tries at most. */
    public static final int RADIUS = 48, HEIGHT = 16, CANDIDATES = 64;
    /** Blocks of run-up a check starts back from the take-off, at most. */
    static final int RUN_UP = 3;
    /** The longest gap of a notation kind. */
    static final int MAX_GAP = 8;
    /** The kinds with a shape test of their own. */
    public static final List<String> SHAPES = List.of("neo", "headhitter", "ladder");

    /** A jump found: the take-off and landing feet blocks, and the check that made it. */
    public record Found(Goal.Block from, Goal.Block to, JumpCheck.Result result) {
    }

    /** What a search found, and how many candidates it checked. */
    public record Search(List<Found> found, int checked) {
    }

    private static final Pattern NOTATION = Pattern.compile("(\\d+)(?:(b)|x(\\d+))?([+-]\\d+(?:\\.\\d+)?)?");

    /** Whether #findjump knows the kind: the notation, or neo, headhitter, ladder. */
    public static boolean known(String kind) {
        return SHAPES.contains(kind) || notation(kind) != null;
    }

    /**
     * {gap, side, dy} of a notation kind as JumpKind writes it ({@code 4b}, {@code 3x1}, {@code 3+1}, {@code 3x1-0.5});
     * null for anything else.
     */
    static double[] notation(String kind) {
        Matcher m = NOTATION.matcher(kind);
        if (!m.matches()) return null;
        boolean b = m.group(2) != null, x = m.group(3) != null, h = m.group(4) != null;
        if (b == h && !(x && !b)) return null; // "4" and "4b+1" aren't names; "3x1" and "3x1+1" are
        int gap = Integer.parseInt(m.group(1)), side = x ? Integer.parseInt(m.group(3)) : 0;
        if (gap > MAX_GAP || x && (side == 0 || side > gap + 1)) return null;
        double dy = h ? Double.parseDouble(m.group(4)) : 0;
        if (h && (dy == 0 || Math.abs(dy * 16 - Math.round(dy * 16)) > 1e-9 || Math.abs(dy) > 8)) return null;
        return new double[]{gap, side, dy};
    }

    /** A block top to stand on: the block, and the height the feet stand at. */
    private record Top(int x, int y, int z, double top) {
        int feet() {
            return (int) Math.floor(top + 1e-6);
        }
    }

    private static long key(int x, int z) {
        return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
    }

    /**
     * The tops in box: a block whose collision boxes hold up a player standing in its middle, with room for the body
     * (1.8) over it, and no water or lava where the feet stand. By column, lowest first.
     */
    private static Map<Long, List<Top>> tops(World w, int[] box) {
        Map<Long, List<Top>> out = new HashMap<>();
        for (int x = box[0]; x <= box[3]; x++)
            for (int z = box[2]; z <= box[5]; z++) {
                List<Top> col = null;
                boolean aboveSolid = false; // the block over this one has a box from its bottom up: no room
                for (int y = box[4] + 2; y >= box[1]; y--) {
                    BlockState st = w.get(x, y, z);
                    List<Box> shape = st == null ? List.of() : w.shape(x, y, z, st, null);
                    boolean solidBottom = false;
                    double top = -1;
                    for (Box b : shape) {
                        if (b.y0() < 1e-6 && b.x0() < 0.2 && b.x1() > 0.8 && b.z0() < 0.2 && b.z1() > 0.8) solidBottom = true;
                        if (b.x0() < 0.8 && b.x1() > 0.2 && b.z0() < 0.8 && b.z1() > 0.2) top = Math.max(top, b.y1());
                    }
                    if (top >= 0 && y <= box[4] && !(aboveSolid && top <= 1 + 1e-6)) {
                        double t = y + top;
                        BlockState feet = w.get(x, (int) Math.floor(t + 1e-6), z);
                        if ((feet == null || w.fluid(feet) == null)
                                && w.noCollision(new Box(x + 0.2, t + 1e-4, z + 0.2, x + 0.8, t + 1.8, z + 0.8), new Ctx(t, false, 0))) {
                            if (col == null) col = new ArrayList<>(2);
                            col.add(0, new Top(x, y, z, t));
                        }
                    }
                    aboveSolid = solidBottom;
                }
                if (col != null) out.put(key(x, z), col);
            }
        return out;
    }

    /**
     * Pairs {@code {fx, fy, fz, tx, ty, tz}} of feet blocks that look like {@code kind}, nearest to {@code near} (x, y,
     * z) first, at most {@link #CANDIDATES}. For the notation kinds the gap is the blocks between along the longer
     * axis, the side offset the blocks along the other, and the height the difference of the tops to 1/16; no top
     * lies in between at the take-off's height or one below.
     */
    public static List<int[]> candidates(World w, int[] box, String kind, double[] near) {
        if (!known(kind)) throw new IllegalArgumentException("not a jump kind: " + kind);
        Map<Long, List<Top>> tops = tops(w, box);
        double[] n = notation(kind);
        List<int[]> along;  // {along, side} offsets to try
        double dyLo, dyHi;
        if (n != null) {
            along = List.of(new int[]{(int) n[0] + 1, (int) n[1]});
            dyLo = dyHi = n[2];
        } else {
            along = new ArrayList<>();
            for (int a = 2; a <= 5; a++) for (int s = 0; s <= 1; s++) along.add(new int[]{a, s});
            dyLo = kind.equals("ladder") ? -2 : -1;
            dyHi = kind.equals("ladder") ? 6 : 1;
        }
        List<double[]> pairs = new ArrayList<>(); // fx fy fz tx ty tz distance
        for (List<Top> col : tops.values())
            for (Top a : col)
                for (int[] as : along)
                    for (int[] d : directions(as[0], as[1])) {
                        List<Top> other = tops.get(key(a.x + d[0], a.z + d[1]));
                        if (other == null) continue;
                        for (Top b : other) {
                            double dy = Math.round((b.top - a.top) * 16) / 16.0;
                            if (dy < dyLo - 1e-9 || dy > dyHi + 1e-9) continue;
                            if (!clear(tops, a, b) || n == null && !shape(w, kind, a, b)) continue;
                            double dist = Math.hypot(Math.hypot(a.x + 0.5 - near[0], a.z + 0.5 - near[2]), a.top - near[1]);
                            pairs.add(new double[]{a.x, a.feet(), a.z, b.x, b.feet(), b.z, dist});
                        }
                    }
        pairs.sort(Comparator.comparingDouble((double[] p) -> p[6]).thenComparingDouble(p -> p[0]).thenComparingDouble(p -> p[2])
                .thenComparingDouble(p -> p[1]).thenComparingDouble(p -> p[3]).thenComparingDouble(p -> p[5]).thenComparingDouble(p -> p[4]));
        List<int[]> out = new ArrayList<>();
        for (int i = 0; i < Math.min(CANDIDATES, pairs.size()); i++) {
            double[] p = pairs.get(i);
            out.add(new int[]{(int) p[0], (int) p[1], (int) p[2], (int) p[3], (int) p[4], (int) p[5]});
        }
        return out;
    }

    /** The column offsets {along, side} reaches, every way round. */
    private static List<int[]> directions(int along, int side) {
        List<int[]> out = new ArrayList<>(8);
        for (int sa = -1; sa <= 1; sa += 2)
            for (int ss = -1; ss <= 1; ss += 2) {
                if (side == 0 && ss > 0) continue;
                out.add(new int[]{sa * along, ss * side});
                out.add(new int[]{ss * side, sa * along});
            }
        return out;
    }

    /** No top in the columns between a and b (the rectangle they span, less their own) at a's block height or one below. */
    private static boolean clear(Map<Long, List<Top>> tops, Top a, Top b) {
        for (int x = Math.min(a.x, b.x); x <= Math.max(a.x, b.x); x++)
            for (int z = Math.min(a.z, b.z); z <= Math.max(a.z, b.z); z++) {
                if (x == a.x && z == a.z || x == b.x && z == b.z) continue;
                List<Top> col = tops.get(key(x, z));
                if (col != null) for (Top t : col) if (t.y == a.y || t.y == a.y - 1) return false;
            }
        return true;
    }

    /** The shape tests of neo, headhitter and ladder. */
    private static boolean shape(World w, String kind, Top a, Top b) {
        switch (kind) {
            case "neo": { // a block at body height on the line between the middles of the two blocks, as JumpKind
                double lo = Math.max(a.top, b.top) + 0.1, hi = Math.min(a.top, b.top) + 1.7;
                double dx = b.x - a.x, dz = b.z - a.z;
                int steps = (int) Math.ceil(Math.hypot(dx, dz) / 0.05);
                for (int k = 1; k < steps; k++) {
                    double t = (double) k / steps, x = a.x + 0.5 + dx * t, z = a.z + 0.5 + dz * t;
                    int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
                    if (bx == a.x && bz == a.z || bx == b.x && bz == b.z) continue;
                    for (int y = (int) Math.floor(lo); y <= (int) Math.floor(hi); y++) {
                        BlockState st = w.get(bx, y, bz);
                        if (st == null) continue;
                        for (Box k2 : w.shape(bx, y, bz, st, null))
                            if (x - bx >= k2.x0() && x - bx <= k2.x1() && z - bz >= k2.z0() && z - bz <= k2.z1()
                                    && y + k2.y1() >= lo && y + k2.y0() <= hi) return true;
                    }
                }
                return false;
            }
            case "headhitter": // as JumpKind: a box over the take-off block from 1.8 to 2 over the feet
                return !w.noCollision(new Box(a.x, a.top + 1.8, a.z, a.x + 1, a.top + 2.0 + 1e-4, a.z + 1), new Ctx(a.top, false, 0));
            case "ladder": // a climbable over the gap or at the landing, up to the body over the higher top
                for (int x = Math.min(a.x, b.x); x <= Math.max(a.x, b.x); x++)
                    for (int z = Math.min(a.z, b.z); z <= Math.max(a.z, b.z); z++) {
                        if (x == a.x && z == a.z) continue;
                        for (int y = (int) Math.floor(Math.min(a.top, b.top)); y <= (int) Math.floor(Math.max(a.top, b.top)) + 1; y++) {
                            BlockState st = w.get(x, y, z);
                            if (st != null && w.climbable(st)) return true;
                        }
                    }
                return false;
            default:
                return false;
        }
    }

    /**
     * The jumps of {@code kind} in box, nearest its middle first, at most {@code max}: each candidate checked with
     * {@link JumpCheck} and the default settings, kept when made and named {@code kind}.
     */
    public static List<Found> find(World w, int[] box, String kind, int max, BooleanSupplier cancelled) {
        double[] middle = {(box[0] + box[3] + 1) / 2.0, (box[1] + box[4] + 1) / 2.0, (box[2] + box[5] + 1) / 2.0};
        return search(w, candidates(w, box, kind, middle), kind, max, cancelled).found();
    }

    /** Checks the candidates in order until {@code max} are found or {@code cancelled} turns true. */
    public static Search search(World w, List<int[]> candidates, String kind, int max, BooleanSupplier cancelled) {
        List<Found> out = new ArrayList<>();
        int checked = 0;
        for (int[] c : candidates) {
            if (out.size() >= max || cancelled.getAsBoolean()) break;
            checked++;
            Goal.Block from = new Goal.Block(c[0], c[1], c[2]), to = new Goal.Block(c[3], c[4], c[5]);
            JumpCheck.Result r = JumpCheck.check(w, start(w, c), to, new PlanSettings());
            if (r.made() && r.kind().equals(kind)) out.add(new Found(from, to, r));
        }
        return new Search(out, checked);
    }

    /**
     * The player for a candidate: in the middle of the take-off top facing the landing, or up to {@link #RUN_UP}
     * blocks back along the line where those are tops at the same height.
     */
    static PlayerSim start(World w, int[] c) {
        int dx = c[3] - c[0], dz = c[5] - c[2];
        int ux = 0, uz = 0;
        if (Math.abs(dx) >= Math.abs(dz)) ux = Integer.signum(dx);
        else uz = Integer.signum(dz);
        double feet = feetOn(w, c[0], c[1], c[2]);
        int back = 0;
        for (int k = 1; k <= RUN_UP; k++) {
            if (!(Math.abs(feetOn(w, c[0] - k * ux, c[1], c[2] - k * uz) - feet) <= 1e-6)) break; // NaN: no floor
            back = k;
        }
        int sx = c[0] - back * ux, sz = c[2] - back * uz;
        float yaw = (float) Math.toDegrees(Math.atan2(-(c[3] + 0.5 - (sx + 0.5)), c[5] + 0.5 - (sz + 0.5)));
        return new PlayerSim(w, sx + 0.5, feet, sz + 0.5, yaw);
    }

    /** The height the feet stand at in the feet block (x, y, z): the top of what is under them; NaN for nothing. */
    private static double feetOn(World w, int x, int y, int z) {
        for (int by = y; by >= y - 1; by--) {
            BlockState st = w.get(x, by, z);
            if (st == null) continue;
            double top = -1;
            for (Box b : w.shape(x, by, z, st, null))
                if (b.x0() < 0.8 && b.x1() > 0.2 && b.z0() < 0.8 && b.z1() > 0.2) top = Math.max(top, b.y1());
            if (top >= 0 && by + top >= y - 1e-6 && by + top < y + 1 - 1e-6) return by + top;
            if (by == y && top >= 0) return Double.NaN; // something in the feet block over its middle that isn't a floor
        }
        return Double.NaN;
    }
}
