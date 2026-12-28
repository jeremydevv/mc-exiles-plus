package dev.jeremydevv.exilesplus.auction;

import java.util.regex.Pattern;

/** A single sizing pass for the area between the auction toolbar and pager. */
record AuctionLayout(int columns, int cellWidth, int cellHeight, int gap) {
    private static final Pattern MULTIPLE_PAGES = Pattern.compile("\\d+\\s*/\\s*0*(?:[2-9]|[1-9]\\d+)");
    static final int COLUMN_GAP = 4;
    static final int MIN_CARD_HEIGHT = 38;
    static final int MIN_ROW_HEIGHT = 21;

    static int browseCapacity(int count, String page) {
        return MULTIPLE_PAGES.matcher(page.strip()).matches() ? Math.max(10, count) : count;
    }

    static AuctionLayout fit(int width, int availableHeight, int count, boolean grid) {
        int columns = grid ? Math.clamp((width + COLUMN_GAP) / 120, 1, 3) : 1;
        int rows = Math.max(1, Math.ceilDiv(count, columns));
        int min = grid ? MIN_CARD_HEIGHT : MIN_ROW_HEIGHT;
        int max = grid ? 58 : 32;
        int gap = grid ? 4 : 2;
        if (rows * min + (rows - 1) * gap > availableHeight) gap = 1;
        int cellHeight = Math.clamp((availableHeight - (rows - 1) * gap) / rows, min, max);
        int cellWidth = (width - (columns - 1) * COLUMN_GAP) / columns;
        return new AuctionLayout(columns, cellWidth, cellHeight, gap);
    }
}
