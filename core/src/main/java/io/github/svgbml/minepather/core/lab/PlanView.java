package io.github.svgbml.minepather.core.lab;

import com.google.gson.GsonBuilder;
import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.Plan;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.Blocks;
import io.github.svgbml.minepather.core.world.World;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A run for the 3D viewer in tools/viewer/: the player at every tick with the keys held, each plan with the tick it
 * started at, and the blocks around the route (only the box the route passes, plus a few blocks). From the lab
 * ({@code --json-out}), a shown path replayed from its keys ({@link #replay}), or a goto recorded tick by tick in the
 * game ({@link #recorded}).
 */
public final class PlanView {
    /** Blocks kept around the route's box, sideways and up; below it a little more, so the floor of a drop shows. */
    public static final int MARGIN = 3, BELOW = 4;
    /** The most ticks a recorded run keeps (20 minutes); older ones are dropped. */
    public static final int MAX_RECORDED = 24_000;

    private final List<Map<String, Object>> ticks = new ArrayList<>();
    private final List<Map<String, Object>> plans = new ArrayList<>();
    /** Ticks dropped off the front of a recorded run. */
    private int dropped;
    private boolean capped;

    PlanView(PlayerSim start) {
        add(null, start);
    }

    private PlanView() {
    }

    /**
     * A shown path from its keys: the start settled (as {@link Lab#preview} does), then a tick per key; a plan entry
     * where each leg starts ({@code legEnds} are the preview's path indices where legs end).
     */
    public static PlanView replay(PlayerSim start, List<Inputs> keys, List<Integer> legEnds) {
        PlayerSim at = start.copy();
        PlanView v = new PlanView(at);
        int settled = Lab.settle(at, 0, v);
        int from = 0;
        for (int k = 0; k <= legEnds.size(); k++) {
            int to = k < legEnds.size() ? legEnds.get(k) : keys.size();
            if (k == legEnds.size() && from >= to) break;
            v.leg(settled + from, k + 1, to - from, k < legEnds.size());
            from = to;
        }
        for (Inputs in : keys) {
            at.tick(in);
            v.add(in, at);
        }
        return v;
    }

    /** An empty run, filled in by {@link #tick(double[], double[], float, String, boolean)} and {@link #plan}. */
    public static PlanView recorded() {
        PlanView v = new PlanView();
        v.capped = true;
        return v;
    }

    void tick(Inputs in, PlayerSim p) {
        add(in, p);
    }

    /** One recorded tick: feet, box width and height, yaw, the keys as {@link Lab#describe} words, on the ground. */
    public void tick(double[] pos, double[] size, float yaw, String keys, boolean ground) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("pos", new double[]{r(pos[0]), r(pos[1]), r(pos[2])});
        m.put("size", new double[]{r(size[0]), r(size[1])});
        m.put("yaw", r(yaw));
        m.put("keys", keys);
        m.put("ground", ground);
        ticks.add(m);
        if (capped && ticks.size() > MAX_RECORDED) {
            ticks.remove(0);
            dropped++;
            plans.removeIf(pl -> (int) pl.get("tick") <= 0);
            for (Map<String, Object> pl : plans) pl.put("tick", (int) pl.get("tick") - 1);
        }
    }

    /** Ticks held. */
    public int ticks() {
        return ticks.size();
    }

    /** Ticks recorded so far, dropped ones included: what a plan starting now gives as its tick. */
    public int recordedTicks() {
        return ticks.size() + dropped;
    }

    /** Plan entries. */
    public int legs() {
        return plans.size();
    }

    /** The feet at every tick held. */
    public List<double[]> positions() {
        List<double[]> out = new ArrayList<>(ticks.size());
        for (Map<String, Object> t : ticks) out.add(((double[]) t.get("pos")).clone());
        return out;
    }

    /** {minX, minY, minZ, maxX, maxY, maxZ} of the feet held; null with none. */
    public double[] bounds() {
        if (ticks.isEmpty()) return null;
        double[] lo = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE}, hi = {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (Map<String, Object> t : ticks) grow(lo, hi, (double[]) t.get("pos"));
        return new double[]{lo[0], lo[1], lo[2], hi[0], hi[1], hi[2]};
    }

    /** A replayed leg: as a plan entry, its ticks played whole. */
    private void leg(int t, int n, int length, boolean reached) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("tick", t);
        m.put("status", "leg " + n + (reached ? " reached" : ""));
        m.put("ticks", length);
        m.put("complete", reached);
        m.put("nodes", 0);
        plans.add(m);
    }

    /**
     * A plan made at tick {@code t} (for a recorded run, {@link #recordedTicks} when it started); {@code then} says what
     * the lab did when it was thrown away (null: played).
     */
    public void plan(int t, Plan plan, String then) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("tick", t - dropped);
        m.put("status", plan.text());
        m.put("ticks", then == null ? plan.ticks() : 0);
        m.put("complete", plan.complete());
        m.put("nodes", plan.nodesExpanded());
        if (then != null) m.put("then", then);
        plans.add(m);
    }

    private void add(Inputs in, PlayerSim p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("pos", new double[]{r(p.x), r(p.y), r(p.z)});
        Box b = p.bb();
        m.put("size", new double[]{r(b.x1() - b.x0()), r(b.y1() - b.y0())});
        m.put("yaw", r(in == null ? p.yaw : in.yaw()));
        m.put("keys", in == null ? "" : Lab.describe(in).replaceFirst("^yaw +\\S+ ?", ""));
        m.put("ground", p.onGround);
        ticks.add(m);
    }

    private static double r(double v) {
        return Math.round(v * 1000) / 1000.0;
    }

    public void write(Path file, World w, String map, List<Goal> legs, boolean reached, String end) throws IOException {
        double[] lo = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE}, hi = {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (Map<String, Object> t : ticks) grow(lo, hi, (double[]) t.get("pos"));
        // a goal other than a block is drawn as its block nearest where the run ends
        double[] last = ticks.isEmpty() ? new double[3] : (double[]) ticks.get(ticks.size() - 1).get("pos");
        List<Goal.Block> marks = new ArrayList<>();
        for (Goal g : legs) marks.add(g.nearest(w, (int) Math.floor(last[0]), (int) Math.floor(last[1]), (int) Math.floor(last[2])));
        for (Goal.Block g : marks) grow(lo, hi, new double[]{g.x(), g.y(), g.z()});
        int[] mb = w.bounds();
        int[] box = {(int) Math.floor(lo[0]) - MARGIN, (int) Math.floor(lo[1]) - BELOW, (int) Math.floor(lo[2]) - MARGIN,
                (int) Math.floor(hi[0]) + MARGIN, (int) Math.floor(hi[1]) + 2 + MARGIN, (int) Math.floor(hi[2]) + MARGIN};
        if (mb != null) for (int k = 0; k < 3; k++) {
            box[k] = Math.max(box[k], mb[k]);
            box[k + 3] = Math.min(box[k + 3], mb[k + 3]);
        }
        List<Map<String, Object>> blocks = new ArrayList<>();
        for (int x = box[0]; x <= box[3]; x++)
            for (int y = box[1]; y <= box[4]; y++)
                for (int z = box[2]; z <= box[5]; z++) {
                    BlockState st = w.get(x, y, z);
                    if (st == null || Blocks.AIR.contains(st.name) || hidden(w, x, y, z)) continue;
                    Map<String, Object> b = new LinkedHashMap<>();
                    b.put("pos", new int[]{x, y, z});
                    b.put("name", st.name);
                    List<double[]> shape = new ArrayList<>();
                    for (Box s : w.shape(x, y, z, st, null)) shape.add(new double[]{s.x0(), s.y0(), s.z0(), s.x1(), s.y1(), s.z1()});
                    b.put("boxes", shape);
                    if (w.fluid(st) != null) b.put("fluid", w.fluid(st));
                    blocks.add(b);
                }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("map", map);
        List<int[]> goals = new ArrayList<>();
        for (Goal.Block g : marks) goals.add(new int[]{g.x(), g.y(), g.z()});
        out.put("goals", goals); // checkpoints in order, then the goal
        out.put("reached", reached);
        out.put("end", end);
        out.put("area", box);
        out.put("plans", plans);
        out.put("ticks", ticks);
        out.put("blocks", blocks);
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);
        Files.writeString(file, new GsonBuilder().create().toJson(out), StandardCharsets.UTF_8);
    }

    private static void grow(double[] lo, double[] hi, double[] p) {
        for (int k = 0; k < 3; k++) {
            lo[k] = Math.min(lo[k], p[k]);
            hi[k] = Math.max(hi[k], p[k]);
        }
    }

    /** A full block with full blocks on all six sides can't be seen. */
    private static boolean hidden(World w, int x, int y, int z) {
        int[][] n = {{0, 0, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (int[] d : n) {
            BlockState s = w.get(x + d[0], y + d[1], z + d[2]);
            if (s == null || !w.shape(x + d[0], y + d[1], z + d[2], s, null).equals(Blocks.FULL) || w.fluid(s) != null) return false;
        }
        return true;
    }
}
