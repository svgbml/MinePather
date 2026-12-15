package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Iron doors and trapdoors take redstone, which the planner can't follow: which lever opens which door is wiring the
 * client never sees. So each closed one is paired with the nearest lever, and where nothing connects to the goal but
 * through such a door, the plan ends within reach of its lever (Plan.Status.LEVER, see Planner). The driver flips it
 * and plans again, in a world where the door is as the game shows it: open, or shut (then the lever is flipped back
 * and banned, DeadEnds.banLever). The world never changes during a plan, so there is no "flip" move.
 */
public final class Levers {
    private Levers() {}

    /** Furthest a lever may be from the door it is paired with, centre to centre, in blocks. */
    static final double RANGE = 8;
    /** Links whose door leads on that a plan tries the lever of, before it gives up. */
    static final int TRIES = 2;

    /** A closed iron door (its lower half) or iron trapdoor. */
    static boolean shutIron(BlockState st) {
        if ("true".equals(st.prop("open", "false"))) return false;
        if (st.name.equals("iron_door")) return "lower".equals(st.prop("half", "lower"));
        return st.name.equals("iron_trapdoor");
    }

    /**
     * Each closed iron door or trapdoor inside bounds b, paired with the nearest lever inside b within {@link #RANGE}
     * of it (centre to centre, ties by position) that isn't banned; the doors with none are left out. Ordered by the
     * lever's distance from the player's feet at (px, py, pz), ties by position.
     */
    public static List<DeadEnds.Lever> links(World w, int[] b, Set<DeadEnds.Lever> banned, double px, double py, double pz) {
        List<int[]> doors = w.find(b, Levers::shutIron);
        if (doors.isEmpty()) return List.of();
        List<int[]> levers = w.find(b, st -> st.name.equals("lever"));
        Comparator<int[]> byPos = Comparator.<int[]>comparingInt(a -> a[0]).thenComparingInt(a -> a[1]).thenComparingInt(a -> a[2]);
        List<DeadEnds.Lever> out = new ArrayList<>();
        for (int[] d : doors) {
            int[] best = null;
            double bd = 0;
            for (int[] l : levers) {
                double dd = sq(l[0] - d[0], l[1] - d[1], l[2] - d[2]);
                if (dd > RANGE * RANGE || banned.contains(new DeadEnds.Lever(l[0], l[1], l[2], d[0], d[1], d[2]))) continue;
                if (best == null || dd < bd || dd == bd && byPos.compare(l, best) < 0) {
                    best = l;
                    bd = dd;
                }
            }
            if (best != null) out.add(new DeadEnds.Lever(best[0], best[1], best[2], d[0], d[1], d[2]));
        }
        out.sort(Comparator.<DeadEnds.Lever>comparingDouble(l -> sq(l.lx() + 0.5 - px, l.ly() + 0.5 - py, l.lz() + 0.5 - pz))
                .thenComparingInt(DeadEnds.Lever::lx).thenComparingInt(DeadEnds.Lever::ly).thenComparingInt(DeadEnds.Lever::lz)
                .thenComparingInt(DeadEnds.Lever::dx).thenComparingInt(DeadEnds.Lever::dy).thenComparingInt(DeadEnds.Lever::dz));
        return out;
    }

    private static double sq(double x, double y, double z) {
        return x * x + y * y + z * z;
    }

    /** Flips lever l in w as if it were wired to its door: the lever's powered switches, and the door opens. For tests and the lab. */
    public static void flip(World w, DeadEnds.Lever l) {
        BlockState st = w.get(l.lx(), l.ly(), l.lz());
        if (st != null && st.name.equals("lever"))
            w.set(l.lx(), l.ly(), l.lz(), st.with("powered", "true".equals(st.prop("powered", "false")) ? "false" : "true"));
        Doors.open(w, new int[]{l.dx(), l.dy(), l.dz()});
    }
}
