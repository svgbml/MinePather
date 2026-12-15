package io.github.svgbml.minepather.core.lab;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.view.JumpGrade;
import io.github.svgbml.minepather.core.view.Jumps;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * The ground trainer's trial (#train): a jump course station placed on flat ground, judged by the physics. The
 * station's blocks are only drawn in the game; the real player runs on the flat ground, and their keys drive a
 * {@link PlayerSim} in a world of its own: the station's blocks, with the ground all round it but none under the
 * station's lane and a block either side of it (the gap). Whether the sim lands on the station's landing block is the
 * verdict, graded against the station's planned jump as the coach grades ({@link JumpGrade}).
 * <p>
 * A station's own frame has its start at (0.5, 0, 0.5) facing +z, the top of its take-off block at y = 0. Placed, it
 * is turned {@code quarters} quarter turns ({@link Build#turned}) and moved to {@code origin}, so the top of its
 * take-off block is at the origin's y: the ground the player stands on.
 */
public final class GroundTrial {
    /** Feet this far below the lower of the take-off and the landing: a miss. */
    public static final double FELL = 0.6;
    /** Ticks pressed against a wall on the ground, not climbing, that make a miss. */
    public static final int WALL_TICKS = 20;
    /** How far the trial's ground reaches round the station, blocks. */
    public static final int GROUND = 16;
    /** The block the trial's ground is made of. */
    private static final BlockState FLOOR = new BlockState("stone");

    public enum State {RUNNING, MADE, MISSED}

    /** A tick of the trial: the sim's feet after it, whether it stands, and the state. */
    public record Step(double[] feet, boolean onGround, State state) {
    }

    /** The station's planned run from its start: the feet at every tick and the keys between them. */
    public record Plan(List<double[]> path, List<Inputs> keys) {
    }

    /**
     * How a try ended: {@code made}; whether the sim {@code jumped} (took off from the ground going up) on the way;
     * the grade of its last jump against the plan's nearest (null without a plan or a jump); and {@code wall} when it
     * ended against a wall rather than in a fall.
     */
    public record Verdict(boolean made, boolean jumped, JumpGrade.Grade grade, boolean wall) {
        /** As the coach line says it: JumpGrade's words, or what happened when there is no grade. */
        public String text() {
            if (wall) return "missed: ran into the wall";
            if (!jumped) return made ? "made it" : "missed: walked off without jumping, fell";
            if (grade == null) return made ? "made it" : "missed: fell";
            return JumpGrade.text(grade);
        }
    }

    private final Build station, placed;
    private final int[] origin;
    private final int quarters;
    /** The station's box in its own frame, and the columns with no ground: the box widened a block each side and past the landing. */
    private final int[] box;
    private final int x0, x1, z0, z1;
    private final World world;
    private final Goal.Block goal;
    /** Under this the feet have fallen. */
    private final double low;

    private List<double[]> planned;
    private List<Jumps.Jump> plannedJumps = List.of();

    private PlayerSim sim;
    private Verdict verdict;
    private boolean jumped;
    private double[] takeoffFeet;
    private int stuck;

    /** The station (in its own frame) placed at {@code origin} (the feet block of its start), turned {@code quarters}. */
    public GroundTrial(Build station, int[] origin, int quarters) {
        this.station = station;
        this.origin = origin.clone();
        this.quarters = Math.floorMod(quarters, 4);
        this.placed = station.turned(this.quarters).moved(origin[0], origin[1], origin[2]);
        box = station.box();
        x0 = box[0] - 1;
        x1 = box[3] + 1;
        z0 = box[2];
        z1 = box[5] + 1;
        world = placed.world();
        for (int x = x0 - GROUND; x <= x1 + GROUND; x++)
            for (int z = z0 - GROUND; z <= z1 + GROUND; z++) {
                if (x >= x0 && x <= x1 && z >= z0 && z <= z1) continue;
                int[] a = block(x, z);
                if (air(world, a[0], origin[1] - 1, a[1])) world.set(a[0], origin[1] - 1, a[1], FLOOR);
            }
        int[] g = placed.goal();
        goal = new Goal.Block(g[0], g[1], g[2]);
        low = Math.min(origin[1], g[1]) - FELL;
    }

    /** The station as placed: its blocks, start and goal in the world's coordinates. */
    public Build placed() {
        return placed;
    }

    /** The trial's own world: the station's blocks and the ground round it. */
    public World world() {
        return world;
    }

    public Goal.Block goal() {
        return goal;
    }

    public int quarters() {
        return quarters;
    }

    /** The sim (null before {@link #start}). */
    public PlayerSim sim() {
        return sim;
    }

    /** The planned path to grade against (from {@link #plan}, in the world's coordinates); null for no grade. */
    public void plan(List<double[]> path) {
        planned = path;
        plannedJumps = new ArrayList<>();
        if (path == null) return;
        for (Jumps.Jump j : Jumps.of(path, Jumps.ground(placed.world())))
            if (j.hardness() >= 0 || j.climb()) plannedJumps.add(j);
    }

    /** The planned path graded against, or null. */
    public List<double[]> planned() {
        return planned;
    }

    /**
     * The placed station's run from its start to its goal, planned on its own blocks the way {@link JumpCheck} plans
     * (within {@code budgetMs}); null when none was found. Takes as long as planning does: not on the game's thread.
     */
    public static Plan plan(Build placed, PlanSettings s, long budgetMs) {
        return plan(placed, s, budgetMs, () -> false);
    }

    /** The same, given up when {@code cancelled} says so. */
    public static Plan plan(Build placed, PlanSettings s, long budgetMs, BooleanSupplier cancelled) {
        World w = placed.world();
        int[] b = placed.box();
        int[] mb = {b[0] - 3, b[1] - 1, b[2] - 3, b[3] + 3, b[4] + 4, b[5] + 3};
        double[] st = placed.start();
        PlayerSim start = new PlayerSim(w, st[0], st[1], st[2], (float) st[3]);
        int[] g = placed.goal();
        PlanSettings ps = s.copy();
        ps.timeBudgetMs = budgetMs;
        long deadline = System.nanoTime() + budgetMs * 1_000_000;
        List<Inputs> keys = new ArrayList<>();
        List<Integer> ends = new ArrayList<>();
        List<double[]> path = Lab.preview(w, mb, start, List.of(new Goal.Block(g[0], g[1], g[2])), ps,
                () -> cancelled.getAsBoolean() || System.nanoTime() > deadline, keys, ends);
        return ends.isEmpty() ? null : new Plan(List.copyOf(path), List.copyOf(keys));
    }

    /** A new try from the player as they are (any world's sim; copied into the trial's). */
    public void start(PlayerSim player) {
        sim = player.copy();
        sim.world = world;
        verdict = null;
        jumped = false;
        takeoffFeet = null;
        stuck = 0;
    }

    /** One tick with these keys; after a verdict the sim stays where it ended. */
    public Step step(Inputs in) {
        if (sim == null) throw new IllegalStateException("no try started");
        if (verdict == null) {
            boolean was = sim.onGround;
            double[] before = {sim.x, sim.y, sim.z};
            sim.tick(in);
            if (was && !sim.onGround && sim.vy > 0) {
                jumped = true;
                takeoffFeet = before;
            }
            boolean pushing = in.forward() || in.back() || in.left() || in.right();
            stuck = sim.onGround && sim.horizontalCollision && !sim.onClimbable() && pushing ? stuck + 1 : 0;
            if (landed()) verdict = judge(true, false);
            else if (sim.y < low) verdict = judge(false, false);
            else if (stuck >= WALL_TICKS) verdict = judge(false, true);
        }
        return new Step(new double[]{sim.x, sim.y, sim.z}, sim.onGround,
                verdict == null ? State.RUNNING : verdict.made ? State.MADE : State.MISSED);
    }

    /** Null while the try runs. */
    public Verdict verdict() {
        return verdict;
    }

    /**
     * On the landing: the goal reached, or standing on the block under it (its low half too, for a stair or a slab
     * landing a half block down).
     */
    private boolean landed() {
        if (goal.reached(sim)) return true;
        if (!sim.onGround || sim.y < goal.y() - 0.5 - 1e-6 || sim.y > goal.y() + 1e-6) return false;
        return sim.x + 0.3 > goal.x() && sim.x - 0.3 < goal.x() + 1 && sim.z + 0.3 > goal.z() && sim.z - 0.3 < goal.z() + 1;
    }

    private Verdict judge(boolean made, boolean wall) {
        JumpGrade.Grade g = null;
        if (jumped && planned != null && !plannedJumps.isEmpty()) {
            int mine = nearest(takeoffFeet);
            Jumps.Jump best = null;
            for (Jumps.Jump j : plannedJumps)
                if (best == null || Math.abs(j.takeoff() - mine) < Math.abs(best.takeoff() - mine)) best = j;
            JumpGrade.Grade raw = JumpGrade.grade(planned, best.takeoff(), mine, new double[]{sim.x, sim.y, sim.z});
            g = new JumpGrade.Grade(raw.ticksLate(), raw.landedShort(), made);
        }
        return new Verdict(made, jumped, g, wall);
    }

    /** The planned path's point nearest to p. */
    private int nearest(double[] p) {
        int best = 0;
        double bd = Double.MAX_VALUE;
        for (int i = 0; i < planned.size(); i++) {
            double[] q = planned.get(i);
            double d = (q[0] - p[0]) * (q[0] - p[0]) + (q[1] - p[1]) * (q[1] - p[1]) + (q[2] - p[2]) * (q[2] - p[2]);
            if (d < bd) {
                bd = d;
                best = i;
            }
        }
        return best;
    }

    // ---- the station's frame

    /** The world's point (x, z) in the station's own frame: {x, z}. */
    public double[] local(double x, double z) {
        double lx = x - origin[0], lz = z - origin[2];
        for (int i = 0; i < quarters; i++) {
            double t = lx;
            lx = lz;
            lz = 1 - t;
        }
        return new double[]{lx, lz};
    }

    /** The world's block (x, z) of the station's block column (x, z). */
    private int[] block(int x, int z) {
        for (int i = 0; i < quarters; i++) {
            int t = x;
            x = -z;
            z = t;
        }
        return new int[]{x + origin[0], z + origin[2]};
    }

    /**
     * Whether a player's body at (x, z) is clear of the columns with no ground (the station's lane, a block either
     * side and past the landing): there the trial's world and the real ground are the same, so a try can start.
     */
    public boolean clear(double x, double z) {
        double[] l = local(x, z);
        return l[0] + 0.3 <= x0 || l[0] - 0.3 >= x1 + 1 || l[1] + 0.3 <= z0 || l[1] - 0.3 >= z1 + 1;
    }

    /**
     * The ground with nothing under it in the trial, to mark: {x, y, z, drop} for the real ground block (at the
     * take-off's height, origin y - 1) of each column with no ground. Drop is 0 where nothing at all is under it, else
     * how far below the take-off the station's highest block in that column is (a landing lower down). Columns the
     * station fills at the feet's height (a wall) are left out: its blocks show there.
     */
    public List<int[]> gap() {
        World own = station.world();
        List<int[]> out = new ArrayList<>();
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                if (!air(own, x, -1, z) || !air(own, x, 0, z)) continue;
                int drop = 0;
                for (int y = -2; y >= box[1]; y--)
                    if (!air(own, x, y, z)) {
                        drop = -1 - y;
                        break;
                    }
                int[] a = block(x, z);
                out.add(new int[]{a[0], origin[1] - 1, a[1], drop});
            }
        return out;
    }

    private static boolean air(World w, int x, int y, int z) {
        BlockState st = w.get(x, y, z);
        return st == null || st.name.equals("air");
    }

    /**
     * The world's block columns {x, z} the real ground must be flat over for the trial to mean anything: every
     * column with no ground (the lane, a block either side and past the landing), and {@code behind} rows behind the
     * station's start as wide, where the run-up starts.
     */
    public List<int[]> footprint(int behind) {
        List<int[]> out = new ArrayList<>();
        for (int x = x0; x <= x1; x++)
            for (int z = z0 - behind; z <= z1; z++) out.add(block(x, z));
        return out;
    }

    /** How far (x, y, z) is from the placed station's blocks; 0 inside their box. */
    public double distance(double x, double y, double z) {
        int[] b = placed.box();
        double dx = Math.max(0, Math.max(b[0] - x, x - (b[3] + 1)));
        double dy = Math.max(0, Math.max(b[1] - y, y - (b[4] + 1)));
        double dz = Math.max(0, Math.max(b[2] - z, z - (b[5] + 1)));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
