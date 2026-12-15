package io.github.svgbml.minepather.core.view;

import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.Ctx;
import io.github.svgbml.minepather.core.world.World;

/**
 * The warning at a ledge: where the floor you stand on ends near you, and what stepping off there costs. The cost is
 * the physics' own fall damage ({@link PlayerSim} landing rules: armour enchantments, beds, hay, slime, powder snow,
 * water), so it is what the planner counts too.
 */
public final class FallWarning {
    private FallWarning() {
    }

    /** At most this many ticks of falling are played; a fall still going then has long been deadly. */
    static final int MAX_TICKS = 400;
    /** Drops are measured this far down at most, in blocks. */
    static final int MAX_DEPTH = 64;

    /**
     * The fall damage, in half-hearts, of a player like {@code rules} (effects, enchantments, boots: what
     * PlayerState.toSim reads) let go at (x, y, z) without motion: it falls with no keys held until it stands, swims
     * or climbs, for at most {@link #MAX_TICKS} ticks.
     */
    public static int damageBelow(World w, double x, double y, double z, PlayerSim rules) {
        PlayerSim p = rules.copy();
        p.world = w;
        p.x = x;
        p.y = y;
        p.z = z;
        p.vx = p.vy = p.vz = 0;
        p.fallDistance = 0;
        p.onGround = false;
        p.jumping = p.sprinting = p.airSprint = false;
        p.supporting = null;
        p.stuck = null;
        int before = p.totalFallDamage;
        Inputs none = Inputs.none(p.yaw);
        for (int k = 0; k < MAX_TICKS; k++) {
            p.tick(none);
            if (p.onGround || p.inWater || p.onClimbable()) break;
        }
        return p.totalFallDamage - before;
    }

    /**
     * Where to step off the floor {@code p} stands on to fall more than a block: for each of the four directions,
     * the first edge of the floor at most {@code within} ahead of the player's box, and there the spot whose box is
     * just past it (by 0.01). Of those, the one with the deepest drop (down to a floor or a liquid), as {x, y, z} at
     * the player's height; null when there is none.
     */
    public static double[] ledge(World w, PlayerSim p, double within) {
        Box b = p.bb();
        Ctx ctx = new Ctx(b.min(1), false, 0, p.leatherBoots);
        double[] best = null;
        int deepest = 0;
        for (int axis : new int[]{0, 2})
            for (int sign : new int[]{1, -1}) {
                double lead = sign > 0 ? b.max(axis) : b.min(axis), trail = sign > 0 ? b.min(axis) : b.max(axis);
                // the block faces from under the box to within of its front, nearest first
                for (int edge = sign > 0 ? (int) Math.floor(trail) + 1 : (int) Math.ceil(trail) - 1;
                     sign * (edge - lead) <= within; edge += sign) {
                    double shift = edge + sign * 0.01 - trail;
                    Box at = axis == 0 ? b.move(shift, 0, 0) : b.move(0, 0, shift);
                    if (!w.noCollision(at, ctx)) break; // a wall
                    if (!w.noCollision(at.move(0, -1.001, 0), ctx)) continue; // floor still within a block
                    int depth = depth(w, at, ctx);
                    if (depth > deepest) {
                        deepest = depth;
                        double cx = (at.min(0) + at.max(0)) / 2, cz = (at.min(2) + at.max(2)) / 2;
                        best = new double[]{cx, p.y, cz};
                    }
                    break;
                }
            }
        return best;
    }

    /** How many whole blocks the box can go down before a floor or a liquid. */
    private static int depth(World w, Box at, Ctx ctx) {
        int k = 1;
        while (k < MAX_DEPTH) {
            Box down = at.move(0, -(k + 1), 0);
            if (!w.noCollision(down, ctx) || w.containsLiquid(down)) break;
            k++;
        }
        return k;
    }
}
