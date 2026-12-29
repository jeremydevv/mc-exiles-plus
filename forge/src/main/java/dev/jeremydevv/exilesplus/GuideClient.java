package dev.jeremydevv.exilesplus;

import com.mojang.blaze3d.platform.InputConstants;
import dev.jeremydevv.exilesplus.browser.MapBrowser;
import dev.jeremydevv.exilesplus.chat.BlockedAdChat;
import dev.jeremydevv.exilesplus.chat.ChatLine;
import dev.jeremydevv.exilesplus.chat.ReceivedChat;
import dev.jeremydevv.exilesplus.guide.PoiGuide;
import dev.jeremydevv.exilesplus.items.ItemGuideStyle;
import dev.jeremydevv.exilesplus.opening.LootOpenings;
import dev.jeremydevv.exilesplus.pickaxe.PickaxeCatalog;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.*;
import net.minecraftforge.client.gui.overlay.ForgeLayeredDraw;
import net.minecraftforge.event.GameShuttingDownEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLPaths;

@Mod("exiles_plus")
public final class GuideClient extends GuideRuntime {
    private boolean started;
    private static LootOpenings openings;

    public GuideClient(FMLJavaModLoadingContext context) {
        session = new GuideSession(FMLPaths.GAMEDIR.get());
        module = new PoiGuide(session);
        openings = LootOpenings.create(session);
        context.registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((client, parent) -> screen(parent)));
        RegisterKeyMappingsEvent.BUS.addListener(event -> event.register(new KeyMapping("key.exiles_plus.pois",
                InputConstants.KEY_M, KeyMapping.Category.register(id("general")))));
        RegisterClientReloadListenersEvent.BUS.addListener(event -> event.registerReloadListener(
                (ResourceManagerReloadListener) manager -> PickaxeCatalog.release()));
        RegisterClientReloadListenersEvent.BUS.addListener(event -> event.registerReloadListener(
                (ResourceManagerReloadListener) MapBrowser::reloadWarps));
        RegisterClientReloadListenersEvent.BUS.addListener(event -> event.registerReloadListener(
                (ResourceManagerReloadListener) ItemGuideStyle::reload));
        AddGuiOverlayLayersEvent.BUS.addListener(event -> event.getLayeredDraw().addBelow(
                ForgeLayeredDraw.PRE_SLEEP_STACK, id("waypoints"), ForgeLayeredDraw.CROSSHAIR,
                (graphics, delta) -> module.hud(graphics)));
        AddGuiOverlayLayersEvent.BUS.addListener(event -> event.getLayeredDraw().addAbove(
                ForgeLayeredDraw.POST_SLEEP_STACK, id("pickaxe_upgrades"), ForgeLayeredDraw.TAB_LIST,
                (graphics, delta) -> module.pickaxeUpgrades(graphics)));
        TickEvent.ClientTickEvent.Post.BUS.addListener(event -> {
            var client = Minecraft.getInstance();
            if (!started) {
                started = true;
                com.mojang.logging.LogUtils.getLogger().info("Exiles+ Forge client initialized");
                session.updates().start(view -> client.execute(() -> updateNotice(client, view)));
            }
            openings.observeTick(client);
            session.tick(client);
            module.tick(client);
        });
        ClientPlayerNetworkEvent.LoggingOut.BUS.addListener(event -> {
            openings.disconnected(Minecraft.getInstance());
            session.shards().reset();
            BlockedAdChat.clear();
        });
        GameShuttingDownEvent.BUS.addListener(event -> session.close());
        InputEvent.InteractionKeyMappingTriggered.Attack.BUS.addListener(event -> {
            session.attackPress(Minecraft.getInstance(), 1);
        });
        PlayerInteractEvent.LeftClickBlock.BUS.addListener(event -> {
            session.attackBlock(event.getEntity(), event.getLevel());
        });
        PlayerInteractEvent.RightClickBlock.BUS.addListener(event -> {
            openings.use(event.getEntity(), event.getLevel(), event.getHand());
            session.observer().interact(event.getEntity(), event.getLevel(), event.getHitVec().getLocation());
        });
        PlayerInteractEvent.RightClickItem.BUS.addListener(event -> {
            openings.use(event.getEntity(), event.getLevel(), event.getHand());
        });
        PlayerInteractEvent.EntityInteractSpecific.BUS.addListener(event -> {
            session.observer().interact(event.getEntity(), event.getLevel(), event.getTarget().position());
        });
        ClientChatEvent.BUS.addListener(event -> {
            String message = event.getMessage().stripLeading();
            if (message.startsWith("/")) session.manualCommand(message.substring(1));
            return false;
        });
        ClientChatReceivedEvent.BUS.addListener(event -> {
            var settings = session.chatPreferences().get();
            if (!onMineBounds() || !settings.filtering()) return false;
            var line = ReceivedChat.player(event.getMessage(), event.getBoundChatType(),
                    event instanceof ClientChatReceivedEvent.Player player && player.getPlayerChatMessage().signature() != null);
            return !allowChat(line, event.getMessage(), settings);
        });
    }

    public static boolean systemMessage(net.minecraft.network.chat.Component message, boolean overlay) {
        if (session == null) return false;
        openings.message(message, overlay);
        session.observer().message(message, overlay);
        observeMineNotice(message, overlay);
        if (session.hideBalance(message, overlay)) return true;
        var settings = session.chatPreferences().get();
        return !overlay && onMineBounds() && settings.filtering()
                && !allowChat(ChatLine.fromGame(message.getString()), message, settings);
    }

    public static GuideModule renderer() { return module; }
}
