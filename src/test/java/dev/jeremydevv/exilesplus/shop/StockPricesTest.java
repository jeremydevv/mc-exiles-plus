package dev.jeremydevv.exilesplus.shop;

import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StockPricesTest {
    @AfterEach void reset() {
        StockPrices.clear();
    }

    @Test void matchesWholeBlockNamesAndKeepsOreSeparate() {
        assertEquals("Block of Diamond", StockPrices.canonical("§bᴅɪᴀᴍᴏɴᴅ ʙʟᴏᴄᴋ"));
        assertEquals("Block of Raw Gold", StockPrices.canonical("Raw Gold Block"));
        assertEquals("Block of Lapis Lazuli", StockPrices.canonical("Lapis Block"));
        assertEquals(59, StockPrices.lookup("Diamond Ore").gems());
        assertEquals(89, StockPrices.lookup("Block of Diamond").gems());
        assertEquals(307, StockPrices.lookup("Netherite Block").gems());
        assertNull(StockPrices.lookup("Diamond"));
        assertNull(StockPrices.lookup("64 Diamond Blocks"));
        assertNull(StockPrices.lookup("Diamond Block Shop"));
    }

    @Test void usesFreshStockRowsUntilExpiryOrDisconnect() {
        StockPrices.observe("ꜱᴛᴏᴄᴋ ᴍᴀʀᴋᴇᴛ", List.of(
                "Block of Diamond: \uA45B78 [↑3]", "Diamond Ore - 47 gems [↓3]"), 0);
        var live = StockPrices.lookup("Diamond Block", TimeUnit.SECONDS.toNanos(59));
        assertEquals(new StockPrices.Reference(78, "/stonks"), live);
        assertEquals("/stonks", live.label());
        assertEquals(47, StockPrices.lookup("Diamond Ore", 0).gems());
        var expired = StockPrices.lookup("Diamond Block", TimeUnit.SECONDS.toNanos(60));
        assertEquals(new StockPrices.Reference(89, "Wiki high"), expired);
        assertEquals("Wiki high", expired.label());
        StockPrices.clear();
        assertEquals(expired, StockPrices.lookup("Diamond Block", 0));
    }

    @Test void rejectsShopPricesAmbiguousRowsAndConflictingQuotes() {
        StockPrices.observe("Chest Shops", List.of("Diamond Block: 75"));
        assertFalse(StockPrices.lookup("Diamond Block").live());
        StockPrices.observe("Stonks", List.of("Diamond Block: 90", "Diamond Block: 75 each",
                "Diamond Block: 75 / 64", "Diamond Block: 60", "Diamond Block: 75.5"));
        assertFalse(StockPrices.lookup("Diamond Block").live());
        StockPrices.observe("/stonks", List.of("Diamond Block: 75", "Block of Diamond: 76"));
        assertFalse(StockPrices.lookup("Diamond Block").live());
    }
    @Test void recognizesOnlyStoreRanksWithAccess() {
        assertTrue(StockPrices.eligible("\uA7DB"));
        assertTrue(StockPrices.eligible("\uA8F0"));
        assertTrue(StockPrices.eligible("[ᴄʀᴜꜱᴀᴅᴇʀ]"));
        assertFalse(StockPrices.eligible("\uA7DA"));
        assertFalse(StockPrices.eligible("Scout"));
        assertFalse(StockPrices.eligible("\uA8F1"));
        assertFalse(StockPrices.eligible(null));
    }

    @Test void usesBoardHeadingAndBlockSprites() {
        StockPrices.observeBoard(List.of("\uA92A", "\uA41B \uA45B74 [↓1]"), 0);
        assertEquals(new StockPrices.Reference(74, "Mine board"), StockPrices.lookup("Diamond Block", 0));
        StockPrices.observeBoard(List.of("\uA92A", "\uA41A \uA45B75"), 1);
        assertEquals(74, StockPrices.lookup("Diamond Block", 1).gems());
        StockPrices.observeBoard(List.of("Diamond Block: 77"), 2);
        assertEquals(74, StockPrices.lookup("Diamond Block", 2).gems());
        StockPrices.observeBoard(List.of("Stock Market", "Diamond Ore", "\uA45B48"), 3);
        assertEquals(48, StockPrices.lookup("Diamond Ore", 3).gems());
    }
    @Test void noInventedWikiFallbackForCarnelian() {
        assertNull(StockPrices.lookup("Carnelian"));
        StockPrices.observe("Stock Market", List.of("Carnelian 183 ↑ 18"));
        assertEquals(183, StockPrices.lookup("Carnelian").gems());
    }

    @Test void readsPairedDialogColumnsAndIgnoresShiftGlyphs() {
        StockPrices.observe("\uE116\uA466 Stock Market", List.of(
                "\uA41B Diamond Block\uE118\uE116\uE114\uA45B84 ↑ 9\uE115\uE113"
                        + "\uA438 Diamond Ore\uE118\uE117\uA45B48 ↓ 2",
                "Andesite 2 - 0 Basalt 3 ↓ 1"));
        assertEquals(84, StockPrices.lookup("Diamond Block").gems());
        assertEquals(48, StockPrices.lookup("Diamond Ore").gems());
        assertEquals(2, StockPrices.lookup("Andesite").gems());
        assertEquals(3, StockPrices.lookup("Basalt").gems());
    }
}
