package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.guide.PoiFacts.Info;
import dev.jeremydevv.exilesplus.guide.PoiFacts.Row;
import dev.jeremydevv.exilesplus.guide.PoiSearch.Kind;
import dev.jeremydevv.exilesplus.poi.PoiCatalog;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PoiSearchTest {
    final WikiPoi mine = new WikiPoi("waystone:k", "Kindled Roots", "mines", "k", 12, 65, 0, "Mine K", "");
    final WikiPoi first = new WikiPoi("camp:1", "Crystal Elk", "safe", "camp-safe", 20, 65, 0, "Safe Camp", "");
    final WikiPoi second = new WikiPoi("camp:2", "Crystal Elk", "safe", "camp-safe", 5, 65, 0, "Safe Camp", "");
    final WikiPoi vendor = new WikiPoi("shop:a", "Sawyer", "npc", "npc-buy", 0, 65, 0, "Shop", "Furnisher");
    final WikiPoi flight = new WikiPoi("flight:k", "K · Kindled Roots", "flight", "flight", 12, 65, 0, "Flight Point", "");
    final PoiCatalog catalog = new PoiCatalog(List.of(mine, first, second, vendor, flight));
    final Info elk = new Info(List.of(new Row("3× Crystal Elk", "Lv 17")), "Possible drops", "Rarity",
            List.of(new Row("Ivory Horn", "Rare"), new Row("Ivory Horn", "Rare")));
    final PoiSearch index = new PoiSearch(catalog, Map.of(
            mine.id(), new Info(List.of(), "Blocks", "", List.of(new Row("Diamond Ore", ""), new Row("Coal Block", ""))),
            vendor.id(), new Info(List.of(), "Offers", "", List.of(new Row("Diamond Ore", ""), new Row("Iron Axe", ""))),
            flight.id(), new Info(List.of(), "Flights to", "", List.of(new Row("K · Kindled Roots", "")))),
            Map.of(first.id(), elk, second.id(), elk));

    List<WikiPoi> points(String input) {
        return index.search(input, null, null).sorted(Comparator.comparingDouble(WikiPoi::x));
    }

    @Test void everyMineLetterWorksInEitherOrderEvenWhileTyping() {
        var mines = new ArrayList<WikiPoi>();
        for (char c = 'a'; c <= 'z'; c++) mines.add(new WikiPoi("waystone:" + c, "Location " + c,
                "mines", "" + c, c, 0, 0, "Mine " + Character.toUpperCase(c), ""));
        var all = new PoiSearch(new PoiCatalog(mines), Map.of(), Map.of());
        for (var p : mines) {
            String letter = p.icon();
            for (String q : List.of(letter, letter + " mine", "MiNe  " + letter, letter + "-mine", letter + "mine",
                    letter + " mi", letter + " m", letter + " mien", letter + " mines", "mine_" + letter)) {
                var match = all.search(q, null, null);
                assertEquals(List.of(p), match.sorted(Comparator.comparing(WikiPoi::name)), q);
                assertEquals(p.type(), match.top().completion());
            }
        }
        for (String query : List.of("mine", "mines", "min", "mi"))
            assertEquals(26, all.search(query, null, null).sorted(Comparator.comparing(WikiPoi::name)).size());
    }

    @Test void exactDestinationsTakePrecedenceOverRelatedFlights() {
        assertEquals(List.of(mine), points("k mine"));
        assertEquals(List.of(mine), points("kindled roots"));
        assertEquals(List.of(flight), points("flight to kindled"));
        assertTrue(points("item: flight").isEmpty());
        assertEquals(List.of(vendor), points("furnisher - saWyer"));
        assertEquals(List.of(vendor), points("sawer"));
        assertEquals(List.of(vendor), points("sawyer furni"));
        assertEquals(List.of(vendor), points("#npc"));
        assertTrue(points("#shop").isEmpty());
    }

    @Test void campAndMobShareOneSuggestionAndRetainEveryDistinctLocation() {
        for (String query : List.of("crystal elk", "crytal elk", "elks crystal", "elk crys", "crystla elk", "CRYSTÁL-ELK")) {
            var results = index.search(query, null, null);
            assertEquals(1, results.choices.size(), query);
            assertEquals(Kind.MOB, results.top().kind());
            assertEquals("Crystal Elk", results.top().name());
            assertEquals(2, results.top().count());
            assertEquals(List.of(second, first), points(query));
        }
        assertEquals(Kind.POI, index.search("poi: elk", null, null).top().kind());
        assertTrue(index.search("mob: elk", "mines", null).choices.isEmpty());
        assertEquals(List.of(second, first), points("item: horn"));
        assertEquals("Ivory Horn", index.search("drop: horn", null, null).term(first));
    }

    @Test void typeAndExplicitChoiceDisambiguateAnItemSoldAndMinedUnderTheSameName() {
        var mixed = index.search("diamond", null, null);
        assertEquals(2, mixed.choices.size());
        assertEquals(Kind.BLOCK, mixed.match(mine).kind());
        assertEquals(Kind.ITEM, mixed.match(vendor).kind());
        assertEquals(List.of(mine), points("block: diamond"));
        assertEquals(List.of(vendor), points("items: diamond ore"));
        assertEquals(List.of(mine), points("block of coal"));
        assertEquals(List.of(mine), index.search("Diamond Ore", null, mixed.match(mine).key()).top().points());
        assertEquals(List.of(vendor), index.search("Diamond Ore", null, mixed.match(vendor).key()).top().points());
        assertNull(index.search("Diamond Ore", "npc", mixed.match(mine).key()).top());
        assertNull(index.search("Diamond Ore", null, new PoiSearch.Key(Kind.MOB, "Deleted", "")).top());
    }

    @Test void workToolsDyesAndBuildingBlocksUseTheShopTableAndKeepTheirSource() {
        var stock = new Info(List.of(), "Furnisher", "Stock · Gems", List.of(
                new Row("Iron Shovel", "", -1, "Building Tools"),
                new Row("Pink Dye", "", -1, "Dyeable Blocks & Dyes"),
                new Row("Stone Bricks", "", -1, "Cut Stones")));
        var shop = new PoiSearch(catalog, Map.of(vendor.id(), stock), Map.of());
        assertEquals(Kind.BLOCK, shop.search("bricks", null, null).top().kind());
        assertEquals("Stone Bricks", shop.search("block: cut stones", null, null).term(vendor));
        assertEquals("Iron Shovel", shop.search("item: building tools", null, null).term(vendor));
        assertEquals("Pink Dye", shop.search("item: pink dye", null, null).term(vendor));
        assertNull(shop.search("block: iron shovel", null, null).top());
        assertNull(shop.search("item: stone bricks", null, null).top());
    }

    @Test void handlesEmptyAndUnrelatedQueriesAndReplacesTheIndexOnCatalogRefresh() {
        for (String input : List.of("", "    ", "??", "nothing here", "z".repeat(192)))
            assertTrue(points(input).isEmpty());
        assertEquals(2, index.search("block:", null, null).choices.size());
        assertEquals(3, index.search("item:", null, null).choices.size());
        assertNotNull(PoiSearch.find(catalog, "mine k", null, null).top());
        assertNull(PoiSearch.find(PoiCatalog.EMPTY, "mine k", null, null).top());
    }

    @Test void selectionScrollsWithinVisibleSlotsInEitherDirectionAndAfterResize() {
        var cursor = new PoiAutocomplete.Cursor();
        cursor.move(-1, 8, 3);
        assertEquals(7, cursor.index);
        assertEquals(5, cursor.start);
        cursor.move(1, 8, 3);
        assertEquals(0, cursor.index);
        assertEquals(0, cursor.start);
        cursor.move(4, 8, 3);
        assertEquals(2, cursor.start);
        cursor.move(0, 2, 1);
        assertEquals(0, cursor.index);
        assertEquals(0, cursor.start);
        cursor.move(-1, 0, 1);
        assertEquals(0, cursor.index);
    }
}
