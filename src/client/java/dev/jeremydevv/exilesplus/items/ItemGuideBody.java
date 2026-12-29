package dev.jeremydevv.exilesplus.items;

import dev.jeremydevv.exilesplus.items.ItemCatalog.Entry;
import dev.jeremydevv.exilesplus.items.ItemCatalog.Span;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import static dev.jeremydevv.exilesplus.guide.MenuArt.*;

/** The same bounds drive drawing, clipping and navigation on both wide and compact inventory screens. */
final class ItemGuideBody {
    static final int LINE = 12;
    enum Kind { HEADING, PROSE, STAT, CARD }
    record Part(Kind kind, int x, int y, int w, int h, List<FormattedCharSequence> lines,
                List<FormattedCharSequence> detail, String label, String path, String mine, int accent,
                ItemGuideParagraph.Layout paragraph) {
        boolean contains(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }
    private record Card(String name, String detail, String path, String mine, int accent) {
        static Card ingredient(String name, String detail) {
            var card = item(name, detail);
            return card.path().isEmpty() ? card : new Card(card.name(), card.detail(), card.path() + "#recipe", "", card.accent());
        }

        static Card item(String id, String detail) {
            var entry = ItemCatalog.find(id);
            if (entry == null) return new Card(id, detail, "", "", SILVER);
            return new Card(entry.name(), detail, "/wiki/items/" + entry.id(), "", ItemIcons.color(entry));
        }
    }

    final List<Part> parts = new ArrayList<>();
    final Font font;
    final int width;
    int height;
    private int x, y, column;

    ItemGuideBody(Font font, int width) {
        this.font = font;
        this.width = width;
        this.column = width;
    }

    void item(Entry entry, boolean recipes) {
        if (recipes && !entry.recipes().isEmpty()) {
            recipes(entry);
        } else {
            boolean split = width >= 424 && !entry.facts().isEmpty();
            if (split) column = (width - 14) * 3 / 5;
            var does = entry.does().isEmpty() ? plain(entry.description()) : entry.does();
            paragraph("What it does", does);
            paragraph("How to get it", entry.get());
            List<Card> treasure = new ArrayList<>();
            for (var t : entry.treasure()) treasure.add(Card.item(t.id(), t.tier()));
            cards("Find it in treasure", treasure);
            otherSources(entry);
            cards("Possible rewards", ItemCatalog.rewardsFrom(entry.id()).stream()
                    .map(reward -> Card.item(reward.id(), reward.tier())).toList());
            if (!entry.mines().isEmpty()) {
                List<Card> mines = new ArrayList<>();
                for (String name : entry.mines()) {
                    String point = ItemCatalog.minePointId(name);
                    String detail = point == null ? "" : point.equals("waystone:delve") ? "Map · entrance" : "Open on map";
                    mines.add(new Card(name, detail, "", point == null ? "" : point, MINT));
                }
                cards("Mines", mines);
            }
            if (entry.get().isEmpty() && !entry.recipes().isEmpty()) {
                List<Card> stations = new ArrayList<>();
                for (var recipe : entry.recipes()) stations.add(new Card(recipe.station(), "View ingredients", "#recipes", "", GOLD));
                cards("Crafting", stations);
            }
            cards("Used to craft", entry.uses().stream().map(name -> Card.ingredient(name, "")).toList());
            if (split) {
                height = y;
                x = column + 14;
                column = width - x;
                y = 0;
            }
            if (!entry.facts().isEmpty()) {
                heading("Item stats");
                for (String fact : entry.facts()) stat(fact);
            }
        }
        height = Math.max(height, y);
    }

    private void otherSources(Entry entry) {
        List<Card> drops = new ArrayList<>(), shops = new ArrayList<>(), others = new ArrayList<>();
        for (var source : entry.otherSources()) {
            String[] fields = source.text().split(" · ", 2);
            var card = new Card(fields[0], fields.length == 2 ? fields[1] : "", source.path(), "", BLUE);
            if (source.path().startsWith("/wiki/mobs/") || source.path().contains("boss")) drops.add(card);
            else if (source.path().startsWith("/wiki/npcs/")) shops.add(card);
            else others.add(card);
        }
        cards("Dropped by", drops);
        cards("Shops and trades", shops);
        cards("Sources", others);
    }

    private void recipes(Entry entry) {
        int index = 0;
        for (var recipe : entry.recipes()) {
            index++;
            heading(recipe.station().isBlank() ? "Recipe " + index : recipe.station());
            List<Card> ingredients = recipe.ingredients().stream()
                    .map(part -> Card.ingredient(part.name(), "×" + part.quantity())).toList();
            cards("Ingredients", ingredients);
            if (!recipe.fee().isBlank()) stat("Fee · " + recipe.fee());
            cards("Makes", List.of(Card.item(entry.id(), "×" + recipe.quantity())));
        }
    }

    void topic(ItemGuideTopic topic) {
        paragraph("Overview", ItemCatalog.topicIntro(topic.path()));
        var facts = ItemCatalog.topicFacts(topic.path());
        if (!facts.isEmpty()) {
            heading("Details");
            for (String fact : facts) stat(fact);
        }
        var sources = topic.sources().stream().map(it -> Card.item(it.id(), it.category())).toList();
        var related = topic.related().stream().map(it -> Card.item(it.id(), it.category())).toList();
        cards("Items obtained here", sources);
        cards("Related items", related);
        if (parts.isEmpty()) paragraph("Guide", plain("Open the Wiki article for this topic."));
        height = y;
    }

    record Target(String path, String label, String mine) {}

    Target hit(double bx, double by) {
        for (var part : parts) {
            if (!part.contains(bx, by)) continue;
            if (!part.path().isEmpty() || !part.mine().isEmpty()) {
                return new Target(part.path(), part.label(), part.mine());
            }
            if (part.paragraph() == null) return null;
            for (var f : part.paragraph().fragments()) {
                if (!f.path().isEmpty() && bx >= part.x() + f.x() && bx < part.x() + f.x() + f.width()
                        && by >= part.y() + f.y() && by < part.y() + f.y() + ItemGuideBody.LINE) {
                    return new Target(f.path(), f.text().strip(), "");
                }
            }
        }
        return null;
    }

    private static List<Span> plain(String text) {
        return text.isBlank() ? List.of() : List.of(new Span(text, ""));
    }

    private void paragraph(String title, List<Span> spans) {
        if (spans.isEmpty()) return;
        heading(title);
        var layout = ItemGuideParagraph.layout(spans, column - 4, LINE, 11, font::width);
        parts.add(new Part(Kind.PROSE, x + 2, y, column - 4, layout.height(), List.of(), List.of(),
                "", "", "", SILVER, layout));
        y += layout.height() + 3;
    }

    private void heading(String text) {
        if (y > 0) y += 7;
        var lines = font.split(Component.literal(text).withStyle(net.minecraft.ChatFormatting.BOLD), column);
        int h = lines.size() * LINE + 5;
        parts.add(new Part(Kind.HEADING, x, y, column, h, lines, List.of(), text, "", "", GOLD, null));
        y += h;
    }

    private void stat(String fact) {
        String path = fact.startsWith("Collector:") ? "/wiki/collector"
                : fact.startsWith("Rogue Banker:") ? "/wiki/npcs/rogue_banker" : "";
        var lines = font.split(ItemGuideStyle.fact(fact), Math.max(1, column - 14));
        int h = lines.size() * LINE + 5;
        parts.add(new Part(Kind.STAT, x, y, column, h, lines, List.of(), fact, path, "", SILVER, null));
        y += h + 1;
    }

    private void cards(String title, List<Card> cards) {
        if (cards.isEmpty()) return;
        heading(title);
        int count = column >= 254 && cards.size() > 1 ? 2 : 1;
        int cell = (column - (count - 1) * 4) / count;
        for (int i = 0; i < cards.size(); i += count) {
            int rowHeight = 0;
            for (int j = 0; j < count && i + j < cards.size(); j++) {
                var card = cards.get(i + j);
                boolean art = !card.path().isEmpty() || !card.mine().isEmpty();
                int textWidth = Math.max(1, cell - (art ? 32 : 12));
                Component titleText = card.mine().isEmpty() ? Component.literal(card.name()) : ItemGuideStyle.mine(card.name());
                var name = font.split(titleText, textWidth);
                var detail = card.detail().isBlank() ? List.<FormattedCharSequence>of()
                        : font.split(ItemGuideStyle.fact(card.detail()), textWidth);
                int h = Math.max(23, name.size() * 10 + detail.size() * 10 + 8);
                parts.add(new Part(Kind.CARD, x + j * (cell + 4), y, cell, h, name, detail,
                        card.name(), card.path(), card.mine(), card.accent(), null));
                rowHeight = Math.max(rowHeight, h);
            }
            y += rowHeight + 3;
        }
    }
}
