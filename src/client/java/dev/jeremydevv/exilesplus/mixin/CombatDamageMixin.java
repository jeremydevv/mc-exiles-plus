package dev.jeremydevv.exilesplus.mixin;

import dev.jeremydevv.exilesplus.GuideClient;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class CombatDamageMixin {
    // Vanilla has already dispatched this packet to the client thread.
    @Inject(method = "handleDamageEvent", at = @At("TAIL"))
    private void exilesPlus$observeHit(ClientboundDamageEventPacket packet, CallbackInfo ci) {
        GuideClient.observeDamage((ClientPacketListener) (Object) this, packet);
    }
}
