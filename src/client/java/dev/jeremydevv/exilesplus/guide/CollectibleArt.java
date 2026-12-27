package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.guide.CollectibleBrowser.Row;
import dev.jeremydevv.exilesplus.guide.CollectibleLayout.Field;
import dev.jeremydevv.exilesplus.guide.MenuLayout.Box;
import dev.jeremydevv.exilesplus.poi.CollectibleKind;
import dev.jeremydevv.exilesplus.poi.CollectibleKind.Region;
import static dev.jeremydevv.exilesplus.guide.MenuArt.*;

final class CollectibleArt {
    private static final int SKY = 0xff9cdaff, LEAF = 0xffa3e8af, INK = 0xff292115;
    private CollectibleArt() { }

    static int tone(Region region) {
        return switch (region) {
            case ALL -> SILVER;
            case SPAWN -> SKY;
            case SWAMP -> LEAF;
            case FOREST -> 0xffd9b3ff;
            case DESERT -> GOLD;
            case VOLCANO -> CORAL;
            case SCULK -> 0xff7fe8dc;
        };
    }

    static int typeTone(CollectibleKind type) {
        return switch (type) {
            case RED_FROG -> 0xffff9186;
            case PINK_FROG -> 0xffffacca;
            case PURPLE_FROG -> 0xffceadff;
            case BLUE_FROG, BLUE_BERRY -> SKY;
            default -> tone(type.region);
        };
    }

    private static int tinted(int color) { return 0x26000000 | (color & 0xffffff); }

    static void progress(MenuArt a, Box b, String text, int done, int total, boolean problem) {
        int color = problem ? CORAL : MINT;
        MenuIcon.GEM.draw(a, b.x() + 6, b.y() + 8, 1, color);
        a.text(a.fit(text, b.w() - 16), b.x() + 16, b.y() + 8, problem ? CORAL : WHITE);
        a.fill(b.x(), b.bottom() - 6, b.right(), b.bottom() - 3, 0x850a1011);
        if (done > 0) a.fill(b.x(), b.bottom() - 6,
                b.x() + Math.max(1, b.w() * done / total), b.bottom() - 3, color);
    }

    static void journey(MenuArt a, Box b, boolean running, boolean hot, boolean enabled) {
        if (!enabled) {
            a.action(b, MenuIcon.GEM, "Start journey", false, false, GOLD);
            return;
        }
        a.rect(b, hot ? 0xffffdf99 : GOLD);
        a.fill(b.x(), b.bottom() - 2, b.right(), b.bottom(), 0xffa78142);
        String label = running ? "Skip this pin" : "Start journey";
        int x = b.cx() - (a.width(label) + 15) / 2;
        (running ? MenuIcon.NEXT : MenuIcon.GEM).draw(a, x + 4, b.cy() - 1, 1, INK);
        a.text(label, x + 15, b.cy() - 1, INK);
    }

    record Footer(String full, String compact) {
        Footer(CollectibleBrowser.Results result) {
            this(CollectibleBrowser.pins(result.rows().size()) + " · " + result.marked() + "/" + result.mapped() + " checked",
                    result.marked() + "/" + result.mapped() + " pins checked");
        }

        String fit(MenuArt art, int available) {
            return art.width(full) <= available ? full : art.fit(compact, available);
        }
    }

    static void field(MenuArt a, Box b, Field f, String value, int ink, boolean open, boolean hot) {
        a.rect(b, hot || open ? HOT : BAR);
        a.text(f.title, b.x() + 5, b.y() + 8, MUTED);
        MenuIcon.DOWN.draw(a, b.right() - 8, b.y() + 8, 1, open ? GOLD : MUTED);
        a.text(a.fit(value, b.w() - 9), b.x() + 5, b.bottom() - 9, ink);
        if (open || hot) a.fill(b.x(), b.bottom() - 1, b.right(), b.bottom(), GOLD);
    }

    record Labels(String number, String name, String coordinates, String biome, String distance) {
        Labels(Row row) {
            this(row.number() == Integer.MAX_VALUE ? "" : "#" + row.number(), row.entry().kind().title,
                    row.xyz(), CollectibleBrowser.shortBiome(row.entry().kind().region), row.distance());
        }
    }

    static void path(MenuArt a, Box b, Row row, Labels labels, boolean hot) {
        var kind = row.entry().kind();
        int tone = tone(kind.region), accent = row.target() ? GOLD : typeTone(kind);
        a.rect(b, hot ? HOT : row.target() ? 0xca50412c : ROW);
        if (row.target() || hot) a.fill(b.x(), b.y(), b.x() + 2, b.bottom(), GOLD);
        int x = b.x() + 5, cy = b.cy();
        a.fill(x, cy - 10, x + 25, cy + 10, tinted(accent));
        if (labels.number.isEmpty()) MenuIcon.GEM.draw(a, x + 12, cy, 1, accent);
        else a.centered(labels.number, x + 12, cy, accent);
        x += 31;
        int end = b.right() - 7;
        boolean compact = b.w() < 266;
        int tagWidth = a.width(labels.biome) + 9;
        int tagX = compact ? x : end - 97;
        int tagY = compact ? cy + 6 : cy;
        a.fill(tagX, tagY - 6, tagX + tagWidth, tagY + 6, tinted(tone));
        a.text(labels.biome, tagX + 4, tagY, tone);
        int nameEnd = compact ? end - a.width(labels.distance) - 5 : tagX - 6;
        a.text(a.fit(labels.name, nameEnd - x), x, cy - 6, row.target() ? GOLD : row.found() ? SILVER : WHITE);
        int coordX = compact ? tagX + tagWidth + 6 : x;
        int coordEnd = compact ? end : tagX - 5;
        a.text(a.fit(labels.coordinates, coordEnd - coordX), coordX, cy + 6, MUTED);
        a.right(labels.distance, end, compact ? cy - 6 : cy, row.target() ? GOLD : SILVER);
    }

    static void mark(MenuArt a, Box b, Row row, boolean hot) {
        boolean found = row.found();
        int color = found ? LEAF : row.target() ? GOLD : SILVER;
        a.rect(b, hot ? HOT : found ? 0xa12b5040 : row.target() ? 0xca50412c : BAR);
        int x = b.x() + 6, cy = b.cy();
        if (found) MenuIcon.CHECK.draw(a, x + 5, cy, 1, color);
        else if (row.target()) MenuIcon.PIN.draw(a, x + 5, cy, 1, color);
        else {
            a.fill(x, cy - 5, x + 10, cy + 5, 0xff87948e);
            a.fill(x + 1, cy - 4, x + 9, cy + 4, hot ? HOT : 0xff202825);
        }
        a.text(found ? "Found" : row.target() ? "Target" : "Missing", x + 15, cy, color);
    }
}
