package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.counters.CounterKind;
import dev.jeremydevv.exilesplus.guide.MenuLayout.Box;
import dev.jeremydevv.exilesplus.mines.MineLayout;
import net.minecraft.client.gui.screens.Screen;
import static dev.jeremydevv.exilesplus.guide.MenuArt.*;

final class CounterSettingsScreen extends MenuScreen {
    private final MineLayout preferences;
    private boolean saveFailed;
    private record Controls(CounterKind kind, String label, MenuButton visibility, MenuButton move) {}
    private final Controls[] controls = new Controls[2];

    CounterSettingsScreen(Screen parent, GuideSession session) {
        super(parent, session, "Map counters");
        preferences = session.mineLayout();
    }

    @Override MenuLayout menuLayout() {
        return MenuLayout.settingsPage(width, height);
    }

    @Override void buildContent() {
        addCounter(0, CounterKind.MAP, "Map progress", MenuIcon.MAP);
        addCounter(1, CounterKind.CONTRACT, "Contract progress", MenuIcon.CHECK);
    }

    private void addCounter(int index, CounterKind kind, String label, MenuIcon icon) {
        Box row = layout.fullRow(index, 3);
        Box toggle = new Box(row.x(), row.y(), row.w() - 66, row.h());
        MenuButton visibility = button(toggle, label, () -> {
            preferences.setVisible(kind, !preferences.visible(kind));
            saveFailed = !preferences.save();
            updateContent();
        }, (a, b, hot, active) -> a.feature(b, icon, BLUE, label, summary(kind),
                preferences.visible(kind) ? End.ON : End.OFF, "", hot, active));
        MenuButton move = button(new Box(toggle.right() + 5, row.y(), 61, row.h()), "Move " + label,
                () -> minecraft.gui.setScreen(new MinePlacementScreen(this, session, kind)),
                (a, b, hot, active) -> a.action(b, MenuIcon.DISPLAY, "Move", hot, active, GOLD));
        controls[index] = new Controls(kind, label, visibility, move);
    }

    private String summary(CounterKind kind) {
        var lines = session.counters().lines(kind);
        if (!lines.isEmpty()) return lines.getFirst();
        return kind == CounterKind.MAP ? "Carry a treasure map" : "Carry a signed contract";
    }

    @Override void updateContent() {
        for (var control : controls) {
            boolean visible = preferences.visible(control.kind());
            String action = (visible ? "Hide " : "Show ") + control.label() + " on HUD";
            control.visibility().describe(action, action);
            control.move().active = visible;
            control.move().describe("Move " + control.label(), visible ? "Drag or use arrow keys. Press R to reset."
                    : "Show " + control.label() + " to move it.");
        }
    }

    @Override void drawContent(MenuArt art) {
        Box footer = layout.fullRow(2, 3);
        String message = saveFailed ? "Could not save HUD layout" : "Keep tracked items in your inventory or hotbar.";
        art.centered(art.fit(message, footer.w()), footer.cx(), footer.cy(), saveFailed ? CORAL : MUTED);
    }
}
