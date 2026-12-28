package dev.jeremydevv.exilesplus.navigation;

import dev.jeremydevv.exilesplus.navigation.RoutePlanner.Position;
import dev.jeremydevv.exilesplus.poi.PoiCatalog;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static dev.jeremydevv.exilesplus.navigation.WalkingTerrain.*;
import static org.junit.jupiter.api.Assertions.*;

class WalkingGuideTest {
    @Test void aReachablePinOnTheNextTreadRequiresTakingTheStep() {
        var terrain = new WalkingTerrain((x, y, z) -> {
            if (z != 0 || x < 0 || x > 8) return BLOCKED;
            return y <= (x == 8 ? 1 : 0) ? FULL : CLEAR;
        });
        var guide = new WalkingGuide(terrain);
        var pin = new WikiPoi("pin", "Destination", "safe", "camp", 8.5, 2, .5, "", "");
        for (int tick = 0; tick < 200 && guide.visible().isEmpty(); tick++) {
            guide.tick(pin, 7.5, 1, .5);
            assertNotEquals(WalkingGuide.Status.ARRIVED, guide.status());
        }
        assertEquals(new Position(8, 2, 0), guide.visible().getLast());
        guide.tick(pin, 8.5, 2, .5);
        assertEquals(WalkingGuide.Status.ARRIVED, guide.status());
    }

    @Test void aWideRetryCanReachTheOtherEndOfACoveredStaircase() {
        for (int direction : new int[]{1, -1}) {
            int length = WalkingGuide.WIDE_HORIZON - 24;
            var terrain = new WalkingTerrain((x, y, z) -> {
                if (z != 0 || x < 0 || x > length) return BLOCKED;
                int floor = x * 2 / 3;
                return y <= floor || y >= floor + 5 ? FULL : CLEAR;
            });
            int start = direction > 0 ? 0 : length;
            int goal = length - start;
            var guide = new WalkingGuide(terrain);
            var pin = new WikiPoi("pin", "Destination", "safe", "camp", goal + .5, goal * 2 / 3 + 1, .5, "", "");
            for (int tick = 0; tick < 2000 && guide.visible().isEmpty(); tick++)
                guide.tick(pin, start + .5, start * 2 / 3 + 1, .5);
            assertTrue(guide.timing().lastReached());
            assertEquals(WalkingGuide.Status.FOLLOW, guide.status());
            guide.clear();
        }
    }

    @Test void twoLocalMissesAllowAWiderCaveEntranceSearch() {
        var guide = new WalkingGuide(new WalkingTerrain((x, y, z) -> {
            boolean passage = z >= 0 && z <= 48 && (x == 0 || x == 6 || z == 48 && x > 0 && x < 6);
            return !passage ? BLOCKED : y == 0 ? FULL : CLEAR;
        }));
        var goal = destination(6);
        for (int tick = 0; tick < 400 && guide.visible().isEmpty(); tick++) guide.tick(goal, .5, 1, .5);
        assertEquals(3, guide.searchStarts());
        assertEquals(2, guide.timing().noPath());
        assertTrue(guide.timing().lastReached());
        assertEquals(WalkingGuide.Status.FOLLOW, guide.status());
        assertEquals(new Position(0, 1, 1), guide.visible().get(1));
        assertFalse(guide.withinWalkingDistance(10));
        for (int tick = 0; tick < 120 && guide.status() != WalkingGuide.Status.ARRIVED; tick++) {
            var p = guide.visible().get(1);
            guide.tick(goal, p.x() + .5, p.surfaceY(), p.z() + .5);
        }
        assertEquals(WalkingGuide.Status.ARRIVED, guide.status());
    }

    @Test void wideMissesCoolDownUntilThePlayerMovesOrChangesDestination() {
        var horizons = new java.util.ArrayList<Integer>();
        var guide = new WalkingGuide(new WalkingTerrain(new Cells() {
            @Override public int height(int x, int y, int z) {
                return x == 0 && z == 0 ? y == 0 ? FULL : CLEAR : BLOCKED;
            }
            @Override public RoutePlanner.Capture<Cells> capture(Position start, Position target, int horizon) {
                horizons.add(horizon);
                return null;
            }
        }));
        for (int tick = 0; tick < 150; tick++) guide.tick(destination(6), .5, 1, .5);
        assertEquals(List.of(56, 56, 96, 56, 56, 56, 56, 56), horizons);
        guide.tick(destination(7), .5, 1, .5);
        assertEquals(56, horizons.getLast());
        for (int tick = 0; tick < 41; tick++) guide.tick(destination(7), .5, 1, .5);
        assertEquals(96, horizons.getLast());
    }

    @Test void arrivalAcrossABlockedDiagonalRequiresAWalkableDetour() {
        var goal = new WikiPoi("corner", "Camp", "safe", "a", 1.5, 1, 1.5, "", "");
        var terrain = new WalkingTerrain((x, y, z) ->
                y == 0 ? FULL : x == 1 && z == 0 ? BLOCKED : CLEAR);
        var guide = new WalkingGuide(terrain);
        settle(guide, goal, .5);
        assertEquals(WalkingGuide.Status.FOLLOW, guide.status());
        assertEquals(List.of(new Position(0, 1, 0), new Position(0, 1, 1)), guide.visible());
        assertFalse(guide.withinWalkingDistance(1.5));
        assertTrue(guide.withinWalkingDistance(2));
        guide.tick(goal, .5, 1, 1.5);
        assertEquals(WalkingGuide.Status.ARRIVED, guide.status());
    }

    @Test void arrivalRequiresAReachableFinalApproach() {
        var guide = new WalkingGuide(new WalkingTerrain((x, y, z) ->
                y == 0 || y == 8 ? FULL : CLEAR));
        guide.tick(destination(0), .5, 9, .5);
        assertFalse(guide.withinWalkingDistance(10));

        var wall = new WalkingGuide(new WalkingTerrain((x, y, z) ->
                y == 0 ? FULL : x == 1 && Math.abs(z) < 6 ? BLOCKED : CLEAR));
        settle(wall, destination(2), .5);
        assertFalse(wall.withinWalkingDistance(10));

        var open = new WalkingGuide(new WalkingTerrain((x, y, z) -> y == 0 ? FULL : CLEAR));
        settle(open, destination(9), .5);
        assertTrue(open.withinWalkingDistance(10));
        assertFalse(open.withinWalkingDistance(8));
        open.tick(destination(9), .5, 1, 2.5);
        assertFalse(open.withinWalkingDistance(10));
        assertTrue(open.withinWalkingDistance(11));
    }

    @Test void aStallCanBeReachedImmediatelyFromTheAdjacentTile() {
        var guide = new WalkingGuide(new WalkingTerrain((x, y, z) ->
                y == 0 ? FULL : x == 1 ? BLOCKED : CLEAR));
        guide.tick(destination(1), .5, 1, .5);
        assertEquals(WalkingGuide.Status.ARRIVED, guide.status());
        assertTrue(guide.withinWalkingDistance(10));
    }

    @Test void allowsLevelDiagonalsButNeverCutsCorners() {
        Set<Position> blocked = new HashSet<>();
        WalkingTerrain terrain = new WalkingTerrain((x,y,z) ->
                blocked.contains(new Position(x,y,z)) ? BLOCKED : y == 0 ? FULL : CLEAR);
        var start = new Position(0,1,0);
        var target = new Position(1,1,1);
        assertTrue(terrain.valid(start, target));
        assertEquals(2, RoutePlanner.find(terrain, start, target, 8).orElseThrow().positions().size());
        blocked.add(new Position(1,1,0));
        assertFalse(terrain.valid(start, target));
        assertFalse(terrain.neighbors(start).contains(target));
        assertEquals(3, RoutePlanner.find(terrain, start, target, 8).orElseThrow().positions().size());
        blocked.clear();
        blocked.add(new Position(0,2,1));
        assertFalse(terrain.valid(start, target));
        assertFalse(terrain.neighbors(start).contains(target));
    }

    private static WikiPoi destination(int x) {
        return new WikiPoi("mine", "Mine", "mines", "a", x + .5, 1, .5, "Mine", "");
    }

    private static void settle(WalkingGuide guide, WikiPoi destination, double x) {
        for (int i = 0; i < 100; i++) {
            guide.tick(destination, x, 1, .5);
            if (guide.status() != WalkingGuide.Status.SEARCHING) return;
        }
        fail("Guide did not settle");
    }

    @Test void respectsFloorsHeadroomAndUnknownColumns() {
        var terrain = new WalkingTerrain((x, y, z) -> {
            if (z != 0 || x < -1) return BLOCKED;
            if (x == 1 && y == 1) return 8;
            if (x == 2 && y == 2) return FULL;
            if (x == -1 && y == 1) return BLOCKED;
            return y == 0 ? FULL : CLEAR;
        });
        Position start = terrain.start(.5, 1, .5);
        Position slab = new Position(1, 1, 0, 8);
        assertEquals(slab, terrain.start(1.5, 1.5, .5));
        assertEquals(java.util.List.of(slab), terrain.neighbors(start));
        assertEquals(java.util.List.of(start), terrain.neighbors(slab));
        assertNull(terrain.start(-.5, 1, .5));
        assertNull(terrain.start(2.5, 1, .5));
        assertNull(terrain.start(0, 4, 0));
    }

    @Test void requiresEnoughRoomToStepUpAndAnActualLanding() {
        var terrain = new WalkingTerrain((x, y, z) -> {
            if (x < 0 || z != 0) return CLEAR;
            if (x == 0 && y == 3 || x == 1 && y == 1) return FULL;
            return y == 0 ? FULL : CLEAR;
        });
        assertTrue(terrain.neighbors(new Position(0, 1, 0)).isEmpty());
        assertFalse(terrain.valid(new Position(1, 2, 0), new Position(0, 1, 0)));
    }

    @Test void replansWhenThePathClosesAndTheMapMoves() {
        Set<Integer> closed = new HashSet<>();
        WalkingGuide guide = new WalkingGuide(new WalkingTerrain((x, y, z) ->
                y == 0 ? FULL : z == 0 && closed.contains(x) ? BLOCKED : CLEAR));
        WikiPoi goal = destination(12);
        settle(guide, goal, .5);
        assertEquals(WalkingGuide.Status.FOLLOW, guide.status());
        assertTrue(guide.visible().contains(new Position(4, 1, 0)));
        closed.add(4);
        for (int i = 0; i < 100; i++) {
            guide.tick(goal, .5, 1, .5);
            if (guide.status() == WalkingGuide.Status.FOLLOW) break;
        }
        assertEquals(WalkingGuide.Status.FOLLOW, guide.status());
        assertFalse(guide.visible().contains(new Position(4, 1, 0)));
        assertTrue(guide.visible().stream().anyMatch(p -> p.z() != 0));

        settle(guide, destination(-10), .5);
        assertTrue(guide.visible().getLast().x() < 0);
        guide.tick(destination(-10), -8.5, 1, .5);
        assertEquals(WalkingGuide.Status.ARRIVED, guide.status());
        assertTrue(guide.visible().isEmpty());
        guide.tick(null, .5, 1, .5);
        assertEquals(WalkingGuide.Status.OFF, guide.status());
    }

    @Test void rollsTheHorizonAndNeverCrossesUnloadedTerrain() {
        WalkingGuide guide = new WalkingGuide(new WalkingTerrain(new WalkingTerrain.Cells() {
            @Override public boolean loaded(int x, int z) { return x >= 0 && x <= 120; }
            @Override public int height(int x, int y, int z) {
                return !loaded(x, z) || z != 0 ? BLOCKED : y == 0 ? FULL : CLEAR;
            }
        }));
        WikiPoi goal = destination(500);
        settle(guide, goal, .5);
        assertEquals(WalkingGuide.Status.PARTIAL, guide.status());
        for (int x = 0; x < 120; x++) {
            settle(guide, goal, x + .5);
            assertFalse(guide.visible().isEmpty());
            assertTrue(guide.visible().size() <= 17);
            assertTrue(guide.visible().getLast().x() <= 120);
        }
        settle(guide, goal, 120.5);
        assertEquals(WalkingGuide.Status.BLOCKED, guide.status());
        assertTrue(guide.visible().isEmpty());
    }

    @Test void searchSlicesWorkAndReturnsOnlyVerifiedSteps() {
        int[] reads = {0};
        RoutePlanner.Search search = new RoutePlanner.Search(p -> {
            reads[0]++;
            return java.util.List.of(new Position(p.x()+1, 0, 0), new Position(p.x()+2, 0, 0));
        }, new Position(0,0,0), new Position(100,0,0), 10, 0);
        assertNull(search.advance(2, Long.MAX_VALUE));
        assertEquals(2, reads[0]);
        var result = search.advance(20, Long.MAX_VALUE);
        assertEquals(10, result.expanded());
        assertFalse(result.reached());
        assertEquals(9, result.positions().getLast().x());
    }

    @Test void loadedDeadEndsAreNotPartialRoutesEvenAtTheHorizon() {
        for (int end : new int[] { 25, 56 }) {
            var terrain = new WalkingTerrain((x, y, z) ->
                    z != 0 || x < 0 || x > end ? BLOCKED : y == 0 ? FULL : CLEAR);
            var guide = new WalkingGuide(terrain);
            settle(guide, destination(150), .5);
            assertEquals(WalkingGuide.Status.BLOCKED, guide.status());
            assertTrue(guide.visible().isEmpty());
        }
    }

    @Test void noPartialTrailIntoAnUnverifiedCoveredPassage() {
        var terrain = new WalkingTerrain((x, y, z) -> {
            if (z != 0 || x < 0) return BLOCKED;
            if (y == 0 || x >= 8 && y == 5) return FULL;
            return CLEAR;
        });
        var guide = new WalkingGuide(terrain);
        settle(guide, destination(150), .5);
        assertEquals(WalkingGuide.Status.BLOCKED, guide.status());
        assertTrue(guide.visible().isEmpty());
        settle(guide, destination(25), .5);
        assertEquals(WalkingGuide.Status.FOLLOW, guide.status());
    }

    @Test void retractsAClosedStepOnTheNextTick() {
        Set<Integer> closed = new HashSet<>();
        var guide = new WalkingGuide(new WalkingTerrain((x,y,z) ->
                y == 0 ? FULL : y == 1 && z == 0 && closed.contains(x) ? BLOCKED : CLEAR));
        WikiPoi goal = destination(20);
        settle(guide, goal, .5);
        assertEquals(WalkingGuide.Status.FOLLOW, guide.status());
        closed.add(9);
        guide.tick(goal, .5, 1, .5);
        assertFalse(guide.visible().isEmpty());
        for (int i = 0; i < 100; i++) {
            assertFalse(guide.visible().contains(new Position(9, 1, 0)));
            assertFalse(guide.visible().isEmpty());
            if (guide.status() == WalkingGuide.Status.FOLLOW) break;
            guide.tick(goal, .5, 1, .5);
        }
        assertEquals(WalkingGuide.Status.FOLLOW, guide.status());
        assertFalse(guide.visible().contains(new Position(9, 1, 0)));
    }

    @Test void retractsAStaleRouteEvenWhenTheClosureIsBeyondTheVisibleSteps() {
        var cells = new WalkingTerrain.Cells() {
            boolean closed;
            @Override public int height(int x, int y, int z) {
                if (z != 0 || x < 0 || closed && x == 20 && y == 1) return BLOCKED;
                return y == 0 ? FULL : CLEAR;
            }
        };
        var guide = new WalkingGuide(new WalkingTerrain(cells));
        WikiPoi goal = destination(150);
        guide.tick(goal, .5, 1, .5);
        cells.closed = true;
        for (int i = 0; i < 100; i++) {
            guide.tick(goal, .5, 1, .5);
            assertTrue(guide.visible().isEmpty());
            if (guide.status() == WalkingGuide.Status.BLOCKED) break;
        }
        assertEquals(WalkingGuide.Status.BLOCKED, guide.status());
    }

    @Test void losingTheOnlyExitAtTheHorizonInvalidatesTheTrail() {
        var cells = new WalkingTerrain.Cells() {
            boolean closed;
            @Override public int height(int x, int y, int z) {
                if (z != 0 || x < 0 || closed && x > 56) return BLOCKED;
                return y == 0 ? FULL : CLEAR;
            }
        };
        var guide = new WalkingGuide(new WalkingTerrain(cells));
        WikiPoi goal = destination(150);
        settle(guide, goal, .5);
        assertEquals(WalkingGuide.Status.PARTIAL, guide.status());
        cells.closed = true;
        guide.tick(goal, .5, 1, .5);
        assertTrue(guide.visible().isEmpty());
        settle(guide, goal, .5);
        assertEquals(WalkingGuide.Status.BLOCKED, guide.status());
    }

    @Test void nearbyPinOnAnotherFloorDoesNotCountAsArrival() {
        var guide = new WalkingGuide(new WalkingTerrain((x, y, z) ->
                x != 0 || z != 0 ? BLOCKED : y == 0 ? FULL : CLEAR));
        var pin = new WikiPoi("camp", "Camp", "safe", "a", .5, 3.25, .5, "", "");
        guide.tick(pin, .5, 1, .5);
        assertEquals(WalkingGuide.Status.BLOCKED, guide.status());
        assertTrue(guide.visible().isEmpty());
    }

    @Test void aJumpKeepsTheTrailOnTheGroundAndNeverStartsASkySearch() {
        int[] reads = {0};
        var guide = new WalkingGuide(new WalkingTerrain((x, y, z) -> {
            reads[0]++;
            return y == 0 ? FULL : CLEAR;
        }));
        WikiPoi goal = destination(25);
        guide.tick(goal, .5, 2.25, .5, false);
        assertEquals(0, reads[0]);
        assertEquals(WalkingGuide.Status.SEARCHING, guide.status());
        settle(guide, goal, .5);
        for (int i = 1; i <= 4; i++) {
            guide.tick(goal, i + .5, 2.25, .5, false);
            assertEquals(WalkingGuide.Status.FOLLOW, guide.status());
            assertEquals(new Position(i, 1, 0), guide.visible().getFirst());
        }
        guide.tick(goal, 5.5, 1, .5, true);
        assertEquals(new Position(5, 1, 0), guide.visible().getFirst());
    }

    @Test void snowRaisesOnlyRenderedPositionsAndUpdatesWithoutReplanning() {
        var cells = new WalkingTerrain.Cells() {
            int lift = 2;
            @Override public int height(int x, int y, int z) {
                if (z != 0) return BLOCKED;
                return y == 0 ? FULL : y == 1 ? 2 : CLEAR;
            }
            @Override public int renderLift(int x, int y, int z, int fraction) { return lift; }
        };
        var terrain = new WalkingTerrain(cells);
        var guide = new WalkingGuide(terrain);
        WikiPoi goal = destination(15);
        settle(guide, goal, .5);
        assertEquals(new Position(0, 1, 0, 2), terrain.start(.5, 1.125, .5));
        assertEquals(new Position(0, 1, 0, 4), guide.visible().getFirst());
        cells.lift = 0;
        guide.tick(goal, 1.5, 1.125, .5);
        assertEquals(new Position(1, 1, 0, 2), guide.visible().getFirst());
        assertEquals(WalkingGuide.Status.FOLLOW, guide.status());
    }

    @Test void metadataRefreshAndSpeculativeReplansKeepAWorkingPrefix() {
        var cells = new WalkingTerrain.Cells() {
            int edge = 40;
            @Override public boolean loaded(int x, int z) { return x >= 0 && x <= edge; }
            @Override public int height(int x, int y, int z) {
                return !loaded(x, z) || z != 0 ? BLOCKED : y == 0 ? FULL : CLEAR;
            }
        };
        var guide = new WalkingGuide(new WalkingTerrain(cells));
        WikiPoi goal = destination(70);
        guide.catalog(new PoiCatalog(List.of(goal)));
        settle(guide, goal, .5);
        for (int i = 1; i <= 20; i++) {
            guide.tick(goal, i + .5, 1, .5);
            assertFalse(guide.visible().isEmpty());
        }
        var old = guide.visible();
        var renamed = new WikiPoi(goal.id(), "New name", goal.layer(), "b", goal.x(), goal.y(), goal.z(), "", "");
        guide.catalog(new PoiCatalog(List.of(renamed)));
        assertSame(old, guide.visible());
        for (int i = 0; i < 30; i++) {
            guide.tick(renamed, 20.5, 1, .5);
            assertSame(old, guide.visible());
        }
        cells.edge = 100;
        for (int i = 0; i < 100; i++) {
            guide.tick(renamed, 20.5, 1, .5);
            assertFalse(guide.visible().isEmpty());
            assertEquals(20, guide.visible().getFirst().x());
            if (guide.status() == WalkingGuide.Status.FOLLOW) break;
        }
        assertEquals(WalkingGuide.Status.FOLLOW, guide.status());
    }

    @Test void multiTickDetourKeepsOnlySafeStepsUntilTheReplacementIsComplete() {
        var cells = new WalkingTerrain.Cells() {
            boolean closed;
            @Override public int height(int x, int y, int z) {
                if (x < 0 || x > 24 || Math.abs(z) > 14 || closed && x == 9 && Math.abs(z) <= 12) return BLOCKED;
                return y == 0 ? FULL : CLEAR;
            }
        };
        var terrain = new WalkingTerrain(cells);
        var guide = new WalkingGuide(terrain);
        WikiPoi goal = destination(20);
        settle(guide, goal, .5);
        cells.closed = true;
        boolean retained = false;
        for (int i = 0; i < 200; i++) {
            guide.tick(goal, .5, 1, .5);
            var path = guide.visible();
            assertTrue(path.size() >= 2);
            for (int j = 1; j < path.size(); j++) assertTrue(terrain.valid(path.get(j - 1), path.get(j)));
            if (guide.status() == WalkingGuide.Status.FOLLOW) break;
            assertTrue(path.getLast().x() < 9);
            retained = true;
        }
        assertTrue(retained);
        assertEquals(WalkingGuide.Status.FOLLOW, guide.status());
        assertTrue(guide.visible().stream().anyMatch(p -> p.z() != 0));
    }

    @Test void longSuffixChecksAreThrottledButTheVisibleStepsStayCurrent() {
        int[] farReads = {0};
        var guide = new WalkingGuide(new WalkingTerrain((x, y, z) -> {
            if (x > 23) farReads[0]++;
            return z != 0 ? BLOCKED : y == 0 ? FULL : CLEAR;
        }));
        WikiPoi goal = destination(45);
        settle(guide, goal, .5);
        int scans = 0;
        for (int i = 0; i < 8; i++) {
            farReads[0] = 0;
            guide.tick(goal, .5, 1, .5);
            if (farReads[0] > 0) scans++;
        }
        assertEquals(2, scans);
    }

    @Test void lateralDriftAndSprintJumpsKeepAConnectedTrail() {
        var terrain = new WalkingTerrain((x,y,z) -> y == 0 ? FULL : CLEAR);
        var guide = new WalkingGuide(terrain);
        WikiPoi goal = destination(35);
        settle(guide, goal, .5);
        for (int i = 1; i <= 12; i++) {
            int offset = Math.min(4, i);
            boolean grounded = i % 3 == 0;
            guide.tick(goal, i + .85, grounded ? 1 : 2.25, offset + .4, grounded);
            var path = guide.visible();
            assertTrue(path.size() > 1 && path.size() <= 17);
            for (int j = 1; j < path.size(); j++) assertTrue(terrain.valid(path.get(j - 1), path.get(j)));
            assertEquals(0, path.getLast().z());
        }
        assertEquals(1L, guide.searchStarts());
        assertEquals(0L, guide.discardedPlans());
        assertEquals(0L, guide.routeGaps());
    }

    @Test void aWallPreventsAnOffRouteJoinEvenDuringAJump() {
        var terrain = new WalkingTerrain((x,y,z) -> z == 1 ? BLOCKED : y == 0 ? FULL : CLEAR);
        var guide = new WalkingGuide(terrain);
        WikiPoi goal = destination(20);
        settle(guide, goal, .5);
        guide.tick(goal, 1.5, 2.25, 2.5, false);
        assertTrue(guide.visible().isEmpty());
        assertEquals(1L, guide.routeGaps());
        assertEquals(1L, guide.searchStarts());
        guide.tick(goal, 1.5, 1, 2.5, true);
        assertEquals(2L, guide.searchStarts());
    }

    @Test void anOffCenterTreadKeepsTheExistingRoute() {
        var terrain = new WalkingTerrain((x,y,z) -> {
            if (z != 0) return BLOCKED;
            return y == 0 || x >= 2 && y == 1 ? FULL : CLEAR;
        });
        var guide = new WalkingGuide(terrain);
        var goal = new WikiPoi("camp", "Camp", "safe", "a", 16.5, 2, .5, "", "");
        for (int i = 0; i < 100 && guide.visible().isEmpty(); i++) guide.tick(goal, .5, 1, .5);
        guide.tick(goal, 2.02, 1.5, .5, true);
        assertFalse(guide.visible().isEmpty());
        guide.tick(goal, 2.4, 2, .5, true);
        assertEquals(new Position(2, 2, 0), guide.visible().getFirst());
        assertEquals(1L, guide.searchStarts());
        assertEquals(0L, guide.routeGaps());
    }

    @Test void climbingOffCenterFollowsVerticalStepsWithoutStartingNewSearches() {
        var terrain = new WalkingTerrain(new WalkingTerrain.Cells() {
            @Override public int height(int x, int y, int z) {
                if (z != 0 || x < 0) return BLOCKED;
                return y <= (x == 0 ? 0 : 5) ? FULL : CLEAR;
            }
            @Override public boolean climbable(int x, int y, int z) {
                return x == 0 && z == 0 && y >= 1 && y <= 5;
            }
        });
        var guide = new WalkingGuide(terrain);
        var goal = new WikiPoi("camp", "Camp", "safe", "a", 8.5, 6, .5, "", "");
        for (int i = 0; i < 100 && guide.visible().isEmpty(); i++) guide.tick(goal, .5, 1, .5);
        for (int i = 1; i <= 5; i++) {
            guide.tick(goal, 1.08, i + .35, .5, true);
            assertEquals(new Position(0, i, 0), guide.visible().getFirst());
            assertEquals(WalkingGuide.Status.FOLLOW, guide.status());
        }
        assertEquals(1L, guide.searchStarts());
        assertEquals(0L, guide.routeGaps());
    }

    @Test void aLateReplanCanContinueThroughANewlyLoadedFrontier() {
        var cells = new WalkingTerrain.Cells() {
            boolean loaded;
            @Override public boolean loaded(int x, int z) { return loaded || x <= 4; }
            @Override public int height(int x, int y, int z) {
                if (!loaded(x, z) || x < 0 || Math.abs(z) > 15 || x == 10 && Math.abs(z) <= 13) return BLOCKED;
                return y == 0 ? FULL : CLEAR;
            }
        };
        var guide = new WalkingGuide(new WalkingTerrain(cells));
        WikiPoi goal = destination(30);
        settle(guide, goal, .5);
        assertEquals(WalkingGuide.Status.PARTIAL, guide.status());
        cells.loaded = true;
        guide.tick(goal, 4.5, 1, .5);
        assertEquals(new Position(4, 1, 0), guide.visible().getFirst());
        assertTrue(guide.visible().getLast().x() > 4);
        for (int i = 0; i < 200; i++) {
            guide.tick(goal, 4.5, 1, .5);
            assertFalse(guide.visible().isEmpty());
            if (guide.status() == WalkingGuide.Status.FOLLOW) break;
        }
        assertEquals(WalkingGuide.Status.FOLLOW, guide.status());
        assertEquals(0L, guide.routeGaps());
        assertEquals(2L, guide.searchStarts());
    }
}
