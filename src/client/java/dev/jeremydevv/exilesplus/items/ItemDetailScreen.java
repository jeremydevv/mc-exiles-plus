package dev.jeremydevv.exilesplus.items;

import com.mojang.blaze3d.platform.InputConstants;
import dev.jeremydevv.exilesplus.GuideRuntime;
import dev.jeremydevv.exilesplus.guide.MenuButton;
import dev.jeremydevv.exilesplus.guide.PoiIcon;
import java.net.URI;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import static dev.jeremydevv.exilesplus.guide.MenuArt.*;

/** A scrollable wiki page. Opening an item or topic preserves the parent page and scroll position. */
public final class ItemDetailScreen extends Screen {
    private static final int PAPER = 0xff172128, CARD = 0xff213039, CARD_HOT = 0xff2c424c;
    private static final int INK = 0xffe6e8e3, LINK = 0xff70d8de;
    private final Screen parent;
    private final ItemCatalog.Entry item;
    private final ItemGuideTopic topic;
    private boolean recipes;
    private int x, y, w, bodyTop, bottom, scroll;
    private ItemGuideBody body;
    private String notice = "";

    public ItemDetailScreen(Screen parent, ItemCatalog.Entry item, boolean recipes) {
        super(Component.literal(item.name()));
        this.parent = parent;
        this.item = item;
        this.topic = null;
        this.recipes = recipes && !item.recipes().isEmpty();
    }

    private ItemDetailScreen(Screen parent, ItemGuideTopic topic) {
        super(Component.literal(topic.name()));
        this.parent = parent;
        this.item = null;
        this.topic = topic;
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean isInputCaptured() { return true; }
    @Override public void onClose() { minecraft.gui.setScreen(parent); }

    @Override protected void init() {
        w = Math.max(70, Math.min(618, width - 12));
        x = (width - w) / 2;
        y = Math.max(3, (height - 360) / 2);
        int nameLines = font.split(getTitle(), Math.max(1, w - 51)).size();
        int bar = y + 31 + (Math.max(1, nameLines) - 1) * 10;
        bodyTop = bar + 26;
        bottom = Math.max(bodyTop + 1, height - y - 14);
        button(x + 6, bar, 36, "Back", this::onClose);
        if (item != null && !item.recipes().isEmpty()) {
            button(x + 46, bar, 37, "Info", () -> select(false));
            button(x + 85, bar, 51, "Recipes", () -> select(true));
        }
        int statsX = item != null && !item.recipes().isEmpty() ? 140 : 46;
        if (item != null && !item.facts().isEmpty() && w < 446 && w >= statsX + 84) {
            button(x + statsX, bar, 36, "Stats", () -> {
                if (recipes) select(false);
                for (var part : body.parts) {
                    if (part.kind() == ItemGuideBody.Kind.HEADING && part.label().equals("Item stats")) {
                        scroll = Math.min(part.y(), maxScroll());
                        break;
                    }
                }
            });
        }
        if (w >= 183 || item == null || item.recipes().isEmpty()) {
            button(x + w - 42, bar, 36, "Wiki", this::openWiki);
        }
        rebuild();
    }

    private void button(int left, int top, int size, String text, Runnable action) {
        addRenderableWidget(MenuButton.mapAction(font, left, top, size, text, action));
    }

    private void select(boolean showRecipes) {
        recipes = showRecipes;
        scroll = 0;
        notice = "";
        rebuild();
    }

    private void rebuild() {
        body = new ItemGuideBody(font, w - 22);
        if (item != null) body.item(item, recipes);
        else body.topic(topic);
        scroll = Math.clamp(scroll, 0, maxScroll());
    }

    private void openWiki() {
        String url = item != null ? item.wikiUrl() : "https://minebounds.com" + topic.path();
        ConfirmLinkScreen.confirmLinkNow(this, URI.create(url));
    }

    private int maxScroll() { return Math.max(0, body.height - (bottom - bodyTop)); }

    @Override public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        if (vertical == 0 || maxScroll() == 0) return super.mouseScrolled(mx, my, horizontal, vertical);
        scroll = Math.clamp(scroll - (int)Math.round(vertical * 23), 0, maxScroll());
        return true;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        int page = Math.max(12, bottom - bodyTop - 12);
        switch (event.key()) {
            case InputConstants.KEY_PAGEUP -> scroll = Math.max(0, scroll - page);
            case InputConstants.KEY_PAGEDOWN -> scroll = Math.min(maxScroll(), scroll + page);
            case InputConstants.KEY_HOME -> scroll = 0;
            case InputConstants.KEY_END -> scroll = maxScroll();
            default -> { return super.keyPressed(event); }
        }
        return true;
    }

    record Target(String path, String label, String mine) {}

    Target hit(double mx, double my) {
        if (my < bodyTop || my >= bottom) return null;
        double bx = mx - x - 10, by = my - bodyTop + scroll;
        for (var part : body.parts) {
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

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        var target = hit(event.x(), event.y());
        if (target == null || !(event.isLeftMouse() || event.isRightMouse())) return super.mouseClicked(event, twice);
        if (!target.mine().isEmpty()) {
            if (event.isLeftMouse() && !GuideRuntime.openMine(this, target.mine())) notice = "Mine unavailable on this map";
        } else if (target.path().equals("#recipes")) select(true);
        else {
            String route = target.path().split("#", 2)[0];
            var entry = route.startsWith("/wiki/items/") ? ItemCatalog.find(route.substring("/wiki/items/".length())) : null;
            if (entry == item && item != null) select(false);
            else if (entry != null) minecraft.gui.setScreen(new ItemDetailScreen(this, entry, event.isLeftMouse() && target.path().endsWith("#recipe")));
            else minecraft.gui.setScreen(new ItemDetailScreen(this, ItemGuideTopic.lookup(target.path(), target.label())));
        }
        return true;
    }

    @Override public void extractBackground(GuiGraphicsExtractor g) {
        g.fill(0, 0, width, height, 0x88101619);
        g.fill(x, y, x + w, height - y, PAPER);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        int accent = item == null ? LINK : ItemIcons.color(item);
        g.fill(x, y, x + w, y + 2, accent);
        g.fill(x + 7, y + 5, x + 32, y + 29, CARD);
        if (item != null) ItemGuideStyle.linkIcon(g, font, "/wiki/items/" + item.id(), x + 9, y + 7, 20);
        else ItemGuideStyle.linkIcon(g, font, topic.path(), x + 12, y + 10, 15);
        int ty = y + 6;
        for (var line : font.split(getTitle(), Math.max(1, w - 51))) {
            g.text(font, line, x + 39, ty, WHITE, false);
            ty += 10;
        }
        if (item != null) {
            var meta = Component.empty();
            if (!item.rarity().isBlank()) meta.append(ItemGuideStyle.rarity(item)).append("  ");
            meta.append(Component.literal(item.category()).withColor(MUTED));
            g.text(font, meta, x + 39, ty + 2, SILVER, false);
            if (!item.recipes().isEmpty()) {
                int start = x + (recipes ? 85 : 46);
                g.fill(start, bodyTop - 5, start + (recipes ? 51 : 37), bodyTop - 3, accent);
            }
        } else {
            String subtitle = ItemCatalog.topicSubtitle(topic.path());
            g.text(font, font.plainSubstrByWidth(subtitle.isBlank() ? "Wiki guide" : subtitle, w - 46),
                    x + 39, ty + 2, MUTED, false);
        }
        g.fill(x + 6, bodyTop - 2, x + w - 6, bodyTop - 1, EDGE);
        var hovered = hit(g.mouseX(), g.mouseY());
        g.enableScissor(x + 6, bodyTop, x + w - 6, bottom);
        for (var part : body.parts) {
            int top = bodyTop + part.y() - scroll;
            if (top + part.h() > bodyTop && top < bottom) draw(g, part, x + 10 + part.x(), top, hovered);
        }
        g.disableScissor();
        int available = bottom - bodyTop;
        if (maxScroll() > 0) {
            int thumb = Math.max(3, available * available / body.height);
            int top = bodyTop + scroll * (available - thumb) / maxScroll();
            g.fill(x + w - 6, bodyTop, x + w - 4, bottom, DARK);
            g.fill(x + w - 6, top, x + w - 4, top + thumb, MUTED);
        }
        String hint = notice;
        if (hint.isEmpty() && hovered != null) hint = hovered.mine().isEmpty()
                ? hovered.path().equals("#recipes") ? "View crafting ingredients" : "Open " + linkTitle(hovered)
                : "Open mine on map";
        g.text(font, font.plainSubstrByWidth(hint, w - 16), x + 8, bottom + 3, notice.isEmpty() ? MUTED : CORAL, false);
    }

    private String linkTitle(Target target) {
        String route = target.path().split("#", 2)[0];
        if (route.startsWith("/wiki/items/")) {
            var entry = ItemCatalog.find(route.substring("/wiki/items/".length()));
            if (entry != null) return entry.name();
        }
        String canonical = ItemCatalog.topicName(target.path());
        return canonical.isBlank() ? target.label().strip() : canonical;
    }

    private void draw(GuiGraphicsExtractor g, ItemGuideBody.Part part, int left, int top, Target hovered) {
        int textX = left;
        int lineY = top + 2, step = 10, color = INK;
        switch (part.kind()) {
            case PROSE -> {
                for (var f : part.paragraph().fragments()) {
                    boolean link = !f.path().isEmpty();
                    boolean hot = link && hovered != null && f.path().equals(hovered.path());
                    int fx = left + f.x(), fy = top + f.y() + 1;
                    if (f.icon()) ItemGuideStyle.linkIcon(g, font, f.path(), fx, fy, 9);
                    g.text(font, f.text(), fx + (f.icon() ? 11 : 0), fy, hot ? WHITE : link ? LINK : SILVER, false);
                    if (hot) g.fill(fx, fy + 9, fx + f.width(), fy + 10, LINK);
                }
                return;
            }
            case HEADING -> {
                color = GOLD;
                step = ItemGuideBody.LINE;
                g.fill(left, top + part.h() - 4, left + part.w(), top + part.h() - 3, EDGE);
            }
            case STAT -> {
                boolean hot = hovered != null && !part.path().isEmpty() && hovered.path().equals(part.path());
                g.fill(left, top, left + part.w(), top + part.h(), hot ? CARD_HOT : 0xff1e2b32);
                if (!part.path().isEmpty()) g.fill(left, top, left + 2, top + part.h(), LINK);
                textX += 6;
                lineY += 2;
                step = ItemGuideBody.LINE;
            }
            case CARD -> {
                boolean hot = part.contains(g.mouseX() - x - 10, g.mouseY() - bodyTop + scroll) && hovered != null;
                g.fill(left, top, left + part.w(), top + part.h(), hot ? CARD_HOT : CARD);
                g.fill(left, top, left + 2, top + part.h(), part.accent());
                textX += 6;
                if (!part.path().isEmpty() || !part.mine().isEmpty()) {
                    if (part.mine().isEmpty()) ItemGuideStyle.linkIcon(g, font, part.path(), left + 5, top + (part.h() - 16) / 2, 16);
                    else PoiIcon.SPECIAL.draw(g, font, "", left + 8, top + (part.h() - 7) / 2);
                    textX += 19;
                }
                lineY = top + (part.h() - (part.lines().size() + part.detail().size()) * step) / 2 + 1;
            }
        }
        for (FormattedCharSequence line : part.lines()) {
            g.text(font, line, textX, lineY, color, false);
            lineY += step;
        }
        for (var detail : part.detail()) {
            g.text(font, detail, textX, lineY, MUTED, false);
            lineY += step;
        }
    }
}
