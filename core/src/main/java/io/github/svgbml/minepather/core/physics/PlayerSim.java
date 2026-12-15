package io.github.svgbml.minepather.core.physics;

import io.github.svgbml.minepather.core.world.BlockState;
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
        STANDING(1.8F, 1.62F), CROUCHING(1.5F, 1.27F), SWIMMING(0.6F, 0.4F),
        /** Gliding with an elytra (Player's pose table: 0.6 × 0.6, eye 0.4, as swimming). */
        FALL_FLYING(0.6F, 0.4F),
        /** A riptide's spin (Pose.SPIN_ATTACK: 0.6 by 0.6, eye 0.4; Player.POSES and getStandingEyeHeight). */
        SPIN(0.6F, 0.4F);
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
    /**
     * Sprint swimming (Entity.updateSwimming): a sprint started with the eyes under water and the feet in water, kept
     * while sprinting in water. It gives the 0.6-high pose.
     */
    public boolean swimming;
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
    /**
     * Food points, 0 to 20: at 6 or less a sprint neither starts nor goes on (LocalPlayer.aiStep). Not counted down:
     * the client can't see exhaustion, and every plan reads it fresh.
     */
    public int food = 20;
    /** At this much food or less you can't sprint (hasEnoughFoodToStartSprinting: {@code foodLevel > 6.0F}). */
    public static final int SPRINT_FOOD = 6;
    /**
     * Enchantment levels of the armour worn: Depth Strider and Soul Speed on the boots, Swift Sneak on the leggings
     * (0: none).
     */
    public int depthStrider, soulSpeed, swiftSneak;
    /** Soul Speed's boost is on the speed attribute: put on over a soul block, kept in the air (see soulBoost()). */
    public boolean soulBoost;
    /** Dolphin's Grace and Fire Resistance, with the ticks they have left (-1, the default, for good). */
    public boolean dolphinsGrace, fireResistance;
    public int dolphinsGraceTicks = -1, fireResistanceTicks = -1;
    /**
     * Ticks left on fire, 0 when not burning: lava sets 300, fire and soul fire 160 (when not burning already), a tick
     * goes each tick and water puts it out.
     */
    public int fireTicks;
    /**
     * Feather Falling on the boots, and Protection summed over the armour worn: together they cut fall damage
     * ({@link #fallReduction}).
     */
    public int featherFalling, protection;
    /**
     * Leather boots on the feet (PowderSnowBlock.canEntityWalkOnPowderSnow): powder snow holds you up from above and
     * lets you climb it (see {@link #climbsPowderSnow}).
     */
    public boolean leatherBoots;
    /**
     * The body's box was in powder snow (Entity.isInPowderSnow, set by PowderSnowBlock.entityInside), and the same as of
     * the tick before (wasInPowderSnow, which 1.21.5+ climbs by: see {@link MoveRules#powderClimbInBox}).
     */
    public boolean inPowderSnow, wasInPowderSnow;

    /**
     * What the hotbar holds ({@link Hotbar}, immutable: a use that spends an item puts a new one here), and the slot
     * selected (Inventory.selected). The physics changes them only on item ticks ({@link Inputs#itemTick}).
     */
    public Hotbar hotbar = Hotbar.EMPTY;
    public int selected;
    /**
     * The slot whose item is in use (LivingEntity.useItem), -1 for none, and the ticks it has been used, counting the
     * tick it started.
     */
    public int using = -1, usedTicks;
    /** Ticks until a wind charge or an ender pearl can be thrown again (ItemCooldowns), counted down each tick. */
    public int windCooldown, pearlCooldown;
    /** The look's pitch (xRot, degrees, down positive), from {@link Inputs#pitch} when it isn't NaN: an item's aim, and what a glide reads. */
    public float pitch;
    /** Ticks of a riptide's spin left (LivingEntity.autoSpinAttackTicks): the pose is {@link Pose#SPIN} while above 0. */
    public int spinTicks;
    /** The wind charge this player threw that is still in flight ({@link WindCharge}, immutable), or null. */
    public WindCharge charge;
    /**
     * Water this player placed with a bucket, {x, y, z} of its block (never changed in place: copies share it), or null.
     * It is a source with nothing above to the fluid checks, and only to them: the world is left alone, so plans that
     * try a bucket change nothing.
     */
    public int[] placedWater;
    /** How far a bucket reaches from the eye (blocks); NaN: the version's own, 5 or, from 1.20.5, 4.5 ({@link #useReach()}). */
    public double useReach = Double.NaN;
    /** In creative a bucket stays full, and from 1.20.5 reaches 5. */
    public boolean creative;
    /**
     * The spread of the next throws (the three triangle offsets of Projectile.getMovementToShoot), or null for a throw
     * straight along the look: a plan aims with none, a trial's replay with its own.
     */
    public double[] throwSpread;
    /**
     * A wind charge's knock (ServerPlayer.onExplosionHit): the height of the feet then (currentImpulseImpactPos), whether
     * the fall damage that follows counts from there (ignoreFallDamageFromCurrentImpulse), and the ticks of grace left
     * before a landing may end it (currentImpulseContextResetGraceTime, 40 at the knock).
     */
    public double impulseY;
    public boolean ignoreImpulseFall;
    public int impulseGrace;
    /**
     * Item uses that did nothing: an empty slot, an item the physics doesn't know, food when full. A planner move whose
     * ticks raise it needs an item it doesn't have, so it is dropped.
     */
    public int failedUses;

    /**
     * A glider is worn and usable (an elytra that isn't broken; from 1.21.2 any equipment with the glider component):
     * a jump pressed again in the air starts a glide ({@link #mayStartGliding}). False by default, so nothing glides.
     */
    public boolean elytra;
    /** Gliding (the entity's shared flag 7, isFallFlying). */
    public boolean fallFlying;
    /** Ticks left of a firework rocket's boost ({@link #rocket}). */
    public int rocketTicks;
    /** Damage from gliding into walls so far (flyIntoWall), in health points (half-hearts). */
    public float wallDamage;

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
        // the first pose that fits, as the game left it (updatePlayerPose): under a low ceiling the player crawls
        if (!canEnter(Pose.STANDING)) pose = canEnter(Pose.CROUCHING) ? Pose.CROUCHING : Pose.SWIMMING;
        this.onGround = !noCollision(bb().move(0, -1e-6, 0));
        this.eyeInWater = eyeInWater(); // as if it had stood there a while
        checkSupporting(onGround, null);
        if (onGround) vy = -0.08 * (double) 0.98F; // resting velocity of a standing player
    }

    /** Scratch space for the collision boxes of a move, made on first use; never shared between copies. */
    private World.Boxes boxes;

    /** Copies the player; the world is shared, the scratch space isn't. */
    public PlayerSim copy() {
        try {
            PlayerSim c = (PlayerSim) super.clone();
            c.boxes = null;
            return c;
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
        return new Ctx(y, sneakKey, fallDistance, leatherBoots);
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

    /** Whether the standing box fits where the player is (in whatever pose). */
    public boolean canStand() {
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
        if (soulBoost && soulSpeed > 0) v += (double) (0.03F * (1.0F + soulSpeed * 0.35F)); // tryAddSoulSpeed, before the multipliers
        if (speedEffect > 0) v *= 1 + 0.20000000298023224 * speedEffect;
        if (slowness > 0) v *= 1 - 0.15000000596046448 * slowness;
        if (sprinting) v *= 1.30000001192092896;
        return Math.max(0, v); // the attribute's minimum: slowness 7 and up stops you, it doesn't turn you round
    }

    // --- the tick ---
    public void tick(Inputs in) {
        ticks++;
        // Entity.baseTick: what entityInside said last tick becomes wasInPowderSnow
        wasInPowderSnow = inPowderSnow;
        inPowderSnow = false;
        tickEffects();
        if (windCooldown > 0) windCooldown--;
        if (pearlCooldown > 0) pearlCooldown--;
        if (impulseGrace > 0) impulseGrace--; // Player.tick
        if (spinTicks > 0) spinTicks--;
        soulBoost();
        yaw = in.yaw();
        if (!Float.isNaN(in.pitch())) pitch = in.pitch();
        if (rocketTicks > 0) boost();
        // the item keys are handled before the tick (handleKeybinds): a bucket's water is there for this tick's checks,
        // and a use sees the water of the tick before
        if (in.itemTick() && in.useItem()) bucket(in.slot());
        boolean wasInWater = inWater;
        boolean prevSneak = sneakKey;
        sneakKey = in.sneak();
        updateFluids(); // Entity.baseTick
        updateSwimming();

        // LocalPlayer.aiStep: keyboard input, sneaking, sprinting
        // LocalPlayer.aiStep decides crouching from input.shiftKeyDown *before* input.tick() reads the keys,
        // so the sneak slowdown starts (and ends) one tick after the key (checked in the 1.20.1 jar and in-game)
        // the pose boxes share their base and width, so where standing fits, crouching and swimming fit too:
        // one collision scan instead of two in the usual case
        crouching = !swimming && (canStand() ? prevSneak : canEnter(Pose.CROUCHING));
        // the game handles the click before the player moves; pressing a button starts no item use, so no slowdown.
        // An item tick uses the slot's item instead, and slows only while food, a potion or a trident is in use
        Trigger pressed = null;
        boolean item;
        if (in.itemTick()) item = useItem(in, wasInWater);
        else {
            if (using >= 0) stopUsing(); // no slot named: the use key is let go (or pressed on a button)
            pressed = in.useItem() ? buttonAt() : null;
            item = in.useItem() && pressed == null;
        }
        float fwd = (in.forward() ? 1F : 0F) - (in.back() ? 1F : 0F);
        float left = (in.left() ? 1F : 0F) - (in.right() ? 1F : 0F);
        boolean slow = crouching || (pose == Pose.SWIMMING && !inWater);
        float sneak = sneakFactor();
        float[] squared = rules.newInput ? squareInput(left, fwd, slow, sneak, item) : null;
        if (rules.slowStopsSprint && (blind || slow || (item && !underWater))) sprinting = false;
        if (slow) {
            fwd *= sneak;
            left *= sneak;
        }
        if (item) {
            fwd *= 0.2F;
            left *= 0.2F;
        }
        boolean enough = underWater ? fwd > 1.0E-5F : fwd >= 0.8;
        if (!sprinting && (!inWater || underWater) && enough && in.sprint() && !item && !blind && food > SPRINT_FOOD && !fallFlying)
            sprinting = true;
        if (swimming) {
            // a swim isn't stopped by a wall or by coming up: only out of the water, or adrift without forward or food
            // (1.20.1; 1.21.5+ stops it for want of food anywhere, but food doesn't change during a plan)
            if ((!onGround && !in.sneak() && (!(fwd > 1.0E-5F) || food <= SPRINT_FOOD)) || !inWater) sprinting = false;
        } else if (sprinting && (!(fwd > 1.0E-5F) || food <= SPRINT_FOOD || (horizontalCollision && (!minorCollision || rules.anyHitStopsSprint)) || (inWater && !underWater)))
            sprinting = false;
        if (mayStartGliding(in)) {
            fallFlying = true; // Player.tryToStartFallFlying -> startFallFlying
        }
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
        // LivingEntity.updateFallFlying: the server ends a glide with levitation or without a glider (and on the ground,
        // which the glide itself handles on landing)
        if (fallFlying && (levitation != 0 || !elytra)) fallFlying = false;
        travel();
        airSprint = sprinting; // Player.aiStep sets the old flyingSpeed after travel
        if (rules.effectsAfterTravel) { // applyEffectsFromBlocks
            if (onGround) stepOn(at(onPos(OFF_LEGACY)));
            insideBlocks();
        }

        // Player.tick: updatePlayerPose
        // Player.updatePlayerPose's order: fall flying, swimming, spin attack, crouching
        if (canStand()) pose = fallFlying ? Pose.FALL_FLYING : swimming ? Pose.SWIMMING : spinTicks > 0 ? Pose.SPIN : in.sneak() ? Pose.CROUCHING : Pose.STANDING;
        else if (canEnter(Pose.SWIMMING)) {
            Pose want = fallFlying ? Pose.FALL_FLYING : swimming ? Pose.SWIMMING : spinTicks > 0 ? Pose.SPIN : in.sneak() ? Pose.CROUCHING : Pose.STANDING;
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

        // the server ticks the thrown charge after the player has moved
        if (charge != null) charge = charge.tick(this, scratch());
        // ServerGamePacketListenerImpl.handleMovePlayer: on the ground, in water or on a ladder, the impulse ends once
        // its grace is over
        if (ignoreImpulseFall && impulseGrace == 0 && (onGround || inWater || onClimbable())) resetImpulse();
    }

    /** The scratch buffer for collision boxes, made on first use. */
    World.Boxes scratch() {
        World.Boxes buf = boxes;
        if (buf == null) boxes = buf = new World.Boxes();
        return buf;
    }

    /**
     * A wind charge's explosion at (cx, cy, cz) (Explosion.explode, 1.21.11 ServerExplosion): within 2.4 of the feet it
     * pushes from the centre towards the eyes, by (1 - distance / 2.4) times the share of the body the blast sees
     * times 1.22; then the impulse starts (ServerPlayer.onExplosionHit), with 40 ticks of grace.
     */
    void knock(double cx, double cy, double cz) {
        double fx = x - cx, fy = y - cy, fz = z - cz;
        double d = Math.sqrt(fx * fx + fy * fy + fz * fz) / (double) (WindCharge.RADIUS * 2.0F);
        if (!(d <= 1.0)) return;
        double ex = x - cx, ey = y + (double) pose.eye - cy, ez = z - cz;
        double len = Math.sqrt(ex * ex + ey * ey + ez * ez);
        if (len != 0.0) {
            double k = (1.0 - d) * (double) seenPercent(cx, cy, cz) * (double) WindCharge.KNOCKBACK;
            vx += ex / len * k;
            vy += ey / len * k;
            vz += ez / len * k;
        }
        impulseY = y;
        ignoreImpulseFall = true;
        impulseGrace = 40;
    }

    /**
     * Explosion.getSeenPercent: the share of a grid of points over the body's box from which a ray to the centre meets
     * no block (ClipContext.Block.COLLIDER, no fluids).
     */
    float seenPercent(double cx, double cy, double cz) {
        Box b = bb();
        double d0 = 1.0 / ((b.x1() - b.x0()) * 2.0 + 1.0);
        double d1 = 1.0 / ((b.y1() - b.y0()) * 2.0 + 1.0);
        double d2 = 1.0 / ((b.z1() - b.z0()) * 2.0 + 1.0);
        double d3 = (1.0 - Math.floor(1.0 / d0) * d0) / 2.0;
        double d4 = (1.0 - Math.floor(1.0 / d2) * d2) / 2.0;
        World.Boxes buf = scratch();
        world.blockBoxes(new Box(Math.min(b.x0(), cx) - 1, Math.min(b.y0(), cy) - 1, Math.min(b.z0(), cz) - 1,
                Math.max(b.x1(), cx) + 1, Math.max(b.y1(), cy) + 1, Math.max(b.z1(), cz) + 1), ctx(), buf);
        double[] hit = new double[6];
        int i = 0, j = 0;
        for (double d5 = 0.0; d5 <= 1.0; d5 += d0)
            for (double d6 = 0.0; d6 <= 1.0; d6 += d1)
                for (double d7 = 0.0; d7 <= 1.0; d7 += d2) {
                    double px = b.x0() + d5 * (b.x1() - b.x0()), py = b.y0() + d6 * (b.y1() - b.y0()), pz = b.z0() + d7 * (b.z1() - b.z0());
                    if (!WindCharge.clip(buf, px + d3, py, pz + d4, cx, cy, cz, hit)) i++;
                    j++;
                }
        return (float) i / (float) j;
    }

    /** Player.resetCurrentImpulseContext. */
    void resetImpulse() {
        ignoreImpulseFall = false;
        impulseGrace = 0;
        impulseY = 0;
    }

    /** Player.tryResetCurrentImpulseContext: the impulse ends only once its grace is over. */
    void tryResetImpulse() {
        if (impulseGrace == 0) resetImpulse();
    }

    /**
     * A landing's fall distance {@code d} after a wind charge's knock (Player.causeFallDamage): counted at most from
     * the impact's height. 1.21.1 ends the impulse only once the grace is over and takes nothing above the impact;
     * 1.21.2+ ends it at once on a landing at or above the impact. NaN: no damage at all.
     */
    private double impulseFall(double d) {
        double y0 = impulseY;
        if (!rules.impulseGrace) {
            tryResetImpulse();
            if (y0 < y) return Double.NaN;
            return Math.min((float) d, (float) (y0 - y));
        }
        double m = rules.newFallDamage ? Math.min(d, y0 - y) : Math.min((float) d, (float) (y0 - y));
        if (m <= 0) resetImpulse();
        else tryResetImpulse();
        return m > 0 ? m : Double.NaN;
    }

    /**
     * An item tick (handleKeybinds before the player's tick, then LivingEntity.updatingUsingItem after the effects):
     * selects the slot, starts, goes on with or stops a use, and completes it. Returns whether an item is in use for
     * this tick's movement (×0.2, no sprint start).
     */
    private boolean useItem(Inputs in, boolean wasInWater) {
        int slot = in.slot();
        // another slot in hand stops the use, with nothing given (LivingEntity.updatingUsingItem: not the same item)
        if (using >= 0 && using != slot) stopUsing();
        selected = slot;
        Hotbar.Stack st = hotbar.get(slot);
        Hotbar.Kind kind = st == null ? Hotbar.Kind.OTHER : st.kind();
        if (!in.useItem()) {
            // the key let go: food and potions give nothing (useOnRelease is false for them); a trident is let fly
            if (using >= 0) {
                if (kind == Hotbar.Kind.TRIDENT) releaseTrident(st, slot, wasInWater);
                stopUsing();
            }
            return false;
        }
        switch (kind) {
            case FOOD, POTION -> {
                if (using < 0) {
                    // Player.canEat: food only when not full (the client asks the same before it starts)
                    if (kind == Hotbar.Kind.FOOD && food >= 20) {
                        failedUses++;
                        return false;
                    }
                    using = slot;
                    usedTicks = 1;
                } else usedTicks++;
                if (usedTicks >= st.useTicks()) {
                    // completeUsingItem: on the server, after this tick's effects counted down; the client stays
                    // slowed this tick (it hears of the finish later)
                    if (kind == Hotbar.Kind.FOOD) food = Math.min(20, food + st.nutrition());
                    else take(st.effect());
                    hotbar = hotbar.spend(slot);
                    stopUsing();
                }
                return true;
            }
            case TRIDENT -> {
                // held back, as food is, until the key is let go (releaseTrident). TridentItem.use: a riptide
                // trident starts only in water or rain
                if (using < 0) {
                    if (st.riptide() > 0 && !inWaterOrRain(wasInWater)) {
                        failedUses++;
                        return false;
                    }
                    using = slot;
                    usedTicks = 1;
                } else usedTicks++;
                return true;
            }
            case WIND_CHARGE -> {
                // WindChargeItem.use: thrown at once, one spent, 10 ticks of cooldown
                if (!rules.windCharges || windCooldown > 0) {
                    failedUses++;
                    return false;
                }
                charge = WindCharge.thrown(this, yaw, pitch, throwSpread);
                hotbar = hotbar.spend(slot);
                windCooldown = WindCharge.COOLDOWN;
                return false;
            }
            case ENDER_PEARL -> {
                // EnderpearlItem.use: thrown at once, one spent, 20 ticks of cooldown; the flight is worked out whole
                // (Pearl.flight) by the act that throws it, as the server flies it
                if (pearlCooldown > 0) {
                    failedUses++;
                    return false;
                }
                hotbar = hotbar.spend(slot);
                pearlCooldown = Pearl.COOLDOWN;
                return false;
            }
            case WATER_BUCKET, BUCKET -> {
                // placed or picked up before the tick (see bucket), with no use to hold
                return false;
            }
            default -> {
                // an empty slot, or an item the physics doesn't know: a sword's use does nothing
                failedUses++;
                return false;
            }
        }
    }

    /** Entity.isInWaterOrRain: in water, or rain at the feet block or at the block of the top of the box. */
    public boolean inWaterOrRain() {
        return inWaterOrRain(inWater);
    }

    private boolean inWaterOrRain(boolean water) {
        if (water) return true;
        int bx = bx(), bz = bz();
        return world.rainAt(bx, by(), bz) || world.rainAt(bx, Mth.floor(y + (double) pose.height), bz);
    }

    /**
     * TridentItem.releaseUsing, after {@code usedTicks} of holding (getUseDuration - timeLeft): under 10 nothing. A
     * plain trident is thrown (gone from the hotbar). Riptide, in water or rain: the look as a unit vector times
     * 3·(1 + k)/4, in floats (1.21+: the enchantment's spin attack strength, the same 1.5, 2.25 and 3.0), pushed onto
     * the motion; the spin for 20 ticks (startAutoSpinAttack); and on the ground move(SELF, 0, 1.2, 0). All on the
     * client, before the tick's move.
     */
    private void releaseTrident(Hotbar.Stack st, int slot, boolean wasInWater) {
        if (usedTicks < 10) return;
        int k = st.riptide();
        if (k <= 0) {
            hotbar = hotbar.spend(slot);
            return;
        }
        if (!inWaterOrRain(wasInWater)) return;
        float f7 = yaw, f = pitch;
        float f1 = -sin(f7 * Mth.DEG) * cos(f * Mth.DEG);
        float f2 = -sin(f * Mth.DEG);
        float f3 = cos(f7 * Mth.DEG) * cos(f * Mth.DEG);
        float f4 = (float) Math.sqrt(f1 * f1 + f2 * f2 + f3 * f3);
        float f5 = 3.0F * ((1.0F + (float) k) / 4.0F);
        f1 *= f5 / f4;
        f2 *= f5 / f4;
        f3 *= f5 / f4;
        vx += f1;
        vy += f2;
        vz += f3;
        spinTicks = 20;
        if (onGround) move(0, 1.1999999284744263, 0);
    }

    /** The use ends (LivingEntity.stopUsingItem), without its effect. */
    private void stopUsing() {
        using = -1;
        usedTicks = 0;
    }

    /** The map button the use key presses from here: on the ground in its trigger box. */
    private Trigger buttonAt() {
        if (!onGround || world.triggers.isEmpty()) return null;
        return world.buttonAt(x, y, z, bb());
    }

    /**
     * The map plate the body touches (BasePressurePlateBlock: any entity in its touch box sets it off) and its commands
     * pick you, or the area that picks you.
     */
    private Trigger touchedPlate() {
        return world.touchedPlate(x, y, z, bb());
    }

    /**
     * The 1.21.5+ input (KeyboardInput.tick, LocalPlayer.modifyInput): the keys as a unit vector, times 0.98, 0.2 for
     * an item and 0.3 sneaking, then stretched from the circle to the square, all in float.
     */
    static float[] squareInput(float left, float fwd, boolean slow, boolean item) {
        return squareInput(left, fwd, slow, 0.3F, item);
    }

    /** As above, with {@code sneak} for the sneak factor (see sneakFactor). */
    static float[] squareInput(float left, float fwd, boolean slow, float sneak, boolean item) {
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
            x *= sneak;
            y *= sneak;
        }
        float l = (float) Math.sqrt(x * x + y * y);
        if (l <= 0F) return new float[]{x, y};
        float k = 1.0F / l, ux = x * k, uy = y * k;
        float ax = Math.abs(ux), ay = Math.abs(uy);
        float r = ay > ax ? ax / ay : ay / ax;
        float m = Math.min(l * (float) Math.sqrt(1.0F + r * r), 1.0F);
        return new float[]{ux * m, uy * m};
    }

    /**
     * What sneaking (and crawling) multiplies the keys by: 0.3F, more with Swift Sneak (1.19 to 1.20.6
     * LocalPlayer.aiStep: clamp(0.3F + level * 0.15F, 0, 1); from 1.21 the sneaking_speed attribute, the same).
     */
    float sneakFactor() {
        return Math.max(0F, Math.min(1F, 0.3F + swiftSneak * 0.15F));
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
        boolean d0 = dolphinsGrace, r0 = fireResistance;
        if (n == null || n.equals("dolphins_grace")) { dolphinsGrace = lv != 0; dolphinsGraceTicks = e.ticks(); }
        if (n == null || n.equals("fire_resistance")) { fireResistance = lv != 0; fireResistanceTicks = e.ticks(); }
        return s0 != speedEffect || l0 != slowness || j0 != jumpBoost || b0 != blind || f0 != slowFalling || v0 != levitation
                || d0 != dolphinsGrace || r0 != fireResistance;
    }

    /** Effects run out (LivingEntity.tickEffects, at the start of the tick). */
    private void tickEffects() {
        if (speedTicks > 0 && --speedTicks == 0) speedEffect = 0;
        if (slownessTicks > 0 && --slownessTicks == 0) slowness = 0;
        if (jumpTicks > 0 && --jumpTicks == 0) jumpBoost = 0;
        if (blindTicks > 0 && --blindTicks == 0) blind = false;
        if (slowFallingTicks > 0 && --slowFallingTicks == 0) slowFalling = false;
        if (levitationTicks > 0 && --levitationTicks == 0) levitation = 0;
        if (dolphinsGraceTicks > 0 && --dolphinsGraceTicks == 0) dolphinsGrace = false;
        if (fireResistanceTicks > 0 && --fireResistanceTicks == 0) fireResistance = false;
    }

    /**
     * LivingEntity.onChangedBlock (1.20.1): standing on a block that isn't air, Soul Speed's boost comes off, and goes
     * back on over soul sand or soul soil; in the air it stays as it was. (The game does it when the block position
     * changes; on the same block the answer is the same.)
     */
    private void soulBoost() {
        if (soulSpeed <= 0) {
            soulBoost = false;
            return;
        }
        BlockState legacy = at(onPos(OFF_LEGACY));
        if (legacy != null && !legacy.is(BlockState.AIR)) soulBoost = onSoulBlock();
    }

    /** The block that sets your speed (getBlockPosBelowThatAffectsMyMovement) is soul sand or soul soil. */
    boolean onSoulBlock() {
        BlockState st = at(onPos(OFF_MOVEMENT));
        return st != null && st.is(BlockState.SOUL);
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
        if (rules.fenceJump && fenceNear()) vy += 0.05; // after the game's jump, as Jump Over Fences adds it
    }

    /** A fence, wall or fence gate in the 3 × 3 blocks around the feet block, at its height (see MoveRules.fenceJump). */
    boolean fenceNear() {
        int bx = bx(), by = by(), bz = bz();
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) {
                BlockState st = world.get(bx + dx, by, bz + dz);
                if (st != null && st.is(BlockState.FENCE | BlockState.WALL | BlockState.GATE)) return true;
            }
        return false;
    }

    // --- LivingEntity.travel ---
    void travel() {
        // Player.travel: a swim pulls vy towards the look's y, d3, by d4 = 0.06 (0.085 looking down past -0.2), when
        // d3 <= 0, or jumping, or with fluid at y + 0.9. Inputs have no pitch: the player looks level, d3 = 0, so the
        // pull always works and takes 6% of vy away (the client holds pitch 0 while swimming)
        if (swimming) vy += (0.0 - vy) * 0.06;
        boolean falling = vy <= 0;
        double grav = falling && slowFalling ? 0.01 : 0.08;
        if (falling && slowFalling) fallDistance = 0; // LivingEntity.travel: slow falling resets it too
        if (levitation != 0) fallDistance = 0; // and levitation (1.16: in the air only; water resets it anyway)
        if (inWater) {
            double y0 = y;
            float f4 = sprinting ? 0.9F : 0.8F, push = 0.02F;
            // Depth Strider moves drag and push toward the ground's; Dolphin's Grace sets the drag
            float ds = depthStriderEfficiency();
            if (ds > 0.0F) {
                if (rules.waterEfficiencyAttribute) {
                    f4 += (0.54600006F - f4) * ds;
                    push += (speed - push) * ds;
                } else {
                    f4 += (0.54600006F - f4) * ds / 3.0F;
                    push += (speed - push) * ds / 3.0F;
                }
            }
            if (dolphinsGrace) f4 = 0.96F;
            moveRelative(push);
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
        } else if (fallFlying && !(rules.climbStopsGlide && onClimbable())) {
            glide(grav);
        } else {
            travelInAir(grav);
            if (fallFlying) fallFlying = false; // 1.21.5+ on a climbable: stopFallFlying, after the move
        }
    }

    /** The air and ground branch of LivingEntity.travel (travelInAir from 1.21.2). */
    private void travelInAir(double grav) {
        int[] p = onPos(OFF_MOVEMENT);
        float bf = world.friction(world.get(p[0], p[1], p[2]));
        float f2 = onGround ? bf * 0.91F : 0.91F;
        // handleRelativeFrictionAndCalculateMovement
        moveRelative(frictionSpeed(bf));
        handleClimbable();
        move(vx, vy, vz);
        if ((horizontalCollision || jumping) && (onClimbable() || climbsPowderSnow())) vy = 0.2;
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

    /**
     * The fall-flying branch of LivingEntity.travel (1.16.5 to 1.21.1; travelFallFlying and updateFallFlyingMovement
     * from 1.21.2), read with javap in 1.16.5, 1.17.1, 1.18.2, 1.19.2, 1.19.4, 1.20.1, 1.20.4, 1.20.6, 1.21.1, 1.21.4,
     * 1.21.5, 1.21.8, 1.21.10 and 1.21.11. With the look l (getLookAngle), its horizontal length hl, the pitch f in
     * radians, the horizontal speed hv at the start, and g the gravity (0.08; 0.01 falling with slow falling):
     * <pre>
     * if (vy > -0.5 && fallDistance > 1) fallDistance = 1          checkSlowFallDistance
     * lift = cos²(f) × min(1, |l| / 0.4)                         float, from Mth.cos, before 1.18 (floatGlideLift)
     * vy += g × (−1 + lift × 0.75)
     * if (vy < 0 && hl > 0) { d = vy × −0.1 × lift; v += (lx × d / hl, d, lz × d / hl) }   falling turns into speed
     * if (f < 0 && hl > 0) { d = hv × −sin(f) × 0.04; v += (−lx × d / hl, d × 3.2, −lz × d / hl) }   climbing costs speed
     * if (hl > 0) { vx += (lx / hl × hv − vx) × 0.1; vz += (lz / hl × hv − vz) × 0.1 }   turns toward the look
     * v ×= (0.99F, 0.98F, 0.99F); move(v)
     * </pre>
     * From 1.21.2 the lift drops the min (it is always 1: the look is a unit vector), with the same result; from 1.21.5
     * a climbable block stops the glide first (climbStopsGlide). On the server a wall hit after the move hurts
     * (flyIntoWall: (hv − horizontal speed after) × 10 − 3, when above 0), and landing ends the glide; the client hears
     * of that a round trip later, the physics ends it on the landing tick.
     */
    private void glide(double grav) {
        if (vy > -0.5 && fallDistance > 1.0F) fallDistance = 1.0F;
        double[] l = look();
        float f = pitch * Mth.DEG;
        double hl = Math.sqrt(l[0] * l[0] + l[2] * l[2]);
        double hv = Math.sqrt(vx * vx + vz * vz);
        double len = Math.sqrt(l[0] * l[0] + l[1] * l[1] + l[2] * l[2]);
        double lift;
        if (rules.floatGlideLift) {
            float c = Mth.cos(f);
            lift = (float) ((double) c * ((double) c * Math.min(1.0, len / 0.4)));
        } else {
            double c = Math.cos(f);
            lift = c * c * Math.min(1.0, len / 0.4);
        }
        vy += grav * (-1.0 + lift * 0.75);
        if (vy < 0 && hl > 0) {
            double d = vy * -0.1 * lift;
            vx += l[0] * d / hl;
            vy += d;
            vz += l[2] * d / hl;
        }
        if (f < 0 && hl > 0) {
            double d = hv * (double) (-sin(f)) * 0.04;
            vx += -l[0] * d / hl;
            vy += d * 3.2;
            vz += -l[2] * d / hl;
        }
        if (hl > 0) {
            vx += (l[0] / hl * hv - vx) * 0.1;
            vz += (l[2] / hl * hv - vz) * 0.1;
        }
        vx *= 0.99F;
        vy *= 0.98F;
        vz *= 0.99F;
        move(vx, vy, vz);
        if (horizontalCollision) {
            float hurt = (float) ((hv - Math.sqrt(vx * vx + vz * vz)) * 10.0 - 3.0);
            if (hurt > 0) wallDamage += hurt;
        }
        if (onGround) fallFlying = false;
    }

    /** The look as a unit vector (Entity.calculateViewVector of the pitch and yaw), with the version's sines. */
    public double[] look() {
        float f = pitch * Mth.DEG, f1 = -yaw * Mth.DEG;
        float f2 = cos(f1), f3 = sin(f1), f4 = cos(f), f5 = sin(f);
        return new double[]{f3 * f4, -f5, f2 * f4};
    }

    /**
     * A firework rocket used while gliding: it boosts for {@code lifetime} ticks (FireworkRocketEntity: 10 × (1 +
     * flight) + rand(6) + rand(7)). Not gliding, it does nothing.
     */
    public void rocket(int lifetime) {
        if (fallFlying) rocketTicks = lifetime;
    }

    /**
     * One tick of a rocket's boost (FireworkRocketEntity.tick, the same in every version read): while gliding,
     * v += look × 0.1 + (look × 1.5 − v) × 0.5. It runs at the start of the player's tick; the rocket burns down
     * whether you glide or not.
     */
    private void boost() {
        rocketTicks--;
        if (!fallFlying) return;
        double[] l = look();
        vx += l[0] * 0.1 + (l[0] * 1.5 - vx) * 0.5;
        vy += l[1] * 0.1 + (l[1] * 1.5 - vy) * 0.5;
        vz += l[2] * 0.1 + (l[2] * 1.5 - vz) * 0.5;
    }

    /**
     * Whether this tick's input starts a glide (LocalPlayer.aiStep and Player.tryToStartFallFlying, the same in every
     * version read): jump pressed now and not the tick before, not on the ground or a climbable, not gliding already,
     * not in water, no levitation, and a glider worn. No falling is needed.
     */
    public boolean mayStartGliding(Inputs in) {
        return elytra && in.jump() && !jumping && !onGround && !fallFlying && !inWater && levitation == 0 && !onClimbable();
    }

    /**
     * Depth Strider's share in water: 1.20.1 the level, at most 3 (LivingEntity.travel); 1.21+ the
     * water_movement_efficiency attribute, 0.33333334 a level, at most 1. Halved off the floor.
     */
    float depthStriderEfficiency() {
        if (depthStrider <= 0) return 0.0F;
        float f = rules.waterEfficiencyAttribute
                ? Math.min(1.0F, 0.33333334F + 0.33333334F * (float) (depthStrider - 1))
                : Math.min(3.0F, (float) depthStrider);
        return onGround ? f : f * 0.5F;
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
        if (st != null && st.is(BlockState.TRAPDOOR) && "true".equals(st.props.get("open"))) {
            BlockState below = world.get(bx(), by() - 1, bz());
            return below != null && below.is(BlockState.LADDER)
                    && below.prop("facing", "north").equals(st.prop("facing", "north"));
        }
        return false;
    }

    /**
     * Leather boots climb powder snow (handleRelativeFrictionAndCalculateMovement, with a wall to push on or jump held):
     * before 1.21.5 with powder snow at the feet, from 1.21.5 with the box in it the tick before.
     */
    public boolean climbsPowderSnow() {
        if (!leatherBoots) return false;
        if (rules.powderClimbInBox) return wasInPowderSnow;
        BlockState feet = world.get(bx(), by(), bz());
        return feet != null && feet.is(BlockState.POWDER_SNOW);
    }

    void handleClimbable() {
        if (!onClimbable()) return;
        fallDistance = 0;
        vx = Math.min(Math.max(vx, -0.15F), 0.15F);
        vz = Math.min(Math.max(vz, -0.15F), 0.15F);
        vy = Math.max(vy, -0.15F);
        BlockState feet = world.get(bx(), by(), bz());
        if (vy < 0 && !(feet != null && feet.is(BlockState.SCAFFOLDING)) && sneakKey) vy = 0;
    }

    boolean isFree(double dx, double dy, double dz) {
        Box b = bb().move(dx, dy, dz);
        return noCollision(b) && !world.containsLiquid(b) && !placedIn(b);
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
        World.Boxes buf = boxes;
        if (buf == null) boxes = buf = new World.Boxes();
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
            int f = st == null ? 0 : st.flags;
            if ((off <= 0.5 && (f & BlockState.FENCE) != 0) || (f & (BlockState.WALL | BlockState.GATE)) != 0) return supporting;
            return new int[]{supporting[0], Mth.floor(y - off), supporting[2]};
        }
        return new int[]{bx(), Mth.floor(y - off), bz()};
    }

    /** Before 1.20: the block under the centre, or the fence, wall or gate a block lower when that is air. */
    int[] centreOnPos(float off) {
        if (off == OFF_MOVEMENT) return new int[]{bx(), Mth.floor(y - 0.5000001), bz()};
        int[] p = {bx(), Mth.floor(y - off), bz()};
        BlockState st = world.get(p[0], p[1], p[2]);
        if (st == null || st.is(BlockState.AIR)) {
            BlockState below = world.get(p[0], p[1] - 1, p[2]);
            if (below != null && below.is(BlockState.FENCE | BlockState.WALL | BlockState.GATE)) p[1]--;
        }
        return p;
    }

    // --- block effects ---
    /**
     * What fall damage is multiplied by (1.20.1 CombatRules.getDamageAfterMagicAbsorb with ProtectionEnchantment:
     * Feather Falling 3 a level, Protection 1, capped at 20 of 25; 1.21 the same as enchantment data): 0.52 with
     * Feather Falling IV, 0.2 at most, 1 bare. Fall damage bypasses armour points, so only enchantments count.
     */
    public float fallReduction() {
        float epf = Math.max(0, Math.min(20, 3 * featherFalling + protection));
        return 1.0F - epf / 25.0F;
    }

    void checkFall(double dy, BlockState st) {
        if (!inWater) updateWater(bb().deflate(0.001)); // Entity.checkFallDamage: water only
        if (rules.newFallDamage && !inWater && dy < 0) fallDistance -= (float) dy; // 1.21.5+: the landing tick counts
        if (onGround) {
            if (fallDistance > 0) {
                int f = st == null ? 0 : st.flags;
                // what the block's fallOn passes on: a bed half the distance (BedBlock), a stalagmite 2 more (2.5 from
                // 1.21.5) at twice the damage (PointedDripstoneBlock), powder snow nothing at all (PowderSnowBlock
                // never calls the fall damage)
                float mult = 1.0F, fd = fallDistance;
                boolean snow = false;
                if ((f & BlockState.SLIME) != 0 && (!sneakKey || rules.slimeNoDamage)) mult = 0;
                else if ((f & (BlockState.HAY | BlockState.HONEY)) != 0) mult = 0.2F;
                else if ((f & BlockState.BED) != 0) fd = fallDistance * 0.5F;
                else if ((f & BlockState.POWDER_SNOW) != 0) {
                    mult = 0;
                    snow = true;
                } else if ((f & BlockState.STALAGMITE) != 0) mult = 2.0F;
                // after a wind charge's knock the distance counts from the impact (powder snow calls no fall damage)
                boolean impulse = ignoreImpulseFall && !snow;
                int dmg;
                if (rules.newFallDamage) {
                    double d = (f & BlockState.STALAGMITE) != 0 ? fd + 2.5 : fd;
                    if (impulse) d = impulseFall(d);
                    dmg = Double.isNaN(d) ? 0 : Math.max(0, Mth.floor((d + 1.0E-6 - 3.0 - jumpBoost) * mult));
                } else {
                    float d = (f & BlockState.STALAGMITE) != 0 ? fd + 2.0F : fd;
                    if (impulse) d = (float) impulseFall(d);
                    dmg = Float.isNaN(d) ? 0 : Math.max(0, (int) Math.ceil((d - 3.0F - jumpBoost) * mult));
                }
                if (dmg > 0 && ignoreImpulseFall) resetImpulse(); // hurt: the impulse is over
                // the game takes the reduced damage off health as a fraction; counted whole, rounded up
                float r = fallReduction();
                if (r < 1.0F) dmg = (int) Math.ceil(dmg * r - 1e-6);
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
        int f = st == null ? 0 : st.flags;
        if ((f & BlockState.SLIME) != 0 && !sneakKey) {
            if (vy < 0) vy = -vy;
        } else if ((f & BlockState.BED) != 0 && !sneakKey) {
            if (vy < 0) vy = -vy * (double) 0.66F;
        } else {
            vy = 0;
        }
    }

    void stepOn(BlockState st) {
        if (st == null) return;
        if (st.is(BlockState.SLIME) && !sneakKey) {
            double d0 = Math.abs(vy);
            if (d0 < 0.1) {
                double d1 = 0.4 + d0 * 0.2;
                vx *= d1;
                vz *= d1;
            }
        }
        if (st.is(BlockState.HAZARD_STEP) && !(st.is(BlockState.MAGMA) && sneakKey) && !(fireResistance && st.is(BlockState.FIRE)))
            hazard = true;
    }

    void insideBlocks() {
        Box bb = bb();
        double e = rules.insideInset;
        int x0 = Mth.floor(bb.x0() + e), y0 = Mth.floor(bb.y0() + e), z0 = Mth.floor(bb.z0() + e);
        int x1 = Mth.floor(bb.x1() - e), y1 = Mth.floor(bb.y1() - e), z1 = Mth.floor(bb.z1() - e);
        if (world.anyInside(x0, x1, y0, y1, z0, z1)) insideBlocks(x0, x1, y0, y1, z0, z1);
        if (inLava && !fireResistance) hazard = true;
    }

    private void insideBlocks(int x0, int x1, int y0, int y1, int z0, int z1) {
        for (int ix = x0; ix <= x1; ix++)
            for (int iy = y0; iy <= y1; iy++)
                for (int iz = z0; iz <= z1; iz++) {
                    BlockState st = world.get(ix, iy, iz);
                    if (st == null) continue;
                    double[] custom = world.stuck(st);
                    if (custom == null && !st.actsInside()) continue; // air, stone, grass: nearly every block
                    int f = st.flags;
                    if ((f & BlockState.HAZARD_INSIDE) != 0 && !((f & BlockState.CAMPFIRE) != 0 && "false".equals(st.props.get("lit")))
                            && !(fireResistance && (f & BlockState.FIRE) != 0))
                        hazard = true;
                    // BaseFireBlock.entityInside: 8 s of fire when not burning (campfires only hurt)
                    if ((f & BlockState.FIRE) != 0 && (st.name.equals("fire") || st.name.equals("soul_fire")))
                        fireTicks = fireTicks <= 0 ? 160 : fireTicks + 1;
                    if ((f & BlockState.BUBBLE) != 0) bubbleColumn(ix, iy, iz, (f & BlockState.BUBBLE_DOWN) != 0);
                    if ((f & BlockState.POWDER_SNOW) != 0) inPowderSnow = true;
                    if (custom != null) makeStuck(custom);
                    else if ((f & BlockState.COBWEB) != 0) makeStuck(new double[]{0.25, 0.05F, 0.25});
                    else if ((f & BlockState.BERRY_BUSH) != 0) makeStuck(new double[]{0.8F, 0.75, 0.8F});
                    else if ((f & BlockState.POWDER_SNOW) != 0 && ix == bx() && iy == by() && iz == bz())
                        makeStuck(new double[]{0.9F, 1.5, 0.9F});
                    else if ((f & BlockState.HONEY) != 0 && slidingOnHoney(ix, iy, iz)) {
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

    /**
     * BubbleColumnBlock.entityInside, once per column block the body overlaps (1.16.5, 1.20.1, 1.21.11, the same
     * numbers): the top block, open above (see {@link MoveRules#bubbleTopOpen}), throws you up by 0.1 a tick to 1.8, or
     * drags by 0.03 to 0.9 (Entity.onAboveBubbleCol); any other lifts by 0.06 to 0.7, or drags by 0.03 to 0.3, and
     * resets the fall (onInsideBubbleColumn). From 1.21.10 the column acts only on a block the body's box overlaps
     * (entityInside's last argument), which every block here does.
     */
    private void bubbleColumn(int bx, int by, int bz, boolean drag) {
        if (bubbleTop(bx, by + 1, bz)) vy = drag ? Math.max(-0.9, vy - 0.03) : Math.min(1.8, vy + 0.1);
        else {
            vy = drag ? Math.max(-0.3, vy - 0.03) : Math.min(0.7, vy + 0.06);
            fallDistance = 0;
        }
    }

    /** Whether the block at (x, y, z), over a column's block, makes that the top: air, or from 1.21.5 open (see bubbleTopOpen). */
    private boolean bubbleTop(int x, int y, int z) {
        BlockState st = world.get(x, y, z);
        if (st == null || st.is(BlockState.AIR)) return true;
        return rules.bubbleTopOpen && world.fluid(st) == null && world.shape(x, y, z, st, ctx()).isEmpty();
    }

    void makeStuck(double[] mult) {
        fallDistance = 0;
        stuck = mult;
        if (ignoreImpulseFall) tryResetImpulse(); // Player.makeStuckInBlock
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
        if (fallFlying) return 1.0F; // Player.getBlockSpeedFactor
        if (soulSpeed > 0 && onSoulBlock()) return 1.0F; // LivingEntity.getBlockSpeedFactor
        BlockState st = world.get(bx(), by(), bz());
        float f = world.speedFactor(st);
        if (st != null && st.is(BlockState.WATER_OR_BUBBLES)) return f;
        if (f == 1.0F) {
            int[] p = onPos(OFF_MOVEMENT);
            return world.speedFactor(world.get(p[0], p[1], p[2]));
        }
        return f;
    }

    /**
     * Entity.updateSwimming, after the fluid checks: a swim goes on while sprinting in water; it starts sprinting with
     * the eyes under water and water in the feet's block (1.17+; 1.16.5 doesn't look at the feet's block).
     */
    void updateSwimming() {
        swimming = swimming ? sprinting && inWater
                : sprinting && underWater && ("water".equals(world.fluid(world.get(bx(), by(), bz()))) || placedAt(bx(), by(), bz()));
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
        // fire: water puts it out, else it burns down a tick; lava sets 15 s (Entity.baseTick, lavaHurt)
        if (inWater) fireTicks = 0;
        else if (fireTicks > 0) fireTicks--;
        if (inLava) fireTicks = Math.max(fireTicks, 300);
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
        float h = waterHeight(bx(), ey, bz());
        return h > 0 && (float) ey + h > eye;
    }

    private static final double[] NO_FLUID = {0, 0};

    /** Whether any block that fluidHeight looks at holds a fluid. */
    private boolean anyFluid(Box bb) {
        if (placedWater != null && placedIn(bb)) return true;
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
                    float h = placedWater != null && kind.equals("water") ? waterHeight(ix, iy, iz) : world.fluidHeight(ix, iy, iz, kind);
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

    // --- a water bucket's water (BucketItem) ---

    /** Whether block (x, y, z) is the water placed with a bucket. */
    private boolean placedAt(int x, int y, int z) {
        int[] c = placedWater;
        return c != null && c[0] == x && c[1] == y && c[2] == z;
    }

    /** Whether the placed water's block is among the blocks box b's fluid checks look at. */
    private boolean placedIn(Box b) {
        int[] c = placedWater;
        return c != null && c[0] >= Mth.floor(b.x0()) && c[0] < Mth.ceil(b.x1()) && c[1] >= Mth.floor(b.y0())
                && c[1] < Mth.ceil(b.y1()) && c[2] >= Mth.floor(b.z0()) && c[2] < Mth.ceil(b.z1());
    }

    /** World.fluidHeight for water, with the placed water: a source, 8/9 high, or 1 under water. */
    private float waterHeight(int x, int y, int z) {
        if (placedAt(x, y, z)) return "water".equals(world.fluid(world.get(x, y + 1, z))) ? 1.0F : 8.0F / 9.0F;
        float h = world.fluidHeight(x, y, z, "water");
        // a world source right under the placed water counts it as water above
        if (h > 0 && h < 1 && placedAt(x, y + 1, z)) return 1.0F;
        return h;
    }

    /** How far a bucket reaches from the eye: Item.getPlayerPOVHitResult's 5, from 1.20.5 the block interaction range. */
    public double useReach() {
        if (!Double.isNaN(useReach)) return useReach;
        return rules.useReachAttribute && !creative ? 4.5 : 5.0;
    }

    /**
     * A bucket's use, on the client before the tick (BucketItem.use, emptyContents): the ray from the eye along the
     * aim, {@link #useReach()} long. A water bucket's must hit the top of a full block (not one that takes water in)
     * with air above, where the water goes, and the bucket is empty (in creative it stays full). An empty bucket's must
     * reach the placed water before any block: the water is gone and the bucket full. Otherwise the use does nothing
     * (failedUses). Other items: nothing here.
     */
    private void bucket(int slot) {
        Hotbar.Stack st = hotbar.get(slot);
        if (st == null || (st.kind() != Hotbar.Kind.WATER_BUCKET && st.kind() != Hotbar.Kind.BUCKET)) return;
        // Item.getPlayerPOVHitResult's look, in floats
        float f2 = cos(-yaw * Mth.DEG - (float) Math.PI), f3 = sin(-yaw * Mth.DEG - (float) Math.PI);
        float f4 = -cos(-pitch * Mth.DEG), f5 = sin(-pitch * Mth.DEG);
        double reach = useReach();
        double ax = x, ay = y + (double) pose.eye, az = z;
        double bx = ax + (double) (f3 * f4) * reach, by = ay + (double) f5 * reach, bz = az + (double) (f2 * f4) * reach;
        World.Boxes boxes = scratch();
        world.blockBoxes(WindCharge.region(ax, ay, az, bx, by, bz), ctx(), boxes);
        double[] hit = new double[6];
        boolean any = WindCharge.clip(boxes, ax, ay, az, bx, by, bz, hit);
        if (st.kind() == Hotbar.Kind.BUCKET) {
            int[] c = placedWater;
            double t = c == null ? -1 : enter(ax, ay, az, bx, by, bz, c[0], c[1], c[2], c[0] + 1, c[1] + 8.0 / 9.0, c[2] + 1);
            double block = any ? (hit[0] - ax) * (bx - ax) + (hit[1] - ay) * (by - ay) + (hit[2] - az) * (bz - az) : Double.MAX_VALUE;
            double len2 = (bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az);
            if (t < 0 || t * len2 > block) {
                failedUses++;
                return;
            }
            placedWater = null;
            hotbar = hotbar.with(slot, Hotbar.parse("water_bucket"));
            return;
        }
        // the top face of a full block, which doesn't take water in, with air above
        if (!any || hit[4] <= 0.5) {
            failedUses++;
            return;
        }
        int hx = Mth.floor(hit[0] - hit[3] * 1e-7), hy = Mth.floor(hit[1] - 1e-7), hz = Mth.floor(hit[2] - hit[5] * 1e-7);
        BlockState on = world.get(hx, hy, hz);
        java.util.List<Box> shape = on == null ? java.util.List.of() : world.shape(hx, hy, hz, on, ctx());
        BlockState above = world.get(hx, hy + 1, hz);
        boolean full = shape.size() == 1 && shape.get(0).equals(Box.FULL);
        if (!full || on.prop("waterlogged", null) != null || world.fluid(on) != null
                || (above != null && !above.name.endsWith("air"))) {
            failedUses++;
            return;
        }
        placedWater = new int[]{hx, hy + 1, hz};
        if (!creative) hotbar = hotbar.with(slot, Hotbar.parse("bucket"));
    }

    /** Where the segment a to b enters the box (0 to 1 along it), or -1 if it misses (a start inside counts as 0). */
    private static double enter(double ax, double ay, double az, double bx, double by, double bz,
                                double x0, double y0, double z0, double x1, double y1, double z1) {
        double lo = 0, hi = 1;
        double[] a = {ax, ay, az}, d = {bx - ax, by - ay, bz - az}, mn = {x0, y0, z0}, mx = {x1, y1, z1};
        for (int k = 0; k < 3; k++) {
            if (Math.abs(d[k]) < 1e-12) {
                if (a[k] < mn[k] || a[k] > mx[k]) return -1;
                continue;
            }
            double t0 = (mn[k] - a[k]) / d[k], t1 = (mx[k] - a[k]) / d[k];
            if (t0 > t1) {
                double tmp = t0;
                t0 = t1;
                t1 = tmp;
            }
            lo = Math.max(lo, t0);
            hi = Math.min(hi, t1);
            if (lo > hi) return -1;
        }
        return lo;
    }

    /**
     * A teleport from the server (an ender pearl's, ThrownEnderpearl.onHit): to (x, y, z) with no motion (the position
     * packet's fields aren't relative) and no fall distance, and {@code damage} taken.
     */
    public void teleport(double x, double y, double z, int damage) {
        this.x = x;
        this.y = y;
        this.z = z;
        vx = vy = vz = 0;
        fallDistance = 0;
        onGround = false;
        totalFallDamage += damage;
    }
}
