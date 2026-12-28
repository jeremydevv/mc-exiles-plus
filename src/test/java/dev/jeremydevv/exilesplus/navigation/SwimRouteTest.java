package dev.jeremydevv.exilesplus.navigation;

import dev.jeremydevv.exilesplus.navigation.RoutePlanner.Position;
import dev.jeremydevv.exilesplus.navigation.WalkingTerrain.Cells;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.List;
import org.junit.jupiter.api.Test;
import static dev.jeremydevv.exilesplus.navigation.WalkingTerrain.*;
import static org.junit.jupiter.api.Assertions.*;

class SwimRouteTest {
    private static final Position START = new Position(0, 5, 0);
    private static final Position PIN = new Position(12, 1, 0);
    private static final Position BEACH = new Position(16, 5, 0);

    private static class Bay implements Cells {
        boolean blocked, missing, cliff;
        @Override public boolean loaded(int x, int z) { return !missing || x != 7; }
        @Override public boolean water(int x, int y, int z) {
            return x > 0 && x < 16 && z == 0 && y >= 0 && y <= 4 && !(blocked && x == 7 && y == 4);
        }
        @Override public int height(int x, int y, int z) {
            if (z != 0 || x < 0 || x > 16 || !loaded(x, z)) return BLOCKED;
            if (water(x, y, z) || blocked && x == 7 && y == 4) return BLOCKED;
            int floor = x == 0 ? 4 : x == 16 ? (cliff ? 7 : 4) : -1;
            return y <= floor ? FULL : CLEAR;
        }
    }

    @Test void swimmingIsOptInAndDivesStayCloseToThePin() {
        var terrain = new WalkingTerrain(new Bay());
        assertTrue(RoutePlanner.find(terrain, START, PIN, 500).isEmpty());
        assertTrue(RoutePlanner.find(terrain, START, BEACH, 500).isEmpty());
        terrain.swimming(true);
        var route = RoutePlanner.find(terrain, START, PIN, 500).orElseThrow().positions();
        assertEquals(PIN, route.getLast());
        assertTrue(route.contains(new Position(3, 4, 0)));
        for (int i = 1; i < route.size(); i++) {
            var p = route.get(i);
            assertTrue(terrain.valid(route.get(i - 1), p));
            assertFalse(terrain.requiresJump(route.get(i - 1), p));
            if (p.x() < 4) assertEquals(4, p.y());
        }
        var crossing = RoutePlanner.find(terrain, START, BEACH, 500).orElseThrow().positions();
        assertTrue(crossing.stream().filter(terrain::inWater).allMatch(p -> p.y() == 4));
        assertTrue(terrain.valid(crossing.get(crossing.size() - 2), BEACH));
        assertEquals(new Position(7, 4, 0), terrain.start(7.5, 4.82, .5));
        assertEquals(new Position(7, 1, 0), terrain.support(7.5, 1.32, .5, false));
        terrain.swimming(false);
        assertFalse(terrain.valid(START, route.get(1)));
        assertNull(terrain.start(7.5, 4.82, .5));
    }

    @Test void walkingGuideFollowsTheSelectedWaterRouteAndRequiresTheDive() throws InterruptedException {
        var guide = new WalkingGuide(new WalkingTerrain(new Bay()));
        var target = new WikiPoi("reef", "Reef", "safe", "camp", 12.5, 1, .5, "", "");
        guide.survey(new SurveyCorridor.Source() {
            public boolean swimsTo(Position goal) { return true; }
            public List<Position> plan(Position from, Position goal, WikiPoi spawn, List<Position> avoid) {
                return List.of();
            }
        });
        Position player = START;
        boolean swam = false;
        for (int tick = 0; tick < 1000; tick++) {
            boolean wet = player.x() > 0;
            guide.tick(target, player.x() + .5, player.surfaceY() + (wet ? .25 : 0), .5, !wet, wet);
            if (guide.status() == WalkingGuide.Status.ARRIVED) break;
            swam |= guide.status() == WalkingGuide.Status.SWIM;
            if (player.surfaceY() >= 3) assertFalse(guide.withinWalkingDistance(10));
            if (guide.visible().size() >= 2) player = guide.visible().get(1);
            // Real ticks are spaced apart. Give the asynchronous survey time to publish
            // before the simulated walker consumes its entire tick budget on a cold JVM.
            else Thread.sleep(1);
        }
        assertTrue(swam);
        assertEquals(WalkingGuide.Status.ARRIVED, guide.status());
        assertEquals(1, player.y());
    }

    @Test void aSubmergedWalkerCanReturnToADryWaypoint() {
        var bay = new Bay();
        var guide = new WalkingGuide(new WalkingTerrain(bay));
        var target = new WikiPoi("shore", "Shore", "safe", "camp", .5, START.y(), .5, "", "");
        Position p = PIN;
        for (int tick = 0; tick < 1000 && guide.status() != WalkingGuide.Status.ARRIVED; tick++) {
            boolean wet = bay.water(p.x(), p.y(), p.z());
            guide.tick(target, p.x() + .5, p.y(), .5, !wet, wet);
            if (guide.visible().size() >= 2) p = guide.visible().get(1);
        }
        assertEquals(WalkingGuide.Status.ARRIVED, guide.status());
    }

    @Test void aDetachedSearchRetainsTheOptInAndChecksThePinDepth() {
        var bay = new Bay() {
            @Override public RoutePlanner.Capture<Cells> capture(Position start, Position goal, int horizon) {
                return nanos -> this;
            }
        };
        var terrain = new WalkingTerrain(bay);
        var place = new WikiPoi("bay", "Bay", "safe", "pin", 12.5, 1, .5, "", "");
        terrain.policy(new RoutePolicy(START, PIN, place, List.of()));
        terrain.swimming(true);
        var pending = terrain.capture(START, PIN, 56);
        terrain.swimming(false);
        var detached = pending.advance(Long.MAX_VALUE);
        var surface = new Position(12, 4, 0);
        assertFalse(detached.isGoal(surface, PIN, 1.5));
        assertTrue(detached.penalty(START, new Position(1, 4, 0)) > 0);
        var search = new RoutePlanner.Search(detached, START, PIN, 500, 1.5);
        var result = search.advance(500, Long.MAX_VALUE);
        assertTrue(result.reached());
        assertEquals(PIN.y(), result.positions().getLast().y());
    }

    @Test void hazardsUnknownChunksAndHighBanksBlockSwimming() {
        var bay = new Bay();
        var terrain = new WalkingTerrain(bay);
        terrain.swimming(true);
        bay.blocked = true;
        assertTrue(RoutePlanner.find(terrain, START, BEACH, 500).isEmpty());
        assertFalse(terrain.valid(new Position(7, 3, 0), new Position(7, 3, 0)));
        bay.blocked = false;
        bay.missing = true;
        assertTrue(RoutePlanner.find(terrain, START, PIN, 500).isEmpty());
        bay.missing = false;
        bay.cliff = true;
        assertTrue(RoutePlanner.find(terrain, START, new Position(16, 8, 0), 500).isEmpty());
        assertTrue(RoutePlanner.find(terrain, new Position(16, 8, 0), START, 500).isEmpty());
    }
}
