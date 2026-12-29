package dev.jeremydevv.exilesplus.guide;

import com.mojang.blaze3d.platform.InputConstants;
import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.browser.MapBrowser;
import dev.jeremydevv.exilesplus.guide.MenuLayout.Box;
import dev.jeremydevv.exilesplus.poi.GuideSettings;
import dev.jeremydevv.exilesplus.poi.PoiRepository;
import dev.jeremydevv.exilesplus.update.ModUpdates;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import static dev.jeremydevv.exilesplus.guide.MenuArt.*;

class ExilesMenuScreen extends MenuScreen {
    enum Page {
        HOME(""), MISC("Misc"), WARNINGS("Screen warnings"), TURBO("Turbo"), TWEAKS("Tweaks"), NAVIGATION("Navigation"), SETTINGS("Settings");
        final String title;
        Page(String title) { this.title = title; }
    }

    private static final String CURSOR_HINT = "Wait for server confirmation of pickups on MineBounds";

    final Page page;
    final StylePreferences styles;
    private KeyMapping menuKey;
    private MenuButton waypointSwitch, trailSwitch, miniSwitch, sync, attackWarning, turboWarning, turboDismiss, pickaxe;
    private MenuButton updateButton, openingMode, ghostCursorFix;
    private ThresholdSlider threshold;
    private ThresholdField thresholdField;
    private ModUpdates.View updates;
    private String updateLabel;
    private String key, count, map;

    ExilesMenuScreen(Screen parent, GuideSession session, StylePreferences styles) {
        this(parent, session, styles, Page.HOME);
    }

    ExilesMenuScreen(Screen parent, GuideSession session, StylePreferences styles, Page page) {
        super(parent, session, page.title);
        this.page = page;
        this.styles = styles;
    }

    @Override MenuLayout menuLayout() {
        return switch (page) {
            case HOME -> MenuLayout.home(width, height);
            case MISC -> MenuLayout.misc(width, height);
            case WARNINGS -> MenuLayout.warnings(width, height);
            case TWEAKS -> MenuLayout.tweaks(width, height);
            case TURBO -> MenuLayout.turbo(width, height);
            case NAVIGATION -> MenuLayout.navigation(width, height);
            case SETTINGS -> MenuLayout.generalSettings(width, height);
        };
    }

    @Override void buildContent() {
        menuKey = MinimapKey.binding();
        switch (page) {
            case HOME -> {
                button(layout.tile(0, 2, 2), "Navigation", () -> open(Page.NAVIGATION),
                        (a, b, hot, active) -> a.sectionTile(b, MenuIcon.COMPASS, "Navigation", hot));
                button(layout.tile(1, 2, 2), "Collectibles", () -> minecraft.gui.setScreen(new CollectiblesScreen(this, session)),
                        (a, b, hot, active) -> a.sectionTile(b, MenuIcon.GEM, "Collectibles", hot));
                button(layout.tile(2, 2, 2), "Misc", () -> open(Page.MISC),
                        (a, b, hot, active) -> a.sectionTile(b, MenuIcon.LAYERS, "Misc", hot));
                button(layout.tile(3, 2, 2), "Chat", () -> minecraft.gui.setScreen(new ChatSettingsScreen(this, session)),
                        (a, b, hot, active) -> a.sectionTile(b, MenuIcon.CHAT, "Chat", hot));
                var footer = layout.settings();
                var edit = new MenuLayout.Box(layout.panel().x(), footer.y(),
                        Math.min(74, footer.x() - layout.panel().x() - layout.gap()), footer.h());
                button(edit, "Edit GUI", () -> minecraft.gui.setScreen(new MinePlacementScreen(this, session)),
                        (a, b, hot, active) -> a.action(b, MenuIcon.DISPLAY, "Edit GUI", hot, active, SILVER))
                        .describe("Edit GUI", "Move the minimap, combat timer, mine timers, objective counters and pickaxe HUD");
                button(layout.settings(), "Settings", () -> open(Page.SETTINGS),
                        (a, b, hot, active) -> a.action(b, MenuIcon.SETTINGS, "Settings", hot, active, SILVER));
                updateButton = button(layout.updateAction(), "Install update", () -> {
                    if (updates == session.updates().view() && updates.offer()) session.updates().install();
                    else if (updates.phase() == ModUpdates.Phase.FAILED) openUpdates();
                }, (a, b, hot, active) -> a.action(b, MenuIcon.DOWNLOAD, updateLabel, hot, active, GOLD));
            }
            case MISC -> misc();
            case WARNINGS -> warnings();
            case TWEAKS -> tweaks();
            case TURBO -> turbo();
            case NAVIGATION -> navigation();
            case SETTINGS -> general();
        }
    }

    private void open(Page next) {
        minecraft.gui.setScreen(nextPage(next));
    }

    ExilesMenuScreen nextPage(Page next) {
        return new ExilesMenuScreen(this, session, styles, next);
    }

    private void misc() {
        button(layout.tile(0, 2, 3), "Mine timers", () -> minecraft.gui.setScreen(new MineTimersScreen(this, session)),
                (a, b, hot, active) -> a.action(b, MenuIcon.CLOCK, "Mine timers", hot, active, GOLD));
        button(layout.tile(1, 2, 3), "Map counters", () -> minecraft.gui.setScreen(new CounterSettingsScreen(this, session)),
                (a, b, hot, active) -> a.action(b, MenuIcon.MAP, "Map counters", hot, active, BLUE));
        var preferences = session.mineLayout();
        pickaxe = button(layout.fullRow(2, 3), "Pickaxe HUD", () -> {
            preferences.setPickaxeVisible(!preferences.pickaxeVisible());
            if (!preferences.save() && minecraft.player != null) {
                minecraft.player.sendSystemMessage(Component.literal("Exiles+ could not save the HUD layout."));
            }
            updateContent();
        }, (a, b, hot, active) -> a.feature(b, MenuIcon.GEM, GOLD, "Pickaxe HUD", "Your pickaxe and equipped enchants",
                preferences.pickaxeVisible() ? End.ON : End.OFF, "", hot, active));
        button(layout.tile(2, 2, 3), "Screen warnings", () -> open(Page.WARNINGS),
                (a, b, hot, active) -> a.action(b, MenuIcon.WARNING, "Screen warnings", hot, active, CORAL));
        button(layout.tile(3, 2, 3), "Tweaks", () -> open(Page.TWEAKS),
                (a, b, hot, active) -> a.action(b, MenuIcon.SETTINGS, "Tweaks", hot, active, BLUE));
    }

    private void warnings() {
        attackWarning = button(layout.tile(0, 2, 1), "Attack warning", () -> {
            styles.change(styles.get().toggleAttackWarning());
            updateContent();
        }, (a, b, hot, active) -> a.feature(b, MenuIcon.WARNING, CORAL, "Attack warning",
                "Mob attacks", styles.get().attackWarning() ? End.ON : End.OFF, "", hot, active));
        button(layout.tile(1, 2, 1), "Turbo", () -> open(Page.TURBO),
                (a, b, hot, active) -> a.action(b, MenuIcon.PULSE, "Turbo", hot, active, PURPLE));
    }

    private void tweaks() {
        ghostCursorFix = button(layout.fullRow(0, 2), "Ghost cursor fix", () -> change(GuideSettings::toggleGhostCursorFix),
                (a, b, hot, active) -> a.feature(b, MenuIcon.SETTINGS, BLUE, "Ghost cursor fix",
                        "Wait for server-confirmed pickups", settings.ghostCursorFix() ? End.ON : End.OFF, "", hot, active));
        openingMode = button(layout.fullRow(1, 2), "Loot openings", () -> change(GuideSettings::cycleOpenings),
                (a, b, hot, active) -> a.feature(b, MenuIcon.GEM, GOLD, "Loot openings",
                        "How your rewards appear", End.VALUE, settings.openings().label, hot, active));
    }

    private void turbo() {
        turboWarning = button(layout.fullRow(0, 3), "Turbo warning", () -> {
            styles.change(styles.get().toggleTurboWarning());
            updateContent();
        }, (a, b, hot, active) -> a.feature(b, MenuIcon.PULSE, PURPLE, "Turbo warning",
                "Show a purple glow while mining", styles.get().turboWarning() ? End.ON : End.OFF, "", hot, active));
        if (thresholdField != null && thresholdField.isFocused()) thresholdField.commit();
        Box row = layout.fullRow(1, 3);
        Box slider = new Box(row.x(), row.y(), row.w() - 49, row.h());
        threshold = addRenderableWidget(new ThresholdSlider(slider));
        thresholdField = addRenderableWidget(new ThresholdField(slider.right() + 5, row.cy() - 10));
        turboDismiss = button(layout.fullRow(2, 3), "Turbo dismiss", () -> {
            styles.change(styles.get().toggleTurboDismiss());
            updateContent();
        }, (a, b, hot, active) -> a.feature(b, MenuIcon.PULSE, PURPLE, "Turbo dismiss",
                dismissEffect(), End.VALUE, styles.get().permanentTurboDismiss() ? "Permanent" : "Temporary", hot, active));
    }

    private final class ThresholdField extends EditBox {
        ThresholdField(int x, int y) {
            super(ExilesMenuScreen.this.font, x, y, 32, 20, Component.literal("Warning percentage"));
            setMaxLength(3);
            setCentered(true);
            setTooltip(Tooltip.create(Component.literal("Type 1–100, then press Enter.")));
            showSaved();
            setResponder(value -> setTextColor(validPercent() > 0 ? WHITE : CORAL));
        }

        @Override public void insertText(String text) {
            if (getValue().length() - getHighlighted().length() + text.length() <= 3
                    && text.chars().allMatch(c -> c >= '0' && c <= '9')) super.insertText(text);
        }

        int validPercent() {
            int n = getValue().isEmpty() ? 0 : Integer.parseInt(getValue());
            return n >= 1 && n <= 100 ? n : 0;
        }

        void showSaved() {
            setValue(Integer.toString(styles.get().turboThreshold()));
        }

        void commit() {
            int next = validPercent();
            var style = styles.get();
            if (next > 0 && next != style.turboThreshold()) styles.change(style.withTurboThreshold(next));
            showSaved();
        }

        @Override public void setFocused(boolean focused) {
            boolean entering = focused && !isFocused();
            if (!focused && isFocused()) commit();
            super.setFocused(focused);
            if (entering) {
                moveCursorToEnd(false);
                setHighlightPos(0);
            }
        }
    }

    private final class ThresholdSlider extends AbstractSliderButton {
        private final Box box;
        private int percent;

        ThresholdSlider(Box box) {
            super(box.x(), box.y(), box.w(), box.h(), Component.empty(), 0);
            this.box = box;
            read();
        }

        void read() {
            int shown = styles.get().turboThreshold();
            if (thresholdField != null) {
                int typed = thresholdField.validPercent();
                if (thresholdField.isFocused() && typed > 0) shown = typed;
                else if (!thresholdField.isFocused() && typed != shown) thresholdField.showSaved();
            }
            if (shown != percent) {
                value = (shown - 1) / 99.0;
                updateMessage();
            }
        }

        @Override protected void updateMessage() {
            percent = 1 + (int) Math.round(value * 99);
            setMessage(Component.literal("Warn at " + percent + "%"));
        }

        @Override protected void applyValue() {
            int next = 1 + (int) Math.round(value * 99);
            var style = styles.get();
            if (next != style.turboThreshold()) styles.change(style.withTurboThreshold(next));
            // A slider click is dispatched before the text field receives its blur event.
            thresholdField.showSaved();
        }

        @Override public boolean keyPressed(KeyEvent event) {
            if (event.key() == InputConstants.KEY_LEFT || event.key() == InputConstants.KEY_RIGHT) {
                int step = event.key() == InputConstants.KEY_LEFT ? -1 : 1;
                value = (Math.clamp(percent + step, 1, 100) - 1) / 99.0;
                applyValue();
                updateMessage();
                return true;
            }
            return super.keyPressed(event);
        }

        @Override public void extractWidgetRenderState(GuiGraphicsExtractor g) {
            var art = new MenuArt.Native(ExilesMenuScreen.this.font, g);
            art.rect(box, isHighlighted() ? HOT : PANEL);
            art.text("Warn at", box.x() + 7, box.y() + 10, WHITE);
            int left = box.x() + 4, right = box.right() - 4, y = box.bottom() - 8;
            int thumb = left + (int) Math.round((right - left) * value);
            art.fill(left, y - 2, right, y + 2, DARK);
            art.fill(left, y - 2, thumb, y + 2, PURPLE);
            art.fill(thumb - 3, y - 4, thumb + 3, y + 4, isHighlighted() ? WHITE : SILVER);
            handleCursor(g);
        }
    }

    @Override public void removed() {
        if (page == Page.TURBO) {
            if (thresholdField != null && thresholdField.isFocused()) thresholdField.commit();
            styles.flush();
        }
        super.removed();
    }

    private String dismissEffect() {
        return styles.get().permanentTurboDismiss()
                ? "Shift + right-click to turn off"
                : "Right-click until you mine again";
    }

    private void navigation() {
        button(layout.tile(0, 2, 3), "World map", () -> MapBrowser.open(this, session),
                (a, b, hot, active) -> a.tile(b, MenuBadge.MAP, "World map", "MineBounds", hot));
        button(layout.tile(1, 2, 3), "Points of interest", () -> minecraft.gui.setScreen(new PoiScreen(this, session)),
                (a, b, hot, active) -> a.tile(b, MenuBadge.PLACES, "Points of interest", count, hot));
        waypointSwitch = module(2, MenuBadge.WAYPOINTS, "Waypoints",
                () -> minecraft.gui.setScreen(new WaypointScreen(this, session, styles)), GuideSettings::toggleMarkers);
        trailSwitch = module(3, MenuBadge.TRAIL, "Trail guide",
                () -> minecraft.gui.setScreen(new TrailScreen(this, session, styles)), GuideSettings::toggleTrail);
        String hint = menuKey == null || menuKey.isUnbound() ? "Size, pins and position"
                : "Hold " + menuKey.getTranslatedKeyMessage().getString() + " to expand";
        Box row = layout.tile(2, 1, 3);
        var face = new Box(row.x(), row.y(), row.w() - 29, row.h());
        button(face, "Minimap settings", () -> minecraft.gui.setScreen(new MinimapScreen(this, session)),
                (a, box, hot, active) -> a.tile(box, MenuBadge.MAP, "Minimap", hint, hot));
        miniSwitch = button(new Box(row.right() - 28, row.y(), 28, row.h()), "Minimap", () -> {
            MinimapHud.change(MinimapHud.settings().toggle());
            if (!MinimapHud.save()) miniSwitch.describe("Minimap", "Could not save minimap settings");
            else updateContent();
        }, (a, box, hot, active) -> {
            a.tileSurface(box, hot);
            a.toggle(box.cx(), box.cy(), MinimapHud.settings().visible(), hot);
        });
    }

    private MenuButton module(int index, MenuBadge icon, String title, Runnable open,
                              java.util.function.UnaryOperator<GuideSettings> toggle) {
        Box tile = layout.tile(index, 2, 3);
        Box switchBox = new Box(tile.right() - 28, tile.y(), 28, tile.h());
        Box face = new Box(tile.x(), tile.y(), tile.w() - switchBox.w() - 1, tile.h());
        button(face, title + " settings", open, (a, b, hot, active) -> a.tile(b, icon, title,
                text(moduleEnabled(icon) ? "on" : "off"), hot));
        return button(switchBox, title, () -> change(toggle), (a, b, hot, active) -> {
            a.tileSurface(b, hot);
            a.toggle(b.cx(), b.cy(), moduleEnabled(icon), hot);
        });
    }

    private boolean moduleEnabled(MenuBadge badge) {
        return badge == MenuBadge.WAYPOINTS ? settings.markers() : settings.trail();
    }

    int settingsRows() { return 3; }

    private void openUpdates() {
        minecraft.gui.setScreen(new UpdateScreen(this, session));
    }

    private void general() {
        key = menuKey == null ? "Keys" : menuKey.getTranslatedKeyMessage().getString();
        var b = layout.tile(0, 1, settingsRows());
        button(b, "Key bindings", () -> minecraft.gui.setScreen(new KeyBindsScreen(this, minecraft.options)),
                (a, box, hot, active) -> a.feature(box, MenuIcon.KEYS, BLUE, "Key bindings", "Tap for menu · Hold for map",
                        End.VALUE, key, hot, active));
        sync = button(layout.tile(1, 1, settingsRows()), "Refresh wiki data", () -> { session.repository().refresh(); refresh(); },
                (a, box, hot, active) -> a.feature(box, MenuIcon.REFRESH, MINT, "Wiki data", map, End.ACTION,
                        active ? "Refresh" : "Syncing", hot, active));
        updateButton = button(layout.tile(2, 1, settingsRows()), "Updates", this::openUpdates,
                (a, box, hot, active) -> a.feature(box, MenuIcon.DOWNLOAD, GOLD, "Updates", updateLabel,
                        End.OPEN, "", hot, active));
    }

    @Override public void tick() {
        super.tick();
        if (threshold != null) threshold.read();
        if (updateButton != null && updates != session.updates().view()) updateContent();
    }

    @Override void updateContent() {
        count = mapStatus();
        updates = session.updates().view();
        switch (page) {
            case NAVIGATION -> {
                miniSwitch.describe(MinimapHud.settings().visible() ? "Hide minimap" : "Show minimap", null);
                waypointSwitch.describe("Waypoints " + text(settings.markers() ? "on" : "off"), null);
                trailSwitch.describe("Trail guide " + text(settings.trail() ? "on" : "off"), null);
            }
            case MISC -> pickaxe.describe("Pickaxe HUD " + text(session.mineLayout().pickaxeVisible() ? "on" : "off"),
                    "Your pickaxe and equipped enchants");
            case WARNINGS -> attackWarning.describe("Attack warning " + text(styles.get().attackWarning() ? "on" : "off"),
                    "Red edges inside mob attacks");
            case TWEAKS -> {
                ghostCursorFix.describe("Ghost cursor fix " + text(settings.ghostCursorFix() ? "on" : "off"), CURSOR_HINT);
                openingMode.describe("Loot openings · " + settings.openings().label, "Choose reel, summary, or off");
            }
            case TURBO -> {
                turboWarning.describe("Turbo warning " + text(styles.get().turboWarning() ? "on" : "off"),
                        "Show a purple glow while mining");
                threshold.read();
                turboDismiss.describe("Turbo dismiss. " + dismissEffect(), dismissEffect());
            }
            case HOME -> {
                updateLabel = UpdateScreen.homeLabel(updates);
                updateButton.setVisible(!updateLabel.isEmpty());
                updateButton.active = updates.offer() || updates.phase() == ModUpdates.Phase.FAILED;
                updateButton.describe(updateLabel, updates.offer() ? UpdateScreen.INSTALL_HINT : null);
            }
            case SETTINGS -> {
                sync.active = view.status() != PoiRepository.Status.LOADING;
                map = count + (view.status() == PoiRepository.Status.READY ? " · Up to date" : "");
                updateLabel = UpdateScreen.summary(updates);
                updateButton.describe("Updates · " + updateLabel, "Check Modrinth and choose when to install updates");
            }
        }
    }

    @Override void drawContent(MenuArt a) {
        if (page == Page.TURBO) {
            var row = layout.fullRow(1, 3);
            a.rect(row, PANEL);
            a.right("%", row.right() - 2, row.cy(), PURPLE);
        }
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (thresholdField != null && thresholdField.isFocused()) {
            if (event.isConfirmation()) {
                setFocused(null);
                return true;
            }
            return super.keyPressed(event);
        }
        if (menuKey != null && menuKey.matches(event) && !event.repeat()) {
            if (parent instanceof ExilesMenuScreen home) home.onClose();
            else onClose();
            return true;
        }
        return super.keyPressed(event);
    }
}
