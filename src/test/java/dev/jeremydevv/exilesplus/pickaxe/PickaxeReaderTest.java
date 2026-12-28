package dev.jeremydevv.exilesplus.pickaxe;

import org.junit.jupiter.api.Test;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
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
    void readsMutationRankFromItsFontOnly() {
        for (int rank = 1; rank <= 5; rank++) {
            var font = new FontDescription.Resource(Identifier.parse("nexo:gifs/mutation_level_" + rank));
            var marker = Component.literal("\uE005\uE006").withStyle(style -> style.withFont(font));
            var line = Component.literal("Fortune 42 (+2)").append(marker);
            assertEquals(new PickaxeReader.Enchantment("Fortune", 42, 2, rank),
                    PickaxeReader.parseComponents(List.of(line)).get("fortune"));
            var spacing = Component.literal("\uE006").withStyle(style -> style.withFont(font));
            assertEquals(0, PickaxeReader.parseComponents(List.of(Component.literal("Arc 100").append(spacing)))
                    .get("arc").mutation());
        }
        assertEquals(0, PickaxeReader.parseComponents(List.of(Component.literal("Arc 100\uE000")))
                .get("arc").mutation());
    }

    @Test
    void explicitMutationMarkerPreservesLevelAndBonusWithoutInferringEffects() {
        var parsed = PickaxeReader.parseLore(List.of("Fortune 42 (+2) [Mutation 2]", "Arc 100 (+5)",
                "Mut. 3 Blast IV", "Blast IV", "Fortune 42", "Scavenging 1", "Mutation 4"));
        assertEquals(List.of(new PickaxeReader.Enchantment("Fortune", 42, 2, 2),
                new PickaxeReader.Enchantment("Arc", 100, 5),
                new PickaxeReader.Enchantment("Blast", 4, 0, 3)), List.copyOf(parsed.values()));
    }

    @Test
    void ignoresDescriptionsAndInvalidLevels() {
        assertTrue(PickaxeReader.parseLore(List.of("Blast has a chance to activate", "Arc 0",
                "Blast 101", "Arc IIII", "Unknown 5")).isEmpty());
    }
}
