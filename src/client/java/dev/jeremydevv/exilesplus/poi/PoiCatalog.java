package dev.jeremydevv.exilesplus.poi;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A single publication unit. Never expose a partly refreshed marker list. */
public final class PoiCatalog {
    public static final PoiCatalog EMPTY = new PoiCatalog(List.of());
    private final List<WikiPoi> points;
    private final Map<String, WikiPoi> byId;
    private final Map<Location, WikiPoi> byLocation;

    public record Location(String name, long x, long y, long z) { }

    public PoiCatalog(List<WikiPoi> points) {
        if (points.size() > 4096) throw new IllegalArgumentException("Unexpected map size");
        this.points = List.copyOf(points);
        var index = new HashMap<String, WikiPoi>();
        var locations = new HashMap<Location, WikiPoi>();
        for (WikiPoi point : points) {
            if (index.put(point.id(), point) != null) throw new IllegalArgumentException("Duplicate location ID");
            // The wiki shows rounded coordinates. Duplicate names at different camps are common.
            var key = new Location(point.name(), Math.round(point.x()), Math.round(point.y()), Math.round(point.z()));
            if (locations.containsKey(key)) locations.put(key, null);
            else locations.put(key, point);
        }
        byId = Map.copyOf(index);
        byLocation = locations;
    }

    public List<WikiPoi> points() { return points; }
    public boolean empty() { return points.isEmpty(); }
    public WikiPoi get(String id) { return id == null ? null : byId.get(id); }
    public WikiPoi resolve(Location location) { return byLocation.get(location); }
}
