package io.github.svgbml.minepather.mixin;

import io.github.svgbml.minepather.CameraHooks;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The mouse turning the player (MouseHandler.turnPlayer calls Entity.turn): slower while zoomed, and in freecam it
 * turns the camera instead. Hooked here rather than in turnPlayer so it adds to other mods' changes to the mouse.
 */
@Mixin(Entity.class)
public abstract class EntityTurnMixin {
    @Inject(method = "turn", at = @At("HEAD"), cancellable = true)
    private void minepather$turn(double dx, double dy, CallbackInfo ci) {
        if (CameraHooks.turn((Entity) (Object) this, dx, dy)) ci.cancel();
    }
}
