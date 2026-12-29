package dev.jeremydevv.exilesplus.items;

import dev.jeremydevv.exilesplus.GuideRuntime;
import dev.jeremydevv.exilesplus.guide.MenuButton;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import static dev.jeremydevv.exilesplus.guide.MenuArt.*;

/** Scrollable item reference. Each ingredient opens a child so Back restores the recipe and scroll position. */
public final class ItemDetailScreen extends Screen {
    private record Row(int top, int height, List<FormattedCharSequence> lines, int color,
                       ItemCatalog.Entry ingredient, String quantity, String mine, boolean more) {
        boolean clickable() { return ingredient != null || mine != null || more; }
    }

    private final Screen parent;
    private final ItemCatalog.Entry item;
    private final List<Row> rows = new ArrayList<>();
    private boolean recipes, fullDescription;
    private int infoScroll;
    private int x, y, w, bottom, scroll, contentHeight;
    private String notice = "";

    public ItemDetailScreen(Screen parent, ItemCatalog.Entry item, boolean recipes) {
        super(Component.literal(item.name()));
        this.parent = parent;
        this.item = item;
        this.recipes = recipes && !item.recipes().isEmpty();
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean isInputCaptured() { return true; }
    @Override public void onClose() {
        if (fullDescription) {
            fullDescription = false;
            scroll = infoScroll;
            rebuild();
        } else minecraft.gui.setScreen(parent);
    }

    @Override protected void init() {
        w = Math.min(344, width - 16);
        x = (width - w) / 2;
        y = Math.max(2, (height - 320) / 2);
        bottom = height - y - (height < 125 ? 12 : 27);
        button(x + 8, 42, "Back", this::onClose);
        button(x + 54, 42, "Info", () -> select(false));
        if (!item.recipes().isEmpty()) button(x + 100, 57, "Recipes", () -> select(true));
        if (!item.wikiUrl().isBlank() && w >= 212) {
            button(x + w - 52, 44, "Wiki", () -> ConfirmLinkScreen.confirmLinkNow(this, URI.create(item.wikiUrl())));
        }
        rebuild();
    }

    private void button(int left, int size, String label, Runnable action) {
        addRenderableWidget(MenuButton.mapAction(font, left, y + 38, size, label, action));
    }

    private void select(boolean showRecipes) {
        fullDescription = false;
        recipes = showRecipes;
        scroll = 0;
        notice = "";
        rebuild();
    }

    private void rebuild() {
        rows.clear();
        contentHeight = 0;
        if (fullDescription) {
            heading("Description");
            text(item.description(), SILVER);
        } else if (recipes) {
            int number = 0;
            for (var recipe : item.recipes()) {
                String title = item.recipes().size() == 1 ? "Recipe" : "Recipe " + (++number);
                heading(title + (recipe.station().isBlank() ? "" : "  ·  " + recipe.station()));
                text("Ingredients", MUTED);
                for (var part : recipe.ingredients()) {
                    var entry = ItemCatalog.find(part.name());
                    row(part.name(), WHITE, entry, "×" + part.quantity(), null);
                }
                if (!recipe.fee().isBlank()) text("Fee  ·  " + recipe.fee(), GOLD);
                text("Result", MINT);
                row(item.name(), WHITE, item, "×" + recipe.quantity(), null);
                contentHeight += 6;
            }
        } else {
            descriptionPreview();
            if (!item.facts().isEmpty()) {
                heading("Item details");
                for (String fact : item.facts()) text(fact, WHITE);
            }
            if (!item.sources().isEmpty() || !item.mines().isEmpty()) {
                heading("Where to find it");
                for (String source : item.sources()) text(source, SILVER);
                if (!item.mines().isEmpty()) text("Mines", MUTED);
                for (String mine : item.mines()) {
                    String letter = ItemCatalog.mineLetter(mine);
                    String pointId = ItemCatalog.minePointId(mine);
                    if (pointId == null) text(mine, SILVER);
                    else {
                        String suffix = letter.isEmpty() ? "" : " · Mine " + letter;
                        if (pointId.equals("waystone:delve")) suffix = " · Entrance";
                        row(mine + suffix + "  ›", BLUE, null, "", pointId);
                    }
                }
            }
            if (!item.uses().isEmpty()) {
                heading("Used to craft");
                for (String name : item.uses()) row(name, WHITE, ItemCatalog.find(name), "", null);
            }
            if (rows.isEmpty()) text("No further details listed on the wiki.", MUTED);
        }
        scroll = Math.min(scroll, maxScroll());
    }

    private void descriptionPreview() {
        var preview = ItemText.preview(item.description(), w - 36, font::width);
        if (preview.isEmpty()) return;
        boolean more = ItemText.truncated(preview);
        var lines = new ArrayList<FormattedCharSequence>();
        for (String line : preview) {
            lines.add(Component.literal(line).getVisualOrderText());
        }
        if (more) {
            String last = preview.getLast();
            var label = Component.literal(last.substring(0, last.length() - "... More".length()));
            label.append(Component.literal("... More").setStyle(Style.EMPTY.withColor(BLUE & 0xffffff)));
            lines.set(lines.size() - 1, label.getVisualOrderText());
        }
        int size = lines.size() * 11 + 8;
        rows.add(new Row(contentHeight, size, lines, SILVER, null, "", null, more));
        contentHeight += size + 2;
    }

    private void heading(String label) {
        if (!rows.isEmpty()) contentHeight += 6;
        text(label, GOLD);
    }

    private void text(String label, int color) {
        row(label, color, null, "", null);
    }

    private void row(String label, int color, ItemCatalog.Entry ingredient, String quantity, String mine) {
        int reserved = ingredient == null && quantity.isEmpty() ? 0 : 28 + font.width(quantity);
        var lines = font.split(Component.literal(label), Math.max(1, w - 36 - reserved));
        int minimum = ingredient != null ? 24 : 15;
        if (mine != null || color == GOLD) minimum = Math.max(minimum, 19);
        int size = Math.max(minimum, lines.size() * 11 + 4);
        rows.add(new Row(contentHeight, size, lines, color, ingredient, quantity, mine, false));
        contentHeight += size + 2;
    }

    private int maxScroll() { return Math.max(0, contentHeight - (bottom - y - 64)); }

    @Override public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        if (vertical == 0 || maxScroll() == 0) return super.mouseScrolled(mx, my, horizontal, vertical);
        scroll = Math.clamp(scroll - (int)Math.round(vertical * 22), 0, maxScroll());
        return true;
    }

    private Row hit(double mx, double my) {
        if (mx < x + 8 || mx >= x + w - 8 || my < y + 64 || my >= bottom) return null;
        double relative = my - y - 64 + scroll;
        for (var row : rows) {
            if (relative >= row.top && relative < row.top + row.height) return row;
        }
        return null;
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        var row = hit(event.x(), event.y());
        if (row != null && row.more && event.isLeftMouse()) {
            infoScroll = scroll;
            fullDescription = true;
            scroll = 0;
            notice = "";
            rebuild();
            return true;
        }
        if (row != null && row.ingredient != null && (event.isLeftMouse() || event.buttonInfo().isRightMouse())) {
            if (row.ingredient == item) select(false);
            else minecraft.gui.setScreen(new ItemDetailScreen(this, row.ingredient, event.isLeftMouse()));
            return true;
        }
        if (row != null && row.mine != null && event.isLeftMouse()) {
            if (!GuideRuntime.openMine(this, row.mine)) notice = "Mine unavailable on the current map";
            return true;
        }
        return super.mouseClicked(event, twice);
    }

    @Override public void extractBackground(GuiGraphicsExtractor g) {
        g.fill(0, 0, width, height, 0x70101516);
        g.fill(x, y, x + w, height - y - 4, 0xf41a2020);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        g.fill(x, y, x + w, y + 1, GOLD);
        g.fill(x + 8, y + 8, x + 32, y + 32, DARK);
        ItemIcons.draw(g, item, x + 12, y + 12);
        g.text(font, font.plainSubstrByWidth(item.name(), w - 50), x + 40, y + 10, WHITE, false);
        String category = item.category();
        if (!item.rarity().isBlank()) category += " · " + item.rarity();
        g.text(font, font.plainSubstrByWidth(category, w - 50), x + 40, y + 22, ItemIcons.color(item), false);
        int tab = x + (recipes ? 100 : 54);
        if (!fullDescription) g.fill(tab, y + 59, tab + (recipes ? 57 : 42), y + 61, GOLD);
        g.enableScissor(x + 8, y + 64, x + w - 8, bottom);
        var hovered = hit(g.mouseX(), g.mouseY());
        for (var row : rows) {
            int top = y + 64 + row.top - scroll;
            if (top >= bottom || top + row.height <= y + 64) continue;
            drawRow(g, row, top, hovered == row && row.clickable());
        }
        g.disableScissor();
        if (maxScroll() > 0) {
            int available = bottom - y - 64;
            int thumb = Math.max(8, available * available / contentHeight);
            int top = y + 64 + scroll * (available - thumb) / maxScroll();
            g.fill(x + w - 5, top, x + w - 3, top + thumb, MUTED);
        }
        if (height < 125) return;
        String hint = fullDescription ? "Back to item info" : notice;
        if (hovered != null && hovered.more) hint = "Read full description";
        if (hint.isEmpty() && hovered != null && hovered.mine != null) hint = "Open mine on map";
        if (hint.isEmpty() && hovered != null && hovered.ingredient == item) hint = "View item info";
        if (hint.isEmpty() && (recipes || !item.uses().isEmpty())) {
            hint = "Left click for recipes  ·  Right click for info";
        }
        if (hint.isEmpty() && rows.stream().anyMatch(row -> row.mine != null)) hint = "Select a mine to open the map";
        g.text(font, font.plainSubstrByWidth(hint, w - 16), x + 8, bottom + 7, notice.isEmpty() ? MUTED : CORAL, false);
    }

    private void drawRow(GuiGraphicsExtractor g, Row row, int top, boolean hot) {
        int left = x + 14;
        int center = top + row.height / 2;
        if (row.clickable() || !row.quantity.isEmpty()) {
            int background = hot ? HOT : row.ingredient == item ? 0xff314338 : ROW;
            g.fill(x + 8, top, x + w - 8, top + row.height, background);
        }
        if (row.ingredient != null || !row.quantity.isEmpty()) {
            if (row.ingredient != null) ItemIcons.draw(g, row.ingredient, left, center - 8);
            if (!row.quantity.isEmpty()) {
                g.text(font, row.quantity, x + w - 15 - font.width(row.quantity), center - 4, GOLD, false);
            }
            left += 22;
        }
        int lineY = center - row.lines.size() * 11 / 2 + 1;
        for (var line : row.lines) {
            g.text(font, line, left, lineY, hot ? MINT : row.color, false);
            lineY += 11;
        }
    }
}
