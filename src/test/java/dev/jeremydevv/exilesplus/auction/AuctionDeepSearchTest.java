package dev.jeremydevv.exilesplus.auction;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Optional;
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
        return new AuctionCanvas(List.of(button("Browse", 1)), List.of(), List.of(row, row),
                List.of(button("Next Page", link), button("Previous Page", link + 1000)),
                Component.literal(number + "/" + total), Component.empty(), Component.empty(), List.of(), Optional.empty());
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
    void startingFromLastPageRewindsWithFreshCallbacksBeforeScanning() {
        var scan = new AuctionDeepSearch.Scan();
        assertTrue(scan.attach(page(3, 12, "500")));
        scan.start("diamond");
        assertEquals(action(1012), scan.next(2000).orElseThrow());
        assertTrue(scan.attach(page(2, 13, "500")));
        assertEquals(action(1013), scan.next(3500).orElseThrow());
        assertTrue(scan.attach(page(1, 14, "500")));
        assertEquals(2, scan.matches.size());
        assertEquals(action(14), scan.next(5000).orElseThrow());
        assertTrue(scan.attach(page(2, 15, "500")));
        assertEquals(action(15), scan.next(6500).orElseThrow());
        assertTrue(scan.attach(page(3, 16, "500")));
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
        assertTrue(scan.next(3499).isEmpty());
        assertEquals(action(11), scan.next(3500).orElseThrow());
        assertTrue(scan.attach(page(3, 12, "2,000")));
        assertFalse(scan.busy());
        assertEquals(6, scan.matches.size());
        assertTrue(scan.next(6000).isEmpty());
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
