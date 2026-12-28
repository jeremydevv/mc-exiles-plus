package dev.jeremydevv.exilesplus.browser;

import java.util.List;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MapWarpPricesTest {
    @Test void onlyWarpMenus() {
        assertTrue(MapWarpPrices.namedMenu("\uE158\uE156\uA991"));
        assertTrue(MapWarpPrices.namedMenu("\uA992\uAA92"));
        assertTrue(MapWarpPrices.namedMenu("\uE110\uE101\uA991\uE122"));
        assertTrue(MapWarpPrices.namedMenu("\uE201\uA992\uE121"));
        assertFalse(MapWarpPrices.namedMenu("\uA991 Shop"));
        assertFalse(MapWarpPrices.namedMenu("\uA990"));
        assertEquals(OptionalLong.of(1406), MapWarpPrices.listedPrice(
                List.of("Price: \uA45B1,406", "Distance: 281 blocks", "LEFT-CLICK TO WARP")));
        assertTrue(MapWarpPrices.navigation("Next Page", List.of("Click to view the next page"), true));
        assertFalse(MapWarpPrices.navigation("Next Page", List.of("Left-click to warp"), true));
        assertFalse(MapWarpPrices.navigation("Next Page", List.of("Click to view the next page"), false));
        assertEquals(OptionalLong.of(1406), MapWarpPrices.listedPrice(
                List.of("Price: 1,406", "Distance: 281 blocks", "Left-click to warp")));
        assertTrue(MapWarpPrices.cost(List.of("Price: 10")).isEmpty());
        assertTrue(MapWarpPrices.menu(""));
        assertTrue(MapWarpPrices.menu("\uE100\uE101"));
        assertFalse(MapWarpPrices.menu("\uE100 Shop"));
        assertTrue(MapWarpPrices.menu("§bWarps"));
        assertTrue(MapWarpPrices.menu("Warp Menu - Page 2"));
        assertFalse(MapWarpPrices.menu("Warp Shop"));
        assertFalse(MapWarpPrices.menu("Player Warps"));
    }

    @Test void matchesResourcePackRanksAndReadsTheDisplayedAmount() {
        var page = new MapWarpMenu.Listings();
        for (char letter = 'a'; letter <= 'z'; letter++) {
            int index = letter - 'a';
            String name = (char) ('\uA8F2' + index) + " ᴍɪɴᴇ";
            String key = MapWarpPrices.key(name, List.of());
            assertEquals(String.valueOf(letter), key);
            var lore = List.of("ᴘʀɪᴄᴇ:\uE114\uA45B2,050", "ᴅɪꜱᴛᴀɴᴄᴇ:\uE114410 ʙʟᴏᴄᴋꜱ",
                    "→\uE114ʟᴇꜰᴛ-ᴄʟɪᴄᴋ ᴛᴏ ᴡᴀʀᴘ");
            page.add(index, key, MapWarpPrices.listedPrice(key, lore));
            assertEquals(index, page.exact(key, 2050));
            assertEquals(-1, page.exact(key, 2049));
        }
        assertNull(MapWarpPrices.key("\uA90C ᴍɪɴᴇ", List.of()));
        assertNull(MapWarpPrices.key("\uA8F2 ᴍɪɴᴇ", List.of("Destination: B Mine")));
        assertEquals("echo", MapWarpPrices.key("\uA91E Echo Mines", List.of()));
        assertNull(MapWarpPrices.key("\uA91D Echo Mines", List.of()));
    }

    @Test void readsTheFinalGemPriceWithAnInlineFrequencyPenalty() {
        var lore = List.of("ᴘʀɪᴄᴇ:\uE114\uA45B2,728 (ꜰʀᴇǫᴜᴇɴᴄʏ ᴘᴇɴᴀʟᴛʏ 2x)",
                "ᴅɪꜱᴛᴀɴᴄᴇ:\uE114272 ʙʟᴏᴄᴋꜱ", "→\uE114ʟᴇꜰᴛ-ᴄʟɪᴄᴋ ᴛᴏ ᴡᴀʀᴘ");
        assertEquals(OptionalLong.of(2728), MapWarpPrices.listedPrice("a", lore));
        assertTrue(MapWarpPrices.cost(List.of("Frequency penalty 2x")).isEmpty());
    }

    @Test void readsTheFreeWardenfallListingWithoutADistance() {
        var lore = List.of("Return to Wardenfall.", "ᴘʀɪᴄᴇ:\uE114Free", "→\uE114ʟᴇꜰᴛ-ᴄʟɪᴄᴋ ᴛᴏ ᴡᴀʀᴘ");
        var key = MapWarpPrices.key("\uA91F ᴡᴀʀᴅᴇɴꜰᴀʟʟ", lore);
        assertEquals("spawn", key);
        assertEquals(OptionalLong.of(0), MapWarpPrices.listedPrice(key, lore));
        assertTrue(MapWarpPrices.listedPrice("a", lore).isEmpty());
        assertTrue(MapWarpPrices.listedPrice(key, lore.subList(0, 2)).isEmpty());
    }

    @Test void destinationsMustAgree() {
        assertEquals("j", MapWarpPrices.key("ᴊ ᴍɪɴᴇ", List.of()));
        for (char letter = 'a'; letter <= 'z'; letter++) {
            assertEquals(String.valueOf(letter), MapWarpPrices.key("Mine " + letter, List.of()));
        }
        assertEquals("a", MapWarpPrices.key("Waystone A", List.of()));
        assertEquals("echo", MapWarpPrices.key("Echo Mines", List.of()));
        assertEquals("delve", MapWarpPrices.key("Warp", List.of("Destination: Delve Mines")));
        assertEquals("deadlands", MapWarpPrices.key("The stone", List.of("Warp to Deadlands")));
        assertNull(MapWarpPrices.key("Mine A", List.of("Waystone B")));
        assertNull(MapWarpPrices.key("Rank A", List.of("Unlock Mine A")));
    }

    @Test void onlyExplicitUnambiguousGemPrices() {
        for (String icon : List.of("\uE123", "💎", "♦️", "\uA490")) {
            var lore = List.of("ᴘʀɪᴄᴇ: " + icon + "1,406", "Distance: 281 blocks", "LEFT-CLICK TO WARP");
            assertTrue(MapWarpPrices.listedPrice(lore).isPresent());
            assertEquals(OptionalLong.of(1406), MapWarpPrices.cost(lore));
            assertTrue(MapWarpPrices.cost(lore.subList(0, 2)).isEmpty());
        }
        assertTrue(MapWarpPrices.listedPrice(List.of("Price: 1,406", "Distance: 281 blocks", "➜ LEFT-CLICK TO WARP")).isPresent());
        assertTrue(MapWarpPrices.cost(List.of("Price: 1,406")).isEmpty());
        for (var amount : List.of("3,671", "1,002")) {
            var lines = List.of("PRICE: ♦" + amount, "DISTANCE: 200 BLOCKS", "\uA50A LEFT-CLICK TO WARP");
            assertEquals(Long.parseLong(amount.replace(",", "")), MapWarpPrices.cost(lines).orElseThrow());
        }
        assertEquals("f", MapWarpPrices.key("F MINE", List.of()));
        assertEquals("a", MapWarpPrices.key("A MINE", List.of()));
        assertTrue(MapWarpPrices.listedPrice(List.of("ᴘʀɪᴄᴇ: 1,406 Gems", "ᴅɪꜱᴛᴀɴᴄᴇ: 281 ʙʟᴏᴄᴋꜱ", "ʟᴇꜰᴛ-ᴄʟɪᴄᴋ ᴛᴏ ᴡᴀʀᴘ")).isPresent());
        assertFalse(MapWarpPrices.listedPrice(List.of("Price: 1,406 Gems", "Distance: 281 blocks")).isPresent());
        assertFalse(MapWarpPrices.listedPrice(List.of("Price: 1,406 Gems", "Left-click to warp")).isPresent());
        var modifiers = List.of("Base cost: 500 Gems", "Frequency penalty: 50%",
                "Discount: 25%", "Unlock cost: 100 Gems", "Old price: 300 Gems", "Rank: A");
        assertTrue(MapWarpPrices.cost(modifiers).isEmpty());
        assertEquals(OptionalLong.of(1250), MapWarpPrices.cost(List.of(
                "§aWarp Cost: §e1,250 Gems", "Base cost: 500 Gems", "Frequency penalty: 50%")));
        assertEquals(OptionalLong.of(0), MapWarpPrices.cost(List.of("Price: Free")));
        assertTrue(MapWarpPrices.cost(List.of("Price: Free", "Cost: 10 Gems")).isEmpty());
        for (String line : List.of("Free", "Cost: 10", "Cost: 10 Gems per block",
                "Price: 1,00 Gems", "Cost: -5 Gems", "Cost: 99999999999999999999 Gems")) {
            assertTrue(MapWarpPrices.cost(List.of(line)).isEmpty(), line);
        }
    }
}
