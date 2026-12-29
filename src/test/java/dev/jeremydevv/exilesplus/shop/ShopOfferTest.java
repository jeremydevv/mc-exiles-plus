package dev.jeremydevv.exilesplus.shop;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ShopOfferTest {
    @Test void comparesUnitPriceAndHandlesFormattedGems() {
        var overpriced = ShopOffer.read(List.of("Buy", "Buy price: 100k"), List.of("Block of Diamond"));
        assertEquals(new ShopOffer("Block of Diamond", 100_000), overpriced);
        assertTrue(overpriced.warning().contains("100,000"));
        assertTrue(overpriced.warning().contains("89"));
        assertEquals(100000, ShopOffer.read(List.of("Buy 1"), List.of("Diamond Block", "Price: 100,000 gems")).each());
        var stack = ShopOffer.read(List.of("Buy 64 blocks for 5,120 gems"), List.of("Diamond Block"));
        assertEquals(80, stack.each());
        assertNull(stack.warning());
        assertEquals(80, ShopOffer.read(List.of("Buy"), List.of("Item: Diamond Block", "Total: ꑛ5,120", "Amount: 64")).each());
    }

    @Test void checksThresholdAndRejectsAmbiguousQuotes() {
        assertNull(new ShopOffer("Block of Diamond", 266).warning());
        assertNotNull(new ShopOffer("Block of Diamond", 267).warning());
        for (var fields : List.of(List.of("Total: 100,000"), List.of("Sell price: 50"), List.of("Balance: 100,000"),
                List.of("Qty: 0", "Total: 500"), List.of("Each: 1.1"), List.of("Unit price: 20", "Qty: 2", "Total: 500"),
                List.of("Cost: 5000", "Amount: 3"), List.of("Each: -7"), List.of("Price each: 40", "Diamond Ore"))) {
            assertNull(ShopOffer.read(fields, List.of("Diamond Block")), fields.toString());
        }
    }

    @Test void separatesDirectoryActionsAndBuySideOfTwoWayShop() {
        assertFalse(ShopCheckout.buy(List.of("ʙᴜʏ", "Find shops selling an item.", "→ ʟᴇꜰᴛ-ᴄʟɪᴄᴋ ᴛᴏ ᴠɪᴇᴡ"), List.of("Diamond Block")));
        assertFalse(ShopCheckout.buy(List.of("Sell", "Left-click to sell"), List.of("Buy price: 100k")));
        assertTrue(ShopCheckout.buy(List.of("ʙᴜʏ"), List.of("Sell", "Buy price: 100k", "Choose your amount")));
        assertTrue(ShopCheckout.buy(List.of("Diamond Block", "→ Left-click to buy"), List.of("Sell price: 70")));
    }
}
