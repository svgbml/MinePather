package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.physics.MoveRules;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.world.Ctx;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * #path on random leaf canopies (tops with steps and holes, and tall trees that lead nowhere), under each version's
 * rules, the old way (plan, play, plan on from the end, see Lab.playTo) and the way Lab.preview does it now: how often
 * is a path found, and does a drawn path ever put the player inside a block or jump more than a block in a tick?
 * Usage: ClipCheck [seeds=40] [versions=1.20.1,1.21.11]
 */
public final class ClipCheck {
    /** Side of the canopy, from -Dsize (default 32). */
    static final int SIZE = Integer.getInteger("size", 32);
    static final int[] MB = {-4, -1, -4, SIZE + 4, 24, SIZE + 4};

    public static void main(String[] args) throws Exception {
        int seeds = args.length > 0 ? Integer.parseInt(args[0]) : 40;
        String[] versions = (args.length > 1 ? args[1] : "1.20.1,1.21.11").split(",");
        ExecutorService pool = Executors.newFixedThreadPool(Math.max(1, Runtime.getRuntime().availableProcessors() / 2));
        for (String v : versions) {
            MoveRules.current = MoveRules.of(v);
            List<Future<String[]>> runs = new ArrayList<>();
            for (int seed = 1; seed <= seeds; seed++) {
                int sd = seed;
                runs.add(pool.submit(() -> new String[]{one(sd, false), one(sd, true)}));
            }
            int oldMade = 0, newMade = 0, bad = 0;
            for (int k = 0; k < runs.size(); k++) {
                String[] r = runs.get(k).get();
                if (r[0].startsWith("made")) oldMade++;
                if (r[1].startsWith("made")) newMade++;
                if (r[0].contains("!") || r[1].contains("!")) bad++;
                if (!r[0].equals(r[1]) || r[0].contains("!") || r[1].contains("!") || !r[0].startsWith("made"))
                    System.out.printf("%s seed %d: old %s, new %s%n", v, k + 1, r[0], r[1]);
            }
            System.out.printf("%s: old found %d/%d, new found %d/%d, bad paths %d%n", v, oldMade, seeds, newMade, seeds, bad);
        }
        pool.shutdown();
    }

    /** "made" or "missed", with "!" and what's wrong when the path warps or clips. */
    static String one(int seed, boolean now) {
        Random r = new Random(seed);
        World w = canopy(r);
        int[] start = top(w, 2, 2);
        int[] goal;
        do goal = top(w, SIZE * 3 / 4 + r.nextInt(SIZE / 4), 4 + r.nextInt(SIZE - 4)); while (goal[1] < 3);
        PlayerSim p = new PlayerSim(w, start[0] + 0.5, start[1], start[2] + 0.5, -90);
        Goal.Block g = new Goal.Block(goal[0], goal[1], goal[2]);
        PlanSettings s = new PlanSettings();
        s.cpuTimeBudget = true;
        List<double[]> path;
        if (now) path = Lab.preview(w, MB, p, List.of(g), s, () -> false);
        else {
            path = new ArrayList<>();
            path.add(new double[]{p.x, p.y, p.z});
            java.io.PrintStream quiet = Integer.getInteger("log", 0) == seed ? System.out : new java.io.PrintStream(java.io.OutputStream.nullOutputStream());
            Lab.playTo(w, MB, p, g, s, false, 0, quiet, new long[]{0}, path, () -> false);
        }
        double[] end = path.get(path.size() - 1);
        boolean made = Math.floor(end[0]) == g.x() && Math.floor(end[2]) == g.z() && Math.abs(end[1] - g.y()) < 1;
        String out = made ? "made" : "missed";
        int c = clip(w, path);
        if (c >= 0) out += String.format(" !clip at tick %d (%.2f %.2f %.2f)", c, path.get(c)[0], path.get(c)[1], path.get(c)[2]);
        for (int k = 1; k < path.size(); k++) {
            double[] a = path.get(k - 1), b = path.get(k);
            if (Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]) + Math.abs(a[2] - b[2]) > 1.5) {
                out += String.format(" !warp at tick %d", k);
                break;
            }
        }
        return out;
    }

    /** Ground at y 0; leaf tops 6 to 10 high with holes over SIZE x SIZE, and a few trees up to 15 high. */
    static World canopy(Random r) {
        World w = new World().fill(MB[0], -1, MB[2], MB[3], -1, MB[5], "grass_block");
        for (int x = 0; x < SIZE; x++)
            for (int z = 0; z < SIZE; z++) {
                if (r.nextInt(7) == 0 && !(x < 4 && z < 4)) continue; // a hole down to the ground
                int h = 6 + r.nextInt(5);
                w.fill(x, h - 1, z, x, h, z, "oak_leaves");
            }
        for (int t = 0; t < SIZE * SIZE / 170; t++) {
            int x = 6 + r.nextInt(SIZE - 10), z = 2 + r.nextInt(SIZE - 4), h = 12 + r.nextInt(4);
            w.fill(x, 0, z, x, h, z, "oak_log").fill(x - 1, h - 1, z - 1, x + 1, h, z + 1, "oak_leaves");
        }
        return w;
    }

    /** The block above the top block at (x, z), as {x, y, z}. */
    static int[] top(World w, int x, int z) {
        for (int y = 24; y >= 0; y--)
            if (w.get(x, y, z) != null) return new int[]{x, y + 1, z};
        return new int[]{x, 0, z};
    }

    /** The first path point whose player box (crouching height) overlaps a block's hitbox, or -1. */
    static int clip(World w, List<double[]> path) {
        for (int k = 0; k < path.size(); k++) {
            double[] q = path.get(k);
            Box b = new Box(q[0] - 0.3, q[1], q[2] - 0.3, q[0] + 0.3, q[1] + 1.5, q[2] + 0.3).deflate(1e-4);
            for (Box c : w.collisionBoxes(b, new Ctx(q[1], false, 0)))
                if (c.intersects(b)) return k;
        }
        return -1;
    }
}
