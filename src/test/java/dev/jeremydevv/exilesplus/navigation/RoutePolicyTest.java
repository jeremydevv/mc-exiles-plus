package dev.jeremydevv.exilesplus.navigation;

import dev.jeremydevv.exilesplus.navigation.RoutePlanner.Position;
import dev.jeremydevv.exilesplus.navigation.WalkingTerrain.Surface;
import dev.jeremydevv.exilesplus.poi.PoiCatalog;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RoutePolicyTest {
    @Test void surveyedLegCrossesOpenValleyAndClimbsBackOut() {
        var start = new Position(0, 80, 0);
        var end = new Position(16, 80, 0);
        var target = new Position(100, 80, 0);
        var camp = goal("safe", 100, 80, 0);
        var terrain = new WalkingTerrain((x, y, z) -> {
            if (z != 0 || x < 0 || x > 16) return -1;
            return y < 80 - Math.min(6, Math.min(x, 16 - x)) ? 16 : 0;
        });
        terrain.policy(new RoutePolicy(start, target, camp, List.of()));
        assertTrue(RoutePlanner.find(terrain, start, end, 100).isEmpty());
        terrain.policy(new RoutePolicy(start, target, camp, List.of(), start, end));
        var path = RoutePlanner.find(terrain, start, end, 100).orElseThrow().positions();
        assertTrue(path.contains(new Position(8, 74, 0)));
        assertEquals(end, path.getLast());
    }

    @Test void intermediateWaypointDoesNotGrantMineOrCoveredDescentExceptions() {
        var start = new Position(0, 80, 0);
        var target = new Position(100, 70, 0);
        var waypoint = new Position(16, 72, 0);
        var mine = goal("mines", 16, 80, 0);
        var policy = new RoutePolicy(start, target, goal("mines", 100, 70, 0), List.of(mine), start, waypoint);
        var previous = new Position(15, 73, 0);
        assertEquals(-1, policy.cost(previous, waypoint, true, false));
        assertFalse(policy.canEndPartial(waypoint, false));
        assertFalse(policy.canEndPartial(waypoint, true));
        var clear = new RoutePolicy(start, target, goal("safe", 100, 70, 0), List.of(), start, waypoint);
        assertEquals(0, clear.cost(previous, waypoint, false, false));
        assertEquals(-1, clear.cost(new Position(15, 70, 0), new Position(16, 69, 0), true, true));
    }

    @Test void distinguishesWalkableSlabSeamsFromExposedDrops() {
        var terrain = new WalkingTerrain(new WalkingTerrain.Cells() {
            @Override public int height(int x, int y, int z) {
                if (z == 0 && y == 1) return 8;
                return y < 0 || y == 0 && z != 2 ? 16 : 0;
            }
            @Override public Surface material(int x, int y, int z) { return Surface.ROAD; }
        });
        var start = new Position(0, 1, 0, 8);
        var end = new Position(5, 1, 0, 8);
        terrain.policy(new RoutePolicy(start, end, goal("safe", 5, 1, 0), List.of()));
        assertEquals(0, terrain.penalty(start, new Position(1, 1, 0, 8)));
        assertEquals(6, terrain.penalty(new Position(0, 1, 1), new Position(1, 1, 1)));
    }

    private static WikiPoi goal(String layer, int x, int y, int z) {
        return new WikiPoi(layer + "-" + x, "Test place", layer, "pin", x + .5, y, z + .5, "", "");
    }

    @Test void choosesAPavedDetourOverStraightGrass() {
        WalkingTerrain terrain = new WalkingTerrain(new WalkingTerrain.Cells() {
            public int height(int x, int y, int z) { return y <= 0 ? 16 : 0; }
            public Surface material(int x, int y, int z) {
                return z == 2 || x == 0 || x == 16 ? Surface.ROAD : Surface.ROUGH;
            }
        });
        var start = new Position(0,1,0);
        var end = new Position(16,1,0);
        terrain.policy(new RoutePolicy(start, end, goal("safe",16,1,0), List.of()));
        var result = RoutePlanner.find(terrain, start, end, 500).orElseThrow();
        assertTrue(result.positions().stream().anyMatch(p -> p.z() == 2 && p.x() == 8));
        assertFalse(result.positions().contains(new Position(8,1,0)));
    }

    @Test void campAcrossMineStaysOnRimEvenWithWalkableStairsDown() {
        var camp = goal("safe", 16, 80, 0);
        var mine = goal("mines", 8, 78, 0);
        var terrain = new WalkingTerrain(new WalkingTerrain.Cells() {
            public int height(int x, int y, int z) {
                int depth = Math.abs(z) <= 2 ? Math.clamp(Math.min(x - 2, 14 - x), 0, 5) : 0;
                return y <= 79 - depth ? 16 : 0;
            }
            public Surface material(int x, int y, int z) {
                return z == 3 ? Surface.ROAD : Surface.GROUND;
            }
        });
        var guide = new WalkingGuide(terrain);
        guide.catalog(new PoiCatalog(List.of(mine, camp)));
        for (int i = 0; i < 100; i++) {
            guide.tick(camp, .5, 80, .5);
            if (guide.status() == WalkingGuide.Status.FOLLOW) break;
        }
        assertEquals(WalkingGuide.Status.FOLLOW, guide.status());
        assertTrue(guide.visible().stream().anyMatch(p -> p.z() == 3));
        assertTrue(guide.visible().stream().allMatch(p -> p.surfaceY() >= 80));
    }

    @Test void distinctVerticalLevelsAtTheSameXZRemainSeparate() {
        var terrain = new WalkingTerrain((x,y,z) -> y == 79 || y == 69 ? 16 : 0);
        var upper = terrain.start(0,80,0);
        var lower = terrain.start(0,70,0);
        assertNotEquals(upper, lower);
        assertFalse(terrain.valid(upper, lower));
        assertTrue(RoutePlanner.find(terrain, upper, lower, 75).isEmpty());
        assertTrue(terrain.neighbors(upper).stream().allMatch(p -> p.y() == 80));
    }

    @Test void sealedDescentDoesNotBecomeAFalsePartialRoute() {
        var terrain = new WalkingTerrain((x,y,z) -> {
            if (z != 0 || x < 0 || x > 15) return -1;
            return y <= 79 - Math.min(6,x) ? 16 : 0;
        });
        var guide = new WalkingGuide(terrain);
        for (int i = 0; i < 15; i++) guide.tick(goal("safe",20,80,0), .5,80,.5);
        assertEquals(WalkingGuide.Status.BLOCKED, guide.status());
        assertTrue(guide.visible().isEmpty());
    }

    @Test void descentIsAllowedWhenTheMineItselfIsTheDestination() {
        WikiPoi mine = goal("mines", 9, 72, 0);
        var policy = new RoutePolicy(new Position(0,80,0), new Position(9,72,0), mine, List.of(mine));
        assertTrue(policy.cost(new Position(3,77,0), new Position(4,76,0),false,true) >= 0);
    }

    @Test void unrelatedCoveredEntranceIsAvoidedButAnElevatedBridgeCanCross() {
        var mine = goal("mines", 8,80,0);
        var policy = new RoutePolicy(new Position(0,80,0),new Position(60,78,0),goal("safe",60,78,0), List.of(mine));
        assertEquals(-1, policy.cost(new Position(1,80,0), new Position(2,79,0), true,true));
        assertEquals(0, policy.cost(new Position(1,91,0), new Position(2,91,0),true,false));
        assertTrue(policy.cost(new Position(3,75,0), new Position(2,76,0),false,true) >= 0);
    }

    @Test void climbsAlignedStairsInsteadOfJumpingUpFullBlocks() {
        var terrain = new WalkingTerrain(new WalkingTerrain.Cells() {
            @Override public int height(int x, int y, int z) {
                if (x < 0 || x > 8 || z < 0 || z > 1) return -1;
                return y < Math.clamp(x, 0, 4) + 1 ? 16 : 0;
            }
            @Override public Surface material(int x, int y, int z) { return Surface.ROAD; }
            @Override public boolean stair(int x, int y, int z, int dx, int dz) {
                return z == 1 && x >= 1 && x <= 4 && dx == 1 && dz == 0;
            }
        });
        var start = new Position(0,1,0);
        var end = new Position(8,5,0);
        terrain.policy(new RoutePolicy(start, end, goal("safe",8,5,0), List.of()));
        for (var path : List.of(RoutePlanner.find(terrain, start, end, 100).orElseThrow(),
                RoutePlanner.find(terrain, end, start, 100).orElseThrow())) {
            assertTrue(path.positions().contains(new Position(2,3,1)));
            assertFalse(path.positions().contains(new Position(2,3,0)));
        }
    }

    @Test void approachesAllFourCrystalElkPinsAcrossAContiguousBridge() {
        // Public pin coordinates, with a synthetic crossing and dead-end mine approach.
        var den = goal("mines", 146, 86, 532);
        var cave = goal("mines", 330, 76, 653);
        for (var camp : List.of(goal("safe", 164, 88, 574), goal("safe", 183, 88, 580),
                goal("safe", 369, 66, 677), goal("safe", 369, 66, 693))) {
            var mine = camp.y() == 88 ? den : cave;
            var terrain = new WalkingTerrain(new WalkingTerrain.Cells() {
                @Override public int height(int x, int y, int z) {
                    int east = x - (int) mine.x(), south = z - (int) mine.z();
                    if (east < -3 || east > 44 || south < -30 || south > 55) return -1;
                    if (Math.abs(south) <= 10 && (east < 9 || east > 11)) {
                        if (Math.abs(east) > 2 || south > 2) return 0;
                        int depth = Math.min(6, south + 11);
                        return y <= camp.y() - depth - 1 || y == camp.y() + 3 ? 16 : 0;
                    }
                    return y == camp.y() - 1 ? 16 : 0;
                }
                @Override public Surface material(int x, int y, int z) {
                    return x >= mine.x() + 8 && x <= mine.x() + 11 ? Surface.ROAD : Surface.GROUND;
                }
            });
            var guide = new WalkingGuide(terrain);
            guide.catalog(new PoiCatalog(List.of(camp, mine)));
            var p = new Position((int) mine.x(), (int) camp.y(), (int) mine.z() - 28);
            boolean crossed = false;
            for (int tick = 0; tick < 500; tick++) {
                guide.tick(camp, p.x() + .5, p.surfaceY(), p.z() + .5);
                if (guide.status() == WalkingGuide.Status.ARRIVED) break;
                assertNotEquals(WalkingGuide.Status.BLOCKED, guide.status(), camp.toString());
                if (guide.visible().isEmpty()) continue;
                assertTrue(guide.visible().stream().allMatch(q -> q.surfaceY() == camp.y()));
                p = guide.visible().get(1);
                if (p.z() == (int) mine.z()) {
                    crossed = true;
                    assertTrue(p.x() >= (int) mine.x() + 9 && p.x() <= (int) mine.x() + 11);
                }
            }
            assertTrue(crossed);
            assertEquals(WalkingGuide.Status.ARRIVED, guide.status(), camp.toString());
        }
    }
}
