package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.guide.MenuLayout.Box;
import dev.jeremydevv.exilesplus.poi.GuideSettings;
import dev.jeremydevv.exilesplus.poi.PoiRepository;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.function.UnaryOperator;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import static dev.jeremydevv.exilesplus.guide.MenuArt.*;

/** The same frame and path controls are available at every depth of the mod menu. */
abstract class MenuScreen extends Screen {
    final Screen parent;
    private final String section;
    final GuideSession session;
    MenuLayout layout;
    PoiRepository.View view;
    GuideSettings settings;
    WikiPoi destination;
    boolean connected;
    private MenuButton stop;

    MenuScreen(Screen parent, GuideSession session, String section) {
        super(Component.literal(section.isEmpty() ? "Exiles+" : "Exiles+ / " + section));
        this.parent = parent;
        this.session = session;
        this.section = section;
    }

    final MenuButton button(Box box, String name, Runnable action, MenuButton.Paint paint) {
        return addRenderableWidget(new MenuButton(font, box, name, action, paint));
    }

    static String text(String key, Object... values) {
        return Component.translatable("exiles_plus.poi." + key, values).getString();
    }

    @Override protected final void init() {
        session.repository().updateIfDue();
        layout = menuLayout();
        boolean nested = parent instanceof MenuScreen;
        buildContent();
        String action = "Close";
        if (parent instanceof MenuScreen previous)
            action = "Back to " + (previous.section.isEmpty() ? "Exiles+" : previous.section);
        button(nested ? layout.back() : layout.close(), action, this::onClose, (a, b, hot, enabled) ->
                a.action(b, nested ? MenuIcon.PREVIOUS : MenuIcon.CLOSE, "", hot, enabled, nested ? SILVER : CORAL))
                .describe(action, action);
        stop = button(layout.stop(nested), "Stop path", () -> {
            session.stop();
            refresh();
        }, (a, b, hot, enabled) -> a.action(b, MenuIcon.STOP,
                session.journey().active() ? "Stop" : "Stop path", hot, enabled, CORAL));
        refresh();
    }

    abstract void buildContent();
    abstract void updateContent();
    abstract void drawContent(MenuArt art);
    MenuLayout menuLayout() { return MenuLayout.fit(width, height); }

    final void change(UnaryOperator<GuideSettings> operation) {
        session.preferences().change(operation);
        refresh();
    }

    final void refresh() {
        view = session.repository().view();
        connected = session.active();
        settings = session.settings();
        destination = session.destination();
        stop.setVisible(destination != null);
        if (destination != null) {
            stop.describe(session.journey().active() ? "Stop journey" : "Stop path to " + PoiNames.display(destination),
                    session.journey().active() ? "Stop journey · Keep collected items" : null);
        }
        updateContent();
    }

    final String mapStatus() {
        return switch (view.status()) {
            case LOADING, IDLE -> text("loading");
            case OFFLINE -> text(view.catalog().empty() ? "offline" : "cached");
            case READY -> text("count", view.catalog().points().size());
        };
    }

    @Override public void tick() {
        super.tick();
        session.repository().updateIfDue();
        if (view != session.repository().view() || settings != session.settings()
                || connected != session.active() || destination != session.destination()) refresh();
    }

    @Override public void extractBackground(GuiGraphicsExtractor g) {
        if (minecraft.level == null) extractPanorama(g);
        g.fill(0, 0, width, height, 0x24101516);
        minecraft.gui.hud.extractDeferredSubtitles();
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        var art = new MenuArt.Native(font, g);
        art.frame(layout, section, parent instanceof MenuScreen, destination != null, connected);
        drawContent(art);
        super.extractRenderState(g);
    }

    @Override public void onClose() {
        minecraft.gui.setScreen(parent);
    }
    @Override public boolean isPauseScreen() { return false; }
}
