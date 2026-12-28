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

    @Test void aMineGoalNeverSubstitutesAnotherMineEvenWithAReachableApproach() throws Exception {
        var grid = new Ground("ground.test.bin", 128, 16, 0, 0);
        byte[] data = new byte[MapGround.byteLength(grid)];
        for (int i = 0; i < grid.columns() * grid.rows(); i++) data[3*i] = 127;
        var ground = MapGround.decode(grid, MapGroundTest.gzip(data));
        var p = new WikiPoi("waystone:p", "P", "mines", "p", 145, 64, 1, "", "");
        var q = new WikiPoi("waystone:q", "Q", "mines", "q", 175, 64, 1, "", "");
        var unlocked = new MapWarpShortcut.Candidate(p, new MapWarp.Offer(OptionalLong.of(15), "p"));
        var locked = new MapWarpShortcut.Candidate(q, new MapWarp.Offer(OptionalLong.empty(), "q", MapWarp.Status.LOCKED));
        assertFalse(MapWarp.permits(q, p));
        assertNull(MapWarpShortcut.choose(ground, List.of(unlocked, locked), q, 1, 1));
        assertNull(MapWarpShortcut.choose(ground, List.of(unlocked), q, 1, 1));
        var exact = new MapWarpShortcut.Candidate(q, new MapWarp.Offer(OptionalLong.of(35), "q"));
        var suggestion = MapWarpShortcut.choose(ground, List.of(unlocked, exact), q, 1, 1);
        assertEquals(exact, suggestion.candidate());
        assertEquals(0, suggestion.walkingBlocks());
    }

    @Test void releaseCancelsTheHoldAndCompletionCanOnlyFireOnce() {
        var shortcut = new MapWarpShortcut(null, PoiCatalog.EMPTY, place("goal", 0), 0, 0);
        shortcut.press(100);
        assertFalse(shortcut.confirm(800_000_100));
        shortcut.release();
        assertFalse(shortcut.confirm(1_000_000_100));
        shortcut.press(2_000_000_000L);
        assertTrue(shortcut.confirm(2_900_000_000L));
        shortcut.press(3_000_000_000L);
        assertFalse(shortcut.confirm(4_000_000_000L));
        shortcut.cancel();
    }
}
