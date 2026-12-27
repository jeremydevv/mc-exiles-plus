package dev.jeremydevv.exilesplus.navigation;

import dev.jeremydevv.exilesplus.navigation.RoutePlanner.Position;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.List;

/** Survey legs can change the expected elevation while mine and arrival checks follow the trip. */
final class RoutePolicy {
    private final Position target;
    private final Position legStart;
    private final Position legTarget;
    private final boolean surveyed;
    private final boolean mining;
    private final List<WikiPoi> mines;
    private final double length;

    RoutePolicy(Position origin, Position target, WikiPoi destination, List<WikiPoi> nearby) {
        this(origin, target, destination, nearby, null, null);
    }

    RoutePolicy(Position tripStart, Position finalTarget, WikiPoi destination, List<WikiPoi> nearby,
                Position legStart, Position legTarget) {
        target = finalTarget;
        surveyed = legStart != null && legTarget != null;
        this.legStart = surveyed ? legStart : tripStart;
        this.legTarget = surveyed ? legTarget : finalTarget;
        this.mining = isMine(destination);
        this.mines = nearby.stream().filter(RoutePolicy::isMine)
                .filter(m -> !m.id().equals(destination.id())).toList();
        length = Math.max(1, Math.hypot(this.legTarget.x() - this.legStart.x(), this.legTarget.z() - this.legStart.z()));
    }

    static boolean isMine(WikiPoi place) {
        return place.layer().equals("mines") || place.layer().equals("special");
    }

    boolean canEndPartial(Position p, boolean covered) {
        if (mining && Math.hypot(target.x() - p.x(), target.z() - p.z()) <= 32) return true;
        // Never point into a tunnel or stop at the bottom of a mine on the strength
        // of a heading alone. A completed route can still cross a verified passage.
        if (covered) return false;
        for (WikiPoi mine : mines) {
            double dx = p.x() + .5 - mine.x(), dz = p.z() + .5 - mine.z();
            if (dx * dx + dz * dz < 18 * 18 && p.surfaceY() < mine.y() + 3) return false;
        }
        return true;
    }

    /** Negative forbids a transition. Positive values are extra cost in tenths of a block. */
    int cost(Position from, Position next, boolean road, boolean cover) {
        double y = next.surfaceY();
        double remaining = Math.hypot(target.x() - next.x(), target.z() - next.z());
        double change = y - from.surfaceY();
        boolean approach = remaining <= 14 && Math.abs(y - target.surfaceY()) <= 5;
        boolean enteringTarget = mining && remaining <= 32;
        double legRemaining = surveyed ? Math.hypot(legTarget.x() - next.x(), legTarget.z() - next.z()) : remaining;
        double lower = Math.min(legTarget.surfaceY(), legStart.surfaceY());
        double expected = legStart.surfaceY() + Math.min(0, legTarget.surfaceY() - legStart.surfaceY())
                * Math.clamp(1 - legRemaining / length, 0, 1);
        // A succession of one-block descents into a pit is not a shortcut to the other rim.
        // Preserve the ability to walk back out if the player is already below the safe band.
        // A surveyed route can cross an open valley between two high waypoints.
        // Retain the descent limits under cover and the mine checks below.
        if (!enteringTarget && change < 0 && (!surveyed || cover) && (y < lower - 2.0
                || (!approach && y < expected - 3.0 && (!road || cover)))) return -1;
        int extra = 0;
        if (!enteringTarget && !approach) {
            if (y < expected - 1) extra += (int) Math.min(road && !cover ? 6 : 48, (expected - y) * 6);
            if (cover) extra += road ? 3 : 11;
            if (change < 0 && cover && !road) extra += 24;
        }
        for (int i = 0; i < mines.size(); i++) {
            WikiPoi mine = mines.get(i);
            double dx = next.x() + .5 - mine.x(), dz = next.z() + .5 - mine.z();
            double d2 = dx * dx + dz * dz;
            if (d2 > 26 * 26 || y > mine.y() + 7 || y < mine.y() - 30) continue;
            // A public pin approximates an entrance, not an exact polygon. Keep bridges above it
            // and final approaches to a camp that shares the same area traversable.
            if (enteringTarget || approach && !cover && Math.abs(y - target.surfaceY()) <= 2) continue;
            double px = from.x() + .5 - mine.x(), pz = from.z() + .5 - mine.z();
            boolean inward = d2 < px * px + pz * pz;
            if (d2 < 18 * 18 && change < 0 && (cover || inward && (!road || y < mine.y() - 1))) return -1;
            if (d2 < 12 * 12 && y < mine.y() - 2 && inward && change <= 0 && cover) return -1;
            extra += (d2 < 14 * 14 ? 22 : 7) + (cover ? 12 : 0);
        }
        return extra;
    }
}
