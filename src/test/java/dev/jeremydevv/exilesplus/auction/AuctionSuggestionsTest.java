package dev.jeremydevv.exilesplus.auction;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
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

    private static boolean searchField(String key, String label) {
        var text = new TextInput(180, Component.literal(label), true, "", 48, Optional.empty());
        return AuctionSuggestions.searchField(new Input(key, text), text);
    }
}
