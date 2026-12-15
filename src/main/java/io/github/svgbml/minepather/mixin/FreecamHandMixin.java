package io.github.svgbml.minepather.mixin;

import io.github.svgbml.minepather.CameraHooks;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No hand or held item in front of the free camera: the player is over there, seen from outside. */
@Mixin(GameRenderer.class)
public abstract class FreecamHandMixin {
    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    private void minepather$noHand(CallbackInfo ci) {
        if (CameraHooks.freecam()) ci.cancel();
    }
}
