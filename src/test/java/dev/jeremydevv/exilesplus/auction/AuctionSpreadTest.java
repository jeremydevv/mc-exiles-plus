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

class AuctionSpreadTest {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static AuctionCanvas.Entry entry(String label, int id, HoverEvent hover) {
        return new AuctionCanvas.Entry(Component.literal(label), Component.empty(), Component.literal("120"),
                new ClickEvent.Custom(Identifier.fromNamespaceAndPath("paper", "click_callback"),
                        Optional.of(IntTag.valueOf(id))), hover, label.equals("Browse"));
    }

    private static AuctionCanvas page(int page, int revision, String title) {
        var item = new HoverEvent.ShowItem(new ItemStackTemplate(Items.DIAMOND));
        var slots = java.util.stream.IntStream.range(0, 5).mapToObj(i -> entry(title, revision + i, item)).toList();
        return new AuctionCanvas(List.of(entry("Browse", 1, null)), List.of(), slots,
                List.of(entry("Next Page", revision + 10, null), entry("Previous Page", revision + 20, null)),
                Component.literal(page + "/5"), Component.empty(), Component.empty(), List.of(), Optional.empty());
    }

    @Test void opensOnlyFreshMatchedRowFromOtherPage() {
        var first = page(1, 100, "Gem");
        var browse = AuctionSpread.attach(first, null, 0);
        assertTrue(browse.next(800, true).isPresent());
        assertTrue(browse.next(810, true).isEmpty());
        var second = AuctionSpread.attach(page(2, 200, "Ore"), browse, 810);
        assertSame(browse, second);
        assertEquals(10, second.display().entries().size());
        var preview = second.display().entries().get(4);
        assertNull(preview.click());
        second.select(preview, 820);
        assertEquals("Page 2 → 1", second.loading().progress());
        assertTrue(second.resolveSelection().isEmpty());
        assertTrue(second.next(1600, false).isPresent());
        var fresh = page(1, 300, "Gem");
        AuctionSpread.attach(fresh, second, 1650);
        assertEquals("Opening review…", second.loading().progress());
        assertEquals(fresh.entries().get(4).click(), second.resolveSelection().orElseThrow());
        assertNull(second.loading());
        assertTrue(second.resolveSelection().isEmpty());
    }

    @Test void selectedDuringPrefetchIsRevalidatedAndChangedItemIsNeverOpened() {
        var first = page(1, 100, "Gem");
        var spread = AuctionSpread.attach(first, null, 0);
        spread.next(800, true);
        spread.select(first.entries().getFirst(), 805);
        assertTrue(spread.resolveSelection().isEmpty());
        AuctionSpread.attach(page(2, 200, "Ore"), spread, 810);
        assertTrue(spread.next(1600, false).isPresent());
        AuctionSpread.attach(page(1, 300, "Sold"), spread, 1610);
        assertTrue(spread.resolveSelection().isEmpty());
        assertFalse(spread.notice().isBlank());
    }

    @Test void turnsThroughPairsAndKeepsOddLastPage() {
        var spread = AuctionSpread.attach(page(1, 100, "Gem"), null, 0);
        for (int i = 2; i <= 5; i++) {
            if (i % 2 == 1) spread.turn(1, i * 900);
            assertTrue(spread.next(i * 900, true).isPresent());
            AuctionSpread.attach(page(i, 100 * i, "Gem"), spread, i * 900 + 10);
        }
        assertFalse(spread.canTurn(1));
        assertEquals(5, spread.display().entries().size());
        assertTrue(spread.canTurn(-1));
        assertTrue(spread.next(9000, true).isEmpty());
    }

    @Test void cachedTurnsAreLocalAndRequireFreshListingBeforeOpening() {
        var cache = new AuctionPageCache();
        AuctionSpread.attach(page(3, 300, "Gem"), null, 0, cache);
        AuctionSpread.attach(page(4, 400, "Ore"), null, 1, cache);
        var spread = AuctionSpread.attach(page(1, 100, "Stone"), null, 2, cache);
        assertTrue(spread.turn(1, 3));
        assertEquals("3–4 / 5", spread.label());
        assertTrue(spread.next(900, true).isEmpty());
        var row = spread.display().entries().getFirst();
        assertNull(row.click());
        spread.select(row, 901);
        assertTrue(spread.resolveSelection().isEmpty());
        assertTrue(spread.next(902, false).isPresent());
        AuctionSpread.attach(page(2, 200, "Wood"), spread, 920, cache);
        assertTrue(spread.next(1600, false).isPresent());
        AuctionSpread.attach(page(3, 500, "Sold"), spread, 1610, cache);
        assertTrue(spread.resolveSelection().isEmpty());
        assertFalse(spread.notice().isBlank());
    }

    @Test void expiredPreviewFallsBackToLivePage() {
        var cache = new AuctionPageCache();
        AuctionSpread.attach(page(3, 300, "Gem"), null, 0, cache);
        var spread = AuctionSpread.attach(page(1, 100, "Stone"), null, 1, cache);
        assertTrue(spread.turn(1, 2));
        spread.select(spread.display().entries().getFirst(), AuctionPageCache.TTL_MS);
        assertFalse(spread.busy());
        assertTrue(spread.refresh(AuctionPageCache.TTL_MS));
        assertEquals("1 / 5", spread.label());
        assertTrue(spread.next(AuctionPageCache.TTL_MS, true).isEmpty());
    }

    @Test void takeoverCancelsPageSequenceAndDoesNotRepeatPrefetch() {
        var first = page(1, 100, "Gem");
        var spread = AuctionSpread.attach(first, null, 0);
        assertTrue(spread.next(800, true).isPresent());
        spread.select(first.entries().getFirst(), 805);
        spread.stop();
        assertTrue(spread.waiting());
        AuctionSpread.attach(page(2, 200, "Ore"), spread, 810);
        assertTrue(spread.resolveSelection().isEmpty());
        assertTrue(spread.next(1600, true).isEmpty());
        assertFalse(spread.turn(1, 1700));
        assertTrue(spread.next(1800, false).isPresent());
        spread.stop();
        AuctionSpread.attach(page(3, 300, "Stone"), spread, 1900);
        assertTrue(spread.next(3000, true).isEmpty());
    }

    @Test void unexpectedOrLatePageCannotResumeRemoteSelection() {
        for (boolean timeout : List.of(false, true)) {
            var first = page(1, 100, "Gem");
            var spread = AuctionSpread.attach(first, null, 0);
            spread.next(800, true);
            AuctionSpread.attach(page(2, 200, "Ore"), spread, 810);
            spread.select(spread.display().entries().getFirst(), 820);
            assertTrue(spread.next(1600, false).isPresent());
            assertNotNull(spread.loading());
            var response = timeout ? page(1, 300, "Gem") : page(3, 300, "Stone");
            var replacement = AuctionSpread.attach(response, spread, timeout ? 7600 : 1700);
            assertNotSame(spread, replacement);
            assertNull(replacement.loading());
            assertTrue(replacement.resolveSelection().isEmpty());
        }
    }

    @Test void stopsRequestsAfterTimeoutOrUnexpectedPage() {
        var spread = AuctionSpread.attach(page(1, 100, "Gem"), null, 0);
        spread.next(800, true);
        assertNotSame(spread, AuctionSpread.attach(page(3, 200, "Ore"), spread, 820));
        spread.next(6800, true);
        assertTrue(spread.expired());
        assertTrue(spread.next(8000, true).isEmpty());
    }
}
