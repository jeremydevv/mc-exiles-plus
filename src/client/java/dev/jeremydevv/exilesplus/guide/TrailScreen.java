package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.poi.GuideSettings;
import net.minecraft.client.gui.screens.Screen;
import static dev.jeremydevv.exilesplus.guide.MenuArt.*;

final class TrailScreen extends MenuScreen {
    private final StylePreferences styles;
    private MenuButton trail, arrow;
    private String current;

    TrailScreen(Screen parent, GuideSession session, StylePreferences styles) {
        super(parent, session, "Trail guide");
        this.styles = styles;
    }

    @Override void buildContent() {
        trail = button(layout.fullRow(0, 2), "Ground trail", () -> change(GuideSettings::toggleTrail),
                (a, b, hot, active) -> a.feature(b, MenuIcon.PATH, GOLD, "Ground trail", current,
                        settings.trail() ? End.ON : End.OFF, "", hot, active));
        arrow = button(layout.fullRow(1, 2), "Lead arrow", () -> {
            styles.change(styles.get().toggleArrow());
            updateContent();
        }, (a, b, hot, active) -> a.feature(b, MenuIcon.COMPASS, BLUE, "Lead arrow", "Show a raised arrow ahead",
                styles.get().leadArrow() ? End.ON : End.OFF, "", hot, active));
    }

    @Override void updateContent() {
        current = destination == null ? "No active path" : PoiNames.display(destination);
        trail.describe("Ground trail " + text(settings.trail() ? "on" : "off"), null);
        arrow.describe("Lead arrow " + text(styles.get().leadArrow() ? "on" : "off"), null);
    }

    @Override void drawContent(MenuArt art) { }

    @Override public void removed() { styles.flush(); super.removed(); }
}
