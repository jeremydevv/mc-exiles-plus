package dev.jeremydevv.exilesplus.counters;

import java.util.List;
import org.junit.jupiter.api.Test;
import static dev.jeremydevv.exilesplus.counters.ObjectiveItem.*;
import static org.junit.jupiter.api.Assertions.*;

class ObjectiveProgressTest {
    @Test void recoversPartialObjectiveDataWithoutInventingProgress() {
        assertEquals("Standard  250/1,000 · 25%", ObjectiveProgress.read(STANDARD,
                List.of("250\ue119\ue1011,000")));
        assertEquals("Scholar  1,200 blocks left", ObjectiveProgress.read(SCHOLAR,
                List.of("Blocks remaining: 1,200")));
        assertEquals("Weathered  50/100 · 50%", ObjectiveProgress.read(WEATHERED,
                List.of("Mine 100 blocks", "Remaining blocks: 50")));
        assertNull(ObjectiveProgress.read(WEATHERED, List.of("250 1,000")));
        assertNull(ObjectiveProgress.read(WEATHERED, List.of("Rewards", "250\ue1191,000")));
        assertNull(ObjectiveProgress.read(STONECUTTER, List.of("Click to sign", "250\ue1191,000")));
        assertNull(ObjectiveProgress.read(SCHOLAR, List.of("500\ue119100")));
    }
    @Test void matchesPackModelsAndItemNames() {
        assertEquals(SCHOLAR, ObjectiveItem.identify("nexo:scholars_mining_contract", ""));
        assertEquals(WEATHERED, ObjectiveItem.identify("", "§eWeathered Treasure Map"));
        assertEquals(JEWELLER, ObjectiveItem.identify("", "Jeweller’s Mining Contract"));
        assertNull(ObjectiveItem.identify("nexo:map_chisel", "Map Chisel"));
    }

    @Test void exactCountsCanGoUpDownOrChangeTarget() {
        assertEquals("Weathered  640/1,280 · 50%", ObjectiveProgress.read(WEATHERED, List.of("Blocks: 640 / 1,280")));
        assertEquals("Weathered  0/1,550 · 0%", ObjectiveProgress.read(WEATHERED, List.of("0 / 1,550 blocks")));
        assertEquals("Scholar  2,310/2,310 · 100%", ObjectiveProgress.read(SCHOLAR, List.of("2,310 / 2,310")));
        assertEquals("Elder · Andesite  11,999/12,000 · 99.9%", ObjectiveProgress.read(ELDER, List.of("Mine 12,000 Andesite", "Progress: 11,999")));
        assertEquals("Jeweller  333/1,500 · 22.2%", ObjectiveProgress.read(JEWELLER, List.of("Mine 1,500 blocks", "1,167 blocks remaining")));
    }

    @Test void readsTheElderMaterialAcrossObjectiveFormatsAndStopsAtRewards() {
        // Observed layout of a carried Elder map; counts here are synthetic.
        assertEquals("Elder · Coal Ore  0/1,500 · 0%", ObjectiveProgress.read(ELDER, List.of(
                "Treasure map and claim your rewards!", "Mine Coal Ore\ue1190%", "ꥭ", "0\ue1191,500",
                "Common  Uncommon  Rare  Ultra Rare", "Medium Shard Bag (1/5)")));
        assertEquals("Elder · Lapis Lazuli Ore  125/500 · 25%", ObjectiveProgress.read(ELDER, List.of(
                "Mine Lapis Lazuli Ore\ue11925%", "\ue101", "125\ue119500", "Rewards", "Gold Ore")));
        assertEquals("Elder · Block of Raw Gold  50%", ObjectiveProgress.read(ELDER,
                List.of("Block of Raw Gold\ue11950%")));
        assertEquals("Elder · Coal Ore  Ready to claim", ObjectiveProgress.read(ELDER,
                List.of("Target Block: §3Coal Ore", "Ready to claim", "Rare rewards", "Iron Ore")));
        assertEquals("Elder · End Stone  0/100 · 0%", ObjectiveProgress.read(ELDER,
                List.of("Mine Blocks\ue1190%", "0\ue119100", "Block Type: End Stone", "Rewards", "Gold Ore")));
        assertEquals("Elder  45%", ObjectiveProgress.read(ELDER,
                List.of("Mine Blocks: 45%", "Rewards", "Mine Diamond Ore: 50%", "50 / 100")));
        assertEquals("Standard  45%", ObjectiveProgress.read(STANDARD,
                List.of("Mine Blocks: 45%", "Target Block: Andesite")));
    }

    @Test void readsLiveMapColumnsUnderThePercentageAndIgnoresRewardInventory() {
        assertEquals("Luxury  12,468/14,118 · 88.3%", ObjectiveProgress.read(LUXURY, List.of(
                "Mine Blocks\ue119\ue115\ue11288%", "\ue101",
                "12,468\ue119\ue116\ue115\ue11214,118", "Rewards", "3 Shard Bombs (4/5)")));
        assertEquals("Weathered  0/1,002 · 0%", ObjectiveProgress.read(WEATHERED, List.of(
                "Mine Blocks\ue119\ue1150%", "\ue101", "0\ue119\ue117\ue116\ue115\ue1121,002")));
        assertEquals("Scholar  764/2,500 · 30.5%", ObjectiveProgress.read(SCHOLAR, List.of(
                "Mining progress: 30%", "764\ue119\ue116\ue1122,500", "Right Click to Claim When Full")));
        assertEquals("Standard  25%", ObjectiveProgress.read(STANDARD, List.of(
                "Mine Blocks: 25%", "Rewards", "1/4", "2/4")));
    }

    @Test void percentagesAndRewardsDontManufactureCounts() {
        assertEquals("Standard  12.5% of 2,500", ObjectiveProgress.read(STANDARD,
                List.of("Mine 2,500 blocks", "Progress: 12.5 %", "5% bonus reward")));
        assertNull(ObjectiveProgress.read(STONECUTTER, List.of("16,500 Shards", "Right Click to Sign", "0 / 2,500 Blocks")));
        assertNull(ObjectiveProgress.read(SCHOLAR, List.of("3/5 rare rewards", "12,500 XP", "Uncommon: 50%")));
        assertNull(ObjectiveProgress.read(WEATHERED, List.of("2/0", "2.5/100 blocks", "Cards: 1/10")));
        assertNull(ObjectiveProgress.read(WEATHERED, List.of("Right-click to claim when complete")));
    }
}
