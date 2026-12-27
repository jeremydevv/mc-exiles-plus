package dev.jeremydevv.exilesplus.opening;

import dev.jeremydevv.exilesplus.GuideClient;
import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.poi.GuideSettings.OpeningMode;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** Client-only presentation. The server's original reward screen stays alive underneath the overlay. */
public final class LootOpenings extends Overlay {
    private static LootOpenings instance;
    private final GuideSession session;
    private final OpeningObserver observer = new OpeningObserver(this::show);
    private final OpeningReel reel = new OpeningReel();
    private LocalPlayer opener;
    private Screen rewardScreen;
    private String waitingFor;
    private long coverStarted;
    private ItemStack sealedChest;

    private LootOpenings(GuideSession session) { this.session = session; }

    public static void register(GuideSession session) {
        var openings = new LootOpenings(session);
        instance = openings;
        UseItemCallback.EVENT.register(openings::use);
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> openings.use(player, level, hand));
        ClientReceiveMessageEvents.GAME.register(openings::message);
        ClientReceiveMessageEvents.GAME_CANCELED.register(openings::message);
        ClientTickEvents.END_CLIENT_TICK.register(openings.observer::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            openings.observer.reset();
            openings.dismiss(client);
        });
    }

    private InteractionResult use(Player player, Level level, InteractionHand hand) {
        Minecraft client = Minecraft.getInstance();
        if (player == client.player && level == client.level && !player.isSpectator() && client.gui.overlay() == null
                && session.settings().openings() != OpeningMode.OFF) observer.use(client, hand);
        return InteractionResult.PASS;
    }

    private void message(Component message, boolean actionBar) {
        if (!actionBar && observer.pending()) observer.message(message);
    }

    public static OpeningObserver observing(ClientPacketListener connection) {
        var current = instance;
        if (current == null || !current.observer.pending()) return null;
        var client = Minecraft.getInstance();
        return connection == client.getConnection() && connection.getLevel() == client.level ? current.observer : null;
    }

    /** Packet handlers call this before the next frame can extract the newly opened container. */
    public static void coverMap() {
        var current = instance;
        if (current == null || current.waitingFor != null) return;
        String map = current.observer.openingMap();
        if (map == null) return;
        var client = Minecraft.getInstance();
        if (client.gui.overlay() != null || !(client.gui.screen() instanceof AbstractContainerScreen<?>)
                || client.player == null || current.session.settings().openings() == OpeningMode.OFF) return;
        if (current.sealedChest == null) current.sealedChest = new ItemStack(Items.CHEST);
        current.waitingFor = map;
        current.coverStarted = Util.getMillis();
        current.attach(client);
    }

    private void attach(Minecraft client) {
        opener = client.player;
        rewardScreen = client.gui.screen();
        KeyMapping.releaseAll();
        client.gui.setOverlay(this);
    }

    private void show(OpeningObserver.Result result) {
        var client = Minecraft.getInstance();
        var screen = client.gui.screen();
        var mode = session.settings().openings();
        if (mode == OpeningMode.OFF || client.player == null || !client.player.isAlive() || !GuideClient.onMineBounds()
                || client.gui.overlay() != null && client.gui.overlay() != this
                || screen != null && !(screen instanceof AbstractContainerScreen<?>)) return;
        var cards = OpeningCards.forResult(result);
        if (cards.rewards().isEmpty()) return;
        waitingFor = null;
        reel.start(result.source(), cards.rewards(), cards.previews(),
                mode == OpeningMode.SUMMARY || client.options.screenEffectScale().get() == 0);
        if (client.gui.overlay() != this) attach(client);
    }

    public void skip() {
        if (waitingFor != null) {
            observer.reset();
            dismiss(Minecraft.getInstance());
            return;
        }
        reel.skip();
        if (!reel.active()) dismiss(Minecraft.getInstance());
    }

    private void dismiss(Minecraft client) {
        reel.dismiss();
        waitingFor = null;
        opener = null;
        rewardScreen = null;
        if (client.gui.overlay() == this) client.gui.setOverlay(null);
    }

    @Override public boolean isPausing() { return false; }

    @Override public void tick() {
        var client = Minecraft.getInstance();
        boolean ended = waitingFor == null ? !reel.active()
                : !observer.pending() || Util.getMillis() - coverStarted > 1800;
        if (ended || client.player != opener || opener == null || !opener.isAlive() || !GuideClient.onMineBounds()
                || client.gui.screen() != null && client.gui.screen() != rewardScreen) {
            // A delayed / interactive menu must stay usable. Do not repeatedly cover its next packet.
            if (waitingFor != null) observer.reset();
            dismiss(client);
        }
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), 0x8c101415);
        int width = graphics.guiWidth(), height = graphics.guiHeight();
        if (waitingFor == null) {
            reel.render(graphics, width, height);
            return;
        }
        int mid = height / 2;
        graphics.fillGradient(0, mid - 34, width, mid + 34, 0xfc1b2227, 0xfc101418);
        graphics.fill(0, mid - 34, width, mid - 33, 0xffb79e67);
        graphics.item(sealedChest, width / 2 - 8, mid - 18);
        var font = Minecraft.getInstance().font;
        graphics.text(font, waitingFor, (width - font.width(waitingFor)) / 2, mid + 5, 0xffe8d3a2, false);
    }
}
