package io.github.svgbml.minepather.mixin;

import io.github.svgbml.minepather.CameraHooks;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Esc during a route flythrough ends it instead of opening the pause menu. Esc and F3+Esc reach
 * Minecraft.pauseGame(boolean) from KeyboardHandler, and so does losing the window's focus (from GameRenderer), the
 * same on 1.16.5 to 1.21.11; CameraHooks.escape tells them apart by whether the window is active.
 */
@Mixin(Minecraft.class)
public abstract class FlythroughMixin {
    @Inject(method = "pauseGame", at = @At("HEAD"), cancellable = true)
    private void minepather$escape(boolean pauseOnly, CallbackInfo ci) {
        if (CameraHooks.escape()) ci.cancel();
    }
}
