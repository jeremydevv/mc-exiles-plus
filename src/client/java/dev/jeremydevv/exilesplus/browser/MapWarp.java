package dev.jeremydevv.exilesplus.browser;

import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.OptionalLong;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;

/** Only a deliberate map-pin click submits a destination from the server's priced inventory. */
public final class MapWarp {
    private static final Pattern LETTER = Pattern.compile("waystone:[a-z]");
    static final MapWarpMenu menu = new MapWarpMenu();
    private static String listCommand = "warps";
    private static String changedKey;

    private MapWarp() { }

    public record Offer(OptionalLong gems, String key) {
        public boolean direct() { return gems.isPresent(); }
    }

    static String key(WikiPoi point) {
        if (point == null) return null;
        if ("mines".equals(point.layer()) && LETTER.matcher(point.id()).matches()
                && point.icon().equals(point.id().substring(9))) return point.icon();
        if ("spawn".equals(point.layer()) && "warp:spawn".equals(point.id())) return "spawn";
        if (!"special".equals(point.layer())) return null;
        return switch (point.id()) {
            case "waystone:delve" -> "delve";
            case "waystone:echo" -> "echo";
            case "waystone:deadlands" -> "deadlands";
            default -> null;
        };
    }

    static Offer offer(WikiPoi point) {
        String key = key(point);
        return key == null ? null : new Offer(menu.price(key), key);
    }

    static void inspect(Minecraft client, GuideSession session) {
        listCommand = "warps";
        changedKey = null;
        if (!session.active() || client.player == null || client.level != session.level()) return;
        var connection = client.player.connection;
        var tree = connection.commandSuggestions();
        if (tree == null) return;
        var root = tree.parse("warps", connection.getSuggestionsProvider()).parseResults().getContext().getRootNode();
        if (root.getChild("warps") == null && root.getChild("warp") != null) listCommand = "warp";
    }

    static boolean send(Minecraft client, GuideSession session, WikiPoi point, Offer pressed) {
        if (pressed == null || !pressed.direct() || !pressed.equals(offer(point))
                || !session.active() || client.player == null || client.level != session.level()
                || !point.equals(session.repository().view().catalog().get(point.id()))
                || !(client.gui.screen() instanceof WikiScreen map)) return false;
        return MapWarpRefresh.start(client, session, map, point, pressed.gems().getAsLong());
    }

    static void request(Minecraft client) {
        client.player.connection.sendCommand(listCommand);
        MapBrowser.notify(MapBrowser.Event.WARP_REQUEST);
    }

    static void changed(String key) { changedKey = key; }
    public static boolean changed(Offer offer) { return offer.key().equals(changedKey); }
    public static boolean checking() { return MapWarpRefresh.busy(); }
}
