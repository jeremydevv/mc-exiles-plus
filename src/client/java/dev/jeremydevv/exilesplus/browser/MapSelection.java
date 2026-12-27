package dev.jeremydevv.exilesplus.browser;

import dev.jeremydevv.exilesplus.guide.GuideActions;
import dev.jeremydevv.exilesplus.guide.PoiSearch;
import dev.jeremydevv.exilesplus.poi.GuideSettings;
import dev.jeremydevv.exilesplus.poi.PoiCatalog;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** The hit targets are the actual rendered pins. Narrow searches also reveal hidden locations. */
final class MapSelection {
    record Pin(WikiPoi point, int x, int y, boolean compact, boolean selected, int radius) { }
    final List<WikiPoi> matches;
    private final int radius;
    private final WikiPoi destination;
    private final List<Pin> pins = new ArrayList<>();

    MapSelection(PoiCatalog catalog, GuideSettings settings, WikiPoi destination, String query) {
        this(catalog, settings, destination, query.isBlank() ? null : PoiSearch.find(catalog, query, null, null));
    }

    MapSelection(PoiCatalog catalog, GuideSettings settings, WikiPoi destination, PoiSearch.Results results) {
        this.destination = destination;
        var priority = Comparator.comparingInt(this::priority);
        matches = results == null ? catalog.points().stream()
                .filter(p -> settings.includes(p) || GuideActions.isSelected(destination, p))
                .sorted(priority).toList() : results.sorted(priority);
        radius = results == null || matches.size() > MapPinLayout.LIMIT ? 7 : matches.size() <= 3 ? 13 : 10;
    }

    private int priority(WikiPoi p) {
        if (GuideActions.isSelected(destination, p)) return -1;
        return switch (p.layer()) {
            case "spawn" -> 0;
            case "mines", "special", "boss" -> 1;
            case "flight", "portal" -> 2;
            case "npc" -> 3;
            default -> 4;
        };
    }

    void focus(MapViewport view) {
        if (matches.isEmpty()) return;
        double x0 = Double.POSITIVE_INFINITY, z0 = x0, x1 = -x0, z1 = x1;
        for (var p : matches) {
            x0 = Math.min(x0, p.x()); x1 = Math.max(x1, p.x());
            z0 = Math.min(z0, p.z()); z1 = Math.max(z1, p.z());
        }
        view.fit(x0, z0, x1, z1, 2.5);
    }

    void layout(MapViewport view, int width, int height) {
        layout(view, width, height, Math.min(267, width - 47), 45, -100, -100);
    }

    void layout(MapViewport view, int width, int height, int panelRight, int panelBottom, int playerX, int playerY) {
        pins.clear();
        if (matches.isEmpty()) return;
        if (radius > 7) {
            var badges = new MapPinLayout(width, height, radius, panelRight, panelBottom, playerX, playerY);
            for (var p : matches) {
                var spot = badges.place(view.screenX(p.x()), view.screenY(p.z()));
                pins.add(new Pin(p, spot.x(), spot.y(), false, GuideActions.isSelected(destination, p), radius));
            }
            return;
        }
        int spacing = Math.max(2 * radius + 1, view.scale() < .25 ? 20 : 15);
        int stride = Math.ceilDiv(width, spacing) + 3;
        // One full badge per cell, checked against all eight neighbors. Smaller dots
        // retain their exact positions so the complete catalog stays visible at overview.
        Pin[] occupied = new Pin[stride * (Math.ceilDiv(height, spacing) + 3)];
        for (var p : matches) {
            int x = view.screenX(p.x()), y = view.screenY(p.z());
            if (x < 0 || x >= width || y < 0 || y >= height) continue;
            int index = (y / spacing + 1) * stride + x / spacing + 1;
            boolean compact = false;
            for (int i=-1; i<=1 && !compact; i++) for (int j=-1; j<=1; j++) {
                var other = occupied[index + i * stride + j];
                if (other != null && Math.abs(other.x - x) < spacing && Math.abs(other.y - y) < spacing) {
                    compact = true;
                    break;
                }
            }
            var pin = new Pin(p, x, y, compact, GuideActions.isSelected(destination, p), compact ? 3 : radius);
            pins.add(pin);
            if (!compact) occupied[index] = pin;
        }
    }

    List<Pin> pins() { return pins; }

    Pin pick(double x, double y) {
        Pin best = null;
        double distance = Double.MAX_VALUE;
        for (int i = 0; i < pins.size(); i++) {
            Pin pin = pins.get(i);
            double dx = x - pin.x, dy = y - pin.y;
            int radius = pin.radius;
            if (Math.abs(dx) > radius || Math.abs(dy) > radius) continue;
            if (best != null && !best.compact && pin.compact) continue;
            double d = dx * dx + dy * dy;
            if (d < distance || best != null && best.compact && !pin.compact) {
                best = pin;
                distance = d;
            }
        }
        return best;
    }

    static boolean dragged(double x, double y, double cx, double cy) {
        return (x - cx) * (x - cx) + (y - cy) * (y - cy) >= 9;
    }
}
