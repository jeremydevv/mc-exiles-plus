package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.counters.CounterKind;
import dev.jeremydevv.exilesplus.guide.MenuLayout.Box;
import dev.jeremydevv.exilesplus.mines.MineEvent;
import dev.jeremydevv.exilesplus.mines.MineLayout;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import static dev.jeremydevv.exilesplus.guide.MenuArt.*;

final class MineTimersScreen extends MenuScreen {
    private final MineLayout preferences;
    private record Row(MenuButton visibility, MenuButton size) {}
    private final List<Row> rows = new ArrayList<>();
    private MenuButton master, move, previous, next;
    private int page, pages;
    private boolean dirty;

    MineTimersScreen(Screen parent, GuideSession session) {
        super(parent, session, "Mine timers");
        preferences = session.mineLayout();
    }

    @Override void buildContent() {
        rows.clear();
        int gap = layout.gap();
        var bar = new Box(layout.panel().x() + gap, layout.top() + gap, layout.panel().w() - 2 * gap, 20);
        master = button(bar.cell(0, 2, 1), "Mine HUD", () -> {
            preferences.setEnabled(!preferences.enabled());
            dirty = true;
            updateContent();
        }, (a, b, hot, active) -> {
            a.tileSurface(b, hot);
            a.text("Mine HUD", b.x() + 7, b.cy(), WHITE);
            a.toggle(b.right() - 14, b.cy(), preferences.enabled(), hot);
        });
        move = button(bar.cell(1, 2, 1), "Move widgets", () -> minecraft.gui.setScreen(new MinePlacementScreen(this, session)),
                (a, b, hot, active) -> a.action(b, b.w() >= 100 ? MenuIcon.DISPLAY : null, "Move widgets", hot, active, GOLD));
        for (int i = 0; i < layout.capacity(); i++) {
            int slot = i;
            Box row = layout.row(i);
            int sizeWidth = font.width("Compact") + 10;
            Box sizeBox = new Box(row.right() - sizeWidth, row.y(), sizeWidth, row.h());
            Box visibilityBox = new Box(row.x(), row.y(), row.w() - sizeWidth - 3, row.h());
            var visibility = button(visibilityBox, "", () -> {
                MineEvent mine = event(slot);
                preferences.setVisible(mine, !preferences.visible(mine));
                dirty = true;
                updateContent();
            }, (a, b, hot, active) -> drawMine(a, b, event(slot), hot));
            var size = button(sizeBox, "", () -> {
                MineEvent mine = event(slot);
                preferences.setCompact(mine, !preferences.compact(mine));
                dirty = true;
                updateContent();
            }, (a, b, hot, active) -> a.action(b, null,
                    preferences.compact(event(slot)) ? "Compact" : "Full", hot, active, SILVER));
            rows.add(new Row(visibility, size));
        }
        pages = Math.ceilDiv(MineHud.EVENTS.length, rows.size());
        page = Math.min(page, pages - 1);
        previous = button(layout.previousPage(), "Previous mines", () -> turn(-1),
                (a,b,hot,active) -> a.action(b, MenuIcon.PREVIOUS, "", hot, active, SILVER));
        next = button(layout.nextPage(), "Next mines", () -> turn(1),
                (a,b,hot,active) -> a.action(b, MenuIcon.NEXT, "", hot, active, SILVER));
    }

    private MineEvent event(int slot) { return MineHud.EVENTS[page * rows.size() + slot]; }
    private int visibleRows() { return Math.min(rows.size(), MineHud.EVENTS.length - page * rows.size()); }

    private void drawMine(MenuArt a, Box b, MineEvent mine, boolean hot) {
        a.tileSurface(b, hot);
        String status = session.mineTimers().status(mine, System.currentTimeMillis());
        if (status.isBlank()) status = MineHud.waiting(mine);
        int end = b.right() - 30;
        int nameX = b.x() + 24;
        int room = end - nameX;
        int color = status.startsWith("Closes") ? MINT : status.startsWith("Opens") ? GOLD
                : status.startsWith("May close") ? CORAL
                : status.contains(" · ") || status.startsWith("Rotation") ? BLUE : MUTED;
        if (b.w() < 270 || a.width(mine.title()) + 8 + a.width(status) > room) {
            a.text(a.fit(mine.title(), room), nameX, b.cy() - 5, WHITE);
            a.text(a.fit(status, room), nameX, b.cy() + 5, color);
        } else {
            a.text(mine.title(), nameX, b.cy(), WHITE);
            a.right(status, end, b.cy(), color);
        }
        a.toggle(b.right() - 13, b.cy(), preferences.visible(mine), hot);
    }

    @Override void updateContent() {
        master.describe(preferences.enabled() ? "Mine HUD on" : "Mine HUD off", "Toggle all mine widgets");
        move.active = preferences.pickaxeVisible() || MinimapHud.settings().visible() || preferences.visible(CounterKind.MAP)
                || preferences.visible(CounterKind.CONTRACT);
        for (MineEvent mine : MineHud.EVENTS) {
            if (preferences.visible(mine)) move.active = true;
        }
        move.describe("Move widgets", move.active ? "Drag widgets to move them. Focus a widget and press R to reset its position."
                : "Show a timer, counter or minimap to move widgets.");
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            row.visibility.setVisible(i < visibleRows());
            row.size.setVisible(i < visibleRows());
            if (i >= visibleRows()) continue;
            var mine = event(i);
            String action = preferences.visible(mine) ? "Hide on HUD" : "Show on HUD";
            row.visibility.describe(mine.title() + " · " + action, mine.rule() + "\n" + action);
            String current = preferences.compact(mine) ? "Compact" : "Full";
            String target = preferences.compact(mine) ? "Full" : "Compact";
            row.size.describe(mine.title() + " · " + current + " · Switch to " + target,
                    mine.title() + " · " + current + " widget\nSwitch to " + target);
        }
        previous.active = page > 0;
        next.active = page + 1 < pages;
    }

    private void turn(int direction) {
        page = Math.clamp(page + direction, 0, pages - 1);
        updateContent();
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical == 0 || pages == 1) return super.mouseScrolled(x, y, horizontal, vertical);
        turn(vertical > 0 ? -1 : 1);
        return true;
    }

    @Override void drawContent(MenuArt art) {
        art.centered((page + 1) + " / " + pages, layout.panel().cx(), layout.previousPage().cy(), MUTED);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        for (int i = 0; i < visibleRows(); i++) {
            var b = layout.row(i);
            var icon = MineHud.icon(event(i));
            if (icon != null) g.item(icon, b.x() + 4, b.cy() - 8);
            else MenuIcon.CLOCK.draw(new MenuArt.Native(font, g), b.x() + 12, b.cy(), 1, SILVER);
        }
    }

    @Override public void removed() {
        if (dirty && !preferences.save() && minecraft.player != null) {
            minecraft.player.sendSystemMessage(Component.literal("Exiles+ could not save the mine HUD layout."));
        }
        dirty = false;
        super.removed();
    }
}
