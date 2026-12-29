package dev.jeremydevv.exilesplus.browser;

import dev.jeremydevv.exilesplus.navigation.RoutePlanner.Position;
import dev.jeremydevv.exilesplus.poi.PoiCatalog;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.FutureTask;

/** A route preview owns its offer. Price and position are checked again before any warp. */
final class MapWarpShortcut {
    record Candidate(WikiPoi mine, MapWarp.Offer offer) { }
    record Suggestion(WikiPoi goal, MapWarp.Offer target, Candidate candidate, int walkingBlocks) {
        boolean nearby() { return !goal.equals(candidate.mine); }

        boolean valid(WikiPoi selected, WikiPoi arrival, MapWarp.Offer actual) {
            return goal.equals(selected) && candidate.mine.equals(arrival)
                    && candidate.offer.direct() && candidate.offer.equals(actual)
                    && permits(goal, target, arrival);
        }
    }

    private static boolean permits(WikiPoi goal, MapWarp.Offer target, WikiPoi arrival) {
        if (MapWarp.permits(goal, arrival)) return true;
        return target != null && target.status() == MapWarp.Status.LOCKED
                && target.key().equals(MapWarp.key(goal)) && target.key().length() == 1
                && "mines".equals(arrival.layer()) && MapWarp.key(arrival) != null;
    }

    private final FutureTask<Suggestion> search;
    private long pressed;
    private boolean consumed, confirmingNearby;

    MapWarpShortcut(MapGround ground, PoiCatalog catalog, WikiPoi goal, double x, double z) {
        // Prices belong to the client thread. Only the immutable offers and terrain reach the worker.
        var offers = catalog.points().stream().filter(p -> MapWarp.key(p) != null)
                .map(p -> new Candidate(p, MapWarp.offer(p))).toList();
        search = new FutureTask<>(() -> choose(ground, offers, goal, x, z));
        Thread.ofVirtual().name("Exiles+ warp approach").start(search);
    }

    static Suggestion choose(MapGround map, List<Candidate> offers, WikiPoi goal, double x, double z) {
        double walk = Math.hypot(x - goal.x(), z - goal.z());
        if (walk < 96) return null;
        var target = offers.stream().filter(c -> c.mine.equals(goal)).map(Candidate::offer)
                .findFirst().orElse(null);
        var ordered = offers.stream().filter(c -> c.offer.direct() && permits(goal, target, c.mine))
                .sorted(Comparator.comparingDouble(c -> c.mine.distanceSquared(goal.x(), goal.y(), goal.z())))
                .toList();
        Suggestion best = null;
        for (var candidate : ordered) {
            if (Thread.currentThread().isInterrupted()) return null;
            var mine = candidate.mine;
            int distance = 0;
            if (!mine.id().equals(goal.id())) {
                double lower = Math.hypot(mine.x() - goal.x(), mine.z() - goal.z());
                if (map == null || lower + 64 > walk || best != null && lower > best.walkingBlocks + 4) continue;
                int from = map.index(mine.x(), mine.z());
                if (from < 0 || Math.abs(map.height(from) + 1 - mine.y()) > 5) continue;
                var steps = map.plan(position(mine), position(goal), null, List.of());
                if (steps.isEmpty()) continue;
                Position end = steps.getLast();
                if (map.index(end.x(), end.z()) != map.index(goal.x(), goal.z())
                        || Math.abs(end.surfaceY() - goal.y()) > 5) continue;
                double length = 0;
                for (int i = 1; i < steps.size(); i++) {
                    Position a = steps.get(i - 1), b = steps.get(i);
                    length += Math.sqrt(a.distanceSquared(b.x() + .5, b.surfaceY(), b.z() + .5));
                }
                distance = (int) Math.ceil(length);
            }
            if (distance + 64 > walk) continue;
            if (best == null || distance < best.walkingBlocks || distance == best.walkingBlocks
                    && candidate.offer.gems().getAsLong() < best.candidate.offer.gems().getAsLong())
                best = new Suggestion(goal, target, candidate, distance);
        }
        return best;
    }

    private static Position position(WikiPoi point) {
        return new Position((int) Math.floor(point.x()), (int) Math.floor(point.y()), (int) Math.floor(point.z()));
    }

    boolean ready() { return search.isDone(); }
    Suggestion suggestion() {
        return search.state() == java.util.concurrent.Future.State.SUCCESS ? search.resultNow() : null;
    }
    void cancel() { search.cancel(true); release(); }
    boolean confirmingNearby() { return confirmingNearby; }
    void reviewNearby() { confirmingNearby = true; }
    void press(long now, boolean nearby) {
        if (consumed || pressed != 0) return;
        if (nearby && !confirmingNearby) {
            reviewNearby();
            return;
        }
        pressed = now;
    }
    void release() { pressed = 0; }
    boolean holding() { return pressed != 0; }
    boolean confirm(long now) {
        if (consumed || pressed == 0 || now - pressed < 900_000_000L) return false;
        consumed = true;
        release();
        return true;
    }
}
