package io.github.svgbml.minepather.mixin;

import io.github.svgbml.minepather.Players;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Entities that glow (see Players.glows) are drawn, with their outline, however far away, not only within the entity distance. */
@Mixin(Entity.class)
public abstract class EntityRenderDistanceMixin {
    @Inject(method = "shouldRenderAtSqrDistance", at = @At("HEAD"), cancellable = true)
    private void minepather$players(double distance, CallbackInfoReturnable<Boolean> cir) {
        if (Players.glows((Entity) (Object) this)) cir.setReturnValue(true);
    }
}
