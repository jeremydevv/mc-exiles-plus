package dev.jeremydevv.exilesplus.items;

import java.util.List;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.gui.Font;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ItemGuideBodyTest {
    private final Font font = new Font(null) {
        private final StringSplitter splitter = new StringSplitter((c, style) -> 6);
        @Override public int width(String text) { return (int)splitter.stringWidth(text); }
        @Override public List<FormattedCharSequence> split(FormattedText text, int width) {
            return Language.getInstance().getVisualOrder(splitter.splitLines(text, width, Style.EMPTY));
        }
    };

    @Test void allEntriesAndRecipesFitBothPageLayouts() {
        for (int width : new int[] {245, 550}) {
            for (var entry : ItemCatalog.all()) {
                verify(entry, width, false);
                if (!entry.recipes().isEmpty()) verify(entry, width, true);
            }
        }
    }

    private void verify(ItemCatalog.Entry entry, int width, boolean recipe) {
        var body = new ItemGuideBody(font, width);
        body.item(entry, recipe);
        assertFalse(body.parts.isEmpty(), entry.id());
        for (var part : body.parts) {
            assertTrue(part.x() >= 0 && part.w() > 0 && part.x() + part.w() <= width, entry.id());
            assertTrue(part.y() >= 0 && part.h() > 0 && part.y() + part.h() <= body.height, entry.id());
            if (part.paragraph() != null) {
                for (var f : part.paragraph().fragments()) {
                    assertTrue(f.x() >= 0 && f.x() + f.width() <= part.w(), entry.id());
                    assertTrue(f.y() >= 0 && f.y() + ItemGuideBody.LINE <= part.h(), entry.id());
                }
            }
        }
    }

    @Test void npcPagesShowTheWikiOverviewAndTheItemsTheySupply() {
        var body = new ItemGuideBody(font, 300);
        body.topic(ItemGuideTopic.lookup("/wiki/npcs/boomer", "Boomer"));
        assertTrue(body.parts.stream().anyMatch(p -> p.paragraph() != null &&
                p.paragraph().fragments().stream().anyMatch(f -> f.text().contains("Boomer"))));
        assertTrue(body.parts.stream().anyMatch(p -> p.path().equals("/wiki/items/bomb_shard_bomb")));
    }

    @Test void treasureAndInlineLinksLeadToTheirExactPages() {
        var bomb = ItemCatalog.find("bomb_shard_bomb");
        var wide = new ItemGuideBody(font, 550);
        wide.item(bomb, false);
        var links = wide.parts.stream().filter(p -> p.paragraph() != null)
                .flatMap(p -> p.paragraph().fragments().stream()).filter(f -> f.icon()).map(f -> f.path()).toList();
        assertTrue(links.containsAll(List.of("/wiki/npcs/boomer", "/wiki/items/fuse_cord",
                "/wiki/items/saltpeter", "/wiki/items/charcoal")));
        var maps = wide.parts.stream().filter(p -> p.path().startsWith("/wiki/items/treasure_")).toList();
        assertEquals(4, maps.size());
        assertEquals(maps.getFirst().y(), maps.get(1).y());
        assertTrue(maps.getFirst().x() + maps.getFirst().w() < maps.get(1).x());
        assertNull(wide.hit(maps.getFirst().x() + maps.getFirst().w(), maps.getFirst().y() + 2));
        for (var paragraph : wide.parts) {
            if (paragraph.paragraph() == null) continue;
            for (var f : paragraph.paragraph().fragments()) {
                var target = wide.hit(paragraph.x() + f.x() + 0.5, paragraph.y() + f.y() + 1);
                if (f.path().isEmpty()) assertNull(target);
                else assertEquals(f.path(), target.path());
            }
        }
        for (var card : maps) {
            assertEquals(card.path(), wide.hit(card.x() + 5, card.y() + 5).path());
            assertFalse(card.detail().isEmpty());
            String id = card.path().substring("/wiki/items/".length());
            assertTrue(ItemCatalog.rewardsFrom(id).stream().anyMatch(t -> t.id().equals(bomb.id())));
        }
        assertTrue(wide.parts.stream().filter(p -> p.kind() == ItemGuideBody.Kind.STAT).allMatch(p -> p.x() > 0));
    }
}
