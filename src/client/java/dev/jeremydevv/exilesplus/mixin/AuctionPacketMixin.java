package dev.jeremydevv.exilesplus.mixin;

import dev.jeremydevv.exilesplus.GuideClient;
import dev.jeremydevv.exilesplus.shop.StockLookup;
import net.minecraft.client.multiplayer.ClientPacketListener;
import dev.jeremydevv.exilesplus.auction.AuctionBrowse;
import dev.jeremydevv.exilesplus.auction.AuctionScreen;
import dev.jeremydevv.exilesplus.auction.AuctionSearch;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.dialog.DialogConnectionAccess;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.core.Holder;
import net.minecraft.server.dialog.Dialog;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientCommonPacketListenerImpl.class)
abstract class AuctionPacketMixin {
    @Inject(method = "showDialog(Lnet/minecraft/core/Holder;Lnet/minecraft/client/gui/screens/dialog/DialogConnectionAccess;Lnet/minecraft/client/gui/screens/Screen;)V",
            at = @At("HEAD"), cancellable = true)
    private void exilesPlus$incoming(Holder<Dialog> holder, DialogConnectionAccess connection, Screen previous,
                                    CallbackInfo ci) {
        if (!GuideClient.onMineBounds()) return;
        var dialog = holder.value();
        if ((Object) this instanceof ClientPacketListener play && StockLookup.receive(play, dialog)) {
            ci.cancel();
            return;
        }
        // Returning the current screen to DialogScreens is insufficient: vanilla
        // unconditionally removes, clears focus and initializes it again.
        if (previous instanceof AuctionScreen && AuctionSearch.interceptForm(dialog, connection)) {
            ci.cancel();
            return;
        }
        AuctionBrowse.incoming(dialog, previous);
    }
}
