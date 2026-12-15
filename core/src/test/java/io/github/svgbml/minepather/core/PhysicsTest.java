package io.github.svgbml.minepather.core;

import io.github.svgbml.minepather.core.physics.Hotbar;
import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.MoveRules;
import io.github.svgbml.minepather.core.physics.Mth;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.Blocks;
import io.github.svgbml.minepather.core.world.Ctx;
import io.github.svgbml.minepather.core.world.World;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Known vanilla numbers (minecraft.wiki, parkour community). */
class PhysicsTest {

    static World flat() {
        return new World().fill(-5, -1, -5, 5, -1, 400, "stone");
    }

    static double run(PlayerSim p, Inputs in, int ticks) {
        double prevZ = p.z;
        for (int i = 0; i < ticks; i++) {
            prevZ = p.z;
            p.tick(in);
        }
        return (p.z - prevZ) * 20; // last tick's speed in m/s
    }

    @Test
    void jumpHeightsPerTick() {
        PlayerSim p = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
        double[] expected = {0.41999998688698, 0.7531999805212, 1.00133597911214, 1.16610926093821,
                1.24918707874468, 1.25220334025373, 1.17675927506424, 1.02442408821369,
                0.79673560066871, 0.49520087700592, 0.1212968405392, 0.0};
        for (int i = 0; i < expected.length; i++) {
            p.tick(Inputs.none(0).withJump(i == 0));
            assertEquals(expected[i], p.y, 1e-9, "tick " + (i + 1));
        }
    }

    @Test
    void groundSpeeds() {
        assertEquals(4.317, run(new PlayerSim(flat(), 0.5, 0, 0.5, 0), Inputs.walk(0), 100), 0.001);
        assertEquals(5.612, run(new PlayerSim(flat(), 0.5, 0, 0.5, 0), Inputs.sprint(0), 100), 0.001);
        assertEquals(1.295, run(new PlayerSim(flat(), 0.5, 0, 0.5, 0), Inputs.walk(0).withSneak(true), 100), 0.001);
    }

    /**
     * LocalPlayer.aiStep (1.16.5, 1.20.1, 1.21.5, 1.21.11): a sprint starts only with more than 6 food
     * (hasEnoughFoodToStartSprinting, {@code foodLevel > 6.0F}), so at 6 the sprint key walks.
     */
    @Test
    void noSprintAtSixFood() {
        PlayerSim hungry = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
        hungry.food = 6;
        assertEquals(4.317, run(hungry, Inputs.sprint(0), 100), 0.001);
        assertFalse(hungry.sprinting);
        PlayerSim fed = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
        fed.food = 7;
        assertEquals(5.612, run(fed, Inputs.sprint(0), 100), 0.001);
        assertTrue(fed.sprinting);
    }

    /** The same test stops a sprint already running (1.20.1 LocalPlayer.aiStep: {@code !hasEnoughFood}). */
    @Test
    void sprintStopsWhenFoodDrops() {
        PlayerSim p = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
        run(p, Inputs.sprint(0), 40);
        assertTrue(p.sprinting);
        p.food = 6;
        p.tick(Inputs.sprint(0));
        assertFalse(p.sprinting);
        assertEquals(4.317, run(p, Inputs.sprint(0), 60), 0.001);
        assertEquals(6, p.copy().food); // copied with the player
    }

    /** Water 3 deep over a stone floor, or {@code deep} blocks deep, along z. */
    static World pool(int deep) {
        return new World().fill(-3, -1, -5, 3, -1, 400, "stone").fill(-3, 0, -5, 3, deep - 1, 400, "water");
    }

    /** Ticks p, then its speed along z in blocks a tick over the last tick. */
    static double perTick(PlayerSim p, Inputs in, int ticks) {
        return run(p, in, ticks) / 20;
    }

    /**
     * Depth Strider (1.20.1 LivingEntity.travel): on the floor level 3 takes the water's drag to 0.54600006F (the
     * ground's) and the push to the speed attribute, so walking in water is walking on land, 0.2159 a tick. Without
     * it 0.098 (drag 0.8F, push 0.02F).
     */
    @Test
    void depthStriderThreeWalksTheFloor() {
        PlayerSim p = new PlayerSim(pool(3), 0.5, 0, 0.5, 0);
        p.depthStrider = 3;
        assertEquals(0.2159, perTick(p, Inputs.walk(0), 200), 1e-4);
        assertTrue(p.onGround && p.inWater);
        assertEquals(0.098, perTick(new PlayerSim(pool(3), 0.5, 0, 0.5, 0), Inputs.walk(0), 200), 1e-4);
        PlayerSim four = new PlayerSim(pool(3), 0.5, 0, 0.5, 0);
        four.depthStrider = 4; // min(level, 3)
        assertEquals(0.2159, perTick(four, Inputs.walk(0), 200), 1e-4);
    }

    /** Off the floor the level counts half (1.20.1 LivingEntity.travel): drag 0.673, push 0.06, so 0.1798 a tick. */
    @Test
    void depthStriderHalvedAfloat() {
        PlayerSim p = new PlayerSim(pool(40), 0.5, 30, 0.5, 0);
        p.depthStrider = 3;
        float f7 = 1.5F, drag = 0.8F + (0.54600006F - 0.8F) * f7 / 3.0F, push = 0.02F + (0.1F - 0.02F) * f7 / 3.0F;
        assertEquals(push * 0.98 / (1 - drag), perTick(p, Inputs.walk(0), 300), 1e-6);
        assertFalse(p.onGround);
    }

    /** Dolphin's Grace (1.16.5, 1.20.1, 1.21.11): the water's drag is 0.96F, so swimming settles at 0.49 a tick. */
    @Test
    void dolphinsGraceSwimsFast() {
        PlayerSim p = new PlayerSim(pool(40), 0.5, 30, 0.5, 0);
        p.dolphinsGrace = true;
        assertEquals(0.49, perTick(p, Inputs.walk(0), 400), 1e-4);
    }

    /**
     * Sprint swimming (1.16.5, 1.20.1, 1.21.11 Entity.updateSwimming, Player.travel): a sprint started under water
     * swims, in the 0.6-high pose, with the water's drag 0.9F on a push of 0.02F, so 0.196 a tick. Looking level, the
     * swim pulls vy 6% a tick towards 0: no sinking.
     */
    @Test
    void sprintSwimSpeed() {
        PlayerSim p = new PlayerSim(pool(40), 0.5, 30, 0.5, 0);
        assertEquals(0.196, perTick(p, Inputs.sprint(0), 300), 1e-4);
        assertTrue(p.swimming);
        assertEquals(PlayerSim.Pose.SWIMMING, p.pose);
        assertEquals(0.6, p.bb().y1() - p.bb().y0(), 1e-6);
        assertEquals(30, p.y, 1e-9); // the sprint starts in the first tick: no gravity, and nothing to pull
        assertTrue(p.copy().swimming);
    }

    /** Out of the water the swim ends (updateSwimming: sprinting and in water), and the player stands up again. */
    @Test
    void swimmingStopsOnLeavingWater() {
        World w = new World().fill(-3, -1, -5, 3, -1, 40, "stone").fill(-3, 0, -5, 3, 1, 10, "water");
        PlayerSim p = new PlayerSim(w, 0.5, 0, 0.5, 0);
        boolean swam = false;
        for (int t = 0; t < 100 && p.z < 11.5; t++) {
            p.tick(Inputs.sprint(0));
            swam |= p.swimming;
        }
        assertTrue(swam);
        assertTrue(p.z >= 11.5, "z " + p.z);
        run(p, Inputs.sprint(0), 3);
        assertFalse(p.inWater);
        assertFalse(p.swimming);
        assertEquals(PlayerSim.Pose.STANDING, p.pose);
        assertTrue(p.onGround);
    }

    /**
     * Crawling (Player.updatePlayerPose, the same in 1.16.5, 1.20.1, 1.21.11): under closed trapdoors one block over
     * the floor neither standing nor crouching fits, so the pose is SWIMMING, and out of water that moves slowly
     * (isMovingSlowly): a walk at 0.3, 1.295 m/s. No sprint starts at that impulse. Out from under them, it stands.
     */
    @Test
    void crawlUnderATrapdoor() {
        World w = flat().fill(-1, 1, 2, 1, 1, 8, "oak_trapdoor[half=bottom,open=false]");
        PlayerSim p = new PlayerSim(w, 0.5, 0, 2.5, 0);
        assertEquals(PlayerSim.Pose.SWIMMING, p.pose);
        assertEquals(1.295, run(p, Inputs.walk(0), 60), 1e-3);
        assertEquals(PlayerSim.Pose.SWIMMING, p.pose);
        assertTrue(p.z < 8.7, "still under them at z " + p.z);
        PlayerSim sprint = new PlayerSim(w, 0.5, 0, 2.5, 0);
        assertEquals(1.295, run(sprint, Inputs.sprint(0), 60), 1e-3);
        assertFalse(sprint.sprinting);
        run(p, Inputs.walk(0), 60);
        assertTrue(p.z > 9.3, "out at z " + p.z);
        assertEquals(PlayerSim.Pose.STANDING, p.pose);
        assertEquals(1.8, p.bb().y1() - p.bb().y0(), 1e-6);
    }

    /** A player made where only some poses fit starts in the first that does: standing, crouching, swimming. */
    @Test
    void startsCrawlingWhenOnlyCrawlFits() {
        World w = flat().set(0, 1, 0, "stone").set(2, 1, 0, "stone_slab[type=top]");
        assertEquals(PlayerSim.Pose.SWIMMING, new PlayerSim(w, 0.5, 0, 0.5, 0).pose);
        assertEquals(PlayerSim.Pose.CROUCHING, new PlayerSim(w, 2.5, 0, 0.5, 0).pose);
        assertEquals(PlayerSim.Pose.STANDING, new PlayerSim(w, 6.5, 0, 0.5, 0).pose);
        PlayerSim crawl = new PlayerSim(w, 0.5, 0, 0.5, 0);
        assertTrue(crawl.onGround);
        assertEquals(0.6, crawl.bb().y1() - crawl.bb().y0(), 1e-6);
    }

    /**
     * Leather boots in powder snow (1.20.1 LivingEntity.handleRelativeFrictionAndCalculateMovement): with the feet in
     * it and jump held, vy is 0.2 after the move, as on a ladder. Gravity and drag leave (0.2 - 0.08) * 0.98, and
     * powder snow's stuck factor (PowderSnowBlock.entityInside, 1.5 up) makes the next move 0.1764 a tick. At the top
     * the column is a floor (collision: boots, above it, not sneaking).
     */
    @Test
    void leatherBootsClimbPowderSnow() {
        World w = flat().fill(0, 0, 0, 0, 4, 0, "powder_snow");
        PlayerSim p = new PlayerSim(w, 0.5, 0, 0.5, 0);
        p.leatherBoots = true;
        double rise = 0;
        for (int t = 0; t < 12; t++) {
            double y0 = p.y;
            p.tick(Inputs.none(0).withJump(true));
            rise = p.y - y0;
        }
        assertEquals((0.2 - 0.08) * (double) 0.98F * 1.5, rise, 1e-9);
        for (int t = 0; t < 40; t++) p.tick(Inputs.none(0).withJump(true));
        assertEquals(5, p.y, 1.3, "on top or jumping off it, at " + p.y);
        for (int t = 0; t < 30; t++) p.tick(Inputs.none(0));
        assertEquals(5, p.y, 1e-9);
        assertTrue(p.onGround);
        PlayerSim bare = new PlayerSim(w, 0.5, 0, 0.5, 0);
        for (int t = 0; t < 40; t++) bare.tick(Inputs.none(0).withJump(true));
        assertTrue(bare.y < 1.5, "without boots no climb, at " + bare.y);
    }

    /** With leather boots powder snow is a floor (PowderSnowBlock.getCollisionShape): a walk on it as on stone; sneaking sinks in. */
    @Test
    void leatherBootsWalkOnPowderSnow() {
        World w = new World().fill(-5, -2, -5, 5, -2, 400, "stone").fill(-5, -1, -5, 5, -1, 400, "powder_snow");
        PlayerSim p = new PlayerSim(w, 0.5, 0, 0.5, 0);
        p.leatherBoots = true;
        assertEquals(4.317, run(p, Inputs.walk(0), 100), 1e-3);
        assertEquals(0, p.y, 1e-9);
        assertTrue(p.onGround);
        run(p, Inputs.walk(0).withSneak(true), 20);
        assertTrue(p.y < -0.5, "sneaking sinks in, at " + p.y);
    }

    /** Without leather boots powder snow holds nobody standing on it: they sink to the floor under it. */
    @Test
    void withoutBootsYouSink() {
        World w = new World().fill(-5, -4, -5, 5, -4, 5, "stone").fill(-5, -3, -5, 5, -1, 5, "powder_snow");
        PlayerSim p = new PlayerSim(w, 0.5, 0, 0.5, 0);
        assertFalse(p.onGround);
        run(p, Inputs.none(0), 200);
        assertEquals(-3, p.y, 1e-9);
        assertEquals(0, p.totalFallDamage);
    }

    /**
     * Sliding down a honey wall (1.20.1 HoneyBlock.doSlideMovement): pressed against its face while falling faster
     * than 0.08, vy is set to -0.05 and the fall distance to 0; gravity and drag make the next move 0.1274 a tick. A
     * 20-block drop beside it lands without damage.
     */
    @Test
    void honeyWallSlideSpeed() {
        World w = flat().fill(0, 0, 1, 0, 19, 1, "honey_block");
        PlayerSim p = new PlayerSim(w, 0.5, 20, 0.5, 0);
        double drop = 0;
        for (int t = 0; t < 40; t++) {
            double y0 = p.y;
            p.tick(Inputs.walk(0));
            drop = y0 - p.y;
        }
        assertEquals((0.05 + 0.08) * (double) 0.98F, drop, 1e-9);
        assertEquals(0, p.fallDistance, 0.2);
        for (int t = 0; t < 200 && !p.onGround; t++) p.tick(Inputs.walk(0));
        assertTrue(p.onGround);
        assertEquals(0, p.y, 1e-9);
        assertEquals(0, p.fallDistance);
        assertEquals(0, p.totalFallDamage);
    }

    /** The swimming box is 0.6 high: under water it passes a gap one block high that a walk can't. */
    @Test
    void swimPassesAOneHighGap() {
        World w = new World().fill(-3, -1, -5, 3, -1, 40, "stone").fill(-3, 0, -5, 3, 3, 40, "water")
                .fill(-3, 1, 5, 3, 3, 8, "stone");
        PlayerSim swim = new PlayerSim(w, 0.5, 0, 0.5, 0);
        run(swim, Inputs.sprint(0), 100);
        assertTrue(swim.z > 10, "swam to z " + swim.z);
        PlayerSim walk = new PlayerSim(w, 0.5, 0, 0.5, 0);
        run(walk, Inputs.walk(0), 100);
        assertTrue(walk.z < 5, "walked to z " + walk.z);
    }

    /**
     * Soul Speed (1.20.1 LivingEntity.getBlockSpeedFactor, tryAddSoulSpeed): on soul sand the speed factor is 1 and
     * the speed attribute gets 0.03F * (1 + level * 0.35F), 0.1615 at level 3: walking 0.349 a tick, sprinting 0.453.
     * Without it soul sand's 0.4 factor holds you back.
     */
    @Test
    void soulSpeedThreeOnSoulSand() {
        World sand = new World().fill(-3, -1, -5, 3, -1, 400, "soul_sand");
        double y = 0.875;
        PlayerSim walk = new PlayerSim(sand, 0.5, y, 0.5, 0);
        walk.soulSpeed = 3;
        assertEquals(0.349, perTick(walk, Inputs.walk(0), 100), 1e-3);
        PlayerSim sprint = new PlayerSim(sand, 0.5, y, 0.5, 0);
        sprint.soulSpeed = 3;
        assertEquals(0.453, perTick(sprint, Inputs.sprint(0), 100), 1e-3);
        assertTrue(perTick(new PlayerSim(sand, 0.5, y, 0.5, 0), Inputs.sprint(0), 100) < 0.2);
        PlayerSim stone = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
        stone.soulSpeed = 3; // only on soul sand or soul soil
        assertEquals(5.612, run(stone, Inputs.sprint(0), 100), 0.001);
    }

    /** Swift Sneak (1.19 to 1.20.6 LocalPlayer.aiStep): the sneak factor is 0.3F + level * 0.15F, 3.238 m/s at III. */
    @Test
    void swiftSneakThreeCrouches() {
        double[] speeds = {1.295, 1.943, 2.590, 3.238};
        for (int level = 0; level <= 3; level++) {
            PlayerSim p = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
            p.swiftSneak = level;
            assertEquals(speeds[level], run(p, Inputs.walk(0).withSneak(true), 100), 0.001, "level " + level);
        }
    }

    /**
     * Lava sets 15 s of fire (Entity.lavaHurt: setSecondsOnFire(15), 300 ticks) each tick in it, the fire burns down a
     * tick at a time (Entity.baseTick) and water puts it out (updateInWaterStateAndDoFluidPushing: clearFire).
     */
    @Test
    void lavaSetsFifteenSecondsOfFire() {
        World w = flat().fill(-2, 0, -2, 2, 0, 2, "lava").fill(-2, 0, 6, 2, 1, 8, "water");
        PlayerSim p = new PlayerSim(w, 0.5, 1.5, 0.5, 0);
        for (int t = 0; t < 40 && !p.inLava; t++) p.tick(Inputs.none(0));
        assertTrue(p.inLava);
        assertEquals(300, p.fireTicks);
        PlayerSim q = new PlayerSim(w, 0.5, 2, 4.5, 0); // on fire on dry ground: down a tick at a time
        q.fireTicks = 300;
        q.tick(Inputs.none(0));
        assertEquals(299, q.fireTicks);
        PlayerSim r = new PlayerSim(w, 0.5, 0, 7.5, 0); // in water: out
        r.fireTicks = 300;
        r.tick(Inputs.none(0));
        assertEquals(0, r.fireTicks);
        PlayerSim f = new PlayerSim(flat().set(0, 0, 1, "fire"), 0.5, 0, 0.5, 0); // fire: 8 s
        for (int t = 0; t < 20 && f.fireTicks == 0; t++) f.tick(Inputs.walk(0));
        assertEquals(160, f.fireTicks);
    }

    /**
     * Fire Resistance keeps lava from hurting (LivingEntity.hurt: no is_fire damage) while it lasts, counted down a
     * tick at a time: running out on the tick the body is first in lava, it counts as a hazard; a tick later, not.
     */
    @Test
    void fireResistanceEndingOneTickBeforeLava() {
        World w = flat().fill(-2, 0, -2, 2, 0, 2, "lava");
        PlayerSim probe = new PlayerSim(w, 0.5, 1.5, 0.5, 0);
        int first = 0;
        while (!probe.inLava) {
            probe.tick(Inputs.none(0));
            first++;
        }
        for (int ticks : new int[]{first, first + 1}) {
            PlayerSim p = new PlayerSim(w, 0.5, 1.5, 0.5, 0);
            p.fireResistance = true;
            p.fireResistanceTicks = ticks;
            for (int t = 0; t < first; t++) p.tick(Inputs.none(0));
            assertTrue(p.inLava);
            assertEquals(ticks == first, p.hazard, "fire resistance for " + ticks + " ticks, lava on tick " + first);
            assertEquals(ticks == first, !p.fireResistance);
        }
    }

    @Test
    void sprintJumpAverage() {
        PlayerSim p = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
        run(p, Inputs.sprint(0).withJump(true), 100);
        double z0 = p.z;
        run(p, Inputs.sprint(0).withJump(true), 300);
        assertEquals(7.127, (p.z - z0) / 300 * 20, 0.01);
    }

    @Test
    void ladderClimb() {
        World w = flat().fill(0, 0, 1, 0, 20, 1, "stone").fill(0, 0, 0, 0, 20, 0, "ladder[facing=north]");
        PlayerSim p = new PlayerSim(w, 0.5, 0, 0.5, 0);
        double y0 = 0;
        for (int i = 0; i < 60; i++) {
            y0 = p.y;
            p.tick(Inputs.walk(0));
        }
        assertEquals(2.35, (p.y - y0) * 20, 0.01);
    }

    @Test
    void fallDamageAndHazards() {
        PlayerSim p = new PlayerSim(flat(), 0.5, 10, 0.5, 0);
        run(p, Inputs.none(0), 40);
        assertEquals(7, p.lastFallDamage);
        World w = flat().set(0, 0, 2, "cactus");
        PlayerSim q = new PlayerSim(w, 0.5, 0, 0.5, 0);
        run(q, Inputs.walk(0), 20);
        assertTrue(q.hazard);
    }

    /**
     * Feather Falling (1.20.1 ProtectionEnchantment: 3 a level against is_fall; CombatRules.getDamageAfterMagicAbsorb:
     * damage * (1 - clamp(epf, 0, 20) / 25); 1.21.11 the same numbers as data): a 10-block fall does 7 bare, 7 * 0.52
     * = 3.64 with Feather Falling IV, counted as 4. Protection adds 1 a level, capped at 20 with the boots: 0.2.
     */
    @Test
    void featherFallingFourCutsAFall() {
        PlayerSim p = new PlayerSim(flat(), 0.5, 10, 0.5, 0);
        p.featherFalling = 4;
        assertEquals(0.52F, p.fallReduction(), 1e-6);
        run(p, Inputs.none(0), 40);
        assertEquals(4, p.lastFallDamage);
        PlayerSim q = new PlayerSim(flat(), 0.5, 10, 0.5, 0);
        q.featherFalling = 4;
        q.protection = 16;
        assertEquals(0.2F, q.fallReduction(), 1e-6);
        run(q, Inputs.none(0), 40);
        assertEquals(2, q.lastFallDamage); // 7 * 0.2 = 1.4
        assertEquals(1.0F, new PlayerSim(flat(), 0.5, 10, 0.5, 0).fallReduction());
    }

    /** Drops p straight down for 80 ticks, still. */
    static PlayerSim dropOnto(World w, double from) {
        PlayerSim p = new PlayerSim(w, 0.5, from, 0.5, 0);
        run(p, Inputs.none(0), 80);
        return p;
    }

    /**
     * A bed halves the fall distance before the usual 3 safe blocks come off (BedBlock.fallOn in 1.16.5, 1.20.1 and
     * 1.21.11: super.fallOn with fallDistance * 0.5): a 12-block fall does 3 (the sim said 5, halving fd - 3), 16 blocks 5
     * (it said 7).
     */
    @Test
    void bedHalvesTheFallDistance() {
        World w = flat().set(0, 0, 0, "red_bed[facing=south,part=foot]");
        double top = 0.5625;
        PlayerSim twelve = new PlayerSim(w, 0.5, top + 12, 0.5, 0);
        while (!twelve.onGround) twelve.tick(Inputs.none(0));
        assertEquals((int) Math.ceil(twelve.lastFallDistance * 0.5F - 3.0F), twelve.lastFallDamage);
        run(twelve, Inputs.none(0), 80); // the bounces after it do nothing
        assertEquals(3, twelve.totalFallDamage);
        assertEquals(5, dropOnto(w, top + 16).totalFallDamage);
    }

    /** A bed throws you back up at 0.66 of the landing speed (BedBlock.bounceUp), unless you sneak. */
    @Test
    void bedBounces() {
        World w = flat().set(0, 0, 0, "red_bed[facing=south,part=foot]");
        PlayerSim p = new PlayerSim(w, 0.5, 5.5625, 0.5, 0);
        double vyIn = 0;
        while (!p.onGround) {
            vyIn = p.vy;
            p.tick(Inputs.none(0));
        }
        double high = p.y;
        for (int t = 0; t < 10; t++) {
            p.tick(Inputs.none(0));
            high = Math.max(high, p.y);
        }
        assertTrue(high > 0.5625 + 0.5, "bounced to " + high + " after landing at " + vyIn);
        PlayerSim s = new PlayerSim(w, 0.5, 5.5625, 0.5, 0);
        for (int t = 0; t < 40; t++) s.tick(Inputs.none(0).withSneak(true));
        assertEquals(0.5625, s.y, 1e-9);
    }

    /** Powder snow catches a fall of any height: its fallOn only plays a sound and never deals damage (1.20.1, 1.21.11). */
    @Test
    void powderSnowCatchesAnyFall() {
        PlayerSim p = dropOnto(flat().set(0, 0, 0, "powder_snow"), 30.9);
        assertTrue(p.lastFallDistance > 25, "fell " + p.lastFallDistance);
        assertEquals(0, p.totalFallDamage);
    }

    /**
     * A stalagmite (pointed dripstone, tip up) adds 2 to the fall and doubles the damage (1.20.1
     * PointedDripstoneBlock.fallOn: causeFallDamage(fd + 2.0F, 2.0F)); from 1.21.5 it adds 2.5.
     */
    @Test
    void stalagmiteAddsTwo() {
        World w = flat().set(0, 0, 0, "pointed_dripstone[vertical_direction=up,thickness=tip]");
        PlayerSim p = dropOnto(w, 5);
        float fd = p.lastFallDistance;
        assertEquals((int) Math.ceil((fd + 2.0F - 3.0F) * 2.0F), p.totalFallDamage);
        assertTrue(p.totalFallDamage >= 4, "damage " + p.totalFallDamage); // the same 4 blocks onto stone: 1
        PlayerSim plain = dropOnto(flat().set(0, 0, 0, "stone"), 5);
        assertTrue(plain.totalFallDamage < p.totalFallDamage);
        // a tip pointing down, or a thicker piece, is an ordinary floor
        assertEquals(plain.totalFallDamage, dropOnto(flat().set(0, 0, 0, "pointed_dripstone[vertical_direction=up,thickness=base]"), 5).totalFallDamage);
        io.github.svgbml.minepather.core.physics.MoveRules was = io.github.svgbml.minepather.core.physics.MoveRules.current;
        io.github.svgbml.minepather.core.physics.MoveRules.current = io.github.svgbml.minepather.core.physics.MoveRules.of("1.21.5");
        PlayerSim r;
        try {
            r = dropOnto(w, 5);
        } finally {
            io.github.svgbml.minepather.core.physics.MoveRules.current = was;
        }
        assertEquals((int) Math.floor((r.lastFallDistance + 2.5 + 1.0E-6 - 3.0) * 2.0F), r.totalFallDamage);
    }

    /** A 1x1 glass tube with a bubble column from y = 0 to 9 over soul sand (drag=false) or magma (drag=true). */
    static World column(boolean drag) {
        World w = new World().fill(-1, -1, -1, 1, 9, 1, "glass")
                .set(0, -1, 0, drag ? "magma_block" : "soul_sand");
        return w.fill(0, 0, 0, 0, 9, 0, "bubble_column[drag=" + drag + "]");
    }

    /**
     * Entity.onInsideBubbleColumn (1.16.5, 1.20.1, 1.21.11): each column block the body overlaps lifts vy by 0.06 (to
     * 0.7 at most), before the water's 0.8 drag and its 0.005 pull. From rest at y = 1 the body overlaps blocks 1 and 2
     * (+0.12), from y = 1.2548 three; worked by hand: vy 0.091, 0.1638, 0.27004, and 0.555 once steady (three blocks,
     * capped at 0.7: 0.8 * 0.7 - 0.005). At the top the block with air above it lifts by 0.1 (to 1.8, onAboveBubbleCol):
     * out of the water the body flies to y 11.444, 1.55 over the water's surface, and falls back in.
     */
    @Test
    void soulSandColumnLifts() {
        PlayerSim p = new PlayerSim(column(false), 0.5, 1, 0.5, 0);
        double[] vy = {0.091000001431, 0.163800003660, 0.270040007026, 0.355032010986, 0.423025615167};
        for (int t = 0; t < vy.length; t++) {
            p.tick(Inputs.none(0));
            assertEquals(vy[t], p.vy, 1e-9, "tick " + (t + 1));
        }
        assertEquals(1.879872023102, p.y, 1e-9);
        for (int t = 0; t < 4; t++) p.tick(Inputs.none(0));
        assertEquals(0.555000008345, p.vy, 1e-9); // steady: three blocks
        double high = p.y;
        for (int t = 0; t < 30; t++) {
            p.tick(Inputs.none(0));
            high = Math.max(high, p.y);
        }
        assertEquals(11.444064564974, high, 1e-9);
        assertEquals(0, p.fallDistance, 1e-9); // back in the water
    }

    /** A magma column drags you down: 0.03 a block a tick, to 0.3 at most, so you sink at 0.245 a tick (0.8 * 0.3 + 0.005). */
    @Test
    void magmaColumnPullsDown() {
        PlayerSim p = new PlayerSim(column(true), 0.5, 8, 0.5, 0);
        p.tick(Inputs.none(0));
        assertEquals(-0.053000000715, p.vy, 1e-9); // two blocks: (0 - 0.06) * 0.8 - 0.005
        for (int t = 0; t < 10; t++) p.tick(Inputs.none(0));
        assertEquals(-0.245000003576, p.vy, 1e-9);
        double y = p.y;
        for (int t = 0; t < 10; t++) p.tick(Inputs.none(0).withJump(true)); // swimming up doesn't help
        assertTrue(p.y < y - 1, "y " + p.y + " from " + y);
    }

    /**
     * BubbleColumnBlock.entityInside: only the top block, with air above it, launches (onAboveBubbleCol). Under a
     * glass lid the top block is inside too: the body rises no faster than 0.555 and never leaves the water.
     */
    @Test
    void columnUnderGlassIsInsideNotAbove() {
        World w = column(false).set(0, 10, 0, "glass");
        PlayerSim p = new PlayerSim(w, 0.5, 1, 0.5, 0);
        double fastest = 0;
        for (int t = 0; t < 40; t++) {
            p.tick(Inputs.none(0));
            fastest = Math.max(fastest, p.vy);
        }
        assertTrue(fastest < 0.6, "vy " + fastest);
        assertTrue(p.y <= 10 - 1.8 + 1e-6, "y " + p.y); // under the lid
        assertTrue(p.inWater);
    }

    @Test
    void slowFallingLandsWithoutDamage() {
        PlayerSim p = new PlayerSim(flat(), 0.5, 30, 0.5, 0);
        p.slowFalling = true;
        for (int i = 0; i < 2000 && !p.onGround; i++) p.tick(Inputs.none(0));
        assertTrue(p.onGround);
        assertEquals(0, p.totalFallDamage);
    }

    @Test
    void slownessStopsYouButNeverTurnsYouRound() {
        for (int level : new int[]{7, 10, 256}) {
            PlayerSim p = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
            p.slowness = level;
            run(p, Inputs.walk(0), 20);
            assertEquals(0.5, p.z, 1e-9, "slowness " + level);
        }
    }

    @Test
    void litCampfireHurtsAnyBodyOverItsBlock() {
        // standing on a slab beside the campfire, hanging over its block but not on it
        for (String lit : new String[]{"true", "false"}) {
            World w = flat().set(-1, 0, 0, "stone_slab").set(0, 0, 0, "campfire[lit=" + lit + "]");
            PlayerSim p = new PlayerSim(w, -0.2, 0.5, 0.5, 0);
            run(p, Inputs.none(0), 5);
            assertEquals(0.5, p.y, 1e-9);
            assertEquals(lit.equals("true"), p.hazard, "lit=" + lit);
        }
    }

    @Test
    void underWaterIsOneTickBehindTheEye() {
        World w = flat().fill(-2, 0, -2, 2, 3, 2, "water");
        PlayerSim p = new PlayerSim(w, 0.5, 5, 0.5, 0);
        int eye = -1, under = -1;
        for (int t = 1; t <= 400 && under < 0; t++) {
            p.tick(Inputs.none(0));
            if (eye < 0 && p.eyeInWater) eye = t;
            if (p.underWater) under = t;
        }
        assertTrue(eye > 0);
        assertEquals(eye + 1, under);
    }

    @Test
    void lavaIsNoticedAtTheStartOfTheNextTick() {
        // checkFallDamage looks at water again mid-move, not lava: in lava means where the tick started
        World w = flat().fill(-2, 0, -2, 2, 0, 2, "lava");
        double top = w.fluidHeight(0, 0, 0, "lava");
        PlayerSim p = new PlayerSim(w, 0.5, 1.5, 0.5, 0);
        double before = p.y;
        for (int t = 0; t < 40 && !p.inLava; t++) {
            before = p.y;
            p.tick(Inputs.none(0));
        }
        assertTrue(p.inLava);
        assertTrue(before + 0.001 <= top, "the tick began above the lava, at " + before);
    }

    @Test
    void hangingScaffoldingHasItsBottomForAnyoneAboveItsBase() {
        BlockState st = BlockState.parse("scaffolding[distance=1,bottom=true]");
        assertFalse(Blocks.collision(new World(), 0, 0, 0, st, new Ctx(0.05, false, 0)).isEmpty());
        assertFalse(Blocks.collision(new World(), 0, 0, 0, st, new Ctx(0, false, 0)).isEmpty());
        assertTrue(Blocks.collision(new World(), 0, 0, 0, st, new Ctx(-0.5, false, 0)).isEmpty());
    }

    @Test
    void onlyThePlantRootsArePassable() {
        for (String n : new String[]{"crimson_roots", "warped_roots", "hanging_roots"}) assertTrue(Blocks.noCollision(n), n);
        for (String n : new String[]{"mangrove_roots", "muddy_mangrove_roots"}) assertFalse(Blocks.noCollision(n), n);
    }

    // --- items (Hotbar): food and potions are used up; an item the physics doesn't know does nothing

    /** Holding forward with the use key on slot s, looking level. */
    private static Inputs eatWalking(int s) {
        return Inputs.walk(0).withUse(true).withSlot(s).withPitch(0);
    }

    /**
     * LivingEntity.updateUsingItem (1.20.1): the use starts on the first tick (startUsingItem, from handleKeybinds
     * before the tick), and completes when useItemRemaining, 32 for food, counts down to 0: on the 32nd tick. The
     * movement is an item in use's (×0.2) all the while; the client stays slowed until the server's finish comes.
     */
    @Test
    void eatingSlowsAndRestoresFood() {
        PlayerSim p = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
        p.food = 6;
        p.hotbar = Hotbar.of(null, null, Hotbar.parse("cooked_beef*3"));
        PlayerSim slowed = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
        for (int i = 0; i < 32; i++) {
            assertEquals(6, p.food, "before tick " + (i + 1));
            p.tick(eatWalking(2));
            slowed.tick(Inputs.walk(0).withUse(true));
            assertEquals(slowed.z, p.z, 1e-12, "tick " + (i + 1));
        }
        assertEquals(1.829577778225296, p.z, 1e-12); // as oldUseStillSlows: an item in use's walk
        assertEquals(14, p.food);
        assertEquals(2, p.hotbar.get(2).count());
        assertEquals(-1, p.using);
        assertEquals(2, p.selected);
        assertEquals(0, p.failedUses);
    }

    /** LocalPlayer.releaseUsingItem when the key is up: the use stops, and food gives nothing (useOnRelease is false). */
    @Test
    void lettingGoStopsEating() {
        PlayerSim p = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
        p.food = 6;
        p.hotbar = Hotbar.of(Hotbar.parse("bread"));
        for (int i = 0; i < 20; i++) p.tick(Inputs.use(0, 0, 0));
        assertEquals(0, p.using);
        assertEquals(20, p.usedTicks);
        p.tick(Inputs.aim(0, 0, 0));
        assertEquals(-1, p.using);
        for (int i = 0; i < 20; i++) p.tick(Inputs.none(0));
        assertEquals(6, p.food);
        assertEquals(1, p.hotbar.get(0).count());
    }

    /** LivingEntity.updatingUsingItem: another item in hand stops the use, with nothing given. */
    @Test
    void switchingSlotStopsTheUse() {
        PlayerSim p = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
        p.food = 6;
        p.hotbar = Hotbar.of(Hotbar.parse("bread"), Hotbar.parse("stick"));
        for (int i = 0; i < 31; i++) p.tick(Inputs.use(0, 0, 0));
        p.tick(Inputs.aim(1, 0, 0));
        assertEquals(-1, p.using);
        assertEquals(1, p.selected);
        p.tick(Inputs.use(0, 0, 0)); // back on the bread: it starts over
        assertEquals(1, p.usedTicks);
        assertEquals(6, p.food);
        // a plain tick (no slot) lets go of the use key too
        p.tick(Inputs.none(0));
        assertEquals(-1, p.using);
    }

    /** PotionItem.finishUsingItem: the effect comes on the 32nd tick, after that tick's countdown (tickEffects). */
    @Test
    void drinkingGivesTheEffectAtTheEnd() {
        PlayerSim p = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
        p.hotbar = Hotbar.of(Hotbar.parse("potion:jump_boost:1:1800"));
        for (int i = 0; i < 31; i++) {
            p.tick(Inputs.use(0, 0, 0));
            assertEquals(0, p.jumpBoost);
        }
        p.tick(Inputs.use(0, 0, 0));
        assertEquals(2, p.jumpBoost);
        assertEquals(1800, p.jumpTicks);
        assertNull(p.hotbar.get(0));
        p.tick(Inputs.none(0));
        assertEquals(1799, p.jumpTicks);
    }

    @Test
    void useSpendsTheStack() {
        PlayerSim p = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
        p.food = 4;
        p.hotbar = Hotbar.of(Hotbar.parse("bread*2"));
        for (int i = 0; i < 32; i++) p.tick(Inputs.use(0, 0, 0));
        assertEquals(9, p.food);
        for (int i = 0; i < 32; i++) p.tick(Inputs.use(0, 0, 0));
        assertEquals(14, p.food);
        assertNull(p.hotbar.get(0));
        assertEquals(0, p.failedUses);
        p.tick(Inputs.use(0, 0, 0));
        assertEquals(1, p.failedUses);
        assertEquals(14, p.food);
        // full: the game doesn't start eating (Player.canEat)
        PlayerSim full = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
        full.hotbar = Hotbar.of(Hotbar.parse("bread"));
        full.tick(Inputs.use(0, 0, 0));
        assertEquals(1, full.failedUses);
        assertEquals(-1, full.using);
    }

    /** A sword's or a stick's use does nothing in the game: no slowdown, no button, counted as a failed use. */
    @Test
    void unknownItemDoesNothing() {
        PlayerSim p = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
        p.hotbar = Hotbar.of(Hotbar.parse("stick"));
        PlayerSim plain = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
        for (int i = 0; i < 10; i++) {
            p.tick(Inputs.sprint(0).withUse(true).withSlot(0));
            plain.tick(Inputs.sprint(0));
            assertEquals(plain.z, p.z, 1e-12);
            assertEquals(plain.y, p.y, 1e-12);
        }
        assertEquals(10, p.failedUses);
        assertEquals(Hotbar.Kind.OTHER, p.hotbar.get(0).kind());
        // an empty slot likewise
        PlayerSim empty = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
        empty.tick(Inputs.use(4, 0, 0));
        assertEquals(1, empty.failedUses);
    }

    /** The use key without a slot: as before items, an item in use's slowdown (numbers pinned before the hotbar). */
    @Test
    void oldUseStillSlows() {
        PlayerSim p = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
        p.hotbar = Hotbar.of(Hotbar.parse("bread"));
        for (int i = 0; i < 20; i++) p.tick(Inputs.sprint(0).withUse(true));
        assertEquals(1.311516285955581, p.z, 1e-12);
        assertEquals(0.02357168303357416, p.vz, 1e-12);
        assertFalse(p.sprinting);
        PlayerSim q = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
        for (int i = 0; i < 32; i++) q.tick(Inputs.walk(0).withUse(true));
        assertEquals(1.829577778225296, q.z, 1e-12);
        assertEquals(0.02357181363318988, q.vz, 1e-12);
        assertEquals(0, p.failedUses);
    }

    /** Records compare floats with Float.compare, so the NaN pitch of plain inputs is equal to itself. */
    @Test
    void inputsWithNaNPitchAreEqual() {
        assertEquals(Inputs.walk(0), Inputs.walk(0));
        assertEquals(Inputs.walk(0).hashCode(), Inputs.walk(0).hashCode());
        assertTrue(Float.isNaN(Inputs.walk(0).pitch()));
        assertEquals(-1, Inputs.walk(0).slot());
        assertFalse(Inputs.walk(0).itemTick());
        assertEquals(Inputs.use(3, 10, 90), Inputs.aim(3, 10, 90).withUse(true));
        assertFalse(Inputs.use(3, 10, 90).equals(Inputs.use(3, 10, 89)));
        assertTrue(Inputs.use(0, 0, 0).itemTick());
    }

    // --- elytra flight and fireworks (LivingEntity.travel's fall-flying branch, FireworkRocketEntity.tick) ---

    /**
     * The glide ratio the physics has to give. There are no glides measured in game yet, so this is the Minecraft
     * Wiki's "about 10 to 1", with a wide tolerance; once a recorded glide is in (core/src/test/resources/glides/,
     * GlideTraceTest), this becomes its ratio and the tolerance 2%.
     */
    static final double MEASURED = 10, TOLERANCE = 0.15;
    /** The constant pitch that glides furthest for its drop from rest, found by the sweep in glideRatio. */
    static final int BEST_PITCH = 0;

    /** A long strip of stone along +z, for glides to land on. */
    static World runway() {
        return new World().fill(-5, -1, -5, 5, -1, 1200, "stone");
    }

    /** A player gliding at (x, y, z), looking along yaw and pitch, with an elytra on. */
    static PlayerSim glider(World w, double x, double y, double z, float yaw, float pitch) {
        PlayerSim p = new PlayerSim(w, x, y, z, yaw);
        p.elytra = true;
        p.fallFlying = true;
        p.pose = PlayerSim.Pose.FALL_FLYING;
        p.pitch = pitch;
        p.vy = 0;
        return p;
    }

    static Inputs look(float yaw, float pitch) {
        return Inputs.none(yaw).withPitch(pitch);
    }

    /** Glides at a constant look until it lands (at most {@code max} ticks); returns the ticks taken. */
    static int glideToGround(PlayerSim p, float yaw, float pitch, int max) {
        int t = 0;
        while (t < max && !p.onGround) {
            p.tick(look(yaw, pitch));
            t++;
        }
        return t;
    }

    /** The 1.20.1 fall-flying branch, written out from LivingEntity.travel (javap), five ticks in open air. */
    @Test
    void glideFollowsTheGameCode() {
        PlayerSim p = glider(new World(), 0.5, 200, 0.5, 0, 10);
        p.vy = -0.1;
        p.vz = 0.3;
        double x = 0.5, y = 200, z = 0.5, vx = 0, vy = -0.1, vz = 0.3;
        // getLookAngle: calculateViewVector(xRot, yRot), float sines
        float f = 10 * Mth.DEG, f1 = -0F * Mth.DEG;
        double lx = Mth.sin(f1) * Mth.cos(f), ly = -Mth.sin(f), lz = Mth.cos(f1) * Mth.cos(f);
        for (int t = 1; t <= 5; t++) {
            // LivingEntity.aiStep: motion under 0.003 is zeroed
            if (Math.abs(vx) < 0.003) vx = 0;
            if (Math.abs(vy) < 0.003) vy = 0;
            if (Math.abs(vz) < 0.003) vz = 0;
            double hl = Math.sqrt(lx * lx + lz * lz), hv = Math.sqrt(vx * vx + vz * vz);
            double len = Math.sqrt(lx * lx + ly * ly + lz * lz);
            double lift = Math.cos(f);
            lift = lift * lift * Math.min(1.0, len / 0.4);
            vy += 0.08 * (-1.0 + lift * 0.75);
            if (vy < 0 && hl > 0) {
                double d = vy * -0.1 * lift;
                vx += lx * d / hl;
                vy += d;
                vz += lz * d / hl;
            }
            // a pitch over 0 looks down: no climb
            vx += (lx / hl * hv - vx) * 0.1;
            vz += (lz / hl * hv - vz) * 0.1;
            vx *= 0.99F;
            vy *= 0.98F;
            vz *= 0.99F;
            x += vx;
            y += vy;
            z += vz;
            p.tick(look(0, 10));
            assertEquals(x, p.x, 1e-9, "x, tick " + t);
            assertEquals(y, p.y, 1e-9, "y, tick " + t);
            assertEquals(z, p.z, 1e-9, "z, tick " + t);
            assertEquals(vy, p.vy, 1e-9, "vy, tick " + t);
        }
    }

    /**
     * Distance over drop of a glide at a constant pitch, over 300 ticks once it has settled: started from rest, 300
     * ticks first to reach its steady speed (a glide from rest spends drop on gaining speed, which isn't the ratio).
     */
    static double ratio(int pitch) {
        PlayerSim p = glider(new World(), 0.5, 300, 0.5, 0, pitch);
        for (int t = 0; t < 300; t++) p.tick(look(0, pitch));
        double y0 = p.y, x0 = p.x, z0 = p.z;
        for (int t = 0; t < 300; t++) p.tick(look(0, pitch));
        return Math.hypot(p.x - x0, p.z - z0) / (y0 - p.y);
    }

    @Test
    void glideRatio() {
        int best = -10;
        for (int pitch = -10; pitch <= 20; pitch++) if (ratio(pitch) > ratio(best)) best = pitch;
        assertEquals(BEST_PITCH, best);
        double r = ratio(best);
        System.out.printf("glide ratio %.2f at pitch %d%n", r, best);
        assertEquals(MEASURED, r, MEASURED * TOLERANCE);
    }

    @Test
    void glideStartsOnASecondJumpPress() {
        // jump held from the take-off: no glide
        PlayerSim held = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
        held.elytra = true;
        for (int t = 0; t < 8; t++) {
            held.tick(Inputs.none(0).withJump(true));
            assertFalse(held.fallFlying, "held, tick " + t);
        }
        // let go, then pressed again in the air: a glide, in the glide's pose
        PlayerSim again = secondPress(new PlayerSim(flat(), 0.5, 0, 0.5, 0), true);
        assertTrue(again.fallFlying);
        assertEquals(PlayerSim.Pose.FALL_FLYING, again.pose);
        // not on the ground: a press there jumps
        PlayerSim ground = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
        ground.elytra = true;
        ground.tick(Inputs.none(0));
        ground.tick(Inputs.none(0).withJump(true));
        assertFalse(ground.fallFlying);
        assertTrue(ground.vy > 0);
        // not without an elytra, nor with levitation
        assertFalse(secondPress(new PlayerSim(flat(), 0.5, 0, 0.5, 0), false).fallFlying);
        PlayerSim lev = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
        lev.levitation = 1;
        assertFalse(secondPress(lev, true).fallFlying);
        // nor in water
        World pool = new World().fill(-3, -1, -3, 3, -1, 3, "stone").fill(-3, 0, -3, 3, 4, 3, "water");
        PlayerSim wet = new PlayerSim(pool, 0.5, 1.5, 0.5, 0);
        wet.elytra = true;
        wet.tick(Inputs.none(0));
        wet.tick(Inputs.none(0).withJump(true));
        assertTrue(wet.inWater);
        assertFalse(wet.fallFlying);
    }

    /** A jump, a tick let go, and a new press in the air. */
    static PlayerSim secondPress(PlayerSim p, boolean elytra) {
        p.elytra = elytra;
        p.tick(Inputs.none(0).withJump(true));
        p.tick(Inputs.none(0));
        assertFalse(p.fallFlying);
        p.tick(Inputs.none(0).withJump(true));
        return p;
    }

    @Test
    void landingEndsTheGlide() {
        PlayerSim p = glider(flat(), 0.5, 3, 0.5, 0, 30);
        glideToGround(p, 0, 30, 200);
        assertTrue(p.onGround);
        assertFalse(p.fallFlying);
        assertEquals(PlayerSim.Pose.STANDING, p.pose);
    }

    @Test
    void gentleLandingTakesNoDamage() {
        PlayerSim p = glider(runway(), 0.5, 40, 0.5, 0, 5);
        glideToGround(p, 0, 5, 3000);
        assertTrue(p.onGround, "landed at z " + p.z);
        assertEquals(0, p.lastFallDamage);
        assertEquals(0, p.totalFallDamage);
    }

    @Test
    void steepDiveHurts() {
        PlayerSim p = glider(runway(), 0.5, 40, 0.5, 0, 80);
        glideToGround(p, 0, 80, 3000);
        assertTrue(p.onGround);
        assertTrue(p.lastFallDamage > 0, "damage " + p.lastFallDamage);
    }

    /** Gliding into a wall at 1.5 blocks a tick: flyIntoWall takes (speed lost × 10 − 3). */
    @Test
    void wallHitHurts() {
        World w = new World().fill(-5, -1, -5, 5, -1, 20, "stone").fill(-5, 0, 8, 5, 30, 8, "stone");
        PlayerSim p = glider(w, 0.5, 10, 0.5, 0, 0);
        p.vz = 1.5;
        for (int t = 0; t < 20 && !p.horizontalCollision; t++) {
            double before = Math.hypot(p.vx, p.vz);
            p.tick(look(0, 0));
            if (p.horizontalCollision) {
                double after = Math.hypot(p.vx, p.vz);
                assertEquals((before - after) * 10 - 3, p.wallDamage, 1e-6);
            }
        }
        assertTrue(p.horizontalCollision);
        assertTrue(p.wallDamage > 0);
    }

    @Test
    void rocketBoostsTowardTheLook() {
        PlayerSim a = glider(new World(), 0.5, 100, 0.5, 30, -10);
        a.vz = 0.5;
        a.vy = -0.2;
        PlayerSim b = a.copy();
        a.rocket(1);
        // the boost (FireworkRocketEntity.tick): v += look × 0.1 + (look × 1.5 − v) × 0.5, then the player's tick
        b.yaw = 30;
        b.pitch = -10;
        double[] l = b.look();
        b.vx += l[0] * 0.1 + (l[0] * 1.5 - b.vx) * 0.5;
        b.vy += l[1] * 0.1 + (l[1] * 1.5 - b.vy) * 0.5;
        b.vz += l[2] * 0.1 + (l[2] * 1.5 - b.vz) * 0.5;
        a.tick(look(30, -10));
        b.tick(look(30, -10));
        assertEquals(b.x, a.x, 1e-12);
        assertEquals(b.y, a.y, 1e-12);
        assertEquals(b.z, a.z, 1e-12);
        assertEquals(0, a.rocketTicks);
        // 20 ticks of boost on a level look: close to 1.5 blocks a tick along it
        PlayerSim c = glider(new World(), 0.5, 100, 0.5, 0, 0);
        c.rocket(20);
        for (int t = 0; t < 20; t++) c.tick(look(0, 0));
        assertTrue(c.vz > 1.4, "vz " + c.vz);
    }

    @Test
    void rocketDoesNothingWhileWalking() {
        PlayerSim a = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
        a.elytra = true;
        PlayerSim b = a.copy();
        a.rocket(20);
        assertEquals(0, a.rocketTicks);
        for (int t = 0; t < 10; t++) {
            a.tick(Inputs.walk(0));
            b.tick(Inputs.walk(0));
        }
        assertEquals(b.z, a.z, 0);
        assertEquals(b.vz, a.vz, 0);
    }

    @Test
    void slowFallingGlidesFurther() {
        // already gliding at 0.5 a tick: from rest at a level look, slow falling's sink (0.0025 a tick) is under the
        // 0.003 the game zeroes, and you hover
        PlayerSim plain = glider(runway(), 0.5, 40, 0.5, 0, 10);
        plain.vz = 0.5;
        PlayerSim slow = plain.copy();
        slow.slowFalling = true;
        glideToGround(plain, 0, 10, 20000);
        glideToGround(slow, 0, 10, 20000);
        assertTrue(plain.onGround && slow.onGround);
        assertTrue(slow.z > plain.z + 10, plain.z + " vs " + slow.z);
    }

    /**
     * Slow falling running out mid-glide (Review Focus 4). With slowFallingTicks 40 the effect counts down at the start
     * of each tick (tickEffects), so it acts on ticks 1 to 39: those match a glide with slow falling for good, and from
     * tick 40 on the glide matches one without it, from the same state.
     */
    @Test
    void slowFallingEndsMidGlide() {
        PlayerSim ends = glider(new World(), 0.5, 200, 0.5, 0, 10);
        ends.vz = 0.4;
        ends.slowFalling = true;
        ends.slowFallingTicks = 40;
        PlayerSim always = ends.copy();
        always.slowFallingTicks = -1;
        for (int t = 1; t <= 39; t++) {
            ends.tick(look(0, 10));
            always.tick(look(0, 10));
            assertEquals(always.y, ends.y, 0, "tick " + t);
            assertEquals(always.z, ends.z, 0, "tick " + t);
        }
        PlayerSim never = ends.copy();
        never.slowFalling = false;
        never.slowFallingTicks = -1;
        for (int t = 40; t <= 80; t++) {
            ends.tick(look(0, 10));
            never.tick(look(0, 10));
            always.tick(look(0, 10));
            assertEquals(never.y, ends.y, 0, "tick " + t);
            assertEquals(never.z, ends.z, 0, "tick " + t);
        }
        assertFalse(ends.slowFalling);
        assertTrue(always.y > ends.y);
    }

    /** With no elytra, jump presses in the air change nothing: the positions of the code before elytras. */
    @Test
    void noElytraChangesNothing() {
        double[][] pinned = {
                {0.5, 1.2491870787446813, 1.6844540105562205},
                {0.5, 0.49520087700591187, 2.874071636130236},
                {0.5, 1.0013359791121474, 4.588016434137671},
                {0.5, 1.0244240882136801, 6.164553825145186},
                {0.5, 0.0, 7.78248738678524},
                {0.5, 0.0, 9.323921413216908}};
        PlayerSim p = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
        for (int t = 0; t < 30; t++) {
            boolean j = t == 0 || t == 3 || t == 4 || t == 6 || t == 12 || t == 13 || t == 20;
            p.tick(Inputs.sprint(0).withJump(j));
            assertFalse(p.fallFlying);
            if (t % 5 == 4) {
                double[] e = pinned[t / 5];
                assertEquals(e[0], p.x, 0, "x, tick " + t);
                assertEquals(e[1], p.y, 0, "y, tick " + t);
                assertEquals(e[2], p.z, 0, "z, tick " + t);
            }
        }
    }

    // --- wind charges (1.21 and later) ---

    /** A player standing at (0.5, 0, 0.5) in w with four wind charges in slot 0, on the rules of version. */
    static PlayerSim windPlayer(World w, String version) {
        PlayerSim p = new PlayerSim(w, 0.5, 0, 0.5, 0);
        p.rules = MoveRules.of(version);
        p.hotbar = Hotbar.of(Hotbar.parse("wind_charge*4"));
        return p;
    }

    /** What an explosion of a wind charge 0.25 straight below the feet adds to vy: (1 - 0.25 / 2.4) × 1.22, in the game's floats. */
    static final double FEET_KNOCK = (1 - 0.25 / (double) (1.2F * 2.0F)) * (double) 1.22F;

    /**
     * WindChargeItem.use (1.21.1): a charge from (x, eyeY, z), shootFromRotation at 1.5 with no drag (AbstractWindCharge:
     * inertia 1, no acceleration). Thrown straight down from the eye 1.62 up, it hits the floor on its second tick and
     * explodes 0.25 above the hit (onHitBlock); Explosion.explode knocks the player by (1 - 0.25 / 2.4) × 1.22 straight
     * up: the eye is right above the centre, and every ray of getSeenPercent is clear. From vy 1.015 the apex is 6.08
     * blocks up. Coming down where it went up costs nothing (Player.causeFallDamage: the fall counts from the impact's
     * height).
     */
    @Test
    void windChargeLaunch() {
        PlayerSim p = windPlayer(flat(), "1.21.1");
        p.tick(Inputs.aim(0, 0, 90));
        p.tick(Inputs.use(0, 0, 90));
        assertTrue(p.charge != null, "thrown");
        assertEquals(3, p.hotbar.get(0).count());
        assertEquals(0, p.failedUses);
        double before = p.vy;
        p.tick(Inputs.none(0));
        assertNull(p.charge, "exploded on the floor");
        assertEquals(before + FEET_KNOCK, p.vy, 1e-9);
        double top = p.y;
        for (int i = 0; i < 40; i++) {
            p.tick(Inputs.none(0));
            top = Math.max(top, p.y);
        }
        assertEquals(6.076, top, 1e-3);
        assertTrue(p.onGround);
        assertEquals(0, p.totalFallDamage);
    }

    /** Wind charges came in 1.21 (experimental in 1.20.5 and 1.20.6): on 1.20.1 rules the use does nothing. */
    @Test
    void windChargeOffBefore121() {
        PlayerSim p = windPlayer(flat(), "1.20.1");
        p.tick(Inputs.aim(0, 0, 90));
        p.tick(Inputs.use(0, 0, 90));
        assertEquals(1, p.failedUses);
        assertNull(p.charge);
        assertEquals(4, p.hotbar.get(0).count());
        for (int i = 0; i < 5; i++) p.tick(Inputs.none(0));
        assertTrue(p.onGround);
        assertEquals(0, p.y, 1e-9);
    }

    /** WindChargeItem.use: ItemCooldowns.addCooldown(item, 10). */
    @Test
    void windChargeCooldown() {
        PlayerSim p = windPlayer(flat(), "1.21.1");
        p.tick(Inputs.use(0, 0, 90));
        for (int i = 0; i < 4; i++) p.tick(Inputs.aim(0, 0, 90));
        p.tick(Inputs.use(0, 0, 90)); // 5 ticks after the first
        assertEquals(1, p.failedUses);
        assertEquals(3, p.hotbar.get(0).count());
        for (int i = 0; i < 4; i++) p.tick(Inputs.aim(0, 0, 90));
        p.tick(Inputs.use(0, 0, 90)); // 10 ticks after the first
        assertEquals(1, p.failedUses);
        assertEquals(2, p.hotbar.get(0).count());
    }

    /**
     * Stone to stand on up to z = 0, a ledge 5 up from z = 1 to 3, and past it a pit whose floor is 12 below the
     * stone: a launch, steered on to the ledge, then a walk off its far side.
     */
    static World ledgeAndPit() {
        return new World().fill(-3, -1, -3, 3, -1, 0, "stone").fill(-3, 0, 1, 3, 4, 3, "stone")
                .fill(-3, -13, 4, 3, -13, 20, "stone");
    }

    /**
     * Thrown down, then sprinting forward from the tick after the knock: on to the ledge, along it and off into the
     * pit. Returns the player once it has landed in the pit.
     */
    static PlayerSim launchOverTheLedge(String version) {
        PlayerSim p = windPlayer(ledgeAndPit(), version);
        p.tick(Inputs.aim(0, 0, 90));
        p.tick(Inputs.use(0, 0, 90));
        p.tick(Inputs.none(0));
        boolean onLedge = false;
        for (int i = 0; i < 200 && !(onLedge && p.onGround && p.y < -11); i++) {
            p.tick(Inputs.sprint(0));
            onLedge |= p.onGround && Math.abs(p.y - 5) < 1e-6;
        }
        assertTrue(onLedge, "stood on the ledge");
        assertEquals(-12, p.y, 1e-6);
        return p;
    }

    /**
     * Player.causeFallDamage (1.21.1): after a wind charge's knock (ServerPlayer.onExplosionHit: the impact at the
     * feet, ignoreFallDamageFromCurrentImpulse, 40 ticks of grace) a landing at or above the impact takes nothing and
     * keeps the impulse while the grace lasts; a fall below it counts only from the impact's height: 17 blocks down
     * from the ledge, 12 below the launch, cost ceil(12 - 3) = 9, not the 13 of the 15.9 blocks the fall counts.
     */
    @Test
    void windChargeLandingAboveTheLaunchTakesNoDamage() {
        PlayerSim p = launchOverTheLedge("1.21.1");
        assertEquals(9, p.totalFallDamage);
        assertEquals(9, p.lastFallDamage);
    }

    /**
     * The throw's spread (Projectile.getMovementToShoot: triangle(0, 0.0172275) per axis from 1.19) moves the hit,
     * so the explosion's centre, so the knock tilts: at the four corners the launch lands within 0.6 of the plain one.
     */
    @Test
    void windChargeSpreadMovesTheLaunch() {
        double[] plain = launchAndLand(null);
        double s = 0.0172275;
        for (double[] c : new double[][]{{s, 0, s}, {s, 0, -s}, {-s, 0, s}, {-s, 0, -s}}) {
            double[] at = launchAndLand(c);
            double off = Math.hypot(at[0] - plain[0], at[2] - plain[2]);
            assertTrue(off > 1e-3 && off < 0.6, java.util.Arrays.toString(c) + " moved the landing " + off);
            assertEquals(plain[1], at[1], 1e-9);
        }
    }

    private static double[] launchAndLand(double[] spread) {
        PlayerSim p = windPlayer(flat(), "1.21.1");
        p.throwSpread = spread;
        p.tick(Inputs.aim(0, 0, 90));
        p.tick(Inputs.use(0, 0, 90));
        p.tick(Inputs.none(0));
        p.tick(Inputs.none(0));
        for (int i = 0; i < 60 && !p.onGround; i++) p.tick(Inputs.none(0));
        assertTrue(p.onGround);
        return new double[]{p.x, p.y, p.z};
    }

    // --- riptide ---

    /** A player at (0.5, y, 0.5) facing +z with a trident of Riptide {@code level} in slot 0. */
    static PlayerSim tridentPlayer(World w, double y, int level) {
        PlayerSim p = new PlayerSim(w, 0.5, y, 0.5, 0);
        p.hotbar = Hotbar.of(Hotbar.parse("trident:riptide:" + level));
        return p;
    }

    /** Aims at {@code pitch}, holds the use key {@code hold} ticks, and lets go (an item tick with the key up). */
    static void riptide(PlayerSim p, float pitch, int hold) {
        p.tick(Inputs.aim(0, 0, pitch));
        for (int i = 0; i < hold; i++) p.tick(Inputs.use(0, 0, pitch));
        p.tick(Inputs.aim(0, 0, pitch));
    }

    /**
     * TridentItem.releaseUsing (1.20.1; 1.21.1 the same with the strength from the enchantment's data): the look as a
     * unit vector times 3·(1 + k)/4 in floats, pushed onto the motion; on the ground then move(SELF, 0, 1.2, 0). On
     * stone in the rain, held 10 ticks at pitch -30: the release tick moves 1.2 up plus the pushed motion, and the air
     * drag of that tick follows (0.91 sideways; gravity, then 0.98).
     */
    @Test
    void riptideLaunchSpeed() {
        for (int level : new int[]{3, 1}) {
            World w = flat();
            w.rainFrom(0, 0, 0);
            PlayerSim p = tridentPlayer(w, 0, level);
            p.tick(Inputs.aim(0, 0, -30));
            for (int i = 0; i < 10; i++) p.tick(Inputs.use(0, 0, -30));
            PlayerSim before = p.copy();
            p.tick(Inputs.aim(0, 0, -30));
            float yr = 0 * Mth.DEG, xr = -30 * Mth.DEG;
            float f1 = -Mth.sin(yr) * Mth.cos(xr), f2 = -Mth.sin(xr), f3 = Mth.cos(yr) * Mth.cos(xr);
            float f4 = (float) Math.sqrt(f1 * f1 + f2 * f2 + f3 * f3);
            float f5 = 3.0F * ((1.0F + (float) level) / 4.0F);
            f1 *= f5 / f4;
            f2 *= f5 / f4;
            f3 *= f5 / f4;
            assertEquals(level == 3 ? 3.0 : 1.5, Math.sqrt((double) f1 * f1 + (double) f2 * f2 + (double) f3 * f3), 1e-6);
            assertEquals(before.y + 1.1999999284744263 + before.vy + f2, p.y, 1e-9);
            assertEquals(before.z + f3, p.z, 1e-9);
            assertEquals((before.vy + f2 - 0.08) * (double) 0.98F, p.vy, 1e-9);
            assertEquals(f3 * (double) 0.91F, p.vz, 1e-9);
            assertEquals(PlayerSim.Pose.SPIN, p.pose);
        }
        // in water one deep, it launches too
        World pool = flat().fill(-6, 0, -6, 6, 0, 6, "water");
        PlayerSim q = tridentPlayer(pool, 0, 3);
        for (int i = 0; i < 5; i++) q.tick(Inputs.none(0));
        riptide(q, -30, 10);
        assertTrue(q.y > 1.5 && q.vz > 1, "out of the pool: y " + q.y + ", vz " + q.vz);
    }

    /**
     * TridentItem.use: a riptide trident starts only in water or rain (Entity.isInWaterOrRain: rain at the feet block
     * or at the top of the box); a roof keeps the rain off.
     */
    @Test
    void riptideNeedsWaterOrRain() {
        PlayerSim dry = tridentPlayer(flat(), 0, 3);
        riptide(dry, -30, 10);
        assertEquals(10, dry.failedUses, "every tick of the hold tries again, and fails");
        assertTrue(dry.onGround && dry.y == 0, "stays put");
        World rain = flat();
        rain.rainFrom(0, 0, 0);
        PlayerSim wet = tridentPlayer(rain, 0, 3);
        riptide(wet, -30, 10);
        assertEquals(0, wet.failedUses);
        assertTrue(wet.y > 2, "launched in the rain");
        World roofed = flat().fill(-2, 3, -2, 2, 3, 2, "stone");
        roofed.rainFrom(0, 0, 4);
        PlayerSim under = tridentPlayer(roofed, 0, 3);
        riptide(under, -30, 10);
        assertEquals(10, under.failedUses);
        assertEquals(0, under.y, 1e-9);
        PlayerSim plain = tridentPlayer(rain, 0, 0);
        plain.hotbar = Hotbar.of(Hotbar.parse("trident"));
        riptide(plain, -30, 10);
        assertEquals(0, plain.y, 1e-9, "a plain trident doesn't launch");
    }

    /** TridentItem.releaseUsing: a hold of 9 ticks is too short (getUseDuration - timeLeft >= 10). */
    @Test
    void riptideNeedsTenTicks() {
        World rain = flat();
        rain.rainFrom(0, 0, 0);
        PlayerSim p = tridentPlayer(rain, 0, 3);
        riptide(p, -30, 9);
        assertEquals(0, p.y, 1e-9);
        assertEquals(PlayerSim.Pose.STANDING, p.pose);
        assertEquals(0, p.failedUses);
    }

    /**
     * Player.updatePlayerPose: SPIN_ATTACK (0.6 by 0.6, eye 0.4: Player.POSES and getStandingEyeHeight) for the 20
     * ticks of startAutoSpinAttack(20), the release tick the first; then standing again.
     */
    @Test
    void spinPoseLastsTwentyTicks() {
        World rain = flat();
        rain.rainFrom(0, 0, 0);
        PlayerSim p = tridentPlayer(rain, 0, 3);
        riptide(p, -60, 10);
        int spin = 1;
        assertEquals(0.6, p.bb().y1() - p.bb().y0(), 1e-6);
        while (p.pose == PlayerSim.Pose.SPIN) {
            p.tick(Inputs.none(0));
            if (p.pose == PlayerSim.Pose.SPIN) {
                spin++;
                assertEquals(0.6, p.bb().y1() - p.bb().y0(), 1e-6);
            }
        }
        assertEquals(20, spin);
        assertEquals(PlayerSim.Pose.STANDING, p.pose);
    }

    @Test
    void speedIsReasonable() {
        PlayerSim p = new PlayerSim(flat(), 0.5, 0, 0.5, 0);
        // CPU time of this thread, as the planner's budget counts it with cpuTimeBudget: a busy CI runner that
        // takes the core away for a while doesn't count against the physics
        java.lang.management.ThreadMXBean cpu = java.lang.management.ManagementFactory.getThreadMXBean();
        long t = cpu.getCurrentThreadCpuTime();
        for (int i = 0; i < 20000; i++) {
            if (p.z > 390) p = new PlayerSim(p.world, 0.5, 0, 0.5, 0);
            p.tick(Inputs.sprint(0).withJump(true));
        }
        double perSecond = 20000 / ((cpu.getCurrentThreadCpuTime() - t) / 1e9);
        System.out.printf("physics: %.0f ticks/s%n", perSecond);
        assertTrue(perSecond > 20000);
    }

    // --- water bucket landings (12.6) ---

    /** A player falling from {@code y} over a stone floor (top at 0) with a water bucket in slot 0, on {@code version}. */
    static PlayerSim bucketPlayer(World w, double y, String version) {
        PlayerSim p = new PlayerSim(w, 0.5, y, 0.5, 0);
        p.rules = MoveRules.of(version);
        p.hotbar = Hotbar.of(Hotbar.parse("water_bucket"));
        return p;
    }

    /**
     * The feet's height before each tick of a fall from {@code y} with no keys, up to the landing tick (the last
     * entry is the height before the tick that lands).
     */
    static java.util.List<Double> fall(World w, double y) {
        PlayerSim p = bucketPlayer(w, y, "1.20.1");
        java.util.List<Double> at = new java.util.ArrayList<>();
        while (!p.onGround) {
            at.add(p.y);
            p.tick(Inputs.none(0));
        }
        return at;
    }

    /**
     * A fall with water placed straight down at tick {@code use} (an aim tick before it): its fall damage, or -1 when
     * the use did nothing.
     */
    static int bucketFall(World w, double y, int use) {
        PlayerSim p = bucketPlayer(w, y, "1.20.1");
        for (int t = 0; t < 200 && !(p.onGround && t > use); t++) {
            Inputs in = t == use - 1 ? Inputs.aim(0, 0, 90) : t == use ? Inputs.use(0, 0, 90) : Inputs.none(0);
            p.tick(in);
        }
        return p.failedUses > 0 ? -1 : p.totalFallDamage;
    }

    /**
     * Roadmap 12.6: a 30-block drop onto stone hurts; water placed at the last tick whose eye is in reach (5 on
     * 1.20.1) of the floor's top breaks the fall, the use on the landing tick included (the client places it before
     * the tick's move, and the landing looks for water again); a tick out of reach the use does nothing, and after the
     * landing it comes too late.
     */
    @Test
    void placedWaterBreaksTheFall() {
        World w = new World().fill(-3, -1, -3, 3, -1, 3, "stone");
        java.util.List<Double> at = fall(w, 30);
        int land = at.size() - 1;
        int last = -1;
        for (int t = 0; t <= land; t++) if (at.get(t) + 1.62 <= 5.0) last = t;
        assertTrue(last > 0, "a tick in reach");
        assertTrue(bucketFall(w, 30, -5) > 10, "bare: " + bucketFall(w, 30, -5));
        assertEquals(0, bucketFall(w, 30, last));
        assertEquals(-1, bucketFall(w, 30, 1), "28 blocks up: out of reach");
        assertTrue(bucketFall(w, 30, land + 1) > 10, "after the landing");
        PlayerSim p = bucketPlayer(w, 30, "1.20.1");
        for (int t = 0; t <= last; t++) p.tick(t == last - 1 ? Inputs.aim(0, 0, 90) : t == last ? Inputs.use(0, 0, 90) : Inputs.none(0));
        assertArrayEquals(new int[]{0, 0, 0}, p.placedWater);
        assertEquals(Hotbar.Kind.BUCKET, p.hotbar.get(0).kind());
    }

    /** From 1.20.5 the reach is the 4.5 of the block interaction range: feet 3.2 over the top place on 1.20.1, not on 1.21.1. */
    @Test
    void bucketReachIsShorterFrom1205() {
        World w = new World().fill(-3, -1, -3, 3, -1, 3, "stone");
        PlayerSim old = bucketPlayer(w, 3.2, "1.20.1");
        old.tick(Inputs.use(0, 0, 90));
        assertNotNull(old.placedWater);
        assertEquals(0, old.failedUses);
        PlayerSim now = bucketPlayer(w, 3.2, "1.21.1");
        now.tick(Inputs.use(0, 0, 90));
        assertNull(now.placedWater);
        assertEquals(1, now.failedUses);
        assertEquals(Hotbar.Kind.WATER_BUCKET, now.hotbar.get(0).kind());
    }

    /**
     * Water placed where you stand is water to the physics from the next tick, and the empty bucket aimed at it picks it
     * up: the cell is empty again and the bucket full. Water only goes on top of a full block with air above.
     */
    @Test
    void pickingUpEmptiesTheCell() {
        World w = new World().fill(-3, -1, -3, 3, -1, 3, "stone");
        PlayerSim p = bucketPlayer(w, 0, "1.20.1");
        p.tick(Inputs.none(0));
        p.tick(Inputs.use(0, 0, 90));
        assertArrayEquals(new int[]{0, 0, 0}, p.placedWater);
        p.tick(Inputs.none(0));
        assertTrue(p.inWater);
        p.tick(Inputs.use(0, 0, 90));
        assertNull(p.placedWater);
        assertEquals(Hotbar.Kind.WATER_BUCKET, p.hotbar.get(0).kind());
        assertEquals(0, p.failedUses);
        p.tick(Inputs.none(0));
        assertFalse(p.inWater);
        PlayerSim slab = bucketPlayer(new World().fill(-3, -1, -3, 3, -1, 3, "stone_slab"), 0, "1.20.1");
        slab.tick(Inputs.none(0));
        slab.tick(Inputs.use(0, 0, 90));
        assertNull(slab.placedWater, "not on a slab");
        assertEquals(1, slab.failedUses);
    }

    // --- ender pearls (12.7) ---

    /** A thrower standing on stone at (0.5, 64, 0.5) facing +z on {@code version}, four pearls in slot 0, in world w. */
    static PlayerSim pearlThrower(World w, String version) {
        w.fill(-2, 63, -2, 2, 63, 2, "stone");
        PlayerSim p = new PlayerSim(w, 0.5, 64, 0.5, 0);
        p.rules = MoveRules.of(version);
        p.hotbar = Hotbar.of(Hotbar.parse("ender_pearl*4"));
        p.tick(Inputs.none(0));
        return p;
    }

    /**
     * Roadmap 12.7: a pearl thrown at pitch -20 onto a wall 20 out, on 1.20.1: from the eye less 0.1, along the look
     * times 1.5; each tick it moves, then its motion is dragged by 0.99F and loses 0.03F of height. The
     * teleport goes to where it was before the tick that hits, short of the wall.
     */
    @Test
    void pearlFlight() {
        World w = new World().fill(-5, 50, 20, 5, 80, 20, "stone");
        PlayerSim p = pearlThrower(w, "1.20.1");
        java.util.List<double[]> track = new java.util.ArrayList<>();
        double[] f = io.github.svgbml.minepather.core.physics.Pearl.flight(w, p.rules, p, 0, -20, null, 200, track);
        assertNotNull(f);
        float f0 = -Mth.sin(0 * Mth.DEG) * Mth.cos(-20 * Mth.DEG), f1 = -Mth.sin(-20 * Mth.DEG), f2 = Mth.cos(0 * Mth.DEG) * Mth.cos(-20 * Mth.DEG);
        double len = Math.sqrt((double) f0 * f0 + (double) f1 * f1 + (double) f2 * f2);
        double x = p.x, y = p.y + 1.62F - (double) 0.1F, z = p.z;
        double vx = f0 / len * 1.5, vy = f1 / len * 1.5, vz = f2 / len * 1.5;
        for (int t = 0; t < 5; t++) {
            x += vx;
            y += vy;
            z += vz;
            vx *= (double) 0.99F;
            vy = vy * (double) 0.99F - (double) 0.03F;
            vz *= (double) 0.99F;
            assertEquals(x, track.get(t)[0], 1e-12, "x " + t);
            assertEquals(y, track.get(t)[1], 1e-12, "y " + t);
            assertEquals(z, track.get(t)[2], 1e-12, "z " + t);
        }
        double[] last = track.get(track.size() - 1);
        assertEquals(last[0], f[0]);
        assertEquals(last[1], f[1]);
        assertEquals(last[2], f[2]);
        assertEquals(track.size() + 1, (int) f[3], "the hitting tick");
        assertTrue(f[2] < 19.5, "short of the wall: " + f[2]);
    }

    /** From 1.21.2 the projectile moves first and the teleport goes to the hit point itself, on the wall's face. */
    @Test
    void pearlLandsAtTheHitFrom1212() {
        World w = new World().fill(-5, 50, 20, 5, 80, 20, "stone");
        PlayerSim p = pearlThrower(w, "1.21.4");
        double[] f = io.github.svgbml.minepather.core.physics.Pearl.flight(w, p.rules, p, 0, -20, null, 200, null);
        assertNotNull(f);
        assertEquals(20.0, f[2], 1e-9);
        PlayerSim old = pearlThrower(w, "1.21.1");
        double[] g = io.github.svgbml.minepather.core.physics.Pearl.flight(w, old.rules, old, 0, -20, null, 200, null);
        assertTrue(g[2] < 19.5, "1.21.1 short: " + g[2]);
    }

    /** In water a pearl's motion is dragged by 0.8 a tick instead of 0.99. */
    @Test
    void pearlSlowsInWater() {
        World w = new World().fill(-5, 60, -5, 5, 70, 40, "water");
        PlayerSim p = pearlThrower(w, "1.20.1");
        java.util.List<double[]> track = new java.util.ArrayList<>();
        io.github.svgbml.minepather.core.physics.Pearl.flight(w, p.rules, p, 0, 0, null, 3, track);
        assertEquals(p.z + 1.5 * (1 + 0.8 + 0.64), track.get(2)[2], 1e-5);
        World dry = new World();
        PlayerSim q = pearlThrower(dry, "1.20.1");
        track.clear();
        io.github.svgbml.minepather.core.physics.Pearl.flight(dry, q.rules, q, 0, 0, null, 3, track);
        assertEquals(q.z + 1.5 * (1 + 0.99 + 0.9801), track.get(2)[2], 1e-5);
    }
}
