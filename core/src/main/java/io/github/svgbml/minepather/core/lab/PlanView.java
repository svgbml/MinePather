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
 * A lab run for the 3D viewer in tools/viewer/ ({@code --json-out}): the player at every tick with the keys held, each
 * plan with the tick it started at, and the blocks around the route (only the box the route passes, plus a few blocks).
 */
final class PlanView {
    /** Blocks kept around the route's box, sideways and up; below it a little more, so the floor of a drop shows. */
    static final int MARGIN = 3, BELOW = 4;

    private final List<Map<String, Object>> ticks = new ArrayList<>();
    private final List<Map<String, Object>> plans = new ArrayList<>();

    PlanView(PlayerSim start) {
        add(null, start);
    }

    void tick(Inputs in, PlayerSim p) {
        add(in, p);
    }

    /** A plan made at tick {@code t}; {@code then} says what the lab did when it was thrown away (null: played). */
    void plan(int t, Plan plan, String then) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("tick", t);
        m.put("status", plan.status());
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

    void write(Path file, World w, String map, List<Goal> legs, boolean reached, String end) throws IOException {
        double[] lo = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE}, hi = {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (Map<String, Object> t : ticks) grow(lo, hi, (double[]) t.get("pos"));
        for (Goal g : legs) grow(lo, hi, new double[]{g.x(), g.y(), g.z()});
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
        for (Goal g : legs) goals.add(new int[]{g.x(), g.y(), g.z()});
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
