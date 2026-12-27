package dev.jeremydevv.exilesplus.opening;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OpeningCatalogTest {
    @Test
    void sourceModelsOnlyResolveVerifiedHeldItems() {
        assertEquals("Elder Treasure Map", OpeningCatalog.sourceByModel("elder_treasure_map"));
        assertEquals("Scholar's Mining Contract", OpeningCatalog.sourceByModel("scholars_mining_contract"));
        assertEquals("Bag of Gems", OpeningCatalog.sourceByModel("gem_bag_giant"));
        assertEquals("Ultra Rare Card Pack", OpeningCatalog.sourceByModel("set_one_ultra_rare_pack"));
        assertNull(OpeningCatalog.sourceByModel("setone_rare_alex"));
        assertNull(OpeningCatalog.sourceByModel("delve_treasure"));
        assertNull(OpeningCatalog.sourceByModel("millennium_trove"));
        assertNull(OpeningCatalog.sourceByModel(null));
    }

    @Test
    void mapTiersKeepRepeatedRewardsAndBombBoosters() {
        var weathered = OpeningCatalog.find(" weathered treasure map ");
        assertEquals(12, weathered.size());
        assertEquals(2, weathered.stream().filter(r -> r.name().equals("Card Pack")).count());
        assertTrue(OpeningCatalog.find("Luxury Treasure Map").stream().anyMatch(r -> r.name().equals("Stock Bomb +")));
        assertTrue(OpeningCatalog.find("Elder Treasure Map").stream().anyMatch(r -> r.name().equals("Stock Bomb ++")));
        assertEquals(23, OpeningCatalog.find("Deadlands Treasure Map").size());
    }

    @Test
    void cardPacksHaveSeparateGuaranteedPools() {
        var cards = OpeningCatalog.find("Card Pack");
        assertEquals(67, cards.stream().distinct().count());
        assertEquals(21, OpeningCatalog.guaranteedBonus("Rare Card Pack").size());
        var bonus = OpeningCatalog.guaranteedBonus("Ultra Rare Card Pack");
        assertEquals(4, bonus.size());
        assertTrue(bonus.stream().allMatch(r -> r.rarity().equals("Ultra Rare")));
        assertTrue(OpeningCatalog.guaranteedBonus("Card Pack").isEmpty());
    }

    @Test
    void currencyRangesAndMerchantExclusions() {
        var gems = OpeningCatalog.find("Bag of Gems").getFirst();
        assertEquals(25_000, gems.quantity());
        assertEquals(300_000, gems.maximum());
        assertEquals(453_000, OpeningCatalog.find("Giant Bag of Shards").getFirst().maximum());
        assertEquals(36, OpeningCatalog.find("Assorted Fruits").size());
        assertEquals(8, OpeningCatalog.find("Explosive Materials Bundle").size());
        assertNull(OpeningCatalog.canonicalName("Delve Treasure"));
        assertNull(OpeningCatalog.canonicalName("Ancient Bell"));
        assertTrue(OpeningCatalog.find(null).isEmpty());
    }

    @Test
    void modelsUseCardRarityAndIgnoreBombBoosters() {
        var cards = OpeningCatalog.find("Card Pack");
        assertEquals(67, cards.stream().map(OpeningCatalog::model).distinct().count());
        assertEquals("setone_rare_alex", model("Rare Card Pack", "Alex Card", "Rare"));
        assertEquals("setone_ur_ender_dragon", model("Ultra Rare Card Pack", "Ender Dragon Card", "Ultra Rare"));
        assertEquals("stock_bomb", model("Elder Treasure Map", "Stock Bomb ++", "Uncommon"));
        assertEquals("pets_egg_lavagolem", model("Elder Treasure Map", "Lava Golem Egg", "Ultra Rare"));
        assertEquals("fruit_golden_cherry", model("Assorted Fruits", "Golden Cherries", "Uncommon"));
        assertEquals("shard_bag_small", model("Standard Treasure Map", "Small Bag of Shards", "Uncommon"));
        assertNull(model("Elder Treasure Map", "Ender Trident", "Ultra Rare"));
    }

    private static String model(String title, String name, String rarity) {
        var reward = OpeningCatalog.find(title).stream()
                .filter(item -> item.name().equals(name) && item.rarity().equals(rarity))
                .findFirst().orElseThrow();
        return OpeningCatalog.model(reward);
    }
}
