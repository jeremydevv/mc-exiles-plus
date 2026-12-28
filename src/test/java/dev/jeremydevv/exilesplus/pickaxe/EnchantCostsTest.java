package dev.jeremydevv.exilesplus.pickaxe;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EnchantCostsTest {
    @Test void allWikiEnchantmentsHavePrices() {
        assertEquals(61, PickaxeCatalog.enchantments().size());
        for (String name : PickaxeCatalog.enchantments()) {
            assertTrue(EnchantCosts.next(name, 1, 0) > 0, name);
        }
    }

    @Test void matchesPublishedCumulativePricesAtEveryCheckpoint() {
        // https://minebounds.com/wiki/enchanting includes the initial unlock in its totals.
        int[] levels = {1, 10, 20, 30, 50, 75, 100};
        int[][] totals = {
                {1000, 30800, 86100, 158350, 344250, 641100, 999700},
                {700, 21600, 60350, 111000, 241150, 449150, 700150},
                {400, 12300, 34500, 63450, 137900, 256700, 400150}
        };
        String[] names = {"Blast", "Fortune", "Magnetic"};
        for (int tier = 0; tier < names.length; tier++) {
            int sum = totals[tier][0];
            int level = 1;
            for (int i = 0; i < levels.length; i++) {
                while (level < levels[i]) sum += EnchantCosts.next(names[tier], level++, 0);
                assertEquals(totals[tier][i], sum);
            }
        }
    }

    @Test void compoundsMutationBeforeRoundingAndStopsAtTheCap() {
        int[] last = {15450, 20850, 28100, 37950, 51250, 69200};
        for (int rank = 0; rank < last.length; rank++) {
            assertEquals(last[rank], EnchantCosts.next("Blast", 99, rank));
            assertEquals(0, EnchantCosts.next("Blast", 100, rank));
            assertEquals(0, EnchantCosts.total("Blast", 100, rank, Long.MAX_VALUE));
        }
        assertEquals(3135800, EnchantCosts.total("Fortune", 1, 5, Long.MAX_VALUE));
    }

    @Test void onlyCountsWholeConsecutivePurchasesPerEnchantment() {
        int next = EnchantCosts.next("Fortune", 42, 2);
        int two = next + EnchantCosts.next("Fortune", 43, 2);
        assertEquals(0, EnchantCosts.total("Fortune", 42, 2, next - 1));
        assertEquals(next, EnchantCosts.total("Fortune", 42, 2, next));
        assertEquals(next, EnchantCosts.total("Fortune", 42, 2, two - 1));
        assertEquals(two, EnchantCosts.total("Fortune", 42, 2, two));
        assertEquals(new EnchantCosts.Quote(2, two), EnchantCosts.quote("Fortune", 42, 2, two + 1));
    }

    @Test void threeUpgradesUseTheirIndividualPricesRatherThanThreeTimesTheNextPrice() {
        // Blast levels 2, 3 and 4 cost 1,900, 2,400 and 2,750 shards respectively.
        assertEquals(1900, EnchantCosts.next("Blast", 1, 0));
        assertEquals(new EnchantCosts.Quote(2, 4300), EnchantCosts.quote("Blast", 1, 0, 3 * 1900));
        assertEquals(new EnchantCosts.Quote(2, 4300), EnchantCosts.quote("Blast", 1, 0, 7049));
        assertEquals(new EnchantCosts.Quote(3, 7050), EnchantCosts.quote("Blast", 1, 0, 7050));

        // Fortune at mutation rank 2 costs 12,300, 12,450 and 12,600 for levels 43–45.
        assertEquals(new EnchantCosts.Quote(2, 24750), EnchantCosts.quote("Fortune", 42, 2, 37349));
        assertEquals(new EnchantCosts.Quote(3, 37350), EnchantCosts.quote("Fortune", 42, 2, 37350));

        // Even an unlimited balance cannot buy a level above 100.
        assertEquals(new EnchantCosts.Quote(3, 82550), EnchantCosts.quote("Magnetic", 97, 5, Long.MAX_VALUE));
    }

    @Test void unknownInputsAreDistinctFromMaxOrInsufficientShards() {
        assertEquals(-1, EnchantCosts.next("Unknown", 10, 0));
        assertEquals(-1, EnchantCosts.next("Blast", 0, 0));
        assertEquals(-1, EnchantCosts.next("Blast", 101, 0));
        assertEquals(-1, EnchantCosts.next("Blast", 1, -1));
        assertEquals(-1, EnchantCosts.next("Blast", 1, 6));
        assertEquals(-1, EnchantCosts.total("Blast", 1, 0, -1));
        assertEquals(0, EnchantCosts.total("Blast", 1, 0, 0));
    }
}
