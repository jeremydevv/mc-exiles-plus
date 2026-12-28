package dev.jeremydevv.exilesplus.auction;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.server.dialog.Input;
import net.minecraft.server.dialog.input.TextInput;
import org.junit.jupiter.api.Test;

class AuctionSuggestionsTest {
    @org.junit.jupiter.api.BeforeAll
    static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static AuctionCanvas canvas(String title, String detail) {
        var listing = new AuctionCanvas.Entry(Component.literal(title), Component.literal(detail),
                Component.literal("1,250"), null, null);
        return new AuctionCanvas(List.of(), List.of(), List.of(listing), List.of(),
                Component.empty(), Component.empty(), Component.empty(), List.of(), Optional.empty());
    }

    @Test
    void cachesObservedItemAndQuantitySeparatelyFromSellerGlyphs() {
        var index = new AuctionSuggestions.Index();
        var connection = new Object();
        var components = DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE, 64).build();
        var itemType = Holder.direct(Items.DIAMOND, components);
        var listing = new AuctionCanvas.Entry(Component.literal("Diamond"), Component.literal("by Example - 1m ago"),
                Component.literal("1,250"), null, new HoverEvent.ShowItem(new ItemStackTemplate(itemType, 12, DataComponentPatch.EMPTY)));
        var page = new AuctionCanvas(List.of(), List.of(), List.of(listing), List.of(),
                Component.empty(), Component.empty(), Component.empty(), List.of(), Optional.empty());
        index.observe(connection, page);
        var item = index.suggestion(connection, "diamond");
        assertTrue(item.stack().is(Items.DIAMOND));
        assertEquals(12, item.stack().getCount());
        assertSame(item.stack(), index.suggestion(connection, "Diamond").stack());
        assertFalse(item.seller());
        var seller = index.suggestion(connection, "Example");
        assertTrue(seller.seller());
        assertTrue(seller.stack().isEmpty());
        assertNull(index.suggestion(new Object(), "Diamond"));
        assertNull(index.suggestion(connection, "Example"));
    }

    @Test
    void indexesOnlyNamesAndSellersByRecencyWithinOneConnection() {
        var index = new AuctionSuggestions.Index();
        var connection = new Object();
        index.observe(connection, canvas("Diamond Sword", "by Example - 4m ago"));
        index.observe(connection, canvas("Diamond", "by Example - 1m ago"));
        assertEquals(List.of("Diamond", "Diamond Sword"), index.matches(connection, " DIA ", 48));
        assertEquals(List.of("Example"), index.matches(connection, "ex", 48));
        assertEquals(List.of("Diamond"), index.matches(connection, "dia", 7));
        assertEquals(List.of(), index.matches(connection, "1,", 48));
        assertEquals(List.of(), index.matches(connection, "Example", 48));
        assertEquals(List.of(), index.matches(new Object(), "dia", 48));
        assertEquals(List.of(), index.matches(connection, "dia", 48));
        index.observe(connection, canvas("Diamond", ""));
        assertEquals(List.of(), index.matches(null, "dia", 48));
    }

    @Test
    void excludesLayoutGlyphsAndHandlesSellerSeparators() {
        var index = new AuctionSuggestions.Index();
        var connection = new Object();
        index.observe(connection, canvas("\ue001\ue002", "by \ue0ffExample - 4m ago"));
        assertEquals(List.of("Example"), index.matches(connection, "", 48));
        index.observe(connection, canvas("Sword", ""));
        assertEquals(List.of("Sword", "Example"), index.matches(connection, "", 48));
    }

    @Test
    void capsCacheAndDeduplicatesCaseInsensitively() {
        var index = new AuctionSuggestions.Index();
        var connection = new Object();
        index.observe(connection, canvas("Oldest", ""));
        for (int i = 0; i < AuctionSuggestions.LIMIT; i++) {
            index.observe(connection, canvas("Item " + i, ""));
        }
        assertEquals(List.of(), index.matches(connection, "old", 48));
        index.observe(connection, canvas("ITEM 1", ""));
        assertEquals(List.of("ITEM 1", "Item 255", "Item 254", "Item 253", "Item 252"), index.matches(connection, "item", 48));
    }

    @Test
    void ranksPrefixesBeforeRecentSubstringsAndLimitsResults() {
        var index = new AuctionSuggestions.Index();
        var connection = new Object();
        index.observe(connection, canvas("Sword", ""));
        index.observe(connection, canvas("Swordfish", ""));
        index.observe(connection, canvas("Golden Sword", ""));
        index.observe(connection, canvas("Silver Sword", ""));
        index.observe(connection, canvas("Wooden Sword", ""));
        index.observe(connection, canvas("Iron Sword", ""));
        assertEquals(List.of("Swordfish", "Sword", "Iron Sword", "Wooden Sword", "Silver Sword"),
                index.matches(connection, "swo", 32));
        assertEquals(List.of("Swordfish", "Iron Sword", "Wooden Sword", "Silver Sword", "Golden Sword"),
                index.matches(connection, "sword", 32));
        assertEquals(List.of("Swordfish", "Sword"), index.matches(connection, "ord", 9));
    }

    @Test
    void distinguishesSearchFromPricingFields() {
        assertTrue(searchField("query", ""));
        assertTrue(searchField("input", "Search for an item"));
        assertTrue(searchField("seller_name", "Seller"));
        assertFalse(searchField("price", "Search"));
        assertFalse(searchField("amount", "Amount"));
        assertFalse(searchField("listing", "Price per item"));
        assertFalse(searchField("notes", "Description"));
    }

    @Test
    void dropdownUsesScreenCoordinatesAndExactRowBoundaries() {
        var popup = AuctionSuggestions.Popup.bounds(50, 64, 120, 14, 320, 240, 5);
        assertEquals(79, popup.top());
        assertEquals(0, popup.row(50, 79));
        assertEquals(1, popup.row(169.9, 95));
        assertEquals(-1, popup.row(170, 80));
        assertEquals(-1, popup.row(51, 159));
    }

    @Test
    void dropdownFlipsAboveWhenNearBottomAndClampsHorizontalEdges() {
        var popup = AuctionSuggestions.Popup.bounds(230, 168, 120, 20, 320, 200, 4);
        assertEquals(198, popup.left());
        assertEquals(103, popup.top());
        assertEquals(3, popup.row(215, 166));
        assertEquals(-1, popup.row(215, 167));
        assertNull(AuctionSuggestions.Popup.bounds(30, -1, 100, 20, 320, 240, 4));
        assertNull(AuctionSuggestions.Popup.bounds(30, 10, 100, 20, 320, 35, 4));
    }

    @Test
    void dismissingAPartialQuerySurvivesLiveResultsAndEndsOnEditOrRefocus() {
        var popup = new AuctionSuggestions.Popup();
        assertTrue(popup.permits("dia"));
        popup.dismiss("dia");
        var replacement = new AuctionSuggestions.Popup();
        replacement.inheritDismissal(popup);
        assertFalse(replacement.permits("dia"));
        assertTrue(replacement.permits("diam"));
        assertTrue(replacement.permits("dia"));
        replacement.dismiss("dia");
        replacement.reopen();
        assertTrue(replacement.permits("dia"));
        assertFalse(replacement.permits(""));
    }

    @Test
    void bothEnterKeysDismissWhileTabKeepsItsSelectionBehavior() {
        assertTrue(AuctionSuggestions.Popup.dismissKey(com.mojang.blaze3d.platform.InputConstants.KEY_RETURN));
        assertTrue(AuctionSuggestions.Popup.dismissKey(com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER));
        assertTrue(AuctionSuggestions.Popup.dismissKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE));
        assertFalse(AuctionSuggestions.Popup.dismissKey(com.mojang.blaze3d.platform.InputConstants.KEY_TAB));
    }

    private static boolean searchField(String key, String label) {
        var text = new TextInput(180, Component.literal(label), true, "", 48, Optional.empty());
        return AuctionSuggestions.searchField(new Input(key, text), text);
    }
}
