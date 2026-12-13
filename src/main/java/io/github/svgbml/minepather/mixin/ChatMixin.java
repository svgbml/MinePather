package io.github.svgbml.minepather.mixin;

import io.github.svgbml.minepather.MinePatherClient;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Before 1.19.3 Fabric has no event for chat the player sends, so "#path ..." is caught here and never reaches the
 * server as chat (on 1.19.1-1.19.2 a server with chat preview on may still see it while it is typed; see README).
 * Only listed in minepather.mixins.json for those versions (see build.gradle).
 */
@Mixin(LocalPlayer.class)
public abstract class ChatMixin {
    //? if >=1.19 {
    @Inject(method = "chatSigned", at = @At("HEAD"), cancellable = true)
    private void minepather$hashCommands(String message, net.minecraft.network.chat.Component preview, CallbackInfo ci) {
    //?} else {
    /*@Inject(method = "chat", at = @At("HEAD"), cancellable = true)
    private void minepather$hashCommands(String message, CallbackInfo ci) {
    *///?}
        if (!MinePatherClient.chat(message)) ci.cancel();
    }
}
