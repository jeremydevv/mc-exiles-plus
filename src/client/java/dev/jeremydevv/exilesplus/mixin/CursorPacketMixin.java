package dev.jeremydevv.exilesplus.mixin;

import com.llamalad7.mixinextras.injector.ModifyReceiver;
import dev.jeremydevv.exilesplus.inventory.CursorPickup;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientPacketListener.class)
abstract class CursorPacketMixin {
    @ModifyReceiver(method = "handleSetCursorItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;setCarried(Lnet/minecraft/world/item/ItemStack;)V"))
    private AbstractContainerMenu exilesPlus$confirmPickup(AbstractContainerMenu menu, ItemStack contents) {
        ((CursorPickup) menu).exilesPlus$setPendingPickupRevision(-1);
        return menu;
    }
}
