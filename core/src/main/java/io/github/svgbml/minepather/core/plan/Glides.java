package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Where a glide from here can land (#glide), and the best glide to a goal. Not a guide search: a glide is one flight
 * with nothing to step between, so this simulates a fixed fan of glides as a player would try them, through
 * {@link PlayerSim}: {@value #YAWS} yaws, every 5°, times {@value #PITCHES} constant pitches from −20 (up) to 40
 * (down), every 5°, with the rockets asked for, the first at the glide's start and each next one when the last burns
 * out. Each rocket counts at its shortest flight, 10 × (1 + flight) ticks, so a glide never leans on boost that might
 * not come.
 * <p>
 * The start: on the ground, a sprint jump toward the yaw, jump let go for a tick, then pressed again on the first tick
 * a glide may start ({@link PlayerSim#mayStartGliding}); in the air, jump pressed at once; already gliding, the glide
 * goes on. A glide stops when it lands (on the ground or in water), after {@value #MAX_TICKS} ticks, or when it leaves
 * the box (counted, not drawn). A landing is safe with fall and wall damage within the allowance and no hazard
 * touched; each landing block keeps the fewest ticks of a safe glide to it.
 */
public final class Glides {
    /** The largest box: this far across from the start, and down and up. */
    public static final int RADIUS = 128, DOWN = 96, UP = 32;
    /** The longest glide simulated, launch included. */
    public static final int MAX_TICKS = 600;
    static final int YAWS = 72, PITCHES = 13;
    /** Ticks a launch may take before it gives up (it found nowhere to start a glide). */
    static final int LAUNCH_TICKS = 20;

    /**
     * What to try: {@code rockets} 0 to 3 of flight {@code flight} 1 to 3, and the fall and wall damage allowed in
     * half-hearts ({@code -1}: any).
     */
    public record Options(int rockets, int flight, int maxDamage) {
        public Options {
            if (rockets < 0 || rockets > 3) throw new IllegalArgumentException("rockets: 0 to 3, not " + rockets);
            if (flight < 1 || flight > 3) throw new IllegalArgumentException("flight: 1 to 3, not " + flight);
        }

        /** A rocket's shortest lifetime (FireworkRocketEntity: 10 × (1 + flight) + rand(6) + rand(7)). */
        public int lifetime() {
            return 10 * (1 + flight);
        }
    }

    /**
     * One glide of the fan: its look, the path indices where a rocket was fired, the positions (the start, then one per
     * tick), the ticks, the damage taken (half-hearts), whether it landed safely, and whether it left the box.
     */
    public record Glide(float yaw, float pitch, int[] rocketAt, List<double[]> path, int ticks, int damage, boolean safe,
                        boolean leftTheBox) {
        /** Where it ended: its last position. */
        public double[] end() {
            return path.get(path.size() - 1);
        }
    }

    /** One landing block with a safe glide: its feet block, the feet height, and the fewest ticks to it. */
    public interface Cell {
        void at(int x, int y, int z, float feetY, int ticks);
    }

    // one simulated glide, its path kept as float offsets from the start (a box is 256 across: far inside float's reach)
    private static final class Run {
        float yaw, pitch;
        int[] rocketAt;
        float[] path;
        int ticks, damage;
        boolean safe, left, landed;
        int lx, ly, lz;
        float feetY;
    }

    private static final class Landing {
        int x, y, z, ticks;
        float feetY;
    }

    private final World world;
    private final int[] box;
    private final double sx, sy, sz;
    private final List<Run> runs;
    private final Map<Long, Landing> landings;
    private final int left;
    private final long millis;

    private Glides(World world, int[] box, double sx, double sy, double sz, List<Run> runs, Map<Long, Landing> landings,
                   long millis) {
        this.world = world;
        this.box = box;
        this.sx = sx;
        this.sy = sy;
        this.sz = sz;
        this.runs = runs;
        this.landings = landings;
        int n = 0;
        for (Run r : runs) if (r.left) n++;
        this.left = n;
        this.millis = millis;
    }

    /** The largest box round (x, y, z): RADIUS across, DOWN and UP, clipped to the world's height minY to maxY. */
    public static int[] box(int x, int y, int z, int minY, int maxY) {
        return new int[]{x - RADIUS, Math.max(minY, y - DOWN), z - RADIUS, x + RADIUS, Math.min(maxY, y + UP), z + RADIUS};
    }

    /**
     * The fan of glides from {@code start} over the blocks of w inside box (clipped to the largest box round the
     * start), with the start's effects counting down as they go. No glides without an elytra ({@link PlayerSim#elytra}).
     */
    public static Glides of(World w, int[] box, PlayerSim start, Options o) {
        long t0 = System.nanoTime();
        int[] cap = box(start.bx(), start.by(), start.bz(), Integer.MIN_VALUE, Integer.MAX_VALUE);
        int[] b = {Math.max(box[0], cap[0]), Math.max(box[1], cap[1]), Math.max(box[2], cap[2]),
                Math.min(box[3], cap[3]), Math.min(box[4], cap[4]), Math.min(box[5], cap[5])};
        List<Run> runs = new ArrayList<>();
        Map<Long, Landing> landings = new HashMap<>();
        if (start.elytra) {
            float[] buf = new float[(MAX_TICKS + 1) * 3];
            for (int i = 0; i < YAWS; i++)
                for (int j = 0; j < PITCHES; j++) {
                    Run r = fly(w, b, start, i * 5F, -20F + j * 5F, o, buf);
                    runs.add(r);
                    if (!r.safe) continue;
                    long key = ((long) r.lx & 0x3FFFFFF) << 38 | ((long) r.ly & 0xFFF) << 26 | ((long) r.lz & 0x3FFFFFF);
                    Landing l = landings.get(key);
                    if (l == null || r.ticks < l.ticks) {
                        if (l == null) landings.put(key, l = new Landing());
                        l.x = r.lx;
                        l.y = r.ly;
                        l.z = r.lz;
                        l.ticks = r.ticks;
                        l.feetY = r.feetY;
                    }
                }
        }
        return new Glides(w, b, start.x, start.y, start.z, runs, landings, (System.nanoTime() - t0) / 1_000_000);
    }

    /** One glide at a constant yaw and pitch: the launch, the rockets, the flight, and how it ended. */
    private static Run fly(World w, int[] b, PlayerSim start, float yaw, float pitch, Options o, float[] buf) {
        PlayerSim p = start.copy();
        p.world = w;
        p.hazard = false;
        p.totalFallDamage = p.lastFallDamage = 0;
        p.wallDamage = 0;
        Run r = new Run();
        r.yaw = yaw;
        r.pitch = pitch;
        int[] rocketAt = new int[o.rockets()];
        int fired = 0, n = 0;
        buf[0] = buf[1] = buf[2] = 0;
        boolean ground = p.onGround && !p.fallFlying;
        Inputs glide = Inputs.none(yaw).withPitch(pitch);
        Inputs run = Inputs.sprint(yaw).withPitch(pitch);
        while (n < MAX_TICKS) {
            Inputs in;
            if (p.fallFlying) {
                if (fired < o.rockets() && p.rocketTicks == 0) {
                    p.rocket(o.lifetime());
                    rocketAt[fired++] = n;
                }
                in = glide;
            } else if (n >= LAUNCH_TICKS || (n > 0 && (p.onGround || p.inWater))) {
                break; // no glide started: nowhere to start one from here
            } else if (ground && n == 0) {
                in = run.withJump(true); // the sprint jump
            } else {
                Inputs press = (ground ? run : glide).withJump(true);
                in = p.mayStartGliding(press) ? press : ground ? run : glide; // let go, then a new press
            }
            p.tick(in);
            n++;
            buf[n * 3] = (float) (p.x - start.x);
            buf[n * 3 + 1] = (float) (p.y - start.y);
            buf[n * 3 + 2] = (float) (p.z - start.z);
            int bx = p.bx(), by = p.by(), bz = p.bz();
            if (bx < b[0] || bx > b[3] || by < b[1] || by > b[4] || bz < b[2] || bz > b[5]) {
                r.left = true;
                break;
            }
            if (n > 1 && (p.onGround || p.inWater)) { // in water the glide's flag stays, but the glide is over
                r.landed = true;
                break;
            }
        }
        r.ticks = n;
        r.rocketAt = java.util.Arrays.copyOf(rocketAt, fired);
        r.path = java.util.Arrays.copyOf(buf, (n + 1) * 3);
        r.damage = p.totalFallDamage + (int) Math.ceil(p.wallDamage);
        r.lx = p.bx();
        r.ly = p.by();
        r.lz = p.bz();
        r.feetY = (float) p.y;
        // a glide that never left the ground isn't a landing; neither is one that hit a hazard or hurt too much
        boolean flew = n > 1 && (Math.abs(p.x - start.x) > 0.5 || Math.abs(p.z - start.z) > 0.5 || Math.abs(p.y - start.y) > 0.5);
        r.safe = r.landed && !r.left && flew && !p.hazard && (o.maxDamage() < 0 || r.damage <= o.maxDamage());
        return r;
    }

    /** One call per landing block with a safe glide, with the fewest ticks of those. */
    public void forEach(Cell c) {
        for (Landing l : landings.values()) c.at(l.x, l.y, l.z, l.feetY, l.ticks);
    }

    /**
     * The best glide to g: a safe glide that lands in it, fewest ticks first; else the safe glide whose landing is
     * nearest it horizontally; null when no glide is safe.
     */
    public Glide best(Goal g) {
        Run in = null, near = null;
        double nearD = Double.MAX_VALUE;
        for (Run r : runs) {
            if (!r.safe) continue;
            if (g.contains(world, r.lx, r.ly, r.lz)) {
                if (in == null || r.ticks < in.ticks) in = r;
                continue;
            }
            Goal.Block t = g.nearest(world, r.lx, r.ly, r.lz);
            double ex = sx + r.path[r.ticks * 3], ez = sz + r.path[r.ticks * 3 + 2];
            double d = Math.hypot(t.x() + 0.5 - ex, t.z() + 0.5 - ez);
            if (d < nearD || (d == nearD && r.ticks < near.ticks)) {
                nearD = d;
                near = r;
            }
        }
        Run r = in != null ? in : near;
        return r == null ? null : glide(r);
    }

    /** The glide of the fan at that yaw and pitch (multiples of 5, as the fan has them), or null. */
    public Glide glide(float yaw, float pitch) {
        for (Run r : runs) if (r.yaw == yaw && r.pitch == pitch) return glide(r);
        return null;
    }

    private Glide glide(Run r) {
        List<double[]> path = new ArrayList<>(r.ticks + 1);
        for (int i = 0; i <= r.ticks; i++)
            path.add(new double[]{sx + r.path[i * 3], sy + r.path[i * 3 + 1], sz + r.path[i * 3 + 2]});
        return new Glide(r.yaw, r.pitch, r.rocketAt.clone(), path, r.ticks, r.damage, r.safe, r.left);
    }

    /** The box it looked in: the one asked for, clipped to the largest. */
    public int[] box() {
        return box.clone();
    }

    /** Glides simulated: the whole fan, or 0 without an elytra. */
    public int glides() {
        return runs.size();
    }

    /** Landing blocks with a safe glide. */
    public int cells() {
        return landings.size();
    }

    /** Glides that left the box. */
    public int leftTheBox() {
        return left;
    }

    /** Milliseconds it took. */
    public long millis() {
        return millis;
    }
}
