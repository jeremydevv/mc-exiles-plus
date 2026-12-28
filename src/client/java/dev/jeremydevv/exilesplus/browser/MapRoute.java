package dev.jeremydevv.exilesplus.browser;

import it.unimi.dsi.fastutil.longs.LongHeapPriorityQueue;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;

/** Worker-only estimates on the detached survey. Live clearance still requires Minecraft blocks. */
final class MapRoute {
    record Point(double x, double z) { }
    private MapRoute() { }

    /** Keep the graph route intact for live planning. Only the map preview may cut across
     * a continuous patch of the same surface or round an open corner. */
    static List<Point> preview(MapGround map, Point start, Point goal, Point spawn, boolean swimming, double goalY) {
        return preview(map, start, goal, spawn, swimming, goalY, Double.NaN);
    }

    static List<Point> preview(MapGround map, Point start, Point goal, Point spawn,
                               boolean swimming, double goalY, double startY) {
        var route = estimate(map, start, goal, spawn, List.of(), swimming, goalY, startY);
        if (route.size() < 3) return route;
        var straight = new ArrayList<Point>();
        straight.add(route.getFirst());
        for (int i = 0; i < route.size() - 1;) {
            if (Thread.currentThread().isInterrupted()) return List.of();
            int end = Math.min(i + 12, route.size() - 1);
            while (end > i + 1 && !clear(map, route.get(i), route.get(end), swimming)) end--;
            straight.add(route.get(end));
            i = end;
        }
        var result = new ArrayList<Point>();
        result.add(route.getFirst());
        for (int i = 1; i < straight.size() - 1; i++) {
            if (Thread.currentThread().isInterrupted()) return List.of();
            Point a = straight.get(i - 1), b = straight.get(i), c = straight.get(i + 1);
            Point before = tangent(b, a), after = tangent(b, c);
            Point middle = new Point((before.x + 2 * b.x + after.x) / 4, (before.z + 2 * b.z + after.z) / 4);
            if (clear(map, before, middle, swimming) && clear(map, middle, after, swimming)) {
                append(result, before);
                append(result, middle);
                append(result, after);
            } else append(result, b);
        }
        append(result, straight.getLast());
        return List.copyOf(result);
    }

    private static Point tangent(Point corner, Point adjacent) {
        double dx = adjacent.x - corner.x, dz = adjacent.z - corner.z;
        double scale = Math.min(.4, 2 / Math.hypot(dx, dz));
        return new Point(corner.x + dx * scale, corner.z + dz * scale);
    }

    /** Walk grid boundaries exactly, including simultaneous corner crossings. A preview
     * shortcut must preserve surface type and stay within the original elevation band. */
    private static boolean clear(MapGround map, Point from, Point to, boolean swimming) {
        double dx = to.x - from.x, dz = to.z - from.z;
        if (Math.hypot(dx, dz) > 32) return false;
        int cell = map.index(from.x, from.z), target = map.index(to.x, to.z);
        if (cell < 0 || target < 0 || !map.passable(cell, swimming)) return false;
        int cost = map.cost(cell), floor = map.height(cell);
        int sx = Double.compare(dx, 0), sz = Double.compare(dz, 0);
        int width = map.grid.columns();
        while (cell != target) {
            double tx = cell % width == target % width ? Double.POSITIVE_INFINITY
                    : (map.x(cell) + sx - from.x) / dx;
            double tz = cell / width == target / width ? Double.POSITIVE_INFINITY
                    : (map.z(cell) + sz - from.z) / dz;
            int next = cell + (tx <= tz + 1e-9 ? sx : 0) + (tz <= tx + 1e-9 ? sz * width : 0);
            if (map.stepCost(cell, next, swimming) == 0 || map.cost(next) != cost
                    || Math.abs(map.height(next) - floor) > 3) return false;
            cell = next;
        }
        return true;
    }

    static List<Point> estimate(MapGround map, Point start, Point goal) {
        return estimate(map, start, goal, null);
    }

    static List<Point> estimate(MapGround map, Point start, Point goal, Point spawn) {
        return estimate(map, start, goal, spawn, List.of());
    }

    static List<Point> estimate(MapGround map, Point start, Point goal, Point spawn, List<Point> avoid) {
        return estimate(map, start, goal, spawn, avoid, false);
    }

    static List<Point> estimate(MapGround map, Point start, Point goal, Point spawn, boolean swimming) {
        return estimate(map, start, goal, spawn, List.of(), swimming);
    }

    static List<Point> estimate(MapGround map, Point start, Point goal, Point spawn, List<Point> avoid, boolean swimming) {
        return estimate(map, start, goal, spawn, avoid, swimming, Double.NaN);
    }

    static List<Point> estimate(MapGround map, Point start, Point goal, Point spawn, List<Point> avoid,
                                boolean swimming, double goalY) {
        return estimate(map, start, goal, spawn, avoid, swimming, goalY, Double.NaN);
    }

    static List<Point> estimate(MapGround map, Point start, Point goal, Point spawn, List<Point> avoid,
                                boolean swimming, double goalY, double startY) {
        var route = estimateCells(map, start, goal, spawn, avoid, swimming, goalY, startY);
        // A 4 m underpass sample does not resolve the floor at every pin. Keep
        // a continuous approach, but leave a nearby steep seam to loaded blocks.
        if (Math.hypot(start.x - goal.x, start.z - goal.z) <= 32
                && (map.uncertainLowerFloor(map.index(start.x, start.z), startY)
                        || map.uncertainLowerFloor(map.index(goal.x, goal.z), goalY))
                && crossesSteepContour(map, route)) return List.of();
        return route;
    }

    private static boolean crossesSteepContour(MapGround map, List<Point> route) {
        int width = map.grid.columns();
        for (int i = 1; i < route.size(); i++) {
            int from = map.index(route.get(i - 1).x, route.get(i - 1).z);
            int to = map.index(route.get(i).x, route.get(i).z);
            int dx = Integer.compare(to % width, from % width);
            int dz = Integer.compare(to / width, from / width);
            int stride = dx + dz * width;
            // Graph polylines turn at every change in grid direction.
            for (int at = from; at != to; at += stride) {
                if (Math.abs(map.height(at + stride) - map.height(at)) > MapGround.CELL) return true;
            }
        }
        return false;
    }

    private static List<Point> estimateCells(MapGround map, Point start, Point goal, Point spawn, List<Point> avoid,
                                             boolean swimming, double goalY, double startY) {
        int first = map.index(start.x, start.z), last = map.index(goal.x, goal.z);
        if (first < 0 || last < 0 || Thread.currentThread().isInterrupted()) return List.of();
        swimming &= map.waterDestination(first) || map.waterDestination(last);
        int departureCell = map.departureCell(first, start.x, start.z, startY, swimming);
        if (departureCell < 0) return List.of();
        if (departureCell != first) {
            first = departureCell;
            start = new Point(map.x(first), map.z(first));
        }
        if (!Double.isFinite(goalY) || swimming && map.waterDestination(last)) goalY = Double.NaN;
        boolean matches = Double.isNaN(goalY) || Math.abs(map.height(last) + 1 - goalY) <= 7;
        if (first == last && matches && map.passable(first, swimming)) return List.of(start, goal);
        int root = spawn == null ? -1 : map.index(spawn.x, spawn.z);
        try {
            map.routeLock.lockInterruptibly();
            try {
                if (root >= 0 && map.cost(root) > 0
                        && Math.hypot(start.x - spawn.x, start.z - spawn.z) <= 24) {
                    Tree tree = swimming ? map.swimTree : map.spawnTree;
                    if (tree == null || tree.root != root) {
                        tree = search(map, root, -1, new BitSet(), swimming);
                        if (swimming) map.swimTree = tree;
                        else map.spawnTree = tree;
                    }
                    if (!tree.reached(first)) {
                        int departure = departure(map, tree, first, start, startY);
                        if (departure >= 0) {
                            first = departure;
                            start = new Point(map.x(first), map.z(first));
                        }
                    }
                    if (avoid.isEmpty() && tree.reached(first)) {
                        var route = tree.path(map, first, last, start, goal, goalY, matches);
                        if (first != root && matches && tree.reached(last) && longDetour(route, start, goal)) {
                            Tree direct = search(map, first, last, new BitSet(), swimming);
                            var shorter = direct.path(map, first, last, start, goal, goalY, matches);
                            if (length(shorter) + 8 < length(route)) route = shorter;
                        }
                        if (first != root && Double.isFinite(startY) && route.size() > 2
                                && Math.hypot(start.x - goal.x, start.z - goal.z) > 12)
                            return trimReturn(map, route, startY);
                        return route;
                    }
                }
                if (!map.passable(first, swimming)) return List.of();
                // Away from spawn, find a direct route from the current cell without backtracking to the hub.
                var excluded = exclusions(map, start, goal, avoid);
                if (matches && map.passable(last, swimming) && remaining(first, last, map.grid.columns()) >= 240) {
                    var route = between(map, first, last, start, goal, excluded, swimming);
                    if (!route.isEmpty()) return route;
                }
                var tree = search(map, first, matches ? last : -1, excluded, swimming);
                return tree.path(map, first, last, start, goal, goalY, matches);
            } finally {
                map.routeLock.unlock();
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return List.of();
        }
    }

    /** A survey hole can isolate the player's cell. Start at a real node of the
     * spawn component and leave the missing approach to the live collision planner. */
    private static int departure(MapGround map, Tree tree, int first, Point start, double startY)
            throws InterruptedException {
        int width = map.grid.columns(), rows = map.grid.rows();
        int x = first % width, z = first / width;
        if (!Double.isFinite(startY) && map.cost(first) > 0) startY = map.height(first) + 1;
        int closest = -1;
        double best = Double.POSITIVE_INFINITY;
        for (int row = Math.max(0, z - 6); row <= Math.min(rows - 1, z + 6); row++) {
            if (Thread.interrupted()) throw new InterruptedException();
            for (int col = Math.max(0, x - 6); col <= Math.min(width - 1, x + 6); col++) {
                int cell = row * width + col;
                if (!tree.reached(cell)) continue;
                double dx = map.x(cell) - start.x, dz = map.z(cell) - start.z;
                double dy = Double.isFinite(startY) ? map.height(cell) + 1 - startY : 0;
                if (Math.abs(dy) > 7) continue;
                double distance = dx * dx + dy * dy + dz * dz;
                if (distance <= 12 * 12 && distance < best) {
                    best = distance;
                    closest = cell;
                }
            }
        }
        return closest;
    }

    private static boolean longDetour(List<Point> route, Point start, Point goal) {
        double direct = Math.hypot(start.x - goal.x, start.z - goal.z);
        return direct <= 64 && length(route) > 1.5 * direct + 8;
    }

    /** A connected roof can still take a long loop back past the same spot.
     * Use a later, nearby survey cell only when the saved distance is substantial.
     * As with a disconnected departure, the live planner must verify the join. */
    private static List<Point> trimReturn(MapGround map, List<Point> route, double startY) {
        Point start = route.getFirst();
        double walked = 0, saved = 16;
        int departure = 0;
        for (int i = 1; i < route.size() - 1 && walked < 56; i++) {
            Point a = route.get(i - 1), b = route.get(i);
            walked += Math.hypot(b.x - a.x, b.z - a.z);
            double dy = map.height(map.index(b.x, b.z)) + 1 - startY;
            double join = Math.hypot(Math.hypot(b.x - start.x, b.z - start.z), dy);
            if (join <= 12 && walked - join > saved) {
                saved = walked - join;
                departure = i;
            }
        }
        return departure == 0 ? route : List.copyOf(route.subList(departure, route.size()));
    }

    private static double length(List<Point> route) {
        double length = 0;
        for (int i = 1; i < route.size(); i++) {
            Point a = route.get(i - 1), b = route.get(i);
            length += Math.hypot(a.x - b.x, a.z - b.z);
        }
        return length;
    }

    private static BitSet exclusions(MapGround map, Point start, Point goal, List<Point> avoid) {
        var excluded = new BitSet();
        for (var point : avoid) {
            if (Math.hypot(start.x - point.x, start.z - point.z) <= 7
                    || Math.hypot(goal.x - point.x, goal.z - point.z) <= 7) continue;
            for (int dz = -6; dz <= 6; dz += MapGround.CELL) {
                for (int dx = -6; dx <= 6; dx += MapGround.CELL) {
                    int cell = map.index(point.x + dx, point.z + dz);
                    if (cell >= 0 && Math.hypot(map.x(cell) - point.x, map.z(cell) - point.z) <= 6)
                        excluded.set(cell);
                }
            }
        }
        return excluded;
    }

    /** Balanced A* potentials let the minimum keys of both frontiers bound the cost
     * of every unfinished path. The reverse frontier prices each edge in walking order. */
    private static List<Point> between(MapGround map, int first, int last, Point start, Point goal,
                                       BitSet excluded, boolean swimming) throws InterruptedException {
        int width = map.grid.columns(), rows = map.grid.rows();
        var forward = new Side(first, last, width, rows);
        var backward = new Side(last, first, width, rows);
        int best = Integer.MAX_VALUE, meet = -1;
        boolean forwards = true;
        long began = System.nanoTime();
        for (int iterations = 0; !forward.open.isEmpty() && !backward.open.isEmpty(); iterations++) {
            if ((iterations & 255) == 0) {
                if (Thread.interrupted()) throw new InterruptedException();
                // Hand unusually wide or disconnected searches back to the partial-route planner.
                if (System.nanoTime() - began >= 3_000_000_000L) return List.of();
            }
            int f = forward.minimum(), b = backward.minimum();
            if (meet >= 0 && (long) f + b >= 2L * best) break;
            forwards = f == b ? !forwards : f < b;
            Side side = forwards ? forward : backward, other = forwards ? backward : forward;
            long item = side.open.dequeueLong();
            int cell = (int) item, cost = side.distance(cell);
            if (side.key(cell, cost) != (int) (item >> 32)) continue;
            int x = cell % width, z = cell / width;
            for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dz == 0 || x + dx < 0 || x + dx >= width || z + dz < 0 || z + dz >= rows) continue;
                int next = cell + dx + dz * width;
                if (excluded.get(next) || dx != 0 && dz != 0
                        && (excluded.get(cell + dx) || excluded.get(cell + dz * width))) continue;
                int step = forwards ? map.stepCost(cell, next, swimming) : map.stepCost(next, cell, swimming);
                if (step == 0 || cost + step >= side.distance(next)) continue;
                side.visit(next, cost + step, (byte) ((1 - dz) * 3 + 2 - dx));
                long joined = (long) cost + step + other.distance(next);
                if (joined < best) {
                    best = (int) joined;
                    meet = next;
                }
            }
        }
        if (meet < 0) return List.of();
        // Keep the meeting cell in the polyline so each segment follows a single grid direction.
        var head = new ArrayList<Point>();
        forward.tree.branch(map, head, meet, first);
        var result = new ArrayList<>(head.reversed());
        var tail = new ArrayList<Point>();
        backward.tree.branch(map, tail, meet, last);
        for (Point p : tail) append(result, p);
        result.set(0, start);
        result.set(result.size() - 1, goal);
        return List.copyOf(result);
    }

    private static final class Side {
        final Tree tree;
        final int target, width;
        final LongHeapPriorityQueue open = new LongHeapPriorityQueue();
        int[] costs;

        Side(int root, int target, int width, int rows) {
            this.target = target;
            this.width = width;
            tree = new Tree(root, width * rows, true);
            visit(root, 0, (byte) 5);
        }

        int minimum() { return (int) (open.firstLong() >> 32); }
        int key(int cell, int cost) {
            return 2 * cost + remaining(cell, target, width) - remaining(cell, tree.root, width);
        }
        int distance(int cell) { return costs == null ? (int) (tree.sparse.get(cell) >>> 8) : costs[cell]; }
        void visit(int cell, int cost, byte parent) {
            if (costs == null) {
                tree.sparse.put(cell, ((long) cost << 8) | parent);
                if (tree.sparse.size() >= 65_536) costs = tree.distances();
            } else {
                costs[cell] = cost;
                tree.parent[cell] = parent;
            }
            open.enqueue(((long) key(cell, cost) << 32) | cell);
        }
    }

    /** Dijkstra for the reusable spawn tree, A* for a single destination. */
    private static Tree search(MapGround map, int root, int target, BitSet excluded, boolean swimming)
            throws InterruptedException {
        int width = map.grid.columns(), rows = map.grid.rows();
        int cells = width * rows;
        // Short, one-off searches normally visit only a few hundred cells. A long
        // detour can outgrow the sparse table, so promote it without restarting.
        boolean small = cells > 65536 && target >= 0 && remaining(root, target, width) <= 320;
        Tree tree = new Tree(root, cells, small);
        int[] distance = small ? null : tree.distances();
        var queue = new LongHeapPriorityQueue();
        queue.enqueue(root);
        int iterations = 0;
        while (!queue.isEmpty()) {
            if ((iterations++ & 255) == 0 && Thread.interrupted()) throw new InterruptedException();
            long item = queue.dequeueLong();
            int cell = (int) item, x = cell % width, z = cell / width;
            int current = distance == null ? (int) (tree.sparse.get(cell) >>> 8) : distance[cell];
            if (cell == target) break;
            if (cell != root && current + remaining(cell, target, width) != (int) (item >>> 32)) continue;
            for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dz == 0) continue;
                if (x + dx < 0 || x + dx >= width || z + dz < 0 || z + dz >= rows) continue;
                int next = cell + dz * width + dx;
                if (excluded.get(next) || (dx != 0 && dz != 0
                        && (excluded.get(cell + dx) || excluded.get(cell + dz * width)))) continue;
                int step = map.stepCost(cell, next, swimming);
                if (step == 0) continue;
                int previous = distance == null ? (int) (tree.sparse.get(next) >>> 8) : distance[next];
                if (current + step >= previous) continue;
                byte direction = (byte) ((1 - dz) * 3 + 2 - dx);
                if (distance == null) {
                    tree.sparse.put(next, ((long) (current + step) << 8) | direction);
                    if (tree.sparse.size() >= 8192) distance = tree.distances();
                } else {
                    distance[next] = current + step;
                    tree.parent[next] = direction;
                }
                int priority = current + step + remaining(next, target, width);
                queue.enqueue(((long) priority << 32) | next);
            }
        }
        return tree;
    }

    private static int remaining(int cell, int target, int width) {
        if (target < 0) return 0;
        int dx = Math.abs(cell % width - target % width), dz = Math.abs(cell / width - target / width);
        return 10 * Math.max(dx, dz) + 4 * Math.min(dx, dz);
    }

    static final class Tree {
        final int root;
        private final int cells;
        private byte[] parent;
        private Int2LongOpenHashMap sparse;

        Tree(int root, int cells, boolean small) {
            this.root = root;
            this.cells = cells;
            // Zero means unreachable. The center of the 3×3 stencil marks the root.
            if (small) {
                sparse = new Int2LongOpenHashMap(128);
                sparse.defaultReturnValue((long) Integer.MAX_VALUE << 8);
                sparse.put(root, 5);
            } else {
                parent = new byte[cells];
                parent[root] = 5;
            }
        }

        private int[] distances() {
            int[] distance = new int[cells];
            Arrays.fill(distance, Integer.MAX_VALUE);
            distance[root] = 0;
            if (sparse != null) {
                parent = new byte[cells];
                for (var entry : sparse.int2LongEntrySet()) {
                    int cell = entry.getIntKey();
                    long packed = entry.getLongValue();
                    parent[cell] = (byte) packed;
                    distance[cell] = (int) (packed >>> 8);
                }
                sparse = null;
            }
            return distance;
        }

        private byte direction(int cell) { return parent != null ? parent[cell] : (byte) sparse.get(cell); }
        boolean reached(int cell) { return direction(cell) != 0; }

        private int previous(int cell, int width) {
            int direction = direction(cell) - 1;
            return cell + (direction / 3 - 1) * width + direction % 3 - 1;
        }

        private int approach(MapGround map, int target, Point goal, double goalY) throws InterruptedException {
            int width = map.grid.columns(), rows = map.grid.rows();
            int x = target % width, z = target / width;
            int closest = root;
            double best = Double.POSITIVE_INFINITY;
            // Most blocked pins have land within a few cells. A cell outside the current
            // ring is at least radius * CELL blocks away, even from a pin at a cell edge.
            int limit = Math.max(width, rows);
            for (int radius = 0; radius < limit; radius++) {
                if (Thread.interrupted()) throw new InterruptedException();
                int left = Math.max(0, x - radius), right = Math.min(width - 1, x + radius);
                for (int row = Math.max(0, z - radius); row <= Math.min(rows - 1, z + radius); row++) {
                    boolean horizontal = Math.abs(row - z) == radius;
                    int stride = horizontal ? 1 : Math.max(1, right - left);
                    for (int col = left; col <= right; col += stride) {
                        int cell = row * width + col;
                        if (!reached(cell)) continue;
                        double dx = map.x(cell) - goal.x, dz = map.z(cell) - goal.z;
                        double dy = Double.isNaN(goalY) ? 0 : map.height(cell) + 1 - goalY;
                        // A close X/Z match high above a buried pin can lead onto its roof.
                        double squared = dx * dx + dz * dz + dy * dy * (Math.abs(dy) > 7 ? 4 : 1);
                        if (squared < best) {
                            closest = cell;
                            best = squared;
                        }
                    }
                }
                if (Double.isFinite(best)) limit = Math.min(limit, radius + 33);
                if (best <= (double) radius * radius * MapGround.CELL * MapGround.CELL) break;
            }
            return closest;
        }

        private List<Point> path(MapGround map, int first, int last, Point start, Point goal,
                                 double goalY, boolean matches)
                throws InterruptedException {
            int width = map.grid.columns();
            int end = reached(last) && matches ? last : approach(map, last, goal, goalY);
            if (end == first) return List.of();
            if ((end != last || !matches) && Double.isFinite(goalY)) {
                double startHeight = Math.abs(map.height(first) + 1 - goalY);
                double endHeight = Math.abs(map.height(end) + 1 - goalY);
                double before = Math.hypot(Math.hypot(start.x - goal.x, start.z - goal.z), startHeight);
                double after = Math.hypot(Math.hypot(map.x(end) - goal.x, map.z(end) - goal.z), endHeight);
                // Near the pin, a disconnected ledge can yield a tiny survey segment
                // pointed sideways. Hand it to local collision routing if it gains
                // less than one sample in both distance and elevation.
                if (before <= 64 && before - after < MapGround.CELL && startHeight - endHeight < MapGround.CELL)
                    return List.of();
            }
            int join = commonAncestor(first, end, width);
            var path = new ArrayList<Point>();
            path.add(start);
            branch(map, path, first, join);
            var tail = new ArrayList<Point>();
            branch(map, tail, end, join);
            for (Point point : tail.reversed()) append(path, point);
            if (end == last && matches) append(path, goal);
            return List.copyOf(path);
        }

        private int commonAncestor(int first, int end, int width) throws InterruptedException {
            if (first == root || end == root) return root;
            var ancestors = new IntOpenHashSet();
            for (int at = first; at != root; at = previous(at, width)) {
                if (Thread.interrupted()) throw new InterruptedException();
                ancestors.add(at);
            }
            while (end != root && !ancestors.contains(end)) {
                if (Thread.interrupted()) throw new InterruptedException();
                end = previous(end, width);
            }
            return end;
        }

        private void branch(MapGround map, List<Point> path, int cell, int join) throws InterruptedException {
            int direction = 0;
            while (cell != join) {
                if (Thread.interrupted()) throw new InterruptedException();
                int next = previous(cell, map.grid.columns());
                if (next - cell != direction) append(path, new Point(map.x(cell), map.z(cell)));
                direction = next - cell;
                cell = next;
            }
            append(path, new Point(map.x(join), map.z(join)));
        }
    }

    private static void append(List<Point> path, Point point) {
        if (path.isEmpty() || !path.getLast().equals(point)) path.add(point);
    }
}
