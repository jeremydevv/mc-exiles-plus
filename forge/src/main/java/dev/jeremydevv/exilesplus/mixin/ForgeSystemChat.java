package dev.jeremydevv.exilesplus.mixin;

import dev.jeremydevv.exilesplus.GuideClient;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class ForgeSystemChat {
    // Vanilla has switched to the client thread and is about to dispatch chat or action-bar text.
    @Inject(method = "handleSystemChat", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/game/ClientboundSystemChatPacket;overlay()Z"), cancellable = true)
    private void exilesPlus$message(ClientboundSystemChatPacket packet, CallbackInfo ci) {
        if (GuideClient.systemMessage(packet.content(), packet.overlay())) ci.cancel();
    }
}
