package io.github.svgbml.minepather.mixin;

import io.github.svgbml.minepather.MinePatherClient;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Every line that reaches the chat box, the server's and the client's, is shown to MinePather first (see received). */
@Mixin(ChatComponent.class)
public abstract class ChatReceiveMixin {
    //? if >=1.19.1 {
    @Inject(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V", at = @At("HEAD"))
    private void minepather$received(Component message, net.minecraft.network.chat.MessageSignature signature,
                                     net.minecraft.client.GuiMessageTag tag, CallbackInfo ci) {
    //?} else {
    /*@Inject(method = "addMessage(Lnet/minecraft/network/chat/Component;)V", at = @At("HEAD"))
    private void minepather$received(Component message, CallbackInfo ci) {
    *///?}
        MinePatherClient.received(message.getString());
    }
}
