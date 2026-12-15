package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Nether portals: where a portal lets out (the game's own scaling and search square), the portal a frame of portal
 * blocks stands for, and the legs of a trip to another dimension through the portal that saves the most. Only the
 * overworld and the nether link; the end portal is one way to a fixed spot, so the end is refused.
 */
public final class PortalLegs {
    public static final String OVERWORLD = "minecraft:overworld", NETHER = "minecraft:the_nether";
    /** The game keeps a portal's exit inside the world border, at most this far out. */
    static final int BORDER = 29_999_984;

    /** A portal: its lowest row's middle portal block, where the feet go to go through. */
    public record Portal(String dimension, int x, int y, int z) {
        @Override
        public String toString() {
            return x + " " + y + " " + z;
        }
    }

    /** Going through {@code from} let out at {@code to}. */
    public record Link(Portal from, Portal to) {
    }

    /** One leg of a trip: to {@code goal} in {@code dimension}; through a portal at its end, or not. */
    public record Leg(String dimension, Goal goal, boolean throughPortal) {
    }

    private PortalLegs() {
    }

    /** Whether a portal goes from a to b: one is the overworld, the other the nether. */
    public static boolean linkable(String a, String b) {
        return OVERWORLD.equals(a) && NETHER.equals(b) || NETHER.equals(a) && OVERWORLD.equals(b);
    }

    private static double scale(String from, String to) {
        if (OVERWORLD.equals(from) && NETHER.equals(to)) return 1.0 / 8;
        if (NETHER.equals(from) && OVERWORLD.equals(to)) return 8;
        return 1;
    }

    /** Where block (x, y, z) in {@code from} links to in {@code to}: x and z scaled and floored, y as it is. */
    public static int[] linked(int x, int y, int z, String from, String to) {
        double s = scale(from, to);
        return new int[]{clamp(Math.floor(x * s)), y, clamp(Math.floor(z * s))};
    }

    private static int clamp(double v) {
        return (int) Math.max(-BORDER, Math.min(BORDER, v));
    }

    /** How far round the linked spot the game looks for a portal to let out of: a square, 128 into the overworld, 16 into the nether. */
    public static int searchRadius(String to) {
        return NETHER.equals(to) ? 16 : 128;
    }

    /** The known portal in {@code to} nearest the linked spot by x and z, within its search square; null if none. */
    public static Portal nearestThere(int[] linked, String to, List<Portal> known) {
        int r = searchRadius(to);
        Portal best = null;
        long bestD = Long.MAX_VALUE;
        for (Portal p : known) {
            if (!p.dimension().equals(to)) continue;
            long dx = p.x() - linked[0], dz = p.z() - linked[2];
            if (Math.abs(dx) > r || Math.abs(dz) > r) continue;
            long d = dx * dx + dz * dz;
            if (d < bestD) {
                bestD = d;
                best = p;
            }
        }
        return best;
    }

    /**
     * The portals that portal blocks ({@link World#key}) make: each connected group is one frame, and its portal is the
     * lowest row's middle block (an even row: the one toward the lower coordinate).
     */
    public static List<Portal> frames(Collection<Long> blocks, String dimension) {
        Set<Long> left = new HashSet<>(blocks);
        List<Portal> out = new ArrayList<>();
        for (long start : blocks) {
            if (!left.remove(start)) continue;
            List<Long> frame = new ArrayList<>();
            ArrayDeque<Long> todo = new ArrayDeque<>();
            todo.add(start);
            while (!todo.isEmpty()) {
                long k = todo.poll();
                frame.add(k);
                int x = World.keyX(k), y = World.keyY(k), z = World.keyZ(k);
                long[] next = {World.key(x + 1, y, z), World.key(x - 1, y, z), World.key(x, y + 1, z), World.key(x, y - 1, z),
                        World.key(x, y, z + 1), World.key(x, y, z - 1)};
                for (long n : next) if (left.remove(n)) todo.add(n);
            }
            int minY = Integer.MAX_VALUE;
            for (long k : frame) minY = Math.min(minY, World.keyY(k));
            int x0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z0 = Integer.MAX_VALUE, z1 = Integer.MIN_VALUE;
            for (long k : frame) {
                if (World.keyY(k) != minY) continue;
                x0 = Math.min(x0, World.keyX(k));
                x1 = Math.max(x1, World.keyX(k));
                z0 = Math.min(z0, World.keyZ(k));
                z1 = Math.max(z1, World.keyZ(k));
            }
            out.add(new Portal(dimension, Math.floorDiv(x0 + x1, 2), minY, Math.floorDiv(z0 + z1, 2)));
        }
        return out;
    }

    /**
     * The legs from {@code at} in {@code here} to {@code goal} in {@code there}: one leg in the same dimension; else to
     * the known portal in {@code here} with the least way to it plus way from its exit to the goal, then on to the goal.
     * A portal's exit is where a known link says it let out, else the known portal the game would pick there, else
     * the linked spot (where the game builds one). Empty when the dimensions don't link or no portal is known here.
     */
    public static List<Leg> legs(String here, double[] at, Goal goal, String there, List<Portal> known, List<Link> links) {
        if (here.equals(there)) return List.of(new Leg(there, goal, false));
        if (!linkable(here, there)) return List.of();
        Portal best = null;
        double bestCost = Double.MAX_VALUE;
        for (Portal p : known) {
            if (!p.dimension().equals(here)) continue;
            int[] exit = exit(p, there, known, links);
            double cost = dist(at, p.x() + 0.5, p.y(), p.z() + 0.5) + toGoal(exit, goal);
            if (cost < bestCost) {
                bestCost = cost;
                best = p;
            }
        }
        if (best == null) return List.of();
        return List.of(new Leg(here, new Goal.Block(best.x(), best.y(), best.z()), true), new Leg(there, goal, false));
    }

    /** Where going through p lets out in {@code there}, {x, y, z}. */
    static int[] exit(Portal p, String there, List<Portal> known, List<Link> links) {
        Portal linkedTo = null;
        for (Link l : links)
            if (l.to().dimension().equals(there) && near(l.from(), p)) linkedTo = l.to(); // the latest link wins
        if (linkedTo != null) return new int[]{linkedTo.x(), linkedTo.y(), linkedTo.z()};
        int[] spot = linked(p.x(), p.y(), p.z(), p.dimension(), there);
        Portal q = nearestThere(spot, there, known);
        return q != null ? new int[]{q.x(), q.y(), q.z()} : spot;
    }

    /** The same portal: same dimension, within 2 blocks on each axis. */
    public static boolean near(Portal a, Portal b) {
        return a.dimension().equals(b.dimension()) && Math.abs(a.x() - b.x()) <= 2 && Math.abs(a.y() - b.y()) <= 2
                && Math.abs(a.z() - b.z()) <= 2;
    }

    /** The way from an exit to the goal: to its spot for a goal with one (a block, near a block), else none. */
    private static double toGoal(int[] exit, Goal goal) {
        double[] e = {exit[0] + 0.5, exit[1], exit[2] + 0.5};
        if (goal instanceof Goal.Block b) return dist(e, b.x() + 0.5, b.y(), b.z() + 0.5);
        if (goal instanceof Goal.Near n) return dist(e, n.x() + 0.5, n.y(), n.z() + 0.5);
        return 0;
    }

    private static double dist(double[] a, double x, double y, double z) {
        double dx = a[0] - x, dy = a[1] - y, dz = a[2] - z;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
