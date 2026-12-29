package dev.jeremydevv.exilesplus.shop;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChestShopContainerTest {
    @Test void recognizesChestShopOnly() {
        assertTrue(ChestShopContainer.shop("§fChest Shop"));
        assertTrue(ChestShopContainer.shop("\ua987"));
        assertFalse(ChestShopContainer.shop("Chest Shop Search"));
        assertFalse(ChestShopContainer.shop("Shop"));
    }

    @Test void identifiesCheckoutEvenWithUnreadablePrice() {
        assertTrue(ChestShopContainer.checkout(List.of("Buy", "Cost: ???"), List.of()));
        assertTrue(ChestShopContainer.checkout(List.of("Confirm Purchase"), List.of()));
        assertTrue(ChestShopContainer.checkout(List.of("Buy"), List.of("Total: 10 gems")));
        assertTrue(ChestShopContainer.checkout(List.of("Buy 64 blocks"), List.of("Sell")));
        assertTrue(ChestShopContainer.checkout(List.of("Buy 64 blocks for 1,280 gems"), List.of()));
        assertTrue(ChestShopContainer.checkout(List.of("Buy", "\ua45b120"), List.of()));
    }

    @Test void ignoresBrowsingSalesAndManagement() {
        var price = List.of("Price: 10 gems");
        assertFalse(ChestShopContainer.checkout(List.of("Buy"), List.of("Sell", "Price: 10 gems")));
        assertFalse(ChestShopContainer.checkout(List.of("Buy", "Search for shops"), price));
        assertFalse(ChestShopContainer.checkout(List.of("Buy"), List.of("Search", "Price: 10 gems")));
        assertFalse(ChestShopContainer.checkout(List.of("Sell"), price));
        assertFalse(ChestShopContainer.checkout(List.of("Set buy price"), price));
        assertFalse(ChestShopContainer.checkout(List.of("Buy"), List.of("Manage shop", "Price: 10 gems")));
        assertFalse(ChestShopContainer.checkout(List.of("Buy"), List.of()));
    }
}
