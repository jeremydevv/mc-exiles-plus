package dev.jeremydevv.exilesplus.navigation;

import dev.jeremydevv.exilesplus.navigation.RoutePlanner.Position;
import dev.jeremydevv.exilesplus.navigation.RoutePlanner.Search;
import dev.jeremydevv.exilesplus.poi.PoiCatalog;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.multiplayer.ClientLevel;

/** A short rolling route. ClientLevel is read only while advancing this object on a client tick. */
public final class WalkingGuide {
    public enum Status { OFF, SEARCHING, FOLLOW, SPRINT_JUMP, SWIM, PARTIAL, BLOCKED, ARRIVED }
    private static final int VISIBLE = 16;
    private static final int LOOK_AHEAD = 56;
    private static final int MAX_NODES = 12_288;
    static final int WIDE_HORIZON = 96;
    private static final int WIDE_NODES = 49_152;
    // Detached snapshots can examine more alternatives within the eight-second limit.
    // The live fallback keeps its smaller expansion and per-tick limits.
    static final int WORKER_MULTIPLIER = 4;
    private static final int WIDE_COOLDOWN = 200;
    private static final int MAX_CONNECTOR = 6;
    private static final long SEARCH_NANOS = 350_000L;
    private final WalkingTerrain terrain;
    private final SurveyCorridor corridor = new SurveyCorridor();
    private WikiPoi destination, spawn, approach;
    private Position searchOrigin, searchGoal, routeGoal;
    private RoutePolicy routePolicy, searchPolicy;
    private boolean reachedLeg;
    private double routeTolerance;
    private Position target;
    private Search search;
    private List<Position> anchored = List.of();
    private Position tripStart;
    private PoiCatalog catalog = PoiCatalog.EMPTY;
    private List<WikiPoi> mines = List.of();
    private int delay;
    private int checks;
    private Position failedNear;
    private int finalFailures, wideCooldown;
    private boolean wideSearch, probing;
    private double lastX, lastY, lastZ;
    private List<Position> route = List.of();
    private List<Position> connector = List.of();
    private int step;
    private int extensions;
    private boolean full;
    private boolean refresh;
    private boolean trimmed;
    private List<Position> visible = List.of();
    private int jumpMask;
    private TrailLine line = TrailLine.EMPTY;
    private Status status = Status.OFF;
    private long searchStarts, discardedPlans, routeGaps;
    private long canceled, noPath, stale, redundant, offRoute, obstruction, peakSnapshot, lastSearchNanos;
    private long searchStart, lostSupport, outOfRange, noConnector, airborneLinks, planWorker;

    private long captureNanos, setupNanos, peakSlice, airborneHolds, failedOrigin, budgetExhausted;
    private long acceptedJumps, acceptedHalfSteps, acceptedClimbs;
    private int captureSlices, lastExpanded;
    private boolean lastReached;

    public record Timing(long canceled, long noPath, long stale, long redundant, long offRoute,
                         long obstruction, long peakSnapshotNanos, long lastPlanReadyNanos, long workerNanos,
                         long lostSupport, long outOfRange, long noConnector, long airborneLinks,
                         long setupNanos, long captureNanos, int captureSlices, long peakSliceNanos,
                         long failedOrigin, long budgetExhausted, int lastExpanded, boolean lastReached,
                         long airborneHolds, long acceptedJumps, long acceptedHalfSteps, long acceptedClimbs) { }

    public Timing timing() {
        return new Timing(canceled, noPath, stale, redundant, offRoute, obstruction, peakSnapshot,
                lastSearchNanos, planWorker, lostSupport, outOfRange, noConnector, airborneLinks,
                setupNanos, captureNanos, captureSlices, peakSlice, failedOrigin, budgetExhausted, lastExpanded,
                lastReached, airborneHolds, acceptedJumps, acceptedHalfSteps, acceptedClimbs);
    }

    public WalkingGuide(ClientLevel level) { this(new WalkingTerrain(new MinecraftCells(level))); }
    WalkingGuide(WalkingTerrain terrain) { this.terrain = terrain; }

    public Status status() { return status; }
    public List<Position> visible() { return visible; }
    public TrailLine line() { return visible.isEmpty() ? TrailLine.EMPTY : line; }
    public int jumpMask() { return visible.isEmpty() ? 0 : jumpMask; }
    public long searchStarts() { return searchStarts; }
    public long discardedPlans() { return discardedPlans; }
    public long routeGaps() { return routeGaps; }

    public void survey(SurveyCorridor.Source source) {
        if (corridor.source(source) && destination != null) replan();
    }

    private void replan() {
        cancelSearch();
        delay = checks = 0;
        refresh = true;
    }

    public void catalog(PoiCatalog current) {
        if (catalog == current) return;
        catalog = current;
        WikiPoi nextSpawn = SurveyCorridor.spawn(current);
        WikiPoi nextApproach = SurveyCorridor.walkingApproach(current, destination);
        if (!Objects.equals(spawn, nextSpawn) || !Objects.equals(approach, nextApproach)) {
            approach = nextApproach;
            spawn = nextSpawn;
            corridor.clear();
            if (destination != null) replan();
        }
        var updated = current.points().stream().filter(RoutePolicy::isMine).toList();
        if (updated.equals(mines)) return;
        mines = updated;
        if (tripStart != null) {
            replan();
            if (!route.isEmpty()) terrain.policy(routePolicy = policy(route.get(step), routeGoal, !routeGoal.equals(target)));
        }
    }

    public void clear() {
        destination = null;
        tripStart = null;
        corridor.clear();
        terrain.swimming(false);
        terrain.policy(null);
        reset(Status.OFF);
        visible = List.of();
    }

    private void reset(Status next) {
        cancelSearch();
        dropRoute();
        failedNear = null;
        finalFailures = wideCooldown = 0;
        status = next;
    }

    private void cancelSearch() {
        if (search != null) {
            search.cancel();
            canceled++;
            discardedPlans++;
        }
        search = null;
        anchored = List.of();
    }

    private void dropRoute() {
        routePolicy = null;
        route = connector = List.of();
        step = delay = checks = extensions = 0;
        refresh = trimmed = false;
        status = Status.SEARCHING;
    }

    public void sprintAvailable(boolean enabled) { terrain.sprintAvailable(enabled); }

    public void tick(WikiPoi goal, double x, double y, double z) {
        tick(goal, x, y, z, true);
    }

    public void tick(WikiPoi goal, double x, double y, double z, boolean onGround) {
        tick(goal, x, y, z, onGround, false);
    }

    public void tick(WikiPoi goal, double x, double y, double z, boolean onGround, boolean playerInWater) {
        if (goal == null) {
            if (destination != null) clear();
            visible = List.of();
            return;
        }
        boolean hadTrail = !visible.isEmpty();
        if (destination == null || !goal.id().equals(destination.id())
                || goal.distanceSquared(destination.x(), destination.y(), destination.z()) != 0
                || RoutePolicy.isMine(goal) != RoutePolicy.isMine(destination)) {
            tripStart = null;
            corridor.clear();
            int height = (int) Math.round(goal.y() * 16);
            approach = SurveyCorridor.walkingApproach(catalog, goal);
            target = new Position((int) Math.floor(goal.x()), Math.floorDiv(height, 16),
                    (int) Math.floor(goal.z()), Math.floorMod(height, 16));
            reset(Status.SEARCHING);
            hadTrail = false;
        }
        destination = goal;
        boolean swimming = playerInWater || corridor.swimsTo(target);
        terrain.swimming(swimming);
        onGround |= swimming && playerInWater;
        terrain.beginTick();
        if (onGround && goal.distanceSquared(x, y, z) <= 2.5 * 2.5 && atLanding(x, y, z)) {
            tripStart = null;
            corridor.clear();
            reset(Status.ARRIVED);
            visible = List.of();
            return;
        }

        if (tripStart != null && Math.hypot(x - lastX, z - lastZ) + Math.abs(y - lastY) > 8) {
            tripStart = null;
            corridor.clear();
            reset(Status.SEARCHING);
            hadTrail = false;
        }
        lastX = x;
        lastY = y;
        lastZ = z;
        long started = System.nanoTime();
        if (corridor.update(x, y, z, target, spawn, approach) && (route.isEmpty() || !full)) replan();
        if (delay > 0) delay--;
        if (wideCooldown > 0) wideCooldown--;
        if (!route.isEmpty()) {
            if (!reachedLeg && !trimmed && extensions < MAX_CONNECTOR
                    && route.getLast().distanceSquared(x, y, z) <= 2.25) extendFrontier();
            var link = nearest(route, step, x, y, z, onGround);
            if (link == null) {
                offRoute++;
                dropRoute();
            } else {
                step = link.index();
                connector = link.prefix();
                // Request a new line before a sideways drift exhausts the verified join.
                if (connector.size() >= 5 && delay == 0) refresh = true;
                validateCurrent();
            }
        }
        // The first departure needs solid footing. Later segments may join a checked
        // landing while the player is airborne, including repeated sprint jumps.
        if ((onGround || tripStart != null && (!hadTrail || !route.isEmpty())) && search == null && !corridor.pending() && delay == 0 && (route.isEmpty() || refresh
                || !full && route.size() - step <= VISIBLE + 8)) {
            beginSearch(x, y, z, onGround);
        }
        if (search != null) {
            terrain.policy(searchPolicy);
            var result = search.advance(64, SEARCH_NANOS - (System.nanoTime() - started));
            // Include the palette work in later ticks, not just the builder allocation.
            captureNanos = search.captureNanos();
            captureSlices = search.captureSlices();
            peakSlice = Math.max(peakSlice, search.peakSliceNanos());
            peakSnapshot = Math.max(peakSnapshot, setupNanos + captureNanos);
            if (result != null) accept(result, x, y, z, onGround);
            terrain.policy(routePolicy);
        }
        publish();
        if (hadTrail && visible.isEmpty()) routeGaps++;
    }

    private RoutePolicy policy(Position center, Position leg, boolean guided) {
        int radius = (wideSearch ? WIDE_HORIZON : LOOK_AHEAD) * 3 / 2 + 28;
        List<WikiPoi> nearby = mines.stream().filter(p -> Math.abs(p.x() - center.x()) <= radius
                && Math.abs(p.z() - center.z()) <= radius).toList();
        return guided ? new RoutePolicy(tripStart, target, destination, nearby, center, leg)
                : new RoutePolicy(tripStart, target, destination, nearby);
    }

    private boolean withinWideReach(Position origin) {
        // Ascending a step also advances horizontally. Use the planner's movement bound
        // and the vertical span the snapshot can actually capture.
        return RoutePlanner.withinHorizon(origin, target, WIDE_HORIZON)
                && Math.abs(origin.y() - target.y()) <= RouteSnapshot.MAX_VERTICAL_REACH;
    }

    private void beginSearch(double x, double y, double z, boolean grounded) {
        Position origin = terrain.support(x, y, z, grounded);
        if (origin == null) {
            failedOrigin++;
            if (route.isEmpty()) status = Status.BLOCKED;
            delay = grounded ? 2 : 1;
            return;
        }
        if (tripStart == null) tripStart = origin;
        // The next segment grows from a confirmed point ahead. Avoid changing the steps
        // the player is following just because two routes have almost identical costs.
        if (!refresh && !route.isEmpty() && route.size() > step + 8) {
            anchored = route.subList(step, step + 7);
            origin = anchored.getLast();
        } else anchored = List.of();
        searchGoal = corridor.next(origin, target);
        Position crossing = searchGoal.equals(target) ? null : corridor.crossingProbe(origin, searchGoal, target);
        Position bank = crossing == null ? null : terrain.start(crossing.x() + .5, crossing.surfaceY(), crossing.z() + .5);
        probing = bank != null && terrain.valid(bank, bank);
        if (probing) searchGoal = bank;
        searchOrigin = origin;
        if (failedNear != null && distance(origin, failedNear) > 8) {
            failedNear = null;
            finalFailures = wideCooldown = 0;
        }
        wideSearch = searchGoal.equals(target) && !corridor.joining() && withinWideReach(origin)
                && (corridor.localApproach() || finalFailures >= 2) && wideCooldown == 0;
        terrain.policy(searchPolicy = policy(origin, searchGoal, corridor.guided()));
        searchStart = System.nanoTime();
        int nodeLimit = wideSearch ? WIDE_NODES : MAX_NODES;
        search = new Search(terrain, origin, searchGoal, nodeLimit,
                probing ? 0 : searchGoal.equals(target) || corridor.joining() ? 1.5 : 3.0,
                wideSearch ? WIDE_HORIZON : LOOK_AHEAD, nodeLimit * WORKER_MULTIPLIER);
        setupNanos = System.nanoTime() - searchStart;
        searchStarts++;
        if (route.isEmpty()) status = Status.SEARCHING;
    }

    private void accept(RoutePlanner.Result result, double x, double y, double z, boolean grounded) {
        int limit = search.nodeLimit();
        double tolerance = search.tolerance();
        planWorker = search.workerNanos();
        lastExpanded = result.expanded();
        lastReached = result.reached();
        search = null;
        lastSearchNanos = System.nanoTime() - searchStart;
        var prefix = anchored;
        anchored = List.of();
        var candidate = result.positions();
        // A detached snapshot may accept a broader arrival ring around an
        // obstructed pin. Recheck that evidence even if every edge still exists.
        if (result.reached() && !terrain.isGoal(candidate.getLast(), searchGoal, tolerance)) {
            stale++;
            discardedPlans++;
            delay = 0;
            return;
        }
        if (probing && !result.reached()) {
            // A partial path toward a far bank offers no evidence of a crossing.
            // The next search resumes the original surveyed bridge approach.
            delay = 0;
            return;
        }
        if (candidate.size() == 1 && result.reached() && searchGoal.equals(target) && grounded
                && candidate.getFirst().equals(terrain.support(x, y, z, true))
                && terrain.isGoal(candidate.getFirst(), target, 1.5)) {
            // A marker inside a stall can have its nearest reachable landing at the player's feet.
            reset(Status.ARRIVED);
            return;
        }
        if (candidate.size() < 2) {
            noPath++;
            boolean finalMiss = !result.reached() && searchGoal.equals(target) && !corridor.joining()
                    && withinWideReach(searchOrigin);
            corridor.missed(terrain, searchOrigin, searchGoal);
            if (lastExpanded >= limit) budgetExhausted++;
            discardedPlans++;
            if (route.isEmpty() || trimmed && result.expanded() < limit) {
                dropRoute();
                status = Status.BLOCKED;
            }
            if (finalMiss) {
                if (failedNear == null) failedNear = searchOrigin;
                if (wideSearch) {
                    wideCooldown = WIDE_COOLDOWN;
                    finalFailures = 0;
                } else finalFailures++;
            }
            delay = 20;
            return;
        }
        if (!prefix.isEmpty()) candidate = splice(prefix, candidate);
        var link = nearest(candidate, 0, x, y, z, grounded);
        if (link == null || firstInvalid(candidate, link.index(), candidate.size()) >= 0
                || !result.reached() && !hasContinuation(candidate, searchGoal)) {
            stale++;
            discardedPlans++;
            delay = route.isEmpty() ? 2 : 6;
            return;
        }
        // Never replace a working trail with a shorter partial route to the same frontier.
        if (!route.isEmpty() && !refresh && !result.reached() && distance(candidate.getLast(), searchGoal) >= distance(route.getLast(), searchGoal)) {
            redundant++;
            discardedPlans++;
            delay = 20;
            return;
        }
        if (!grounded) airborneLinks++;
        for (int i = link.index() + 1; i < candidate.size(); i++) {
            Position a = candidate.get(i - 1), b = candidate.get(i);
            if (a.x() == b.x() && a.z() == b.z()) acceptedClimbs++;
            else if (terrain.requiresJump(a, b)) acceptedJumps++;
            else if (Math.abs(b.surfaceY() - a.surfaceY()) == .5) acceptedHalfSteps++;
        }
        if (probing) corridor.crossed();
        route = candidate;
        finalFailures = 0;
        routePolicy = searchPolicy;
        reachedLeg = result.reached();
        routeTolerance = tolerance;
        routeGoal = searchGoal;
        full = reachedLeg && routeGoal.equals(target);
        if (reachedLeg) corridor.advanced();
        step = link.index();
        connector = link.prefix();
        refresh = trimmed = false;
        checks = extensions = 0;
        delay = 12;
    }

    static List<Position> splice(List<Position> prefix, List<Position> tail) {
        // Cut loops when a detour doubles back on the previous segment.
        for (int i = 0; i < prefix.size(); i++) {
            int j = tail.indexOf(prefix.get(i));
            if (j < 0) continue;
            var merged = new ArrayList<Position>(i + tail.size() - j);
            merged.addAll(prefix.subList(0, i));
            merged.addAll(tail.subList(j, tail.size()));
            return List.copyOf(merged);
        }
        return tail;
    }

    private static double distance(Position p, Position target) {
        return Math.sqrt(p.distanceSquared(target.x() + .5, target.surfaceY(), target.z() + .5));
    }

    private record Link(int index, List<Position> prefix) { }

    private Link nearest(List<Position> path, int current, double x, double y, double z, boolean onGround) {
        int nearest = current;
        double best = path.get(current).distanceSquared(x, y, z);
        int first = Math.max(0, current - 4), lastJoin = path.size() - 1;
        for (int i = current; i + 1 < path.size(); i++) {
            Position a = path.get(i), b = path.get(i + 1);
            if (Math.max(Math.abs(b.x() - a.x()), Math.abs(b.z() - a.z())) < 3) continue;
            // A walker already at the lip may first have to turn back for a run-up.
            // Joining a later overlapping point would skip that part of the instructions.
            int runway = Math.max(0, i - 3);
            if (current < runway) lastJoin = runway;
            else first = Math.max(first, runway);
            break;
        }
        for (int i = first; i <= lastJoin; i++) {
            double d = path.get(i).distanceSquared(x, y, z);
            if (d < best) {
                nearest = i;
                best = d;
            }
        }
        if (best > (MAX_CONNECTOR + 1) * (MAX_CONNECTOR + 1)) {
            outOfRange++;
            return null;
        }
        if (!onGround) {
            // While crossing an air gap, keep the takeoff and its verified landing together.
            // There is intentionally no floor in the column below the player.
            for (int i = Math.max(0, nearest - 1); i <= nearest && i + 1 < path.size(); i++) {
                var a = path.get(i);
                var b = path.get(i + 1);
                int dx = b.x() - a.x(), dz = b.z() - a.z();
                int span = Math.max(Math.abs(dx), Math.abs(dz));
                if (span < 2) continue;
                double px = x - a.x() - .5, pz = z - a.z() - .5;
                double along = (px * dx + pz * dz) / span;
                if (along >= -.3 && along <= span - .15 && Math.abs(px * dz - pz * dx) <= .55 * span
                        && y >= Math.min(a.surfaceY(), b.surfaceY()) - .1
                        && y <= Math.max(a.surfaceY(), b.surfaceY()) + 1.6) return new Link(i, List.of());
            }
            if (nearest == path.size() - 1) nearest--;
        }
        Position next = path.get(nearest);
        boolean last = nearest == path.size() - 1;
        if ((int) Math.floor(x) == next.x() && (int) Math.floor(z) == next.z()
                && Math.abs(y - next.surfaceY()) <= (onGround ? .625 : 1.65)) {
            return last ? null : new Link(nearest, List.of());
        }
        // A climber can overlap the ladder while the center of their feet is just outside its block.
        if (!last && Math.abs(x - next.x() - .5) < .8 && Math.abs(z - next.z() - .5) < .8
                && Math.abs(y - next.surfaceY()) <= .625
                && (terrain.canClimb(next, path.get(nearest + 1))
                    || nearest > 0 && terrain.canClimb(path.get(nearest - 1), next))) {
            return new Link(nearest, List.of());
        }
        Position player = terrain.support(x, y, z, onGround);
        if (player == null) {
            if (!onGround && !last && terrain.besideAirborneStep(next, x, y, z)) {
                airborneHolds++;
                return new Link(nearest, List.of());
            }
            lostSupport++;
            return null;
        }
        Link link = join(path, nearest, player);
        if (link != null) return link;
        // At a switchback or stair edge the closest step can be behind a wall or on
        // another floor. Check nearby steps in walking order before giving up.
        for (int offset = 1; offset <= 3; offset++) {
            if (nearest + offset < path.size() && (link = join(path, nearest + offset, player)) != null) return link;
            if (nearest >= offset && (link = join(path, nearest - offset, player)) != null) return link;
        }
        noConnector++;
        return null;
    }

    private Link join(List<Position> path, int index, Position player) {
        var next = path.get(index);
        boolean last = index == path.size() - 1;
        if (player.equals(next)) return last ? null : new Link(index, List.of());
        if (terrain.valid(player, next)) return new Link(index, List.of(player));
        return connect(player, next, index);
    }

    /** Bridge a late replan only through a confirmed forward exit, never into an unknown chunk. */
    private void extendFrontier() {
        Position end = route.getLast();
        if (!terrain.valid(end, end) || !terrain.canEndPartial(end)) return;
        Position best = null;
        double remaining = distance(end, routeGoal);
        for (Position next : terrain.neighbors(end)) {
            double d = distance(next, routeGoal);
            if (d >= remaining || route.contains(next) || terrain.penalty(end, next) < 0
                    || !terrain.canEndPartial(next)) continue;
            if (!terrain.unloadedAhead(next, routeGoal) && !RoutePlanner.hasExit(terrain, end, next, routeGoal)) continue;
            best = next;
            remaining = d;
        }
        if (best == null) return;
        var extended = new ArrayList<>(route);
        extended.add(best);
        route = extended;
        extensions++;
        delay = 0;
    }

    /** A short, verified join to the original trail. Never extend a previous connector. */
    private Link connect(Position player, Position join, int index) {
        if (Math.max(Math.abs(player.x() - join.x()), Math.abs(player.z() - join.z())) > MAX_CONNECTOR) return null;
        var prefix = new ArrayList<Position>(MAX_CONNECTOR);
        Position p = player;
        while (!p.equals(join) && prefix.size() < MAX_CONNECTOR) {
            prefix.add(p);
            Position best = null;
            double distance = p.distanceSquared(join.x() + .5, join.surfaceY(), join.z() + .5);
            for (Position next : terrain.neighbors(p)) {
                double d = next.distanceSquared(join.x() + .5, join.surfaceY(), join.z() + .5);
                if (d < distance && terrain.penalty(p, next) >= 0) {
                    best = next;
                    distance = d;
                }
            }
            if (best == null) return null;
            p = best;
        }
        return p.equals(join) ? new Link(index, prefix) : null;
    }

    private int firstInvalid(List<Position> path, int start, int end) {
        if (!terrain.valid(path.get(start), path.get(start))) return start;
        for (int i = start + 1; i < end; i++) {
            if (!terrain.valid(path.get(i - 1), path.get(i))) return i;
        }
        return -1;
    }

    private boolean hasContinuation(List<Position> path, Position goal) {
        Position end = path.getLast();
        return terrain.canEndPartial(end) && (terrain.unloadedAhead(end, goal)
                || RoutePlanner.hasExit(terrain, path.get(path.size() - 2), end, goal));
    }

    private void validateCurrent() {
        if (reachedLeg && !terrain.isGoal(route.getLast(), routeGoal, routeTolerance)) {
            full = reachedLeg = false;
            replan();
        }
        // Always check rendered steps and the exit. Amortize the rest of a long route.
        int end = checks++ % 4 == 0 ? route.size() : Math.min(step + VISIBLE + 1, route.size());
        int invalid = firstInvalid(route, step, end);
        if (invalid < 0 && (reachedLeg || (trimmed ? hasDetour(route.getLast()) : hasContinuation(route, routeGoal)))) return;
        if (invalid < 0) invalid = route.size();
        // Keep only a safe prefix with a real branch. A sealed corridor has no such branch.
        for (int i = invalid - 1; i > step; i--) {
            if (!hasDetour(route.get(i))) continue;
            route = route.subList(0, i + 1);
            full = reachedLeg = false;
            trimmed = refresh = true;
            cancelSearch();
            delay = checks = 0;
            return;
        }
        obstruction++;
        dropRoute();
    }

    private boolean hasDetour(Position p) {
        if (!terrain.canEndPartial(p)) return false;
        for (Position next : terrain.neighbors(p)) {
            if (route.contains(next) || terrain.penalty(p, next) < 0) continue;
            if (terrain.unloadedAhead(next, routeGoal) || RoutePlanner.hasExit(terrain, p, next, routeGoal)) return true;
        }
        return false;
    }

    private boolean atLanding(double x, double y, double z) {
        Position player = terrain.start(x, y, z);
        if (player == null || Math.abs(player.surfaceY() - target.surfaceY()) > 1.5) return false;
        if (full && !route.isEmpty() && player.equals(route.getLast()) && terrain.isGoal(player, target, 1.5)) return true;
        int adjacent = Math.abs(player.x() - target.x()) + Math.abs(player.z() - target.z());
        if (adjacent > 2) return false;
        if (terrain.inWater(target)) return terrain.isGoal(player, target, 1.5);
        if (terrain.valid(target, target)) return terrain.isGoal(player, target, 1.5) && terrain.valid(player, target);
        if (adjacent > 1) return false;
        // A stall can occupy the pin itself. Require a landing immediately beside it.
        if (tripStart == null) tripStart = player;
        if (route.isEmpty()) terrain.policy(policy(player, target, false));
        return terrain.isGoal(player, target, 1.5);
    }

    /** Called after tick. Measure the verified final approach on collision surfaces. */
    public boolean withinWalkingDistance(double metres) {
        if (status == Status.ARRIVED) return true;
        if (!full || route.isEmpty() || route.size() - step + connector.size() > VISIBLE + 1) return false;
        Position last = route.getLast();
        if (!terrain.isGoal(last, target, 1.5)) return false;
        double remaining = Math.sqrt(last.distanceSquared(destination.x(), destination.y(), destination.z()));
        Position previous = terrain.support(lastX, lastY, lastZ, true);
        if (previous == null || terrain.inWater(target) && (!terrain.inWater(previous)
                || Math.abs(previous.surfaceY() - target.surfaceY()) > 1.5)) return false;
        remaining += Math.sqrt(previous.distanceSquared(lastX, lastY, lastZ));
        for (int i = step - connector.size(); i < route.size(); i++) {
            Position next = i < step ? connector.get(i - step + connector.size()) : route.get(i);
            if (!terrain.valid(previous, next)) return false;
            remaining += distance(previous, next);
            if (remaining > metres) return false;
            previous = next;
        }
        return true;
    }

    private void publish() {
        if (route.isEmpty()) {
            visible = List.of();
            return;
        }
        int end = Math.min(step + VISIBLE + 1 - connector.size(), route.size());
        var points = new ArrayList<Position>(connector.size() + end - step);
        int previousJumps = jumpMask;
        jumpMask = 0;
        Position previous = null;
        for (int i = step - connector.size(); i < end; i++) {
            Position p = i < step ? connector.get(i - step + connector.size()) : route.get(i);
            // Measure collision surfaces before applying the cosmetic lift for snow.
            if (previous != null && terrain.requiresJump(previous, p)) jumpMask |= 1 << (points.size() - 1);
            points.add(terrain.visibleSurface(p));
            previous = p;
        }
        if (!points.equals(visible) || previousJumps != jumpMask || !line.stillClear(terrain)) {
            visible = List.copyOf(points);
            line = TrailLine.smooth(terrain, visible, jumpMask);
        }
        boolean sprintJump = false;
        for (int i = step; connector.isEmpty() && i < Math.min(end - 1, step + 4); i++) {
            Position a = route.get(i), b = route.get(i + 1);
            if (Math.max(Math.abs(a.x() - b.x()), Math.abs(a.z() - b.z())) >= 3) sprintJump = true;
        }
        if (sprintJump) status = Status.SPRINT_JUMP;
        else if (terrain.inWater(route.get(step))) status = Status.SWIM;
        else status = reachedLeg ? Status.FOLLOW : Status.PARTIAL;
    }
}
