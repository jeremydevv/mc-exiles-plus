package dev.jeremydevv.exilesplus.items;

/** Pixel geometry shared by drawing and input. A zero-row layout is the compact opener. */
record ItemGridLayout(int x, int y, int width, int rows, int height) {
    static final int CELL = 20;
    static final int HEADER = 23;
    static final int FOOTER = 21;
    private static final int GAP = 3;
    private static final int INVENTORY_WIDTH = 176;
    private static final int MIN_PANEL = 30;
    private static final int BUTTON_WIDTH = 42;
    private static final int BUTTON_HEIGHT = 18;

    static ItemGridLayout inventory(int width, int height, int left, int top, boolean book, boolean effects) {
        int right = left + INVENTORY_WIDTH;
        // A narrow recipe book covers the inventory and may extend beyond its right edge.
        if (book && width < 379) right = Math.max(right, (width - 147) / 2 + 147);
        int available = width - right - GAP;
        // Leave enough width for a one-column guide before reserving room for effects.
        if (effects && available >= MIN_PANEL + 34) {
            available -= available >= 171 ? 122 : 34;
        }
        int panel = Math.min(12 * CELL + 2 * GAP, available);
        int rows = (height - HEADER - FOOTER) / CELL;
        if (panel >= MIN_PANEL && rows > 0) {
            return new ItemGridLayout(width - panel, 0, panel, rows, height);
        }
        if (available >= BUTTON_WIDTH) {
            return new ItemGridLayout(width - BUTTON_WIDTH, Math.max(GAP, top), BUTTON_WIDTH, 0, BUTTON_HEIGHT);
        }
        if (top >= BUTTON_HEIGHT + GAP) {
            return new ItemGridLayout(width - BUTTON_WIDTH, top - BUTTON_HEIGHT - GAP, BUTTON_WIDTH, 0, BUTTON_HEIGHT);
        }
        return null;
    }

    static ItemGridLayout browser(int width, int height) {
        int columns = Math.max(2, Math.min(15, (width - 18) / CELL));
        int panel = columns * CELL + 2 * GAP;
        int rows = Math.max(1, (height - HEADER - FOOTER - 12) / CELL);
        int gridHeight = HEADER + rows * CELL + FOOTER;
        return new ItemGridLayout((width - panel) / 2, (height - gridHeight) / 2, panel, rows, gridHeight);
    }

    int columns() { return (width - 2 * GAP) / CELL; }
    int capacity() { return rows * columns(); }
    int pagerY() { return y; }
    int searchY() { return y + height - FOOTER; }
    private int gridX() { return x + width - GAP - columns() * CELL; }
    private int gridY() { return y + HEADER + (searchY() - y - HEADER - rows * CELL) / 2; }
    int cellX(int offset) { return gridX() + offset % columns() * CELL; }
    int cellY(int offset) { return gridY() + offset / columns() * CELL; }
    int pages(int count) { return count == 0 || capacity() == 0 ? 1 : 1 + (count - 1) / capacity(); }

    boolean contains(double px, double py) {
        return px >= x && px < x + width && py >= y && py < y + height();
    }

    int indexAt(double px, double py, int page, int count) {
        if (rows == 0 || !contains(px, py)) return -1;
        int dx = (int) px - gridX();
        int dy = (int) py - gridY();
        if (dx < 0 || dy < 0 || dx >= columns() * CELL || dy >= rows * CELL) return -1;
        if (dx % CELL == CELL - 1 || dy % CELL == CELL - 1) return -1;
        int index = page * capacity() + dy / CELL * columns() + dx / CELL;
        return index < count ? index : -1;
    }

    int directionAt(double px, double py) {
        if (rows == 0 || !contains(px, py) || py >= pagerY() + HEADER) return 0;
        int target = Math.min(CELL, width / 2);
        if (px < x + target) return -1;
        return px >= x + width - target ? 1 : 0;
    }
}
