package dev.jeremydevv.exilesplus.navigation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.List;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.concurrent.FutureTask;

/** Incremental A*. One node is a block column and the exact height of its walkable surface. */
public final class RoutePlanner {
    public record Position(int x, int y, int z, int fraction) {
        public Position(int x, int y, int z) { this(x, y, z, 0); }
        public double surfaceY() { return y + fraction / 16.0; }
        public double distanceSquared(double px, double py, double pz) {
            double dx = x + 0.5 - px, dy = surfaceY() - py, dz = z + 0.5 - pz;
            return dx * dx + dy * dy + dz * dz;
        }
    }

    /** A client-thread capture returns null until its immutable copy is complete. */
    @FunctionalInterface
    public interface Capture<T> {
        T advance(long nanos);
    }

    public record Runup(Position takeoff, Position landing) { }

    public interface Terrain {
        Iterable<Position> neighbors(Position position);
        default Iterable<Position> neighbors(Position position, Position goal) { return neighbors(position); }
        default Capture<Terrain> capture(Position start, Position goal, int horizon) { return null; }
        default boolean canClimb(Position from, Position to) { return false; }
        default boolean isGoal(Position position, Position goal, double tolerance) {
            return position.distanceSquared(goal.x + .5, goal.surfaceY(), goal.z + .5) <= tolerance * tolerance;
        }
        default boolean allowsDiagonals() { return false; }
        default boolean canJump(Position from, Position to) { return false; }
        default Iterable<Runup> runups(Position start) { return List.of(); }
        default boolean canStep(double rise) { return Math.abs(rise) <= 1; }
        default int penalty(Position from, Position to) { return 0; }
        default boolean unloadedAhead(Position position, Position goal) { return false; }
        default boolean canEndPartial(Position position) { return true; }
    }

    public record Result(List<Position> positions, int expanded, boolean reached) {
        public Result { positions = List.copyOf(positions); }
    }

    private record Node(Position position, int cost, int length, int estimate, Node parent) { }

    private RoutePlanner() { }

    public static final class Search {
        private final Terrain live;
        private final Position start, goal;
        private final int limit, workerLimit, horizon;
        private final double tolerance;
        private FutureTask<Result> task;
        private Capture<Terrain> capture;
        private long captureNanos, peakSlice;
        private int slices;
        private boolean canceled;
        private final java.util.concurrent.atomic.AtomicLong time = new java.util.concurrent.atomic.AtomicLong();
        private Frontier frontier;
        private Result result;

        public Search(Terrain terrain, Position start, Position goal, int limit, double tolerance) {
            this(terrain, start, goal, limit, tolerance, Integer.MAX_VALUE);
        }

        public Search(Terrain terrain, Position start, Position goal, int limit, double tolerance, int horizon) {
            this(terrain, start, goal, limit, tolerance, horizon, limit);
        }

        Search(Terrain terrain, Position start, Position goal, int limit, double tolerance, int horizon, int workerLimit) {
            if (limit <= 0 || workerLimit < limit || horizon <= 0) throw new IllegalArgumentException("Invalid search bounds");
            this.workerLimit = workerLimit;
            this.live = terrain;
            this.start = start;
            this.goal = goal;
            this.limit = limit;
            this.tolerance = tolerance;
            this.horizon = horizon;
            if (horizon != Integer.MAX_VALUE) capture = terrain.capture(start, goal, horizon);
        }

        private void dispatch(Terrain frozen) {
            // Capture only detached data. Nothing in this closure references the live Search or world.
            Position origin = start, destination = goal;
            int nodeLimit = workerLimit, progressLimit = limit, radius = horizon;
            double arrival = tolerance;
            var timer = time;
            task = new FutureTask<>(() -> {
                long started = System.nanoTime();
                try { return compute(new Frontier(frozen, origin, destination, nodeLimit, arrival, radius),
                        progressLimit, 8_000_000_000L); }
                finally { timer.set(System.nanoTime() - started); }
            });
            Thread.ofVirtual().name("Exiles+ route").start(task);
        }

        static Result detached(Terrain terrain, Position start, Position goal, int limit, double tolerance,
                               int horizon, long nanos) {
            return compute(new Frontier(terrain, start, goal, limit, tolerance, horizon), limit, nanos);
        }

        private static Result compute(Frontier search, int progressLimit, long nanos) {
            long began = System.nanoTime();
            while (!Thread.currentThread().isInterrupted()) {
                var result = search.advance(64, Long.MAX_VALUE);
                if (result != null) return result;
                if (System.nanoTime() - began >= nanos) return search.finishBest();
                // Reuse the same frontier when the normal road preference has fanned out
                // over rough ground. Reweight only a detached search, within its original budget.
                if (search.incumbent == null && search.longTrip && !search.direct && search.expanded >= progressLimit * 3L / 4)
                    search.preferProgress();
            }
            return null;
        }

        double tolerance() { return tolerance; }
        int nodeLimit() { return task == null ? limit : workerLimit; }
        long workerNanos() { return time.get(); }
        long captureNanos() { return captureNanos; }
        long peakSliceNanos() { return peakSlice; }
        int captureSlices() { return slices; }

        public void cancel() {
            canceled = true;
            capture = null;
            if (task != null) task.cancel(true);
        }

        public Result advance(int budget, long nanos) {
            if (result != null) return result;
            if (canceled) return null;
            if (capture != null) {
                long started = System.nanoTime();
                Terrain frozen = capture.advance(Math.max(50_000, nanos));
                long elapsed = System.nanoTime() - started;
                captureNanos += elapsed;
                peakSlice = Math.max(peakSlice, elapsed);
                slices++;
                if (frozen == null) return null;
                capture = null;
                dispatch(frozen);
                return null;
            }
            if (task != null) {
                if (!task.isDone()) return null;
                if (task.state() == java.util.concurrent.Future.State.SUCCESS) return result = task.resultNow();
                task = null;
            }
            // Deterministic sliced fallback for custom terrains and unsupported chunk palettes.
            if (frontier == null) frontier = new Frontier(live, start, goal, limit, tolerance, horizon);
            return result = frontier.advance(budget, nanos);
        }
    }

    private static final class Frontier {
        private final Terrain terrain;
        private final Position goal;
        private final int limit;
        private final double tolerance;
        private final int horizon;
        private final boolean longTrip;
        private final PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingInt(Node::estimate)
                .thenComparing(Comparator.comparingInt(Node::cost).reversed()));
        private final Object2IntOpenHashMap<Position> distance = new Object2IntOpenHashMap<>(128);
        private Node best, incumbent;
        private final int initialDistance;
        private int bestScore;
        private boolean direct;
        private int expanded;
        private Result result;

        Frontier(Terrain terrain, Position start, Position goal, int limit, double tolerance, int horizon) {
            if (limit <= 0) throw new IllegalArgumentException("Expansion limit must be positive");
            if (horizon <= 0) throw new IllegalArgumentException("Horizon must be positive");
            this.terrain = terrain;
            this.goal = goal;
            this.limit = limit;
            this.tolerance = tolerance;
            initialDistance = bestScore = heuristic(start, goal);
            longTrip = bestScore > (long) horizon * 10;
            this.horizon = longTrip ? horizon : (int) Math.min(Integer.MAX_VALUE, horizon * 3L / 2);
            best = new Node(start, 0, 0, bestScore, null);
            distance.defaultReturnValue(Integer.MAX_VALUE);
            distance.put(start, 0);
            open.add(best);
        }

        private int estimate(Position p) {
            int distance = heuristic(p, goal);
            if (incumbent != null) {
                // Octile horizontal distance is a lower bound for walking and jumping.
                // The live arrival ring may accept a point within five blocks of a solid pin.
                int radius = tolerance == 0 ? 0 : (int) Math.ceil(15 * Math.max(5, tolerance));
                return Math.max(0, horizontal(p, goal) - radius);
            }
            if (horizon == Integer.MAX_VALUE) return distance;
            if (!longTrip && terrain instanceof WalkingTerrain) return Math.min(Integer.MAX_VALUE / 2, distance * 2);
            if (direct) return (int) Math.min(Integer.MAX_VALUE / 2, distance * 4L);
            return distance + (longTrip ? distance - distance / 10 : distance / 8);
        }

        private void preferProgress() {
            direct = true;
            reorder();
        }

        private void reorder() {
            Node[] remaining = open.toArray(Node[]::new);
            open.clear();
            for (Node node : remaining) {
                if (distance.getInt(node.position) == node.cost) {
                    open.add(new Node(node.position, node.cost, node.length,
                            node.cost + estimate(node.position), node.parent));
                }
            }
        }

        /** Returns null while more work is needed. Only a verified prefix can be returned at the boundary. */
        public Result advance(int budget, long nanos) {
            if (result != null) return result;
            long started = nanos == Long.MAX_VALUE ? 0 : System.nanoTime();
            for (int i = 0; i < budget && !open.isEmpty() && expanded < limit; i++) {
                if (nanos != Long.MAX_VALUE && i > 0 && System.nanoTime() - started >= nanos) return null;
                Node current = open.remove();
                Position p = current.position;
                if (current.cost != distance.getInt(p)) continue;
                if (incumbent != null && current.estimate >= incumbent.cost) return finishBest();
                expanded++;
                if (terrain.isGoal(p, goal, tolerance)) {
                    if (!(terrain instanceof WalkingTerrain) || horizon == Integer.MAX_VALUE)
                        return finish(current, true);
                    boolean first = incumbent == null;
                    incumbent = current;
                    if (first) reorder();
                    continue;
                }
                boolean atHorizon = current.length >= (long) horizon * 10;
                // Exhausting a loaded cul-de-sac or the node budget is not evidence of a route.
                // A rolling guide may stop at an unloaded edge or a genuine continuation.
                boolean unloaded = horizon != Integer.MAX_VALUE && terrain.unloadedAhead(p, goal);
                boolean boundary = horizon == Integer.MAX_VALUE || (atHorizon && longTrip) || unloaded;
                // Road and jump penalties rank alternatives. They cannot invalidate a verified
                // narrow bridge simply because every step is expensive.
                int remaining = heuristic(p, goal);
                int penalty = (current.cost - current.length) / 5;
                int progress = remaining + (longTrip ? Math.min(penalty, horizon * 2) : penalty);
                if (incumbent == null && boundary && remaining < initialDistance && (best.parent == null || progress < bestScore)
                        && terrain.canEndPartial(p)) {
                    if (longTrip && unloaded && current.length >= horizon * 5L) return finish(current, false);
                    if (atHorizon && (unloaded || hasExit(terrain, current.parent.position, p, goal))) {
                        return finish(current, false);
                    }
                    if (!atHorizon) {
                        best = current;
                        bestScore = progress;
                    }
                }
                if (atHorizon) continue;
                for (Position next : terrain.neighbors(p, goal)) {
                    int step = stepCost(terrain, p, next);
                    if (step < 0) continue;
                    int cost = current.cost + step;
                    int previous = distance.getInt(next);
                    if (cost >= previous) continue;
                    int extra = terrain.penalty(p, next);
                    if (extra < 0) continue;
                    cost += extra;
                    if (cost >= previous) continue;
                    distance.put(next, cost);
                    open.add(new Node(next, cost, current.length + step, cost + estimate(next), current));
                }
                for (Runup jump : terrain.runups(p)) addRunup(current, jump);
            }
            return open.isEmpty() || expanded >= limit ? finishBest() : null;
        }

        private void addRunup(Node current, Runup jump) {
            Position takeoff = jump.takeoff, end = jump.landing;
            int dx = Integer.signum(takeoff.x - current.position.x);
            int dz = Integer.signum(takeoff.z - current.position.z);
            if ((dx == 0) == (dz == 0) || takeoff.surfaceY() != current.position.surfaceY()
                    || Math.abs(takeoff.x - current.position.x) + Math.abs(takeoff.z - current.position.z) != 3)
                return;
            int flight = stepCost(terrain, takeoff, end);
            if (flight < 0) return;
            int landingCost = terrain.penalty(takeoff, end);
            if (landingCost < 0) return;
            while (!current.position.equals(takeoff)) {
                Position p = current.position;
                Position next = new Position(p.x + dx, p.y, p.z + dz, p.fraction);
                int extra = terrain.penalty(p, next);
                if (extra < 0) return;
                current = new Node(next, current.cost + 10 + extra, current.length + 10, 0, current);
            }
            int cost = current.cost + flight + landingCost;
            if (current.length >= (long) horizon * 10 || cost >= distance.getInt(end)) return;
            distance.put(end, cost);
            open.add(new Node(end, cost, current.length + flight, cost + estimate(end), current));
        }

        private Result finishBest() {
            return incumbent == null ? finish(best, false) : finish(incumbent, true);
        }

        private Result finish(Node node, boolean reached) {
            var path = new ArrayList<Position>();
            for (; node != null; node = node.parent) path.add(node.position);
            Collections.reverse(path);
            return result = new Result(path, expanded, reached);
        }
    }

    private static int stepCost(Terrain terrain, Position from, Position to) {
        long dx = Math.abs((long) from.x - to.x), dz = Math.abs((long) from.z - to.z);
        if (dx == 0 && dz == 0) return terrain.canClimb(from, to) ? 16 : -1;
        if (Math.max(dx, dz) > 1) return (dx == 0 || dz == 0) && dx + dz <= 4
                && terrain.canJump(from, to) ? (int) (10 * (dx + dz)) : -1;
        if (Math.max(dx, dz) != 1 || !terrain.canStep(to.surfaceY() - from.surfaceY())) return -1;
        if (dx == 1 && dz == 1) return terrain.allowsDiagonals() ? 14 : -1;
        return 10;
    }

    static boolean hasExit(Terrain terrain, Position previous, Position position, Position goal) {
        int remaining = heuristic(position, goal);
        for (Position next : terrain.neighbors(position, goal)) {
            if (!next.equals(previous) && stepCost(terrain, position, next) >= 0
                    && heuristic(next, goal) <= remaining && terrain.penalty(position, next) >= 0) {
                return true;
            }
        }
        return false;
    }

    public static Optional<Result> find(Terrain terrain, Position start, Position goal, int maxExpanded) {
        Search search = new Search(terrain, start, goal, maxExpanded, 0);
        Result result;
        do {
            result = search.advance(maxExpanded, Long.MAX_VALUE);
        } while (result == null);
        return result.reached ? Optional.of(result) : Optional.empty();
    }

    private static int horizontal(Position a, Position b) {
        long dx = Math.abs((long) a.x - b.x), dz = Math.abs((long) a.z - b.z);
        return (int) Math.min(10 * Math.max(dx, dz) + 4 * Math.min(dx, dz), Integer.MAX_VALUE / 2);
    }

    static boolean withinHorizon(Position a, Position b, int horizon) {
        return heuristic(a, b) <= horizon * 10L;
    }

    private static int heuristic(Position a, Position b) {
        int horizontal = horizontal(a, b);
        return (int) Math.min(Math.max(horizontal, 10 * Math.ceil(Math.abs(a.surfaceY() - b.surfaceY()))),
                Integer.MAX_VALUE / 2);
    }
}
