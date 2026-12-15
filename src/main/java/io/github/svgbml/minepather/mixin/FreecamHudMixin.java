package io.github.svgbml.minepather.mixin;

import io.github.svgbml.minepather.CameraHooks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The HUD (hotbar, health, hunger) stays in freecam: it shows the camera's player, and the camera isn't one. */
@Mixin(Gui.class)
public abstract class FreecamHudMixin {
    @Inject(method = "getCameraPlayer", at = @At("HEAD"), cancellable = true)
    private void minepather$hud(CallbackInfoReturnable<Player> cir) {
        if (CameraHooks.freecam()) cir.setReturnValue(Minecraft.getInstance().player);
    }
}
