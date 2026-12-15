package io.github.svgbml.minepather.mixin;

import io.github.svgbml.minepather.CameraHooks;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    /** Once a frame, right after the mouse turns the view and before the frame is drawn: the goto's camera (Driver.frame), zoom and freecam. */
    @Inject(method = "turnPlayer", at = @At("TAIL"))
    private void minepather$frame(CallbackInfo ci) {
        CameraHooks.frame();
    }

    /** The mouse wheel zooms while the zoom key is held, and sets the speed in freecam, instead of changing the hotbar slot. */
    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void minepather$scroll(long window, double xOffset, double yOffset, CallbackInfo ci) {
        if (CameraHooks.scroll(yOffset)) ci.cancel();
    }
}
