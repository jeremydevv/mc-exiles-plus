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
import java.util.function.BiConsumer;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import static dev.jeremydevv.exilesplus.guide.MenuArt.*;
import static dev.jeremydevv.exilesplus.items.ItemGridLayout.*;

/** A per-inventory browser. Only clicks that start in its bounds belong to the browser. */
public final class InventoryOverlay {
    public interface Host {
        void syncItemGuide();
        boolean clickItemGuide(MouseButtonEvent event, boolean twice);
        int itemGuideRightEdge();
    }

    private final EditBox search;
    private final BiConsumer<Entry, Boolean> selectItem;
    private List<Entry> entries;
    private final Screen owner;
    private ItemGridLayout bounds;
    private int page;
    private int pressedButton = -1;
    private Entry pressedItem;
    private SlotWidget pressedSlot;
    private boolean draggingSearch;
    private boolean openingChild;


    public InventoryOverlay(Screen owner) {
        this(owner, new EditBox(Minecraft.getInstance().font, 60, 18, Component.literal("Search items")), null);
    }

    InventoryOverlay(Screen owner, EditBox search, BiConsumer<Entry, Boolean> selectItem) {
        this.owner = owner;
        this.search = search;
        this.selectItem = selectItem == null ? this::showItem : selectItem;
        search.setMaxLength(80);
        search.setTextColor(WHITE);
        search.setResponder(this::filter);
        filter("");
    }

    private void filter(String query) {
        entries = ItemCatalog.search(query);
        page = 0;
    }

    public void resetInput() {
        pressedButton = -1;
        pressedSlot = null;
        pressedItem = null;
        draggingSearch = false;
        focusSearch(false);
    }

    public void layoutInventory(int left, int top, boolean book, boolean effects) {
        layout(ItemGridLayout.inventory(owner.width, owner.height, left, top, book, effects));
    }

    public int rightEdge() {
        return bounds == null || bounds.rows() == 0 ? owner.width : bounds.x() - 3;
    }

    void layout(ItemGridLayout next) {
        bounds = next;
        if (bounds == null || bounds.rows() == 0) {
            resetInput();
            return;
        }
        page = Math.min(page, pages() - 1);
        int inset = owner instanceof Browser ? 49 : 3;
        int fieldWidth = bounds.width() - inset - 3;
        if (search.getWidth() != fieldWidth || search.getX() != bounds.x() + inset || search.getY() != bounds.searchY() + 1) {
            String hint = fieldWidth >= 80 ? "Search items" : fieldWidth >= 46 ? "Search" : "?";
            search.setHint(Component.literal(hint).withColor(MUTED));
            search.setWidth(fieldWidth);
            search.setX(bounds.x() + inset);
            search.setY(bounds.searchY() + 1);
        }
    }

    public void render(GuiGraphicsExtractor g) {
        if (bounds == null || bounds.rows() == 0) {
            if (bounds != null) {
                boolean hover = bounds.contains(g.mouseX(), g.mouseY());
                g.fill(bounds.x(), bounds.y(), bounds.x() + bounds.width(), bounds.y() + bounds.height(), hover ? HOT : DARK);
                g.text(Minecraft.getInstance().font, "Items", bounds.x() + 7, bounds.y() + 5, GOLD, false);
            }
            return;
        }
        drawGrid(g);
    }

    private void drawGrid(GuiGraphicsExtractor g) {
        var client = Minecraft.getInstance();
        int x = bounds.x(), y = bounds.y(), width = bounds.width();
        page = Math.min(page, pages() - 1);
        g.fill(x, y, x + width, y + bounds.height(), BASE);
        g.fill(x + 1, y + 1, x + width - 1, y + HEADER, BAR);
        g.fill(x, y, x + width, y + 1, EDGE);
        g.fill(x, bounds.searchY(), x + width, y + bounds.height(), BAR);
        g.fill(x, bounds.searchY(), x + width, bounds.searchY() + 1, EDGE);
        g.fill(x, y + bounds.height() - 1, x + width, y + bounds.height(), EDGE);
        search.extractRenderState(g);
        Entry hovered = at(g.mouseX(), g.mouseY());
        int start = page * bounds.capacity();
        int end = Math.min(entries.size(), start + bounds.capacity());
        for (int i = start; i < end; i++) {
            Entry item = entries.get(i);
            int px = bounds.cellX(i - start);
            int py = bounds.cellY(i - start);
            g.fill(px, py, px + CELL - 1, py + CELL - 1, item == hovered ? HOT : ROW);
            var pose = g.pose();
            pose.pushMatrix();
            pose.translate(px + 2, py + 2);
            pose.scale((CELL - 4) / 16f);
            ItemIcons.draw(g, item, 0, 0);
            pose.popMatrix();
            int color = ItemIcons.color(item);
            if (color != SILVER) g.fill(px, py + CELL - 2, px + CELL - 1, py + CELL - 1, color);
        }
        if (entries.isEmpty()) {
            String empty = width >= 86 ? "No matches" : width >= 46 ? "None" : "–";
            g.text(client.font, empty, x + (width - client.font.width(empty)) / 2, y + HEADER + 6, MUTED, false);
        }
        int footer = bounds.pagerY() + 7;
        String label = (page + 1) + (width >= 86 ? " / " : "/") + pages();
        if (client.font.width(label) > width - 36) label = width < 46 ? "" : Integer.toString(page + 1);
        int direction = bounds.directionAt(g.mouseX(), g.mouseY());
        if (direction != 0 && (direction < 0 ? page > 0 : page + 1 < pages())) {
            int left = direction < 0 ? x + 1 : x + width - CELL;
            g.fill(left, y + 1, left + CELL - 1, y + HEADER - 1, HOT);
        }
        g.text(client.font, "<", x + Math.min(8, width / 4 - 2), footer, page > 0 ? GOLD : EDGE, false);
        g.text(client.font, label, x + (width - client.font.width(label)) / 2, footer, SILVER, false);
        g.text(client.font, ">", x + width - Math.min(8, width / 4 - 2) - 6, footer, page + 1 < pages() ? GOLD : EDGE, false);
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

        var font = Minecraft.getInstance().font;
        int width = Math.min(180, owner.width - 28);
        String fact = "";
        if (!item.mines().isEmpty()) fact = item.mines().getFirst();
        else if (!item.recipes().isEmpty() && !item.recipes().getFirst().station().isBlank()) {
            fact = "Craft at " + item.recipes().getFirst().station();
        } else if (!item.sources().isEmpty()) fact = item.sources().getFirst();
        else if (!item.facts().isEmpty()) fact = item.facts().getFirst();
        if (!fact.isBlank()) {
            String summary = font.plainSubstrByWidth(fact, width);
            if (!summary.equals(fact)) summary = font.plainSubstrByWidth(fact, width - font.width("…")) + "…";
            lines.add(Component.literal(summary).withColor(MINT));
        }
        for (String line : ItemText.preview(item.description(), width, font::width)) {
            lines.add(Component.literal(line).withColor(SILVER));
        }
        String actions = item.recipes().isEmpty() ? "Right-click for Info" : "Left-click Recipes  ·  Right-click Info";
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
    }

    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x(), y = event.y();
        if (bounds == null || !bounds.contains(x, y)) {
            if (pressedButton == event.button()) resetInput();
            focusSearch(false);
            return false;
        }
        pressedSlot = null;
        pressedItem = null;
        pressedButton = event.button();
        draggingSearch = bounds.rows() > 0 && event.isLeftMouse() && search.isMouseOver(x, y);
        focusSearch(draggingSearch);
        if (draggingSearch) {
            search.mouseClicked(event, doubleClick);
        } else if (event.isLeftMouse() && bounds.directionAt(x, y) != 0) {
            turn(bounds.directionAt(x, y));
        } else {
            Entry entry = at(x, y);
            if (entry != null && (event.isLeftMouse() || event.isRightMouse())) {
                selectItem.accept(entry, event.isLeftMouse());
            } else if (bounds.rows() == 0 && event.isLeftMouse()) {
                open(new Browser(owner, search.getValue(), page));
            }
        }
        return true;
    }

    public boolean mouseReleased(MouseButtonEvent event) {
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
        return true;
    }

    public boolean startSlotLookup(SlotWidget slot, MouseButtonEvent event) {
        if (!event.hasAltDown() || !(event.isLeftMouse() || event.isRightMouse()) || (pressedButton != -1 && pressedButton != event.button()) ||
                slot == null || !slot.isMouseOver(event.x(), event.y())) return false;
        var entry = ItemIcons.fromStack(slot.slot().getItem());
        if (entry == null) return false;
        draggingSearch = false;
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
            Minecraft.getInstance().gui.setScreen(child);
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
        if (bounds == null || bounds.rows() == 0 || !bounds.contains(x, y) || vertical == 0) {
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
        private final InventoryOverlay grid = new InventoryOverlay(this);
        private MenuButton back;

        Browser(Screen parent, String query, int page) {
            super(Component.literal("Items"));
            this.parent = parent;
            grid.search.setValue(query);
            grid.page = page;
        }

        @Override public boolean isPauseScreen() { return false; }
        @Override public boolean isInputCaptured() { return true; }

        @Override protected void init() {
            grid.layout(ItemGridLayout.browser(width, height));
            int left = grid.bounds.x() + 3;
            int top = grid.bounds.searchY() + 1;
            back = addRenderableWidget(MenuButton.mapAction(font, left, top, 42, "Back", this::onClose));
            grid.focusSearch(true);
        }

        @Override public void extractRenderState(GuiGraphicsExtractor g) {
            grid.drawGrid(g);
            super.extractRenderState(g);
        }

        @Override public void removed() {
            grid.resetInput();
            super.removed();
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
