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
        for (int width : new int[]{320, 428, 640, 960}) {
            int right = (width + 176) / 2;
            for (boolean effects : new boolean[]{false, true}) {
                var grid = layout(width, false, effects);
                assertEquals(width, grid.x() + grid.width());
                int reserved = effects ? (width <= 428 ? 34 : 122) : 0;
                assertTrue(grid.x() >= right + reserved + 3 || grid.y() + grid.height() <= 37);
                if (grid.rows() > 0) {
                    assertEquals(0, grid.y());
                    assertEquals(240, grid.height());
                    assertEquals(10, grid.rows());
                    assertEquals(Math.min(6, (width - right - reserved - 9) / 18), grid.columns());
                }
            }
        }
    }

    @Test void openRecipeBookAndEffectsKeepTheirSpace() {
        for (int width : new int[]{320, 428, 640}) {
            for (boolean effects : new boolean[]{false, true}) {
                var grid = layout(width, true, effects);
                assertEquals(width, grid.x() + grid.width());
                int right = (width + 176) / 2 + (width >= 379 ? 77 : 0);
                int reserved = effects && width != 428 ? 34 : 0;
                assertTrue(grid.x() >= right + reserved + 3 || grid.y() + grid.height() <= 37);
                assertEquals(10, grid.rows());
                assertEquals(0, grid.y());
                assertEquals(240, grid.height());
                assertEquals(width - 3, grid.cellX(grid.columns() - 1) + ItemGridLayout.CELL);
            }
        }
    }

    @Test void compactSidebarKeepsBothPagerButtonsAndSearchAccessible() {
        var grid = layout(320, false, true);
        assertEquals(1, grid.columns());
        assertEquals(-1, grid.directionAt(grid.x(), grid.pagerY()));
        assertEquals(1, grid.directionAt(319, grid.pagerY()));
        assertEquals(0, grid.directionAt(319, grid.searchY()));
        assertEquals(-1, grid.indexAt(grid.cellX(0), grid.searchY(), 0, 100));
        assertTrue(grid.cellY(grid.capacity() - 1) + ItemGridLayout.CELL <= grid.searchY());
    }

    @Test void narrowInventoryKeepsOneColumnEvenWithEffects() {
        for (boolean effects : new boolean[]{false, true}) {
            var grid = layout(256, false, effects);
            assertEquals(1, grid.columns());
            assertEquals(0, grid.y());
            assertEquals(240, grid.height());
            assertEquals(253, grid.cellX(0) + ItemGridLayout.CELL);
            assertTrue(grid.x() >= 216 + 3);
        }
    }

    @Test void fallbackOpensAFullGridWithoutCoveringInventorySlots() {
        var button = layout(240, false, true);
        assertEquals(0, button.rows());
        assertTrue(button.y() + button.height() <= 37);
        assertEquals(-1, button.indexAt(button.x(), button.y(), 0, 10));
        assertEquals(1, button.pages(10));
        var browser = ItemGridLayout.browser(256, 180);
        assertEquals(13, browser.columns());
        assertEquals(15, ItemGridLayout.browser(640, 240).columns());
        assertTrue(browser.y() >= 0 && browser.y() + browser.height() <= 180);
    }

    @Test void wideSidebarUsesSixColumnsAndKeepsTheLastCellAtTheRightEdge() {
        var grid = layout(960, false, false);
        assertEquals(18, ItemGridLayout.CELL);
        assertEquals(6, grid.columns());
        assertEquals(10, grid.rows());
        assertEquals(60, grid.capacity());
        assertEquals(960, grid.x() + grid.width());
        assertEquals(957, grid.cellX(5) + ItemGridLayout.CELL);
        assertEquals(18, grid.cellX(1) - grid.cellX(0));
        assertEquals(18, grid.cellY(6) - grid.cellY(0));
        int last = grid.capacity() - 1;
        int x = grid.cellX(last), y = grid.cellY(last);
        assertEquals(last, grid.indexAt(x + 16.9, y + 16.9, 0, grid.capacity()));
        assertEquals(-1, grid.indexAt(x + 17, y, 0, grid.capacity()));
        assertEquals(-1, grid.indexAt(x, y + 17, 0, grid.capacity()));
        assertEquals(-1, grid.indexAt(957, y, 0, grid.capacity()));
    }

    @Test void pageCountAndHitTargetsExcludeGuttersAndEmptyCells() {
        var grid = layout(320, false, false);
        int capacity = grid.capacity();
        assertEquals(1, grid.pages(0));
        assertEquals(1, grid.pages(capacity));
        assertEquals(2, grid.pages(capacity + 1));
        int x = grid.cellX(0), y = grid.cellY(0);
        assertEquals(0, grid.indexAt(x, y, 0, capacity));
        assertEquals(0, grid.indexAt(x + 16.9, y + 16.9, 0, capacity));
        assertEquals(-1, grid.indexAt(x + 17, y, 0, capacity));
        assertEquals(-1, grid.indexAt(x, y + 17, 0, capacity));
        assertEquals(-1, grid.indexAt(x, y - 1, 0, capacity));
        assertEquals(-1, grid.indexAt(x - 1, y, 0, capacity));
        assertEquals(1, grid.indexAt(x + 18, y, 0, capacity));
        assertEquals(grid.columns(), grid.indexAt(x, y + 18, 0, capacity));
        assertEquals(capacity, grid.indexAt(x, y, 1, capacity + 1));
        assertEquals(-1, grid.indexAt(x + 18, y, 1, capacity + 1));
        assertEquals(-1, grid.indexAt(x, grid.pagerY(), 0, capacity));
        assertEquals(-1, grid.directionAt(grid.x(), grid.pagerY()));
        assertEquals(1, grid.directionAt(grid.x() + grid.width() - 1, grid.pagerY()));
        assertEquals(0, grid.directionAt(grid.x() + grid.width(), grid.pagerY()));
        assertEquals(0, grid.directionAt(grid.x() + 30, grid.pagerY()));
    }
}
