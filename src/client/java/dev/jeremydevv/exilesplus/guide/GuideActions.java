package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.navigation.WalkingGuide;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** All three ways of choosing a place use the same toggle and arrival rules. */
public final class GuideActions {
    static final int ARRIVAL_METRES = 10;
    private GuideActions() { }

    public static boolean isSelected(WikiPoi current, WikiPoi point) {
        return current != null && point != null && current.id().equals(point.id());
    }

    static boolean arrived(WikiPoi point, double x, double y, double z) {
        return point != null && !point.layer().equals("collectible")
                && point.distanceSquared(x, y, z) <= ARRIVAL_METRES * ARRIVAL_METRES;
    }

    public static boolean toggle(GuideSession session, WikiPoi place) {
        if (!session.active() || place == null) return false;
        if (isSelected(session.destination(), place)) {
            session.stop();
            return true;
        }
        if (!session.select(place)) return false;
        if (!session.settings().trail()) session.preferences().change(s -> s.trail() ? s : s.toggleTrail());
        return true;
    }

    static WikiPoi checkArrival(GuideSession session, Minecraft client, WalkingGuide trail) {
        var place = session.destination();
        var player = client.player;
        if (player != null && arrived(place, player.getX(), player.getY(), player.getZ())
                && (!session.settings().trail() || trail.withinWalkingDistance(ARRIVAL_METRES))) {
            session.stop();
            trail.clear();
            client.gui.hud.setOverlayMessage(Component.translatable("exiles_plus.route.arrived")
                    .append(" · " + PoiNames.display(place)), false);
            return null;
        }
        return place;
    }
}
