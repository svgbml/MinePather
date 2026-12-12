package io.github.svgbml.minepather.core.physics;

import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.Blocks;
import io.github.svgbml.minepather.core.world.Ctx;
import io.github.svgbml.minepather.core.world.Trigger;
import io.github.svgbml.minepather.core.world.World;

import java.util.List;

/**
 * Player movement, ported from Java Edition 1.20.1
 * (LocalPlayer.aiStep -> LivingEntity.aiStep/travel -> Entity.move/collide).
 * <p>
 * Coordinates: +x east, +z south, +y up. Yaw 0 = south (+z), 90 = west, 180 = north, -90 = east.
 * One call to {@link #tick} is one game tick. Copy with {@link #copy()} to try moves without changing this one.
 */
public final class PlayerSim implements Cloneable {
    public enum Pose {
        STANDING(1.8F, 1.62F), CROUCHING(1.5F, 1.27F), SWIMMING(0.6F, 0.4F);
        public final float height, eye;

        Pose(float height, float eye) {
            this.height = height;
            this.eye = eye;
        }
    }

    static final float STEP = 0.6F;
    static final float HALF_W = 0.6F / 2.0F;
    static final float OFF_MOVEMENT = 0.500001F; // getBlockPosBelowThatAffectsMyMovement
    static final float OFF_LEGACY = 0.2F;        // getOnPosLegacy

    public World world;
    public double x, y, z, vx, vy, vz;
    public float yaw;
    public Pose pose = Pose.STANDING;
    public boolean onGround, sprinting, crouching, jumping, sneakKey;
    public float xxa, zza, speed;
    public int noJumpDelay;
    public float fallDistance;
    public boolean horizontalCollision, minorCollision, verticalCollision;
    /** Block the player stands on (1.20 supporting block), or null. */
    public int[] supporting;
    public boolean onGroundNoBlocks;
    public double[] stuck;
    public boolean inWater, inLava, underWater;
    public double waterHeight, lavaHeight;
    public int ticks;
    /** How many times a map's trigger (see Trigger) has teleported you or changed your effects. */
    public int triggered;
    /** The last map trigger that did something to this player. */
    public Trigger lastSet;
    /** The map trigger the feet were in last tick, so a plate fires once as you step on it. */
    private Trigger lastIn;
    /** Effect levels: 0 = none, 1 = level I. */
    public int speedEffect, slowness, jumpBoost;
    public boolean slowFalling;
    /** Blindness: you can't start sprinting. */
    public boolean blind;
    /** Ticks left of speed, slowness, jump boost and blindness; -1 (the default) for good. */
    public int speedTicks = -1, slownessTicks = -1, jumpTicks = -1, blindTicks = -1;

    // results the planner checks
    /** Fall damage (half-hearts) of the most recent landing, and summed over the run. */
    public int lastFallDamage, totalFallDamage;
    /** Fall distance of the most recent landing. */
    public float lastFallDistance;
    /** Touched lava, fire, cactus, magma and the like. */
    public boolean hazard;

    public PlayerSim(World world, double x, double y, double z, float yaw) {
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.speed = (float) attributeSpeed();
        this.onGround = !noCollision(bb().move(0, -1e-6, 0));
        checkSupporting(onGround, null);
        if (onGround) vy = -0.08 * (double) 0.98F; // resting velocity of a standing player
    }

    /** Copies the player; the world is shared. */
    public PlayerSim copy() {
        try {
            return (PlayerSim) super.clone();
        } catch (CloneNotSupportedException e) {
            throw new AssertionError(e);
        }
    }

    // --- helpers ---
    public Box bb() {
        return box(x, y, z, pose);
    }

    static Box box(double x, double y, double z, Pose pose) {
        return new Box(x - HALF_W, y, z - HALF_W, x + HALF_W, y + pose.height, z + HALF_W);
    }

    Ctx ctx() {
        return new Ctx(y, sneakKey, fallDistance);
    }

    boolean noCollision(Box b) {
        return world.noCollision(b, ctx());
    }

    boolean canEnter(Pose p) {
        return noCollision(box(x, y, z, p).deflate(1e-7));
    }

    // whether the standing box fits at standX/Y/Z, kept from the end of one tick for the start of the next, where the
    // player stands in the same place (only when the answer can't depend on the player: see World.ctxFree)
    private World standWorld;
    private int standVersion;
    private double standX, standY, standZ;
    private boolean standFits;

    boolean canStand() {
        World w = world;
        if (w != standWorld || x != standX || y != standY || z != standZ || w.version() != standVersion) {
            if (!w.ctxFree()) return canEnter(Pose.STANDING);
            standFits = canEnter(Pose.STANDING);
            standWorld = w;
            standVersion = w.version();
            standX = x;
            standY = y;
            standZ = z;
        }
        return standFits;
    }

    public int bx() { return Mth.floor(x); }
    public int by() { return Mth.floor(y); }
    public int bz() { return Mth.floor(z); }

    double attributeSpeed() {
        double v = 0.1F;
        if (speedEffect > 0) v *= 1 + 0.20000000298023224 * speedEffect;
        if (slowness > 0) v *= 1 - 0.15000000596046448 * slowness;
        if (sprinting) v *= 1.30000001192092896;
        return v;
    }

    // --- the tick ---
    public void tick(Inputs in) {
        ticks++;
        tickEffects();
        yaw = in.yaw();
        boolean prevSneak = sneakKey;
        sneakKey = in.sneak();
        updateFluids(); // Entity.baseTick

        // LocalPlayer.aiStep: keyboard input, sneaking, sprinting
        // LocalPlayer.aiStep decides crouching from input.shiftKeyDown *before* input.tick() reads the keys,
        // so the sneak slowdown starts (and ends) one tick after the key (checked in the 1.20.1 jar and in-game)
        // the pose boxes share their base and width, so where standing fits, crouching and swimming fit too:
        // one collision scan instead of two in the usual case
        crouching = canStand() ? prevSneak : canEnter(Pose.CROUCHING);
        float fwd = (in.forward() ? 1F : 0F) - (in.back() ? 1F : 0F);
        float left = (in.left() ? 1F : 0F) - (in.right() ? 1F : 0F);
        if (crouching || (pose == Pose.SWIMMING && !inWater)) {
            fwd *= 0.3F;
            left *= 0.3F;
        }
        if (in.useItem()) {
            fwd *= 0.2F;
            left *= 0.2F;
        }
        boolean enough = underWater ? fwd > 1.0E-5F : fwd >= 0.8;
        if (!sprinting && (!inWater || underWater) && enough && in.sprint() && !in.useItem() && !blind) sprinting = true;
        if (sprinting && (!(fwd > 1.0E-5F) || (horizontalCollision && !minorCollision) || (inWater && !underWater)))
            sprinting = false;
        if (inWater && in.sneak()) vy -= 0.04F;

        // LivingEntity.aiStep
        if (noJumpDelay > 0) noJumpDelay--;
        if (Math.abs(vx) < 0.003) vx = 0;
        if (Math.abs(vy) < 0.003) vy = 0;
        if (Math.abs(vz) < 0.003) vz = 0;
        xxa = left;
        zza = fwd;
        jumping = in.jump();
        if (jumping) {
            double d7 = inLava ? lavaHeight : waterHeight;
            boolean inW = inWater && d7 > 0;
            double d8 = 0.4;
            if (!inW || (onGround && !(d7 > d8))) {
                if (!inLava || (onGround && !(d7 > d8))) {
                    if ((onGround || (inW && d7 <= d8)) && noJumpDelay == 0) {
                        jumpFromGround();
                        noJumpDelay = 10;
                    }
                } else {
                    vy += 0.04F;
                }
            } else {
                vy += 0.04F;
            }
        } else {
            noJumpDelay = 0;
        }
        xxa *= 0.98F;
        zza *= 0.98F;
        // Player.getSpeed() reads the speed attribute live, so a sprint started this tick counts this tick
        // (checked against the 1.20.1 jar and an in-game trace; LivingEntity's cached speed lags, Player's doesn't)
        speed = (float) attributeSpeed();
        travel();

        // Player.tick: updatePlayerPose
        if (canStand()) pose = in.sneak() ? Pose.CROUCHING : Pose.STANDING;
        else if (canEnter(Pose.SWIMMING)) {
            Pose want = in.sneak() ? Pose.CROUCHING : Pose.STANDING;
            if (!canEnter(want)) want = canEnter(Pose.CROUCHING) ? Pose.CROUCHING : Pose.SWIMMING;
            pose = want;
        }

        // a map's trigger: on the ground in its box, stepping onto the plate or pressing the button with the use key
        if (!world.triggers.isEmpty()) {
            Trigger t = onGround ? world.triggerAt(bx(), by(), bz()) : null;
            Trigger was = lastIn;
            lastIn = t;
            if (t != null && (t.button() == null ? t != was : in.useItem()) && setOff(t)) {
                triggered++;
                lastSet = t;
            }
        }
    }

    /** Does what a trigger does; false if that changes nothing (an effect you already have). */
    boolean setOff(Trigger t) {
        boolean changed = false;
        for (Trigger.Effect e : t.effects()) changed |= take(e);
        if (t.to() != null) {
            x = t.to()[0];
            y = t.to()[1];
            z = t.to()[2];
            vx = vy = vz = 0;
            fallDistance = 0;
            lastIn = null;
            changed = true;
        }
        return changed;
    }

    private boolean take(Trigger.Effect e) {
        String n = e.name();
        int s0 = speedEffect, l0 = slowness, j0 = jumpBoost;
        boolean b0 = blind;
        int lv = e.level();
        // like the game, a weaker effect doesn't replace a stronger one; level 0 takes it away
        if (n == null || n.equals("speed")) if (lv == 0 || lv >= speedEffect) { speedEffect = lv; speedTicks = e.ticks(); }
        if (n == null || n.equals("slowness")) if (lv == 0 || lv >= slowness) { slowness = lv; slownessTicks = e.ticks(); }
        if (n == null || n.equals("jump_boost")) if (lv == 0 || jumpBoost == 0 || lv >= jumpBoost) { jumpBoost = lv; jumpTicks = e.ticks(); }
        if (n == null || n.equals("blindness")) { blind = lv != 0; blindTicks = e.ticks(); }
        return s0 != speedEffect || l0 != slowness || j0 != jumpBoost || b0 != blind;
    }

    /** Effects run out (LivingEntity.tickEffects, at the start of the tick). */
    private void tickEffects() {
        if (speedTicks > 0 && --speedTicks == 0) speedEffect = 0;
        if (slownessTicks > 0 && --slownessTicks == 0) slowness = 0;
        if (jumpTicks > 0 && --jumpTicks == 0) jumpBoost = 0;
        if (blindTicks > 0 && --blindTicks == 0) blind = false;
    }

    float jumpFactor() {
        float f = world.jumpFactor(world.get(bx(), by(), bz()));
        if (f == 1.0F) {
            int[] p = onPos(OFF_MOVEMENT);
            return world.jumpFactor(world.get(p[0], p[1], p[2]));
        }
        return f;
    }

    void jumpFromGround() {
        float power = 0.42F * jumpFactor();
        if (jumpBoost != 0) power += 0.1F * jumpBoost; // a level below 0 (an amplifier over 127) jumps less
        vy = power;
        if (sprinting) {
            float r = yaw * Mth.DEG;
            vx += -Mth.sin(r) * 0.2F;
            vz += Mth.cos(r) * 0.2F;
        }
    }

    // --- LivingEntity.travel ---
    void travel() {
        boolean falling = vy <= 0;
        double grav = falling && slowFalling ? 0.01 : 0.08;
        if (inWater) {
            double y0 = y;
            float f4 = sprinting ? 0.9F : 0.8F;
            moveRelative(0.02F);
            move(vx, vy, vz);
            if (horizontalCollision && onClimbable()) vy = 0.2;
            vx *= f4;
            vy *= 0.8F;
            vz *= f4;
            vy = fluidFalling(grav, falling);
            if (horizontalCollision && isFree(vx, vy + 0.6F - y + y0, vz)) vy = 0.3F;
        } else if (inLava) {
            double y0 = y;
            moveRelative(0.02F);
            move(vx, vy, vz);
            if (lavaHeight <= 0.4) {
                vx *= 0.5;
                vy *= 0.8F;
                vz *= 0.5;
                vy = fluidFalling(grav, falling);
            } else {
                vx *= 0.5;
                vy *= 0.5;
                vz *= 0.5;
            }
            vy += -grav / 4.0;
            if (horizontalCollision && isFree(vx, vy + 0.6F - y + y0, vz)) vy = 0.3F;
        } else {
            int[] p = onPos(OFF_MOVEMENT);
            float bf = world.friction(world.get(p[0], p[1], p[2]));
            float f2 = onGround ? bf * 0.91F : 0.91F;
            // handleRelativeFrictionAndCalculateMovement
            moveRelative(frictionSpeed(bf));
            handleClimbable();
            move(vx, vy, vz);
            if ((horizontalCollision || jumping) && onClimbable()) vy = 0.2;
            vx *= f2;
            vy = (vy - grav) * (double) 0.98F;
            vz *= f2;
        }
    }

    double fluidFalling(double grav, boolean falling) {
        if (sprinting) return vy;
        if (falling && Math.abs(vy - 0.005) >= 0.003 && Math.abs(vy - grav / 16.0) < 0.003) return -0.003;
        return vy - grav / 16.0;
    }

    float frictionSpeed(float bf) {
        if (onGround) return speed * (0.21600002F / (bf * bf * bf));
        return sprinting ? 0.025999999F : 0.02F;
    }

    void moveRelative(float amount) {
        double ix = xxa, iz = zza;
        double lsq = ix * ix + iz * iz;
        if (lsq < 1.0E-7) return;
        if (lsq > 1.0) {
            double ln = Math.sqrt(lsq);
            ix /= ln;
            iz /= ln;
        }
        ix *= amount;
        iz *= amount;
        float r = yaw * Mth.DEG;
        float s = Mth.sin(r), c = Mth.cos(r);
        vx += ix * c - iz * s;
        vz += iz * c + ix * s;
    }

    public boolean onClimbable() {
        BlockState st = world.get(bx(), by(), bz());
        if (world.climbable(st)) return true;
        if (st != null && st.name.endsWith("_trapdoor") && "true".equals(st.props.get("open"))) {
            BlockState below = world.get(bx(), by() - 1, bz());
            return below != null && below.name.equals("ladder")
                    && below.prop("facing", "north").equals(st.prop("facing", "north"));
        }
        return false;
    }

    void handleClimbable() {
        if (!onClimbable()) return;
        fallDistance = 0;
        vx = Math.min(Math.max(vx, -0.15F), 0.15F);
        vz = Math.min(Math.max(vz, -0.15F), 0.15F);
        vy = Math.max(vy, -0.15F);
        BlockState feet = world.get(bx(), by(), bz());
        if (vy < 0 && !(feet != null && feet.name.equals("scaffolding")) && sneakKey) vy = 0;
    }

    boolean isFree(double dx, double dy, double dz) {
        Box b = bb().move(dx, dy, dz);
        return noCollision(b) && !world.containsLiquid(b);
    }

    // --- Entity.move ---
    void move(double dx, double dy, double dz) {
        if (stuck != null) {
            dx *= stuck[0];
            dy *= stuck[1];
            dz *= stuck[2];
            stuck = null;
            vx = vy = vz = 0;
        }
        double[] backed = backOffEdge(dx, dy, dz);
        dx = backed[0];
        dz = backed[1];
        double[] r = collide(dx, dy, dz);
        if (r[0] * r[0] + r[1] * r[1] + r[2] * r[2] > 1.0E-7) {
            x += r[0];
            y += r[1];
            z += r[2];
        }
        boolean fx = !Mth.equal(dx, r[0]);
        boolean fz = !Mth.equal(dz, r[2]);
        horizontalCollision = fx || fz;
        verticalCollision = dy != r[1];
        boolean below = verticalCollision && dy < 0;
        minorCollision = horizontalCollision && minor(r[0], r[2]);
        onGround = below;
        checkSupporting(below, r);
        int[] op = onPos(OFF_LEGACY);
        BlockState st = world.get(op[0], op[1], op[2]);
        checkFall(r[1], st);
        if (fx) vx = 0;
        if (fz) vz = 0;
        if (dy != r[1]) afterFallOn(st);
        if (onGround) stepOn(st);
        insideBlocks();
        float f = blockSpeedFactor();
        vx *= f;
        vz *= f;
    }

    double[] collide(double dx, double dy, double dz) {
        Box bb = bb();
        Ctx ctx = ctx();
        World.Boxes buf = new World.Boxes();
        double[] v = dx == 0 && dy == 0 && dz == 0 ? new double[]{0, 0, 0} : collideBB(world, ctx, dx, dy, dz, bb, buf);
        boolean fx = dx != v[0], fy = dy != v[1], fz = dz != v[2];
        if ((onGround || (fy && dy < 0)) && (fx || fz)) {
            double[] v1 = collideBB(world, ctx, dx, STEP, dz, bb, buf);
            double[] v2 = collideBB(world, ctx, 0, STEP, 0, bb.expandTowards(dx, 0, dz), buf);
            if (v2[1] < STEP) {
                double[] t = collideBB(world, ctx, dx, 0, dz, bb.move(v2[0], v2[1], v2[2]), buf);
                double[] v3 = {t[0] + v2[0], t[1] + v2[1], t[2] + v2[2]};
                if (hd2(v3) > hd2(v1)) v1 = v3;
            }
            if (hd2(v1) > hd2(v)) {
                double[] t = collideBB(world, ctx, 0, -v1[1] + dy, 0, bb.move(v1[0], v1[1], v1[2]), buf);
                return new double[]{v1[0] + t[0], v1[1] + t[1], v1[2] + t[2]};
            }
        }
        return v;
    }

    static double hd2(double[] v) {
        return v[0] * v[0] + v[2] * v[2];
    }

    /** Entity.collideBoundingBox: y first, then the larger of x/z last. */
    static double[] collideBB(World w, Ctx ctx, double dx, double dy, double dz, Box bb) {
        return collideBB(w, ctx, dx, dy, dz, bb, new World.Boxes());
    }

    /** As above, with a scratch buffer for the boxes (several calls in a row can share one). */
    static double[] collideBB(World w, Ctx ctx, double dx, double dy, double dz, Box bb, World.Boxes boxes) {
        w.collisionBoxes(bb.expandTowards(dx, dy, dz), ctx, boxes);
        double bx0 = bb.x0(), by0 = bb.y0(), bz0 = bb.z0(), bx1 = bb.x1(), by1 = bb.y1(), bz1 = bb.z1();
        if (dy != 0) {
            dy = collideAxis(boxes, bx0, by0, bz0, bx1, by1, bz1, 1, dy);
            if (dy != 0) {
                by0 += dy;
                by1 += dy;
            }
        }
        boolean zFirst = Math.abs(dx) < Math.abs(dz);
        if (zFirst && dz != 0) {
            dz = collideAxis(boxes, bx0, by0, bz0, bx1, by1, bz1, 2, dz);
            if (dz != 0) {
                bz0 += dz;
                bz1 += dz;
            }
        }
        if (dx != 0) {
            dx = collideAxis(boxes, bx0, by0, bz0, bx1, by1, bz1, 0, dx);
            if (!zFirst && dx != 0) {
                bx0 += dx;
                bx1 += dx;
            }
        }
        if (!zFirst && dz != 0) dz = collideAxis(boxes, bx0, by0, bz0, bx1, by1, bz1, 2, dz);
        return new double[]{dx, dy, dz};
    }

    /** Shapes.collide: how far bb can move along an axis (0=x, 1=y, 2=z) before hitting a box. */
    static double collideAxis(World.Boxes boxes, double bx0, double by0, double bz0, double bx1, double by1, double bz1,
                              int ax, double d) {
        int o1 = ax == 0 ? 1 : 0, o2 = ax == 2 ? 1 : 2;
        double eps = World.EPS;
        double[] a = boxes.a;
        double min1 = o1 == 0 ? bx0 : by0, max1 = o1 == 0 ? bx1 : by1;
        double min2 = o2 == 1 ? by0 : bz0, max2 = o2 == 1 ? by1 : bz1;
        double minA = ax == 0 ? bx0 : ax == 1 ? by0 : bz0, maxA = ax == 0 ? bx1 : ax == 1 ? by1 : bz1;
        for (int k = 0, e = boxes.n * 6; k < e; k += 6) {
            if (Math.abs(d) < eps) return 0.0;
            if (a[k + 3 + o1] <= min1 + eps || a[k + o1] >= max1 - eps) continue;
            if (a[k + 3 + o2] <= min2 + eps || a[k + o2] >= max2 - eps) continue;
            if (d > 0) {
                if (a[k + ax] >= maxA - eps) d = Math.min(d, a[k + ax] - maxA);
            } else if (a[k + 3 + ax] <= minA + eps) {
                d = Math.max(d, a[k + 3 + ax] - minA);
            }
        }
        return Math.abs(d) < eps ? 0.0 : d;
    }

    /** Player.maybeBackOffFromEdge: sneaking keeps you from walking off edges. */
    double[] backOffEdge(double dx, double dy, double dz) {
        if (!(dy <= 0 && sneakKey && aboveGround())) return new double[]{dx, dz};
        Box bb = bb();
        while (dx != 0 && noCollision(bb.move(dx, -STEP, 0))) dx = edgeStep(dx);
        while (dz != 0 && noCollision(bb.move(0, -STEP, dz))) dz = edgeStep(dz);
        while (dx != 0 && dz != 0 && noCollision(bb.move(dx, -STEP, dz))) {
            dx = edgeStep(dx);
            dz = edgeStep(dz);
        }
        return new double[]{dx, dz};
    }

    static double edgeStep(double d) {
        if (d < 0.05 && d >= -0.05) return 0.0;
        return d > 0 ? d - 0.05 : d + 0.05;
    }

    boolean aboveGround() {
        return onGround || (fallDistance < STEP && !noCollision(bb().move(0, fallDistance - STEP, 0)));
    }

    boolean minor(double rx, double rz) {
        float r = yaw * Mth.DEG;
        double s = Mth.sin(r), c = Mth.cos(r);
        double d2 = xxa * c - zza * s;
        double d3 = zza * c + xxa * s;
        double d4 = d2 * d2 + d3 * d3;
        double d5 = rx * rx + rz * rz;
        if (d4 < 1.0E-5F || d5 < 1.0E-5F) return false;
        double d7 = Math.acos((d2 * rx + d3 * rz) / Math.sqrt(d4 * d5));
        return d7 < 0.13962634F; // NaN compares false, like Java's acos in the game
    }

    // --- supporting block (1.20) ---
    int[] findSupport(Box b) {
        return world.nearestTouching(b, ctx(), x, y, z);
    }

    void checkSupporting(boolean ground, double[] movement) {
        if (ground) {
            Box bb = bb();
            Box probe = new Box(bb.x0(), bb.y0() - 1.0E-6, bb.z0(), bb.x1(), bb.y0(), bb.z1());
            int[] found = findSupport(probe);
            if (found == null && !onGroundNoBlocks) {
                if (movement != null) supporting = findSupport(probe.move(-movement[0], 0, -movement[2]));
            } else {
                supporting = found;
            }
            onGroundNoBlocks = found == null;
        } else {
            onGroundNoBlocks = false;
            supporting = null;
        }
    }

    int[] onPos(float off) {
        if (supporting != null) {
            if (!(off > 1.0E-5F)) return supporting;
            BlockState st = world.get(supporting[0], supporting[1], supporting[2]);
            String n = st == null ? "" : st.name;
            if ((off <= 0.5 && Blocks.isFence(n)) || Blocks.isWall(n) || Blocks.isGate(n)) return supporting;
            return new int[]{supporting[0], Mth.floor(y - off), supporting[2]};
        }
        return new int[]{bx(), Mth.floor(y - off), bz()};
    }

    // --- block effects ---
    void checkFall(double dy, BlockState st) {
        if (!inWater) updateFluids();
        if (onGround) {
            if (fallDistance > 0) {
                String n = st == null ? "air" : st.name;
                float mult = 1.0F;
                if (n.equals("slime_block") && !sneakKey) mult = 0;
                else if (n.equals("hay_block") || n.equals("honey_block")) mult = 0.2F;
                else if (Blocks.isBed(n)) mult = 0.5F;
                int dmg = Math.max(0, (int) Math.ceil((fallDistance - 3.0F - jumpBoost) * mult));
                lastFallDistance = fallDistance;
                lastFallDamage = dmg;
                totalFallDamage += dmg;
            }
            fallDistance = 0;
        } else if (dy < 0) {
            fallDistance -= (float) dy;
        }
    }

    void afterFallOn(BlockState st) {
        String n = st == null ? "" : st.name;
        if (n.equals("slime_block") && !sneakKey) {
            if (vy < 0) vy = -vy;
        } else if (Blocks.isBed(n) && !sneakKey) {
            if (vy < 0) vy = -vy * (double) 0.66F;
        } else {
            vy = 0;
        }
    }

    void stepOn(BlockState st) {
        if (st == null) return;
        if (st.name.equals("slime_block") && !sneakKey) {
            double d0 = Math.abs(vy);
            if (d0 < 0.1) {
                double d1 = 0.4 + d0 * 0.2;
                vx *= d1;
                vz *= d1;
            }
        }
        if (Blocks.HAZARD_STEP.contains(st.name) && !(st.name.equals("magma_block") && sneakKey)
                && !(st.name.endsWith("campfire") && "false".equals(st.props.get("lit")))) hazard = true;
    }

    void insideBlocks() {
        Box bb = bb();
        int x0 = Mth.floor(bb.x0() + 1e-7), y0 = Mth.floor(bb.y0() + 1e-7), z0 = Mth.floor(bb.z0() + 1e-7);
        int x1 = Mth.floor(bb.x1() - 1e-7), y1 = Mth.floor(bb.y1() - 1e-7), z1 = Mth.floor(bb.z1() - 1e-7);
        if (world.anyInside(x0, x1, y0, y1, z0, z1)) insideBlocks(x0, x1, y0, y1, z0, z1);
        if (inLava) hazard = true;
    }

    private void insideBlocks(int x0, int x1, int y0, int y1, int z0, int z1) {
        for (int ix = x0; ix <= x1; ix++)
            for (int iy = y0; iy <= y1; iy++)
                for (int iz = z0; iz <= z1; iz++) {
                    BlockState st = world.get(ix, iy, iz);
                    if (st == null) continue;
                    double[] custom = world.stuck(st);
                    if (custom == null && !st.actsInside()) continue; // air, stone, grass: nearly every block
                    String n = st.name;
                    if (Blocks.HAZARD_INSIDE.contains(n)) hazard = true;
                    if (custom != null) makeStuck(custom);
                    else if (n.equals("cobweb")) makeStuck(new double[]{0.25, 0.05F, 0.25});
                    else if (n.equals("sweet_berry_bush")) makeStuck(new double[]{0.8F, 0.75, 0.8F});
                    else if (n.equals("powder_snow") && ix == bx() && iy == by() && iz == bz())
                        makeStuck(new double[]{0.9F, 1.5, 0.9F});
                    else if (n.equals("honey_block") && slidingOnHoney(ix, iy, iz)) {
                        if (vy < -0.13) {
                            double k = -0.05 / vy;
                            vx *= k;
                            vz *= k;
                        }
                        vy = -0.05;
                        fallDistance = 0;
                    }
                }
    }

    void makeStuck(double[] mult) {
        fallDistance = 0;
        stuck = mult;
    }

    boolean slidingOnHoney(int px, int py, int pz) {
        if (onGround || y > py + 0.9375 - 1.0E-7 || vy >= -0.08) return false;
        double d0 = Math.abs(px + 0.5 - x), d1 = Math.abs(pz + 0.5 - z);
        double d2 = 0.4375 + 0.6F / 2.0F;
        return d0 + 1.0E-7 > d2 || d1 + 1.0E-7 > d2;
    }

    float blockSpeedFactor() {
        BlockState st = world.get(bx(), by(), bz());
        float f = world.speedFactor(st);
        if (st != null && (st.name.equals("water") || st.name.equals("bubble_column"))) return f;
        if (f == 1.0F) {
            int[] p = onPos(OFF_MOVEMENT);
            return world.speedFactor(world.get(p[0], p[1], p[2]));
        }
        return f;
    }

    void updateFluids() {
        Box bb = bb().deflate(0.001);
        double[] water = NO_FLUID, lava = NO_FLUID;
        boolean any = anyFluid(bb);
        if (any) { // out of water and lava, as the player nearly always is, both come out empty
            water = fluidHeight(bb, "water");
            lava = fluidHeight(bb, "lava");
        }
        inWater = water[0] > 0;
        waterHeight = water[1];
        lavaHeight = lava[1];
        inLava = lavaHeight > 0;
        if (inWater) fallDistance = 0;
        if (!any) { // the eye's block lies inside the box that was just found free of fluid
            underWater = false;
            return;
        }
        double eye = y + pose.eye - 0.11111111F;
        int ex = bx(), ey = Mth.floor(eye), ez = bz();
        float h = world.fluidHeight(ex, ey, ez, "water");
        underWater = h > 0 && (float) ey + h > eye;
    }

    private static final double[] NO_FLUID = {0, 0};

    /** Whether any block that fluidHeight looks at holds a fluid. */
    private boolean anyFluid(Box bb) {
        return world.anyFluid(Mth.floor(bb.x0()), Mth.ceil(bb.x1()) - 1, Mth.floor(bb.y0()), Mth.ceil(bb.y1()) - 1,
                Mth.floor(bb.z0()), Mth.ceil(bb.z1()) - 1);
    }

    /** {touching (1/0), height above the player's feet}. */
    double[] fluidHeight(Box bb, String kind) {
        boolean touching = false;
        double d0 = 0;
        for (int ix = Mth.floor(bb.x0()); ix < Mth.ceil(bb.x1()); ix++)
            for (int iy = Mth.floor(bb.y0()); iy < Mth.ceil(bb.y1()); iy++)
                for (int iz = Mth.floor(bb.z0()); iz < Mth.ceil(bb.z1()); iz++) {
                    float h = world.fluidHeight(ix, iy, iz, kind);
                    if (h > 0) {
                        double top = (float) iy + h;
                        if (top >= bb.y0()) {
                            touching = true;
                            d0 = Math.max(top - bb.y0(), d0);
                        }
                    }
                }
        return new double[]{touching ? 1 : 0, d0};
    }
}
