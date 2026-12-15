package io.github.svgbml.minepather.mixin;

import io.github.svgbml.minepather.CameraHooks;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if >=1.18
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Clicks in freecam act on what the camera looks at, within the player's reach (see FreecamClicks). */
@Mixin(Minecraft.class)
public abstract class FreecamClickMixin {
    //? if >=1.18 {
    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void minepather$attack(CallbackInfoReturnable<Boolean> cir) {
        if (CameraHooks.click(true)) cir.setReturnValue(false);
    }
    //?} else {
    /*@Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void minepather$attack(CallbackInfo ci) {
        if (CameraHooks.click(true)) ci.cancel();
    }
    *///?}

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void minepather$breaking(boolean leftClick, CallbackInfo ci) {
        if (leftClick && CameraHooks.click(true)) ci.cancel();
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void minepather$use(CallbackInfo ci) {
        if (CameraHooks.click(false)) ci.cancel();
    }
}
