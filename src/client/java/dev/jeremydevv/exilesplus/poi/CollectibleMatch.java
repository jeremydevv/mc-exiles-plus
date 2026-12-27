package dev.jeremydevv.exilesplus.poi;

import dev.jeremydevv.exilesplus.poi.Collectibles.Entry;
import java.util.List;

/** Match the actual item before falling back to a click, nameplate or the player's position. */
public final class CollectibleMatch {
    public record Spot(double x, double y, double z) {
        public double distance(Spot other) {
            double dx = x - other.x, dy = y - other.y, dz = z - other.z;
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
    }
    public record Model(CollectibleKind kind, Spot at) { }
    public record Target(Entry known, Model model) {
        public Entry resolve(Collectibles book) {
            if (known != null) return known;
            if (model == null) return null;
            var p = model.at;
            return book.discover(new Collectibles.Discovery(model.kind, (int) Math.floor(p.x),
                    (int) Math.floor(p.y), (int) Math.floor(p.z)));
        }
    }

    private final Collectibles book;
    private List<Model> models = List.of();
    private Spot clicked;
    private WikiPoi anchored;
    private Spot resolved;
    private long clickTick;
    private static final int CLICK_LIFETIME = 40;

    public CollectibleMatch(Collectibles book) { this.book = book; }
    public void models(List<Model> visible) {
        if (visible.equals(models)) return;
        models = List.copyOf(visible);
        anchored = null;
    }
    public void click(Spot spot, long tick) { clicked = spot; clickTick = tick; }
    public void clear() { models = List.of(); clicked = null; anchored = null; resolved = null; }

    /** Never filter found items here. Repeated evidence must still point at the same location. */
    public Target message(Spot player, long tick) {
        Spot hit = clicked;
        clicked = null;
        if (hit != null && tick >= clickTick && tick - clickTick <= CLICK_LIFETIME && player.distance(hit) <= 7) {
            return match(hit, false, 2.8, .48);
        }
        return match(player, false, 4.8, 1.75);
    }

    public Target label(Spot label) { return match(label, true, 2.65, .52); }

    private Target match(Spot at, boolean label, double radius, double margin) {
        double best = Double.POSITIVE_INFINITY, second = best;
        Model model = null;
        for (Model m : models) {
            double distance = distance(at, m.at.x, m.at.y, m.at.z, label);
            if (distance < best) {
                second = best;
                best = distance;
                model = m;
            } else if (distance < second) second = distance;
        }
        if (model != null && best <= radius) {
            // Some servers remove the clicked model before sending the confirmation. A different
            // visible model must not steal an exact click or nameplate at a neighbouring known pin.
            if (best > .85 && (label || radius < 3)) {
                var hit = known(at, null, label, .65, margin);
                if (hit != null) return hit;
            }
            if (second - best < margin) return null;
            return known(model.at, model, false, 3.25, .34);
        }
        return known(at, null, label, radius, margin);
    }

    private Target known(Spot at, Model model, boolean label, double radius, double margin) {
        Entry closest = null;
        double best = Double.POSITIVE_INFINITY, second = best;
        for (var e : book.entries()) {
            if (model != null && e.kind() != model.kind) continue;
            // Stored waypoints are block coordinates. A display can be at the block center or corner.
            double distance = Math.min(distance(at, e.x() + .5, e.y(), e.z() + .5, label),
                    distance(at, e.x(), e.y(), e.z(), label));
            if (distance < best) {
                second = best;
                best = distance;
                closest = e;
            } else if (distance < second) second = distance;
        }
        if (best > radius) return model == null ? null : new Target(null, model);
        return second - best < margin ? null : new Target(closest, model);
    }

    private static double distance(Spot at, double x, double y, double z, boolean label) {
        double dx = at.x - x, dy = at.y - y, dz = at.z - z;
        if (label) {
            if (dy < -1.5 || dy > 4) return Double.POSITIVE_INFINITY;
            dy = Math.max(0, Math.abs(dy - 1.25) - 1);
        }
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    public Spot anchor(WikiPoi point) {
        if (point == null || !point.layer().equals("collectible")) return null;
        if (anchored == point) return resolved;
        anchored = point;
        resolved = findAnchor(point);
        return resolved;
    }

    private Spot findAnchor(WikiPoi point) {
        for (var m : models) {
            if (point.distanceSquared(m.at.x, m.at.y, m.at.z) > 12) continue;
            var target = known(m.at, m, false, 3.25, .34);
            if (target != null && target.known != null && target.known.id().equals(point.id())) return m.at;
        }
        return null;
    }
}
