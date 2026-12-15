package io.github.svgbml.minepather.mixin;

import io.github.svgbml.minepather.CameraHooks;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * In freecam the player still counts as the one the game controls, though the camera is elsewhere: otherwise it
 * would ignore its input (so a goto couldn't walk it) and stop sending the server where it is.
 */
@Mixin(LocalPlayer.class)
public abstract class FreecamPlayerMixin {
    @Inject(method = "isControlledCamera", at = @At("HEAD"), cancellable = true)
    private void minepather$freecam(CallbackInfoReturnable<Boolean> cir) {
        if (CameraHooks.freecamOwns((LocalPlayer) (Object) this)) cir.setReturnValue(true);
    }
}
