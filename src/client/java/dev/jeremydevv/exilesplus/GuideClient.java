package dev.jeremydevv.exilesplus;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.InteractionResult;
import com.mojang.blaze3d.platform.InputConstants;
import dev.jeremydevv.exilesplus.browser.MapBrowser;
import dev.jeremydevv.exilesplus.chat.BlockedAdChat;
import dev.jeremydevv.exilesplus.chat.ChatLine;
import dev.jeremydevv.exilesplus.chat.ReceivedChat;
import dev.jeremydevv.exilesplus.guide.PoiGuide;
import dev.jeremydevv.exilesplus.items.ItemGuideStyle;
import dev.jeremydevv.exilesplus.pickaxe.PickaxeCatalog;
import dev.jeremydevv.exilesplus.opening.LootOpenings;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;

public final class GuideClient extends GuideRuntime implements ClientModInitializer {
    @Override public void onInitializeClient() {
        session = new GuideSession(FabricLoader.getInstance().getGameDir());
        ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(
                id("enchantment_icons"), (ResourceManagerReloadListener) resources -> PickaxeCatalog.release());
        ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(
                id("warp_glyphs"), (ResourceManagerReloadListener) MapBrowser::reloadWarps);
        ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(
                id("item_guide_icons"), (ResourceManagerReloadListener) ItemGuideStyle::reload);
        var openings = LootOpenings.create(session);
        UseItemCallback.EVENT.register(openings::use);
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            openings.use(player, world, hand);
            session.observer().interact(player, world, hit.getLocation());
            return InteractionResult.PASS;
        });
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            session.observer().interact(player, world, entity.position());
            return InteractionResult.PASS;
        });
        ClientPreAttackCallback.EVENT.register((client, player, clicks) -> {
            session.attackPress(client, clicks);
            return false;
        });
        AttackBlockCallback.EVENT.register((player, world, hand, pos, face) -> {
            session.attackBlock(player, world);
            return InteractionResult.PASS;
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            openings.disconnected(client);
            session.shards().reset();
            BlockedAdChat.clear();
        });
        ClientTickEvents.END_CLIENT_TICK.register(openings::observeTick);
        ClientReceiveMessageEvents.GAME.register(openings::message);
        ClientReceiveMessageEvents.GAME_CANCELED.register(openings::message);
        ClientReceiveMessageEvents.GAME.register(session.observer()::message);
        ClientReceiveMessageEvents.GAME_CANCELED.register(session.observer()::message);
        module = new PoiGuide(session);
        // Timer observations also need notices the player has chosen to hide.
        ClientReceiveMessageEvents.GAME.register(GuideClient::observeMineNotice);
        ClientReceiveMessageEvents.GAME_CANCELED.register(GuideClient::observeMineNotice);
        ClientSendMessageEvents.ALLOW_COMMAND.register(command -> {
            session.manualCommand(command);
            return true;
        });
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
            if (session.hideBalance(message, overlay)) return false;
            var settings = session.chatPreferences().get();
            return overlay || !settings.filtering() || !onMineBounds()
                    || allowChat(ChatLine.fromGame(message.getString()), message, settings);
        });
        ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signed, sender, parameters, time) -> {
            var settings = session.chatPreferences().get();
            return !settings.filtering() || !onMineBounds()
                    || allowChat(ReceivedChat.player(message, parameters, signed != null), message, settings);
        });
        KeyMappingHelper.registerKeyMapping(new KeyMapping("key.exiles_plus.pois",
                InputConstants.KEY_M, KeyMapping.Category.register(id("general"))));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            session.tick(client);
            module.tick(client);
        });
        HudElementRegistry.attachElementBefore(VanillaHudElements.CROSSHAIR, id("waypoints"), g -> module.hud(g));
        HudElementRegistry.attachElementAfter(VanillaHudElements.PLAYER_LIST, id("pickaxe_upgrades"),
                g -> module.pickaxeUpgrades(g));
        LevelExtractionEvents.END_EXTRACTION.register(context -> module.extract(context.level(), context.levelState(), context.deltaTracker().getGameTimeDeltaPartialTick(false)));
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> module.submit(context.levelState(), context.poseStack(), context.submitNodeCollector()));
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> session.updates().start(
                view -> client.execute(() -> updateNotice(client, view))));
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> session.close());
    }

}
