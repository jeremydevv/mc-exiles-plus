package dev.jeremydevv.exilesplus.items;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ItemGridLayoutTest {
    private static ItemGridLayout layout(int width, boolean book, boolean effects) {
        int left = (width - 176) / 2;
        if (book && width >= 379) left += 77;
        return ItemGridLayout.inventory(width, 240, left, 37, book, effects);
    }

    @Test void inventoryUsesAvailableColumnsAtCommonGuiScales() {
        for (int width : new int[]{320, 428, 640}) {
            int left = (width - 176) / 2;
            for (boolean effects : new boolean[]{false, true}) {
                var grid = layout(width, false, effects);
                assertEquals(width == 320 ? 3 : width == 428 ? 5 : 8, grid.columns());
                assertEquals(6, grid.rows());
                assertTrue(grid.x() >= 0 && grid.x() + grid.width() <= width);
                assertTrue(grid.x() + grid.width() <= left || grid.x() >= left + 176);
                if (effects) assertTrue(grid.x() + grid.width() <= left);
            }
        }
    }

    @Test void openRecipeBookAndEffectsKeepTheirSpace() {
        var narrow = layout(320, true, true);
        assertEquals(2, narrow.columns());
        assertTrue(narrow.x() + narrow.width() <= (320 - 147) / 2 - 30);
        assertEquals(2, layout(428, true, false).columns());
        assertEquals(0, layout(428, true, true).rows());
        var wide = layout(640, true, true);
        assertTrue(wide.columns() >= 5);
        assertTrue(wide.x() + wide.width() <= (640 - 147) / 2 - 86 - 30);
        assertTrue(layout(640, true, false).x() >= 309 + 176);
    }

    @Test void fallbackOpensAFullGridWithoutCoveringInventorySlots() {
        var button = layout(256, false, false);
        assertEquals(0, button.rows());
        assertTrue(button.y() + button.height() <= 37);
        assertEquals(-1, button.indexAt(button.x(), button.y(), 0, 10));
        assertEquals(1, button.pages(10));
        var browser = ItemGridLayout.browser(256, 180);
        assertTrue(browser.columns() > 3);
        assertTrue(browser.y() >= 0 && browser.y() + browser.height() <= 180);
    }

    @Test void pageCountAndHitTargetsExcludeGuttersAndEmptyCells() {
        var grid = layout(320, false, false);
        int capacity = grid.capacity();
        assertEquals(1, grid.pages(0));
        assertEquals(1, grid.pages(capacity));
        assertEquals(2, grid.pages(capacity + 1));
        int x = grid.cellX(0), y = grid.cellY(0);
        assertEquals(0, grid.indexAt(x, y, 0, capacity));
        assertEquals(0, grid.indexAt(x + 18.9, y + 18.9, 0, capacity));
        assertEquals(-1, grid.indexAt(x + 19, y, 0, capacity));
        assertEquals(-1, grid.indexAt(x, y + 19, 0, capacity));
        assertEquals(-1, grid.indexAt(x, y - 1, 0, capacity));
        assertEquals(capacity, grid.indexAt(x, y, 1, capacity + 1));
        assertEquals(-1, grid.indexAt(x + 20, y, 1, capacity + 1));
        assertEquals(-1, grid.indexAt(x, grid.footerY(), 0, capacity));
        assertEquals(-1, grid.directionAt(grid.x(), grid.footerY()));
        assertEquals(1, grid.directionAt(grid.x() + grid.width() - 1, grid.footerY()));
        assertEquals(0, grid.directionAt(grid.x() + grid.width(), grid.footerY()));
        assertEquals(0, grid.directionAt(grid.x() + 30, grid.footerY()));
    }
}
