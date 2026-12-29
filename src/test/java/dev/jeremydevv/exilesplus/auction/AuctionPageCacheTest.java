package dev.jeremydevv.exilesplus.auction;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import org.junit.jupiter.api.Test;

class AuctionPageCacheTest {
    private final AuctionPageCache cache = new AuctionPageCache();

    private static AuctionDeepSearch.Result row(int page) {
        return new AuctionDeepSearch.Result(page, 0, "Diamond", "by Example", "100", null);
    }

    @Test
    void expiresIndependentlyIncludingEmptyPages() {
        var rows = new ArrayList<>(List.of(row(1)));
        cache.put("", 1, 2, rows, 0);
        rows.clear();
        cache.put("", 2, 2, List.of(), 1);
        long expiry = AuctionPageCache.TTL_MS;
        assertEquals(List.of(row(1)), cache.pages("", 2, expiry - 1).get(1));
        assertEquals(List.of(2), List.copyOf(cache.pages("", 2, expiry).keySet()));
        assertTrue(cache.pages("", 2, expiry).get(2).isEmpty());
        assertTrue(cache.pages("", 2, expiry + 1).isEmpty());
    }

    @Test
    void replacesPagesAndDiscardsChangedCoverage() {
        cache.put("", 1, 2, List.of(row(1)), 0);
        cache.put("", 1, 2, List.of(), 1);
        assertTrue(cache.pages("", 2, 1).get(1).isEmpty());
        cache.put("", 2, 2, List.of(row(2)), 2);
        cache.put("", 1, 3, List.of(row(1)), 3);
        assertEquals(List.of(1), List.copyOf(cache.pages("", 3, 3).keySet()));
        assertTrue(cache.pages("", 2, 4).isEmpty());
        cache.put("", 1, 2, List.of(row(2)), 5);
        assertTrue(cache.pages("", 2, 5).isEmpty());
    }

    @Test
    void evictsOldestCaptureAfterRefresh() {
        int total = AuctionPageCache.MAX_PAGES + 1;
        for (int page = 1; page < total; page++) cache.put("", page, total, List.of(), page);
        cache.put("", 1, total, List.of(), total);
        cache.put("", total, total, List.of(), total);
        var pages = cache.pages("", total, total);
        assertEquals(total - 1, pages.size());
        assertTrue(pages.containsKey(1));
        assertFalse(pages.containsKey(2));
    }

    @Test
    void filtersByNormalizedListingText() {
        assertTrue(AuctionPageCache.matches(row(1), " DIAMOND  by\tEXAMPLE "));
        assertTrue(AuctionPageCache.matches(row(1), "100"));
        assertFalse(AuctionPageCache.matches(row(1), "emerald"));
        assertFalse(AuctionPageCache.matches(row(1), " "));
    }

    private static String context(String filter, String sort) {
        var empty = Component.empty();
        var control = new AuctionCanvas.Entry(Component.literal(filter), empty, empty, null,
                new HoverEvent.ShowText(Component.literal(sort)));
        return AuctionPageCache.context(new AuctionCanvas(List.of(), List.of(control), List.of(),
                List.of(), empty, empty, empty, List.of(), Optional.empty()));
    }

    @Test
    void isolatesCaseSensitiveFiltersAndSortTooltips() {
        String key = context("Diamond", "Newest");
        cache.put(key, 1, 1, List.of(row(1)), 0);
        assertTrue(cache.pages(context("diamond", "Newest"), 1, 1).isEmpty());
        cache.put(key, 1, 1, List.of(row(1)), 2);
        assertTrue(cache.pages(context("Diamond", "Cheapest"), 1, 3).isEmpty());
        assertTrue(cache.pages(key, 1, 4).isEmpty());
    }
}
