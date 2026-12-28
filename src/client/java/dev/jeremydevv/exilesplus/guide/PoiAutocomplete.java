package dev.jeremydevv.exilesplus.guide;

import com.mojang.blaze3d.platform.InputConstants;
import dev.jeremydevv.exilesplus.guide.PoiSearch.Choice;
import dev.jeremydevv.exilesplus.guide.PoiSearch.Kind;
import dev.jeremydevv.exilesplus.guide.PoiSearch.Results;
import dev.jeremydevv.exilesplus.poi.PoiCatalog;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import static dev.jeremydevv.exilesplus.guide.MenuArt.*;

/** Shared search controls. Completing a suggestion only changes the query, never a path or warp. */
public final class PoiAutocomplete {
    private static final Kind[] FILTERS = Kind.values();
    private static final int TABS = 17, ROW = 26, FOOT = 14;
    private static final int INK = 0xff101619, SURFACE = 0xff1b2226, SELECT = 0xff303e45;
    private EditBox field;
    private Font font;
    private Runnable refresh;
    private int x, y, width, capacity, rowHeight;
    private boolean inline, opened, writing;
    private String value = "";
    private PoiSearch.Key accepted;
    private Results results = Results.EMPTY;
    private final Cursor cursor = new Cursor();
    private String range = "";
    private Line[] lines = new Line[0];

    static final class Cursor {
        int index, start;
        void clear() { index = start = 0; }
        void move(int delta, int count, int visible) {
            if (count == 0) { clear(); return; }
            index = Math.floorMod(index + delta, count);
            start = Math.clamp(start, Math.max(0, index - visible + 1), Math.min(index, Math.max(0, count - visible)));
        }
    }

    record Line(Choice choice, String title, String detail, String count) {
        static Line of(Choice c) {
            var first = c.first();
            String context = switch (c.kind()) {
                case POI -> c.key().type();
                case MOB -> first.type();
                case ITEM -> first.layer().equals("npc") ? "Shop" : "Possible drop";
                case BLOCK -> "Mine block";
                default -> "";
            };
            if (c.kind() != Kind.POI && c.count() == 1 && !first.name().equals(c.name()))
                context = PoiNames.display(first);
            if (c.count() > 1 && c.kind() != Kind.POI) {
                for (var p : c.points()) if (!p.type().equals(first.type())) {
                    context = switch (c.kind()) {
                        case BLOCK -> "Mine block";
                        case MOB -> "Spawn sites";
                        default -> "Sources";
                    };
                    break;
                }
            }
            return new Line(c, c.name(), context, c.count() + (c.count() == 1 ? " place" : " places"));
        }
    }

    public void bind(EditBox box, Font font, int x, int y, int width, int bottom, boolean inline, Runnable refresh) {
        this.field = box;
        this.font = font;
        this.refresh = refresh;
        this.x = x;
        this.y = y;
        this.width = width;
        this.inline = inline;
        int space = bottom - y - TABS - FOOT - 1;
        rowHeight = !inline && space >= 44 && space < 2 * ROW ? 22 : ROW;
        capacity = inline ? 1 : Math.clamp(space / rowHeight, 1, 5);
        box.setMaxLength(192);
        box.setValue(value);
        box.setResponder(text -> {
            if (!writing && !text.equals(value)) change(text, null, !text.isBlank());
        });
    }

    public Results update(PoiCatalog catalog, String layer) {
        results = PoiSearch.find(catalog, value, layer, accepted);
        cursor.move(0, results.choices.size(), capacity);
        sync();
        return results;
    }

    private void change(String text, PoiSearch.Key key, boolean show) {
        value = text;
        accepted = key;
        opened = show;
        cursor.clear();
        refresh.run();
    }

    private void write(String text, PoiSearch.Key key) {
        writing = true;
        try {
            field.setValue(text);
            field.moveCursorToEnd(false);
        } finally { writing = false; }
        change(field.getValue(), key, key == null && !text.isBlank());
    }

    public String value() { return value; }
    public boolean open() { return opened; }
    public void clear() { write("", null); }
    public void select(WikiPoi point) {
        var key = PoiSearch.Key.exact(point);
        write(key.name(), key);
    }
    public void dismiss() {
        if (!opened) return;
        opened = false;
        field.setSuggestion(null);
    }
    public void expand() {
        if (!opened) {
            opened = true;
            if (accepted != null) { accepted = null; refresh.run(); }
            else sync();
        }
    }

    private void sync() {
        int n = results.choices.size();
        String suffix = null;
        if (opened && n > 0) {
            String offer = results.filter.prefix() + results.choices.get(cursor.index).completion();
            if (!value.isBlank() && offer.length() > value.length() && offer.regionMatches(true, 0, value, 0, value.length()))
                suffix = font.plainSubstrByWidth(offer.substring(value.length()),
                        Math.max(0, field.getWidth() - font.width(value) - 5));
        }
        field.setSuggestion(suffix);
        range = n < 2 ? "" : (cursor.index + 1) + " / " + n;
        lines = new Line[Math.min(capacity, n)];
        for (int i = 0; i < lines.length; i++) lines[i] = Line.of(results.choices.get(cursor.start + i));
    }

    private void move(int delta) {
        if (results.choices.isEmpty()) return;
        opened = true;
        cursor.move(delta, results.choices.size(), capacity);
        sync();
    }

    private void complete(int index) {
        Choice choice = results.choices.get(index);
        write(results.filter.prefix() + choice.completion(), choice.key());
    }

    public static boolean enter(KeyEvent event) {
        return event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER;
    }

    public boolean key(KeyEvent e, boolean uniquePlace) {
        if (!field.isFocused()) return false;
        if (opened && e.isEscape()) { dismiss(); return true; }
        if (results.choices.isEmpty()) return false;
        if (e.key() == InputConstants.KEY_UP || e.key() == InputConstants.KEY_DOWN) {
            move(e.key() == InputConstants.KEY_DOWN ? 1 : -1);
            return true;
        }
        if (opened && (e.key() == InputConstants.KEY_TAB && !e.hasShiftDown()
                || enter(e) && (!uniquePlace || results.choices.size() > 1))) {
            if (!e.repeat()) complete(cursor.index);
            return true;
        }
        return false;
    }

    public int height() {
        return !opened ? 0 : TABS + lines.length * rowHeight + (inline || lines.length == 0 ? 0 : FOOT) + 1;
    }

    public boolean contains(double mx, double my) {
        return opened && mx >= x && mx < x + width && my >= y && my < y + height();
    }

    public boolean click(MouseButtonEvent e) {
        if (!contains(e.x(), e.y())) return false;
        if (!e.isLeftMouse()) return true;
        int line = (int) e.y() - y - TABS;
        if (line < 0) {
            int column = Math.ceilDiv(((int) e.x() - x + 1) * FILTERS.length, width) - 1;
            Kind kind = FILTERS[column];
            String text = kind.prefix() + PoiSearch.Input.read(value).body();
            write(text, null);
            expand();
        } else if (!range.isEmpty() && e.x() >= x + width - 30 && (inline || line >= lines.length * rowHeight)) {
            move(e.x() < x + width - 15 ? -1 : 1);
        } else if (line / rowHeight < lines.length) complete(cursor.start + line / rowHeight);
        else if (lines.length > 0 && e.x() < x + 78) complete(cursor.index);
        return true;
    }

    public boolean scroll(double mx, double my, double delta) {
        if (!contains(mx, my)) return false;
        if (delta != 0) move(delta < 0 ? 1 : -1);
        return true;
    }

    public static int tint(Kind kind) {
        return switch (kind) {
            case MOB -> MINT;
            case ITEM -> 0xffe4b6ff;
            case BLOCK -> BLUE;
            case POI -> GOLD;
            default -> WHITE;
        };
    }

    public void render(GuiGraphicsExtractor g, Font font) {
        if (!opened) return;
        g.nextStratum();
        paint(new MenuArt.Native(font, g), g, g.mouseX(), g.mouseY());
    }

    void paint(MenuArt art, GuiGraphicsExtractor g, int mx, int my) {
        int right = x + width, bottom = y + height();
        art.fill(x - 1, y - 1, right + 1, bottom + 1, INK);
        art.fill(x, y, right, bottom, SURFACE);
        for (int i = 0; i < FILTERS.length; i++) {
            Kind kind = FILTERS[i];
            int a = x + i * width / FILTERS.length, b = x + (i + 1) * width / FILTERS.length;
            boolean current = kind == results.filter, hot = mx >= a && mx < b && my >= y && my < y + TABS;
            art.fill(a, y, b - 1, y + TABS - 1, current || hot ? SELECT : INK);
            art.centered(kind.label, (a + b) / 2, y + 8, hot || current ? tint(kind) : MUTED);
            if (current) art.fill(a, y + TABS - 2, b - 1, y + TABS - 1, tint(kind));
        }
        for (int i = 0; i < lines.length; i++) {
            int top = y + TABS + i * rowHeight, cy = top + rowHeight / 2;
            boolean hot = mx >= x && mx < right && my >= top && my < top + rowHeight;
            boolean selected = i + cursor.start == cursor.index;
            Line line = lines[i];
            Choice choice = line.choice;
            int color = tint(choice.kind());
            if (selected || hot) art.fill(x, top, right, top + rowHeight - 1, hot ? 0xff39484e : SELECT);
            if (selected) art.fill(x, top, x + 2, top + rowHeight - 1, color);
            art.fill(x + 5, cy - 10, x + 25, cy + 10, INK);
            if (g != null && (choice.kind() == Kind.MOB || choice.kind() == Kind.BLOCK)) {
                boolean block = choice.kind() == Kind.BLOCK;
                PoiImages.draw(g, choice.name(), block, x + (block ? 9 : 7), cy);
            } else if (choice.kind() == Kind.ITEM) {
                if (g == null || !PoiImages.item(g, choice.name(), x + 9, cy))
                    MenuIcon.GEM.draw(art, x + 15, cy, 1, color);
            } else art.poi(choice.first().icon(), x + 11, cy - 4, 1);
            int end = right - 6 - (inline && !range.isEmpty() ? 29 : 0);
            if (inline && width >= 244) {
                art.right("Tab", end, cy - 5, GOLD);
                art.right(range, end, cy + 6, SILVER);
                end -= Math.max(26, art.width(range) + 10);
            }
            int tag = end - art.width(choice.kind().label) - 6;
            art.fill(tag, cy - 11, end, cy, INK);
            art.text(choice.kind().label, tag + 3, cy - 5, color);
            art.text(art.fit(line.title, tag - x - 35), x + 30, cy - 5, WHITE);
            art.right(line.count, end, cy + 6, SILVER);
            art.text(art.fit(line.detail, end - art.width(line.count) - x - 36), x + 30, cy + 6, MUTED);
        }
        if (!inline && lines.length > 0) {
            art.fill(x, bottom - FOOT, right, bottom, INK);
            art.fill(x + 4, bottom - 12, x + 10 + art.width("Tab"), bottom - 1, SELECT);
            art.text("Tab", x + 7, bottom - 6, GOLD);
            art.text("Complete", x + 15 + art.width("Tab"), bottom - 6, SILVER);
            art.right(range, right - 34, bottom - 6, MUTED);
        }
        if (!range.isEmpty()) {
            int top = inline ? y + TABS : bottom - FOOT;
            for (int i = 0; i < 2; i++) {
                int left = right - 30 + i * 15;
                boolean hot = mx >= left && mx < left + 15 && my >= top && my < bottom;
                art.fill(left, top, left + 14, bottom - 1, hot ? HOT : inline ? INK : SELECT);
                (i == 0 ? MenuIcon.PREVIOUS : MenuIcon.NEXT)
                        .draw(art, left + 7, (top + bottom) / 2, 1, hot ? GOLD : SILVER);
            }
        }
    }
}
