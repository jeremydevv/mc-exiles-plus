package dev.jeremydevv.exilesplus.browser;

import dev.jeremydevv.exilesplus.poi.PoiCatalog;
import dev.jeremydevv.exilesplus.poi.WikiMapData.Ground;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.List;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MapWarpShortcutTest {
    private static WikiPoi place(String id, int x) {
        return new WikiPoi(id, id, "mines", "a", x, 64, 1, "", "");
    }
    private static MapWarpShortcut.Candidate via(WikiPoi point, OptionalLong price) {
        return new MapWarpShortcut.Candidate(point, new MapWarp.Offer(price, point.id()));
    }

    @Test void picksOnlyPricedReachableApproachesAndSkipsShortWalks() throws Exception {
        var grid = new Ground("ground.test.bin", 128, 16, 0, 0);
        byte[] data = new byte[MapGround.byteLength(grid)];
        for (int i = 0; i < grid.columns() * grid.rows(); i++) data[3*i] = 127;
        for (int row = 0; row < grid.rows(); row++) data[3*(row * grid.columns()+90)] = 0;
        var ground = MapGround.decode(grid, MapGroundTest.gzip(data));
        var goal = place("npc", 175);
        var valid = via(place("waystone:a", 145), OptionalLong.of(15));
        var closerAcrossWall = via(place("waystone:b", 185), OptionalLong.of(1));
        var unknown = via(place("waystone:c", 173), OptionalLong.empty());
        var options = List.of(unknown, closerAcrossWall, valid);
        var choice = MapWarpShortcut.choose(ground, options, goal, 1, 1);
        assertEquals(valid, choice.candidate());
        assertEquals(30, choice.walkingBlocks());
        assertNull(MapWarpShortcut.choose(ground, options, goal, 145, 1));
        assertNull(MapWarpShortcut.choose(ground, List.of(unknown), goal, 1, 1));
        assertTrue(MapWarpPrices.listedPrice(List.of("Locked", "Price: 5 gems", "Distance: 170 blocks", "Left-click to warp")).isEmpty());
    }

    @Test void onlyConfirmedLocksCanOfferANearbyMineAndExactWarpsStayExact() throws Exception {
        var grid = new Ground("ground.test.bin", 128, 16, 0, 0);
        byte[] data = new byte[MapGround.byteLength(grid)];
        for (int i = 0; i < grid.columns() * grid.rows(); i++) data[3*i] = 127;
        var ground = MapGround.decode(grid, MapGroundTest.gzip(data));
        var p = new WikiPoi("waystone:p", "P", "mines", "p", 145, 64, 1, "", "");
        var q = new WikiPoi("waystone:q", "Q", "mines", "q", 175, 64, 1, "", "");
        var unlocked = new MapWarpShortcut.Candidate(p, new MapWarp.Offer(OptionalLong.of(15), "p"));
        var locked = new MapWarpShortcut.Candidate(q, new MapWarp.Offer(OptionalLong.empty(), "q", MapWarp.Status.LOCKED));
        assertFalse(MapWarp.permits(q, p));
        var nearby = MapWarpShortcut.choose(ground, List.of(unlocked, locked), q, 1, 1);
        assertTrue(nearby.nearby());
        assertEquals(unlocked, nearby.candidate());
        assertEquals(30, nearby.walkingBlocks());
        assertTrue(nearby.valid(q, p, unlocked.offer()));
        assertFalse(nearby.valid(p, p, unlocked.offer()));
        assertFalse(nearby.valid(q, q, unlocked.offer()));
        assertFalse(nearby.valid(q, p, new MapWarp.Offer(OptionalLong.of(16), "p")));
        assertFalse(nearby.valid(q, p, new MapWarp.Offer(OptionalLong.of(15), "r")));
        for (var status : List.of(MapWarp.Status.UNKNOWN, MapWarp.Status.UNAVAILABLE, MapWarp.Status.NOT_LISTED)) {
            var missing = new MapWarpShortcut.Candidate(q, new MapWarp.Offer(OptionalLong.empty(), "q", status));
            assertNull(MapWarpShortcut.choose(ground, List.of(unlocked, missing), q, 1, 1));
        }
        assertNull(MapWarpShortcut.choose(null, List.of(unlocked, locked), q, 1, 1));
        assertNull(MapWarpShortcut.choose(ground, List.of(unlocked, locked), q, 145, 1));
        assertNull(MapWarpShortcut.choose(ground, List.of(unlocked), q, 1, 1));
        var exact = new MapWarpShortcut.Candidate(q, new MapWarp.Offer(OptionalLong.of(35), "q"));
        var suggestion = MapWarpShortcut.choose(ground, List.of(unlocked, exact), q, 1, 1);
        assertFalse(suggestion.nearby());
        assertEquals(exact, suggestion.candidate());
        assertEquals(0, suggestion.walkingBlocks());
    }

    @Test void firstNearbyPressOnlyOpensConfirmation() {
        var shortcut = new MapWarpShortcut(null, PoiCatalog.EMPTY, place("goal", 0), 0, 0);
        shortcut.press(100, true);
        assertTrue(shortcut.confirmingNearby());
        assertFalse(shortcut.holding());
        assertFalse(shortcut.confirm(1_000_000_100L));
        shortcut.release();
        shortcut.press(2_000_000_000L, true);
        assertFalse(shortcut.confirm(2_899_999_999L));
        assertTrue(shortcut.confirm(2_900_000_000L));
        shortcut.cancel();
    }

    @Test void releaseCancelsTheHoldAndCompletionCanOnlyFireOnce() {
        var shortcut = new MapWarpShortcut(null, PoiCatalog.EMPTY, place("goal", 0), 0, 0);
        shortcut.press(100, false);
        assertFalse(shortcut.confirm(800_000_100));
        shortcut.release();
        assertFalse(shortcut.confirm(1_000_000_100));
        shortcut.press(2_000_000_000L, false);
        assertTrue(shortcut.confirm(2_900_000_000L));
        shortcut.press(3_000_000_000L, false);
        assertFalse(shortcut.confirm(4_000_000_000L));
        shortcut.cancel();
    }
}
