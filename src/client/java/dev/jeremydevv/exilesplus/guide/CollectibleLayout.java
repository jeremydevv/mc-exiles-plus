package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.guide.MenuLayout.Box;

/** The same filter and list geometry is used by native buttons, keyboard focus and drawing. */
record CollectibleLayout(MenuLayout menu) {
    enum Field {
        BIOME("Biome"), TYPE("Type"), STATE("Status"), ORDER("Sort");
        final String title;
        Field(String title) { this.title = title; }
    }

    static MenuLayout fit(int w, int h) {
        // Keep space for the shared detached back button even at 320x240.
        int width = Math.min(412, w - 35), height = Math.min(298, h - 10);
        return new MenuLayout(new Box(Math.max(30, (w - width) / 2), (h - height) / 2, width, height));
    }

    private int left() { return menu.panel().x() + menu.gap(); }
    private int right() { return menu.panel().right() - menu.gap(); }
    private int top() { return menu.top() + 4; }
    private int width() { return right() - left(); }
    Box journey() { return new Box(right() - 102, top(), 102, 22); }
    Box sync() { return new Box(journey().x() - 56, top(), 52, 22); }
    Box progress() { return new Box(left(), top(), sync().x() - left() - 9, 22); }

    Box field(Field f) {
        int free = width() - 12;
        int biome = Math.round(free * .246f);
        int type = Math.round(free * .302f);
        int state = (free - biome - type) / 2;
        int y = top() + 26;
        return switch (f) {
            case BIOME -> new Box(left(), y, biome, 28);
            case TYPE -> new Box(left() + biome + 4, y, type, 28);
            case STATE -> new Box(left() + biome + type + 8, y, state, 28);
            case ORDER -> new Box(left() + biome + type + state + 12, y, free - biome - type - state, 28);
        };
    }

    int listTop() { return top() + 58; }
    int listBottom() { return menu.previousPage().y() - 3; }
    int rows() { return Math.max(1, (listBottom() - listTop() + 2) / 29); }
    Box row(int index) {
        int span = listBottom() - listTop() + 2;
        int y = listTop() + index * span / rows();
        return new Box(left(), y, width(), listTop() + (index + 1) * span / rows() - y - 2);
    }
    Box path(int index) {
        Box row = row(index);
        return new Box(row.x(), row.y(), row.w() - 67, row.h());
    }
    Box mark(int index) {
        Box row = row(index);
        return new Box(row.right() - 66, row.y(), 66, row.h());
    }
    Box reset() {
        int w = width() < 340 ? 52 : 90;
        return new Box(menu.nextPage().x() - w - 5, menu.previousPage().y(), w, 20);
    }

    int optionHeight() { return Math.clamp((menu.bottom() - listTop() - 1) / 8, 16, 23); }
    int capacity() { return Math.min(9, (menu.bottom() - listTop() - 1) / optionHeight()); }
    Box popup(Field f, int count) {
        int w = switch (f) {
            case BIOME, TYPE -> width() < 340 ? width() : 278;
            case STATE, ORDER -> Math.max(112, field(f).w());
        };
        int x = Math.min(field(f).x(), right() - w);
        return new Box(x, listTop() - 3, w, Math.min(count, capacity()) * optionHeight() + 2);
    }
    Box option(Field f, int count, int index) {
        var b = popup(f, count);
        return new Box(b.x() + 1, b.y() + 1 + index * optionHeight(), b.w() - 2, optionHeight());
    }
}
