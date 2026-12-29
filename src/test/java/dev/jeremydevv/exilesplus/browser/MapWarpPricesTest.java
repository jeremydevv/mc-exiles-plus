package dev.jeremydevv.exilesplus.browser;

import java.util.List;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MapWarpPricesTest {
    private static MapWarpPrices.Glyphs glyphs(int offset) {
        return MapWarpPrices.Glyphs.read(new java.io.StringReader(tableJson(offset)));
    }

    private static String tableJson(int offset) {
        String first = ranks(0xA7C1 + offset);
        String second = ranks(0xA8F2 + offset);
        return """
                {"providers":[
                {"file":"minebounds:ranks/prison_ranks.png","chars":["%s"]},
                {"file":"minebounds:ranks/prison_ranks.png","chars":["%s"]},
                {"file":"minebounds:gui/warps/mine_warps_gui.png","chars":["%c"]},
                {"file":"minebounds:gui/warps/special_warps_gui.png","chars":["%c"]},
                {"file":"minebounds:gui/sprites/hud/locator_bar_dot/deadlands.png","chars":["%c"]},
                {"file":"minebounds:gui/sprites/hud/locator_bar_dot/delves.png","chars":["%c"]},
                {"file":"minebounds:gui/sprites/hud/locator_bar_dot/echo.png","chars":["%c"]},
                {"file":"minebounds:gui/sprites/hud/locator_bar_dot/spawn.png","chars":["%c"]}]}
                """.formatted(first, second, 0xA991 + offset, 0xA992 + offset, 0xA91C + offset,
                        0xA91D + offset, 0xA91E + offset, 0xA91F + offset);
    }

    private static String ranks(int first) {
        var result = new StringBuilder();
        for (int i = 0; i < 26; i++) result.append((char) (first + i));
        return result.toString();
    }

    @Test void onlyExplicitLockStatusBlocksAnOtherwisePricedWarp() {
        for (String text : List.of("Not locked", "Locked chests nearby", "Previously locked", "Unlock cost: 100 Gems")) {
            var lore = List.of("Price: 250 gems", "Distance: 20 blocks", "Left-click to warp", text);
            assertEquals(OptionalLong.of(250), MapWarpPrices.listedPrice("e", lore));
        }
        assertEquals(MapWarp.Status.LOCKED, MapWarpPrices.blocked(List.of("This warp is locked.")));
    }

    @Test void reloadReadsTheCurrentPackStackEvenWithTheSameManager() {
        var stack = new java.util.ArrayList<net.minecraft.server.packs.resources.Resource>();
        var type = net.minecraft.server.packs.resources.ResourceManager.class;
        var manager = type.cast(java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(),
                new Class<?>[]{type}, (proxy, method, args) -> {
                    if (method.getName().equals("getResourceStack")) return stack;
                    throw new AssertionError(method);
                }));
        var menu = new MapWarpMenu();
        menu.loadGlyphs(manager);
        assertFalse(menu.namedMenu("\uA991"));
        stack.add(resource(tableJson(0)));
        menu.loadGlyphs(manager);
        assertTrue(menu.namedMenu("\uA991"));
        menu.completeVisit();
        stack.set(0, resource(tableJson(1)));
        menu.loadGlyphs(manager);
        assertFalse(menu.namedMenu("\uA991"));
        assertTrue(menu.namedMenu("\uA993"));
        assertEquals(MapWarp.Status.UNKNOWN, menu.offer("a").status());
        stack.clear();
        menu.loadGlyphs(manager);
        assertFalse(menu.namedMenu("\uA993"));
    }

    private static net.minecraft.server.packs.resources.Resource resource(String json) {
        return new net.minecraft.server.packs.resources.Resource(null, () ->
                new java.io.ByteArrayInputStream(json.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    @Test void higherPackOverridesOnlyTheGlyphsItProvides() {
        var higher = MapWarpPrices.Glyphs.read(new java.io.StringReader("""
                {"providers":[{"file":"other:rank.png","chars":["\uA8F2"]}]}
                """));
        var merged = glyphs(0).overlay(higher);
        assertNull(merged.rank('\uA8F2'));
        assertEquals("b", merged.rank('\uA8F3'));
        assertTrue(merged.namedMenu("\uA991"));
    }

    @Test void onlyWarpMenus() {
        assertTrue(glyphs(0).namedMenu("\uE158\uE156\uA991"));
        assertTrue(glyphs(0).namedMenu("\uA992\uAA92"));
        assertTrue(glyphs(0).namedMenu("\uE110\uE101\uA991\uE122"));
        assertTrue(glyphs(0).namedMenu("\uE201\uA992\uE121"));
        assertFalse(glyphs(0).namedMenu("\uA991 Shop"));
        assertFalse(glyphs(0).namedMenu("\uA990"));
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
            String key = MapWarpPrices.key(name, List.of(), glyphs(0));
            assertEquals(String.valueOf(letter), key);
            var lore = List.of("ᴘʀɪᴄᴇ:\uE114\uA45B2,050", "ᴅɪꜱᴛᴀɴᴄᴇ:\uE114410 ʙʟᴏᴄᴋꜱ",
                    "→\uE114ʟᴇꜰᴛ-ᴄʟɪᴄᴋ ᴛᴏ ᴡᴀʀᴘ");
            page.add(index, key, MapWarpPrices.listedPrice(key, lore));
            assertEquals(index, page.exact(key, 2050));
            assertEquals(-1, page.exact(key, 2049));
        }
        assertNull(MapWarpPrices.key("\uA90C ᴍɪɴᴇ", List.of(), glyphs(0)));
        assertNull(MapWarpPrices.key("\uA8F2 ᴍɪɴᴇ", List.of("Destination: B Mine"), glyphs(0)));
        assertEquals("echo", MapWarpPrices.key("\uA91E Echo Mines", List.of(), glyphs(0)));
        assertNull(MapWarpPrices.key("\uA91D Echo Mines", List.of(), glyphs(0)));
    }

    @Test void activeAtlasBindsMineAAndBToTheirOwnSlotsEvenWhenGlyphsShift() {
        for (int offset : List.of(-1, 0, 1)) {
            var table = glyphs(offset);
            var page = new MapWarpMenu.Listings();
            assertTrue(table.namedMenu(String.valueOf((char) (0xA991 + offset))));
            assertEquals("a", table.rank((char) (0xA7C1 + offset)));
            for (int i = 0; i < 2; i++) {
                String name = (char) (0xA8F2 + offset + i) + " ᴍɪɴᴇ";
                var lore = List.of("Price: 1406 gems", "Distance: 281 blocks", "Left-click to warp");
                String key = MapWarpPrices.key(name, lore, table);
                page.add(8 + i, key, MapWarpPrices.listedPrice(key, lore));
            }
            assertEquals(8, page.exact("a", 1406));
            assertEquals(9, page.exact("b", 1406));
            assertEquals(-1, page.exact("a", 1405));
        }
        assertNull(MapWarpPrices.key("\uA8F2 ᴍɪɴᴇ", List.of()));
        assertEquals("a", MapWarpPrices.key("Mine A", List.of()));
    }

    @Test void readsTheFinalGemPriceWithAnInlineFrequencyPenalty() {
        var lore = List.of("ᴘʀɪᴄᴇ:\uE114\uA45B2,728 (ꜰʀᴇǫᴜᴇɴᴄʏ ᴘᴇɴᴀʟᴛʏ 2x)",
                "ᴅɪꜱᴛᴀɴᴄᴇ:\uE114272 ʙʟᴏᴄᴋꜱ", "→\uE114ʟᴇꜰᴛ-ᴄʟɪᴄᴋ ᴛᴏ ᴡᴀʀᴘ");
        assertEquals(OptionalLong.of(2728), MapWarpPrices.listedPrice("a", lore));
        assertTrue(MapWarpPrices.cost(List.of("Frequency penalty 2x")).isEmpty());
    }

    @Test void readsTheFreeWardenfallListingWithoutADistance() {
        var lore = List.of("Return to Wardenfall.", "ᴘʀɪᴄᴇ:\uE114Free", "→\uE114ʟᴇꜰᴛ-ᴄʟɪᴄᴋ ᴛᴏ ᴡᴀʀᴘ");
        var key = MapWarpPrices.key("\uA91F ᴡᴀʀᴅᴇɴꜰᴀʟʟ", lore, glyphs(0));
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
