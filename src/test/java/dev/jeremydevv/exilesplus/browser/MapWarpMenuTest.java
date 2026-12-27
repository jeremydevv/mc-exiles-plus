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

    @Test void duplicateAndLockedEntriesFailClosed() {
        listing(server, 1, "a", "1,406", "Left-click to warp");
        listing(server, 2, "a", "1,406", "Left-click to warp");
        listing(server, 4, "j", "Free", "Locked");
        assertEquals(-1, page.exact("a", 1406));
        assertEquals(-1, page.exact("j", 0));
        assertEquals(-1, page.exact("j", -1));
    }
}
