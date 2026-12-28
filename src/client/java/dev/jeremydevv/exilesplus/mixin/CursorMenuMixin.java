package dev.jeremydevv.exilesplus.mixin;

import dev.jeremydevv.exilesplus.inventory.CursorPickup;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerMenu.class)
abstract class CursorMenuMixin implements CursorPickup {
    @Unique private int exilesPlus$pickupRevision = -1;

    @Override public int exilesPlus$pendingPickupRevision() { return exilesPlus$pickupRevision; }
    @Override public void exilesPlus$setPendingPickupRevision(int revision) { exilesPlus$pickupRevision = revision; }

    @Inject(method = {"initializeContents", "removed"}, at = @At("HEAD"))
    private void exilesPlus$resetPickup(CallbackInfo ci) {
        exilesPlus$pickupRevision = -1;
    }
}
