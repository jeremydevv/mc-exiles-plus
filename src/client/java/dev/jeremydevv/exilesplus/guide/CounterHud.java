package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.counters.CounterKind;
import dev.jeremydevv.exilesplus.mines.MineLayout;
import dev.jeremydevv.exilesplus.mines.MineLayout.Bounds;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import static dev.jeremydevv.exilesplus.guide.MenuArt.*;

final class CounterHud {
    private static final ItemStack[] ICONS = new ItemStack[CounterKind.values().length];
    private static final Labels[] LABELS = new Labels[ICONS.length];
    private record Labels(List<String> source, Label[] rows) {}
    record Label(String name, String mined, String goal, String percent, String other) {}

    private CounterHud() {}

    static String title(CounterKind kind) {
        return kind == CounterKind.MAP ? "Map progress" : "Contract progress";
    }

    static int rows(GuideSession session, CounterKind kind) {
        return Math.max(1, session.counters().lines(kind).size());
    }

    static void draw(GuiGraphicsExtractor g, MenuArt art, CounterKind kind, Bounds b, List<String> lines, boolean selected) {
        int x = b.x(), y = b.y(), end = x + b.width(), bottom = y + b.height();
        if (selected) g.fill(x, y, end, bottom, GOLD);
        int border = selected ? 1 : 0;
        g.fill(x + border, y + border, end - border, bottom - border, 0xef192020);
        if (b.width() < 26 || b.height() < 24) return;
        boolean wide = b.width() >= MineLayout.WIDE_COUNTER;
        boolean tiny = b.width() < 110;
        String heading = wide ? title(kind) : kind == CounterKind.MAP ? "Maps" : "Contracts";
        var icon = icon(kind);
        var pose = g.pose();
        pose.pushMatrix();
        try {
            pose.translate(x + 4, y + 2).scale(.625f);
            if (icon != null) g.item(icon, 0, 0);
            else (kind == CounterKind.MAP ? MenuIcon.MAP : MenuIcon.CHAT).draw(art, 8, 8, 1, SILVER);
        } finally {
            pose.popMatrix();
        }
        art.text(heading, x + 18, y + 7, WHITE);
        g.fill(x + 5, y + 14, end - 5, y + 15, 0x454c5d59);
        if (lines.isEmpty()) {
            String empty = kind == CounterKind.MAP ? "No maps" : "No contracts";
            art.text(empty, x + 5, y + 22, MUTED);
            return;
        }
        var labels = labels(kind, lines);
        int pitch = MineLayout.counterPitch(b.width());
        for (int i = 0; i < labels.length; i++) {
            int cy = y + (tiny ? 20 : 22) + i * pitch;
            if (cy + pitch - 6 > bottom) break;
            var label = labels[i];
            art.text(label.name, x + 5, cy, WHITE);
            if (wide) {
                // Fixed tab stops keep the slash, goal and percent aligned as each count grows.
                if (!label.mined.isEmpty()) {
                    art.right(label.mined, end - 88, cy, SILVER);
                    art.text("/", end - 85, cy, MUTED);
                    art.right(label.goal, end - 42, cy, SILVER);
                }
                art.right(label.other.isEmpty() ? label.percent : label.other, end - 5, cy, MINT);
            } else {
                if (!label.percent.isEmpty()) {
                    art.right(label.percent, end - 5, cy + (tiny ? 18 : 0), MINT);
                }
                String numeric = label.other.isEmpty() ? label.mined + " / " + label.goal : label.other;
                if (!numeric.equals(" / ")) {
                    // Let long values use the whole lower line. Never abbreviate a block count.
                    int room = b.width() - 10;
                    float scale = Math.min(1f, (float) room / Math.max(1, art.width(numeric)));
                    pose.pushMatrix();
                    try {
                        pose.translate(x + 5, cy + (tiny ? 9 : 10)).scale(scale);
                        art.text(numeric, 0, 0, SILVER);
                    } finally {
                        pose.popMatrix();
                    }
                }
            }
        }
    }

    static ItemStack icon(CounterKind kind) {
        if (!hasWorld()) return null;
        int index = kind.ordinal();
        if (ICONS[index] == null) ICONS[index] = new ItemStack(kind == CounterKind.MAP ? Items.FILLED_MAP : Items.PAPER);
        return ICONS[index];
    }

    private static Label[] labels(CounterKind kind, List<String> lines) {
        int index = kind.ordinal();
        var cached = LABELS[index];
        if (cached != null && cached.source == lines) return cached.rows;
        var rows = new Label[lines.size()];
        for (int i = 0; i < rows.length; i++) rows[i] = label(lines.get(i));
        LABELS[index] = new Labels(lines, rows);
        return rows;
    }

    static Label label(String line) {
        int gap = line.indexOf("  ");
        String name = gap < 0 ? "" : line.substring(0, gap);
        String value = gap < 0 ? line : line.substring(gap + 2);
        int slash = value.indexOf('/'), separator = value.indexOf(" · ");
        if (slash > 0 && separator > slash)
            return new Label(name, value.substring(0, slash), value.substring(slash + 1, separator), value.substring(separator + 3), "");
        if (value.endsWith("%")) return new Label(name, "", "", value, "");
        return new Label(name, "", "", "", value);
    }
}
