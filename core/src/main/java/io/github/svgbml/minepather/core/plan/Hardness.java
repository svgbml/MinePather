package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.Body;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.world.Ctx;
import io.github.svgbml.minepather.core.world.World;

import java.util.List;

/**
 * How hard a jump is to make, in units: 0 for an easy one, about 1 for one at the limit of what a jump can do, up to
 * about 3 with a landing that leaves no room either way. The planner charges {@link PlanSettings#hardnessCost()}
 * ticks a unit, so a lower difficulty takes a slower route with easier jumps.
 */
public final class Hardness {
    private Hardness() {}

    /**
     * Longest a sprint jump carries you (player position, take-off to landing) by the tick it lands, ticks 7 to 17: the
     * limits of docs/PARKOUR_JUMPS.md, "Longest possible jump per tier" (tier = 12 - ticks in the air).
     */
    private static final double[] MAX_TRAVEL = {2.686, 3.021, 3.352, 3.679, 4.002, 4.323, 4.640, 4.955, 5.268, 5.578, 5.887};

    static double maxTravel(int airTicks) {
        if (airTicks < 7) return Math.max(0.5, MAX_TRAVEL[0] - (7 - airTicks) * 0.335);
        if (airTicks > 17) return MAX_TRAVEL[10] + (airTicks - 17) * 0.31;
        return MAX_TRAVEL[airTicks - 7];
    }

    /** Up to this share of the longest jump a jump counts as easy. */
    static final double EASY = 0.55;

    /**
     * A jump that carried the player {@code travel} blocks in {@code airTicks} ticks: 0 up to {@link #EASY} of the
     * longest jump with that air time, rising to 1 at the longest (more past it, as on ice or with Speed).
     */
    public static double jump(double travel, int airTicks) {
        double r = travel / maxTravel(airTicks);
        if (r <= EASY) return 0;
        double k = (Math.min(r, 1.2) - EASY) / (1 - EASY);
        return k * k;
    }

    // ---- how hard a jump looks on the drawn route: by the gap it crosses, not by how far it carried

    /** Below this share of the longest jump for its air time, the gap a jump crosses rates 0: the easiest jump. */
    static final double GAP_EASY = 0.5;
    /** From this share on it rates 1: at the limit (a 4-block gap on flat ground, 3 blocks up one, 5 down two). */
    static final double GAP_HARD = 0.8;

    /**
     * How hard a jump is, 0 (the easiest: any jump over a small gap, or none) to 1 (at the limit): the stretch it must
     * cross with nothing under the feet, {@code span} blocks, against the longest a jump with {@code airTicks} ticks
     * in the air carries. Unlike {@link #jump}, a sprint jump over a 1-block gap is easy however far it carried.
     */
    public static double gap(double span, int airTicks) {
        double r = span / maxTravel(airTicks);
        return Math.max(0, Math.min(1, (r - GAP_EASY) / (GAP_HARD - GAP_EASY)));
    }

    /** Whether there is nothing to stand on under the feet at x, z. */
    public interface Unsupported {
        boolean at(double x, double z);
    }

    /** How finely {@link #span} walks the line, in blocks. */
    static final double SPAN_STEP = 0.05;

    /**
     * The longest stretch (blocks) of the straight line from (ax, az) to (bx, bz) where there is nothing under the
     * feet: the gap a jump along it had to cross.
     */
    public static double span(double ax, double az, double bx, double bz, Unsupported open) {
        double len = Math.hypot(bx - ax, bz - az);
        int n = (int) Math.ceil(len / SPAN_STEP);
        double best = 0, run = 0;
        for (int i = 0; i <= n; i++) {
            double t = n == 0 ? 0 : (double) i / n;
            if (open.at(ax + (bx - ax) * t, az + (bz - az) * t)) {
                run += n == 0 ? 0 : len / n;
                best = Math.max(best, run);
            } else run = 0;
        }
        return best;
    }

    /** How far the landing spot is tried to the front, back and sides (blocks): a little off and you still land. */
    static final double SLACK = 0.4;

    /**
     * A landing at {@code p}, moving along (dx, dz): a quarter for each way (forward, back, either side) that the
     * player, {@link #SLACK} blocks off that way, would fall more than a step, and a quarter more
     * for each where half that is already too much. A wall there counts as room: it stops you.
     */
    public static double landing(World w, PlayerSim p, double dx, double dz) {
        double len = Math.hypot(dx, dz);
        if (len < 1e-6) {
            double a = Math.toRadians(p.yaw);
            dx = -Math.sin(a);
            dz = Math.cos(a);
        } else {
            dx /= len;
            dz /= len;
        }
        double[][] ways = {{dx, dz}, {-dx, -dz}, {-dz, dx}, {dz, -dx}};
        Ctx ctx = new Ctx(p.y, false, 0);
        double units = 0;
        for (double[] d : ways) {
            if (!stands(w, ctx, p.x + d[0] * SLACK, p.y, p.z + d[1] * SLACK)) {
                units += 0.25;
                if (!stands(w, ctx, p.x + d[0] * SLACK / 2, p.y, p.z + d[1] * SLACK / 2)) units += 0.25;
            }
        }
        return units;
    }

    /** Missing the landing by this much drop or less (blocks) costs nothing: you step back up, as on a hillside. */
    static final double SAFE_DROP = 1.05;

    /**
     * Would a player at (x, y, z) have floor under them, or at most {@link #SAFE_DROP} below, or a wall in the way of
     * getting there?
     */
    private static boolean stands(World w, Ctx ctx, double x, double y, double z) {
        double hw = 0.3;
        if (!w.noCollision(new Box(x - hw, y + 0.01, z - hw, x + hw, y + Body.CROUCH_EYE, z + hw), ctx)) return true;
        return !w.noCollision(new Box(x - hw, y - SAFE_DROP, z - hw, x + hw, y - 1e-4, z + hw), ctx);
    }

    // ---- the landing zone: where else the same jump could come down and still be made

    /**
     * Where the feet may come down on a jump's landing and the jump still be made: a rectangle at the landing's feet
     * height, x0..x1 by z0..z1 (feet positions).
     */
    public record Zone(double x0, double z0, double x1, double z1, double y) {}

    /** How far the planned jump is shifted along it and across it, and in what steps (blocks). */
    static final double ZONE_ALONG = 3, ZONE_ACROSS = 1, ZONE_STEP = 0.05;

    /**
     * The landing zone of the jump on {@code path} (feet positions, one a tick) from point {@code takeoff} to
     * {@code landing}. The whole planned arc is shifted along the jump by s (jumping earlier or later, or from
     * further back: the timing and start errors of docs/JUMP_DIFFICULTY.md) and across it by q (the yaw error). A
     * shift counts when the shifted take-off still stands on floor, every shifted point in the air leaves the body's
     * room clear (a ceiling or a neo's wall cuts it), and the shifted landing stands on floor. s and q are tried
     * outward from 0, each until the first that doesn't count; the zone is the landing moved by both ranges. A longer
     * gap leaves less room between the near edge and as far as the jump carries, so its zone is shorter. Null when
     * the jump has no way along (less than 0.3 blocks: straight up, a ladder) or the planned landing itself fails.
     */
    public static Zone landingZone(World w, List<double[]> path, int takeoff, int landing) {
        if (takeoff < 0 || landing >= path.size() || landing <= takeoff) return null;
        double[] a = path.get(takeoff), l = path.get(landing);
        double len = Math.hypot(l[0] - a[0], l[2] - a[2]);
        if (len < 0.3) return null;
        double ux = (l[0] - a[0]) / len, uz = (l[2] - a[2]) / len, vx = -uz, vz = ux;
        if (!made(w, path, takeoff, landing, 0, 0)) return null;
        double sLo = reach(w, path, takeoff, landing, ux, uz, -1, ZONE_ALONG), sHi = reach(w, path, takeoff, landing, ux, uz, 1, ZONE_ALONG);
        double qLo = reach(w, path, takeoff, landing, vx, vz, -1, ZONE_ACROSS), qHi = reach(w, path, takeoff, landing, vx, vz, 1, ZONE_ACROSS);
        double x0 = Double.MAX_VALUE, z0 = x0, x1 = -x0, z1 = -x0;
        for (double s : new double[]{sLo, sHi})
            for (double q : new double[]{qLo, qHi}) {
                double x = l[0] + s * ux + q * vx, z = l[2] + s * uz + q * vz;
                x0 = Math.min(x0, x);
                z0 = Math.min(z0, z);
                x1 = Math.max(x1, x);
                z1 = Math.max(z1, z);
            }
        return new Zone(x0, z0, x1, z1, l[1]);
    }

    /** How far (signed by {@code sign}) the jump can be shifted along (dx, dz), in {@link #ZONE_STEP}s, up to {@code max}. */
    private static double reach(World w, List<double[]> path, int takeoff, int landing, double dx, double dz, int sign, double max) {
        double best = 0;
        for (int k = 1; k * ZONE_STEP <= max + 1e-9; k++) {
            double d = sign * k * ZONE_STEP;
            if (!made(w, path, takeoff, landing, d * dx, d * dz)) break;
            best = d;
        }
        return best;
    }

    /** Whether the jump, shifted by (sx, sz), stands at take-off, clears the air and stands at the landing. */
    private static boolean made(World w, List<double[]> path, int takeoff, int landing, double sx, double sz) {
        double[] a = path.get(takeoff), l = path.get(landing);
        if (!onFloor(w, a[0] + sx, a[1], a[2] + sz)) return false;
        for (int k = takeoff + 1; k < landing; k++) {
            double[] p = path.get(k);
            double x = p[0] + sx, z = p[2] + sz;
            if (!w.noCollision(new Box(x - 0.3, p[1], z - 0.3, x + 0.3, p[1] + Body.HEIGHT, z + 0.3), new Ctx(p[1], false, 0))) return false;
        }
        return onFloor(w, l[0] + sx, l[1], l[2] + sz);
    }

    /** A collision box under the 0.6-wide feet at (x, y, z), within 0.02 below them. */
    private static boolean onFloor(World w, double x, double y, double z) {
        return !w.noCollision(new Box(x - 0.3, y - 0.02, z - 0.3, x + 0.3, y - 1e-4, z + 0.3), new Ctx(y, false, 0));
    }

    /** A neo or other jump that turns in the air: harder to time than a straight one. */
    public static final double TURN_IN_AIR = 0.25;
}
