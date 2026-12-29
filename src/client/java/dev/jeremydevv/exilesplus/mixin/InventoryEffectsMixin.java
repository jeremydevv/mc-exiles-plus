package dev.jeremydevv.exilesplus.mixin;

import dev.jeremydevv.exilesplus.items.InventoryOverlay;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.EffectsInInventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(EffectsInInventory.class)
abstract class InventoryEffectsMixin {
    @Redirect(method = {"canSeeEffects", "extractRenderState"}, at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;width:I"))
    private int exilesPlus$effectEdge(AbstractContainerScreen<?> screen) {
        return screen instanceof InventoryOverlay.Host host ? host.itemGuideRightEdge() : screen.width;
    }
}
