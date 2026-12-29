package dev.jeremydevv.exilesplus.mixin;

import dev.jeremydevv.exilesplus.GuideClient;
import dev.jeremydevv.exilesplus.shop.ShopDialog;
import java.util.Optional;
import net.minecraft.client.gui.screens.dialog.DialogControlSet;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.server.dialog.Dialog;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DialogScreen.class)
abstract class ShopDialogMixin {
    @Shadow @Final private Dialog dialog;
    @Unique private ShopDialog exilesPlus$shop;

    @ModifyArg(method = "init", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/gui/screens/dialog/DialogScreen;updateHeaderAndFooter(Lnet/minecraft/client/gui/layouts/HeaderAndFooterLayout;Lnet/minecraft/client/gui/screens/dialog/DialogControlSet;Lnet/minecraft/server/dialog/Dialog;Lnet/minecraft/client/gui/screens/dialog/DialogConnectionAccess;)V"), index = 1)
    private DialogControlSet exilesPlus$bind(DialogControlSet controls) {
        exilesPlus$shop = GuideClient.onMineBounds() ? ShopDialog.create(dialog, controls) : null;
        return controls;
    }

    @Inject(method = "runAction(Ljava/util/Optional;)V", at = @At("HEAD"), cancellable = true)
    private void exilesPlus$beforeBuy(Optional<ClickEvent> action, CallbackInfo ci) {
        if (exilesPlus$shop != null && action.isPresent() && exilesPlus$shop.block(action.get())) ci.cancel();
    }
}
