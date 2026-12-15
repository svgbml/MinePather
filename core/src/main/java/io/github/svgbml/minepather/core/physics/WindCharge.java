package io.github.svgbml.minepather.core.physics;

import io.github.svgbml.minepather.core.world.Ctx;
import io.github.svgbml.minepather.core.world.World;

/**
 * A wind charge in flight (1.21+), thrown by {@link PlayerSim}: it flies straight, with no drag and no gravity, and
 * explodes where it meets a block, knocking its thrower away from the blast ({@link PlayerSim#knock}). Immutable, so a
 * copied player shares it: each tick makes the next one.
 * <p>
 * Not modelled: water (AbstractHurtingProjectile slows it to 0.8 a tick there), hitting an entity, and Blast
 * Protection (the explosion_knockback_resistance attribute). A charge that has flown {@link #LIFE} ticks is dropped:
 * by then it is too far off to knock you.
 */
public final class WindCharge {
    /** WindChargeItem.use: shootFromRotation(player, xRot, yRot, 0, 1.5F, 1.0F) (1.21.11: PROJECTILE_SHOOT_POWER 1.5F). */
    static final float SPEED = 1.5F;
    /** The same call's inaccuracy, 1.0F: Projectile.getMovementToShoot adds triangle(0, 0.0172275 × it) per axis. */
    public static final double SPREAD = 0.0172275 * 1.0F;
    /** WindCharge.explode: level.explode(..., 1.2F, ...). */
    static final float RADIUS = 1.2F;
    /** WindCharge.explode: SimpleExplosionDamageCalculator(true, false, Optional.of(1.22F), ...). */
    static final float KNOCKBACK = 1.22F;
    /** AbstractWindCharge.onHitBlock: the blast is at the hit plus 0.25 times the face's normal. */
    static final double CENTRE_OFF = 0.25;
    /** WindChargeItem.use: ItemCooldowns.addCooldown(item, 10). */
    static final int COOLDOWN = 10;
    /** Ticks of flight after which the charge is dropped (a simplification: 60 blocks out). */
    static final int LIFE = 40;

    public final double x, y, z, vx, vy, vz;
    final int age;

    WindCharge(double x, double y, double z, double vx, double vy, double vz, int age) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.vx = vx;
        this.vy = vy;
        this.vz = vz;
        this.age = age;
    }

    /**
     * The charge p throws looking at (yaw, pitch) (WindChargeItem.use, Projectile.shootFromRotation): from the eye, along
     * the look made a unit vector, plus {@code spread} (the three triangle offsets, null for none), times 1.5, plus the
     * player's own motion (vertical only off the ground).
     */
    static WindCharge thrown(PlayerSim p, float yaw, float pitch, double[] spread) {
        float f = -p.sin(yaw * Mth.DEG) * p.cos(pitch * Mth.DEG);
        float f1 = -p.sin(pitch * Mth.DEG);
        float f2 = p.cos(yaw * Mth.DEG) * p.cos(pitch * Mth.DEG);
        double len = Math.sqrt((double) f * f + (double) f1 * f1 + (double) f2 * f2);
        double dx = len < 1.0E-5 ? 0 : f / len, dy = len < 1.0E-5 ? 0 : f1 / len, dz = len < 1.0E-5 ? 0 : f2 / len;
        if (spread != null) {
            dx += spread[0];
            dy += spread[1];
            dz += spread[2];
        }
        double s = SPEED;
        return new WindCharge(p.x, p.y + (double) p.pose.eye, p.z, dx * s + p.vx, dy * s + (p.onGround ? 0 : p.vy), dz * s + p.vz, 0);
    }

    /**
     * One tick of flight (AbstractHurtingProjectile.tick): a ray from here along the velocity; on a block the charge
     * explodes and knocks {@code owner}. Returns the charge a tick on, or null once it has exploded or is dropped.
     */
    WindCharge tick(PlayerSim owner, World.Boxes scratch) {
        if (age >= LIFE) return null;
        double tx = x + vx, ty = y + vy, tz = z + vz;
        owner.world.blockBoxes(region(x, y, z, tx, ty, tz), new Ctx(y, false, 0F), scratch);
        double[] hit = new double[6];
        if (clip(scratch, x, y, z, tx, ty, tz, hit)) {
            owner.knock(hit[0] + hit[3] * CENTRE_OFF, hit[1] + hit[4] * CENTRE_OFF, hit[2] + hit[5] * CENTRE_OFF);
            return null;
        }
        return new WindCharge(tx, ty, tz, vx, vy, vz, age + 1);
    }

    /** The box that holds the segment from a to b, a little grown so blocks it only touches are found too. */
    static Box region(double ax, double ay, double az, double bx, double by, double bz) {
        double e = 1.0E-6;
        return new Box(Math.min(ax, bx) - e, Math.min(ay, by) - e, Math.min(az, bz) - e,
                Math.max(ax, bx) + e, Math.max(ay, by) + e, Math.max(az, bz) + e);
    }

    /**
     * Where the segment from a to b first meets one of the boxes (VoxelShape.clip, AABB.clip): a start just inside a box
     * (a 0.001 of the way along) hits at once, on the face the ray comes from; otherwise the nearest face the ray
     * enters, on the far side of the start. Fills {@code out} with the hit and the face's normal; false for none.
     */
    static boolean clip(World.Boxes b, double ax, double ay, double az, double bx, double by, double bz, double[] out) {
        double dx = bx - ax, dy = by - ay, dz = bz - az;
        if (dx * dx + dy * dy + dz * dz < 1.0E-7) return false;
        double px = ax + dx * 0.001, py = ay + dy * 0.001, pz = az + dz * 0.001;
        double[] a = b.a;
        for (int k = 0; k < b.n; k++) {
            int i = k * 6;
            if (a[i] <= px && px < a[i + 3] && a[i + 1] <= py && py < a[i + 4] && a[i + 2] <= pz && pz < a[i + 5]) {
                out[0] = px;
                out[1] = py;
                out[2] = pz;
                nearestOpposite(dx, dy, dz, out);
                return true;
            }
        }
        double best = 1.0;
        int axis = -1;
        for (int k = 0; k < b.n; k++) {
            int i = k * 6;
            double t;
            if (dx > 1.0E-7) {
                t = face(a[i] - ax, dx, ay, dy, az, dz, a[i + 1], a[i + 4], a[i + 2], a[i + 5]);
                if (t < best) { best = t; axis = 0; }
            } else if (dx < -1.0E-7) {
                t = face(a[i + 3] - ax, dx, ay, dy, az, dz, a[i + 1], a[i + 4], a[i + 2], a[i + 5]);
                if (t < best) { best = t; axis = 1; }
            }
            if (dy > 1.0E-7) {
                t = face(a[i + 1] - ay, dy, ax, dx, az, dz, a[i], a[i + 3], a[i + 2], a[i + 5]);
                if (t < best) { best = t; axis = 2; }
            } else if (dy < -1.0E-7) {
                t = face(a[i + 4] - ay, dy, ax, dx, az, dz, a[i], a[i + 3], a[i + 2], a[i + 5]);
                if (t < best) { best = t; axis = 3; }
            }
            if (dz > 1.0E-7) {
                t = face(a[i + 2] - az, dz, ax, dx, ay, dy, a[i], a[i + 3], a[i + 1], a[i + 4]);
                if (t < best) { best = t; axis = 4; }
            } else if (dz < -1.0E-7) {
                t = face(a[i + 5] - az, dz, ax, dx, ay, dy, a[i], a[i + 3], a[i + 1], a[i + 4]);
                if (t < best) { best = t; axis = 5; }
            }
        }
        if (axis < 0) return false;
        out[0] = ax + best * dx;
        out[1] = ay + best * dy;
        out[2] = az + best * dz;
        // the face entered: a ray going +x enters a box's west face, whose normal is -x
        out[3] = axis == 0 ? -1 : axis == 1 ? 1 : 0;
        out[4] = axis == 2 ? -1 : axis == 3 ? 1 : 0;
        out[5] = axis == 4 ? -1 : axis == 5 ? 1 : 0;
        return true;
    }

    /**
     * AABB.clipPoint: the fraction at which the ray reaches the plane {@code off} along its axis (moving {@code d} a
     * tick), if it is past the start and the point lies on the face (within 1e-7); else +infinity.
     */
    private static double face(double off, double d, double u0, double du, double v0, double dv,
                               double umin, double umax, double vmin, double vmax) {
        double t = off / d;
        if (!(0.0 < t)) return Double.POSITIVE_INFINITY;
        double u = u0 + t * du, v = v0 + t * dv;
        if (umin - 1.0E-7 < u && u < umax + 1.0E-7 && vmin - 1.0E-7 < v && v < vmax + 1.0E-7) return t;
        return Double.POSITIVE_INFINITY;
    }

    /** Direction.getNearest(d).getOpposite()'s normal into out[3..5] (the first of DOWN, UP, NORTH, SOUTH, WEST, EAST on ties). */
    private static void nearestOpposite(double dx, double dy, double dz, double[] out) {
        double[][] n = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
        int best = 0;
        double m = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < 6; i++) {
            double dot = (float) dx * n[i][0] + (float) dy * n[i][1] + (float) dz * n[i][2];
            if (dot > m) {
                m = dot;
                best = i;
            }
        }
        out[3] = -n[best][0];
        out[4] = -n[best][1];
        out[5] = -n[best][2];
    }
}
