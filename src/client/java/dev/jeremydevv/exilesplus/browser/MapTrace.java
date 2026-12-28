package dev.jeremydevv.exilesplus.browser;

import dev.jeremydevv.exilesplus.browser.MapRoute.Point;
import dev.jeremydevv.exilesplus.navigation.RoutePlanner.Position;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;

/** Bounded, nonblocking preview. The detached survey never supplies live movement steps. */
final class MapTrace {
    record Dot(int x, int y) { }
    private static final long DURATION = 760_000_000L;
    private final long start;
    private final FutureTask<List<Point>> worker;
    private final Point origin, goal;
    private final boolean matchingHeight;
    private List<Dot> dots = List.of();
    private MapViewport.Marker source, destination;
    private boolean ready, complete;
    private long began;
    private List<Point> path = List.of();

    MapTrace(MapGround ground, Point from, Point to, Point spawn, double goalY, double startY, WikiPoi approach) {
        this.origin = from;
        this.goal = to;
        this.start = System.nanoTime();
        int target = ground == null ? -1 : ground.index(to.x(), to.z());
        boolean wetStart = ground != null && ground.swimsTo(position(from, startY));
        boolean swimming = wetStart || target >= 0 && ground.swimsTo(position(to, goalY));
        matchingHeight = target >= 0 && Math.abs(ground.height(target) + 1 - goalY) <= 7;
        worker = new FutureTask<>(() -> {
            if (ground == null) return List.of();
            Position end = position(to, goalY);
            Position leg = ground.surveyGoal(position(from, startY), end, approach);
            if (leg == null) return List.of();
            if (leg.equals(end)) return MapRoute.preview(ground, from, to, spawn, swimming, goalY, startY);
            return MapRoute.preview(ground, from, new Point(leg.x() + .5, leg.z() + .5), spawn,
                    wetStart, leg.surfaceY(), startY);
        });
        Thread.ofVirtual().name("Exiles+ map route").start(worker);
    }

    private static Position position(Point p, double y) {
        return new Position((int) Math.floor(p.x()), (int) Math.floor(y), (int) Math.floor(p.z()));
    }

    void cancel() { worker.cancel(true); }
    boolean finished(long now) {
        // Leave enough time to see the first cold route without holding the screen open on a failed worker.
        return now - start >= 10_000_000_000L || ready && now - start >= DURATION && now - began >= 400_000_000L;
    }
    double phase(long now) {
        return ready ? Math.clamp((now - began) / 510_000_000.0, 0, 1) : 0;
    }
    String caption() { return !ready ? "Planning route" : dots.isEmpty() ? "Checking nearby terrain" : complete ? "Path estimate" : "Partial estimate"; }
    List<Dot> dots() { return dots; }
    MapViewport.Marker source() { return source; }
    MapViewport.Marker destination() { return destination; }

    void update(MapViewport view, long now) {
        if (ready || !worker.isDone()) return;
        ready = true;
        began = now;
        if (worker.state() == Future.State.SUCCESS) path = worker.resultNow();
        complete = matchingHeight && !path.isEmpty() && path.getFirst().equals(origin) && path.getLast().equals(goal);
        project(view);
    }

    void project(MapViewport view) {
        double minX = Math.min(origin.x(), goal.x()), minZ = Math.min(origin.z(), goal.z());
        double maxX = Math.max(origin.x(), goal.x()), maxZ = Math.max(origin.z(), goal.z());
        for (var p : path) {
            minX = Math.min(minX, p.x()); minZ = Math.min(minZ, p.z());
            maxX = Math.max(maxX, p.x()); maxZ = Math.max(maxZ, p.z());
        }
        view.fit(minX, minZ, maxX, maxZ, 3);
        source = view.marker(origin.x(), origin.z());
        destination = view.marker(goal.x(), goal.z());
        dots = sample(view, path);
    }

    /** Constant screen-space spacing through every turn, bounded even on a very large display. */
    static List<Dot> sample(MapViewport view, List<Point> path) {
        var dots = new ArrayList<Dot>();
        double stride = Math.max(4, (view.width() + view.height()) / 768.0);
        double offset = 0;
        for (int i = 1; i < path.size() && dots.size() < 768; i++) {
            var first = path.get(i-1);
            var next = path.get(i);
            double x = view.screenX(first.x()), y = view.screenY(first.z());
            double dx = view.screenX(next.x()) - x, dy = view.screenY(next.z()) - y;
            double length = Math.hypot(dx, dy);
            if (length < .5) continue;
            // Avoid spending the animation entirely on the invisible portion of a long route.
            double firstVisible = 0, lastVisible = length;
            if (dx != 0) {
                double left = -x * length / dx, right = (view.width()-x) * length / dx;
                firstVisible = Math.max(firstVisible, Math.min(left,right));
                lastVisible = Math.min(lastVisible, Math.max(left,right));
            } else if (x < 0 || x > view.width()) lastVisible = -1;
            if (dy != 0) {
                double top = -y * length / dy, bottom = (view.height()-y) * length / dy;
                firstVisible = Math.max(firstVisible, Math.min(top,bottom));
                lastVisible = Math.min(lastVisible, Math.max(top,bottom));
            } else if (y < 0 || y > view.height()) lastVisible = -1;
            double d = offset + Math.max(0, Math.ceil((firstVisible - offset) / stride)) * stride;
            for (; d < lastVisible && dots.size() < 768; d += stride) {
                dots.add(new Dot((int)Math.round(x + d / length * dx), (int)Math.round(y + d / length * dy)));
            }
            offset += Math.ceil((length - offset) / stride) * stride - length;
        }
        return List.copyOf(dots);
    }
}
