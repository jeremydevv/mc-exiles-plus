package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.Locale;

/** Keep wiki names and coordinates untouched for map matching. Format only the player-facing label. */
public final class PoiNames {
    private PoiNames() { }

    public static String display(WikiPoi point) {
        String role = point.sub().strip();
        if (!point.layer().equals("npc") || role.isEmpty()
                || !(point.icon().equals("npc-buy") || point.icon().equals("npc-sell")
                || point.type().equalsIgnoreCase("Shop") || point.type().equalsIgnoreCase("Buyer"))) {
            return point.label();
        }
        String name = point.name().strip();
        if (name.startsWith("?") || role.equalsIgnoreCase(name)) return role;
        if (role.startsWith("?")) return name;
        return role + " - " + name;
    }

    public static boolean matches(WikiPoi point, String folded) {
        return folded.startsWith("#") ? point.layer().equals(folded.substring(1))
                : point.matches(folded) || display(point).toLowerCase(Locale.ROOT).contains(folded)
                || PoiFacts.forPoint(point).contains(folded);
    }
}
