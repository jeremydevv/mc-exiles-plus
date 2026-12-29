package dev.jeremydevv.exilesplus.mixin;

import dev.jeremydevv.exilesplus.browser.MapBrowser;
import dev.jeremydevv.exilesplus.opening.LootOpenings;
import dev.jeremydevv.exilesplus.opening.OpeningObserver;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerInventoryPacket;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class OpeningPacketsMixin {
    @Unique private OpeningObserver exilesPlus$opening() {
        return LootOpenings.observing((ClientPacketListener) (Object) this);
    }

    @Inject(method = "handleOpenScreen", cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/MenuScreens;create(Lnet/minecraft/world/inventory/MenuType;Lnet/minecraft/client/Minecraft;ILnet/minecraft/network/chat/Component;)V"))
    private void exilesPlus$warpOpenScreen(ClientboundOpenScreenPacket packet, CallbackInfo ci) {
        var connection = (ClientPacketListener) (Object) this;
        if (MapBrowser.openWarp(connection, packet)) ci.cancel();
    }

    @Inject(method = "handleOpenScreen", at = @At("TAIL"))
    private void exilesPlus$opened(ClientboundOpenScreenPacket packet, CallbackInfo ci) {
        var observer = exilesPlus$opening();
        if (observer == null) return;
        var player = Minecraft.getInstance().player;
        if (player != null && player.containerMenu.containerId == packet.getContainerId()) {
            observer.opened(packet.getTitle(), packet.getContainerId(), player.containerMenu.slots.size() - 36);
            LootOpenings.coverMap();
        }
    }

    @Inject(method = "handleContainerContent", at = @At("TAIL"))
    private void exilesPlus$contents(ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
        MapBrowser.warpContents((ClientPacketListener) (Object) this, packet.containerId(), packet.items().size());
        var observer = exilesPlus$opening();
        if (observer != null) {
            observer.contents(packet.containerId(), packet.items());
            LootOpenings.coverMap();
        }
    }

    @Inject(method = "handleContainerSetSlot", at = @At("TAIL"))
    private void exilesPlus$slot(ClientboundContainerSetSlotPacket packet, CallbackInfo ci) {
        MapBrowser.warpSlot((ClientPacketListener) (Object) this, packet.getContainerId());
        var observer = exilesPlus$opening();
        if (observer != null) {
            observer.slot(packet.getContainerId(), packet.getSlot(), packet.getItem());
            LootOpenings.coverMap();
        }
    }

    @Inject(method = "handleSetPlayerInventory", at = @At("TAIL"))
    private void exilesPlus$inventory(ClientboundSetPlayerInventoryPacket packet, CallbackInfo ci) {
        var observer = exilesPlus$opening();
        if (observer != null) observer.inventorySlot(packet.slot(), packet.contents());
    }

    @Inject(method = "handleTakeItemEntity", at = @At("TAIL"))
    private void exilesPlus$groundPickup(ClientboundTakeItemEntityPacket packet, CallbackInfo ci) {
        var observer = exilesPlus$opening();
        if (observer == null) return;
        var player = Minecraft.getInstance().player;
        if (player != null && packet.playerId() == player.getId()) observer.pickup();
    }

    @Inject(method = "handleContainerClose", cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;clientSideCloseContainer()V"))
    private void exilesPlus$warpContainerClose(ClientboundContainerClosePacket packet, CallbackInfo ci) {
        var connection = (ClientPacketListener) (Object) this;
        if (MapBrowser.closeWarp(connection, packet.getContainerId())) ci.cancel();
    }

    @Inject(method = "handleContainerClose", at = @At("TAIL"))
    private void exilesPlus$closed(ClientboundContainerClosePacket packet, CallbackInfo ci) {
        var observer = exilesPlus$opening();
        if (observer != null) observer.closed(packet.getContainerId());
    }
}
