package dev.jeremydevv.exilesplus.navigation;

import dev.jeremydevv.exilesplus.navigation.RoutePlanner.Position;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The short line a player actually follows. Coordinates are in world space, including fractional X/Z. */
public final class TrailLine {
    public record Knot(double x, double y, double z, boolean jump) {
        private Knot between(Knot other, double t) {
            return new Knot(x + (other.x - x) * t, y + (other.y - y) * t, z + (other.z - z) * t, false);
        }
        private double span(Knot other) { return Math.hypot(x - other.x, z - other.z); }
    }

    public static final TrailLine EMPTY = new TrailLine(List.of());
    private final List<Knot> knots;
    private final List<Position> footprint;

    public TrailLine(List<Knot> knots) { this(knots, Set.of()); }
    private TrailLine(List<Knot> knots, Set<Position> footprint) {
        this.knots = List.copyOf(knots);
        this.footprint = List.copyOf(footprint);
    }

    public List<Knot> knots() { return knots; }

    public static TrailLine raw(List<Position> path, int jumps) {
        var result = new ArrayList<Knot>(path.size());
        for (int i = 0; i < path.size(); i++) {
            Position p = path.get(i);
            boolean jump = (jumps & (1 << i)) != 0;
            if (i + 1 < path.size()) {
                Position next = path.get(i + 1);
                jump |= Math.max(Math.abs(p.x() - next.x()), Math.abs(p.z() - next.z())) >= 2;
            }
            result.add(new Knot(p.x() + .5, p.surfaceY(), p.z() + .5, jump));
        }
        return new TrailLine(result);
    }

    boolean stillClear(WalkingTerrain terrain) {
        for (Position p : footprint) if (!terrain.smoothFloor(p)) return false;
        return true;
    }

    // At most the 16 visible edges are processed. No part of the global search runs at render time.
    static TrailLine smooth(WalkingTerrain terrain, List<Position> path, int jumps) {
        TrailLine raw = raw(path, jumps);
        List<Knot> steps = raw.knots;
        if (steps.size() < 3) return raw;
        // Keep the full straight approach when a sprint jump enters the visible trail.
        for (int i = 1; i < steps.size(); i++)
            if (steps.get(i - 1).jump && steps.get(i - 1).span(steps.get(i)) >= 3) return raw;
        var clearance = new Clearance(terrain);
        var pulled = new ArrayList<Knot>();
        for (int i = 0; i < steps.size();) {
            Knot a = steps.get(i);
            pulled.add(a);
            int end = i + 1;
            while (end < steps.size() && end < i + 6 && flat(steps.get(end - 1), steps.get(end))) end++;
            int next = i + 1;
            for (int j = end - 1; j > i + 1; j--) {
                if (!followsRoute(steps, i, j)) continue;
                if (clearance.segment(a, steps.get(j))) {
                    clearance.accept();
                    next = j;
                    break;
                }
            }
            i = next;
        }
        var line = new ArrayList<Knot>();
        line.add(pulled.getFirst());
        for (int i = 1; i + 1 < pulled.size(); i++) {
            var a = pulled.get(i - 1);
            var b = pulled.get(i);
            var c = pulled.get(i + 1);
            if (!flat(a, b) || !flat(b, c) || !round(line, a, b, c, clearance)) line.add(b);
        }
        line.add(pulled.getLast());
        return new TrailLine(line, clearance.used);
    }

    private static boolean flat(Knot a, Knot b) {
        return !a.jump && a.y == b.y && (a.x != b.x || a.z != b.z);
    }

    private static boolean followsRoute(List<Knot> steps, int first, int last) {
        var a = steps.get(first);
        var b = steps.get(last);
        double dx = b.x - a.x, dz = b.z - a.z, squared = dx * dx + dz * dz;
        if (squared < 1) return false;
        double previous = 0;
        for (int i = first + 1; i < last; i++) {
            var p = steps.get(i);
            double px = p.x - a.x, pz = p.z - a.z;
            double along = px * dx + pz * dz, cross = px * dz - pz * dx;
            // Keep the line in the selected lane of travel, including any road or entrance preference.
            if (along < previous || along > squared || cross * cross > .8 * .8 * squared) return false;
            previous = along;
        }
        return true;
    }

    private static boolean round(List<Knot> line, Knot a, Knot b, Knot c, Clearance clearance) {
        double ab = a.span(b), bc = b.span(c);
        double cosine = ((b.x - a.x) * (c.x - b.x) + (b.z - a.z) * (c.z - b.z)) / (ab * bc);
        if (cosine > .999 || cosine < -.85) return false;
        double trim = Math.min(.9, .4 * Math.min(ab, bc));
        for (int attempt = 0; attempt < 2; attempt++, trim *= .4) {
            Knot start = b.between(a, trim / ab), end = b.between(c, trim / bc);
            var curve = new ArrayList<Knot>(5);
            curve.add(start);
            clearance.trial.clear();
            for (int j = 1; j <= 4; j++) {
                double t = j / 4.0;
                Knot point = start.between(b, t).between(b.between(end, t), t);
                if (!clearance.swept(curve.getLast(), point)) break;
                curve.add(point);
            }
            if (curve.size() == 5) {
                clearance.accept();
                line.addAll(curve);
                return true;
            }
        }
        return false;
    }

    /** Check each column touched by the swept 0.6-wide player, including between curve samples.
     * Recheck only the accepted footprint on subsequent ticks, as blocks can change under a cached curve. */
    private static final class Clearance {
        private static final double RADIUS = .3;
        private final WalkingTerrain terrain;
        private final HashMap<Position, Boolean> known = new HashMap<>();
        private final Set<Position> used = new HashSet<>(), trial = new HashSet<>();

        Clearance(WalkingTerrain terrain) { this.terrain = terrain; }

        boolean segment(Knot a, Knot b) {
            trial.clear();
            return swept(a, b);
        }

        void accept() { used.addAll(trial); }

        boolean swept(Knot a, Knot b) {
            int minX = (int) Math.floor(Math.min(a.x, b.x) - RADIUS);
            int maxX = (int) Math.floor(Math.max(a.x, b.x) + RADIUS);
            int minZ = (int) Math.floor(Math.min(a.z, b.z) - RADIUS);
            int maxZ = (int) Math.floor(Math.max(a.z, b.z) + RADIUS);
            int h = (int) Math.round(a.y * 16);
            for (int z = minZ; z <= maxZ; z++) for (int x = minX; x <= maxX; x++) {
                if (!touches(a, b, x, z)) continue;
                var floor = new Position(x, Math.floorDiv(h, 16), z, Math.floorMod(h, 16));
                if (!known.computeIfAbsent(floor, terrain::smoothFloor)) return false;
                trial.add(floor);
            }
            return true;
        }

        // Slab intersection with the column expanded by the player's horizontal half-width.
        private static boolean touches(Knot a, Knot b, int x, int z) {
            double left = x - RADIUS, right = x + 1 + RADIUS;
            double north = z - RADIUS, south = z + 1 + RADIUS;
            double dx = b.x - a.x, dz = b.z - a.z;
            double entry = 0, exit = 1;
            if (dx == 0) {
                if (a.x < left || a.x > right) return false;
            } else {
                double t0 = (left - a.x) / dx, t1 = (right - a.x) / dx;
                entry = Math.max(entry, Math.min(t0, t1));
                exit = Math.min(exit, Math.max(t0, t1));
            }
            if (dz == 0) return a.z >= north && a.z <= south && entry <= exit;
            double t0 = (north - a.z) / dz, t1 = (south - a.z) / dz;
            return Math.max(entry, Math.min(t0, t1)) <= Math.min(exit, Math.max(t0, t1));
        }
    }
}
