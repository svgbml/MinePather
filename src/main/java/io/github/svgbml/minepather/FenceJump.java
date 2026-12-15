package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.physics.MoveRules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.WallBlock;

/**
 * Jumping over fences (#toggle fencejump, off by default), the way the Jump Over Fences mod does it (MIT, by
 * kreezxil): a jump with a fence, wall or fence gate in the 3 × 3 blocks around the feet gets 0.05 more up, so its top
 * is 1.5376 blocks instead of 1.2522 and clears a fence (1.5). It works for every jump of yours, by hand or in a goto.
 * The physics copy jumps the same (MoveRules.fenceJump), so the planner plans over fences and its predictions hold.
 * No real player can jump this high: a vanilla server takes it, an anti-cheat may not.
 */
public final class FenceJump {
    private FenceJump() {
    }

    /** The extra lift, added to the jump's vertical velocity (as PlayerSim.jumpFromGround adds it). */
    static final double LIFT = 0.05;

    /** Whether the switch is on. */
    static boolean on() {
        return MinePatherClient.DRIVER.settings.fenceJump;
    }

    /** Each tick, before the driver plans: the physics copy jumps as the player will. */
    static void sync(Minecraft mc) {
        boolean on = on();
        if (MoveRules.current.fenceJump() != on) MoveRules.current = MoveRules.current.withFenceJump(on);
    }

    /** After the game's own jump (FenceJumpMixin, at the end of Player.jumpFromGround). */
    public static void jumped(LocalPlayer p) {
        if (!on()) return;
        Level level = Minecraft.getInstance().level;
        if (level == null || !fenceNear(level, p.blockPosition())) return;
        p.setDeltaMovement(p.getDeltaMovement().add(0.0, LIFT, 0.0));
    }

    /** A fence, wall or fence gate in the 3 × 3 blocks around feet, at their height. */
    static boolean fenceNear(Level level, BlockPos feet) {
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) {
                Block b = level.getBlockState(feet.offset(dx, 0, dz)).getBlock();
                if (b instanceof FenceBlock || b instanceof WallBlock || b instanceof FenceGateBlock) return true;
            }
        return false;
    }
}
