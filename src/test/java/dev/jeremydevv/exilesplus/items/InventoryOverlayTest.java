package dev.jeremydevv.exilesplus.items;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import org.junit.jupiter.api.Test;

import static com.mojang.blaze3d.platform.InputConstants.*;
import static org.junit.jupiter.api.Assertions.*;

class InventoryOverlayTest {
    private record Selection(ItemCatalog.Entry item, boolean recipes) {}

    private final ItemGridLayout grid = ItemGridLayout.inventory(428, 240, 126, 37, false, false);
    private final List<Selection> selected = new ArrayList<>();
    private final Font font = new Font(null) {
        @Override public int width(FormattedText text) { return width(text.getString(Integer.MAX_VALUE)); }
        @Override public int width(String text) { return text.length() * 6; }
        @Override public String plainSubstrByWidth(String text, int n, boolean reverse) {
            return text.substring(0, Math.clamp(n / 6, 0, text.length()));
        }
        @Override public String plainSubstrByWidth(String text, int n) {
            return plainSubstrByWidth(text, n, false);
        }
    };
    private final Screen owner = new Screen(null, font, Component.literal("Inventory")) {};
    private final EditBox search = new EditBox(font, 60, 18, Component.literal("Search")) {
        // The normal widget opens the native text input manager and plays a sound.
        private boolean focused;
        @Override public boolean isFocused() { return focused; }
        @Override public void setFocused(boolean value) { focused = value; }
        @Override public boolean isMouseOver(double x, double y) {
            return x >= getX() && x < getX() + getWidth() && y >= getY() && y < getY() + getHeight();
        }
        @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
            return event.isLeftMouse() && isMouseOver(event.x(), event.y());
        }
    };
    private final InventoryOverlay overlay = new InventoryOverlay(owner, search,
            (item, recipes) -> selected.add(new Selection(item, recipes)));

    InventoryOverlayTest() {
        overlay.layout(grid);
    }

    @Test void tooltipFitsNarrowScreensAndShowsTheAvailableActions() {
        var item = new ItemCatalog.Entry("sword", "Long Sword of the Mountain", "Weapon", "Rare",
                "A long description with several lines of text and more details.", List.of(), List.of(),
                List.of(new ItemCatalog.Recipe(1, List.of(), "Forge", "")), List.of("40 Strength"), List.of());
        var lines = InventoryOverlay.tooltip(item, font, 112).stream().map(Component::getString).toList();
        assertTrue(lines.stream().allMatch(line -> font.width(line) <= 84));
        assertEquals("Long Sword of", lines.getFirst());
        assertTrue(lines.contains("40 Strength"));
        assertEquals(List.of("Left: Recipes", "Right: Info"), lines.subList(lines.size() - 2, lines.size()));

        var ore = new ItemCatalog.Entry("ore", "Ore", "", "", "", List.of(), List.of("Beehive"),
                List.of(), List.of(), List.of());
        var oreLines = InventoryOverlay.tooltip(ore, font, 320).stream().map(Component::getString).toList();
        assertEquals("Ore", oreLines.getFirst());
        assertTrue(oreLines.get(1).contains("Beehive"));
        assertEquals("Click for Info", oreLines.getLast());
    }

    @Test void shardBombTooltipKeepsStatsAndCollectorValueWithinTheLineBudget() {
        var lines = InventoryOverlay.tooltip(ItemCatalog.find("bomb_shard_bomb"), font, 320)
                .stream().map(Component::getString).toList();
        assertTrue(lines.size() <= 9);
        assertTrue(lines.stream().allMatch(line -> font.width(line) <= 180));
        assertTrue(lines.contains("Uncommon"));
        assertTrue(lines.stream().anyMatch(line -> line.contains("A–Z")));
        assertTrue(lines.stream().anyMatch(line -> line.contains("4 Radius")));
        assertTrue(lines.stream().anyMatch(line -> line.contains("3x Shard Find Chance")));
        assertTrue(lines.get(lines.size() - 2).contains("2,500"));
    }

    private static MouseButtonEvent click(int x, int y, int button) {
        return new MouseButtonEvent(x, y, new MouseButtonInfo(button, 0));
    }

    private MouseButtonEvent firstCell(int button) {
        return click(grid.cellX(0), grid.cellY(0), button);
    }

    private void pressAndRelease(MouseButtonEvent event) {
        assertTrue(overlay.mouseClicked(event, false));
        assertTrue(overlay.mouseReleased(event));
    }

    @Test void selectsOnPressAndConsumesOnlyTheMatchingRelease() {
        var left = firstCell(MOUSE_BUTTON_LEFT);
        var right = firstCell(MOUSE_BUTTON_RIGHT);
        assertTrue(overlay.mouseClicked(left, false));
        assertEquals(List.of(new Selection(ItemCatalog.all().getFirst(), true)), selected);
        assertFalse(overlay.mouseReleased(right));
        assertTrue(overlay.mouseReleased(left));
        assertFalse(overlay.mouseReleased(left));
        pressAndRelease(right);
        assertEquals(List.of(new Selection(ItemCatalog.all().getFirst(), true),
                new Selection(ItemCatalog.all().getFirst(), false)), selected);
    }

    @Test void wheelAndPagerChangeTheItemUnderTheSameCursor() {
        var cell = firstCell(MOUSE_BUTTON_LEFT);
        assertTrue(overlay.mouseScrolled(cell.x(), cell.y(), 0, -1));
        pressAndRelease(cell);
        pressAndRelease(click(grid.x() + grid.width() - 1, grid.pagerY(), MOUSE_BUTTON_LEFT));
        pressAndRelease(cell);
        pressAndRelease(click(grid.x(), grid.pagerY(), MOUSE_BUTTON_LEFT));
        pressAndRelease(cell);
        assertTrue(overlay.mouseScrolled(cell.x(), cell.y(), 0, 1));
        pressAndRelease(cell);
        var items = ItemCatalog.all();
        int capacity = grid.capacity();
        assertEquals(List.of(new Selection(items.get(capacity), true),
                new Selection(items.get(2 * capacity), true), new Selection(items.get(capacity), true),
                new Selection(items.getFirst(), true)), selected);
    }

    @Test void searchTakesFocusFiltersTheCatalogAndResetsThePage() {
        assertTrue(overlay.mouseScrolled(grid.x(), grid.y(), 0, -1));
        pressAndRelease(click(grid.x() + 8, grid.searchY() + 8, MOUSE_BUTTON_LEFT));
        assertSame(search, owner.getFocused());
        assertTrue(overlay.isFocused());
        for (char letter : "HATCHET bogged".toCharArray()) {
            assertTrue(overlay.charTyped(new CharacterEvent(letter)));
        }
        assertEquals("HATCHET bogged", search.getValue());
        assertTrue(overlay.keyPressed(new KeyEvent(KEY_ESCAPE, KEY_ESCAPE, 0, false)));
        assertFalse(overlay.isFocused());
        assertNull(owner.getFocused());
        assertFalse(overlay.charTyped(new CharacterEvent('x')));
        pressAndRelease(firstCell(MOUSE_BUTTON_LEFT));
        assertEquals(List.of(new Selection(ItemCatalog.find("bogged_hatchet"), true)), selected);
    }

    @Test void missedVanillaReleaseDoesNotBlockWheelOrAnotherButton() {
        var outside = click(grid.x() - 1, grid.cellY(0), MOUSE_BUTTON_LEFT);
        var cell = firstCell(MOUSE_BUTTON_RIGHT);
        assertFalse(overlay.mouseClicked(outside, false));
        assertTrue(overlay.mouseScrolled(cell.x(), cell.y(), 0, -1));
        pressAndRelease(cell);
        assertEquals(List.of(new Selection(ItemCatalog.all().get(grid.capacity()), false)), selected);
        assertFalse(overlay.mouseReleased(firstCell(MOUSE_BUTTON_LEFT)));
    }

    @Test void vanillaDragCrossingThePanelStaysWithVanillaAndReentryClearsCapture() {
        var outside = click(grid.x() - 1, grid.cellY(0), MOUSE_BUTTON_LEFT);
        var cell = firstCell(MOUSE_BUTTON_LEFT);
        assertFalse(overlay.mouseClicked(outside, false));
        assertFalse(overlay.mouseDragged(cell, 4, 0));
        assertFalse(overlay.mouseReleased(cell));
        assertFalse(overlay.mouseScrolled(outside.x(), outside.y(), 0, -1));
        assertTrue(selected.isEmpty());
        assertTrue(overlay.mouseClicked(cell, false));
        overlay.resetInput();
        assertFalse(overlay.mouseDragged(cell, 4, 0));
        assertFalse(overlay.mouseReleased(cell));
        pressAndRelease(firstCell(MOUSE_BUTTON_RIGHT));
        assertEquals(2, selected.size());
    }
}
