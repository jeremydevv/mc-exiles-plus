package dev.jeremydevv.exilesplus.guide;

/** Coordinates are Minecraft GUI pixels, independent of window backing scale. */
record MenuLayout(Box panel) {
    private static final int GAP = 5, HEADER = 26, CONTROL = 20;
    private static final int BACK_GUTTER = CONTROL + GAP;

    record Box(int x, int y, int w, int h) {
        int right() { return x + w; }
        int bottom() { return y + h; }
        int cx() { return x + w / 2; }
        int cy() { return y + h / 2; }
        Box inset(int by) { return new Box(x + by, y + by, w - 2 * by, h - 2 * by); }

        Box cell(int index, int columns, int rows) {
            int col = index % columns, row = index / columns;
            int left = x + col * (w + GAP) / columns, top = y + row * (h + GAP) / rows;
            int right = x + (col + 1) * (w + GAP) / columns - GAP;
            int bottom = y + (row + 1) * (h + GAP) / rows - GAP;
            return new Box(left, top, right - left, bottom - top);
        }
    }

    static MenuLayout home(int width, int height) {
        return centered(width, height, 180, HEADER + 2 * 38 + 3 * GAP, 0, GAP + CONTROL);
    }

    static MenuLayout misc(int width, int height) {
        return centered(width, height, 284, HEADER + 3 * 36 + 4 * GAP, BACK_GUTTER, 0);
    }

    static MenuLayout warnings(int width, int height) {
        return centered(width, height, 284, HEADER + 36 + 2 * GAP, BACK_GUTTER, 0);
    }

    static MenuLayout tweaks(int width, int height) {
        return centered(width, height, 316, HEADER + 2 * 36 + 3 * GAP, BACK_GUTTER, 0);
    }

    static MenuLayout turbo(int width, int height) {
        return centered(width, height, 284, HEADER + 3 * 36 + 4 * GAP, BACK_GUTTER, 0);
    }

    static MenuLayout navigation(int width, int height) {
        return centered(width, height, 294, HEADER + 3 * 37 + 4 * GAP, BACK_GUTTER, 0);
    }

    static MenuLayout settingsPage(int width, int height) {
        return settingsPage(width, height, 184);
    }

    static MenuLayout generalSettings(int width, int height) {
        return settingsPage(width, height, HEADER + 3 * 36 + 4 * GAP);
    }

    static MenuLayout updates(int width, int height) {
        return centered(width, height, 316, HEADER + 3 * 40 + 4 * GAP, BACK_GUTTER, 0);
    }

    static MenuLayout settingsPage(int width, int height, int targetHeight) {
        return centered(width, height, 284, targetHeight, BACK_GUTTER, 0);
    }

    static MenuLayout chat(int width, int height) {
        return centered(width, height, 354, 206, BACK_GUTTER, CONTROL);
    }

    static MenuLayout fit(int width, int height) {
        return centered(width, height, 354, 216, BACK_GUTTER, 0);
    }

    private static MenuLayout centered(int width, int height, int targetW, int targetH, int leftGutter, int footer) {
        int w = Math.min(width - 2 * GAP - leftGutter, targetW);
        int h = Math.min(height - 2 * GAP - footer, targetH);
        int x = Math.max(GAP + leftGutter, (width - w) / 2);
        return new MenuLayout(new Box(x, (height - h - footer) / 2, w, h));
    }

    int gap() { return GAP; }
    int header() { return HEADER; }
    int top() { return panel.y() + HEADER; }
    int bottom() { return panel.bottom(); }
    Box back() { return new Box(panel.x() - GAP - CONTROL, panel.y(), CONTROL, CONTROL); }
    Box close() { return new Box(panel.right() - GAP - CONTROL, panel.y() + (HEADER - CONTROL) / 2, CONTROL, CONTROL); }
    Box stop(boolean nested) {
        int right = nested ? close().right() : close().x() - GAP;
        return new Box(right - 72, close().y(), 72, CONTROL);
    }
    Box settings() { return new Box(panel.right() - 74, bottom() + GAP, 74, CONTROL); }
    Box updateAction() { return new Box(panel.x(), settings().bottom() + GAP, panel.w(), CONTROL); }
    Box previousPage() { return new Box(panel.x() + GAP, bottom() - GAP - CONTROL, CONTROL, CONTROL); }
    Box nextPage() { return new Box(panel.right() - GAP - CONTROL, previousPage().y(), CONTROL, CONTROL); }

    Box tile(int index, int columns, int rows) {
        return new Box(panel.x() + GAP, top() + GAP, panel.w() - 2 * GAP, bottom() - top() - 2 * GAP)
                .cell(index, columns, rows);
    }

    Box fullRow(int index, int count) { return tile(index, 1, count); }

    record WaypointControls(Box markers, Box range, Box size, Box fade, Box reset, Box preview, Box dropdown,
                            int optionHeight) {
        Box option(int index) {
            return new Box(dropdown.x() + 1, dropdown.y() + 1 + index * optionHeight, dropdown.w() - 2, optionHeight);
        }
    }

    WaypointControls waypoints(int choices) {
        int x = panel.x() + GAP, y = top() + GAP, width = panel.w() - 2 * GAP;
        var row = new Box(x, y, width, 25);
        Box markers = row.cell(0, 2, 1), range = row.cell(1, 2, 1);
        var reset = new Box(x, bottom() - GAP - 22, width, 22);
        int sliderY = row.bottom() + GAP;
        int available = reset.y() - GAP - sliderY;
        // A 36px preview fits the heading and a full-size 14px marker under it.
        boolean showPreview = available >= 2 * 26 + 2 * GAP + 36;
        int sliderH = Math.min(36, (available - GAP - (showPreview ? 36 + GAP : 0)) / 2);
        var size = new Box(x, sliderY, width, sliderH);
        var fade = new Box(x, size.bottom() + GAP, width, sliderH);
        int previewY = fade.bottom() + GAP;
        var preview = new Box(x, previewY, width, showPreview ? reset.y() - GAP - previewY : 0);
        int optionH = Math.min(CONTROL, (bottom() - range.bottom() - 3) / choices);
        var dropdown = new Box(range.x(), range.bottom() + 1, range.w(), choices * optionH + 2);
        return new WaypointControls(markers, range, size, fade, reset, preview, dropdown, optionH);
    }

    int listTop() { return top() + CONTROL + 2 * GAP; }
    int listBottom() { return bottom() - CONTROL - 2 * GAP; }
    int capacity() { return Math.clamp((listBottom() - listTop()) / 21, 1, 18); }
    Box row(int index) {
        int size = listBottom() - listTop();
        int first = index * size / capacity(), last = (index + 1) * size / capacity();
        return new Box(panel.x() + GAP, listTop() + first, panel.w() - 2 * GAP, last - first - 1);
    }
}
