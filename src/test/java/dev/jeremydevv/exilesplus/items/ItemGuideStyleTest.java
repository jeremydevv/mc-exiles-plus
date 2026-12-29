package dev.jeremydevv.exilesplus.items;

import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ItemGuideStyleTest {
    @Test void collectorKeepsTheFullPriceRangeAndSeparatesTheGemColor() {
        var line = ItemGuideStyle.fact("Collector: 3,000-7,000");
        assertEquals("$ Collector: ♦ 3,000-7,000", line.getString());
        var parts = line.getSiblings();
        var fallback = new FontDescription.Resource(Identifier.fromNamespaceAndPath("exiles_plus", "item_guide"));
        assertEquals(fallback, parts.get(0).getStyle().getFont());
        assertEquals(fallback, parts.get(2).getStyle().getFont());
        assertEquals(fallback, ItemGuideStyle.mine("Z").getSiblings().getFirst().getStyle().getFont());
        // The bitmap has icons only. The label and price must inherit the normal text font.
        assertNotEquals(fallback, line.getStyle().getFont());
        assertNotEquals(fallback, ItemGuideStyle.mine("Amethyst Cavern").getStyle().getFont());
        assertNotEquals(parts.get(1).getStyle().getColor(), parts.getLast().getStyle().getColor());
    }

    @Test void valuesAndActionsRetainTheirTextAndUseDistinctColors() {
        var stat = ItemGuideStyle.fact("+15% Magic Strength");
        assertEquals("+15% Magic Strength", stat.getString());
        assertEquals("+15%", stat.getSiblings().getFirst().getString());
        assertNotEquals(stat.getStyle().getColor(), stat.getSiblings().getFirst().getStyle().getColor());
        var action = ItemGuideStyle.fact("→ Right Click to Use");
        var consumed = ItemGuideStyle.fact("consumed on use");
        assertNotEquals(action.getStyle().getColor(), consumed.getStyle().getColor());
        assertEquals(ItemGuideStyle.fact("Untradeable").getStyle().getColor(), consumed.getStyle().getColor());
        assertEquals("1.25s Cooldown", ItemGuideStyle.fact("1.25s Cooldown").getString());
    }

    @Test void mineBadgesUseWikiLettersAndPreserveSpecialMineNames() {
        assertEquals("A Amethyst Cavern", ItemGuideStyle.mine("Amethyst Cavern").getString());
        assertEquals("Enigma Mine", ItemGuideStyle.mine("Enigma Mine").getString());
        assertEquals("Mines A–Z", ItemGuideStyle.fact("Mines A- Z").getString());
    }
}
