package dev.jeremydevv.exilesplus.navigation;

import dev.jeremydevv.exilesplus.navigation.RoutePlanner.Position;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static dev.jeremydevv.exilesplus.navigation.WalkingTerrain.*;
import static org.junit.jupiter.api.Assertions.*;

class RollingRouteTest {
    private static final Position START = new Position(0, 1, 0);
    private static final Position FAR = new Position(180, 1, 4);
    private static final WikiPoi CAMP = new WikiPoi("camp", "Camp", "safe", "camp-safe", 180.5, 1, 4.5, "", "");

    private static RoutePlanner.Result plan(Cells cells) {
        var terrain = new WalkingTerrain(cells);
        terrain.policy(new RoutePolicy(START, FAR, CAMP, List.of()));
        return new RoutePlanner.Search(terrain, START, FAR, 4096, 1.5, 56).advance(10000, Long.MAX_VALUE);
    }

    @Test void meadowDoesNotFloodFillAndFoliageIsNotATunnel() {
        var meadow = new Cells() {
            @Override public int height(int x, int y, int z) { return y <= 0 || y == 6 ? FULL : CLEAR; }
            @Override public Surface material(int x, int y, int z) { return y == 6 ? Surface.CANOPY : Surface.GROUND; }
        };
        var route = plan(meadow);
        assertFalse(route.reached());
        assertTrue(route.positions().size() > 48);
        assertTrue(route.expanded() < 128, "a straight route should expand approximately one node per metre");
        assertTrue(route.positions().stream().allMatch(p -> p.y() == 1));
    }

    @Test void reachesTheOutsideOfAnOccupiedStallButNotAnotherFloorOrUnknownChunk() {
        var cells = new Cells() {
            boolean loaded = true;
            @Override public boolean loaded(int x, int z) { return loaded || x < 37; }
            @Override public int height(int x, int y, int z) {
                return x >= 37 || z != 0 ? BLOCKED : y <= 0 ? FULL : CLEAR;
            }
        };
        var terrain = new WalkingTerrain(cells);
        var end = new Position(41,1,0);
        terrain.policy(new RoutePolicy(START, end, CAMP, List.of()));
        var result = new RoutePlanner.Search(terrain, START, end, 4096, 1.5, 56).advance(4096, Long.MAX_VALUE);
        assertTrue(result.reached());
        assertEquals(new Position(36,1,0), result.positions().getLast());
        assertFalse(terrain.isGoal(result.positions().getLast(), new Position(40,3,0), 1.5));
        assertFalse(terrain.isGoal(result.positions().getLast(), end, 0));
        cells.loaded = false;
        assertFalse(terrain.isGoal(result.positions().getLast(), end, 1.5));
    }

    @Test void projectsASprintJumpOverSlabsAndFindsSupportAtTheEdge() {
        var terrain = new WalkingTerrain((x,y,z) -> {
            if (z != 0 || x > 6) return BLOCKED;
            if (x == 6 && y == 1) return 8;
            return y == 0 ? FULL : CLEAR;
        });
        assertEquals(new Position(6,1,0,8), terrain.support(6.52, 2.78, .5, false));
        assertEquals(new Position(6,1,0,8), terrain.support(7.15, 1.5, .5, true));
        assertNull(terrain.support(7.5, 2.25, .5, false));
        assertNull(terrain.support(6.5, 5.1, .5, false));
    }

    @Test void extendsAValidPathThroughContinuousJumpsWithoutWaitingForLanding() {
        var guide = new WalkingGuide(new WalkingTerrain((x,y,z) -> y <= 0 ? FULL : CLEAR));
        for (int i=0; i<100 && guide.visible().isEmpty(); i++) guide.tick(CAMP,.5,1,.5);
        for (int tick=0; tick<250; tick++) {
            var p = guide.visible().get(tick % 4 == 0 ? 1 : 0);
            guide.tick(CAMP,p.x()+.5,2.24,p.z()+.5,false);
            assertTrue(guide.visible().size() > 1);
        }
        assertEquals(0, guide.routeGaps());
        assertTrue(guide.timing().airborneLinks() >= 1);
    }

    @Test void rollingSpliceSkipsRepeatedStepsWhenTheWayAheadTurnsBack() {
        var a = new Position(1,1,0);
        var b = new Position(2,1,0);
        var c = new Position(3,1,0);
        var side = new Position(2,1,1);
        assertEquals(List.of(a,b,side), WalkingGuide.splice(List.of(a,b,c), List.of(c,b,side)));
        assertEquals(List.of(a,b,c,side), WalkingGuide.splice(List.of(a,b,c), List.of(c,side)));
    }

    @Test void pendingExtensionKeepsTheSameVisibleStepsAndCannotReopenAStoppedTrip() throws Exception {
        var ready = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var canceled = new CountDownLatch(1);
        var captures = new AtomicInteger();
        var cells = new Cells() {
            @Override public int height(int x, int y, int z) { return y <= 0 ? FULL : CLEAR; }
            @Override public RoutePlanner.Capture<Cells> capture(Position start, Position goal, int horizon) {
                if (captures.incrementAndGet() == 1) return null;
                return nanos -> (x,y,z) -> {
                    ready.countDown();
                    try { release.await(3, TimeUnit.SECONDS); }
                    catch (InterruptedException interrupted) {
                        canceled.countDown();
                        Thread.currentThread().interrupt();
                    }
                    return y <= 0 ? FULL : CLEAR;
                };
            }
        };
        var guide = new WalkingGuide(new WalkingTerrain(cells));
        try {
            for (int i=0; i<200 && guide.visible().isEmpty(); i++) guide.tick(CAMP,.5,1,.5);
            assertFalse(guide.visible().isEmpty());
            for (int i=1; i<=35; i++) {
                var p = guide.visible().get(1);
                guide.tick(CAMP,p.x()+.5,1,p.z()+.5);
            }
            assertTrue(ready.await(3, TimeUnit.SECONDS));
            var path = guide.visible();
            var at = path.getFirst();
            for (int tick=0; tick<60; tick++) {
                guide.tick(CAMP, at.x()+.5, 1, at.z()+.5);
                assertSame(path, guide.visible());
                assertEquals(0, guide.routeGaps());
            }
            assertEquals(2, captures.get());
            guide.tick(null, 0, 0, 0);
            assertTrue(canceled.await(3, TimeUnit.SECONDS));
            assertEquals(1, guide.timing().canceled());
            assertTrue(guide.visible().isEmpty());
            assertEquals(WalkingGuide.Status.OFF, guide.status());
        } finally { release.countDown(); }
    }

    @Test void aNarrowUnevenBridgeWithHighPenaltiesStillMakesVerifiedProgress() {
        var result = plan(new Cells() {
            public int height(int x,int y,int z) {
                if (z != 0 || x < 0) return BLOCKED;
                return y <= Math.floorMod(x,2) ? FULL : CLEAR;
            }
            public Surface material(int x,int y,int z) { return Surface.ROUGH; }
        });
        assertFalse(result.reached());
        assertTrue(result.positions().getLast().x() >= 56);
        assertTrue(result.positions().stream().allMatch(p -> p.z() == 0));
    }
}
