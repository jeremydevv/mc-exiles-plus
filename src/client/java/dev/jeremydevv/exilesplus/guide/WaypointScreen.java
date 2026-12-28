package dev.jeremydevv.exilesplus.guide;

import com.mojang.blaze3d.platform.InputConstants;
import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.guide.MenuLayout.Box;
import dev.jeremydevv.exilesplus.poi.GuideSettings;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import static dev.jeremydevv.exilesplus.guide.MenuArt.*;

/** Two independent style controls and a range dropdown. Preview uses the HUD's real opacity and scale. */
final class WaypointScreen extends MenuScreen {
    static final List<Integer> RANGES = List.of(50, 75, 150, GuideSettings.MAX_RADIUS);
    private final StylePreferences styles;
    private final MenuButton[] choices = new MenuButton[RANGES.size()];
    private MenuButton range, markers;
    private MenuLayout.WaypointControls controls;
    private Slider size, fade;
    private int selected = -1;
    private String distance;

    WaypointScreen(ExilesMenuScreen parent, GuideSession session, StylePreferences styles) {
        super(parent, session, "Waypoints");
        this.styles = styles;
    }

    @Override void buildContent() {
        selected = -1;
        controls = layout.waypoints(choices.length);
        markers = button(controls.markers(), "Waypoints", () -> change(GuideSettings::toggleMarkers),
                (a, b, hot, active) -> {
                    a.rect(b, hot ? HOT : PANEL);
                    a.text("Waypoints", b.x() + 8, b.cy(), WHITE);
                    a.toggle(b.right() - 20, b.cy(), settings.markers(), hot);
                });
        range = button(controls.range(), "Marker range", this::openPicker, (a, b, hot, active) -> {
            a.rect(b, hot || selected >= 0 ? HOT : PANEL);
            a.text("Marker range", b.x() + 7, b.cy(), WHITE);
            a.right(distance, b.right() - 21, b.cy(), GOLD);
            MenuIcon.DOWN.draw(a, b.right() - 10, b.cy(), 1, SILVER);
        });
        size = addRenderableWidget(new Slider(controls.size(), true));
        fade = addRenderableWidget(new Slider(controls.fade(), false));
        button(controls.reset(), "Reset style", () -> {
            styles.change(styles.get().withFade(100).withSize(100));
            updateContent();
        }, (a, b, hot, active) -> a.action(b, MenuIcon.REFRESH, "Reset style", hot, active, SILVER));
        for (int i = 0; i < choices.length; i++) {
            int index = i, metres = RANGES.get(i);
            Box option = controls.option(i);
            var choice = new MenuButton(font, option, metres + " m", () -> choose(index), (a, b, hot, active) -> {
                a.rect(b, hot || selected == index ? HOT : PANEL);
                a.text(metres + " m", b.x() + 8, b.cy(), metres == settings.radius() ? GOLD : WHITE);
                if (metres == settings.radius()) MenuIcon.CHECK.draw(a, b.right() - 10, b.cy(), 1, MINT);
            });
            choice.setVisible(false);
            choices[i] = addWidget(choice);
        }
    }

    private void openPicker() {
        selected = Math.max(0, RANGES.indexOf(settings.radius()));
        for (var button : choices) button.setVisible(true);
        setInitialFocus(choices[selected]);
    }

    private void closePicker() {
        selected = -1;
        for (var button : choices) button.setVisible(false);
        setInitialFocus(range);
    }

    private void choose(int index) {
        closePicker();
        change(s -> new GuideSettings(s.markers(), s.trail(), RANGES.get(index), s.hiddenLayers(), s.hiddenPoints(), s.openings(), s.ghostCursorFix()));
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (selected < 0) {
            boolean handled = super.mouseClicked(event, doubled);
            // Minecraft focuses the clicked button after dispatch. An opened picker owns focus.
            if (selected >= 0) setInitialFocus(choices[selected]);
            return handled;
        }
        for (var option : choices) if (option.mouseClicked(event, doubled)) return true;
        closePicker();
        return true;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (selected < 0) return super.keyPressed(event);
        if (event.key() == InputConstants.KEY_TAB) {
            closePicker();
            return super.keyPressed(event);
        }
        if (event.isEscape()) closePicker();
        else if (event.isUp() || event.isDown()) {
            selected = Math.floorMod(selected + (event.isUp() ? -1 : 1), choices.length);
            setInitialFocus(choices[selected]);
        } else if (event.isSelection() || event.isConfirmation()) choose(selected);
        return true;
    }

    @Override void updateContent() {
        distance = settings.radius() + " m";
        markers.describe("Waypoints " + text(settings.markers() ? "on" : "off"), null);
        range.describe("Marker range " + distance, null);
        size.read();
        fade.read();
    }

    @Override public void tick() {
        super.tick();
        size.read();
        fade.read();
    }

    @Override void drawContent(MenuArt a) {
        Box b = controls.preview();
        if (b.h() == 0) return;
        a.rect(b, BAR);
        a.fill(b.cx(), b.y() + 5, b.cx() + 1, b.bottom() - 5, EDGE);
        a.centered("Nearby", b.x() + b.w() / 4, b.cy() - 11, MUTED);
        a.centered("Distant", b.x() + 3 * b.w() / 4, b.cy() - 11, MUTED);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        var b = controls.preview();
        if (b.h() > 0) {
            sample(g, b.x() + b.w() / 4, b.cy() + 6, 15);
            sample(g, b.x() + 3 * b.w() / 4, b.cy() + 6, 150);
        }
        if (selected < 0) return;
        var dropdown = controls.dropdown();
        g.nextStratum();
        g.fill(dropdown.x(), dropdown.y(), dropdown.right(), dropdown.bottom(), 0xff222929);
        for (MenuButton option : choices) option.extractRenderState(g);
    }

    private void sample(GuiGraphicsExtractor g, int x, int y, int metres) {
        String name = "Spawn", range = metres + " m";
        int offset = font.width(name) + 21;
        int w = offset + font.width(range) + 5;
        int alpha = styles.get().alpha(metres, false);
        float scale = styles.get().scale(metres, false);
        var pose = g.pose();
        pose.pushMatrix();
        try {
            pose.translate(Math.round(x - w * scale / 2), Math.round(y - 7 * scale)).scale(scale);
            g.fill(0, 0, w, 14, MarkerSet.fade(0xd0151921, alpha));
            PoiIcon.SPAWN.draw(g, font, "spawn", 4, 3, alpha);
            g.text(font, name, 15, 3, MarkerSet.fade(WHITE, alpha), false);
            g.text(font, range, offset, 3, MarkerSet.fade(SILVER, alpha), false);
        } finally { pose.popMatrix(); }
    }

    @Override public void removed() { styles.flush(); super.removed(); }

    private final class Slider extends AbstractSliderButton {
        private final Box box;
        private final boolean sizing;
        private final String name;
        private int adjustment = Integer.MIN_VALUE;
        private String percent;

        Slider(Box box, boolean sizing) {
            super(box.x(), box.y(), box.w(), box.h(), Component.empty(), .5);
            this.box = box;
            this.sizing = sizing;
            name = sizing ? "Distant size" : "Distant fade";
            setTooltip(Tooltip.create(Component.literal("0% is normal. −200% divides the effect by 3. +200% multiplies it by 3.")));
            read();
        }

        void read() {
            int next = GuideStyle.adjustmentFor(sizing ? styles.get().size() : styles.get().fade());
            if (next != adjustment) {
                value = .5 + next / (2.0 * GuideStyle.MAX_ADJUSTMENT);
                updateMessage();
            }
        }

        private int thumbAdjustment() {
            return (int) Math.round((2 * value - 1) * GuideStyle.MAX_ADJUSTMENT);
        }

        @Override protected void updateMessage() {
            adjustment = thumbAdjustment();
            percent = (adjustment > 0 ? "+" : "") + adjustment + "%";
            setMessage(Component.literal(name + " " + percent));
        }

        @Override protected void applyValue() {
            double n = GuideStyle.strengthAt(thumbAdjustment());
            var style = styles.get();
            styles.change(sizing ? style.withSize(n) : style.withFade(n));
        }

        @Override public void extractWidgetRenderState(GuiGraphicsExtractor g) {
            var a = new MenuArt.Native(WaypointScreen.this.font, g);
            boolean hot = isHighlighted();
            a.rect(box, hot ? HOT : PANEL);
            a.text(name, box.x() + 7, box.y() + 9, WHITE);
            a.right(percent, box.right() - 7, box.y() + 9, GOLD);
            int y = box.bottom() - 8, x = box.x() + 4 + (int) Math.round((box.w() - 8) * value);
            a.fill(box.x() + 4, y - 2, box.right() - 4, y + 2, DARK);
            a.fill(box.x() + 4, y - 2, x, y + 2, sizing ? BLUE : GOLD);
            a.fill(box.cx(), y - 3, box.cx() + 1, y + 3, SILVER);
            a.fill(x - 4, y - 5, x + 4, y + 5, DARK);
            a.fill(x - 3, y - 4, x + 3, y + 4, hot ? WHITE : SILVER);
            handleCursor(g);
        }
    }
}
