package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * The course generator (#generate): jump course stations of one difficulty in a row along +z, each placed with its
 * start block one past the last landing, kept when it overlaps nothing so far and the jump checks from where the last
 * one landed. The same seed and the same check answers give the same course.
 */
public final class Generator {
    private Generator() {
    }

    /** The most jumps a course has; how many stations are drawn for a jump before the difficulty below is tried. */
    public static final int MAX_JUMPS = 50, TRIES = 8;
    /** The check's budget for each jump. */
    static final long CHECK_MS = 2000;

    /**
     * Difficulty 1 to 4 (the stations' easy, normal, hard, very hard) to station names. Left out: the controls and
     * the stations of unknown result, the bounce, map and drop sections (drops cost health the check doesn't allow),
     * stations with command blocks, boats or a player spec, stations below 100% in the course runs (neo-3), and
     * stations with blocks named differently across versions (chain-block, candle, azalea, powder snow), and jumps
     * modelled on a third-party map (glowstone-spiral): what this builds in a world is made up for this repo.
     */
    public static final Map<Integer, List<String>> POOL = Map.of(
            1, List.of("walk-1", "2b", "3b-standing", "3b", "step-up", "2+1", "4-1", "chain", "trapdoor", "slab", "carpet",
                    "snow-4", "snow-1", "bed", "ladder", "scaffolding", "backwall-3b", "repeater", "lily-pad", "leaves"),
            2, List.of("3+0.5", "3x1", "2x2", "slab-ceiling", "stair-back", "fence-up", "fence-line", "wall", "pane", "bars",
                    "stairs", "snow-8", "ladder-jump", "vine-jump", "soul-sand", "honey", "stairs-up",
                    "squeeze", "fence-gate", "anvil", "cauldron", "chest", "enchanting-table", "end-portal-frame", "cake",
                    "hopper", "ladder-launch", "trapdoor-ladder", "bubble-lift", "swim-vent", "crawl-vent", "staircase-boost"),
            3, List.of("4b", "3+1", "hh-momentum", "pane-line", "end-rod", "head", "lantern", "flower-pot", "4+0.5", "5-1",
                    "4x2", "3x3", "3bc", "ice-hh", "slab-on-ice", "ice-6-1"),
            4, List.of("4b-1bm", "5-2", "hh", "tdhh", "stair-front", "neo-1", "neo-2", "neup", "pane-neo", "staircase-neo",
                    "gap-neo", "winged-neo", "slab-neo", "climb-neo"));

    /**
     * A generated course: all its blocks (relative to the first start's block), the stations in order, and each jump's
     * goal (relative), the last the finish.
     */
    public record Course(Build build, List<String> jumps, List<int[]> goals) {
        /** The course turned {@code quarters} quarter turns (as {@link Build#turned}), its start's block then at (x, y, z). */
        public Course placed(int quarters, int x, int y, int z) {
            Build b = build.turned(quarters).moved(x, y, z);
            List<int[]> gs = new ArrayList<>(goals.size());
            for (int[] g : goals) {
                int[] t = new Build(List.of(), new double[]{0.5, 0, 0.5, 0}, g).turned(quarters).goal();
                gs.add(new int[]{t[0] + x, t[1] + y, t[2] + z});
            }
            return new Course(b, jumps, List.copyOf(gs));
        }
    }

    /** Whether the jump from {@code start} ({x, y, z, yaw}) to the feet block {@code goal} can be made in w. */
    public interface Checker {
        boolean made(World w, double[] start, int[] goal);
    }

    /** The jump check the game uses: {@link JumpCheck} with a 2 s budget and the default settings. */
    static final Checker JUMP_CHECK = (w, start, goal) -> JumpCheck.check(w,
            new PlayerSim(w, start[0], start[1], start[2], start.length > 3 ? (float) start[3] : 0f),
            new Goal.Block(goal[0], goal[1], goal[2]), new PlanSettings(), CHECK_MS).made();

    public static Course generate(long seed, int jumps, int difficulty) {
        return generate(seed, jumps, difficulty, JUMP_CHECK);
    }

    /**
     * {@code jumps} stations of {@code difficulty}: jump k is drawn from the pool, placed with its start block at
     * goal k−1 + (0, 0, 1) (sharing the block under its start with the course so far when that holds one), and kept
     * when its blocks and goal overlap nothing so far and {@code check} makes it from
     * goal k−1's feet (the course start for the first); else drawn again, {@link #TRIES} times, then from the
     * difficulty below. With nothing left the course ends there.
     *
     * @throws IllegalArgumentException for jumps outside 1 to {@link #MAX_JUMPS} or a difficulty outside 1 to 4
     */
    static Course generate(long seed, int jumps, int difficulty, Checker check) {
        if (jumps < 1 || jumps > MAX_JUMPS) throw new IllegalArgumentException("jumps 1 to " + MAX_JUMPS);
        if (difficulty < 1 || difficulty > 4) throw new IllegalArgumentException("difficulty 1 to 4");
        Random r = new Random(seed);
        List<Build.Block> all = new ArrayList<>();
        Set<Long> taken = new HashSet<>();
        List<String> names = new ArrayList<>();
        List<int[]> goals = new ArrayList<>();
        double[] start = null;
        int[] last = null;
        for (int k = 0; k < jumps; k++) {
            Build placed = null;
            String name = null;
            for (int d = difficulty; d >= 1 && placed == null; d--) {
                List<String> pool = POOL.get(d);
                for (int t = 0; t < TRIES && placed == null; t++) {
                    String n = pool.get(r.nextInt(pool.size()));
                    Build b = JumpCourse.station(n);
                    if (last != null) b = shared(b.moved(last[0], last[1], last[2] + 1), taken);
                    if (overlaps(b, taken)) continue;
                    List<Build.Block> with = new ArrayList<>(all);
                    with.addAll(b.blocks());
                    World w = new Build(with, b.start(), b.goal()).world();
                    double[] from = last == null ? b.start() : standing(w, last);
                    if (!check.made(w, from, b.goal())) continue;
                    placed = b;
                    name = n;
                }
            }
            if (placed == null) break;
            all.addAll(placed.blocks());
            for (Build.Block b : placed.blocks()) taken.add(World.key(b.x(), b.y(), b.z()));
            int[] g = placed.goal();
            taken.add(World.key(g[0], g[1], g[2]));
            taken.add(World.key(g[0], g[1] + 1, g[2]));
            if (start == null) start = placed.start();
            names.add(name);
            goals.add(g.clone());
            last = g;
        }
        if (start == null) throw new IllegalStateException("no jump could be placed");
        return new Course(new Build(List.copyOf(all), start, last.clone()), List.copyOf(names), List.copyOf(goals));
    }

    /**
     * b without the block under its start when that cell holds a block already: a landing that reaches past the goal
     * (a bed's head) is then the next start's floor.
     */
    static Build shared(Build b, Set<Long> taken) {
        long floor = floorUnderStart(b);
        if (!taken.contains(floor)) return b;
        List<Build.Block> kept = new ArrayList<>();
        for (Build.Block k : b.blocks()) if (World.key(k.x(), k.y(), k.z()) != floor) kept.add(k);
        return new Build(List.copyOf(kept), b.start(), b.goal());
    }

    /** The cell the start stands on: under the feet block, or the feet block for a start inside it (soul sand). */
    static long floorUnderStart(Build b) {
        double[] s = b.start();
        return World.key((int) Math.floor(s[0]), (int) Math.ceil(s[1]) - 1, (int) Math.floor(s[2]));
    }

    /** Whether any block of b, or its goal's feet and head, is taken already. */
    private static boolean overlaps(Build b, Set<Long> taken) {
        for (Build.Block k : b.blocks()) if (taken.contains(World.key(k.x(), k.y(), k.z()))) return true;
        int[] g = b.goal();
        return taken.contains(World.key(g[0], g[1], g[2])) || taken.contains(World.key(g[0], g[1] + 1, g[2]));
    }

    /** Standing in the middle of feet block g, at the top of the floor under it, facing +z. */
    static double[] standing(World w, int[] g) {
        double feet = MapCheck.floor(w, g[0], g[1], g[2]);
        return new double[]{g[0] + 0.5, Double.isNaN(feet) ? g[1] : feet, g[2] + 0.5, 0};
    }
}
