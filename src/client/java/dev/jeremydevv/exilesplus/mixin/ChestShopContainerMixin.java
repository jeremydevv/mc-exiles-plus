package dev.jeremydevv.exilesplus.mixin;

import dev.jeremydevv.exilesplus.shop.ChestShopContainer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
abstract class ChestShopContainerMixin {
    @Unique private final ChestShopContainer exilesPlus$checkout = new ChestShopContainer();

    @Inject(method = "handleContainerInput", at = @At("HEAD"), cancellable = true)
    private void exilesPlus$checkPurchase(int containerId, int slot, int button, ContainerInput input,
                                         Player player, CallbackInfo ci) {
        var client = Minecraft.getInstance();
        if (player == client.player && exilesPlus$checkout.block(client, containerId, slot, button, input)) {
            ci.cancel();
        }
    }
}
