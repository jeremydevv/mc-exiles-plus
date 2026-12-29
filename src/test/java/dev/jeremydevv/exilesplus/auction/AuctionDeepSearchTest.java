package dev.jeremydevv.exilesplus.auction;

import static com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE;
import static com.mojang.blaze3d.platform.InputConstants.KEY_RETURN;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Optional;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.nbt.IntTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class AuctionDeepSearchTest {
    @BeforeAll
    static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static ClickEvent.Custom action(int id) {
        return new ClickEvent.Custom(Identifier.fromNamespaceAndPath("paper", "click_callback"),
                Optional.of(IntTag.valueOf(id)));
    }

    private static AuctionCanvas.Entry button(String text, int id) {
        return new AuctionCanvas.Entry(Component.literal(text), Component.empty(), Component.empty(),
                action(id), null, text.equals("Browse"));
    }

    private static AuctionCanvas page(int number, int link, String price) {
        return page(number, 3, link, price);
    }

    private static AuctionCanvas page(int number, int total, int link, String price) {
        var item = new HoverEvent.ShowItem(new ItemStackTemplate(Items.DIAMOND));
        var row = new AuctionCanvas.Entry(Component.literal("Diamond"), Component.literal("by Example - 3m ago"),
                Component.literal(price), action(100 + number), item);
        return new AuctionCanvas(List.of(button("Browse", 1)), List.of(), List.of(row, new AuctionCanvas.Entry(row.title(), row.detail(), row.price(), action(200 + number), item)),
                List.of(button("Next Page", link), button("Previous Page", link + 1000)),
                Component.literal(number + "/" + total), Component.empty(), Component.empty(), List.of(), Optional.empty());
    }

    @Test
    void emptyQueryLoadsMissingPagesWithoutRetainingListingsAsMatches() {
        var scan = new AuctionDeepSearch.Scan();
        scan.attach(page(1, 10, "500"));
        scan.start(" ");
        assertEquals("Visited 1/3 pages", scan.status);
        assertEquals(action(10), scan.next(2000).orElseThrow());
        scan.attach(page(2, 11, "500"));
        assertEquals(action(11), scan.next(2500).orElseThrow());
        scan.attach(page(3, 12, "500"));
        assertFalse(scan.busy());
        assertEquals("Visited 3/3 pages", scan.status);
        assertTrue(scan.matches.isEmpty());
        assertTrue(scan.next(3000).isEmpty());
    }

    @Test
    void localQueryFindsAllCachedPagesAndGoChecksFreshPrice() {
        var scan = new AuctionDeepSearch.Scan();
        scan.attach(page(1, 10, "400"));
        scan.attach(page(2, 11, "500"));
        scan.attach(page(3, 12, "400"));
        var pages = scan.pages.pages(scan.context, scan.total, System.nanoTime() / 1_000_000);
        var local = AuctionDeepSearch.Scan.localResults(pages, "400");
        assertEquals(List.of(1, 1, 3, 3), local.stream().map(AuctionDeepSearch.Result::page).toList());
        assertTrue(scan.matches.isEmpty());
        assertTrue(scan.next(2000).isEmpty());
        assertTrue(scan.go(local.getFirst()));
        assertEquals(action(1012), scan.next(2000).orElseThrow());
        scan.attach(page(2, 13, "500"));
        assertEquals(action(1013), scan.next(2500).orElseThrow());
        scan.attach(page(1, 14, "401"));
        assertTrue(scan.status.contains("changed"));
        scan.pages.clear();
        assertFalse(scan.go(local.getFirst()));
        assertFalse(scan.busy());
    }

    @Test
    void traversesLargePageCountsAndUsesLatestServerTotal() {
        var scan = new AuctionDeepSearch.Scan();
        assertTrue(scan.attach(page(1, 500, 10, "500")));
        scan.start("diamond");
        for (int number = 2; number <= 430; number++) {
            assertEquals(action(number + 8), scan.next(number * 1500L).orElseThrow());
            assertTrue(scan.attach(page(number, number < 400 ? 500 : 430, number + 9, "500")));
        }
        assertEquals(430, scan.page);
        assertEquals(860, scan.matches.size());
        assertFalse(scan.busy());
        assertTrue(scan.next(800000).isEmpty());
    }

    @Test
    void startingFromLastPageScansBackwardsWithoutRepeatingPages() {
        var scan = new AuctionDeepSearch.Scan();
        assertTrue(scan.attach(page(3, 12, "500")));
        scan.start("diamond");
        assertEquals(action(1012), scan.next(2000).orElseThrow());
        assertTrue(scan.attach(page(2, 13, "500")));
        assertEquals(action(1013), scan.next(3500).orElseThrow());
        assertTrue(scan.attach(page(1, 14, "500")));
        assertEquals(6, scan.matches.size());
        assertFalse(scan.busy());
        assertTrue(scan.next(8000).isEmpty());
    }

    @Test
    void pacesOneFreshPageAtATimeAndKeepsIdenticalListingsSeparate() {
        var scan = new AuctionDeepSearch.Scan();
        assertTrue(scan.attach(page(1, 10, "2,000")));
        scan.start("example");
        assertEquals(2, scan.matches.size());
        assertEquals(action(10), scan.next(2000).orElseThrow());
        assertTrue(scan.next(3999).isEmpty());
        assertFalse(scan.attach(page(3, 11, "2,000")));
        assertTrue(scan.attach(page(2, 11, "2,000")));
        assertTrue(scan.next(2499).isEmpty());
        assertEquals(action(11), scan.next(2500).orElseThrow());
        assertTrue(scan.attach(page(3, 12, "2,000")));
        assertFalse(scan.busy());
        assertEquals(6, scan.matches.size());
        assertTrue(scan.next(6000).isEmpty());
    }

    @Test
    void reusesRecentPagesAcrossScreensAndChecksLivePriceOnReturn() {
        var cache = new AuctionPageCache();
        var first = new AuctionDeepSearch.Scan(cache);
        first.attach(page(1, 10, "500"));
        first.attach(page(2, 11, "500"));
        var scan = new AuctionDeepSearch.Scan(cache);
        scan.attach(page(3, 12, "500"));
        scan.start("diamond");
        assertEquals(6, scan.matches.size());
        assertFalse(scan.busy());
        assertTrue(scan.next(2000).isEmpty());
        scan.go(scan.matches.values().iterator().next());
        assertEquals(action(1012), scan.next(2000).orElseThrow());
        scan.attach(page(2, 13, "500"));
        assertEquals(action(1013), scan.next(2500).orElseThrow());
        scan.attach(page(1, 14, "501"));
        assertTrue(scan.status.contains("changed"));
    }

    @Test
    void skipsCachedPagesWithAnExplicitNumberedLink() {
        var scan = new AuctionDeepSearch.Scan();
        scan.attach(page(2, 11, "500"));
        var first = page(1, 10, "500");
        scan.attach(new AuctionCanvas(first.tabs(), first.controls(), first.entries(),
                List.of(button("Page 3", 77)), first.page(), first.heading(), first.note(),
                first.actions(), first.review()));
        scan.start("diamond");
        assertEquals(4, scan.matches.size());
        assertEquals(action(77), scan.next(2000).orElseThrow());
        assertFalse(scan.attach(page(2, 12, "500")));
        assertTrue(scan.attach(page(3, 13, "500")));
        assertEquals(6, scan.matches.size());
        assertFalse(scan.busy());
    }

    @Test
    void stopsOnTimeoutOrReusedCallbackWithoutRetry() {
        var scan = new AuctionDeepSearch.Scan();
        scan.attach(page(1, 10, "500"));
        scan.start("diamond");
        assertTrue(scan.next(2000).isPresent());
        assertTrue(scan.next(8000).isEmpty());
        assertFalse(scan.busy());
        assertTrue(scan.next(10000).isEmpty());
        scan.start("diamond");
        assertTrue(scan.next(12000).isEmpty());
        assertFalse(scan.busy());
    }

    @Test
    void navigatesWithFreshLinksAndChecksPriceBeforeSuggestingLiveSelection() {
        var scan = new AuctionDeepSearch.Scan();
        scan.attach(page(1, 10, "500"));
        scan.start("500");
        var result = scan.matches.values().iterator().next();
        scan.next(2000);
        scan.attach(page(2, 11, "500"));
        scan.stop("Stopped");
        scan.go(result);
        assertEquals(action(1011), scan.next(3500).orElseThrow());
        scan.attach(page(1, 12, "501"));
        assertFalse(scan.busy());
        assertTrue(scan.status.contains("changed"));
        assertTrue(scan.next(6000).isEmpty());
    }

    @Test
    void selectingAResultDuringScanWaitsForTheOutstandingPageBeforeTurningBack() {
        var scan = new AuctionDeepSearch.Scan();
        scan.attach(page(1, 10, "500"));
        scan.start("diamond");
        var row = scan.matches.values().iterator().next();
        scan.next(2000);
        scan.go(row);
        assertTrue(scan.next(2200).isEmpty());
        scan.attach(page(2, 11, "500"));
        assertEquals(2, scan.matches.size());
        assertEquals(action(1011), scan.next(3500).orElseThrow());
        scan.attach(page(1, 12, "500"));
        assertFalse(scan.busy());
        assertTrue(scan.status.contains("verified"));
    }

    private static AuctionDeepSearch.Result cached(AuctionDeepSearch.Scan scan, int slot) {
        return scan.pages.pages(scan.context, scan.total, System.nanoTime() / 1_000_000)
                .get(scan.page).get(slot);
    }

    @Test
    void opensOnlyTheFreshCallbackForTheSelectedSlotOnce() {
        var scan = new AuctionDeepSearch.Scan();
        scan.attach(page(1, 10, "500"));
        var selected = cached(scan, 1);
        scan.attach(page(3, 12, "600"));
        assertFalse(scan.go(scan.resultAt(1)));
        assertTrue(scan.go(selected));
        assertSame(selected, scan.loading().listing());
        assertEquals("Page 3 → 1", scan.loading().progress());
        assertEquals(action(1012), scan.next(2000).orElseThrow());
        assertEquals("Page 3 → 1 · Loading 2", scan.loading().progress());
        assertTrue(scan.resolveSelection().isEmpty());
        scan.attach(page(2, 13, "700"));
        assertEquals("Page 2 → 1", scan.loading().progress());
        assertTrue(scan.resolveSelection().isEmpty());
        assertTrue(scan.next(2499).isEmpty());
        assertEquals(action(1013), scan.next(2500).orElseThrow());
        var updated = page(1, 14, "500");
        var row = updated.entries().getLast();
        var fresh = new AuctionCanvas.Entry(row.title(), Component.literal("by Example - 5m ago"),
                row.price(), action(990), row.hover());
        assertTrue(scan.attach(withRows(updated, List.of(updated.entries().getFirst(), fresh))));
        assertEquals("Opening review…", scan.loading().progress());
        assertEquals(action(990), scan.resolveSelection().orElseThrow());
        assertNull(scan.loading());
        assertTrue(scan.resolveSelection().isEmpty());
        assertTrue(scan.next(5000).isEmpty());
        assertTrue(scan.go(cached(scan, 1)));
        assertTrue(scan.resolveSelection().isEmpty());
    }

    private static AuctionCanvas withRows(AuctionCanvas page, List<AuctionCanvas.Entry> rows) {
        return new AuctionCanvas(page.tabs(), page.controls(), rows, page.pagination(), page.page(),
                page.heading(), page.note(), page.actions(), page.review());
    }

    @Test
    void rejectsChangedSellerItemSlotAndNonListingActions() {
        var original = page(1, 10, "500");
        var row = original.entries().getFirst();
        var wanted = AuctionDeepSearch.listing(original, 1, 0);
        for (var replacement : List.of(
                new AuctionCanvas.Entry(row.title(), Component.literal("by Someone else"), row.price(), action(500), row.hover()),
                new AuctionCanvas.Entry(row.title(), row.detail(), row.price(), action(500),
                        new HoverEvent.ShowItem(new ItemStackTemplate(Items.EMERALD))),
                new AuctionCanvas.Entry(row.title(), row.detail(), row.price(), original.pagination().getFirst().click(), row.hover()),
                new AuctionCanvas.Entry(row.title(), row.detail(), row.price(), new ClickEvent.Custom(
                        Identifier.fromNamespaceAndPath("paper", "dialog_click_callback"), Optional.of(IntTag.valueOf(1))), row.hover()))) {
            var board = withRows(original, List.of(replacement, row));
            assertTrue(AuctionDeepSearch.review(board, 1, wanted).isEmpty());
        }
        assertTrue(AuctionDeepSearch.review(withRows(original, List.of(row, row)), 1, wanted).isEmpty());
        assertTrue(AuctionDeepSearch.review(original, 2, wanted).isEmpty());
    }

    @Test
    void cancelsPendingReviewOnTakeoverAndRejectsChangedPageCount() {
        var scan = new AuctionDeepSearch.Scan();
        scan.attach(page(1, 10, "500"));
        var selected = cached(scan, 0);
        assertTrue(scan.go(selected));
        scan.stop("Stopped");
        assertTrue(scan.resolveSelection().isEmpty());
        scan.attach(page(2, 11, "500"));
        assertTrue(scan.go(selected));
        assertTrue(scan.next(2000).isPresent());
        assertFalse(scan.attach(page(1, 4, 12, "500")));
        assertTrue(scan.resolveSelection().isEmpty());
        scan.stop("Stopped");
        assertTrue(scan.attach(page(1, 12, "500")));
        assertTrue(scan.resolveSelection().isEmpty());
        assertTrue(scan.next(5000).isEmpty());
    }

    @Test
    void modalConsumesInputAndEscapeCancelsWithoutOpening() {
        var scan = new AuctionDeepSearch.Scan();
        scan.attach(page(1, 10, "500"));
        var wanted = cached(scan, 0);
        scan.attach(page(2, 11, "500"));
        assertTrue(scan.go(wanted));
        assertTrue(scan.next(2000).isPresent());
        var escape = new KeyEvent(KEY_ESCAPE, KEY_ESCAPE, 0, false);
        var enter = new KeyEvent(KEY_RETURN, KEY_RETURN, 0, false);
        Runnable cancel = () -> scan.stop("Cancelled");
        assertTrue(AuctionDeepSearch.consumeKey(scan.loading(), enter, cancel));
        assertNotNull(scan.loading());
        assertTrue(AuctionDeepSearch.consumeKey(scan.loading(), escape, cancel));
        assertNull(scan.loading());
        assertFalse(AuctionDeepSearch.consumeKey(scan.loading(), escape, cancel));
        scan.attach(page(1, 12, "500"));
        assertTrue(scan.resolveSelection().isEmpty());
    }

    @Test
    void cancelledOrTimedOutSelectionCannotOpenOnLateResponse() {
        for (boolean timeout : List.of(false, true)) {
            var scan = new AuctionDeepSearch.Scan();
            scan.attach(page(1, 10, "500"));
            var wanted = cached(scan, 0);
            scan.attach(page(2, 11, "500"));
            assertTrue(scan.go(wanted));
            assertTrue(scan.next(2000).isPresent());
            assertNotNull(scan.loading());
            if (timeout) assertTrue(scan.next(8000).isEmpty());
            else scan.stop("Stopped");
            assertNull(scan.loading());
            scan.attach(page(1, 12, "500"));
            assertTrue(scan.resolveSelection().isEmpty());
            assertTrue(scan.next(9000).isEmpty());
        }
    }

    @Test
    void stopWhileWaitingCannotResumeOnResponse() {
        var scan = new AuctionDeepSearch.Scan();
        scan.attach(page(1, 10, "500"));
        scan.start("diamond");
        scan.next(2000);
        scan.stop("Stopped");
        scan.attach(page(2, 11, "500"));
        assertEquals(2, scan.matches.size());
        assertTrue(scan.next(4000).isEmpty());
    }
}
