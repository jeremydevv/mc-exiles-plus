package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.poi.GuideSettings;
import dev.jeremydevv.exilesplus.poi.PoiCatalog;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class MarkerSet {
    record Marker(WikiPoi point, double squared, boolean selected) {
        int metres() { return (int) Math.round(Math.sqrt(squared)); }
    }
    static final int LIMIT = 64;

    private MarkerSet() { }

    static int opacity(double squaredMetres) {
        if (squaredMetres <= GuideActions.ARRIVAL_METRES * GuideActions.ARRIVAL_METRES) return 0;
        if (squaredMetres >= 15 * 15) return 255;
        double t = (Math.sqrt(squaredMetres) - GuideActions.ARRIVAL_METRES) / (15 - GuideActions.ARRIVAL_METRES);
        return (int) Math.round(255 * t * t * (3 - 2 * t));
    }

    static int fade(int color, int alpha) {
        return ((color >>> 24) * alpha / 255) << 24 | (color & 0x00ffffff);
    }

    static boolean withinLimit(double squaredMetres) {
        return squaredMetres <= GuideSettings.MAX_RADIUS * GuideSettings.MAX_RADIUS;
    }

    static List<Marker> nearby(PoiCatalog catalog, GuideSettings settings, WikiPoi selected,
                               double x, double y, double z) {
        if (!settings.markers()) return List.of();
        int radiusSquared = settings.radius() * settings.radius();
        var candidates = new ArrayList<Marker>();
        for (WikiPoi point : catalog.points()) {
            double squared = point.distanceSquared(x, y, z);
            if (!withinLimit(squared)) continue;
            boolean focus = point.equals(selected);
            if (focus || squared <= radiusSquared && settings.includes(point)) {
                candidates.add(new Marker(point, squared, focus));
            }
        }
        candidates.sort(Comparator.comparingDouble(m -> m.selected() ? -1.0 : m.squared()));
        return candidates.subList(0, Math.min(candidates.size(), LIMIT));
    }
}
