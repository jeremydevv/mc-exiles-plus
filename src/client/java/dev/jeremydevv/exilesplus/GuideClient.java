package dev.jeremydevv.exilesplus;

import com.mojang.blaze3d.platform.InputConstants;
import dev.jeremydevv.exilesplus.chat.ChatLine;
import dev.jeremydevv.exilesplus.chat.ReceivedChat;
import dev.jeremydevv.exilesplus.guide.PoiGuide;
import dev.jeremydevv.exilesplus.guide.MinimapKey;
import dev.jeremydevv.exilesplus.pickaxe.PickaxeCatalog;
import dev.jeremydevv.exilesplus.update.ModUpdates;
import dev.jeremydevv.exilesplus.opening.LootOpenings;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.resources.Identifier;

public final class GuideClient implements ClientModInitializer {
    private static GuideSession session;
    private static volatile GuideModule module;
    private static int generation;
    private static final SystemToast.SystemToastId UPDATE = new SystemToast.SystemToastId(7000);

    private static Identifier id(String path) { return Identifier.fromNamespaceAndPath("exiles_plus", path); }

    @Override public void onInitializeClient() {
        session = new GuideSession(FabricLoader.getInstance().getGameDir());
        PickaxeCatalog.register();
        LootOpenings.register(session);
        session.registerCollectibles();
        session.observeMining();
        module = new PoiGuide(session);
        // Timer observations also need notices the player has chosen to hide.
        ClientReceiveMessageEvents.GAME.register(GuideClient::observeMineNotice);
        ClientReceiveMessageEvents.GAME_CANCELED.register(GuideClient::observeMineNotice);
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
            var settings = session.chatPreferences().get();
            return overlay || !settings.filtering() || !onMineBounds()
                    || ChatLine.fromGame(message.getString()).visible(settings);
        });
        ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signed, sender, parameters, time) -> {
            var settings = session.chatPreferences().get();
            return !settings.filtering() || !onMineBounds()
                    || ReceivedChat.player(message, parameters, signed != null).visible(settings);
        });
        KeyMappingHelper.registerKeyMapping(new KeyMapping("key.exiles_plus.pois",
                InputConstants.KEY_M, KeyMapping.Category.register(id("general"))));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            session.tick(client);
            module.tick(client);
        });
        HudElementRegistry.attachElementBefore(VanillaHudElements.CROSSHAIR, id("waypoints"), g -> module.hud(g));
        LevelExtractionEvents.END_EXTRACTION.register(context -> module.extract(context));
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> module.submit(context));
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> session.updates().start(FabricLoader.getInstance(),
                view -> client.execute(() -> updateNotice(client, view))));
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> session.close());
    }

    private static void updateNotice(Minecraft client, ModUpdates.View view) {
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

    public static Screen screen(Screen parent) { return module.screen(parent); }

    public static void observeDamage(ClientPacketListener connection, ClientboundDamageEventPacket packet) {
        var client = Minecraft.getInstance();
        if (session != null && client.getConnection() == connection && connection.getLevel() == client.level) {
            session.observeDamage(client, packet);
        }
    }

    public static boolean dismissTurbo(Minecraft client) {
        var current = module;
        return current != null && current.dismissTurbo(client);
    }

    public static boolean onMineBounds() {
        var server = Minecraft.getInstance().getCurrentServer();
        return server != null && GuideSession.accepts(server.ip);
    }

    private static void observeMineNotice(Component message, boolean overlay) {
        if (session.active() && session.level() == Minecraft.getInstance().level) {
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
