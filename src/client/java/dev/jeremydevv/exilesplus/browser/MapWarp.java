package dev.jeremydevv.exilesplus.browser;

import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.GuideRuntime;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.OptionalLong;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;

/** A deliberate map-pin click can request a priced warp or the fixed Wardenfall command. */
public final class MapWarp {
    private static final Pattern LETTER = Pattern.compile("waystone:[a-z]");
    static final MapWarpMenu menu = new MapWarpMenu();
    private static String listCommand = "warps";
    private static String changedKey;

    private MapWarp() { }

    public enum Status { PRICED, UNLOCKED, LOCKED, UNAVAILABLE, NOT_LISTED, UNKNOWN, SPAWN_COMMAND }

    public record Offer(OptionalLong gems, String key, Status status) {
        public Offer(OptionalLong gems, String key) {
            this(gems, key, gems.isPresent() ? Status.PRICED : Status.UNKNOWN);
        }

        public boolean direct() { return status == Status.PRICED && gems.isPresent(); }

        public boolean canCheckPrice() {
            return status == Status.UNKNOWN || status == Status.NOT_LISTED || status == Status.UNLOCKED;
        }

        public String blockedReason() {
            return switch (status) {
                case UNLOCKED -> "Unlocked";
                case LOCKED -> "Locked";
                case UNAVAILABLE -> "Unavailable";
                case NOT_LISTED -> "Not listed";
                case UNKNOWN -> "Unverified";
                case PRICED, SPAWN_COMMAND -> "";
            };
        }

        String warning() {
            String label = key.length() == 1 ? "Mine " + key.toUpperCase(java.util.Locale.ROOT) : key;
            return label + " · " + blockedReason();
        }
    }

    // Direct warps always retain the exact mine. Nearby shortcuts require a separate confirmation.
    static boolean permits(WikiPoi goal, WikiPoi via) {
        return goal == null || !(goal.id().startsWith("waystone:") || key(goal) != null
                || goal.id().startsWith("config:mine-")) || goal.equals(via);
    }

    static String key(WikiPoi point) {
        if (point == null) return null;
        if ("mines".equals(point.layer()) && LETTER.matcher(point.id()).matches()
                && point.icon().equals(point.id().substring(9))) return point.icon();
        if ("warp:spawn".equals(point.id()) && "spawn".equals(point.layer()) && "spawn".equals(point.icon())) return "spawn";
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
        if ("spawn".equals(key)) return new Offer(OptionalLong.empty(), key, Status.SPAWN_COMMAND);
        return key == null ? null : menu.offer(key);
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
        return send(client, session, point, pressed, null);
    }

    static boolean send(Minecraft client, GuideSession session, WikiPoi point, Offer pressed,
                        MapWarpShortcut.Suggestion confirmed) {
        if (pressed == null || !pressed.equals(offer(point))
                || !session.active() || client.player == null || client.level != session.level()
                || !point.equals(session.repository().view().catalog().get(point.id()))
                || !(client.gui.screen() instanceof WikiScreen map)) return false;
        if (pressed.status() == Status.SPAWN_COMMAND) {
            if (confirmed != null || !GuideRuntime.onMineBounds() || client.getConnection() != client.player.connection
                    || client.player.level() != client.level || !client.player.isAlive() || client.player.isSpectator()
                    || client.gui.overlay() != null) return false;
            map.goToSpawn();
            return true;
        }
        if (!pressed.direct()) {
            if (pressed.canCheckPrice())
                return MapWarpRefresh.start(client, session, map, point, -1, null);
            client.gui.hud.setOverlayMessage(net.minecraft.network.chat.Component.literal(pressed.warning()), false);
            return false;
        }
        if (confirmed != null && !confirmed.valid(session.destination(), point, pressed)) return false;
        return MapWarpRefresh.start(client, session, map, point, pressed.gems().getAsLong(), confirmed);
    }

    static void request(Minecraft client) {
        client.player.connection.sendCommand(listCommand);
        MapBrowser.notify(MapBrowser.Event.WARP_REQUEST);
    }

    static void changed(String key) { changedKey = key; }
    public static boolean changed(Offer offer) { return offer.key().equals(changedKey); }
    public static boolean checking() { return MapWarpRefresh.busy(); }
}
