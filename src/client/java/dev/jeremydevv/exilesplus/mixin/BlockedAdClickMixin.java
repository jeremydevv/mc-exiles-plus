package dev.jeremydevv.exilesplus.mixin;

import dev.jeremydevv.exilesplus.chat.BlockedAdChat;
import dev.jeremydevv.exilesplus.chat.BlockedAdHistory;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
abstract class BlockedAdClickMixin {
    @Inject(method = "handleComponentClicked", at = @At("HEAD"), cancellable = true)
    private void exilesPlus$toggleAd(Style style, boolean insertion, CallbackInfoReturnable<Boolean> cir) {
        if (!insertion && BlockedAdHistory.isControl(style.getClickEvent())) {
            // Stale and forged controls must never reach vanilla's server-bound custom action.
            BlockedAdChat.current().exilesPlus$toggleAd(style.getClickEvent());
            cir.setReturnValue(true);
        }
    }
}
