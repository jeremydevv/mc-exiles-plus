package dev.jeremydevv.exilesplus.mixin;

import dev.jeremydevv.exilesplus.items.InventoryOverlay;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractRecipeBookScreen.class)
abstract class InventoryInputMixin {
    @Inject(method = "init", at = @At("TAIL"))
    private void exilesPlus$prepareGuide(CallbackInfo ci) {
        if (this instanceof InventoryOverlay.Host host) host.syncItemGuide();
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void exilesPlus$clickGuide(MouseButtonEvent event, boolean twice, CallbackInfoReturnable<Boolean> ci) {
        if (this instanceof InventoryOverlay.Host host && host.clickItemGuide(event, twice)) ci.setReturnValue(true);
    }
}
