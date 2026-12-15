package io.github.svgbml.minepather.core.physics;

import io.github.svgbml.minepather.core.world.Ctx;
import io.github.svgbml.minepather.core.world.World;

import java.util.List;

/**
 * A thrown ender pearl's flight (ThrownEnderpearl, ThrowableProjectile.tick), worked out whole: the server flies it and
 * teleports the thrower, so a plan ends with the throw (an item act) and the next one starts where it lands you.
 */
public final class Pearl {
    /** Projectile.shootFromRotation's speed for a pearl (EnderpearlItem.use: 1.5F). */
    static final double SPEED = 1.5;
    /** ThrowableProjectile's gravity: getGravity's 0.03F up to 1.20.4, getDefaultGravity's 0.03 from 1.20.5. */
    static final double GRAVITY = 0.03;
    /** ThrowableProjectile.tick's drag out of water (0.99F), and in water (0.8F). */
    static final double DRAG = 0.99F, WATER_DRAG = 0.8F;
    /** ThrownEnderpearl.onHit: the thrower takes 5 (fall damage up to 1.21.1, ender pearl damage from 1.21.2). */
    public static final int DAMAGE = 5;
    /** ThrowableProjectile(type, shooter, level): the pearl starts at the eye less 0.1F. */
    static final double BELOW_EYE = 0.1F;
    /** EnderpearlItem.use: the cooldown after a throw (ticks). */
    public static final int COOLDOWN = 20;
    /** How long a flight is followed before the pearl counts as lost (ticks). */
    public static final int MAX_TICKS = 200;
    /** Half the pearl's box (EntityType.ENDER_PEARL: 0.25 by 0.25), for the water check. */
    private static final double HALF = 0.125;

    private Pearl() {}

    /**
     * Where a pearl that {@code thrower} throws looking at (yaw, pitch) teleports them, {x, y, z, ticks}: from the eye
     * less 0.1, along the look made a unit vector, plus {@code spread} (the three offsets, null for none), times 1.5,
     * plus the thrower's motion (vertical only off the ground). Each tick under rules r: up to 1.21.1 the move is tested
     * from where the pearl is and a hit teleports you there (before the move), else it moves and then its motion is
     * dragged (0.8 in water, 0.99 out) and loses its gravity; from 1.21.2 gravity and drag come first, and a hit moves
     * it to the hit point. Hits are on blocks' collision shapes only. Null when it hits nothing within {@code maxTicks}
     * or falls below the world. {@code track}, unless null, gets its place after each tick that doesn't hit.
     */
    public static double[] flight(World w, MoveRules r, PlayerSim thrower, float yaw, float pitch, double[] spread,
                                  int maxTicks, List<double[]> track) {
        float f = -thrower.sin(yaw * Mth.DEG) * thrower.cos(pitch * Mth.DEG);
        float f1 = -thrower.sin(pitch * Mth.DEG);
        float f2 = thrower.cos(yaw * Mth.DEG) * thrower.cos(pitch * Mth.DEG);
        double len = Math.sqrt((double) f * f + (double) f1 * f1 + (double) f2 * f2);
        double dx = len < 1.0E-5 ? 0 : f / len, dy = len < 1.0E-5 ? 0 : f1 / len, dz = len < 1.0E-5 ? 0 : f2 / len;
        if (spread != null) {
            dx += spread[0];
            dy += spread[1];
            dz += spread[2];
        }
        double x = thrower.x, y = thrower.y + (double) thrower.pose.eye - BELOW_EYE, z = thrower.z;
        double vx = dx * SPEED + thrower.vx, vy = dy * SPEED + (thrower.onGround ? 0 : thrower.vy), vz = dz * SPEED + thrower.vz;
        double g = r.projectileGravityDouble ? GRAVITY : (double) (float) GRAVITY;
        World.Boxes boxes = new World.Boxes();
        double[] hit = new double[6];
        for (int t = 1; t <= maxTicks; t++) {
            double drag = inWater(w, x, y, z) ? WATER_DRAG : DRAG;
            if (r.projectileMovesFirst) {
                vy -= g;
                vx *= drag;
                vy *= drag;
                vz *= drag;
                if (hits(w, x, y, z, x + vx, y + vy, z + vz, boxes, hit)) return new double[]{hit[0], hit[1], hit[2], t};
                x += vx;
                y += vy;
                z += vz;
            } else {
                if (hits(w, x, y, z, x + vx, y + vy, z + vz, boxes, hit)) return new double[]{x, y, z, t};
                x += vx;
                y += vy;
                z += vz;
                vx *= drag;
                vy = vy * drag - g;
                vz *= drag;
            }
            if (track != null) track.add(new double[]{x, y, z});
            if (y < w.minY - 64) return null;
        }
        return null;
    }

    /** Whether the segment a to b meets a block's collision shape; the hit and its face's normal go in {@code out}. */
    private static boolean hits(World w, double ax, double ay, double az, double bx, double by, double bz,
                                World.Boxes boxes, double[] out) {
        w.blockBoxes(WindCharge.region(ax, ay, az, bx, by, bz), new Ctx(ay, false, 0F), boxes);
        return WindCharge.clip(boxes, ax, ay, az, bx, by, bz, out);
    }

    /** Whether the pearl's box at (x, y, z) touches water (Entity.updateInWaterStateAndDoFluidPushing). */
    private static boolean inWater(World w, double x, double y, double z) {
        double x0 = x - HALF + 0.001, x1 = x + HALF - 0.001, y0 = y + 0.001, y1 = y + 2 * HALF - 0.001, z0 = z - HALF + 0.001, z1 = z + HALF - 0.001;
        for (int ix = Mth.floor(x0); ix < Mth.ceil(x1); ix++)
            for (int iy = Mth.floor(y0); iy < Mth.ceil(y1); iy++)
                for (int iz = Mth.floor(z0); iz < Mth.ceil(z1); iz++) {
                    float h = w.fluidHeight(ix, iy, iz, "water");
                    if (h > 0 && iy + h >= y0) return true;
                }
        return false;
    }

    /**
     * The 8 corners of a throw's spread: ±0.0172275 per axis, the most RandomSource.triangle gives (1.19+); before,
     * ±0.0225, three standard deviations of the Gaussian × 0.0075.
     */
    public static double[][] spreadCorners(MoveRules r) {
        double c = r.triangleSpread ? WindCharge.SPREAD : 0.0075 * 3;
        double[][] out = new double[8][];
        for (int k = 0; k < 8; k++) out[k] = new double[]{(k & 1) == 0 ? c : -c, (k & 2) == 0 ? c : -c, (k & 4) == 0 ? c : -c};
        return out;
    }
}
