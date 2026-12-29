package dev.jeremydevv.exilesplus.items;

import dev.jeremydevv.exilesplus.items.ItemCatalog.Span;
import dev.jeremydevv.exilesplus.items.ItemGuideParagraph.Fragment;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ItemGuideParagraphTest {
    private static final String ITEM = "/wiki/items/iron_sword";

    @Test void punctuationStaysWithTheLinkAndOnlyTheLinkIsClickable() {
        var spans = List.of(new Span("Find  ", ""), new Span("Iron Sword", ITEM), new Span(", then go.", ""));
        var layout = ItemGuideParagraph.layout(spans, 17, 12, 2, String::length);
        assertEquals(List.of(new Fragment("Find  ", "", 0, 0, 6, false),
                new Fragment("Iron", ITEM, 6, 0, 6, true),
                new Fragment("Sword", ITEM, 0, 12, 5, false),
                new Fragment(", then go.", "", 5, 12, 10, false)), layout.fragments());
        assertEquals(24, layout.height());
    }

    @Test void longTokensBreakWithoutSplittingCodePointsOrRepeatingIcons() {
        var spans = List.of(new Span("  😀😀😀😀", ITEM), new Span("\n", ""),
                new Span("Guide", "/wiki/crafting"));
        var layout = ItemGuideParagraph.layout(spans, 6, 10, 2, String::length);
        assertEquals(List.of(new Fragment("😀😀", ITEM, 0, 0, 6, true),
                new Fragment("😀😀", ITEM, 0, 10, 4, false),
                new Fragment("Guide", "/wiki/crafting", 0, 20, 5, false)), layout.fragments());
        assertEquals(30, layout.height());
    }

    @Test void emptyParagraphHasNoHeight() {
        assertEquals(0, ItemGuideParagraph.layout(List.of(), 80, 12, 10, String::length).height());
    }
}
