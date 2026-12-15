package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Pose;

/** The client player read into the core physics (split out of Driver). */
final class PlayerState {
    private PlayerState() {}

    /** The player as the physics sees them, in the snapshot's world: position, motion, pose, effects, food and armour. */
    static PlayerSim toSim(Snapshot snap, LocalPlayer p) {
        return toSim(snap.world, p);
    }

    /** The same, in any copy of the world. */
    static PlayerSim toSim(io.github.svgbml.minepather.core.world.World world, LocalPlayer p) {
        PlayerSim s = new PlayerSim(world, p.getX(), p.getY(), p.getZ(), Compat.yaw(p));
        s.vx = p.getDeltaMovement().x;
        s.vy = p.getDeltaMovement().y;
        s.vz = p.getDeltaMovement().z;
        s.onGround = Compat.onGround(p);
        s.sprinting = p.isSprinting();
        s.airSprint = s.sprinting; // what old versions read for air acceleration next tick
        s.swimming = p.isSwimming();
        s.fallDistance = (float) p.fallDistance;
        s.horizontalCollision = p.horizontalCollision;
        s.speed = p.getSpeed();
        s.pose = p.getPose() == Pose.CROUCHING ? PlayerSim.Pose.CROUCHING
                : p.getPose() == Pose.SWIMMING ? PlayerSim.Pose.SWIMMING
                : p.getPose() == Pose.FALL_FLYING ? PlayerSim.Pose.FALL_FLYING : PlayerSim.Pose.STANDING;
        // the elytra: worn (and not about to break), gliding now, and the look the glide steers by
        s.elytra = Compat.canGlide(p);
        s.fallFlying = p.isFallFlying();
        s.pitch = Compat.pitch(p);
        s.crouching = p.isCrouching();
        s.sneakKey = p.isShiftKeyDown();
        // speed and slowness act through the movement-speed attribute the server works out from the full 0-255
        // amplifier; older clients get it as a signed byte (255 arrives as -1), so undo that. Jump boost stays as the
        // client sees it: the client's own jump uses that wrapped value.
        s.speedEffect = level(p, "speed", true);
        s.slowness = level(p, "slowness", true);
        s.jumpBoost = level(p, "jump_boost", false);
        s.slowFalling = Compat.effect(p, "slow_falling") != null;
        s.levitation = level(p, "levitation", false);
        s.blind = Compat.effect(p, "blindness") != null;
        s.speedTicks = ticks(p, "speed");
        s.slownessTicks = ticks(p, "slowness");
        s.jumpTicks = ticks(p, "jump_boost");
        s.blindTicks = ticks(p, "blindness");
        s.slowFallingTicks = ticks(p, "slow_falling");
        s.levitationTicks = ticks(p, "levitation");
        // hasEnoughFoodToStartSprinting: flying players may sprint at any food
        s.food = Compat.mayFly(p) ? 20 : p.getFoodData().getFoodLevel();
        s.depthStrider = Compat.enchantment(p, net.minecraft.world.entity.EquipmentSlot.FEET, "depth_strider");
        s.soulSpeed = Compat.enchantment(p, net.minecraft.world.entity.EquipmentSlot.FEET, "soul_speed");
        s.swiftSneak = Compat.enchantment(p, net.minecraft.world.entity.EquipmentSlot.LEGS, "swift_sneak");
        // fall damage: Feather Falling on the boots, Protection on every piece of armour
        s.featherFalling = Compat.enchantment(p, net.minecraft.world.entity.EquipmentSlot.FEET, "feather_falling");
        for (net.minecraft.world.entity.EquipmentSlot slot : new net.minecraft.world.entity.EquipmentSlot[]{
                net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET})
            s.protection += Compat.enchantment(p, slot, "protection");
        // leather boots stand on powder snow and climb it (PowderSnowBlock.canEntityWalkOnPowderSnow)
        s.leatherBoots = p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET).getItem() == net.minecraft.world.item.Items.LEATHER_BOOTS;
        s.dolphinsGrace = Compat.effect(p, "dolphins_grace") != null;
        s.dolphinsGraceTicks = ticks(p, "dolphins_grace");
        s.fireResistance = Compat.effect(p, "fire_resistance") != null;
        s.fireResistanceTicks = ticks(p, "fire_resistance");
        // the client clears its own fire ticks every tick (Entity.baseTick) and only sees the burning flag: count a
        // burning player as freshly set alight by lava, the longest fire there is
        s.fireTicks = p.isOnFire() ? 300 : 0;
        return s;
    }


    /** Ticks left of an effect, -1 for good (or none). */
    private static int ticks(LocalPlayer p, String effect) {
        var inst = Compat.effect(p, effect);
        return inst == null || Compat.infinite(inst) ? -1 : inst.getDuration();
    }

    private static int level(LocalPlayer p, String effect, boolean unsigned) {
        var inst = Compat.effect(p, effect);
        return inst == null ? 0 : (unsigned ? inst.getAmplifier() & 0xFF : inst.getAmplifier()) + 1;
    }
}
