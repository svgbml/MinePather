package io.github.svgbml.minepather.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.19.1 and 1.19.2 only: with chat preview on, the client sends what you type to the server while you type it. A
 * "#" command stays on your computer, so no preview is asked for it. Only listed in minepather.mixins.json for those
 * versions (versions/1.19.2/gradle.properties).
 */
@Pseudo
@Mixin(targets = "net.minecraft.client.gui.chat.ClientChatPreview")
public abstract class ChatPreviewMixin {
    @Inject(method = "sendOrScheduleRequest", at = @At("HEAD"), cancellable = true, require = 0)
    private void minepather$keepCommandsHome(String query, CallbackInfo ci) {
        if (query != null && query.stripLeading().startsWith("#")) ci.cancel();
    }
}
