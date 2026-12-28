package dev.jeremydevv.exilesplus.items;

/** Pixel geometry shared by drawing and input. A zero-row layout is the compact opener. */
record ItemGridLayout(int x, int y, int width, int rows) {
    static final int CELL = 20;
    static final int HEADER = 23;
    static final int FOOTER = 21;
    private static final int GAP = 3;
    private static final int INVENTORY_WIDTH = 176;
    private static final int BOOK_WIDTH = 147;
    private static final int BOOK_TAB_WIDTH = 30;
    private static final int BOOK_OFFSET = 86;
    private static final int BUTTON_WIDTH = 42;
    private static final int BUTTON_HEIGHT = 18;

    static ItemGridLayout inventory(int width, int height, int left, int top, boolean book, boolean effects) {
        // Vanilla centers its recipe book over the inventory below 379 pixels.
        boolean narrowBook = book && width < 379;
        int right = left + INVENTORY_WIDTH;
        int space = width - right;
        if (effects && space >= 34) right += space >= 122 ? 122 : 34;
        int bookLeft = (width - BOOK_WIDTH) / 2 - (narrowBook ? 0 : BOOK_OFFSET);
        int leftEdge = book ? bookLeft - BOOK_TAB_WIDTH : left;
        int leftSpace = leftEdge - GAP;
        int rightSpace = width - right - GAP;
        boolean useLeft = leftSpace > rightSpace;
        int available = Math.max(leftSpace, rightSpace);
        int columns = Math.min(8, (available - 2 * GAP) / CELL);
        int rows = Math.min(6, (height - 2 * GAP - HEADER - FOOTER) / CELL);
        if (columns >= 2 && rows > 0) {
            int panel = columns * CELL + 2 * GAP;
            int x = useLeft ? leftEdge - GAP - panel : right + GAP;
            return centered(x, height, panel, rows);
        }
        if (available >= BUTTON_WIDTH) {
            int x = useLeft ? leftEdge - GAP - BUTTON_WIDTH : right + GAP;
            return new ItemGridLayout(x, Math.max(GAP, top), BUTTON_WIDTH, 0);
        }
        if (top >= BUTTON_HEIGHT + GAP) {
            return new ItemGridLayout(left, top - BUTTON_HEIGHT - GAP, BUTTON_WIDTH, 0);
        }
        return null;
    }

    static ItemGridLayout browser(int width, int height) {
        int columns = Math.max(2, Math.min(15, (width - 18) / CELL));
        int panel = columns * CELL + 2 * GAP;
        int rows = Math.max(1, (height - HEADER - FOOTER - 12) / CELL);
        return centered((width - panel) / 2, height, panel, rows);
    }

    private static ItemGridLayout centered(int x, int height, int width, int rows) {
        return new ItemGridLayout(x, (height - HEADER - rows * CELL - FOOTER) / 2, width, rows);
    }

    int columns() { return (width - 2 * GAP) / CELL; }
    int capacity() { return rows * columns(); }
    int height() { return rows == 0 ? BUTTON_HEIGHT : HEADER + rows * CELL + FOOTER; }
    int cellX(int offset) { return x + GAP + offset % columns() * CELL; }
    int cellY(int offset) { return y + HEADER + offset / columns() * CELL; }
    int pages(int count) { return count == 0 || capacity() == 0 ? 1 : 1 + (count - 1) / capacity(); }
    int footerY() { return y + height() - FOOTER; }

    boolean contains(double px, double py) {
        return px >= x && px < x + width && py >= y && py < y + height();
    }

    int indexAt(double px, double py, int page, int count) {
        if (rows == 0 || !contains(px, py)) return -1;
        int dx = (int) px - x - GAP;
        int dy = (int) py - y - HEADER;
        if (dx < 0 || dy < 0 || dx >= columns() * CELL || dy >= rows * CELL) return -1;
        if (dx % CELL == CELL - 1 || dy % CELL == CELL - 1) return -1;
        int index = page * capacity() + dy / CELL * columns() + dx / CELL;
        return index < count ? index : -1;
    }

    int directionAt(double px, double py) {
        if (rows == 0 || !contains(px, py) || py < footerY()) return 0;
        if (px < x + CELL) return -1;
        return px >= x + width - CELL ? 1 : 0;
    }
}
