package dev.jeremydevv.exilesplus.poi;

import dev.jeremydevv.exilesplus.poi.CollectibleKind.Region;
import dev.jeremydevv.exilesplus.poi.CollectibleText.Claim;
import dev.jeremydevv.exilesplus.poi.CollectibleText.SlotText;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static dev.jeremydevv.exilesplus.poi.CollectibleKind.*;
import static dev.jeremydevv.exilesplus.poi.CollectibleText.*;
import static org.junit.jupiter.api.Assertions.*;

class CollectibleTextTest {
    @Test void matchesTheServerNotificationWithOrWithoutPackAndFormatting() {
        assertEquals(Claim.NEW, message("ꑕ Found a new collectible."));
        assertEquals(Claim.NEW, message("§a\uE321  You found a new collectable!"));
        assertEquals(Claim.PREVIOUS, message("⚠ You have already claimed this collectible."));
        assertEquals(Claim.PREVIOUS, message("You already collected this collectable"));
        for (var text : List.of("Player: Found a new collectible.", "Found a new collectible. Buy now!",
                "You have not claimed this collectible", "Found a new collectible.\n", "New collectible", "Claimed"))
            assertEquals(Claim.NONE, message(text), text);
    }

    @Test void nameplatesNeedAffirmativeStatus() {
        assertTrue(claimed("§a✔ ᴄʟᴀɪᴍᴇᴅ"));
        assertTrue(claimed("Red Frog\nAlready claimed!"));
        for (var text : List.of("Unclaimed", "Not Claimed", "Not\nClaimed", "Claimed by someone", "Click to collect",
                "0/30 collected", "Not yet collected", "Right-click to claim")) assertFalse(claimed(text), text);
    }

    @Test void readsRatiosFromNamesOrLoreAcrossPackMenus() {
        var counts = menu("\uE123", List.of(
                new SlotText("ꑕ ꜱᴘᴀᴡɴ", null, List.of("Found 30 / 30", "Click to view")),
                new SlotText("Swamp collectibles (73/75)", null, List.of()),
                new SlotText("Amethyst Forest", null, List.of("16 of 75")),
                new SlotText("Desert", null, List.of("Levels 12/30"))));
        assertEquals(Map.of(Region.SPAWN, 30, Region.SWAMP, 73, Region.FOREST, 16), counts.regions());
        counts = menu("Collectibles", List.of(
                new SlotText("Red Frogs", null, List.of("24/25")),
                new SlotText("Blue Berry", "nexo:clickable_blue_berry", List.of("4 / 4")),
                new SlotText("Baby Crocodile", null, List.of("Found 0 of 1")),
                new SlotText("Fossil Dragon Plushie", null, List.of("9/30"))));
        assertEquals(Map.of(RED_FROG, 24, BLUE_BERRY, 4, BABY_CROCODILE, 0, FOSSIL_DRAGON_PLUSHIE, 9), counts.kinds());
        assertEquals(Map.of(BIRB, 10), menu("", List.of(
                new SlotText("???", "nexo:clickable_birb", List.of("10/15")))).kinds());
    }

    @Test void glyphMenusNeedCorroborationAndNamedUnrelatedMenusStayExcluded() {
        var slots = List.of(new SlotText("Wardenfall", null, List.of("9/30 progress")),
                new SlotText("Amethyst Forest", null, List.of("4/75 progress")));
        for (var title : List.of("\uE110\uA751", "\uE110\uA752")) {
            assertTrue(possibleMenu(title));
            assertEquals(Map.of(Region.SPAWN, 9, Region.FOREST, 4), menu(title, slots).regions());
            assertTrue(menu(title, slots.subList(0, 1)).empty());
        }
        assertFalse(possibleMenu("Auction House"));
        assertTrue(menu("Auction House", slots).empty());
    }

    @Test void ignoresConflictingModelsAndUnrelatedGlyphMenuDecorations() {
        var birb = new SlotText("Red Frog", "nexo:clickable_birb", List.of("15/15"));
        assertTrue(menu("Collectibles", List.of(birb)).empty());
        var spawn = new SlotText("Spawn", null, List.of("30/30"));
        var decoration = new SlotText("???", "nexo:clickable_birb", List.of());
        assertTrue(menu("", List.of(spawn, decoration)).empty());
        assertTrue(menu("", List.of(spawn, birb)).empty());
    }

    @Test void rejectsUnrelatedAmbiguousAndImpossibleRows() {
        assertTrue(menu("Auction", List.of(new SlotText("Spawn", null, List.of("30/30")))).empty());
        for (var line : List.of("30/75", "31/30", "130/30", "-1/30", "0.5/30", "1/30 or 30/30", "3000/30")) {
            assertTrue(menu("Collectibles", List.of(new SlotText("Spawn", null, List.of(line)))).empty(), line);
        }
        assertTrue(menu("Collectibles", List.of(new SlotText("Spawn", null, List.of("3/30", "30/30")))).empty());
        assertTrue(menu("Collectibles", List.of(new SlotText("Spawn", null, List.of("3/30")),
                new SlotText("Spawn", null, List.of("30/30")))).empty());
    }

    @Test void modelIdsAndAllRegionTotalsAgree() {
        int all = 0;
        for (var region : Region.values()) {
            if (region == Region.ALL) continue;
            int total = 0;
            for (var kind : CollectibleKind.values()) {
                assertSame(kind, fromModel("nexo:clickable_" + kind.key));
                if (kind.region == region) total += kind.total;
            }
            assertEquals(region.total, total);
            all += total;
        }
        assertEquals(405, all);
        assertEquals(Region.ALL.total, all);
        assertNull(fromModel("minecraft:red_frog"));
        assertNull(fromModel("nexo:clickable_frog"));
    }

    @Test void menuUnderstandsOfficialRegionNamesAndIgnoresRemainingCounts() {
        assertTrue(possibleMenu("Wardenfall"));
        assertTrue(possibleMenu("ꜱᴡᴀᴍᴘ ᴄᴏʟʟᴇᴄᴛᴀʙʟᴇꜱ"));
        assertFalse(possibleMenu("Auction House"));
        var result = menu("Collectibles", List.of(
                new SlotText("Wardenfall", null, List.of("Found 15 out of 30")),
                new SlotText("Wetlands", null, List.of("73⁄75")),
                new SlotText("Blueberries", null, List.of("2/4")),
                new SlotText("Amethyst Forest", null, List.of("Missing 75/75")),
                new SlotText("Sculk City", null, List.of("75/75 remaining"))));
        assertEquals(Map.of(Region.SPAWN, 15, Region.SWAMP, 73), result.regions());
        assertEquals(Map.of(BLUE_BERRY, 2), result.kinds());
    }
}
