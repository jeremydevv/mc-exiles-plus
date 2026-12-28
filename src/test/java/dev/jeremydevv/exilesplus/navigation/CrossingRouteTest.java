package dev.jeremydevv.exilesplus.navigation;

import dev.jeremydevv.exilesplus.navigation.RoutePlanner.Position;
import dev.jeremydevv.exilesplus.navigation.RoutePlanner.Result;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CrossingRouteTest {
    private static Position at(int x, int z) { return new Position(x, 1, z); }

    // A reversible, bounded map with a three-wide paved bridge. The full-width river is
    // also open at the endpoints, so the planner must choose the crossing in each direction.
    record Course(int gap, int bridge, boolean obstructed) implements WalkingTerrain.Cells {
        public int height(int x, int y, int z) {
            if (x < -12 || x > gap + 13 || z < -6 || z > bridge + 4) return WalkingTerrain.BLOCKED;
            if (y == 3 && x == 1 && Math.abs(z) <= 1 && obstructed) return WalkingTerrain.FULL;
            boolean deck = Math.abs(z - bridge) <= 1;
            return y == 0 && (x <= 0 || x > gap || deck) ? WalkingTerrain.FULL : WalkingTerrain.CLEAR;
        }

        public WalkingTerrain.Surface material(int x, int y, int z) {
            return WalkingTerrain.Surface.ROAD;
        }
    }

    static WalkingTerrain terrain(Course course, Position start, Position goal) {
        var terrain = new WalkingTerrain(course);
        var poi = new WikiPoi("camp","Camp","safe","camp",goal.x()+.5,1,goal.z()+.5,"","");
        terrain.policy(new RoutePolicy(start, goal, poi, List.of()));
        return terrain;
    }

    static int jumps(List<Position> path) {
        int count = 0;
        for (int i = 1; i < path.size(); i++)
            if (Math.abs(path.get(i).x() - path.get(i - 1).x()) > 1) count++;
        return count;
    }

    static int score(WalkingTerrain terrain, List<Position> path) {
        int cost = 0;
        for (int i = 1; i < path.size(); i++) {
            Position a = path.get(i - 1), b = path.get(i);
            int dx = Math.abs(b.x() - a.x()), dz = Math.abs(b.z() - a.z());
            cost += dx != 0 && dz != 0 ? 14 : 10 * (dx + dz);
            cost += terrain.penalty(a, b);
            assertTrue(terrain.valid(a, b), () -> "Invalid transition " + a + " -> " + b);
        }
        return cost;
    }

    @Test void ranksBridgesAndDifferentJumpSpansInBothDirections() {
        for (int gap = 1; gap <= 3; gap++) {
            for (int bridge : new int[]{2, 15}) {
                var course = new Course(gap, bridge, false);
                for (boolean reverse : new boolean[]{false, true}) {
                    Position left = at(-5, 0), right = at(gap + 6, 0);
                    Position start = reverse ? right : left, goal = reverse ? left : right;
                    var terrain = terrain(course, start, goal);
                    terrain.sprintAvailable(true);
                    var shortPlan = RoutePlanner.Search.detached(terrain, start, goal, 12288, 0, 48, 1_000_000_000L);
                    var longPlan = RoutePlanner.Search.detached(terrain, start, goal, 12288, 0, 48, 8_000_000_000L);
                    assertTrue(shortPlan.reached() && longPlan.reached());
                    assertTrue(score(terrain, longPlan.positions()) <= score(terrain, shortPlan.positions()));
                    assertEquals(bridge == 2 ? 0 : 1, jumps(longPlan.positions()), course.toString());
                    if (gap > 1 && bridge == 15) verifyRunway(longPlan, reverse ? -1 : 1, gap + 1);
                }
            }
        }
    }

    @Test void detachedWorkerHasRoomToFinishTheTerracedValleyBothWays() throws Exception {
        WalkingTerrain.Cells valley = new WalkingTerrain.Cells() {
            public int height(int x, int y, int z) {
                if (Math.abs(x) > 80 || Math.abs(z) > 64) return WalkingTerrain.BLOCKED;
                if (x > 0 && x < 4 && Math.abs(z - 26) > 1) return 0;
                if ((x == -13 || x == 16) && Math.abs(z) <= 20 && Math.abs(z + (x < 0 ? 13 : -13)) > 1)
                    return y >= 0 && y <= 4 ? 16 : 0;
                int h = Math.abs(x) < 7 || Math.abs(z - 26) <= 1 ? 0
                        : Math.abs(Math.floorDiv(x, 7) + Math.floorDiv(z, 5)) % 3;
                return y == h ? 16 : 0;
            }
            public WalkingTerrain.Surface material(int x, int y, int z) {
                return Math.abs(z - 26) <= 1 ? WalkingTerrain.Surface.ROAD : WalkingTerrain.Surface.ROUGH;
            }
            public RoutePlanner.Capture<WalkingTerrain.Cells> capture(Position a, Position b, int horizon) {
                return nanos -> this; // The fixture is immutable.
            }
        };
        Position west = new Position(-37,1,0), east = new Position(37,3,0);
        for (boolean reverse : new boolean[]{false,true}) {
            Position start = reverse ? east : west, goal = reverse ? west : east;
            var terrain = new WalkingTerrain(valley);
            terrain.sprintAvailable(true);
            var poi = new WikiPoi("camp","Camp","safe","camp",goal.x()+.5,goal.y(),.5,"","");
            terrain.policy(new RoutePolicy(start,goal,poi,List.of()));
            int normalLimit = 49152;
            var search = new RoutePlanner.Search(terrain,start,goal,normalLimit,1.5,96,
                    normalLimit * WalkingGuide.WORKER_MULTIPLIER);
            Result result = null;
            for (int tick = 0; tick < 10000 && result == null; tick++) {
                result = search.advance(64,350000);
                if (result == null) Thread.sleep(1);
            }
            assertNotNull(result);
            assertTrue(result.reached());
            score(terrain,result.positions());
        }
    }

    @Test void refiningTheFirstCompleteRouteCanReplaceAJumpWithTheBridge() {
        var course = new Course(1,3,false);
        for (boolean reverse : new boolean[]{false,true}) {
            Position start = at(reverse ? 7 : -5, 0), goal = at(reverse ? -5 : 7, 0);
            var terrain = terrain(course,start,goal);
            terrain.sprintAvailable(true);
            var first = RoutePlanner.Search.detached(terrain,start,goal,12,0,48,8_000_000_000L);
            var refined = RoutePlanner.Search.detached(terrain,start,goal,12288,0,48,8_000_000_000L);
            assertTrue(first.reached() && refined.reached());
            assertEquals(1,jumps(first.positions()));
            assertEquals(0,jumps(refined.positions()));
            assertTrue(score(terrain,refined.positions()) < score(terrain,first.positions()));
        }
    }

    private static void verifyRunway(Result plan, int direction, int span) {
        var path = plan.positions();
        for (int i = 1; i < path.size(); i++) {
            Position lip = path.get(i - 1), end = path.get(i);
            if (end.x() - lip.x() != direction * span) continue;
            for (int j = 1; j <= 3; j++) assertEquals(at(lip.x() - direction * j, lip.z()), path.get(i - 1 - j));
            return;
        }
        fail("Missing sprint jump");
    }

    @Test void rejectsBadRunwayCeilingLandingAndUnknownsInEachDirection() {
        for (int gap : new int[]{2,3}) {
            var parent = new Course(gap, 15, false);
            for (int sign : new int[]{-1,1}) {
                Position lip = at(sign == 1 ? 0 : gap + 1, 0), end = at(lip.x() + sign * (gap + 1), 0);
                class Ground implements WalkingTerrain.Cells {
                    Position missing, uneven, ceiling, unknown;
                    public int height(int x, int y, int z) {
                        var p = at(x, z);
                        if (y == 3 && p.equals(ceiling)) return 16;
                        if (y == 0 && p.equals(missing)) return 0;
                        return parent.height(x,y,z);
                    }
                    public boolean loaded(int x, int z) { return !at(x,z).equals(unknown); }
                    public boolean uniformFloor(int x, int y, int z) { return !at(x,z).equals(uneven); }
                }
                var ground = new Ground();
                var terrain = new WalkingTerrain(ground);
                assertFalse(terrain.canJump(lip, end));
                terrain.sprintAvailable(true);
                assertTrue(terrain.canJump(lip, end));
                ground.missing = at(lip.x() - 2 * sign, 0);
                assertFalse(terrain.canJump(lip, end));
                ground.missing = at(end.x() + sign, 0);
                assertFalse(terrain.canJump(lip, end));
                ground.missing = null;
                ground.uneven = end;
                assertFalse(terrain.canJump(lip, end));
                ground.uneven = null;
                for (int n = 0; n <= gap + 1; n++) {
                    ground.ceiling = at(lip.x() + n * sign, 0);
                    assertFalse(terrain.canJump(lip, end));
                    ground.unknown = ground.ceiling;
                    ground.ceiling = null;
                    assertFalse(terrain.canJump(lip, end));
                    ground.unknown = null;
                }
            }
        }
    }

    @Test void sprintRunwayAndBrakingSpaceAreDirectional() {
        var course = new Course(3,15,false);
        var terrain = new WalkingTerrain((x,y,z) -> x == -2 && y == 0 ? 0 : course.height(x,y,z));
        terrain.sprintAvailable(true);
        assertFalse(terrain.canJump(at(0,0),at(4,0)));
        assertTrue(terrain.canJump(at(4,0),at(0,0)));
    }

    @Test void guideKeepsTheRunwayWhenStartingAtTheLipAndTheArcWhileAirborne() {
        var course = new Course(3,24,false);
        var terrain = new WalkingTerrain(course);
        var guide = new WalkingGuide(terrain);
        guide.sprintAvailable(true);
        var poi = new WikiPoi("camp","Camp","safe","camp",10.5,1,.5,"","");
        for (int i = 0; i < 1000 && guide.visible().isEmpty(); i++) guide.tick(poi,.5,1,.5);
        var path = guide.visible();
        assertTrue(path.size() >= 8, path::toString);
        assertEquals(at(-1,0),path.get(1));
        for (int x : new int[]{-1,-2,-3,-2,-1,0}) guide.tick(poi,x+.5,1,.5);
        assertEquals(List.of(at(0,0),at(4,0)),guide.visible().subList(0,2));
        assertEquals(WalkingGuide.Status.SPRINT_JUMP, guide.status());
        for (double x = 1; x < 4.3; x += .25) {
            guide.tick(poi,x,2.1,.5,false);
            assertEquals(List.of(at(0,0),at(4,0)),guide.visible().subList(0,2));
        }
        guide.tick(poi,4.5,1,.5);
        assertEquals(at(4,0),guide.visible().getFirst());
        assertEquals(0,guide.routeGaps());
    }

    @Test void picksAnOffsetCrossingUnderALowCeiling() {
        var course = new Course(3, 20, true);
        for (boolean reverse : new boolean[]{false,true}) {
            Position start = at(reverse ? 10 : -6, 0), end = at(reverse ? -6 : 10, 0);
            var terrain = terrain(course,start,end);
            terrain.sprintAvailable(true);
            var plan = RoutePlanner.find(terrain,start,end,12288).orElseThrow();
            verifyRunway(plan, reverse ? -1 : 1, 4);
            score(terrain,plan.positions());
            assertTrue(plan.positions().stream().anyMatch(p -> Math.abs(p.z()) >= 2));
        }
    }
}
