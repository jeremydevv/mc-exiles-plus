package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.browser.MapWarp;
import dev.jeremydevv.exilesplus.guide.PoiFacts.Info;
import dev.jeremydevv.exilesplus.guide.PoiFacts.Row;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import static dev.jeremydevv.exilesplus.guide.MenuArt.*;

/** One card for the HUD, native map and place list. Reflow only when the highlighted content changes. */
public final class PoiTooltip {
    private static final int[] GRADE = {SILVER, MINT, BLUE, 0xffcfadff, GOLD};
    private static final int ROW_HEIGHT = 11;
    private static final int MIN_WIDTH = 192;
    private MapWarp.Offer warp;
    private boolean checking;
    private String expanded;
    private WikiPoi hovered;
    private Info facts;
    private long since;
    private int page, pages, capacity, oldWidth, oldHeight, oldMetres;
    private String lastQuery = "";
    private boolean wasSelected, available;
    private Card card;

    record Line(String label, String value, int rightWidth, int color, int labelColor, int y,
                boolean heading, String image, boolean block) { }
    record Card(String icon, int width, int height, List<Line> lines) { }
    record Anchor(int x, int y, int width, float scale) { }

    public void clear() { hovered = null; card = null; pages = 0; expanded = null; }

    /** A secondary click only changes this tooltip. It cannot change the selected path. */
    public boolean toggleDrops(WikiPoi point) {
        return point != null && toggleDrops(point, PoiFacts.forPoint(point));
    }

    boolean toggleDrops(WikiPoi point, Info info) {
        if (!info.hasDrops()) return false;
        expanded = point.id().equals(expanded) ? null : point.id();
        page = pages = capacity = 0;
        card = null;
        return true;
    }

    public boolean scroll(double direction) {
        if (direction == 0 || hovered == null || pages < 2) return false;
        page = Math.floorMod(page + (direction < 0 ? 1 : -1), pages);
        card = null;
        return true;
    }

    static Anchor place(int w, int h, int mx, int my, int cardHeight) {
        boolean right = mx <= w / 2;
        int space = Math.max(1, (right ? w - mx : mx) - 16);
        float scale = Math.min(1f, Math.min(space / (float) MIN_WIDTH, (h - 10f) / Math.max(1, cardHeight)));
        int width = Math.min(234, (int) Math.floor(space / scale));
        int x = right ? mx + 11 : mx - 11 - (int) Math.ceil(width * scale);
        int y = Math.clamp(my - 15, 4, Math.max(4, h - (int) Math.ceil(cardHeight * scale) - 5));
        return new Anchor(x, y, width, scale);
    }

    public void show(GuiGraphicsExtractor g, Minecraft client, WikiPoi point, int x, int y,
                     boolean selected, boolean connected, boolean hud, String query) {
        show(g, client, point, x, y, selected, connected, hud, query, null);
    }

    public void show(GuiGraphicsExtractor g, Minecraft client, WikiPoi point, int x, int y,
                     boolean selected, boolean connected, boolean hud, String query, MapWarp.Offer offer) {
        if (point == null) { clear(); return; }
        if (!java.util.Objects.equals(warp, offer) || checking != MapWarp.checking()) {
            checking = MapWarp.checking();
            warp = offer;
            card = null;
        }
        Info current = PoiFacts.forPoint(point);
        if (!point.id().equals(expanded)) expanded = null;
        if (hud && current.mobs().isEmpty()) { clear(); return; }
        long now = System.nanoTime();
        if (point != hovered || facts != current || !lastQuery.equals(query)) {
            if (hovered != point) since = now;
            hovered = point;
            facts = current;
            lastQuery = query;
            page = pages = 0;
            capacity = 0;
            card = null;
        }
        if (now - since < (hud ? 220_000_000L : 105_000_000L)) return;
        var player = client.player;
        int metres = !connected || player == null ? -1 : (int) Math.round(Math.sqrt(
                point.distanceSquared(player.getX(), player.getY(), player.getZ())));
        var art = new Native(client.font, g);
        var at = place(g.guiWidth(), g.guiHeight(), x, y, card == null ? 0 : card.height);
        if (card == null || oldWidth != at.width || oldHeight != g.guiHeight() || metres != oldMetres
                || wasSelected != selected || available != connected) {
            oldWidth = at.width;
            oldHeight = g.guiHeight();
            oldMetres = metres;
            wasSelected = selected;
            available = connected;
            card = layout(art, point, current, oldWidth, oldHeight, metres, selected, connected, hud, query);
            at = place(g.guiWidth(), g.guiHeight(), x, y, card.height);
        }
        g.nextStratum();
        var pose = g.pose();
        pose.pushMatrix();
        try {
            pose.translate(at.x, at.y).scale(at.scale);
            paint(art, card, g);
        } finally { pose.popMatrix(); }
    }

    Card layout(MenuArt a, WikiPoi point, Info info, int width, int height, int metres,
                boolean selected, boolean connected, boolean hud, String query) {
        var lines = new ArrayList<Line>();
        add(lines, a, width - 13, PoiNames.display(point), metres < 0 ? "" : metres + " m", 12, WHITE, GOLD, false);
        String xyz = Math.round(point.x()) + "  " + Math.round(point.y()) + "  " + Math.round(point.z());
        add(lines, a, width, point.type(), xyz, 25, MUTED, SILVER, false);
        int y = 38;
        for (var mob : info.mobs()) {
            String name = mob.name();
            int count = name.indexOf("× ");
            add(lines, a, width, name, mob.amount(), y + 6, WHITE, MINT, false,
                    count < 0 ? name : name.substring(count + 2), false);
            y += 23;
        }
        if (info == PoiFacts.EMPTY && !point.sub().isBlank() && !PoiNames.display(point).contains(point.sub())) {
            add(lines, a, width, point.sub(), "", y, SILVER, SILVER, false);
            y += ROW_HEIGHT;
        }
        boolean drops = info.hasDrops();
        if (!hud && !info.items().isEmpty()) {
            int size = info.items().size();
            if (drops && !point.id().equals(expanded)) {
                add(lines, a, width, "+ Drops · " + size, "Right-click", y + 2, GOLD, SILVER, true);
                y += 15;
                pages = 0;
            } else {
                boolean blocks = info.title().equals("Blocks");
                int spacing = blocks ? 16 : ROW_HEIGHT;
                int limit = Math.max(1, Math.min(12, (height - y - 48 - (warp == null ? 0 : 34)) / spacing));
                if (capacity == 0) page = matchPage(info.items(), query, limit);
                capacity = limit;
                pages = Math.ceilDiv(size, limit);
                page = Math.min(page, pages - 1);
                y += 2;
                add(lines, a, width, (drops ? "− Drops" : info.title()) + " · " + size,
                        info.column(), y, GOLD, SILVER, true);
                y += blocks ? 16 : 14;
                for (int i = page * limit; i < Math.min(size, (page + 1) * limit); i++) {
                    var row = info.items().get(i);
                    int color = row.grade() < 0 || row.grade() >= GRADE.length ? SILVER : GRADE[row.grade()];
                    add(lines, a, width, row.name(), row.amount(), y, WHITE, color, false, blocks ? row.name() : null, blocks);
                    y += spacing;
                }
            }
        }
        if (!hud) {
            if (connected && warp != null) {
                String cost = warp.gems().isPresent() ? String.format(Locale.ROOT, "%,d gems", warp.gems().getAsLong())
                        : MapWarp.checking() ? "Checking…" : "Not listed";
                add(lines, a, width, "Warp price", cost, y + 2, SILVER, MINT, false);
                if (warp.direct()) add(lines, a, width, MapWarp.changed(warp) ? "Warp at new price" : "Instant warp", "Right-click", y + 15, BLUE, SILVER, true);
                y += 28;
            }
            String action = !connected ? "Join MineBounds to guide" : selected ? "Stop path" : "Path";
            String paging = pages > 1 ? "Shift + scroll  " + (page + 1) + "/" + pages
                    : drops && point.id().equals(expanded) ? "Right-click to hide" : "";
            add(lines, a, width, action, paging, y + 4, selected ? CORAL : GOLD, MUTED, true);
            y += 17;
        }
        return new Card(point.icon(), width, y + 1, List.copyOf(lines));
    }

    static int matchPage(List<Row> rows, String query, int size) {
        if (!query.isBlank()) {
            String needle = query.strip().toLowerCase(Locale.ROOT);
            for (int i = 0; i < rows.size(); i++)
                if (rows.get(i).name().toLowerCase(Locale.ROOT).contains(needle)) return i / size;
        }
        return 0;
    }

    private static void add(List<Line> lines, MenuArt art, int width, String label, String amount, int y,
                            int color, int rightColor, boolean heading) {
        add(lines, art, width, label, amount, y, color, rightColor, heading, null, false);
    }

    private static void add(List<Line> lines, MenuArt art, int width, String label, String amount, int y,
                            int color, int rightColor, boolean heading, String image, boolean block) {
        String value = art.fit(amount, width - 76);
        int span = art.width(value);
        String name = art.fit(label, width - 16 - (image == null ? 0 : block ? 16 : 23) - (span == 0 ? 0 : span + 8));
        lines.add(new Line(name, value, span, rightColor, color, y, heading, image, block));
    }

    static void paint(MenuArt a, Card card, GuiGraphicsExtractor graphics) {
        int w = card.width, h = card.height;
        a.fill(2, 3, w + 2, h + 2, 0x72000000);
        a.fill(0, 0, w, h, 0xff0c1114);
        a.fill(1, 1, w - 1, h - 1, 0xff54605f);
        a.fill(2, 2, w - 2, h - 2, 0xff192024);
        a.fill(2, 2, w - 2, 31, 0xff262e32);
        a.fill(2, 2, 4, 31, GOLD);
        a.poi(card.icon, 8, 8, 1);
        for (var line : card.lines) {
            if (line.heading) a.fill(3, line.y - 7, w - 3, line.y + 6, 0xff283035);
            int left = line.y == 12 ? 21 : 8;
            if (line.image != null) {
                if (!line.block) a.fill(7, line.y - 10, 27, line.y + 10, 0xff0f1519);
                PoiImages.draw(graphics, line.image, line.block, line.block ? 8 : 9, line.y);
                left += line.block ? 16 : 23;
            }
            a.text(line.label, left, line.y, line.labelColor);
            if (line.rightWidth > 0) a.text(line.value, w - 8 - line.rightWidth, line.y, line.color);
        }
    }
}
