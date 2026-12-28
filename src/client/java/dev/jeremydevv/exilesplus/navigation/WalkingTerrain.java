package dev.jeremydevv.exilesplus.navigation;

import dev.jeremydevv.exilesplus.navigation.RoutePlanner.Position;
import java.util.ArrayList;
import java.util.List;

/** A conservative standing player's footprint. No diagonal corner cutting or walking through unknown cells. */
public final class WalkingTerrain implements RoutePlanner.Terrain {
    public static final int BLOCKED = -1;
    public static final int CLEAR = 0;
    public static final int FULL = 16;

    public enum Surface {
        ROAD(0), PAVING(2), GROUND(8), ROUGH(16), CANOPY(55), OBSTACLE(55);
        final int cost;
        Surface(int cost) { this.cost = cost; }
    }

    @FunctionalInterface
    public interface Cells {
        /** -1 for hazards/unknown, 0 for empty, otherwise support height in sixteenths. */
        int height(int x, int y, int z);
        default RoutePlanner.Capture<Cells> capture(Position start, Position goal, int horizon) { return null; }
        default boolean climbable(int x, int y, int z) { return false; }
        default boolean water(int x, int y, int z) { return false; }
        default void beginTick() { }
        default boolean loaded(int x, int z) { return true; }
        default boolean uniformFloor(int x, int y, int z) { return true; }
        default boolean sprintFloor(int x, int y, int z) { return true; }
        default int renderLift(int x, int y, int z, int fraction) { return 0; }
        default boolean stair(int x, int y, int z, int dx, int dz) { return false; }
        default Surface material(int x, int y, int z) { return Surface.PAVING; }
    }

    private final Cells cells;
    private RoutePolicy policy;
    private boolean swimming, sprintAvailable;

    public WalkingTerrain(Cells cells) { this.cells = cells; }

    @Override public RoutePlanner.Capture<RoutePlanner.Terrain> capture(Position start, Position goal, int horizon) {
        var pending = cells.capture(start, goal, horizon);
        if (pending == null) return null;
        RoutePolicy rules = policy;
        boolean allowWater = swimming;
        boolean allowSprint = sprintAvailable;
        return nanos -> {
            var copy = pending.advance(nanos);
            if (copy == null) return null;
            var terrain = new WalkingTerrain(copy);
            terrain.policy = rules;
            terrain.swimming = allowWater;
            terrain.sprintAvailable = allowSprint;
            return terrain;
        };
    }

    void beginTick() { cells.beginTick(); }
    void policy(RoutePolicy policy) { this.policy = policy; }
    void sprintAvailable(boolean enabled) { sprintAvailable = enabled; }
    void swimming(boolean enabled) { swimming = enabled; }

    private boolean water(int x, int y, int z) {
        return swimming && cells.loaded(x, z) && cells.water(x, y, z);
    }

    boolean inWater(Position p) {
        return p.fraction() == 0 && water(p.x(), p.y(), p.z());
    }

    private boolean swimSpace(Position p) {
        if (!inWater(p)) return false;
        int x = p.x(), y = p.y(), z = p.z();
        return (water(x, y + 1, z) || cells.height(x, y + 1, z) == CLEAR)
                && (water(x, y - 1, z) || cells.height(x, y - 1, z) != BLOCKED);
    }

    Position visibleSurface(Position p) {
        int extra = cells.renderLift(p.x(), p.y(), p.z(), p.fraction());
        if (extra == 0) return p;
        int h = p.fraction() + extra;
        return new Position(p.x(), p.y() + h / FULL, p.z(), h % FULL);
    }

    @Override public boolean unloadedAhead(Position p, Position goal) {
        int dx = Integer.compare(goal.x(), p.x()), dz = Integer.compare(goal.z(), p.z());
        return dx != 0 && !cells.loaded(p.x() + dx, p.z())
                || dz != 0 && !cells.loaded(p.x(), p.z() + dz);
    }

    @Override public boolean isGoal(Position p, Position target, double tolerance) {
        if (water(target.x(), target.y(), target.z())) {
            return swimSpace(p) && p.y() == target.y()
                    && Math.abs(p.x() - target.x()) + Math.abs(p.z() - target.z()) <= 1
                    && RoutePlanner.Terrain.super.isGoal(p, target, tolerance);
        }
        if (RoutePlanner.Terrain.super.isGoal(p, target, tolerance)) {
            // A nearby ledge can still require a jump or drop to reach the destination floor.
            if (Math.abs(p.surfaceY() - target.surfaceY()) > .6 && valid(target, target)) return false;
            if (Math.abs(p.x() - target.x()) == 1 && Math.abs(p.z() - target.z()) == 1
                    && valid(target, target)) return valid(p, target);
            return true;
        }
        // Wiki pins can sit inside an NPC's stall or solid decoration. A level landing
        // inside the arrival ring is sufficient, but never finish under another floor.
        return policy != null && tolerance > 0 && Math.abs(p.surfaceY() - target.surfaceY()) <= tolerance
                && p.distanceSquared(target.x() + .5, target.surfaceY(), target.z() + .5) <= 25
                && cells.loaded(target.x(), target.z()) && !onClimb(p) && !valid(target, target);
    }

    @Override public boolean canEndPartial(Position p) {
        if (inWater(p)) return swimSpace(p) && !water(p.x(), p.y() + 1, p.z())
                && (policy == null || policy.canEndPartial(p, false));
        return policy == null || policy.canEndPartial(p, covered(p));
    }

    private static int floor(Position p) {
        return p.fraction() == 0 ? p.y() - 1 : p.y();
    }

    private boolean covered(Position p) {
        int floor = floor(p);
        for (int y = floor + 3; y <= floor + 8; y++) {
            if (cells.height(p.x(), y, p.z()) != CLEAR
                    && cells.material(p.x(), y, p.z()) != Surface.CANOPY) return true;
        }
        return false;
    }

    private int policyCost(Position from, Position to, Surface material) {
        if (material == Surface.OBSTACLE || material == Surface.CANOPY) return -1;
        if (policy == null) return 0;
        return policy.cost(from, to, material == Surface.ROAD || material == Surface.PAVING, covered(to));
    }

    @Override public int penalty(Position from, Position to) {
        if (inWater(to)) {
            int cost = policy == null ? 0 : policy.cost(from, to, false, false);
            return cost < 0 ? -1 : cost + 18;
        }
        if (policy == null) return 0;
        if (onClimb(to)) return from.x() == to.x() && from.z() == to.z() ? 2 : 12;
        int floor = floor(to);
        int x = to.x(), z = to.z();
        Surface material = cells.material(x, floor, z);
        int cost = policyCost(from, to, material);
        if (cost < 0) return -1;
        int dx = to.x() - from.x(), dz = to.z() - from.z();
        int span = Math.max(Math.abs(dx), Math.abs(dz));
        if (span > 1) {
            cost += 23 + (span - 2) * 22;
            // A one-block landing with no level exit forces an immediate stop or turn.
            if (!levelFooting(offset(to, Integer.signum(dx), Integer.signum(dz), 1))) cost += 28;
            if (span == 2 && !levelFooting(offset(from, Integer.signum(dx), Integer.signum(dz), -1)))
                cost += 16;
        }
        double climb = Math.abs(to.surfaceY() - from.surfaceY());
        if (climb > .6 && !stair(from, to)) cost += to.surfaceY() > from.surfaceY() ? 30 : 20;
        else if (climb > .1) cost += 2;
        if (!cells.uniformFloor(x, floor, z) && !stair(from, to)) cost += 8;
        // Prefer the middle of a continuous path. Penalize exposed edges and one-block ridges.
        int edges = edge(x - 1, to, z) + edge(x + 1, to, z)
                + edge(x, to, z - 1) + edge(x, to, z + 1);
        return cost + material.cost + (edges >= 2 ? 23 : edges * 6);
    }

    private int edge(int x, Position from, int z) {
        int floor = floor(from);
        int support = cells.height(x, floor, z);
        if (support == CLEAR) {
            floor--;
            support = cells.height(x, floor, z);
        }
        return support <= 0 || from.surfaceY() - (floor + support / 16.0) > .6 ? 1 : 0;
    }

    boolean smoothFloor(Position p) {
        if (!cells.loaded(p.x(), p.z()) || !cells.uniformFloor(p.x(), floor(p), p.z())
                || onClimb(p) || inWater(p) || !valid(p, p)) return false;
        Surface material = cells.material(p.x(), floor(p), p.z());
        return material != Surface.CANOPY && material != Surface.OBSTACLE && visibleSurface(p).equals(p);
    }

    // A 2 m survey cell may cover a slab, stair or quantized height band.
    // Missing chunks give no evidence for excluding a crossing.
    boolean surveyMismatch(Position hint) {
        if (!cells.loaded(hint.x(), hint.z())) return false;
        for (int dy = -3; dy <= 3; dy++) {
            Position surface = supportAt(hint.x(), hint.y() + dy, hint.z(), true);
            if (surface == null) continue;
            Surface material = cells.material(surface.x(), floor(surface), surface.z());
            if (onClimb(surface) || inWater(surface)
                    || material != Surface.CANOPY && material != Surface.OBSTACLE) return false;
        }
        return true;
    }

    public Position start(double x, double y, double z) {
        return support(x, y, z, true);
    }

    /** The last third of a block can still support the player's 0.6 m wide footprint.
     * During a jump project down to a verified landing instead of treating air as a floor. */
    Position support(double x, double y, double z, boolean grounded) {
        int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
        var p = supportAt(ix, y, iz, grounded);
        if (p != null && (!grounded || Math.abs(p.surfaceY() - y) < .05)) return p;
        int dx = x - ix < .3 ? -1 : x - ix > .7 ? 1 : 0;
        int dz = z - iz < .3 ? -1 : z - iz > .7 ? 1 : 0;
        for (int i = 1; i <= 3; i++) {
            if ((i & 1) != 0 && dx == 0 || (i & 2) != 0 && dz == 0) continue;
            Position edge = supportAt(ix + ((i & 1) != 0 ? dx : 0), y, iz + ((i & 2) != 0 ? dz : 0), grounded);
            if (edge != null && (p == null || Math.abs(edge.surfaceY() - y) < Math.abs(p.surfaceY() - y))) p = edge;
        }
        return p;
    }

    private Position supportAt(int x, double y, int z, boolean grounded) {
        if (swimming) {
            Position feet = new Position(x, (int) Math.floor(y), z);
            if (swimSpace(feet)) return feet;
            Position below = new Position(x, feet.y() - 1, z);
            if (swimSpace(below) && y - below.y() <= 1.25) return below;
        }
        var ladder = rung(x, (int) Math.floor(y), z);
        if (ladder != null) return ladder;
        if (grounded) return surface(x, y, z, .51);
        var landing = surface(x, y - 1.10, z, 1.35);
        return landing != null && clearAbove(landing, Math.max(y, landing.surfaceY())) ? landing : null;
    }

    private boolean onClimb(Position p) {
        return p.fraction() == 0 && (cells.climbable(p.x(), p.y(), p.z())
                || cells.climbable(p.x(), p.y() - 1, p.z()));
    }

    private Position rung(int x, int y, int z) {
        if (!cells.climbable(x, y, z) && !cells.climbable(x, y - 1, z)) return null;
        Position p = new Position(x, y, z);
        return clearAbove(p, y) ? p : null;
    }

    @Override public boolean canClimb(Position a, Position b) {
        if (a.x() != b.x() || a.z() != b.z() || a.fraction() != 0 || b.fraction() != 0
                || Math.abs(a.y() - b.y()) != 1) return false;
        if (inWater(a) || inWater(b)) return swimSpace(a) && swimSpace(b);
        return cells.climbable(a.x(), Math.min(a.y(), b.y()), a.z())
                && clearAbove(a, a.y()) && clearAbove(b, b.y());
    }

    @Override public boolean allowsDiagonals() { return true; }
    @Override public boolean canStep(double rise) { return rise >= -1.5 && rise <= 1.25; }

    private Position adjacent(Position from, int x, int z) {
        // One half-block drop farther than a full stair. A standard jump can also clear
        // a full block from a slightly recessed dirt path or snow layer.
        return surface(x, from.surfaceY() - .125, z, 1.375);
    }

    /** One missing column, no sprint or status effects required. Check the whole arc and
     * both endpoints against known cells. Solid barriers, liquids and unknowns stop it. */
    private Position landing(Position from, int dx, int dz) {
        int x = from.x() + dx, z = from.z() + dz;
        if (!cells.loaded(x,z) || !cells.loaded(x + dx,z + dz) || onClimb(from)) return null;
        double peak = from.surfaceY() + 1.26;
        for (int y = floor(from); y <= Math.floor(peak + 1.799); y++) {
            if (cells.height(x,y,z) != CLEAR) return null;
        }
        if (!levelFooting(from) || !clearAbove(from, peak)) return null;
        var to = surface(x + dx, from.surfaceY(), z + dz, 1);
        if (to == null || !levelFooting(to) || !clearAbove(to, peak)) return null;
        // A downward jump can pass over hazards below the takeoff level.
        for (int y = floor(from) - 1; y >= Math.min(floor(from), floor(to)) - 1; y--) {
            if (cells.height(x, y, z) < 0) return null;
        }
        return to;
    }

    private static Position offset(Position p, int dx, int dz, int steps) {
        return new Position(p.x() + dx * steps, p.y(), p.z() + dz * steps, p.fraction());
    }

    private boolean levelFooting(Position p) {
        return cells.loaded(p.x(), p.z()) && p.equals(surface(p.x(), p.surfaceY(), p.z(), 0))
                && cells.uniformFloor(p.x(), floor(p), p.z()) && !onClimb(p)
                && cells.material(p.x(), floor(p), p.z()).cost < Surface.CANOPY.cost;
    }

    // The sprint edge starts three level steps before takeoff. The search records every
    // approach step, so arriving from the side cannot substitute for a straight runway.
    private boolean sprintGap(Position takeoff, int dx, int dz, int span) {
        if (!sprintAvailable || (span != 3 && span != 4)) return false;
        double peak = takeoff.surfaceY() + 1.26;
        for (int i = 1; i < span; i++) {
            Position gap = offset(takeoff, dx, dz, i);
            if (!cells.loaded(gap.x(), gap.z())) return false;
            for (int y = floor(gap) - 1; y <= Math.floor(peak + 1.799); y++)
                if (cells.height(gap.x(), y, gap.z()) != CLEAR) return false;
        }
        for (int n = -3; n <= 0; n++) {
            Position runway = offset(takeoff, dx, dz, n);
            if (!levelFooting(runway) || !cells.sprintFloor(runway.x(), floor(runway), runway.z())) return false;
        }
        Position end = offset(takeoff, dx, dz, span);
        return levelFooting(end) && cells.sprintFloor(end.x(), floor(end), end.z())
                && levelFooting(offset(end, dx, dz, 1))
                && clearAbove(takeoff, peak) && clearAbove(end, peak);
    }

    @Override public Iterable<RoutePlanner.Runup> runups(Position start) {
        if (!sprintAvailable) return List.of();
        List<RoutePlanner.Runup> options = null;
        for (int direction = 0; direction < 4; direction++) {
            int dx = direction == 0 ? 1 : direction == 1 ? -1 : 0;
            int dz = direction == 2 ? 1 : direction == 3 ? -1 : 0;
            Position takeoff = offset(start, dx, dz, 3);
            if (cells.height(takeoff.x() + dx, floor(start), takeoff.z() + dz) != CLEAR) continue;
            for (int span = 3; span <= 4; span++) {
                if (!sprintGap(takeoff, dx, dz, span)) continue;
                if (options == null) options = new ArrayList<>(2);
                options.add(new RoutePlanner.Runup(takeoff, offset(takeoff, dx, dz, span)));
            }
        }
        return options == null ? List.of() : options;
    }

    @Override public boolean canJump(Position from, Position to) {
        int dx = to.x() - from.x(), dz = to.z() - from.z();
        int span = Math.max(Math.abs(dx), Math.abs(dz));
        if (dx != 0 && dz != 0 || span < 2 || span > 4) return false;
        dx = Integer.signum(dx);
        dz = Integer.signum(dz);
        if (span > 2) return from.surfaceY() == to.surfaceY() && sprintGap(from, dx, dz, span);
        return from.equals(surface(from.x(), from.surfaceY(), from.z(), 0))
                && to.equals(landing(from, dx, dz));
    }

    @Override public List<Position> neighbors(Position p) {
        return neighbors(p, null);
    }

    @Override public List<Position> neighbors(Position p, Position goal) {
        List<Position> result = new ArrayList<>(8);
        boolean afloat = inWater(p);
        if (afloat) {
            if (!swimSpace(p)) return result;
            Position up = new Position(p.x(), p.y() + 1, p.z());
            if (swimSpace(up)) result.add(up);
            // Only explore a dive near a known submerged goal. Open-water crossings
            // stay near the surface instead of expanding the whole ocean column.
            if (goal != null && p.y() > goal.y() && Math.hypot(p.x() - goal.x(), p.z() - goal.z()) <= 8
                    && water(goal.x(), goal.y(), goal.z())) {
                Position down = new Position(p.x(), p.y() - 1, p.z());
                if (swimSpace(down)) result.add(down);
            }
        }
        boolean climbing = onClimb(p);
        if (climbing) {
            Position up = new Position(p.x(), p.y() + 1, p.z()), down = new Position(p.x(), p.y() - 1, p.z());
            if (canClimb(p, up)) result.add(up);
            if (canClimb(p, down)) result.add(down);
        }
        var east = add(p, p.x() + 1, p.z(), result);
        var west = add(p, p.x() - 1, p.z(), result);
        var south = add(p, p.x(), p.z() + 1, result);
        var north = add(p, p.x(), p.z() - 1, result);
        if (climbing || afloat) return result;
        diagonal(p, east, north, result);
        diagonal(p, east, south, result);
        diagonal(p, west, north, result);
        diagonal(p, west, south, result);
        return result;
    }

    private Position add(Position p, int x, int z, List<Position> result) {
        if (swimming) {
            Position next = shore(p, x, z);
            if (next != null) {
                result.add(next);
                return null;
            }
            if (inWater(p)) return null;
        }
        Position candidate = rung(x, p.y(), z);
        if (candidate == null) candidate = adjacent(p, x, z);
        // A shallow trench can be crossed directly even when dropping into it is also
        // possible. Generate both choices so the guide needn't force a dip and a climb.
        if (candidate == null || !onClimb(candidate) && p.surfaceY() - candidate.surfaceY() > .6) {
            var landing = landing(p, x - p.x(), z - p.z());
            if (landing != null && (candidate == null || landing.surfaceY() > candidate.surfaceY() + .6)) result.add(landing);
            if (candidate == null) return null;
        }
        if (!hasClearance(p, candidate)) return null;
        result.add(candidate);
        return candidate;
    }

    /** Enter at the surface, swim horizontally or leave onto a low, clear bank. */
    private Position shore(Position p, int x, int z) {
        if (inWater(p)) {
            Position level = new Position(x, p.y(), z);
            if (swimSpace(level)) return level;
            if (water(p.x(), p.y() + 1, p.z())) return null;
            Position land = adjacent(p, x, z);
            return land != null && land.surfaceY() >= p.surfaceY() && clearAbove(p, land.surfaceY()) ? land : null;
        }
        if (onClimb(p)) return null;
        for (int y = p.y(); y >= p.y() - 1; y--) {
            if (!water(x, y, z) || water(x, y + 1, z)) continue;
            Position surface = new Position(x, y, z);
            if (p.surfaceY() - y <= 1.5 && swimSpace(surface) && clearAbove(surface, p.surfaceY())) return surface;
        }
        return null;
    }

    // Allow a smooth diagonal over slab seams only when all four columns support
    // the player and a full-width sweep clears the highest part of the square.
    private Position corner(Position p, Position sideX, Position sideZ) {
        if (sideX == null || sideZ == null || onClimb(sideX) || onClimb(sideZ)) return null;
        double low = Math.min(p.surfaceY(), Math.min(sideX.surfaceY(), sideZ.surfaceY()));
        double high = Math.max(p.surfaceY(), Math.max(sideX.surfaceY(), sideZ.surfaceY()));
        if (high - low > .5) return null;
        var next = surface(sideX.x(), p.surfaceY(), sideZ.z(), .5);
        if (next == null || onClimb(next)) return null;
        high = Math.max(high, next.surfaceY());
        low = Math.min(low, next.surfaceY());
        if (high - low > .5 || high != low && (!clearAbove(p, high) || !clearAbove(next, high)
                || !clearAbove(sideX, high) || !clearAbove(sideZ, high))) return null;
        return next;
    }

    private void diagonal(Position p, Position sideX, Position sideZ, List<Position> result) {
        var next = corner(p, sideX, sideZ);
        if (next != null) result.add(next);
    }

    private Position surface(int x, double from, int z, double step) {
        int top = (int) Math.ceil(from + step) - 1;
        int bottom = (int) Math.ceil(from - step) - 1;
        for (int floor = top; floor >= bottom; floor--) {
            int height = cells.height(x, floor, z);
            if (height == CLEAR) continue;
            if (height < 0 || height > FULL) return null;
            var p = new Position(x, floor + height / FULL, z, height % FULL);
            if (Math.abs(p.surfaceY() - from) > step || !clearAbove(p, p.surfaceY())) return null;
            return p;
        }
        return null;
    }

    private boolean clearAbove(Position p, double high) {
        int head = (int) Math.floor(high + 1.799);
        int feet = p.fraction() == 0 ? p.y() : p.y() + 1;
        for (int y = feet; y <= head; y++) {
            if (cells.height(p.x(), y, p.z()) != CLEAR && !(y == feet && inWater(p))) return false;
        }
        return true;
    }

    private boolean hasClearance(Position a, Position b) {
        if (a.surfaceY() == b.surfaceY()) return true;
        return a.surfaceY() < b.surfaceY() ? clearAbove(a, b.surfaceY()) : clearAbove(b, a.surfaceY());
    }

    /** Separate actual jump inputs from automatic step-up and aligned stair ascents. */
    boolean requiresJump(Position from, Position to) {
        if (inWater(from) || inWater(to)) return false;
        int dx = Math.abs(to.x() - from.x()), dz = Math.abs(to.z() - from.z());
        if (Math.max(dx, dz) >= 2) return true;
        return dx + dz == 1 && to.surfaceY() - from.surfaceY() > .6 && !stair(from, to)
                && !onClimb(from) && !onClimb(to);
    }

    // One tick can put the center over open space beside a slab seam. Keep a nearby verified
    // step only if the complete body can pass through the narrow strip between it and the player.
    boolean besideAirborneStep(Position step, double x, double y, double z) {
        double dx = step.x() + .5 - x, dz = step.z() + .5 - z;
        if (dx * dx + dz * dz > 1.15 * 1.15 || y < step.surfaceY() - .125 || y > step.surfaceY() + 1.625)
            return false;
        int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
        for (int a = Math.min(ix, step.x()); a <= Math.max(ix, step.x()); a++) {
            for (int b = Math.min(iz, step.z()); b <= Math.max(iz, step.z()); b++) {
                if (!cells.loaded(a, b)) return false;
                for (int k = (int) Math.floor(y); k <= (int) Math.floor(y + 1.799); k++) {
                    int h = cells.height(a, k, b);
                    if (h < 0 || h != 0 && k + h / 16.0 > y + .001) return false;
                }
            }
        }
        return true;
    }

    private boolean stair(Position a, Position b) {
        Position high = a.surfaceY() > b.surfaceY() ? a : b;
        Position low = high == a ? b : a;
        // The first tread is half a block below the top. A recessed approach
        // can put that tread above the player's automatic step height.
        if (high.surfaceY() - low.surfaceY() > 1.1) return false;
        return cells.stair(high.x(), floor(high), high.z(), high.x() - low.x(), high.z() - low.z());
    }

    /** Revalidate a transition against current blocks, including the tile at the player's feet. */
    public boolean valid(Position previous, Position next) {
        int dx = Math.abs(next.x() - previous.x()), dz = Math.abs(next.z() - previous.z());
        if (inWater(previous) || inWater(next)) {
            if (previous.equals(next)) return swimSpace(next);
            if (dx + dz == 0) return canClimb(previous, next);
            return dx + dz == 1 && valid(previous, previous) && next.equals(shore(previous, next.x(), next.z()))
                    && penalty(previous, next) >= 0;
        }
        if (dx > 1 || dz > 1) return canJump(previous, next) && penalty(previous, next) >= 0;
        if (previous.equals(next)) return onClimb(next) ? clearAbove(next, next.y())
                : next.equals(surface(next.x(), next.surfaceY(), next.z(), 0));
        if (dx == 0 && dz == 0) return canClimb(previous, next);
        if (onClimb(next)) return dx + dz == 1 && previous.y() == next.y()
                && clearAbove(next, next.y()) && hasClearance(previous, next);
        if (policy != null && policyCost(previous, next, cells.material(next.x(), floor(next), next.z())) < 0) return false;
        if (dx == 1 && dz == 1) {
            return !onClimb(previous) && next.equals(corner(previous,
                    adjacent(previous, next.x(), previous.z()), adjacent(previous, previous.x(), next.z())));
        }
        return next.equals(adjacent(previous, next.x(), next.z())) && hasClearance(previous, next);
    }
}
