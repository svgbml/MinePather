package io.github.svgbml.minepather.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.svgbml.minepather.CameraHooks;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * In freecam the movement keys on the keyboard fly the camera and nothing else: their presses don't reach the
 * movement key bindings, which only a goto presses (it walks the player while the camera stays free).
 */
@Mixin(KeyMapping.class)
public abstract class FreecamKeysMixin {
    @Inject(method = "set", at = @At("HEAD"), cancellable = true)
    private static void minepather$press(InputConstants.Key key, boolean down, CallbackInfo ci) {
        if (CameraHooks.flies(key)) ci.cancel();
    }

    /** Taking the mouse back (closing a screen) sets every binding from the keyboard: not the movement ones in freecam. */
    @Inject(method = "setAll", at = @At("HEAD"))
    private static void minepather$before(CallbackInfo ci) {
        CameraHooks.keepMovementKeys(true);
    }

    @Inject(method = "setAll", at = @At("TAIL"))
    private static void minepather$after(CallbackInfo ci) {
        CameraHooks.keepMovementKeys(false);
    }
}
