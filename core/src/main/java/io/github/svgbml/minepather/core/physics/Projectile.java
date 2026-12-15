package io.github.svgbml.minepather.core.physics;

import io.github.svgbml.minepather.core.world.Ctx;
import io.github.svgbml.minepather.core.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Where a thrown or shot projectile flies, worked out whole before it leaves the hand: the trajectory preview draws it.
 * One kind per item (snowball, egg, ender pearl, potions, bottle o' enchanting, arrows from a bow or a crossbow,
 * trident, crossbow firework, wind charge), each with the game's numbers and its way of moving, under the version
 * rules {@link Pearl} uses. Only the mean path: the throw's random spread sizes the landing zone ({@link Flight#zone}).
 * <p>
 * Blocks are hit by their collision shapes (ClipContext.Block.COLLIDER), fluids never stop a flight
 * (ClipContext.Fluid.NONE) but water slows it, and entity boxes the caller hands in are hit as
 * ProjectileUtil.getEntityHitResult does. Not modelled: bubble columns, portals, deflection, a wind charge or a
 * firework in water, and the owner's own box (the caller leaves it out).
 */
public final class Projectile {
    private Projectile() {
    }

    /** How a kind moves each tick. */
    enum Move {
        /**
         * ThrowableProjectile.tick: up to 1.21.1 the hit test, the move, then drag and gravity; from 1.21.2
         * ({@link MoveRules#projectileMovesFirst}) gravity and drag, then the hit test and the move to the hit point.
         */
        THROWN,
        /** AbstractArrow.tick, in every version: the hit test (Level.clip), the move, drag (getWaterInertia in water), gravity. */
        ARROW,
        /** No drag, no gravity: a wind charge (inertia 1.0, no acceleration) and a firework shot at an angle. */
        STRAIGHT
    }

    /**
     * The projectiles, with the numbers read with javap on 1.16.5, 1.20.1, 1.21.1, 1.21.4, 1.21.5 and 1.21.11:
     * <ul>
     * <li>speed and pitch offset: the item's shootFromRotation(shooter, xRot, yRot, offset, speed, 1.0F) (the speed a
     * static PROJECTILE_SHOOT_POWER from 1.21.4): SnowballItem, EggItem, EnderpearlItem 1.5F; ThrowablePotionItem −20F,
     * 0.5F; ExperienceBottleItem −20F, 0.7F; BowItem power × 3.0F; TridentItem 2.5F; WindChargeItem 1.5F; CrossbowItem
     * getShootingPower 3.15F, or 1.6F for a firework. Every inaccuracy is 1.0F;</li>
     * <li>gravity: getGravity() (float) up to 1.20.4, getDefaultGravity() (double) from 1.20.5: ThrowableProjectile 0.03,
     * ThrownPotion (AbstractThrownPotion from 1.21.5) 0.05, ThrownExperienceBottle 0.07, AbstractArrow 0.05 (a 0.05F in
     * its tick before 1.20.5);</li>
     * <li>drag: ThrowableProjectile 0.99F, 0.8F in water; AbstractArrow 0.99F, getWaterInertia 0.6F in water,
     * ThrownTrident's 0.99F;</li>
     * <li>size (EntityType.sized, for the water test): 0.25 throwables and fireworks, 0.5 arrows and tridents, 0.3125
     * wind charges;</li>
     * <li>start: ThrowableProjectile(type, shooter, level) and AbstractArrow(type, shooter, level, …) at
     * (x, getEyeY() − 0.1F, z); CrossbowItem's FireworkRocketEntity at getEyeY() − 0.15F; WindChargeItem's WindCharge
     * at (x, eye, z);</li>
     * <li>aim: shootFromRotation, with the thrower's motion, except a crossbow's shots, which Projectile.shoot sends
     * along the view vector turned about the up vector (CrossbowItem.shootProjectile), with no motion added.</li>
     * </ul>
     */
    public enum Kind {
        SNOWBALL(1.5F, 0F, 0.03, 0.99F, 0.8F, 0.25F, Move.THROWN, 0.1F, false),
        EGG(1.5F, 0F, 0.03, 0.99F, 0.8F, 0.25F, Move.THROWN, 0.1F, false),
        ENDER_PEARL(1.5F, 0F, 0.03, 0.99F, 0.8F, 0.25F, Move.THROWN, 0.1F, false),
        SPLASH_POTION(0.5F, -20F, 0.05, 0.99F, 0.8F, 0.25F, Move.THROWN, 0.1F, false),
        LINGERING_POTION(0.5F, -20F, 0.05, 0.99F, 0.8F, 0.25F, Move.THROWN, 0.1F, false),
        EXPERIENCE_BOTTLE(0.7F, -20F, 0.07, 0.99F, 0.8F, 0.25F, Move.THROWN, 0.1F, false),
        /** From a bow: the speed is {@link #bowPower} × 3.0F. */
        ARROW(3.0F, 0F, 0.05, 0.99F, 0.6F, 0.5F, Move.ARROW, 0.1F, false),
        CROSSBOW_ARROW(3.15F, 0F, 0.05, 0.99F, 0.6F, 0.5F, Move.ARROW, 0.1F, true),
        TRIDENT(2.5F, 0F, 0.05, 0.99F, 0.99F, 0.5F, Move.ARROW, 0.1F, false),
        /** From a crossbow: it flies straight until it bursts (FireworkRocketEntity.tick, shot at an angle). */
        FIREWORK(1.6F, 0F, 0, 1F, 1F, 0.25F, Move.STRAIGHT, 0.15F, true),
        WIND_CHARGE(1.5F, 0F, 0, 1F, 1F, 0.3125F, Move.STRAIGHT, 0F, false);

        public final float speed, pitchOffset;
        final double gravity;
        final float drag, waterDrag, size, belowEye;
        final Move move;
        /** Shot by a crossbow: along the view vector, with no thrower's motion. */
        public final boolean crossbow;

        Kind(float speed, float pitchOffset, double gravity, float drag, float waterDrag, float size, Move move,
             float belowEye, boolean crossbow) {
            this.speed = speed;
            this.pitchOffset = pitchOffset;
            this.gravity = gravity;
            this.drag = drag;
            this.waterDrag = waterDrag;
            this.size = size;
            this.move = move;
            this.belowEye = belowEye;
            this.crossbow = crossbow;
        }

        /** The gravity under r: a float up to 1.20.4, a double from 1.20.5 ({@link MoveRules#projectileGravityDouble}). */
        double gravity(MoveRules r) {
            return r.projectileGravityDouble ? gravity : (double) (float) gravity;
        }

        /**
         * The kind an item (by id, without "minecraft:") throws or shoots: a bow an {@link #ARROW}, a crossbow a
         * {@link #CROSSBOW_ARROW} (its firework is the caller's to know). Null for anything else.
         */
        public static Kind ofItem(String id) {
            if (id == null) return null;
            switch (id) {
                case "snowball": return SNOWBALL;
                case "egg": case "blue_egg": case "brown_egg": return EGG;
                case "ender_pearl": return ENDER_PEARL;
                case "splash_potion": return SPLASH_POTION;
                case "lingering_potion": return LINGERING_POTION;
                case "experience_bottle": return EXPERIENCE_BOTTLE;
                case "bow": return ARROW;
                case "crossbow": return CROSSBOW_ARROW;
                case "trident": return TRIDENT;
                case "wind_charge": return WIND_CHARGE;
                default: return null;
            }
        }
    }

    /** Who throws: the feet, the eye height above them, the motion and whether they stand on the ground. */
    public record Shooter(double x, double y, double z, double eye, double vx, double vy, double vz, boolean onGround) {
        public static Shooter of(PlayerSim p) {
            return new Shooter(p.x, p.y, p.z, p.pose.eye, p.vx, p.vy, p.vz, p.onGround);
        }

        /**
         * A player seen from its client: the move of its last tick (dx, dy, dz) and its motion's y (vy). The server adds
         * from 1.21 the move the client sent (getKnownMovement); before, its own copy's motion, whose y falls as the
         * client's does and which walking never moves (so x and z don't count then).
         */
        public static Shooter ofClient(MoveRules r, double x, double y, double z, double eye, double dx, double dy, double dz,
                                       double vy, boolean onGround) {
            return new Shooter(x, y, z, eye, dx, r.knownShooterMotion ? dy : vy, dz, onGround);
        }
    }

    /**
     * Fills the world with the blocks (x0..x1, y0..y1, z0..z1, inclusive) before a tick reads them, so a caller can
     * copy only what the flight passes.
     */
    public interface Loader {
        void load(int x0, int y0, int z0, int x1, int y1, int z1);
    }

    /**
     * A flight: {@code points} the start, then the place after each tick, then the hit if there is one; {@code hit} the
     * point hit on a block face or an entity's box, or null; {@code normal} that face's normal (an entity's too);
     * {@code at} where the projectile is the tick it hits, which is where an ender pearl teleports you (before the
     * move up to 1.21.1, the hit point from 1.21.2), or null; {@code ticks} the ticks flown; {@code water} whether it
     * went through water; {@code entity} the index of the entity box hit, −1 for none; {@code length} the length of
     * the line.
     */
    public record Flight(List<double[]> points, double[] hit, double[] normal, double[] at, int ticks, boolean water,
                         int entity, double length) {
        /** Half the side of the landing zone: the throw's largest spread per axis ({@link #spread}) over the length flown. */
        public double zone(MoveRules r) {
            return spread(r) * length;
        }
    }

    /** ProjectileUtil.getEntityHitResult: an entity's box is grown by 0.3F along the move. */
    static final double ENTITY_MARGIN = 0.3F;
    /** How far below the world's lowest block a flight is followed. */
    static final int BELOW_WORLD = 64;

    /** BowItem.getPowerForTime: f = ticks / 20, then (f² + 2f) / 3, at most 1; a bow shoots only at 0.1 or more. */
    public static float bowPower(int ticks) {
        float f = (float) ticks / 20.0F;
        f = (f * f + f * 2.0F) / 3.0F;
        return f > 1.0F ? 1.0F : f;
    }

    /** BowItem.releaseUsing: no arrow below this power. */
    public static final float MIN_BOW_POWER = 0.1F;

    /**
     * The largest spread per axis of a throw's direction at inaccuracy 1 (Projectile.getMovementToShoot): 0.0172275,
     * the most RandomSource.triangle gives (1.19+); before, three standard deviations of the Gaussian × 0.0075.
     */
    public static double spread(MoveRules r) {
        return r.triangleSpread ? WindCharge.SPREAD : 0.0075 * 3;
    }

    /**
     * The mean flight of a {@code k} thrown or shot by {@code s} looking at (yaw, pitch), followed until it hits a
     * block or one of {@code entities} (boxes of six doubles, x0 y0 z0 x1 y1 z1; null for none), falls
     * {@link #BELOW_WORLD} below the world, or {@code maxTicks} pass.
     *
     * @param speed the speed, or NaN for the kind's own (a bow's arrow is {@link #bowPower} × 3)
     * @param angle a crossbow shot's turn about the up vector, degrees (multishot: −10 and 10); 0 otherwise
     * @param load  called before each tick with the blocks it reads, or null when {@code w} holds them all
     */
    public static Flight fly(World w, MoveRules r, Kind k, Shooter s, float yaw, float pitch, float speed, float angle,
                             double[] entities, int maxTicks, Loader load) {
        double[] dir = k.crossbow ? viewShot(r, yaw, pitch, angle) : rotationShot(r, yaw, pitch, k.pitchOffset);
        double v = Float.isNaN(speed) ? k.speed : speed;
        // Projectile.shoot: the direction made a unit vector (Vec3.normalize), times the speed
        double len = Math.sqrt(dir[0] * dir[0] + dir[1] * dir[1] + dir[2] * dir[2]);
        double vx = len < 1.0E-4 ? 0 : dir[0] / len * v, vy = len < 1.0E-4 ? 0 : dir[1] / len * v, vz = len < 1.0E-4 ? 0 : dir[2] / len * v;
        if (!k.crossbow) {
            // shootFromRotation adds the thrower's motion, y only off the ground: from 1.21 getKnownMovement (what the
            // client sent); before, the server's own copy of the player, which falls but no walk moves
            if (r.knownShooterMotion) {
                vx += s.vx();
                vz += s.vz();
            }
            if (!s.onGround()) vy += s.vy();
        }
        double x = s.x(), y = s.y() + s.eye() - (double) k.belowEye, z = s.z();
        double g = k.gravity(r);
        double half = k.size / 2.0, height = k.size;
        List<double[]> points = new ArrayList<>();
        points.add(new double[]{x, y, z});
        World.Boxes boxes = new World.Boxes();
        double[] hit = new double[6];
        boolean wet = false;
        double length = 0;
        for (int t = 1; t <= maxTicks; t++) {
            // the water flag: baseTick at the start of the tick up to 1.21.1; from 1.21.2 at the end of the tick
            // before, so the first tick is dry
            boolean water = k.move != Move.STRAIGHT && !(r.projectileMovesFirst && t == 1)
                    && inWater(w, x, y, z, half, height, load);
            wet |= water;
            double drag = water ? k.waterDrag : k.drag;
            if (k.move == Move.THROWN && r.projectileMovesFirst) {
                vy -= g;
                vx *= drag;
                vy *= drag;
                vz *= drag;
            }
            double tx = x + vx, ty = y + vy, tz = z + vz;
            if (load != null) load.load(Mth.floor(Math.min(x, tx)) - 1, Mth.floor(Math.min(y, ty)) - 1, Mth.floor(Math.min(z, tz)) - 1,
                    Mth.floor(Math.max(x, tx)) + 1, Mth.floor(Math.max(y, ty)) + 1, Mth.floor(Math.max(z, tz)) + 1);
            w.blockBoxes(WindCharge.region(x, y, z, tx, ty, tz), new Ctx(y, false, 0F), boxes);
            boolean block = WindCharge.clip(boxes, x, y, z, tx, ty, tz, hit);
            double ex = block ? hit[0] : tx, ey = block ? hit[1] : ty, ez = block ? hit[2] : tz;
            double[] e = entities == null ? null : entityHit(entities, x, y, z, ex, ey, ez);
            if (e != null || block) {
                double[] point = e != null ? new double[]{e[0], e[1], e[2]} : new double[]{hit[0], hit[1], hit[2]};
                double[] normal = e != null ? new double[]{e[3], e[4], e[5]} : new double[]{hit[3], hit[4], hit[5]};
                // up to 1.21.1 a throwable is hit where it stands (its move comes after); else it moves to the hit
                double[] at = k.move == Move.THROWN && !r.projectileMovesFirst ? new double[]{x, y, z} : point.clone();
                length += dist(x, y, z, point[0], point[1], point[2]);
                points.add(point);
                return new Flight(points, point, normal, at, t, wet, e == null ? -1 : (int) e[6], length);
            }
            length += dist(x, y, z, tx, ty, tz);
            x = tx;
            y = ty;
            z = tz;
            points.add(new double[]{x, y, z});
            if (k.move == Move.ARROW || k.move == Move.THROWN && !r.projectileMovesFirst) {
                vx *= drag;
                vy = vy * drag - g;
                vz *= drag;
            }
            if (y < w.minY - BELOW_WORLD) return new Flight(points, null, null, null, t, wet, -1, length);
        }
        return new Flight(points, null, null, null, maxTicks, wet, -1, length);
    }

    private static double dist(double ax, double ay, double az, double bx, double by, double bz) {
        double dx = bx - ax, dy = by - ay, dz = bz - az;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static float sin(MoveRules r, float a) {
        return r.sinDouble ? Mth.sin((double) a) : Mth.sin(a);
    }

    private static float cos(MoveRules r, float a) {
        return r.sinDouble ? Mth.cos((double) a) : Mth.cos(a);
    }

    /**
     * Projectile.shootFromRotation's direction: x = −sin(yaw)·cos(pitch), y = −sin(pitch + offset),
     * z = cos(yaw)·cos(pitch), in floats. The offset turns only y.
     */
    static double[] rotationShot(MoveRules r, float yaw, float pitch, float offset) {
        float f = -sin(r, yaw * Mth.DEG) * cos(r, pitch * Mth.DEG);
        float f1 = -sin(r, (pitch + offset) * Mth.DEG);
        float f2 = cos(r, yaw * Mth.DEG) * cos(r, pitch * Mth.DEG);
        return new double[]{f, f1, f2};
    }

    /** Entity.calculateViewVector(xRot, yRot), in floats. */
    static double[] view(MoveRules r, float yaw, float pitch) {
        float f = pitch * Mth.DEG, f1 = -yaw * Mth.DEG;
        float f2 = cos(r, f1), f3 = sin(r, f1), f4 = cos(r, f), f5 = sin(r, f);
        return new double[]{f3 * f4, -f5, f2 * f4};
    }

    /**
     * CrossbowItem.shootProjectile's direction: the view vector turned {@code angle} degrees about the up vector
     * (getUpVector: the view vector of pitch − 90), as Vector3f.rotate with a Quaternionf does, in floats.
     */
    static double[] viewShot(MoveRules r, float yaw, float pitch, float angle) {
        double[] v = view(r, yaw, pitch);
        if (angle == 0F) return new double[]{(float) v[0], (float) v[1], (float) v[2]};
        double[] u = view(r, yaw, pitch - 90.0F);
        double a = angle * Mth.DEG, c = Math.cos(a), s = Math.sin(a);
        double dot = u[0] * v[0] + u[1] * v[1] + u[2] * v[2];
        double cx = u[1] * v[2] - u[2] * v[1], cy = u[2] * v[0] - u[0] * v[2], cz = u[0] * v[1] - u[1] * v[0];
        return new double[]{(float) (v[0] * c + cx * s + u[0] * dot * (1 - c)),
                (float) (v[1] * c + cy * s + u[1] * dot * (1 - c)),
                (float) (v[2] * c + cz * s + u[2] * dot * (1 - c))};
    }

    /**
     * ProjectileUtil.getEntityHitResult on the move from a to b: the nearest of the boxes, each grown by
     * {@link #ENTITY_MARGIN}, that the segment enters (or starts inside: hit at a). {x, y, z, nx, ny, nz, index}, or
     * null.
     */
    static double[] entityHit(double[] boxes, double ax, double ay, double az, double bx, double by, double bz) {
        double best = Double.POSITIVE_INFINITY;
        double[] out = null;
        double dx = bx - ax, dy = by - ay, dz = bz - az;
        for (int i = 0; i + 5 < boxes.length; i += 6) {
            double m = ENTITY_MARGIN;
            double x0 = boxes[i] - m, y0 = boxes[i + 1] - m, z0 = boxes[i + 2] - m;
            double x1 = boxes[i + 3] + m, y1 = boxes[i + 4] + m, z1 = boxes[i + 5] + m;
            if (x0 <= ax && ax <= x1 && y0 <= ay && ay <= y1 && z0 <= az && az <= z1) {
                if (best > 0) {
                    best = 0;
                    out = new double[]{ax, ay, az, 0, 0, 0, i / 6};
                }
                continue;
            }
            // the slabs: the latest entry and the earliest exit along the move
            double tin = 0, tout = 1;
            int axis = -1;
            double[] lo = {x0, y0, z0}, hi = {x1, y1, z1}, o = {ax, ay, az}, d = {dx, dy, dz};
            boolean miss = false;
            for (int k = 0; k < 3 && !miss; k++) {
                if (Math.abs(d[k]) < 1.0E-12) {
                    if (o[k] < lo[k] || o[k] > hi[k]) miss = true;
                    continue;
                }
                double t0 = (lo[k] - o[k]) / d[k], t1 = (hi[k] - o[k]) / d[k];
                if (t0 > t1) {
                    double tmp = t0;
                    t0 = t1;
                    t1 = tmp;
                }
                if (t0 > tin) {
                    tin = t0;
                    axis = k;
                }
                tout = Math.min(tout, t1);
                if (tin > tout) miss = true;
            }
            if (miss || axis < 0) continue;
            double d2 = tin * tin * (dx * dx + dy * dy + dz * dz);
            if (d2 < best) {
                best = d2;
                double[] n = new double[3];
                n[axis] = d[axis] > 0 ? -1 : 1;
                out = new double[]{ax + dx * tin, ay + dy * tin, az + dz * tin, n[0], n[1], n[2], i / 6};
            }
        }
        return out;
    }

    /**
     * Whether a projectile's box (size by size, its feet at x, y, z) touches water, as
     * Entity.updateInWaterStateAndDoFluidPushing finds it: the box less 0.001 each way, and a water block counts when
     * its surface (the fluid height) reaches the box's bottom. {@code load}, unless null, copies the blocks first.
     */
    static boolean inWater(World w, double x, double y, double z, double half, double height, Loader load) {
        double x0 = x - half + 0.001, x1 = x + half - 0.001, y0 = y + 0.001, y1 = y + height - 0.001, z0 = z - half + 0.001, z1 = z + half - 0.001;
        if (load != null) load.load(Mth.floor(x0), Mth.floor(y0), Mth.floor(z0), Mth.ceil(x1), Mth.ceil(y1), Mth.ceil(z1));
        for (int ix = Mth.floor(x0); ix < Mth.ceil(x1); ix++)
            for (int iy = Mth.floor(y0); iy < Mth.ceil(y1); iy++)
                for (int iz = Mth.floor(z0); iz < Mth.ceil(z1); iz++) {
                    float h = w.fluidHeight(ix, iy, iz, "water");
                    if (h > 0 && iy + h >= y0) return true;
                }
        return false;
    }
}
