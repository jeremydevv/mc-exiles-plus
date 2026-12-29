package dev.jeremydevv.exilesplus.items;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ItemCatalogTest {
    @Test void indexesEveryWikiItemAndMineBlock() {
        var entries = ItemCatalog.all();
        assertEquals(941, entries.size());
        assertEquals(entries.size(), entries.stream().map(ItemCatalog.Entry::id).distinct().count());
        assertEquals(41, entries.stream().filter(entry -> entry.category().equals("Mine Block")).count());
        assertEquals(228, entries.stream().mapToInt(entry -> entry.recipes().size()).sum());
        for (var entry : entries) {
            assertSame(entry, ItemCatalog.find(entry.id()));
            assertTrue(entry.wikiUrl().startsWith("https://minebounds.com/wiki/"));
            assertFalse(entry.sources().isEmpty() && entry.mines().isEmpty() && entry.recipes().isEmpty());
            for (var treasure : entry.treasure()) {
                assertEquals(treasure.id(), ItemCatalog.find(treasure.id()).id());
            }
            for (var paragraph : List.of(entry.does(), entry.get(), entry.otherSources())) {
                for (var span : paragraph) {
                    if (span.path().startsWith("/wiki/items/")) {
                        String slug = span.path().substring("/wiki/items/".length()).split("#")[0];
                        assertEquals(slug, ItemCatalog.find(slug).id());
                    }
                }
            }
            for (var recipe : entry.recipes()) {
                assertTrue(recipe.quantity() > 0);
                assertFalse(recipe.ingredients().isEmpty());
                for (var ingredient : recipe.ingredients()) {
                    assertTrue(ingredient.quantity() > 0);
                    assertNotNull(ItemCatalog.find(ingredient.name()));
                }
            }
        }
    }

    @Test void searchesNamesSlugsCategoriesAndRarities() {
        assertSame(ItemCatalog.all(), ItemCatalog.search("  "));
        assertEquals(List.of(ItemCatalog.find("bogged_hatchet")), ItemCatalog.search("HATCHET bogged"));
        assertSame(ItemCatalog.find("Raider Sword"), ItemCatalog.find("raider_sword"));
        assertSame(ItemCatalog.find("Alchemist’s Sword"), ItemCatalog.find("alchemists_sword"));
        assertTrue(ItemCatalog.search("ultra rare trading card").stream()
                .allMatch(entry -> entry.rarity().equals("Ultra Rare") && entry.category().equals("Trading Card")));
        assertTrue(ItemCatalog.search("bogged_hatchet").contains(ItemCatalog.find("Bogged Hatchet")));
        assertTrue(ItemCatalog.search("nothing matches this query").isEmpty());
    }

    @Test void resolvesOnlyVerifiedMapPoints() {
        assertEquals("waystone:a", ItemCatalog.minePointId("Amethyst Cavern"));
        assertEquals("waystone:j", ItemCatalog.minePointId("Jug of Greed"));
        assertEquals("elder:prestige-1", ItemCatalog.minePointId("Lakeside Grotto"));
        assertEquals("config:mine-enigma", ItemCatalog.minePointId("Enigma Mine"));
        assertEquals("config:mine-mutation", ItemCatalog.minePointId("Mutation Mine"));
        assertEquals("config:mine-shimmer", ItemCatalog.minePointId("Yellow Shimmer Mine"));
        assertEquals("waystone:delve", ItemCatalog.minePointId("Delve Level 7"));
        assertNull(ItemCatalog.minePointId("Delve Level 8"));
        assertNull(ItemCatalog.minePointId("High Risk PvP Mine"));
    }

    @Test void listsFullShopCostsAndFruitEffects() {
        var trap = ItemCatalog.find("snap_trap");
        assertEquals(List.of("Trapper · 1 for 250 Gems + 1 Primitive Metal"), trap.sources());
        assertEquals("250 Gems", trap.recipes().getFirst().fee());
        assertEquals("1,000,000 Gems", ItemCatalog.find("ghost_mirror").recipes().getFirst().fee());
        assertEquals(12, ItemCatalog.all().stream().flatMap(entry -> entry.recipes().stream())
                .filter(recipe -> !recipe.fee().isBlank()).count());
        assertTrue(ItemCatalog.find("fruit_golden_blackberries").description().startsWith("+35% All Resistances for 2m."));
        assertTrue(ItemCatalog.find("bogged_hatchet").recipes().getFirst().fee().isEmpty());
    }

    @Test void preservesLinkedWikiProseAndTreasureTiers() {
        var bomb = ItemCatalog.find("bomb_shard_bomb");
        assertEquals("minebomb", bomb.family());
        assertEquals(List.of(new ItemCatalog.Span("shards", "/wiki/shards-and-gems"),
                new ItemCatalog.Span("mine bombs", "/wiki/mine-bombs")),
                bomb.does().stream().filter(span -> !span.path().isEmpty()).toList());
        assertEquals(List.of(new ItemCatalog.Span("Boomer", "/wiki/npcs/boomer"),
                new ItemCatalog.Span("Fuse Cord", "/wiki/items/fuse_cord"),
                new ItemCatalog.Span("Saltpeter", "/wiki/items/saltpeter"),
                new ItemCatalog.Span("Charcoal", "/wiki/items/charcoal"),
                new ItemCatalog.Span("Battle Pass", "/wiki/battle-pass"),
                new ItemCatalog.Span("Millennium Trove", "/wiki/items/millennium_trove")),
                bomb.get().stream().filter(span -> !span.path().isEmpty()).toList());
        assertEquals(bomb.sources().getLast(), String.join("", bomb.get().stream().map(ItemCatalog.Span::text).toList()));
        assertTrue(bomb.otherSources().isEmpty());
        assertEquals(List.of(new ItemCatalog.Treasure("treasure_weathered", "Common"),
                new ItemCatalog.Treasure("treasure_standard", "Common"),
                new ItemCatalog.Treasure("treasure_luxury", "Common"),
                new ItemCatalog.Treasure("treasure_elder", "Uncommon")), bomb.treasure());
        assertEquals("Boomer · 30 minutes", bomb.recipes().getFirst().station());
        assertEquals(List.of(new ItemCatalog.Ingredient("Fuse Cord", 1),
                new ItemCatalog.Ingredient("Saltpeter", 2), new ItemCatalog.Ingredient("Charcoal", 2)),
                bomb.recipes().getFirst().ingredients());
        assertTrue(ItemCatalog.find("saltpeter").uses().contains(bomb.name()));
        assertTrue(ItemCatalog.find("bomb_stock_bomb").recipes().isEmpty());
    }

    @Test void providesOfflineNpcAndMobOverviews() {
        String boomer = "/wiki/npcs/boomer";
        assertEquals("Boomer", ItemCatalog.topicName(boomer));
        assertEquals("MineBombs · Wardenfall", ItemCatalog.topicSubtitle(boomer));
        assertTrue(ItemCatalog.topicIntro(boomer).getFirst().text().startsWith("Boomer builds mine bombs."));
        assertEquals(List.of("Wardenfall · -42, 118, 333"), ItemCatalog.topicFacts(boomer));

        String witch = "/wiki/mobs/witch";
        assertTrue(ItemCatalog.topicIntro(witch).getFirst().text().startsWith("A witch that throws potions."));
        assertEquals(List.of("Wetlands", "Level 73", "68 Health", "680 XP", "Aggressive"),
                ItemCatalog.topicFacts(witch));
        assertTrue(ItemCatalog.topicIntro("/wiki/mine-bombs").isEmpty());
        assertTrue(ItemCatalog.topicFacts("/wiki/mine-bombs").isEmpty());
    }

    @Test void linksAcquisitionSourcesAndRestrictsWikiPaths() {
        assertEquals("/wiki/npcs/ruth", ItemCatalog.find("snap_trap").otherSources().getFirst().path());
        assertEquals("/wiki/mobs/kobold_grunt", ItemCatalog.find("adventurer_bow").otherSources().getFirst().path());
        assertEquals("/wiki/devourer", ItemCatalog.find("assorted_cores").otherSources().getFirst().path());
        assertThrows(IllegalArgumentException.class, () -> new ItemCatalog.Span("Other", "//example.com"));
        assertThrows(IllegalArgumentException.class, () -> new ItemCatalog.Span("Other", "/wiki/../shop"));
    }

    @Test void distinguishesRecipesShopsAndMines() {
        var hatchet = ItemCatalog.find("bogged_hatchet");
        assertEquals("https://minebounds.com/wiki/items/bogged_hatchet", hatchet.wikiUrl());
        assertEquals(List.of(new ItemCatalog.Ingredient("Primitive Metal", 1),
                new ItemCatalog.Ingredient("Swamp Mulch", 2)), hatchet.recipes().getFirst().ingredients());
        assertTrue(ItemCatalog.find("swamp_mulch").uses().contains(hatchet.name()));
        assertEquals(List.of("Tailor · 1 for 1,000 Gems"), ItemCatalog.find("basic_thread").sources());
        assertEquals("Runed Campfire or Pocket Flame", ItemCatalog.find("salmon").recipes().getFirst().station());
        assertEquals("Trapper", ItemCatalog.find("snap_trap").recipes().getFirst().station());
        var stone = ItemCatalog.find("stone");
        assertEquals(List.of("Amethyst Cavern", "Dweller's Den", "Lakeside Grotto", "Low Risk PvP Mine"), stone.mines());
        assertEquals("A", ItemCatalog.mineLetter(stone.mines().getFirst()));
        assertEquals("", ItemCatalog.mineLetter("Lakeside Grotto"));
        assertEquals("https://minebounds.com/wiki/mines#all-blocks", stone.wikiUrl());
    }
}
