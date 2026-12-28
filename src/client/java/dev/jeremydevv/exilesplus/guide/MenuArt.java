package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.guide.MenuLayout.Box;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;

/** Shared pixel art for the category menu, place browser and in-game map. */
public abstract class MenuArt {
    public static final int BASE = 0xa6171b1c, BAR = 0x781a2020, PANEL = 0x9c252d2d, ROW = 0x72313938;
    public static final int HOT = 0xd6424945, EDGE = 0x605e6966, DARK = 0x94121617;
    public static final int WHITE = 0xfff5f3ea, SILVER = 0xffd2d8d1, MUTED = 0xffbac4bc;
    public static final int GOLD = 0xffe9c77f, MINT = 0xffa4d8ad, BLUE = 0xff8edfff, CORAL = 0xffff9581;

    static final int PURPLE = 0xffcf9cff;

    // Minecraft binds item components on world entry. Title-screen previews use menu art.
    static boolean hasWorld() {
        var client = net.minecraft.client.Minecraft.getInstance();
        return client != null && client.level != null;
    }

    abstract void fill(int x, int y, int right, int bottom, int color);
    abstract void badge(MenuBadge badge, int x, int y);
    abstract int width(String value);
    abstract String fit(String value, int maximum);
    abstract void poi(String key, int x, int y, int scale);
    abstract void label(String value, int x, int y, int color, int scale);

    static final class Native extends MenuArt {
        private final Font font;
        private final GuiGraphicsExtractor g;
        Native(Font font, GuiGraphicsExtractor g) { this.font = font; this.g = g; }
        @Override void fill(int x, int y, int right, int end, int color) { g.fill(x, y, right, end, color); }
        @Override void badge(MenuBadge badge, int x, int y) {
            g.blitSprite(GuiPipeline.TEXTURED, badge.sprite, x, y, MenuBadge.SIZE, MenuBadge.SIZE);
        }
        @Override int width(String value) { return font.width(value); }
        @Override String fit(String value, int max) { return WaypointHud.clip(font, value, max); }
        @Override void poi(String key, int x, int y, int scale) {
            var pose = g.pose();
            pose.pushMatrix();
            try {
                pose.translate(x, y).scale(scale);
                PoiIcon.forKey(key).draw(g, font, key, 0, 0);
            } finally { pose.popMatrix(); }
        }
        @Override void label(String value, int x, int y, int color, int scale) {
            if (scale == 1) {
                g.text(font, value, x, y, color, false);
                return;
            }
            var pose = g.pose();
            pose.pushMatrix();
            try {
                pose.translate(x, y).scale(scale);
                g.text(font, value, 0, 0, color, false);
            } finally {
                pose.popMatrix();
            }
        }
    }

    void rect(Box b, int color) { fill(b.x(), b.y(), b.right(), b.bottom(), color); }
    void text(String value, int x, int cy, int color) { label(value, x, cy - 4, color, 1); }
    void right(String value, int end, int cy, int color) { text(value, end - width(value), cy, color); }
    void centered(String value, int cx, int cy, int color) { text(value, cx - width(value) / 2, cy, color); }

    private int brand(int left, int cy) {
        MenuIcon.LANTERN.draw(this, left + 12, cy, 1, SILVER);
        int x = left + 24;
        text("Exiles", x, cy, WHITE);
        text("+", x + width("Exiles"), cy, GOLD);
        return x + width("Exiles+") + 8;
    }

    public static void sectionHeader(Font font, GuiGraphicsExtractor graphics, int left, int cy, String title, int right) {
        MenuArt art = new Native(font, graphics);
        int divider = art.brand(left, cy);
        art.fill(divider, cy - 4, divider + 1, cy + 4, EDGE);
        art.text(art.fit(title, Math.max(0, right - divider - 8)), divider + 8, cy, SILVER);
    }

    void frame(MenuLayout l, String section, boolean nested, boolean path, boolean connected) {
        Box p = l.panel();
        rect(p, BASE);
        fill(p.x(), l.top() - 1, p.right(), l.top(), EDGE);
        int cy = p.y() + l.header() / 2;
        int x = brand(p.x(), cy);
        int end = path ? l.stop(nested).x() - l.gap() : nested ? p.right() - l.gap() : l.close().x() - l.gap();
        if (!section.isEmpty()) {
            fill(x, cy - 4, x + 1, cy + 4, EDGE);
            x += 8;
            text(fit(section, end - x), x, cy, SILVER);
            x += width(section);
        }
        if (!path && !connected && x + width("Offline") + 8 <= end) right("Offline", end, cy, MUTED);
    }

    void sectionTile(Box b, MenuIcon icon, String title, boolean hot) {
        tileSurface(b, hot);
        int color = icon == MenuIcon.COMPASS ? GOLD : icon == MenuIcon.GEM ? MINT : SILVER;
        icon.draw(this, b.cx(), b.cy() - 6, 2, color);
        centered(fit(title, b.w() - 6), b.cx(), b.cy() + 11, WHITE);
    }

    void tile(Box b, MenuBadge icon, String name, String sub, boolean hot) {
        tileSurface(b, hot);
        badge(icon, b.x() + 15 - MenuBadge.SIZE / 2, b.cy() - MenuBadge.SIZE / 2);
        int x = b.x() + 30, room = b.right() - 4 - x;
        text(fit(name, room), x, b.cy() - 6, WHITE);
        text(fit(sub, room), x, b.cy() + 6, MUTED);
    }

    void tileSurface(Box b, boolean hot) {
        rect(b, hot ? HOT : ROW);
        if (hot) fill(b.x(), b.y(), b.x() + 2, b.bottom(), GOLD);
    }

    enum End { OPEN, ON, OFF, VALUE, ACTION }

    void feature(Box b, MenuIcon icon, int color, String title, String description, End end, String value,
                 boolean hot, boolean active) {
        boolean small = b.w() < 260 || b.h() < 43;
        int cy = b.cy(), pad = small ? 7 : 11;
        rect(b, hot ? HOT : ROW);
        fill(b.x(), b.y(), b.right(), b.y() + 1, hot ? 0xff8b9aad : EDGE);
        if (hot) fill(b.x(), b.y(), b.x() + 2, b.bottom(), color);
        int size = small ? 20 : 30;
        Box tile = new Box(b.x() + pad, cy - size / 2, size, size);
        rect(tile, BAR);
        icon.draw(this, tile.cx(), cy, small ? 1 : 2, active ? color : MUTED);
        int x = tile.right() + pad, right = b.right() - pad, limit;
        switch (end) {
            case ON, OFF -> {
                boolean on = end == End.ON;
                toggle(right - 12, cy, on, hot);
                limit = right - 30;
                if (b.w() >= 295) {
                    right(on ? "On" : "Off", limit, cy, on ? MINT : MUTED);
                    limit -= 23;
                }
            }
            case OPEN -> {
                MenuIcon.NEXT.draw(this, right - 4, cy, 1, hot ? WHITE : MUTED);
                limit = right - 13;
            }
            case VALUE, ACTION -> {
                String shown = fit(value, Math.max(26, b.w() / 3 - 10));
                int length = width(shown) + 12;
                rect(new Box(right - length, cy - 9, length, 18), hot ? DARK : BAR);
                centered(shown, right - length / 2, cy, active ? GOLD : MUTED);
                limit = right - length - pad;
            }
            default -> throw new IllegalStateException();
        }
        boolean twoLines = b.h() >= 30;
        text(fit(title, limit - x), x, cy - (twoLines ? 6 : 0), active ? WHITE : SILVER);
        if (twoLines) text(fit(description, limit - x), x, cy + 6, hot ? SILVER : MUTED);
    }

    void toggle(int cx, int cy, boolean on, boolean hot) {
        fill(cx - 9, cy - 3, cx + 9, cy + 4, on ? 0xff44684f : 0xff57605e);
        int x = on ? cx + 2 : cx - 8;
        fill(x, cy - 2, x + 6, cy + 3, hot ? WHITE : on ? MINT : SILVER);
    }

    void action(Box b, MenuIcon icon, String name, boolean hot, boolean active, int accent) {
        rect(b, hot && active ? HOT : PANEL);
        int ink = active ? hot ? WHITE : accent : 0xff738092;
        if (hot && active) fill(b.x(), b.bottom() - 1, b.right(), b.bottom(), accent);
        if (name.isEmpty()) icon.draw(this, b.cx(), b.cy(), 1, ink);
        else {
            String label = fit(name, b.w() - (icon == null ? 6 : 19));
            int left = b.cx() - (width(label) + (icon == null ? 0 : 14)) / 2;
            if (icon != null) icon.draw(this, left + 4, b.cy(), 1, ink);
            text(label, left + (icon == null ? 0 : 14), b.cy(), ink);
        }
    }
}
