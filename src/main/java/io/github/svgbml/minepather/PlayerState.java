package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.physics.PlayerSim;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Pose;

/** The client player read into the core physics (split out of Driver). */
final class PlayerState {
    private PlayerState() {}

    /** The player as the physics sees them, in the snapshot's world: position, motion, pose and effects. */
    static PlayerSim toSim(Snapshot snap, LocalPlayer p) {
        PlayerSim s = new PlayerSim(snap.world, p.getX(), p.getY(), p.getZ(), Compat.yaw(p));
        s.vx = p.getDeltaMovement().x;
        s.vy = p.getDeltaMovement().y;
        s.vz = p.getDeltaMovement().z;
        s.onGround = Compat.onGround(p);
        s.sprinting = p.isSprinting();
        s.airSprint = s.sprinting; // what old versions read for air acceleration next tick
        s.fallDistance = (float) p.fallDistance;
        s.horizontalCollision = p.horizontalCollision;
        s.speed = p.getSpeed();
        s.pose = p.getPose() == Pose.CROUCHING ? PlayerSim.Pose.CROUCHING
                : p.getPose() == Pose.SWIMMING ? PlayerSim.Pose.SWIMMING : PlayerSim.Pose.STANDING;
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
