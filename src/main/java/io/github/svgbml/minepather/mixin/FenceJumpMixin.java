package io.github.svgbml.minepather.mixin;

import io.github.svgbml.minepather.FenceJump;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The lift of a jump next to a fence (see FenceJump), after the game's own jump and its sprint boost. */
@Mixin(Player.class)
public abstract class FenceJumpMixin {
    @Inject(method = "jumpFromGround", at = @At("TAIL"))
    private void minepather$fenceJump(CallbackInfo ci) {
        if ((Object) this instanceof LocalPlayer p) FenceJump.jumped(p);
    }
}
