package dev.jeremydevv.exilesplus.mixin;

import dev.jeremydevv.exilesplus.GuideClient;
import dev.jeremydevv.exilesplus.pickaxe.EquippedUpgradeScreen;
import dev.jeremydevv.exilesplus.auction.AuctionScreen;
import dev.jeremydevv.exilesplus.auction.AuctionDeepSearch;
import dev.jeremydevv.exilesplus.auction.AuctionSearch;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.dialog.DialogConnectionAccess;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import net.minecraft.client.gui.screens.dialog.DialogScreens;
import net.minecraft.server.dialog.Dialog;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DialogScreens.class)
abstract class AuctionDialogMixin {
    @Inject(method = "createFromData", at = @At("HEAD"), cancellable = true)
    private static void exilesPlus$auction(Dialog dialog, Screen previous, DialogConnectionAccess connection,
                                           CallbackInfoReturnable<DialogScreen<?>> result) {
        if (!GuideClient.onMineBounds()) return;
        var loadout = EquippedUpgradeScreen.create(dialog, previous, connection);
        if (loadout != null) {
            result.setReturnValue(loadout);
            return;
        }
        AuctionDeepSearch.receive(dialog);
        var searching = AuctionSearch.receive(dialog, connection);
        if (searching.isPresent()) {
            result.setReturnValue(searching.get());
            return;
        }
        if (AuctionScreen.supports(dialog))
            result.setReturnValue(new AuctionScreen(previous, dialog, connection));
    }
}
