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
                List.of(entry("Next Page", 10, null), entry("Previous Page", 20, null)),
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
        second.select(first.entries().get(4));
        assertTrue(second.resolveSelection().isEmpty());
        assertTrue(second.next(1600, false).isPresent());
        var fresh = page(1, 300, "Gem");
        AuctionSpread.attach(fresh, second, 1650);
        assertEquals(fresh.entries().get(4).click(), second.resolveSelection().orElseThrow());
        assertTrue(second.resolveSelection().isEmpty());
    }

    @Test void selectedDuringPrefetchIsRevalidatedAndChangedItemIsNeverOpened() {
        var first = page(1, 100, "Gem");
        var spread = AuctionSpread.attach(first, null, 0);
        spread.next(800, true);
        spread.select(first.entries().getFirst());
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
            if (i % 2 == 1) spread.turn(1);
            assertTrue(spread.next(i * 900, true).isPresent());
            AuctionSpread.attach(page(i, 100 * i, "Gem"), spread, i * 900 + 10);
        }
        assertFalse(spread.canTurn(1));
        assertEquals(5, spread.display().entries().size());
        assertTrue(spread.canTurn(-1));
        assertTrue(spread.next(9000, true).isEmpty());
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
