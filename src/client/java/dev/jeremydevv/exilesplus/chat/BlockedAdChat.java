package dev.jeremydevv.exilesplus.chat;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

/** Local controls attached to the current native chat HUD. */
public interface BlockedAdChat {
    static void show(Component original) {
        current().exilesPlus$showAd(original);
    }

    static void clear() {
        current().exilesPlus$clearAds();
    }

    static BlockedAdChat current() {
        return (BlockedAdChat) Minecraft.getInstance().gui.hud.getChat();
    }

    void exilesPlus$showAd(Component original);
    boolean exilesPlus$toggleAd(ClickEvent event);
    void exilesPlus$clearAds();
}
