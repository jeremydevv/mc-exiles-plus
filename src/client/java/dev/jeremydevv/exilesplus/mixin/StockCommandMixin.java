package dev.jeremydevv.exilesplus.mixin;

import dev.jeremydevv.exilesplus.browser.MapBrowser;
import dev.jeremydevv.exilesplus.shop.StockLookup;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class StockCommandMixin {
    @Inject(method = "sendCommand", at = @At("HEAD"))
    private void exilesPlus$manualMarket(String command, CallbackInfo ci) {
        MapBrowser.outgoingCommand(command);
        StockLookup.outgoing(command);
    }
}
