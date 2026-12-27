package dev.jeremydevv.exilesplus.pickaxe;

import org.junit.jupiter.api.Test;
import net.minecraft.resources.Identifier;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PickaxeReaderTest {
    @Test
    void rendersVisibleTitles() {
        assertEquals("Steel", PickaxeReader.catalogName(Identifier.parse("shaderfx:glow_steel_pickaxe"), ""));
        String tier = PickaxeReader.catalogName(null, "◆ §bᴛɪɴ ᴘɪᴄᴋᴀxᴇ ◆");
        assertEquals("Tin Pickaxe", PickaxeReader.title("\uE041", "Diamond Pickaxe", tier));
        assertEquals("My Tool", PickaxeReader.title("§bMy Tool\uE042", "Diamond Pickaxe", tier));
        assertEquals("Diamond Pickaxe", PickaxeReader.title(" ", "Diamond Pickaxe", ""));
        assertEquals("Pickaxe", PickaxeReader.title("\uE041", "\uE042", ""));
    }

    @Test
    void readsLevelsWithOptionalBonus() {
        var parsed = PickaxeReader.parseLore(List.of("Archaeologist 64 (+2)", "Top Up 27 (+1)"));
        assertEquals(64, parsed.get("archaeologist").level());
        assertEquals(2, parsed.get("archaeologist").bonus());
        assertEquals(27, parsed.get("top up").level());
        assertEquals(1, parsed.get("top up").bonus());
    }

    @Test
    void recognizesServerModelsAndFormattedNames() {
        assertEquals("Scrap", PickaxeReader.catalogName(Identifier.parse("nexo:scrap_pickaxe"), "Renamed"));
        assertEquals("Tin", PickaxeReader.catalogName(null, "§bᴛɪɴ\uE108ᴘɪᴄᴋᴀxᴇ"));
        assertEquals("", PickaxeReader.catalogName(Identifier.parse("minebounds:profile_pickaxe"), "Profile"));
    }

    @Test
    void handlesDecorativeGlyphsAndSmallCaps() {
        var entries = PickaxeReader.parseLore(List.of("\uE042§aʙʟᴀꜱᴛ\uE100§fʟᴠ. １２\uE045"));
        assertEquals(List.of(new PickaxeReader.Enchantment("Blast", 12)), List.copyOf(entries.values()));
    }

    @Test
    void readsNamedEntriesAndKeepsOnlyOnePerEnchantment() {
        var entries = PickaxeReader.parseLore(List.of("• Black Hole: Lv. 23", "blast", "BLAST IV", "Arc"));
        assertEquals(List.of(new PickaxeReader.Enchantment("Black Hole", 23),
                new PickaxeReader.Enchantment("Blast", 4), new PickaxeReader.Enchantment("Arc", 0)),
                List.copyOf(entries.values()));
    }

    @Test
    void ignoresDescriptionsAndInvalidLevels() {
        assertTrue(PickaxeReader.parseLore(List.of("Blast has a chance to activate", "Arc 0",
                "Blast 101", "Arc IIII", "Unknown 5")).isEmpty());
    }
}
