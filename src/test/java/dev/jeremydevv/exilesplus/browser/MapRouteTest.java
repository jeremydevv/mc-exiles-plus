package dev.jeremydevv.exilesplus.browser;

import dev.jeremydevv.exilesplus.browser.MapRoute.Point;
import dev.jeremydevv.exilesplus.navigation.RoutePlanner;
import dev.jeremydevv.exilesplus.navigation.SurveyCorridor;
import dev.jeremydevv.exilesplus.navigation.RoutePlanner.Position;
import dev.jeremydevv.exilesplus.navigation.WalkingTerrain;
import dev.jeremydevv.exilesplus.poi.WikiMapData.Ground;
import dev.jeremydevv.exilesplus.poi.PoiCatalog;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import static dev.jeremydevv.exilesplus.browser.MapGroundTest.*;
import static org.junit.jupiter.api.Assertions.*;

class MapRouteTest {
    @Test void buriedWikiPinsHandOffFromTheirAssociatedStopButKeepNearbyLandings() throws IOException {
        var grid = new Ground("ground.test.bin", 128, 32, -192, -368);
        var data = new byte[MapGround.byteLength(grid)];
        for (int i = 0; i < grid.columns() * grid.rows(); i++) data[3 * i] = (byte) 168;
        var end = new Position(-32, 86, -360);
        int center = 4 * grid.columns() + 80;
        data[3 * center] = (byte) 210;
        var mine = new WikiPoi("waystone:delve", "Delve Mines", "special", "mine", -32, 86, -360, "", "");
        var stop = new WikiPoi("flight:delve", "Delve Mines", "flight", "flight", -17.7, 105, -316.4, "", "");
        var catalog = new PoiCatalog(List.of(mine, stop));
        var map = MapGround.decode(grid, gzip(data));
        assertEquals(stop, SurveyCorridor.walkingApproach(catalog, mine));
        var flight = new Position(-18,105,-317);
        var far = new Position(-185,105,-321);
        assertNull(map.surveyGoal(flight, end, stop));
        assertEquals(flight, map.surveyGoal(far, end, stop));
        data[3 * (center + 1)] = (byte) 149;
        var landing = MapGround.decode(grid, gzip(data));
        assertEquals(end, landing.surveyGoal(far, end, stop));
    }

    @Test void aMineExitJoinsItsOwnFloorOrHandsOffToLocalBlocks() throws IOException {
        var data = land();
        var start = new Position(1, 64, 1);
        var end = new Position(15, 64, 1);
        int roofCell = 6 * GRID.columns() + 4;
        data[3 * roofCell] = (byte) 188;
        var map = MapGround.decode(GRID, gzip(data));
        var route = map.plan(start, end, null, List.of());
        assertFalse(route.isEmpty());
        assertEquals(64, route.getFirst().y());
        assertNotEquals(start, route.getFirst());
        assertTrue(route.getFirst().distanceSquared(1.5,64,1.5) <= 144);
        for (int i = 0; i < GRID.columns() * GRID.rows(); i++) data[3*i] = (byte) 188;
        var buried = MapGround.decode(GRID, gzip(data));
        var surfaceGoal = new Position(15,125,1);
        assertNull(buried.surveyGoal(start, surfaceGoal, null));
        assertTrue(buried.plan(start, surfaceGoal, null, List.of()).isEmpty());
    }

    @Test void submergedDepartureCanReachShoreAndReturn() throws IOException {
        var data = land();
        for (int row = 0; row < GRID.rows(); row++)
            for (int col = 7; col <= 9; col++) data[3 * (row * GRID.columns() + col) + 1] = 4;
        var map = MapGround.decode(GRID, gzip(data));
        var reef = new Position(11,59,1);
        var shore = new Position(1,64,1);
        assertEquals(shore, map.plan(reef,shore,null,List.of()).getLast());
        assertEquals(map.height(map.index(reef.x(),reef.z())), map.plan(shore,reef,null,List.of()).getLast().y());
        assertFalse(map.plan(shore, new Position(17,64,1), null, List.of()).stream()
                .anyMatch(p -> map.waterDestination(map.index(p.x(),p.z()))));
    }

    @Test void aLowerFloorKeepsItsLevelRouteButDefersAnUncertainSteepSeam() throws IOException {
        var data = land();
        int center = 6 * GRID.columns() + 4;
        data[3 * center] = (byte) 161;
        data[3 * center + 2] = 32;
        int aux = 6 * GRID.columns() * GRID.rows() + 3 * (3 * (GRID.columns() / 2) + 2);
        data[aux] = 127;
        var map = MapGround.decode(GRID, gzip(data));
        var under = new Position(1,65,1);
        var road = new Position(15,64,1);
        assertFalse(map.plan(under,road,null,List.of()).isEmpty());
        assertFalse(map.plan(road,under,null,List.of()).isEmpty());
        // Make the lower surface even, permitting a four-block cardinal contour.
        for (int i = 0; i < GRID.columns() * GRID.rows(); i++)
            data[3*i] = (byte) (i % GRID.columns() >= 8 ? 132 : 128);
        data[3 * center] = (byte) 161;
        data[aux] = (byte) 128;
        var steep = MapGround.decode(GRID,gzip(data));
        var start = new Position(1,66,1);
        var high = new Position(15,69,1);
        assertTrue(steep.plan(start,high,null,List.of()).isEmpty());
        assertTrue(steep.plan(high,start,null,List.of()).isEmpty());
    }

    @Test void keepsExactBlockEndpointsOnTheSameSurveyedSurface() throws IOException {
        var map = MapGround.decode(GRID, gzip(land()));
        var start = new Position(0,64,0);
        var goal = new Position(12,64,0);
        var path = map.plan(start,goal,null,List.of());
        assertEquals(start,path.getFirst());
        assertEquals(goal,path.getLast());
        var sameCell = new Position(1,64,1);
        assertEquals(List.of(start,sameCell),map.plan(start,sameCell,null,List.of()));
    }

    @Test void aGentlerCrossingCanBeatADirectFourBlockContourBothWays() throws IOException {
        var grid = new Ground("ground.test.bin",32,32,0,0);
        var data = new byte[MapGround.byteLength(grid)];
        for (int z = 0; z < 32; z++) for (int x = 0; x < 32; x++) {
            int i = 3 * (z * 32 + x);
            data[i] = (byte) (x < 16 ? 126 : z <= 4 && x == 16 ? 128 : 130);
            data[i + 1] = (byte) 128;
        }
        var map = MapGround.decode(grid,gzip(data));
        for (boolean reverse : List.of(false,true)) {
            var low = new Position(27,63,27);
            var high = new Position(39,67,27);
            var path = map.plan(reverse ? high : low, reverse ? low : high, null,List.of());
            assertFalse(path.isEmpty());
            for (int i = 1; i < path.size(); i++)
                assertTrue(Math.abs(path.get(i).y()-path.get(i-1).y()) <= 2);
        }
    }

    @Test void bothDirectionsChooseTheContinuousRoadAndMatchTheFullTreeCost() throws IOException {
        var grid = new Ground("ground.test.bin", 96, 32, 0, 0);
        var data = new byte[MapGround.byteLength(grid)];
        for (int i = 0; i < grid.columns() * grid.rows(); i++) {
            data[i * 3] = 127;
            if (i / grid.columns() == 10) data[i * 3 + 1] = (byte) 128;
        }
        var map = MapGround.decode(grid, gzip(data));
        var left = new Position(5,64,11);
        var right = new Position(181,64,11);
        for (var start : List.of(left, right)) {
            var end = start.equals(left) ? right : left;
            var route = map.plan(start, end, null, List.of());
            var root = new WikiPoi("warp:spawn", "Spawn", "spawn", "spawn",
                    start.x(), start.y(), start.z(), "", "");
            var reference = map.plan(start, end, root, List.of());
            assertEquals(end, route.getLast());
            assertTrue(route.stream().filter(p -> p.z() == 21).count() > 60);
            assertEquals(walkCost(map, reference), walkCost(map, route));
        }
    }

    private static int walkCost(MapGround map, List<Position> route) {
        int total = 0;
        for (int i = 1; i < route.size(); i++) {
            var a = route.get(i - 1);
            var b = route.get(i);
            int step = map.stepCost(map.index(a.x(), a.z()), map.index(b.x(), b.z()));
            assertTrue(step > 0);
            total += step;
        }
        return total;
    }

    @Test void aLongReturnCanStartAtARealDepartureOnTheOtherSideOfTheLoop() throws IOException {
        var data = land();
        for (int row = 0; row < 12; row++) {
            data[3 * (row * GRID.columns() + 6)] = 0;
        }
        var map = MapGround.decode(GRID, gzip(data));
        var spawn = new Point(9, 1);
        var origin = new Point(3, 1);
        var original = MapRoute.estimate(map, origin, GOAL, spawn);
        assertEquals(origin, original.getFirst());
        var live = MapRoute.estimate(map, origin, GOAL, spawn, List.of(), false, 64, 64);
        assertTrue(live.size() >= 2);
        assertNotEquals(origin, live.getFirst());
        assertEquals(GOAL, live.getLast());
        assertTrue(Math.hypot(live.getFirst().x() - origin.x(), live.getFirst().z() - origin.z()) <= 12);
        assertTrue(live.stream().allMatch(p -> p.x() > 5));
        var near = new Point(9, 3);
        assertEquals(origin, MapRoute.estimate(map, origin, near, spawn, List.of(), false, 64, 64).getFirst());
    }

    @Test void isolatedRoofStartsAtANearbyRealDepartureWithoutDrawingAcrossTheHole() throws IOException {
        var data = land();
        var roof = new Point(1, 1);
        int center = 6 * GRID.columns() + 4;
        data[3 * center] = (byte) 134;
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            if (dx != 0 || dz != 0) data[3 * (center + dz * GRID.columns() + dx)] = 0;
        }
        var map = MapGround.decode(GRID, gzip(data));
        assertTrue(MapRoute.estimate(map, roof, GOAL).isEmpty());
        var route = MapRoute.estimate(map, roof, GOAL, START, List.of(), false, 64, 64);
        assertEquals(GOAL, route.getLast());
        assertNotEquals(roof, route.getFirst());
        assertEquals(4, Math.hypot(route.getFirst().x() - roof.x(), route.getFirst().z() - roof.z()));
        var from = new Position(1, 64, 1);
        var departure = new Position((int) route.getFirst().x(), 64, (int) route.getFirst().z());
        var liveFloor = new WalkingTerrain((x, y, z) -> y == 63 ? 16 : 0);
        assertTrue(RoutePlanner.find(liveFloor, from, departure, 100).isPresent());
        var isolated = new WalkingTerrain((x, y, z) -> x == 1 && z == 1 && y == 63 ? 16 : -1);
        assertTrue(RoutePlanner.find(isolated, from, departure, 100).isEmpty());
        var preview = MapRoute.preview(map, roof, GOAL, START, false, 64);
        assertEquals(route.getFirst(), preview.getFirst());
        assertEquals(GOAL, preview.getLast());
        for (int i = 1; i < preview.size(); i++) {
            Point a = preview.get(i - 1), b = preview.get(i);
            for (int j = 0; j <= 100; j++) {
                double x = a.x() + (b.x() - a.x()) * j / 100;
                double z = a.z() + (b.z() - a.z()) * j / 100;
                assertTrue(map.cost(map.index(x, z)) > 0);
            }
        }
        assertTrue(MapRoute.estimate(map, roof, GOAL, START, List.of(), false, 64, 100).isEmpty());
        try {
            Thread.currentThread().interrupt();
            assertTrue(MapRoute.estimate(map, roof, GOAL, START).isEmpty());
        } finally {
            Thread.interrupted();
        }
        assertEquals(route, MapRoute.estimate(map, roof, GOAL, START));
    }

    private static final Point START = new Point(-5, 1);
    private static final Point GOAL = new Point(17, 1);

    @Test void previewSmoothsOpenLandWithoutChangingTheLiveGraphRoute() throws IOException {
        var map = MapGround.decode(GRID, gzip(land()));
        var goal = new Point(17.5, 8.5);
        var route = MapRoute.estimate(map, START, goal, START);
        assertTrue(route.size() > 2);
        assertEquals(List.of(START, goal), MapRoute.preview(map, START, goal, START, false, 64));
        assertEquals(route, MapRoute.estimate(map, START, goal, START));
    }

    @Test void previewFollowsANarrowBridgeAndRespectsCliffsAndUnknownEdges() throws IOException {
        byte[] data = land();
        for (int row = 0; row < GRID.rows(); row++) {
            int cell = row * GRID.columns() + 7;
            if (row == 10) continue;
            data[3 * cell] = 0;
            data[3 * (cell + 1)] = (byte) 146;
        }
        var map = MapGround.decode(GRID, gzip(data));
        var preview = MapRoute.preview(map, START, GOAL, START, false, 64);
        assertEquals(START, preview.getFirst());
        assertEquals(GOAL, preview.getLast());
        for (int i = 1; i < preview.size(); i++) {
            var a = preview.get(i - 1);
            var b = preview.get(i);
            for (int j = 0; j <= 200; j++) {
                double x = a.x() + (b.x() - a.x()) * j / 200;
                double z = a.z() + (b.z() - a.z()) * j / 200;
                int cell = map.index(x, z);
                assertTrue(map.cost(cell) > 0);
                assertEquals(63, map.height(cell));
            }
        }
    }

    @Test void swimmingIsOptInAndRequiresVerifiedSurfaceWater() throws IOException {
        var data = land();
        for (int row = 0; row < GRID.rows(); row++) {
            for (int col = 7; col <= 9; col++) data[3 * (row * GRID.columns() + col) + 1] = 4;
        }
        var map = MapGround.decode(GRID, gzip(data));
        var water = new Point(11, 1);
        assertTrue(map.waterDestination(map.index(water.x(), water.z())));
        assertFalse(map.waterDestination(-1));
        assertEquals(new Point(5, 1), MapRoute.estimate(map, START, water, START).getLast());
        assertEquals(water, MapRoute.estimate(map, START, water, START, List.of(), true, 32).getLast());
        assertEquals(new Point(5, 1), MapRoute.estimate(map, START, GOAL, START, true).getLast());
        assertNotSame(map.spawnTree, map.swimTree);
        assertEquals(0, map.stepCost(6, 7));
        assertTrue(map.stepCost(6, 7, true) > map.stepCost(5, 6));
        assertEquals(GOAL, MapRoute.estimate(map, water, GOAL, START, true).getLast());
    }

    @Test void aquaticRoutesStillRejectLavaUnknownAndSteepShorelines() throws IOException {
        var data = land();
        data[3 * 7 + 1] = 4;
        data[3 * 8 + 1] = 36;
        data[3 * 9] = 0;
        data[3 * 9 + 1] = 4;
        data[3 * 6] = (byte) 143;
        var map = MapGround.decode(GRID, gzip(data));
        assertFalse(map.waterDestination(8));
        assertFalse(map.waterDestination(9));
        assertEquals(0, map.stepCost(6, 7, true));
        assertEquals(0, map.stepCost(7, 8, true));
        assertEquals(0, map.stepCost(7, 24, true));
    }

    @Test void prefersAReachableLandingNearThePinsElevation() throws IOException {
        var data = land();
        for (int row = 0; row < GRID.rows(); row++) {
            for (int col = 8; col < 16; col++) data[3 * (row * GRID.columns() + col)] = (byte) (128 + 4 * (col - 8));
        }
        var map = MapGround.decode(GRID, gzip(data));
        assertEquals(GOAL, MapRoute.estimate(map, START, GOAL, START).getLast());
        var approach = MapRoute.estimate(map, START, GOAL, START, List.of(), false, 64).getLast();
        assertEquals(new Point(11, 1), approach);
        assertEquals(approach, MapRoute.estimate(map, START, GOAL, null, List.of(), false, 64).getLast());
    }

    @Test void rerouteAvoidsAFailedCrossingWithoutChangingTheCachedTree() throws IOException {
        byte[] data = land();
        for (int row = 0; row < GRID.rows(); row++) {
            if (row != 6 && row != 12) data[3 * (row * GRID.columns() + 7) + 1] = 4;
        }
        var map = MapGround.decode(GRID, gzip(data));
        var original = MapRoute.estimate(map, START, GOAL, START);
        assertTrue(original.stream().anyMatch(p -> p.z() == 1 && p.x() == 7) ||
                original.equals(List.of(START, GOAL)));
        var alternate = MapRoute.estimate(map, START, GOAL, START, List.of(new Point(7, 1)));
        assertEquals(GOAL, alternate.getLast());
        assertTrue(alternate.stream().anyMatch(p -> p.z() == 13));
        assertEquals(original, MapRoute.estimate(map, START, GOAL, START));
    }

    @Test void allowsOnlyCardinalEvenHeightFourBlockContours() throws IOException {
        byte[] data = land();
        data[0] = (byte) 128;
        data[3] = (byte) 132;
        data[6] = (byte) 136;
        data[9] = (byte) 140;
        data[3 * 16] = (byte) 131;
        data[3 * 17] = (byte) 135;
        var map = MapGround.decode(GRID, gzip(data));
        assertTrue(map.stepCost(0, 1) > map.stepCost(1, 16));
        assertEquals(0, map.stepCost(16, 17));
        assertEquals(0, map.stepCost(0, 17));
    }

    @Test void cachedSpawnTreeFindsLongDetoursAndRejoinsFromNearbyLand() throws IOException {
        var grid = new Ground("ground.test.bin", 512, 512, 0, 0);
        byte[] data = new byte[MapGround.byteLength(grid)];
        for (int cell = 0; cell < 512 * 512; cell++) data[cell * 3] = 127;
        for (int row = 0; row < 511; row++) data[3 * (row * 512 + 256) + 1] = 4;
        var map = MapGround.decode(grid, gzip(data));
        var spawn = new Point(503, 1);
        var goal = new Point(521, 1);
        var route = MapRoute.estimate(map, spawn, goal, spawn);
        assertEquals(goal, route.getLast());
        assertTrue(route.stream().anyMatch(p -> p.z() == 1023));
        var tree = map.spawnTree;
        var nearby = new Point(507, 1);
        var joined = MapRoute.estimate(map, nearby, goal, spawn);
        assertSame(tree, map.spawnTree);
        assertEquals(nearby, joined.getFirst());
        assertEquals(goal, joined.getLast());
        assertTrue(joined.stream().anyMatch(p -> p.z() == 1023));
        // A short one-off query can still require a long detour. Growing the
        // temporary search must preserve all predecessor directions.
        var single = MapRoute.estimate(map, spawn, goal);
        assertEquals(route, single);
        assertSame(tree, map.spawnTree);
    }

    @Test void discontinuitiesStopTheTreeAndSteepSidesBlockDiagonals() throws IOException {
        var data = land();
        for (int row = 0; row < GRID.rows(); row++) data[3 * (row * GRID.columns() + 7)] = (byte) 135;
        var map = MapGround.decode(GRID, gzip(data));
        assertEquals(List.of(START, new Point(5, 1)), MapRoute.estimate(map, START, GOAL, START));
        assertEquals(0, map.stepCost(6, 7));
        data[3 * 7] = 127;
        map = MapGround.decode(GRID, gzip(data));
        assertEquals(0, map.stepCost(6, 23));
        assertEquals(0, map.stepCost(22, 7));
        assertTrue(map.stepCost(6, 7) > 0);
    }

    @Test void bendsAroundUnknownCellsAndLavaWithoutCuttingCorners() throws IOException {
        var data = land();
        for (int z = 0; z < 10; z++) {
            int cell = z * GRID.columns() + 7;
            data[3 * cell] = 0;
            data[3 * (cell + 1) + 1] = 32;
        }
        var map = MapGround.decode(GRID, gzip(data));
        var route = MapRoute.estimate(map, START, GOAL);
        assertEquals(START, route.getFirst());
        assertEquals(GOAL, route.getLast());
        assertTrue(route.stream().anyMatch(point -> point.z() >= 9));
        for (int i = 1; i < route.size(); i++) {
            var a = route.get(i - 1);
            var b = route.get(i);
            for (int j = 0; j <= 100; j++) {
                double x = a.x() + (b.x() - a.x()) * j / 100;
                double z = a.z() + (b.z() - a.z()) * j / 100;
                assertTrue(map.cost(map.index(x, z)) > 0);
            }
        }
    }

    @Test void stopsAtLandAndNeverBridgesAnUnsurveyedEdge() throws IOException {
        var data = land();
        for (int row = 0; row < GRID.rows(); row++) data[3 * (row * GRID.columns() + 7) + 1] = 4;
        var map = MapGround.decode(GRID, gzip(data));
        var stop = new Point(5, 1);
        assertEquals(List.of(START, stop), MapRoute.estimate(map, START, GOAL));
        assertEquals(List.of(START, stop), MapRoute.estimate(map, START, new Point(7, 1)));
        assertTrue(MapRoute.estimate(map, START, new Point(24, 1)).isEmpty());
        assertTrue(MapRoute.estimate(map, new Point(7, 1), GOAL).isEmpty());
    }

    @Test void parallelSelectionsAndCancellationLeaveTheNextRouteIndependent() throws Exception {
        var map = MapGround.decode(GRID, gzip(land()));
        try (var workers = Executors.newVirtualThreadPerTaskExecutor()) {
            var forward = workers.submit(() -> MapRoute.estimate(map, START, GOAL));
            var reverse = workers.submit(() -> MapRoute.estimate(map, GOAL, START));
            var canceled = workers.submit(() -> {
                Thread.currentThread().interrupt();
                return MapRoute.estimate(map, START, GOAL);
            });
            assertEquals(List.of(START, GOAL), forward.get());
            assertEquals(List.of(GOAL, START), reverse.get());
            assertTrue(canceled.get().isEmpty());
            assertEquals(List.of(START, GOAL), MapRoute.estimate(map, START, GOAL));
        }
    }
}
