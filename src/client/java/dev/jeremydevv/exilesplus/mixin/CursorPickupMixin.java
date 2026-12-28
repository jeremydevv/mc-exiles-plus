package dev.jeremydevv.exilesplus.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.jeremydevv.exilesplus.GuideClient;
import dev.jeremydevv.exilesplus.inventory.CursorPickup;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MultiPlayerGameMode.class)
abstract class CursorPickupMixin {
    // Vanilla still constructs and sends one click, describing the slots and cursor the client actually has.
    @WrapWithCondition(method = "handleContainerInput", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;clicked(IILnet/minecraft/world/inventory/ContainerInput;Lnet/minecraft/world/entity/player/Player;)V"))
    private boolean exilesPlus$predictClick(AbstractContainerMenu menu, int slot, int button, ContainerInput input, Player player) {
        var sync = (CursorPickup) menu;
        if (!GuideClient.confirmInventoryPickups() || player.isCreative() || player.isSpectator()) {
            sync.exilesPlus$setPendingPickupRevision(-1);
            return true;
        }
        if (!CursorPickup.shouldWait(menu, slot, button, input)) return true;
        if (sync.exilesPlus$pendingPickupRevision() < 0) sync.exilesPlus$setPendingPickupRevision(menu.getStateId());
        return false;
    }

    // A slot update can precede its cursor update. Follow-up clicks still describe the last complete revision.
    @WrapOperation(method = "handleContainerInput", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;getStateId()I"))
    private int exilesPlus$clickRevision(AbstractContainerMenu menu, Operation<Integer> original) {
        return CursorPickup.clickRevision(((CursorPickup) menu).exilesPlus$pendingPickupRevision(), original.call(menu));
    }
}
