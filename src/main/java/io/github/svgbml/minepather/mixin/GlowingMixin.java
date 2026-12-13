package io.github.svgbml.minepather.mixin;

import io.github.svgbml.minepather.Players;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Entities Players.glows picks get the glowing outline, as with a spectral arrow, only on this client. */
@Mixin(Minecraft.class)
public abstract class GlowingMixin {
    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void minepather$players(Entity e, CallbackInfoReturnable<Boolean> cir) {
        if (Players.glows(e)) cir.setReturnValue(true);
    }
}
