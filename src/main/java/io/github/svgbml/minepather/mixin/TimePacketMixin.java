package io.github.svgbml.minepather.mixin;

import io.github.svgbml.minepather.Lag;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Feeds the lag meter: each time packet carries the world's game time, so ticks passed over seconds passed is the
 * server's tick rate. The handler first runs on the network thread and hands itself to the render thread; only the
 * second run counts, so each packet is counted once.
 */
@Mixin(ClientPacketListener.class)
public abstract class TimePacketMixin {
    @Inject(method = "handleSetTime", at = @At("HEAD"), require = 0)
    private void minepather$timePacket(ClientboundSetTimePacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        //? if >=1.21.2 {
        /*Lag.time(packet.gameTime());
        *///?} else {
        Lag.time(packet.getGameTime());
        //?}
    }
}
