package dev.jeremydevv.exilesplus;

import dev.jeremydevv.exilesplus.browser.MapBrowser;
import dev.jeremydevv.exilesplus.chat.BlockedAdChat;
import dev.jeremydevv.exilesplus.chat.ChatLine;
import dev.jeremydevv.exilesplus.chat.ChatSettings;
import dev.jeremydevv.exilesplus.guide.MinimapKey;
import dev.jeremydevv.exilesplus.pickaxe.ShardBalance;
import dev.jeremydevv.exilesplus.update.ModUpdates;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.resources.Identifier;

public abstract class GuideRuntime {
    static GuideSession session;
    static volatile GuideModule module;
    private static int generation;
    private static final SystemToast.SystemToastId UPDATE = new SystemToast.SystemToastId(7000);

    static Identifier id(String path) { return Identifier.fromNamespaceAndPath("exiles_plus", path); }

    static void updateNotice(Minecraft client, ModUpdates.View view) {
        if (session.updates().view().phase() != view.phase()) return;
        var key = MinimapKey.binding();
        String hint = key == null || key.isUnbound() ? "Open Exiles+ settings"
                : "Press " + key.getTranslatedKeyMessage().getString() + " for updates";
        String detail = switch (view.phase()) {
            case READY -> "Restart Minecraft to apply";
            case FAILED -> "Update failed. Kept " + view.installed();
            default -> hint;
        };
        SystemToast.addOrUpdate(client.gui.toastManager(), UPDATE, Component.literal("Exiles+ " + view.next()),
                Component.literal(detail));
    }

    public static boolean openMine(Screen parent, String pointId) {
        return session != null && onMineBounds() && MapBrowser.openMine(parent, session, pointId);
    }

    public static Screen screen(Screen parent) { return module.screen(parent); }

    public static void observeDamage(ClientPacketListener connection, ClientboundDamageEventPacket packet) {
        var client = Minecraft.getInstance();
        if (session != null && client.getConnection() == connection && connection.getLevel() == client.level) {
            session.observeDamage(client, packet);
        }
    }

    public static ShardBalance.Reading gemBalance() {
        var client = Minecraft.getInstance();
        if (session == null || !session.hudActive(client) || !onMineBounds()) return null;
        return session.shards().gems();
    }

    public static boolean dismissTurbo(Minecraft client) {
        var current = module;
        return current != null && current.dismissTurbo(client);
    }

    public static boolean confirmInventoryPickups() {
        return session != null && session.settings().ghostCursorFix() && onMineBounds();
    }

    public static boolean onMineBounds() {
        var server = Minecraft.getInstance().getCurrentServer();
        return server != null && GuideSession.accepts(server.ip);
    }

    static boolean allowChat(ChatLine line, Component displayed, ChatSettings settings) {
        return switch (line.visibility(settings)) {
            case SHOW -> true;
            case HIDE -> false;
            case BLOCKED_AD -> {
                session.chatPreferences().recordBlockedAd();
                if (settings.showBlockedAds()) BlockedAdChat.show(displayed);
                yield false;
            }
        };
    }

    static void observeMineNotice(Component message, boolean overlay) {
        if (session.hudActive(Minecraft.getInstance())) {
            session.mineTimers().observeMessage(message.getString(), System.currentTimeMillis());
        }
    }

    // Only the separate local development build installs a reloader.
    static GuideSession session() { return session; }
    static GuideModule current() { return module; }
    static int generation() { return generation; }
    static void install(GuideModule next) { module = next; }

    static void replace(GuideModule next, Minecraft client) {
        next.tick(client);
        session.repository().useSource(next.source());
        module = next;
        generation++;
    }
}
