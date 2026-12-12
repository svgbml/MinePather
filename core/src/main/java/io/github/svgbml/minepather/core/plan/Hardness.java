package io.github.svgbml.minepather.core.plan;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.world.Ctx;
import io.github.svgbml.minepather.core.world.World;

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
        if (!w.noCollision(new Box(x - hw, y + 0.01, z - hw, x + hw, y + 1.79, z + hw), ctx)) return true;
        return !w.noCollision(new Box(x - hw, y - SAFE_DROP, z - hw, x + hw, y - 1e-4, z + hw), ctx);
    }

    /** A neo or other jump that turns in the air: harder to time than a straight one. */
    public static final double TURN_IN_AIR = 0.25;
}
