package dev.jeremydevv.exilesplus.browser;

import com.mojang.blaze3d.platform.InputConstants;
import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.phys.Vec3;

/** The map owns rendering and input. Vanilla's open container supplies the server's live prices. */
final class MapWarpRefresh {
    private static MapWarpRefresh current;
    private final Minecraft client;
    private final WikiScreen map;
    private final LocalPlayer player;
    private final Vec3 origin;
    private final int width, height;
    private GuiEventListener focus;
    private final long deadline = System.nanoTime() + 5_000_000_000L;
    private final Set<Set<String>> pages = new HashSet<>();
    private WikiPoi destination;
    private long expected;
    private MapWarpShortcut.Suggestion confirmed;
    private AbstractContainerScreen<?> view;
    private Set<String> turningFrom;
    private boolean abandoned, restoring, clicked;
    private boolean complete = true;
    private Screen returnScreen;
    private long turnDeadline;
    // setScreen removes the map before installing the server screen. Cover that one transition.
    private final Overlay cover = new Overlay() {
        @Override public void extractRenderState(GuiGraphicsExtractor g) { map.extractRenderState(g); }
        @Override public boolean isPausing() { return false; }
    };

    private MapWarpRefresh(Minecraft client, WikiScreen map, WikiPoi destination, long expected) {
        this.client = client;
        this.map = map;
        this.destination = destination;
        this.expected = expected;
        player = client.player;
        origin = player.position();
        width = map.width;
        height = map.height;
        focus = map.getFocused();
    }

    static boolean start(Minecraft client, GuideSession session, WikiScreen map, WikiPoi destination, long expected,
                         MapWarpShortcut.Suggestion confirmed) {
        if (!session.active() || client.level != session.level() || client.player == null || client.gameMode == null
                || client.gui.screen() != map || client.gui.overlay() != null) return false;
        if (current != null && current.map == map && !current.abandoned && !current.clicked) {
            if (destination == null || current.destination != null) return false;
            current.destination = destination;
            current.expected = expected;
            current.confirmed = confirmed;
            return true;
        }
        if (client.player.containerMenu != client.player.inventoryMenu || !client.player.inventoryMenu.getCarried().isEmpty()) return false;
        if (current != null) current.drop();
        current = new MapWarpRefresh(client, map, destination, expected);
        current.confirmed = confirmed;
        MapWarp.menu.beginRefresh();
        MapWarp.request(client);
        return true;
    }

    static boolean busy() {
        return current != null && !current.abandoned && System.nanoTime() < current.deadline;
    }

    static boolean restoring(WikiScreen screen) {
        return current != null && current.map == screen && current.restoring
                && current.width == screen.width && current.height == screen.height;
    }

    static void removed(WikiScreen screen) {
        var job = current;
        if (job == null || job.map != screen || job.restoring || job.abandoned || job.clicked) return;
        if (job.client.gui.overlay() == null) job.client.gui.setOverlay(job.cover);
    }

    // Back, Escape, route selection and the map shortcut have explicitly chosen a different screen.
    static void leaving(WikiScreen screen, Screen next) {
        var job = current;
        if (job == null || job.map != screen) return;
        job.abandoned = true;
        job.destination = null;
        job.returnScreen = next;
        job.uncover();
        if (job.ownsContainer()) {
            job.player.closeContainer();
            job.view = null;
        }
    }

    private void uncover() {
        if (client.gui.overlay() == cover) client.gui.setOverlay(null);
    }

    private boolean ownsContainer() { return view != null && player.containerMenu == view.getMenu(); }

    static boolean tick(Minecraft client, GuideSession session) {
        var job = current;
        if (job == null) return false;
        if (!session.active() || client.player != job.player || client.level != session.level()
                || client.level != job.player.level() || !job.player.isAlive()) {
            job.drop();
            return false;
        }
        job.step();
        return true;
    }

    private void step() {
        var screen = client.gui.screen();
        long now = System.nanoTime();
        var incoming = screen instanceof AbstractContainerScreen<?> container && player.containerMenu == container.getMenu()
                ? container : null;
        if (abandoned) {
            if (incoming != null && (MapWarp.menu.namedMenu(incoming.getTitle().getString()) || MapWarp.menu.inspect(client, incoming))) {
                player.closeContainer();
                if (client.gui.screen() == null && returnScreen != null) client.gui.setScreen(returnScreen);
                drop();
            } else if (now >= deadline || screen != returnScreen && incoming == null) drop();
            return;
        }
        if (clicked) {
            // A server confirmation or completed teleport takes over normally.
            if (!ownsContainer() || screen != map) drop();
            else if (now >= turnDeadline || !origin.equals(player.position())) finish(origin.equals(player.position()));
            return;
        }
        if (incoming != null) {
            // This is the container that replaced our map while its own /warps request was outstanding.
            // Screen ownership is independent of the title font and of when the server fills the slots.
            if (!(incoming.getMenu() instanceof ChestMenu) && !MapWarp.menu.namedMenu(incoming.getTitle().getString())
                    && !MapWarp.menu.inspect(client, incoming)) {
                drop();
                return;
            }
            view = incoming;
            showMap();
        } else if (screen == null) {
            // Servers can close the previous screen before opening or replacing the warp inventory.
            showMap();
        } else if (screen != map) {
            drop();
            return;
        } else {
            focus = map.getFocused();
        }
        if (!ownsContainer()) {
            // A slow reply can arrive after the price lookup times out. Keep the map's screen
            // handoff armed until its reply or the user's explicit exit, without sending another command.
            return;
        }
        if (now >= deadline || destination != null && !origin.equals(player.position())) {
            finish(true);
            return;
        }
        if (!MapWarp.menu.inspect(client, view) || !MapWarp.menu.settled(now)) return;
        var keys = MapWarp.menu.pageKeys();
        if (turningFrom != null && turningFrom.equals(keys)) {
            if (now >= turnDeadline) finish(true);
            return;
        }
        turningFrom = null;
        if (destination != null && keys.contains(MapWarp.key(destination))) {
            int slot = MapWarp.menu.slot(client, view, destination, expected);
            if (slot < 0) {
                MapWarp.changed(MapWarp.key(destination));
                var offer = MapWarp.offer(destination);
                if (!offer.direct()) client.gui.hud.setOverlayMessage(
                        net.minecraft.network.chat.Component.literal(offer.warning()), false);
                finish(true);
                return;
            }
            if (!view.getMenu().getCarried().isEmpty()) { finish(true); return; }
            if (!dispatch(slot, () -> map.acceptWarpClick(destination, confirmed), index -> {
                clicked = true;
                MapBrowser.notify(MapBrowser.Event.WARP_ACTION);
                turnDeadline = now + 2_000_000_000L;
                click(index);
            })) finish(true);
            return;
        }
        int next = MapWarp.menu.page(view, true);
        complete &= MapWarp.menu.completePage(view, pages.isEmpty());
        if (next == -1 && complete && view.getMenu().getCarried().isEmpty()) {
            MapWarp.menu.completeVisit();
        }
        if (next < 0 || !view.getMenu().getCarried().isEmpty() || pages.size() >= 12 || !pages.add(keys)) {
            finish(true);
            return;
        }
        turningFrom = keys;
        turnDeadline = now + 1_200_000_000L;
        click(next);
    }

    static boolean dispatch(int slot, java.util.function.BooleanSupplier accepted, java.util.function.IntConsumer click) {
        if (slot < 0 || !accepted.getAsBoolean()) return false;
        click.accept(slot);
        return true;
    }

    private void click(int slot) {
        client.gameMode.handleContainerInput(view.getMenu().containerId, slot, 0, ContainerInput.PICKUP, player);
    }

    private void showMap() {
        restoring = true;
        client.gui.setScreen(map);
        if (focus != null && map.children().contains(focus)) map.setFocused(focus);
        restoring = false;
        uncover();
    }

    private void finish(boolean returnToMap) {
        if (ownsContainer()) {
            var window = client.getWindow();
            double x = client.mouseHandler.getScaledXPos(window) * window.getScreenWidth() / window.getGuiScaledWidth();
            double y = client.mouseHandler.getScaledYPos(window) * window.getScreenHeight() / window.getGuiScaledHeight();
            restoring = true;
            player.closeContainer();
            if (returnToMap && client.gui.screen() == null) {
                showMap();
                if (client.isWindowActive()) InputConstants.releaseMouse(window, x, y);
            }
        }
        drop();
    }

    private void drop() {
        uncover();
        if (current == this) current = null;
    }

    static void disconnect() { if (current != null) current.drop(); }
}
