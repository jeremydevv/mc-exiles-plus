package dev.jeremydevv.exilesplus.browser;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MapWarpMenuTest {
    private final MapWarpMenu.Listings page = new MapWarpMenu.Listings();
    private final Object inventory = new Object();
    private final Object server = new Object();

    private void listing(Object container, int slot, String key, String price, String action) {
        if (MapWarpMenu.Listings.serverSlot(container, inventory)) {
            page.add(slot, key, MapWarpPrices.listedPrice(List.of(
                    "Price: " + price, "Distance: 281 blocks", action)));
        }
    }

    @Test void onlyExactCurrentServerSlot() {
        listing(inventory, 54, "a", "1,406", "Left-click to warp");
        assertEquals(-1, page.exact("a", 1406));
        listing(server, 8, "a", "1,406", "Left-click to warp");
        listing(server, 3, "f", "Free", "Left-click to warp");
        assertEquals(8, page.exact("a", 1406));
        assertEquals(-1, page.exact("a", 1405));
        assertEquals(3, page.exact("f", 0));
        assertEquals(-1, page.exact("a", 0));
    }

    @Test void lockedQCannotUseThePricedPSlotEvenAtTheSameAmount() {
        listing(server, 4, "p", "1,406", "Left-click to warp");
        var lore = List.of("Price: 1,406 gems", "Distance: 20 blocks", "Left-click to warp", "ʟᴏᴄᴋᴇᴅ");
        page.add(5, "q", MapWarpPrices.listedPrice("q", lore), MapWarpPrices.blocked(lore));
        assertEquals("Mine Q · Locked", page.offer("q").warning());
        assertEquals(-1, page.exact("q", 1406));
        assertEquals(4, page.exact("p", 1406));
        var fresh = new MapWarpMenu.Listings();
        fresh.add(7, "q", java.util.OptionalLong.of(1406));
        assertEquals(7, fresh.exact("q", 1406));
        assertEquals(-1, fresh.exact("p", 1406));
        assertEquals(-1, fresh.exact("q", 1407));
        var clicks = new java.util.ArrayList<Integer>();
        assertFalse(MapWarpRefresh.dispatch(page.exact("q", 1406), () -> true, clicks::add));
        assertFalse(MapWarpRefresh.dispatch(fresh.exact("q", 1407), () -> true, clicks::add));
        assertFalse(MapWarpRefresh.dispatch(fresh.exact("q", 1406), () -> false, clicks::add));
        assertTrue(clicks.isEmpty());
        assertTrue(MapWarpRefresh.dispatch(fresh.exact("q", 1406), () -> true, clicks::add));
        assertEquals(List.of(7), clicks);
    }

    @Test void absenceIsDistinctFromExplicitLocksAndIncompleteListings() {
        var menu = new MapWarpMenu();
        assertEquals(MapWarp.Status.UNKNOWN, menu.offer("q").status());
        menu.completeVisit();
        assertEquals(MapWarp.Status.NOT_LISTED, menu.offer("q").status());
        menu.beginRefresh();
        assertEquals(MapWarp.Status.UNKNOWN, menu.offer("q").status());
        assertEquals(MapWarp.Status.LOCKED, MapWarpPrices.blocked(List.of("Not unlocked")));
        assertEquals(MapWarp.Status.UNAVAILABLE, MapWarpPrices.blocked(List.of("Unavailable")));
        assertEquals(MapWarp.Status.UNKNOWN, MapWarpPrices.blocked(List.of("Price: 100 gems")));
        assertTrue(MapWarpPrices.listedPrice("spawn", List.of("Price: Free", "Locked", "Left-click to warp")).isEmpty());
    }

    @Test void incompleteAndReversePagesCannotEstablishAbsence() {
        assertFalse(page.complete(true, -1));
        listing(server, 8, "b", "1,406", "Left-click to warp");
        assertFalse(page.complete(true, 3));
        assertFalse(page.complete(false, -1));
        assertTrue(page.complete(true, -1));
        assertTrue(page.complete(false, 3));
        page.add(9, "a", java.util.OptionalLong.empty());
        assertFalse(page.complete(true, -1));
    }

    @Test void duplicateAndLockedEntriesFailClosed() {
        listing(server, 1, "a", "1,406", "Left-click to warp");
        listing(server, 2, "a", "1,406", "Left-click to warp");
        listing(server, 4, "j", "Free", "Locked");
        assertEquals(-1, page.exact("a", 1406));
        assertEquals(-1, page.exact("j", 0));
        assertEquals(-1, page.exact("j", -1));
    }
}
