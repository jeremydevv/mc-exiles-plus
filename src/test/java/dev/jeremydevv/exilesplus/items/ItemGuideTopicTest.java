package dev.jeremydevv.exilesplus.items;

import dev.jeremydevv.exilesplus.items.ItemCatalog.Entry;
import dev.jeremydevv.exilesplus.items.ItemCatalog.Span;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ItemGuideTopicTest {
    private static final String NPC = "/wiki/npcs/boomer";
    private static final Span LINK = new Span("Boomer", NPC);

    private static Entry item(String id, List<Span> does, List<Span> get, List<Span> otherSources) {
        return new Entry(id, id, "", "", "", List.of(), List.of(), List.of(), List.of(), List.of(),
                does, get, List.of(), otherSources, "");
    }

    @Test void sourcesWinOverMentionsAndExactPathsKeepOtherTopicsSeparate() {
        var shop = item("z", List.of(LINK), List.of(), List.of(new Span("Shop · 1 for 5 Gems", NPC)));
        var source = item("a", List.of(), List.of(LINK, LINK), List.of());
        var related = item("b", List.of(LINK), List.of(), List.of());
        var other = item("c", List.of(new Span("Boomer", NPC + "#shop")), List.of(), List.of());
        var topic = ItemGuideTopic.lookup(LINK, List.of(shop, source, related, other, shop));
        assertEquals("Boomer", topic.name());
        assertEquals(NPC, topic.path());
        assertEquals(List.of(source, shop), topic.sources());
        assertEquals(List.of(related), topic.related());
        assertSame(source, topic.sources().getFirst());
    }

    @Test void fallbackTitlesKeepNamesAndRemoveDropOdds() {
        assertEquals("Boomer", ItemGuideTopic.title(NPC, "Shop · 1 for 5 Gems"));
        assertEquals("Infested Spider", ItemGuideTopic.title("/wiki/mobs/spider", "Infested Spider · 1 in 4"));
        assertEquals("Delve", ItemGuideTopic.title("/wiki/delve#levels", ""));
        assertThrows(IllegalArgumentException.class, () -> ItemGuideTopic.lookup("/other", "Outside"));
    }
}
