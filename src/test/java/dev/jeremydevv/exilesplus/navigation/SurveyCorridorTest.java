package dev.jeremydevv.exilesplus.navigation;

import dev.jeremydevv.exilesplus.navigation.RoutePlanner.Position;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SurveyCorridorTest {
    private static final WikiPoi CAMP = new WikiPoi("camp", "Camp", "safe", "camp", 72.5, 1, .5, "", "");
    private static Position at(int x, int z) { return new Position(x, 1, z); }

    private static List<Position> detour() {
        var cells = new ArrayList<Position>();
        for (int z = 0; z < 104; z += 2) cells.add(at(0, z));
        for (int x = 0; x < 72; x += 2) cells.add(at(x, 104));
        for (int z = 104; z >= 0; z -= 2) cells.add(at(72, z));
        return cells;
    }

    @Test void followsThreeLiveLegsAroundACliffPastTheOriginalSearchHorizon() throws Exception {
        // Destination is 72 blocks east. The first hundred blocks must head south.
        var terrain = new WalkingTerrain((x, y, z) -> {
            boolean walkway = z >= 0 && z <= 104 && (x == 0 || x == 72)
                    || z == 104 && x >= 0 && x <= 72;
            return walkway && y == 0 ? WalkingTerrain.FULL : WalkingTerrain.CLEAR;
        });
        var guide = new WalkingGuide(terrain);
        var calls = new AtomicInteger();
        var started = new CountDownLatch(1);
        var resume = new CountDownLatch(1);
        guide.survey((from, goal, spawn, avoid) -> {
            calls.incrementAndGet();
            started.countDown();
            try {
                if (!resume.await(3, TimeUnit.SECONDS)) return List.of();
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return List.of();
            }
            return detour();
        });
        Position player = at(0, 0);
        try {
            guide.tick(CAMP, .5, 1, .5);
            assertTrue(started.await(3, TimeUnit.SECONDS));
            guide.tick(CAMP, .5, 1, .5);
            assertEquals(0, guide.searchStarts(), "Wait for the survey before planning a local leg");
        } finally {
            resume.countDown();
        }
        // Starting the worker does not mean its route has been published. Keep the
        // movement budget independent of how quickly the worker gets scheduled.
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (guide.searchStarts() == 0 && System.nanoTime() < deadline) {
            Thread.sleep(1);
            guide.tick(CAMP, .5, 1, .5);
        }
        assertTrue(guide.searchStarts() > 0, "Timed out waiting for the first local leg");
        boolean crossed = false;
        for (int i = 0; i < 2200; i++) {
            guide.tick(CAMP, player.x() + .5, player.surfaceY(), player.z() + .5);
            if (guide.status() == WalkingGuide.Status.ARRIVED) break;
            if (guide.visible().size() < 2) continue;
            var next = guide.visible().get(1);
            assertTrue(terrain.valid(player, next), "Every drawn step must pass live collision checks");
            player = next;
            crossed |= player.x() == 36 && player.z() == 104;
        }
        assertTrue(crossed, "The guide must reach the only crossing");
        assertEquals(WalkingGuide.Status.ARRIVED, guide.status());
        assertEquals(1, calls.get(), "Reuse the corridor while following the trip");
    }

    @Test void checksTheLiveFloorAndReroutesWhenTheFirstCrossingIsMissing() throws Exception {
        var attempts = new AtomicInteger();
        var alternate = new CountDownLatch(1);
        var corridor = new SurveyCorridor();
        var direct = new ArrayList<Position>();
        for (int x = 0; x <= 72; x += 2) direct.add(at(x, 0));
        var start = at(0, 0);
        var end = at(72, 0);
        corridor.source((from, goal, spawn, avoid) -> {
            attempts.incrementAndGet();
            if (avoid.isEmpty()) return direct;
            assertEquals(List.of(at(12, 0)), avoid);
            alternate.countDown();
            return detour();
        });
        var terrain = new WalkingTerrain((x,y,z) -> x != 12 && y == 0 ? 16 : 0);
        awaitPath(corridor, end);
        var waypoint = corridor.next(start, end);
        corridor.missed(terrain, start, waypoint);
        corridor.missed(terrain, start, corridor.next(start, end));
        awaitPath(corridor, end);
        assertTrue(alternate.await(1, TimeUnit.SECONDS));
        assertTrue(corridor.next(start, end).z() > 0);
        assertEquals(2, attempts.get());
    }

    @Test void verifiesTheJoinToASurveyDepartureInLiveBlocks() throws Exception {
        var corridor = new SurveyCorridor();
        var p = at(0, 0);
        var entry = at(8, 0);
        var end = at(72, 0);
        corridor.source((from, goal, spawn, avoid) -> List.of(entry, at(10, 0), at(12, 0), end));
        awaitPath(corridor, end);
        assertEquals(entry, corridor.next(p, end));
        assertTrue(corridor.joining());
        assertEquals(end, corridor.next(entry, end));
        assertFalse(corridor.joining());
    }

    @Test void considersALoadedBankAcrossTheSurveyedBridgeDetour() throws Exception {
        var cells = new ArrayList<Position>();
        for (int z = 0; z <= 30; z++) cells.add(at(-5,z));
        for (int x = -4; x <= 10; x++) cells.add(at(x,30));
        for (int z = 29; z >= 0; z--) cells.add(at(10,z));
        var corridor = new SurveyCorridor();
        corridor.source((from, goal, spawn, avoid) -> cells);
        var start = at(-5,0);
        var end = at(10,0);
        for (int i = 0; i < 1000 && !corridor.update(-4.5,1,.5,end,null); i++) Thread.sleep(1);
        Position bridge = corridor.next(start,end);
        assertNotEquals(end,bridge);
        assertEquals(end,corridor.crossingProbe(start,bridge,end));
        // A failed probe near this location immediately falls back to the bridge.
        assertNull(corridor.crossingProbe(start,corridor.next(start,end),end));
    }

    @Test void aPartialSurveyCanProbeTheActualPinAcrossAMissingBank() throws Exception {
        var corridor = new SurveyCorridor();
        var origin = at(0,0);
        var end = at(12,0);
        corridor.source((from, target, spawn, avoid) -> List.of(origin, at(0,12), at(6,12)));
        awaitPath(corridor,end);
        var fallback = corridor.next(origin,end);
        assertNotEquals(end,fallback);
        assertEquals(end,corridor.crossingProbe(origin,fallback,end));
        assertNull(corridor.crossingProbe(origin,fallback,end));
        assertEquals(fallback,corridor.next(origin,end));
    }

    @Test void underpassCannotSkipTheFinalApproachOnTheDeckAbove() throws Exception {
        var corridor = new SurveyCorridor();
        Position start = at(0, 0), deck = new Position(12, 10, 0), goal = at(13, 0);
        corridor.source((from, target, spawn, avoid) -> List.of(start, at(6,0), deck));
        awaitPath(corridor, goal);
        assertEquals(deck, corridor.next(at(11, 0), goal));
        assertEquals(goal, corridor.next(deck, goal));
    }

    @Test void replacingTheSurveyCancelsUnfinishedWork() throws Exception {
        var corridor = new SurveyCorridor();
        var running = new CountDownLatch(1);
        var interrupted = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        corridor.source((from, goal, spawn, avoid) -> {
            running.countDown();
            try { release.await(3, TimeUnit.SECONDS); }
            catch (InterruptedException stopped) { interrupted.countDown(); }
            return detour();
        });
        try {
            corridor.update(.5, 1, .5, at(72, 0), null);
            assertTrue(running.await(1, TimeUnit.SECONDS));
            corridor.source(null);
            assertTrue(interrupted.await(1, TimeUnit.SECONDS));
            assertEquals(at(72, 0), corridor.next(at(0, 0), at(72, 0)));
        } finally { release.countDown(); }
    }

    private static void awaitPath(SurveyCorridor corridor, Position end) throws Exception {
        for (int i = 0; i < 1000; i++) {
            if (corridor.update(.5, 1, .5, end, null)) return;
            Thread.sleep(1);
        }
        fail("Timed out waiting for survey route");
    }
}
