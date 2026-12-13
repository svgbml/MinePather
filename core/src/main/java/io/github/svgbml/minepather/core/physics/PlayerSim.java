package io.github.svgbml.minepather.core.physics;

import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.Blocks;
import io.github.svgbml.minepather.core.world.Ctx;
import io.github.svgbml.minepather.core.world.Trigger;
import io.github.svgbml.minepather.core.world.World;

import java.util.List;

/**
 * Player movement, ported from Java Edition 1.20.1
 * (LocalPlayer.aiStep -> LivingEntity.aiStep/travel -> Entity.move/collide). {@link MoveRules} switches in what
 * other versions do differently.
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
    /** Which Minecraft version's movement this player follows. */
    public MoveRules rules = MoveRules.current;
    /** Sprinting at the end of the tick before: air acceleration reads it where {@link MoveRules#airSpeedLags}. */
    public boolean airSprint;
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
    /** The eye was in water at the last fluid check; underWater reads this one tick late, as the game does. */
    public boolean eyeInWater;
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
    /** Levitation level (amplifier + 1, 0 for none): in the air it pulls you up instead of gravity. */
    public int levitation;
    /** Blindness: you can't start sprinting. */
    public boolean blind;
    /** Ticks left of speed, slowness, jump boost, blindness, slow falling and levitation; -1 (the default) for good. */
    public int speedTicks = -1, slownessTicks = -1, jumpTicks = -1, blindTicks = -1, slowFallingTicks = -1, levitationTicks = -1;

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
        this.eyeInWater = eyeInWater(); // as if it had stood there a while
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
        return Math.max(0, v); // the attribute's minimum: slowness 7 and up stops you, it doesn't turn you round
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
        // the game handles the click before the player moves; pressing a button starts no item use, so no slowdown
        Trigger pressed = in.useItem() ? buttonAt() : null;
        boolean item = in.useItem() && pressed == null;
        float fwd = (in.forward() ? 1F : 0F) - (in.back() ? 1F : 0F);
        float left = (in.left() ? 1F : 0F) - (in.right() ? 1F : 0F);
        boolean slow = crouching || (pose == Pose.SWIMMING && !inWater);
        float[] squared = rules.newInput ? squareInput(left, fwd, slow, item) : null;
        if (rules.slowStopsSprint && (blind || slow || (item && !underWater))) sprinting = false;
        if (slow) {
            fwd *= 0.3F;
            left *= 0.3F;
        }
        if (item) {
            fwd *= 0.2F;
            left *= 0.2F;
        }
        boolean enough = underWater ? fwd > 1.0E-5F : fwd >= 0.8;
        if (!sprinting && (!inWater || underWater) && enough && in.sprint() && !item && !blind) sprinting = true;
        if (sprinting && (!(fwd > 1.0E-5F) || (horizontalCollision && (!minorCollision || rules.anyHitStopsSprint)) || (inWater && !underWater)))
            sprinting = false;
        if (inWater && in.sneak()) vy -= 0.04F;

        // LivingEntity.aiStep
        if (noJumpDelay > 0) noJumpDelay--;
        if (rules.jointCutoff) {
            if (vx * vx + vz * vz < 9.0E-6) vx = vz = 0;
        } else {
            if (Math.abs(vx) < 0.003) vx = 0;
            if (Math.abs(vz) < 0.003) vz = 0;
        }
        if (Math.abs(vy) < 0.003) vy = 0;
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
        if (squared != null) {
            xxa = squared[0];
            zza = squared[1];
        } else {
            xxa *= 0.98F;
            zza *= 0.98F;
        }
        // Player.getSpeed() reads the speed attribute live, so a sprint started this tick counts this tick
        // (checked against the 1.20.1 jar and an in-game trace; LivingEntity's cached speed lags, Player's doesn't)
        speed = (float) attributeSpeed();
        travel();
        airSprint = sprinting; // Player.aiStep sets the old flyingSpeed after travel
        if (rules.effectsAfterTravel) { // applyEffectsFromBlocks
            if (onGround) stepOn(at(onPos(OFF_LEGACY)));
            insideBlocks();
        }

        // Player.tick: updatePlayerPose
        if (canStand()) pose = in.sneak() ? Pose.CROUCHING : Pose.STANDING;
        else if (canEnter(Pose.SWIMMING)) {
            Pose want = in.sneak() ? Pose.CROUCHING : Pose.STANDING;
            if (!canEnter(want)) want = canEnter(Pose.CROUCHING) ? Pose.CROUCHING : Pose.SWIMMING;
            pose = want;
        }

        // a map's trigger: touching a plate (in the air too), or the button pressed at the start of the tick
        if (!world.triggers.isEmpty()) {
            Trigger t = touchedPlate();
            Trigger was = lastIn;
            lastIn = t;
            if (t != null && t != was && setOff(t)) {
                triggered++;
                lastSet = t;
            }
            if (pressed != null && setOff(pressed)) {
                triggered++;
                lastSet = pressed;
            }
        }
    }

    /** The map button the use key presses from here: on the ground in its trigger box. */
    private Trigger buttonAt() {
        if (!onGround || world.triggers.isEmpty()) return null;
        for (Trigger t : world.triggers)
            if (t.button() != null && t.contains(bx(), by(), bz()) && t.picks(x, y, z, bb())) return t;
        return null;
    }

    /**
     * The map plate the body touches (BasePressurePlateBlock: any entity in its touch box sets it off) and its commands
     * pick you, or the area that picks you.
     */
    private Trigger touchedPlate() {
        Box b = bb();
        for (Trigger t : world.triggers)
            if (t.button() == null && (t.area() ? t.contains(bx(), by(), bz()) : t.touches(b)) && t.picks(x, y, z, b)) return t;
        return null;
    }

    /**
     * The 1.21.5+ input (KeyboardInput.tick, LocalPlayer.modifyInput): the keys as a unit vector, times 0.98, 0.2 for
     * an item and 0.3 sneaking, then stretched from the circle to the square, all in float.
     */
    static float[] squareInput(float left, float fwd, boolean slow, boolean item) {
        float len = (float) Math.sqrt(left * left + fwd * fwd);
        if (len < 1.0E-4F) return new float[]{0, 0};
        float x = left / len, y = fwd / len;
        x *= 0.98F;
        y *= 0.98F;
        if (item) {
            x *= 0.2F;
            y *= 0.2F;
        }
        if (slow) {
            x *= 0.3F;
            y *= 0.3F;
        }
        float l = (float) Math.sqrt(x * x + y * y);
        if (l <= 0F) return new float[]{x, y};
        float k = 1.0F / l, ux = x * k, uy = y * k;
        float ax = Math.abs(ux), ay = Math.abs(uy);
        float r = ay > ax ? ax / ay : ay / ax;
        float m = Math.min(l * (float) Math.sqrt(1.0F + r * r), 1.0F);
        return new float[]{ux * m, uy * m};
    }

    float sin(float r) {
        return rules.sinDouble ? Mth.sin((double) r) : Mth.sin(r);
    }

    float cos(float r) {
        return rules.sinDouble ? Mth.cos((double) r) : Mth.cos(r);
    }

    BlockState at(int[] p) {
        return world.get(p[0], p[1], p[2]);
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
        int s0 = speedEffect, l0 = slowness, j0 = jumpBoost, v0 = levitation;
        boolean b0 = blind, f0 = slowFalling;
        int lv = e.level();
        // like the game, a weaker effect doesn't replace a stronger one; level 0 takes it away
        if (n == null || n.equals("speed")) if (lv == 0 || lv >= speedEffect) { speedEffect = lv; speedTicks = e.ticks(); }
        if (n == null || n.equals("slowness")) if (lv == 0 || lv >= slowness) { slowness = lv; slownessTicks = e.ticks(); }
        if (n == null || n.equals("jump_boost")) if (lv == 0 || jumpBoost == 0 || lv >= jumpBoost) { jumpBoost = lv; jumpTicks = e.ticks(); }
        if (n == null || n.equals("blindness")) { blind = lv != 0; blindTicks = e.ticks(); }
        if (n == null || n.equals("slow_falling")) { slowFalling = lv != 0; slowFallingTicks = e.ticks(); }
        if (n == null || n.equals("levitation")) if (lv == 0 || levitation == 0 || lv >= levitation) { levitation = lv; levitationTicks = e.ticks(); }
        return s0 != speedEffect || l0 != slowness || j0 != jumpBoost || b0 != blind || f0 != slowFalling || v0 != levitation;
    }

    /** Effects run out (LivingEntity.tickEffects, at the start of the tick). */
    private void tickEffects() {
        if (speedTicks > 0 && --speedTicks == 0) speedEffect = 0;
        if (slownessTicks > 0 && --slownessTicks == 0) slowness = 0;
        if (jumpTicks > 0 && --jumpTicks == 0) jumpBoost = 0;
        if (blindTicks > 0 && --blindTicks == 0) blind = false;
        if (slowFallingTicks > 0 && --slowFallingTicks == 0) slowFalling = false;
        if (levitationTicks > 0 && --levitationTicks == 0) levitation = 0;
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
        if (jumpBoost != 0 && rules.jumpBoostDouble) vy = (double) power + (double) (0.1F * jumpBoost);
        else {
            if (jumpBoost != 0) power += 0.1F * jumpBoost; // a level below 0 (an amplifier over 127) jumps less
            vy = power;
        }
        if (sprinting) {
            float r = yaw * Mth.DEG;
            if (rules.sprintBoostDouble) {
                vx += (double) -sin(r) * 0.2;
                vz += (double) cos(r) * 0.2;
            } else {
                vx += -Mth.sin(r) * 0.2F;
                vz += Mth.cos(r) * 0.2F;
            }
        }
    }

    // --- LivingEntity.travel ---
    void travel() {
        boolean falling = vy <= 0;
        double grav = falling && slowFalling ? 0.01 : 0.08;
        if (falling && slowFalling) fallDistance = 0; // LivingEntity.travel: slow falling resets it too
        if (levitation != 0) fallDistance = 0; // and levitation (1.16: in the air only; water resets it anyway)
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
            if (rules.gravityAfterMove) {
                grav = vy <= 0 && slowFalling ? 0.01 : 0.08;
                if (vy <= 0 && slowFalling) fallDistance = 0;
            }
            vx *= f2;
            // levitation instead of gravity: vy moves a fifth of the way to 0.05 a level each tick
            if (levitation != 0) vy = (vy + (0.05 * (double) levitation - vy) * 0.2) * (double) 0.98F;
            else vy = (vy - grav) * (double) 0.98F;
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
        return (rules.airSpeedLags ? airSprint : sprinting) ? rules.sprintAirSpeed : 0.02F;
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
        float s = sin(r), c = cos(r);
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
        double rl = r[0] * r[0] + r[1] * r[1] + r[2] * r[2];
        if (rl > 1.0E-7 || (rules.tinyMoves && dx * dx + dy * dy + dz * dz - rl < 1.0E-7)) {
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
        if (rules.oldWallStop) { // before 1.18: exact compare, and the z stop puts the old x velocity back
            double ox = vx;
            if (dx != r[0]) vx = 0;
            if (dz != r[2]) {
                vx = ox;
                vz = 0;
            }
        } else {
            if (fx) vx = 0;
            if (fz) vz = 0;
        }
        if (dy != r[1]) afterFallOn(st);
        if (!rules.effectsAfterTravel) {
            if (onGround) stepOn(st);
            insideBlocks();
        }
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
            if (rules.newStepUp) return stepUp(dx, dy, dz, v, bb, ctx, buf);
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

    /**
     * The 1.21+ step-up (Entity.collide): from where the fall stopped (or where you stand), try every height of the
     * blocks around up to {@link #STEP}, lowest first, and take the first that gets further than not stepping.
     */
    double[] stepUp(double dx, double dy, double dz, double[] v, Box bb, Ctx ctx, World.Boxes buf) {
        boolean landed = dy != v[1] && dy < 0;
        Box base = landed ? bb.move(0, v[1], 0) : bb;
        Box sweep = base.expandTowards(dx, STEP, dz);
        if (!landed) sweep = sweep.expandTowards(0, -1.0E-5F, 0);
        world.collisionBoxes(sweep, ctx, buf);
        float skip = (float) v[1];
        float[] hs = new float[buf.n * 2];
        int n = 0;
        for (int k = 0; k < buf.n * 6; k += 6)
            for (int j = 1; j <= 4; j += 3) {
                float h = (float) (buf.a[k + j] - base.y0());
                if (h < 0.0F || h == skip || h > STEP) continue;
                boolean seen = false;
                for (int i = 0; i < n && !seen; i++) seen = hs[i] == h;
                if (!seen) hs[n++] = h;
            }
        java.util.Arrays.sort(hs, 0, n);
        double lift = base.y0() - bb.y0();
        for (int i = 0; i < n; i++) {
            double[] a = collideBB(world, ctx, dx, hs[i], dz, base, buf);
            if (hd2(a) > hd2(v)) return new double[]{a[0], a[1] + lift, a[2]};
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
        if (!((dy <= 0 || rules.backOffRising) && sneakKey && aboveGround())) return new double[]{dx, dz};
        Box bb = bb();
        while (dx != 0 && canFall(bb, dx, 0, STEP)) dx = edgeStep(dx);
        while (dz != 0 && canFall(bb, 0, dz, STEP)) dz = edgeStep(dz);
        while (dx != 0 && dz != 0 && canFall(bb, dx, dz, STEP)) {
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
        float fd = rules.clientNoFall ? 0 : fallDistance;
        return onGround || (fd < STEP && !canFall(bb(), 0, 0, STEP - fd));
    }

    /** Nothing to stand on within {@code depth} below the box moved by dx, dz (Player.canFallAtLeast in 1.20.5+). */
    boolean canFall(Box bb, double dx, double dz, float depth) {
        if (!rules.feetProbe) return noCollision(bb.move(dx, -depth, dz));
        if (rules.probeInset)
            return noCollision(new Box(bb.x0() + 1.0E-7 + dx, bb.y0() - depth - 1.0E-7, bb.z0() + 1.0E-7 + dz,
                    bb.x1() - 1.0E-7 + dx, bb.y0(), bb.z1() - 1.0E-7 + dz));
        return noCollision(new Box(bb.x0() + dx, bb.y0() - depth - 1.0E-5F, bb.z0() + dz, bb.x1() + dx, bb.y0(), bb.z1() + dz));
    }

    boolean minor(double rx, double rz) {
        float r = yaw * Mth.DEG;
        double s = sin(r), c = cos(r);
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
        if (ground && rules.supportingBlock) {
            Box bb = bb();
            Box probe = new Box(bb.x0(), bb.y0() - 1.0E-6, bb.z0(), bb.x1(), bb.y0(), bb.z1());
            int[] found = findSupport(probe);
            if (found == null && !onGroundNoBlocks) {
                if (movement != null) supporting = found = findSupport(probe.move(-movement[0], 0, -movement[2]));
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
        if (!rules.supportingBlock) return centreOnPos(off);
        if (supporting != null) {
            if (!(off > 1.0E-5F)) return supporting;
            BlockState st = world.get(supporting[0], supporting[1], supporting[2]);
            String n = st == null ? "" : st.name;
            if ((off <= 0.5 && Blocks.isFence(n)) || Blocks.isWall(n) || Blocks.isGate(n)) return supporting;
            return new int[]{supporting[0], Mth.floor(y - off), supporting[2]};
        }
        return new int[]{bx(), Mth.floor(y - off), bz()};
    }

    /** Before 1.20: the block under the centre, or the fence, wall or gate a block lower when that is air. */
    int[] centreOnPos(float off) {
        if (off == OFF_MOVEMENT) return new int[]{bx(), Mth.floor(y - 0.5000001), bz()};
        int[] p = {bx(), Mth.floor(y - off), bz()};
        BlockState st = world.get(p[0], p[1], p[2]);
        if (st == null || Blocks.AIR.contains(st.name)) {
            BlockState below = world.get(p[0], p[1] - 1, p[2]);
            String n = below == null ? "" : below.name;
            if (Blocks.isFence(n) || Blocks.isWall(n) || Blocks.isGate(n)) p[1]--;
        }
        return p;
    }

    // --- block effects ---
    void checkFall(double dy, BlockState st) {
        if (!inWater) updateWater(bb().deflate(0.001)); // Entity.checkFallDamage: water only
        if (rules.newFallDamage && !inWater && dy < 0) fallDistance -= (float) dy; // 1.21.5+: the landing tick counts
        if (onGround) {
            if (fallDistance > 0) {
                String n = st == null ? "air" : st.name;
                float mult = 1.0F;
                if (n.equals("slime_block") && (!sneakKey || rules.slimeNoDamage)) mult = 0;
                else if (n.equals("hay_block") || n.equals("honey_block")) mult = 0.2F;
                else if (Blocks.isBed(n)) mult = 0.5F;
                int dmg = rules.newFallDamage
                        ? Math.max(0, Mth.floor((fallDistance + 1.0E-6 - 3.0 - jumpBoost) * mult))
                        : Math.max(0, (int) Math.ceil((fallDistance - 3.0F - jumpBoost) * mult));
                lastFallDistance = fallDistance;
                lastFallDamage = dmg;
                totalFallDamage += dmg;
            }
            fallDistance = 0;
        } else if (dy < 0 && !rules.newFallDamage) {
            if (rules.fallInDouble) fallDistance = (float) (fallDistance - dy);
            else fallDistance -= (float) dy;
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
        if (Blocks.HAZARD_STEP.contains(st.name) && !(st.name.equals("magma_block") && sneakKey)) hazard = true;
    }

    void insideBlocks() {
        Box bb = bb();
        double e = rules.insideInset;
        int x0 = Mth.floor(bb.x0() + e), y0 = Mth.floor(bb.y0() + e), z0 = Mth.floor(bb.z0() + e);
        int x1 = Mth.floor(bb.x1() - e), y1 = Mth.floor(bb.y1() - e), z1 = Mth.floor(bb.z1() - e);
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
                    if (Blocks.HAZARD_INSIDE.contains(n) && !(n.endsWith("campfire") && "false".equals(st.props.get("lit"))))
                        hazard = true;
                    if (custom != null) makeStuck(custom);
                    else if (n.equals("cobweb")) makeStuck(new double[]{0.25, 0.05F, 0.25});
                    else if (n.equals("sweet_berry_bush")) makeStuck(new double[]{0.8F, 0.75, 0.8F});
                    else if (n.equals("powder_snow") && ix == bx() && iy == by() && iz == bz())
                        makeStuck(new double[]{0.9F, 1.5, 0.9F});
                    else if (n.equals("honey_block") && slidingOnHoney(ix, iy, iz)) {
                        double old = honeyVy();
                        if (old < -0.13) {
                            double k = -0.05 / old;
                            vx *= k;
                            vz *= k;
                        }
                        vy = rules.effectsAfterTravel ? (-0.05 - 0.08) * (double) 0.98F : -0.05;
                        fallDistance = 0;
                    }
                }
    }

    void makeStuck(double[] mult) {
        fallDistance = 0;
        stuck = mult;
    }

    /** The velocity honey tests: from 1.21.2 on it runs after gravity and drag, so it undoes them (getOldDeltaY). */
    double honeyVy() {
        return rules.effectsAfterTravel ? vy / (double) 0.98F + 0.08 : vy;
    }

    boolean slidingOnHoney(int px, int py, int pz) {
        if (onGround || y > py + 0.9375 - 1.0E-7 || honeyVy() >= -0.08) return false;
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

    /** Entity.baseTick: water, lava and the eye. */
    void updateFluids() {
        Box bb = bb().deflate(0.001);
        boolean any = anyFluid(bb); // out of water and lava, as the player nearly always is, both come out empty
        updateWater(any ? bb : null);
        lavaHeight = any ? fluidHeight(bb, "lava")[1] : 0;
        inLava = lavaHeight > 0;
        // updateFluidOnEyes: isUnderWater() is the eye of the check before (wasEyeInWater) and in water now
        boolean was = eyeInWater;
        eyeInWater = any && eyeInWater(); // without fluid in the box, none at the eye, which lies inside it
        underWater = was && inWater;
    }

    /** Touching water and how deep, for the deflated box {@code bb} (null: known to hold no fluid). */
    private void updateWater(Box bb) {
        double[] water = bb == null || !anyFluid(bb) ? NO_FLUID : fluidHeight(bb, "water");
        inWater = water[0] > 0;
        waterHeight = water[1];
        if (inWater) fallDistance = 0;
    }

    private boolean eyeInWater() {
        double eye = rules.eyeNoOffset ? y + pose.eye : y + pose.eye - 0.11111111F;
        int ey = Mth.floor(eye);
        float h = world.fluidHeight(bx(), ey, bz(), "water");
        return h > 0 && (float) ey + h > eye;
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
