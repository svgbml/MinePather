package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Checkpoint plates: many parkour maps mark their checkpoints with weighted pressure plates, light (gold) or heavy
 * (iron). {@link #find} takes the plates of one kind in a box, {@link #order} puts them in route order, nearest
 * neighbour from where you stand, leaving out the start's own plate.
 */
public final class Plates {
    public static final String GOLD = "light_weighted_pressure_plate", IRON = "heavy_weighted_pressure_plate";
    /** At most this many plates are offered. */
    public static final int MAX = 64;
    /** A plate this near the start (to the block's middle, in blocks) is the start's own, not a checkpoint. */
    static final double START = 2;

    private Plates() {
    }

    /**
     * The plates of {@code kind} ({@link #GOLD} or {@link #IRON}) in the inclusive box, lowest x, y, z first; with
     * {@code kind} null, of the kind there are more of (gold on a tie).
     */
    public static List<Goal.Block> find(World w, int[] box, String kind) {
        List<Goal.Block> gold = new ArrayList<>(), iron = new ArrayList<>();
        for (int[] p : w.find(box, st -> st.name.equals(GOLD) || st.name.equals(IRON)))
            (w.get(p[0], p[1], p[2]).name.equals(GOLD) ? gold : iron).add(new Goal.Block(p[0], p[1], p[2]));
        List<Goal.Block> out = GOLD.equals(kind) ? gold : IRON.equals(kind) ? iron : gold.size() >= iron.size() ? gold : iron;
        out.sort(Comparator.comparingInt(Goal.Block::x).thenComparingInt(Goal.Block::y).thenComparingInt(Goal.Block::z));
        return out;
    }

    /**
     * The plates in route order: from {@code start} (x, y, z) to the nearest plate, from there to the nearest left, and
     * so on; a plate within {@link #START} blocks of the start is left out, and at most {@link #MAX} are kept.
     */
    public static List<Goal.Block> order(List<Goal.Block> plates, double[] start) {
        List<Goal.Block> left = new ArrayList<>();
        for (Goal.Block b : plates) if (dist2(b, start[0], start[1], start[2]) > START * START) left.add(b);
        List<Goal.Block> out = new ArrayList<>();
        double x = start[0], y = start[1], z = start[2];
        while (!left.isEmpty() && out.size() < MAX) {
            int best = 0;
            for (int i = 1; i < left.size(); i++) if (dist2(left.get(i), x, y, z) < dist2(left.get(best), x, y, z)) best = i;
            Goal.Block b = left.remove(best);
            out.add(b);
            x = b.x() + 0.5;
            y = b.y();
            z = b.z() + 0.5;
        }
        return out;
    }

    private static double dist2(Goal.Block b, double x, double y, double z) {
        double dx = b.x() + 0.5 - x, dy = b.y() - y, dz = b.z() + 0.5 - z;
        return dx * dx + dy * dy + dz * dz;
    }
}
