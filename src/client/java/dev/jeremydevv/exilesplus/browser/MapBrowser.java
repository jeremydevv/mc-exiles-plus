package dev.jeremydevv.exilesplus.browser;

import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.navigation.SurveyCorridor;
import dev.jeremydevv.exilesplus.poi.PoiRepository;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;

/** The map runs entirely in the regular Minecraft UI. */
public final class MapBrowser {
    static final MapStore STORE = new MapStore();
    public enum Event { OPEN, SHORTCUT, TERRAIN, CHOICE, PREVIEW, INSET, DETAIL, WARP_REQUEST, WARP_ACTION }
    private static Consumer<Event> listener;

    public static void observe(Consumer<Event> observer) { listener = observer; }

    static void notify(Event event) {
        if (listener != null) listener.accept(event);
    }

    public static void outgoingCommand(String command) { MapWarpRefresh.outgoing(command); }

    public static boolean openWarp(ClientPacketListener connection, ClientboundOpenScreenPacket packet) {
        return MapWarpRefresh.open(Minecraft.getInstance(), connection, packet);
    }

    public static boolean closeWarp(ClientPacketListener connection, int containerId) {
        return MapWarpRefresh.closed(Minecraft.getInstance(), connection, containerId);
    }

    public static void warpContents(ClientPacketListener connection, int containerId, int size) {
        var player = Minecraft.getInstance().player;
        if (player != null && player.connection == connection && player.containerMenu.containerId == containerId) {
            MapWarp.menu.contents(player.containerMenu, size);
            warpSlot(connection, containerId);
        }
    }

    public static void warpSlot(ClientPacketListener connection, int containerId) {
        MapWarpRefresh.updated(Minecraft.getInstance(), connection, containerId);
    }

    public static void reloadWarps(net.minecraft.server.packs.resources.ResourceManager resources) {
        MapWarp.menu.loadGlyphs(resources);
    }

    public static void disconnect(Minecraft client) {
        MapWarpRefresh.disconnect();
        MapWarp.menu.clear();
        MapTexture.release(client);
        MapCompass.release();
    }

    private MapBrowser() { }

    public static void update(Minecraft client, GuideSession session) {
        if (!MapWarpRefresh.tick(client, session)) MapWarp.menu.tick(client, session);
        STORE.update(client.gameDirectory.toPath(), session.repository().view().status() == PoiRepository.Status.LOADING);
    }

    public static SurveyCorridor.Source survey() { return STORE.current(); }

    public static boolean isMap(Screen screen) { return screen instanceof WikiScreen; }
    public static boolean hasMatch(Screen screen) { return screen instanceof WikiScreen map && map.hasMatch(); }

    public static void open(Screen parent, GuideSession session) {
        open(parent, session, null);
    }

    public static boolean openMine(Screen parent, GuideSession session, String pointId) {
        var point = session.repository().view().catalog().get(pointId);
        if (point == null || !(point.layer().equals("mines") || point.layer().equals("special"))) return false;
        open(parent, session, point);
        return true;
    }

    private static void open(Screen parent, GuideSession session, WikiPoi point) {
        var client = Minecraft.getInstance();
        var map = new WikiScreen(parent, session, point);
        client.gui.setScreen(map);
        MapWarpRefresh.start(client, session, map, null, -1, null);
        notify(Event.OPEN);
        if (parent == null) notify(Event.SHORTCUT);
    }
}
