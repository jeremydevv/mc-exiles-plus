package dev.jeremydevv.exilesplus.opening;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class OpeningCardsTest {
    @Test void quantityDistinguishesMapTiersAndAnAmbiguousDropStaysNeutral() {
        var pool = OpeningCatalog.find("Weathered Treasure Map");
        assertEquals("Common", OpeningCards.uniqueTier(pool, "pet kibble", 8, null));
        assertEquals("Uncommon", OpeningCards.uniqueTier(pool, "", 12, "pet_kibble"));
        assertEquals("", OpeningCards.uniqueTier(pool, "card pack", 1, null));
    }

    @Test void aCardModelCanIdentifyTheTierWhenTheNameIsShared() {
        var pool = OpeningCatalog.find("Rare Card Pack");
        assertEquals("", OpeningCards.uniqueTier(pool, "alex card", 1, null));
        assertEquals("Rare", OpeningCards.uniqueTier(pool, "", 1, "setone_rare_alex"));
        assertEquals("Common", OpeningCards.uniqueTier(OpeningCatalog.find("Luxury Treasure Map"),
                "stock bomb", 1, "stock_bomb"));
    }
}
