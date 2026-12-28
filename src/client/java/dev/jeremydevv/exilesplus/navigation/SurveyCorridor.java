package dev.jeremydevv.exilesplus.navigation;

import dev.jeremydevv.exilesplus.navigation.RoutePlanner.Position;
import dev.jeremydevv.exilesplus.poi.PoiCatalog;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;

/** A trip's ordered survey cells. Only the live planner can turn a hint into a walking step. */
public final class SurveyCorridor {
    @FunctionalInterface
    public interface Source {
        default Position surveyGoal(Position start, Position destination, WikiPoi approach) { return destination; }
        default boolean swimsTo(Position goal) { return false; }
        List<Position> plan(Position start, Position goal, WikiPoi spawn, List<Position> avoid);
    }

    public static WikiPoi spawn(PoiCatalog catalog) {
        return catalog.points().stream().filter(p -> p.layer().equals("spawn")).findFirst().orElse(null);
    }

    /** The wiki places flight stops at the mines. Match published IDs (some stops serve
     * several mines), never a nearby unrelated pin or a flight line. */
    public static WikiPoi walkingApproach(PoiCatalog catalog, WikiPoi goal) {
        if (goal == null || !(goal.layer().equals("mines") || goal.layer().equals("special"))) return null;
        String id = goal.id();
        String stop;
        if (id.startsWith("waystone:")) stop = id.substring("waystone:".length());
        else if (id.startsWith("elder:prestige-")) stop = "elder_" + id.substring("elder:prestige-".length());
        else return null;
        var direct = catalog.get("flight:" + stop);
        if (direct != null && direct.layer().equals("flight")) return direct;
        for (var point : catalog.points()) {
            if (point.layer().equals("flight") && point.id().startsWith("flight:")
                    && List.of(point.id().substring(7).split("\\+")).contains(stop)) return point;
        }
        return null;
    }

    private Source source;
    private FutureTask<List<Position>> pending;
    private Position requestedFrom;
    private long planningSince;
    private List<Position> path = List.of();
    private final List<Position> avoid = new ArrayList<>(3);
    private int cursor, failures;
    private Position handoff, departure, probeFrom;
    private int probeIndex = -1, rejoinIndex = -1;
    private boolean guided, localApproach;

    boolean source(Source updated) {
        if (source == updated) return false;
        clear();
        source = updated;
        return true;
    }

    void clear() {
        avoid.clear();
        resetPath();
    }

    private void resetPath() {
        handoff = departure = probeFrom = null;
        probeIndex = rejoinIndex = -1;
        localApproach = false;
        guided = false;
        if (pending != null) pending.cancel(true);
        pending = null;
        requestedFrom = null;
        path = List.of();
        cursor = failures = 0;
    }

    boolean localApproach() { return localApproach; }

    boolean pending() { return pending != null; }

    boolean update(double x, double y, double z, Position goal, WikiPoi spawn) {
        return update(x, y, z, goal, spawn, null);
    }

    boolean update(double x, double y, double z, Position goal, WikiPoi spawn, WikiPoi approach) {
        if (source == null) return false;
        if (pending == null && path.isEmpty() && requestedFrom != null
                && (Math.hypot(x - requestedFrom.x(), z - requestedFrom.z()) > 24
                    || Math.abs(y - requestedFrom.surfaceY()) > 7)) resetPath();
        if (requestedFrom == null) {
            var from = new Position((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
            requestedFrom = from;
            Source map = source;
            var exclusions = List.copyOf(avoid);
            Position surface = map.surveyGoal(from, goal, approach);
            localApproach = surface == null;
            if (localApproach) return false;
            planningSince = System.nanoTime();
            pending = new FutureTask<>(() -> map.plan(from, surface, spawn, exclusions));
            Thread.ofVirtual().name("Exiles+ survey corridor").start(pending);
        }
        if (pending == null) return false;
        if (!pending.isDone()) {
            if (System.nanoTime() - planningSince >= 8_000_000_000L) {
                pending.cancel(true);
                pending = null;
            }
            return false;
        }
        path = pending.state() == Future.State.SUCCESS ? pending.resultNow() : List.of();
        pending = null;
        if (path.isEmpty() && distance(requestedFrom, goal) <= 80) localApproach = true;
        if (!path.isEmpty() && !nearFloor(requestedFrom, path.getFirst(), 1.5))
            departure = path.getFirst();
        return !path.isEmpty();
    }

    Position next(Position from, Position destination) {
        guided = false;
        if (path.isEmpty()) return destination;
        if (departure != null) {
            if (horizontalSquared(from, departure) > 2.25 || Math.abs(from.surfaceY() - departure.surfaceY()) > 2) {
                guided = true;
                return departure;
            }
            departure = null;
        }
        if (handoff != null) {
            // A checked local crossing can take the walker into a different survey component.
            if (horizontalSquared(handoff, from) >= 16 * 16) resetPath();
            return destination;
        }
        if (rejoinIndex >= 0 && nearFloor(from, path.get(rejoinIndex), 4)) {
            cursor = rejoinIndex;
            rejoinIndex = -1;
        }
        // Compare only the part of the corridor the player could have followed since the last leg.
        // A globally nearest cell might be on the far side of the same switchback.
        int best = cursor;
        double nearest = Double.MAX_VALUE;
        for (int i = Math.max(0, cursor - 16); i < Math.min(path.size(), cursor + 33); i++) {
            Position p = path.get(i);
            double vertical = Math.abs(p.surfaceY() - from.surfaceY());
            double distance = horizontalSquared(from, p) + vertical * vertical;
            if (distance < nearest) {
                nearest = distance;
                best = i;
            }
        }
        cursor = best;
        if (nearest > 24 * 24) {
            if (horizontalSquared(from, requestedFrom) > 20 * 20) resetPath();
            return destination;
        }
        // A false surface in the 2 m survey may resolve at a shorter or longer live leg.
        // On the last attempt let the local search aim directly at the real pin.
        if (failures == 3) return destination;
        int lookAhead = failures == 1 ? 16 : failures == 2 ? 48 : 32;
        int end = best;
        double distance = 0;
        while (end + 1 < path.size() && distance < lookAhead) {
            distance += Math.sqrt(horizontalSquared(path.get(end), path.get(end + 1)));
            end++;
        }
        // Preserve significant bends, even when the two sides are only a few blocks apart.
        int bend = end;
        double deviation = 5 * 5;
        for (int i = best + 1; i < end; i++) {
            double d = distanceToSegment(path.get(i), path.get(best), path.get(end));
            if (d > deviation) {
                bend = i;
                deviation = d;
            }
        }
        Position waypoint = path.get(bend);
        guided = true;
        if (bend == path.size() - 1) {
            if (nearFloor(waypoint, destination, 8)) return destination;
            if (nearFloor(from, waypoint, 2)) {
                handoff = from;
                guided = false;
                return destination;
            }
        }
        return waypoint;
    }

    // Across a river the survey may lead away toward a distant bridge. Look for the
    // far bank on that same corridor and let loaded blocks decide which crossing wins.
    Position crossingProbe(Position from, Position waypoint, Position destination) {
        probeIndex = -1;
        if (!guided || departure != null || failures != 0 || rejoinIndex >= 0
                || probeFrom != null && nearFloor(from, probeFrom, 14)) return null;
        double travelled = 0;
        for (int i = cursor + 1; i < Math.min(path.size(), cursor + 129); i++) {
            Position cell = path.get(i);
            travelled += distance(path.get(i - 1), cell);
            double direct = distance(from, cell);
            if (direct >= 8 && direct <= 32 && travelled > direct * 2 + 10 && !cell.equals(waypoint))
                probeIndex = i;
        }
        // A partial survey can stop on the takeoff bank, leaving no far-bank cell
        // in the corridor to try. A nearby real pin is also a candidate for a
        // complete collision-checked crossing. Keep the surveyed fallback on failure.
        double directToPin = distance(from, destination);
        if (!destination.equals(waypoint) && directToPin <= 32
                && (travelled > 1.5 * directToPin + 8 || !nearFloor(path.getLast(), destination, 3))) {
            probeFrom = from;
            probeIndex = -1;
            return destination;
        }
        if (probeIndex < 0) return null;
        probeFrom = from;
        return path.get(probeIndex);
    }

    void crossed() {
        rejoinIndex = probeIndex;
        probeIndex = -1;
    }

    boolean swimsTo(Position goal) { return source != null && source.swimsTo(goal); }

    boolean joining() { return departure != null; }

    boolean guided() { return guided; }

    void missed(WalkingTerrain terrain, Position from, Position attempted) {
        if (path.isEmpty()) return;
        failures = (failures + 1) % 4;
        if (departure != null && failures >= 2) {
            // A nearby graph component can lie across a real wall. Retain local routing
            // until the walker moves far enough to request a fresh survey departure.
            path = List.of();
            departure = null;
            guided = false;
            return;
        }
        if (failures != 2 || avoid.size() >= 3 || !guided) return;
        // Only change this trip. The same map cell can describe a roof and a road below it.
        // Look for a loaded mismatch along the failed leg before choosing a different crossing.
        for (int i = cursor; i < Math.min(cursor + 25, path.size()); i++) {
            Position cell = path.get(i);
            if (horizontalSquared(from, cell) > 6 * 6 && terrain.surveyMismatch(cell)
                    && avoid.stream().noneMatch(p -> horizontalSquared(p, cell) <= 6 * 6)) {
                avoid.add(cell);
                resetPath();
                return;
            }
            if (cell.equals(attempted)) break;
        }
    }
    void advanced() { failures = 0; }

    private static double distance(Position a, Position b) {
        return Math.sqrt(a.distanceSquared(b.x() + .5, b.surfaceY(), b.z() + .5));
    }

    private static boolean nearFloor(Position a, Position b, double radius) {
        return Math.abs(a.surfaceY() - b.surfaceY()) <= 2 && horizontalSquared(a, b) <= radius * radius;
    }

    private static double horizontalSquared(Position a, Position b) {
        double dx = a.x() - b.x(), dz = a.z() - b.z();
        return dx * dx + dz * dz;
    }

    private static double distanceToSegment(Position p, Position a, Position b) {
        double dx = b.x() - a.x(), dz = b.z() - a.z();
        double px = p.x() - a.x(), pz = p.z() - a.z();
        double lengthSquared = dx * dx + dz * dz;
        double t = lengthSquared == 0 ? 0 : Math.clamp((px * dx + pz * dz) / lengthSquared, 0, 1);
        double offsetX = px - dx * t, offsetZ = pz - dz * t;
        return offsetX * offsetX + offsetZ * offsetZ;
    }
}
