package dev.jeremydevv.exilesplus.mixin;

import dev.jeremydevv.exilesplus.opening.LootOpenings;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientCommonPacketListenerImpl.class)
abstract class OpeningInventoryMixin {
    // A player moving or dropping the source can cause the same slot decrement as a redemption.
    @Inject(method = "send", at = @At("HEAD"))
    private void exilesPlus$inventoryAction(Packet<?> packet, CallbackInfo ci) {
        if ((Object) this instanceof ClientPacketListener listener) {
            if (packet instanceof ServerboundContainerClickPacket click && click.containerId() == 0
                    || packet instanceof ServerboundPlayerActionPacket action && switch (action.getAction()) {
                        case DROP_ITEM, DROP_ALL_ITEMS, SWAP_ITEM_WITH_OFFHAND -> true;
                        default -> false;
                    }) {
                var observer = LootOpenings.observing(listener);
                if (observer != null) observer.reset();
            }
        }
    }
}
