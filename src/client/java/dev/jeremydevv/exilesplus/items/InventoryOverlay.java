package dev.jeremydevv.exilesplus.items;

import com.mojang.blaze3d.platform.InputConstants;
import dev.jeremydevv.exilesplus.items.ItemCatalog.Entry;
import dev.jeremydevv.exilesplus.guide.MenuButton;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import static dev.jeremydevv.exilesplus.guide.MenuArt.*;
import static dev.jeremydevv.exilesplus.items.ItemGridLayout.*;

/** A per-inventory browser. Only clicks that start in its bounds belong to the browser. */
public final class InventoryOverlay {
    private final Minecraft client = Minecraft.getInstance();
    private final EditBox search = new EditBox(client.font, 60, 18, Component.literal("Search items"));
    private List<Entry> entries;
    private Screen owner;
    private ItemGridLayout bounds;
    private int page;
    private int pressedButton = -1;
    private Entry pressedItem;
    private SlotWidget pressedSlot;
    private boolean draggingSearch;
    private boolean openingChild;
    private int vanillaButton = -1;

    public InventoryOverlay() {
        search.setMaxLength(80);
        search.setTextColor(WHITE);
        search.setResponder(this::filter);
        filter("");
    }

    private void filter(String query) {
        entries = ItemCatalog.search(query);
        page = 0;
        pressedItem = null;
    }

    public void render(InventoryScreen screen, GuiGraphicsExtractor g, int leftPos, int topPos, boolean recipeOpen) {
        owner = screen;
        bounds = client.player == null ? null : ItemGridLayout.inventory(screen.width, screen.height,
                leftPos, topPos, recipeOpen, !client.player.getActiveEffects().isEmpty());
        if (bounds == null || bounds.rows() == 0) {
            focusSearch(false);
            if (bounds != null) {
                boolean hover = bounds.contains(g.mouseX(), g.mouseY());
                g.fill(bounds.x(), bounds.y(), bounds.x() + bounds.width(), bounds.y() + bounds.height(), hover ? HOT : DARK);
                g.text(client.font, "Items", bounds.x() + 7, bounds.y() + 5, GOLD, false);
            }
            return;
        }
        drawGrid(g);
    }

    private void drawGrid(GuiGraphicsExtractor g) {
        int x = bounds.x(), y = bounds.y(), width = bounds.width();
        page = Math.min(page, pages() - 1);
        g.fill(x, y, x + width, y + bounds.height(), BASE);
        g.fill(x + 1, y + 1, x + width - 1, y + HEADER, BAR);
        g.fill(x, y, x + width, y + 1, EDGE);
        g.fill(x, bounds.footerY(), x + width, y + bounds.height(), BAR);
        g.fill(x, bounds.footerY(), x + width, bounds.footerY() + 1, EDGE);
        g.fill(x, y + bounds.height() - 1, x + width, y + bounds.height(), EDGE);
        int inset = owner instanceof Browser ? 49 : 3;
        int fieldWidth = width - inset - 3;
        if (search.getWidth() != fieldWidth || search.getX() != x + inset || search.getY() != y + 3) {
            search.setHint(Component.literal(fieldWidth >= 80 ? "Search items" : "Search").withColor(MUTED));
            search.setWidth(fieldWidth);
            search.setX(x + inset);
            search.setY(y + 3);
        }
        search.extractRenderState(g);
        Entry hovered = at(g.mouseX(), g.mouseY());
        int start = page * bounds.capacity();
        int end = Math.min(entries.size(), start + bounds.capacity());
        for (int i = start; i < end; i++) {
            Entry item = entries.get(i);
            int px = bounds.cellX(i - start);
            int py = bounds.cellY(i - start);
            g.fill(px, py, px + CELL - 1, py + CELL - 1, item == hovered ? HOT : ROW);
            ItemIcons.draw(g, item, px + 2, py + 2);
            int color = ItemIcons.color(item);
            if (color != SILVER) g.fill(px, py + 18, px + CELL - 1, py + 19, color);
        }
        if (entries.isEmpty()) {
            String empty = width >= 86 ? "No matches" : "None";
            g.text(client.font, empty, x + (width - client.font.width(empty)) / 2, y + HEADER + 6, MUTED, false);
        }
        int footer = y + bounds.height() - 15;
        String label = (page + 1) + (width >= 86 ? " / " : "/") + pages();
        if (client.font.width(label) > width - 36) label = Integer.toString(page + 1);
        int direction = bounds.directionAt(g.mouseX(), g.mouseY());
        if (direction != 0 && (direction < 0 ? page > 0 : page + 1 < pages())) {
            int left = direction < 0 ? x + 1 : x + width - CELL;
            g.fill(left, bounds.footerY() + 1, left + CELL - 1, y + bounds.height() - 1, HOT);
        }
        g.text(client.font, "<", x + 8, footer, page > 0 ? GOLD : EDGE, false);
        g.text(client.font, label, x + (width - client.font.width(label)) / 2, footer, SILVER, false);
        g.text(client.font, ">", x + width - 14, footer, page + 1 < pages() ? GOLD : EDGE, false);
        if (hovered != null) {
            g.setComponentTooltipForNextFrame(client.font, tooltip(hovered), g.mouseX(), g.mouseY());
        }
    }

    private List<Component> tooltip(Entry item) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal(item.name()).withColor(ItemIcons.color(item)));
        String category = item.category();
        if (!item.rarity().isBlank()) category += (category.isBlank() ? "" : " · ") + item.rarity();
        if (!category.isBlank()) lines.add(Component.literal(category).withColor(SILVER));

        // Reserve space for the actions and keep detailed descriptions on the Info page.
        int width = Math.min(180, owner.width - 28);
        int limit = Math.max(2, Math.min(7, (owner.height - 68) / 11));
        List<String> summary = new ArrayList<>();
        if (!item.description().isBlank()) summary.add(item.description());
        if (!item.mines().isEmpty()) summary.add(String.join(", ", item.mines()));
        summary.addAll(item.sources());
        summary.addAll(item.facts());
        if (!item.uses().isEmpty()) summary.add("Used in " + String.join(", ", item.uses()));
        int used = 0;
        for (String text : summary) {
            while (!text.isBlank() && used < limit) {
                String part = client.font.plainSubstrByWidth(text, width);
                if (part.isEmpty()) break;
                if (part.length() < text.length() && part.lastIndexOf(' ') > 0) {
                    part = part.substring(0, part.lastIndexOf(' '));
                }
                text = text.substring(part.length()).stripLeading();
                used++;
                if (used == limit && !text.isEmpty()) {
                    part = client.font.plainSubstrByWidth(part, width - client.font.width("…")) + "…";
                }
                lines.add(Component.literal(part).withColor(MUTED));
            }
            if (used == limit) break;
        }
        String actions = item.recipes().isEmpty() ? "Click for info" : "Left: recipes   Right: info";
        lines.add(Component.literal(actions).withColor(GOLD));
        return lines;
    }

    private int pages() { return bounds.pages(entries.size()); }

    private Entry at(double x, double y) {
        int index = bounds.indexAt(x, y, page, entries.size());
        return index < 0 ? null : entries.get(index);
    }

    private void focusSearch(boolean focused) {
        if (focused) owner.setFocused(search);
        else if (owner.getFocused() == search) owner.setFocused(null);
    }

    private void turn(int step) {
        page = Math.clamp(page + step, 0, pages() - 1);
        pressedItem = null;
    }

    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x(), y = event.y();
        if (vanillaButton == event.button()) vanillaButton = -1;
        if (vanillaButton != -1 || bounds == null || !bounds.contains(x, y)) {
            vanillaButton = event.button();
            focusSearch(false);
            return false;
        }
        pressedItem = null;
        pressedButton = event.button();
        draggingSearch = bounds.rows() > 0 && search.isMouseOver(x, y) && pressedButton == 0;
        focusSearch(draggingSearch);
        if (draggingSearch) {
            search.mouseClicked(event, doubleClick);
        } else if (pressedButton == 0 && bounds.directionAt(x, y) != 0) {
            turn(bounds.directionAt(x, y));
        } else {
            pressedItem = at(x, y);
        }
        return true;
    }

    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == vanillaButton) vanillaButton = -1;
        if (event.button() != pressedButton) return false;
        pressedButton = -1;
        if (pressedSlot != null) {
            var slot = pressedSlot;
            var entry = pressedItem;
            pressedSlot = null;
            pressedItem = null;
            if (slot.isMouseOver(event.x(), event.y()) && entry != null && entry == ItemIcons.fromStack(slot.slot().getItem())) {
                showItem(entry, event.isLeftMouse());
            }
            return true;
        }
        if (draggingSearch) search.mouseReleased(event);
        draggingSearch = false;
        if (vanillaButton == -1 && bounds != null && bounds.contains(event.x(), event.y())) {
            if (bounds.rows() == 0 && event.button() == 0) {
                open(new Browser(owner, search.getValue(), page));
            } else if (pressedItem != null && pressedItem == at(event.x(), event.y()) && event.button() <= 1) {
                showItem(pressedItem, event.isLeftMouse());
            }
        }
        pressedItem = null;
        return true;
    }

    public boolean startSlotLookup(SlotWidget slot, MouseButtonEvent event) {
        if (!event.hasAltDown() || !(event.isLeftMouse() || event.isRightMouse()) || pressedButton != -1 ||
                vanillaButton != -1 || slot == null || !slot.isMouseOver(event.x(), event.y())) return false;
        var entry = ItemIcons.fromStack(slot.slot().getItem());
        if (entry == null) return false;
        pressedSlot = slot;
        pressedItem = entry;
        pressedButton = event.button();
        focusSearch(false);
        return true;
    }

    private void showItem(Entry item, boolean recipes) {
        open(new ItemDetailScreen(owner, item, recipes));
    }

    public boolean isOpeningChild() { return openingChild; }

    private void open(Screen child) {
        openingChild = true;
        try {
            client.gui.setScreen(child);
        } finally {
            openingChild = false;
        }
    }

    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (event.button() != pressedButton) return false;
        if (draggingSearch) search.mouseDragged(event, dx, dy);
        return true;
    }

    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vanillaButton != -1 || bounds == null || bounds.rows() == 0 || !bounds.contains(x, y) || vertical == 0) {
            return false;
        }
        turn(vertical > 0 ? -1 : 1);
        return true;
    }

    public boolean isFocused() { return search.isFocused(); }

    public boolean keyPressed(KeyEvent event) {
        if (!isFocused()) return false;
        if (event.isEscape() || event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
            focusSearch(false);
        } else {
            search.keyPressed(event);
        }
        return true;
    }

    public boolean charTyped(CharacterEvent event) {
        return isFocused() && search.charTyped(event);
    }

    /** The compact button opens the same grid on screens without a free side margin. */
    private static final class Browser extends Screen {
        private final Screen parent;
        private final InventoryOverlay grid = new InventoryOverlay();
        private MenuButton back;

        Browser(Screen parent, String query, int page) {
            super(Component.literal("Items"));
            this.parent = parent;
            grid.owner = this;
            grid.search.setValue(query);
            grid.page = page;
        }

        @Override public boolean isPauseScreen() { return false; }
        @Override public boolean isInputCaptured() { return true; }

        @Override protected void init() {
            grid.bounds = ItemGridLayout.browser(width, height);
            int left = grid.bounds.x() + 3;
            int top = grid.bounds.y() + 2;
            back = addRenderableWidget(MenuButton.mapAction(font, left, top, 42, "Back", this::onClose));
            grid.focusSearch(true);
        }

        @Override public void extractRenderState(GuiGraphicsExtractor g) {
            grid.drawGrid(g);
            super.extractRenderState(g);
        }

        @Override public void onClose() {
            minecraft.gui.setScreen(parent);
        }

        @Override public boolean keyPressed(KeyEvent event) {
            return grid.keyPressed(event) || super.keyPressed(event);
        }

        @Override public boolean charTyped(CharacterEvent event) {
            return grid.charTyped(event) || super.charTyped(event);
        }

        @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            if (back.isMouseOver(event.x(), event.y())) {
                return super.mouseClicked(event, doubleClick);
            }
            return grid.mouseClicked(event, doubleClick) || super.mouseClicked(event, doubleClick);
        }

        @Override public boolean mouseReleased(MouseButtonEvent event) {
            return grid.mouseReleased(event) || super.mouseReleased(event);
        }

        @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
            return grid.mouseDragged(event, dx, dy) || super.mouseDragged(event, dx, dy);
        }

        @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
            return grid.mouseScrolled(x, y, horizontal, vertical) || super.mouseScrolled(x, y, horizontal, vertical);
        }
    }
}
