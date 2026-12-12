package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Mth;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Doors and fence gates a hand opens (not iron ones, which take redstone). The planner plans as if every one were
 * open; the driver opens each one the plan comes to, a few ticks before the player reaches it.
 */
public final class Doors {
    private Doors() {}

    /** How far ahead along the plan a door is opened, in ticks: room for the server's answer (7 ticks at a sprint is 2 blocks). */
    public static final int AHEAD = 8;
    /** Reach for using a block, from the eyes (survival: 4.5). */
    public static final double REACH = 4.5;
    static final double EYE = 1.62;

    /** A door or fence gate a hand opens, open or not. */
    public static boolean openable(BlockState st) {
        if (st == null) return false;
        String n = st.name;
        return (n.endsWith("_door") && !n.endsWith("iron_door")) || n.endsWith("_fence_gate");
    }

    /** An openable door or gate that is closed now. */
    public static boolean closed(BlockState st) {
        return openable(st) && !"true".equals(st.prop("open", "false"));
    }

    /**
     * The closed doors and gates (as {x, y, z} of the block to use: a door's lower half) the player's body comes into
     * on the predicted positions {@code path[from .. from + ticks)}, in the order it reaches them, each once, and
     * only those within reach of a player at (px, py, pz) now.
     */
    public static List<int[]> ahead(World w, List<double[]> path, int from, int ticks, double px, double py, double pz) {
        Set<Long> seen = new LinkedHashSet<>();
        List<int[]> out = new ArrayList<>();
        for (int k = Math.max(from, 0); k < Math.min(path.size(), from + ticks); k++) {
            double[] q = path.get(k);
            // the body, a little wider: a door's closed panel is at the edge of its block
            for (int x = Mth.floor(q[0] - 0.4); x <= Mth.floor(q[0] + 0.4); x++)
                for (int y = Mth.floor(q[1]); y <= Mth.floor(q[1] + 1.8); y++)
                    for (int z = Mth.floor(q[2] - 0.4); z <= Mth.floor(q[2] + 0.4); z++) {
                        BlockState st = w.get(x, y, z);
                        if (!closed(st)) continue;
                        // both halves of a door open together: use the lower one, once
                        int uy = st.name.endsWith("_door") && "upper".equals(st.prop("half", "lower")) ? y - 1 : y;
                        long key = ((long) x << 38) ^ ((long) uy << 26) ^ (z & 0x3ffffffL);
                        if (!seen.add(key)) continue;
                        double dx = x + 0.5 - px, dy = uy + 0.5 - (py + EYE), dz = z + 0.5 - pz;
                        if (dx * dx + dy * dy + dz * dz <= REACH * REACH) out.add(new int[]{x, uy, z});
                    }
        }
        return out;
    }

    /** Opens the door (both halves) or gate at pos in w, as using it does. */
    public static void open(World w, int[] pos) {
        BlockState st = w.get(pos[0], pos[1], pos[2]);
        if (!closed(st)) return;
        w.set(pos[0], pos[1], pos[2], st.with("open", "true"));
        if (st.name.endsWith("_door")) {
            BlockState up = w.get(pos[0], pos[1] + 1, pos[2]);
            if (up != null && up.name.equals(st.name)) w.set(pos[0], pos[1] + 1, pos[2], up.with("open", "true"));
        }
    }
}
