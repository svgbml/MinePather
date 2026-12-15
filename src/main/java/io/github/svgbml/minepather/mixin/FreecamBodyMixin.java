package io.github.svgbml.minepather.mixin;

import io.github.svgbml.minepather.CameraHooks;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The player's body stays visible where it stands in freecam. The world renderer draws this client's player only
 * when it is the camera's entity and the camera is in third person, so while the world is drawn the camera says
 * exactly that; its position, set before, stays where freecam put it. The next frame sets the camera up afresh.
 * Not while the camera is still inside the player (freecam starts at its eyes): that would show the head from within.
 */
@Mixin(LevelRenderer.class)
public abstract class FreecamBodyMixin {
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void minepather$showBody(CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (!CameraHooks.showBody()) return;
        CameraAccessor cam = (CameraAccessor) mc.gameRenderer.getMainCamera();
        cam.minepather$setEntity(mc.player);
        cam.minepather$setDetached(true);
    }

    @Inject(method = "renderLevel", at = @At("TAIL"))
    private void minepather$backToFreecam(CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (!CameraHooks.freecam()) return;
        Camera camera = mc.gameRenderer.getMainCamera();
        ((CameraAccessor) camera).minepather$setEntity(mc.getCameraEntity());
        ((CameraAccessor) camera).minepather$setDetached(!mc.options.getCameraType().isFirstPerson());
    }
}
