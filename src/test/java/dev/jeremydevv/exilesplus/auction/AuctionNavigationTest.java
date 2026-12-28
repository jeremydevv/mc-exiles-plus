package dev.jeremydevv.exilesplus.auction;

import java.util.List;
import java.util.Optional;
import net.minecraft.nbt.IntTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AuctionNavigationTest {
    private static AuctionCanvas.Entry control(String label, int id) {
        var empty = Component.empty();
        return new AuctionCanvas.Entry(empty, empty, empty, new ClickEvent.Custom(
                Identifier.fromNamespaceAndPath("paper", "click_callback"), Optional.of(IntTag.valueOf(id))),
                new HoverEvent.ShowText(Component.literal(label)));
    }

    private static AuctionCanvas board(AuctionCanvas.Entry... entries) {
        var empty = Component.empty();
        return new AuctionCanvas(List.of(), List.of(), List.of(), List.of(entries), empty, empty, empty,
                List.of(), Optional.empty());
    }

    @Test void usesClosestAdvertisedPageWithoutOvershooting() {
        var board = board(control("Next Page", 1), control("Go to page 5", 2), control("Page 9", 3));
        assertEquals(5, AuctionNavigation.link(board, 2, 7).orElseThrow().page());
        assertTrue(AuctionNavigation.link(board, 2, 1).isEmpty());
    }

    @Test void ignoresAnAmbiguousCallbackAndFallsBackToCurrentNextLink() {
        var board = board(control("Page 4", 1), control("Page 8", 1), control("Next Page", 2));
        assertEquals(2, AuctionNavigation.link(board, 1, 8).orElseThrow().page());
    }
}
