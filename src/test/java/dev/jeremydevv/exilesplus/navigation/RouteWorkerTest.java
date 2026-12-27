package dev.jeremydevv.exilesplus.navigation;

import dev.jeremydevv.exilesplus.navigation.RoutePlanner.Position;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RouteWorkerTest {
    @Test void clientCapturesOnceAndNeverWaitsForTheWorker() throws Exception {
        Thread client = Thread.currentThread();
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var worker = new AtomicReference<Thread>();
        var start = new Position(0, 1, 0);
        var end = new Position(4, 1, 0);
        var actual = new RoutePlanner.Terrain() {
            @Override public Iterable<Position> neighbors(Position pos) { throw new AssertionError("Read live world"); }
            @Override public RoutePlanner.Capture<RoutePlanner.Terrain> capture(Position from, Position to, int horizon) {
                assertSame(client, Thread.currentThread());
                return nanos -> pos -> {
                    worker.set(Thread.currentThread());
                    started.countDown();
                    try { if (!release.await(5, TimeUnit.SECONDS)) throw new AssertionError("Worker timed out"); }
                    catch (InterruptedException e) { throw new AssertionError(e); }
                    return List.of(new Position(pos.x() + 1, 1, 0));
                };
            }
        };
        var search = new RoutePlanner.Search(actual, start, end, 200, 0, 30);
        assertNull(search.advance(64, 350000));
        assertTrue(started.await(5, TimeUnit.SECONDS));
        try {
            assertNotSame(client, worker.get());
            assertNull(search.advance(64, 350000));
        } finally { release.countDown(); }
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        RoutePlanner.Result result;
        while ((result = search.advance(64, 350000)) == null && System.nanoTime() < deadline) Thread.yield();
        assertNotNull(result);
        assertTrue(result.reached());
        assertEquals(end, result.positions().getLast());
        assertSame(result, search.advance(64, 350000));
    }

    @Test void captureIsSlicedOnTheCallerAndTimedSeparatelyFromSearch() {
        Thread client = Thread.currentThread();
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        var cells = new WalkingTerrain.Cells() {
            public int height(int x, int y, int z) {
                assertSame(client, Thread.currentThread());
                return y <= 0 ? 16 : 0;
            }
            public RoutePlanner.Capture<WalkingTerrain.Cells> capture(Position a, Position b, int horizon) {
                return nanos -> {
                    assertSame(client, Thread.currentThread());
                    if (calls.incrementAndGet() < 4) return null;
                    return (x,y,z) -> {
                        assertNotSame(client, Thread.currentThread());
                        return y <= 0 ? 16 : 0;
                    };
                };
            }
        };
        var guide = new WalkingGuide(new WalkingTerrain(cells));
        var goal = new dev.jeremydevv.exilesplus.poi.WikiPoi("test","Camp","safe","camp-safe",22.5,1,.5,"","");
        for (int tick=1; tick<=4; tick++) {
            guide.tick(goal,.5,1,.5);
            assertEquals(tick,guide.timing().captureSlices());
            assertTrue(guide.visible().isEmpty());
        }
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (guide.visible().isEmpty() && System.nanoTime() < until) {
            guide.tick(goal,.5,1,.5);
            Thread.yield();
        }
        assertFalse(guide.visible().isEmpty());
        var timing = guide.timing();
        assertEquals(4,timing.captureSlices());
        assertTrue(timing.captureNanos() >= timing.peakSliceNanos() && timing.peakSliceNanos() > 0);
        assertEquals(timing.setupNanos()+timing.captureNanos(),timing.peakSnapshotNanos());
        assertTrue(timing.workerNanos() > 0 && timing.lastPlanReadyNanos() >= timing.workerNanos());
        assertTrue(timing.lastReached());
    }

    @Test void difficultGroundDoesNotExhaustTheBudgetBeforeAFarHorizon() {
        var detached = new WalkingTerrain(new WalkingTerrain.Cells() {
            public int height(int x,int y,int z) { return y == 0 ? 16 : 0; }
            public WalkingTerrain.Surface material(int x,int y,int z) { return WalkingTerrain.Surface.ROUGH; }
        });
        var start = new Position(0,1,0);
        var end = new Position(300,1,0);
        var goal = new dev.jeremydevv.exilesplus.poi.WikiPoi("test","Camp","safe","camp-safe",300,1,0,"","");
        detached.policy(new RoutePolicy(start,end,goal,List.of()));
        var adapter = new RoutePlanner.Terrain() {
            public Iterable<Position> neighbors(Position p) { throw new AssertionError("Unexpected live fallback"); }
            public RoutePlanner.Capture<RoutePlanner.Terrain> capture(Position a, Position b, int horizon) {
                return nanos -> detached;
            }
        };
        var search = new RoutePlanner.Search(adapter,start,end,1024,1.5,56);
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        RoutePlanner.Result result;
        while ((result = search.advance(64,350000)) == null && System.nanoTime() < until) Thread.yield();
        assertNotNull(result);
        assertTrue(result.expanded() <= 1024);
        assertTrue(result.positions().getLast().x() >= 48);
        assertFalse(result.reached());
    }
}
