package dev.jeremydevv.exilesplus.guide;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.counters.CounterKind;
import dev.jeremydevv.exilesplus.guide.MenuLayout.Box;
import dev.jeremydevv.exilesplus.mines.MineLayout;
import dev.jeremydevv.exilesplus.navigation.TrailLine;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import static dev.jeremydevv.exilesplus.guide.HudPlacement.*;

final class MinePlacementScreen extends Screen {
    private static final String HINT = "Drag a widget · Tab selects · R resets";
    private static final int DONE_WIDTH = 38, CONTROL_HEIGHT = 18;
    private final Screen parent;
    private final GuideSession session;
    private final MineLayout layout;
    private int selected;
    private Button done;
    private Box controls;
    private boolean dragging, dirty;
    private double offsetX, offsetY;

    MinePlacementScreen(Screen parent, GuideSession session) {
        this(parent, session, false);
    }

    MinePlacementScreen(Screen parent, GuideSession session, boolean focusMap) {
        super(Component.literal("Move HUD widgets"));
        selected = focusMap && MinimapHud.settings().visible() ? MAP : NONE;
        this.parent = parent;
        this.session = session;
        layout = session.mineLayout();
    }

    MinePlacementScreen(Screen parent, GuideSession session, CounterKind focus) {
        this(parent, session);
        if (layout.visible(focus)) selected = id(focus);
    }

    @Override protected void init() {
        dragging = false;
        done = addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(0, 0, DONE_WIDTH, CONTROL_HEIGHT).build());
        placeControls();
    }

    private void placeControls() {
        controls = freeSpace(font.width(HINT) + 10 + DONE_WIDTH);
        if (controls == null) controls = freeSpace(DONE_WIDTH);
        done.setVisible(controls != null);
        if (controls != null) {
            done.setX(controls.right() - DONE_WIDTH);
            done.setY(controls.y());
        }
    }

    private Box freeSpace(int span) {
        if (width < span + 8) return null;
        for (int y = height - CONTROL_HEIGHT - 4; y >= 4; y -= CONTROL_HEIGHT + 2) {
            for (int x : new int[]{(width - span) / 2, 4, width - span - 4}) {
                Box box = new Box(x, y, span, CONTROL_HEIGHT);
                if (clearOfWidgets(box)) return box;
            }
        }
        return null;
    }

    private boolean clearOfWidgets(Box box) {
        var map = mapBox();
        for (int id = 0; id < COUNT; id++) {
            if (!visible(id, layout, map != null)) continue;
            var b = bounds(id, id == MAP ? MinimapLayout.footprint(map, height) : map);
            if (b.x() < box.right() && b.x() + b.width() > box.x()
                    && b.y() < box.bottom() && b.y() + b.height() > box.y()) return false;
        }
        return true;
    }

    @Override public void extractBackground(GuiGraphicsExtractor g) {
        if (minecraft.level == null) extractPanorama(g);
        minecraft.gui.hud.extractDeferredSubtitles();
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        if (selected != MAP) MinimapHud.draw(g, session, TrailLine.EMPTY, false, -1);
        MineHud.preview(g, session, selected);
        if (selected == MAP) MinimapHud.draw(g, session, TrailLine.EMPTY, true, -1);
        if (!dragging && controls != null && controls.w() > DONE_WIDTH) {
            g.fill(controls.x(), controls.y(), controls.right() - DONE_WIDTH, controls.bottom(), 0xce192020);
            g.text(font, HINT, controls.x() + 5, controls.cy() - 4, MenuArt.SILVER, false);
        }
        if (dragging || hit(g.mouseX(), g.mouseY()) != NONE) g.requestCursor(CursorTypes.RESIZE_ALL);
        super.extractRenderState(g);
    }

    private Box mapBox() {
        return MinimapHud.settings().visible() ? MinimapHud.bounds(width, height) : null;
    }

    private MineLayout.Bounds bounds(int id, Box map) {
        return HudPlacement.bounds(id, layout, width, height, map,
                CounterHud.rows(session, CounterKind.MAP), CounterHud.rows(session, CounterKind.CONTRACT),
                PickaxeHud.rows(session, true), true);
    }

    private int hit(double x, double y) {
        return HudPlacement.hit(selected, layout, width, height, mapBox(),
                CounterHud.rows(session, CounterKind.MAP), CounterHud.rows(session, CounterKind.CONTRACT),
                PickaxeHud.rows(session, true), x, y);
    }

    private void move(int x, int y) {
        if (selected == MAP) MinimapHud.change(MinimapHud.settings().move(x, y, width, height));
        else {
            if (selected == PICKAXE) layout.movePickaxe(x, y, width, height, PickaxeHud.rows(session, true));
            else if (selected == COMBAT) layout.moveCombat(x, y, width, height);
            else if (selected > MAP) {
                var kind = counter(selected);
                layout.move(kind, x, y, width, height, CounterHud.rows(session, kind));
            } else layout.move(MineHud.EVENTS[selected], x, y, width, height);
            dirty = true;
        }
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (!event.isLeftMouse()) return super.mouseClicked(event, doubled);
        int id = hit(event.x(), event.y());
        if (id == NONE) return super.mouseClicked(event, doubled);
        selected = id;
        var b = bounds(id, mapBox());
        offsetX = event.x() - b.x();
        offsetY = event.y() - b.y();
        dragging = true;
        done.setVisible(false);
        return true;
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!dragging || !event.isLeftMouse()) return super.mouseDragged(event, dx, dy);
        move((int) Math.round(event.x() - offsetX), (int) Math.round(event.y() - offsetY));
        return true;
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (!dragging || !event.isLeftMouse()) return super.mouseReleased(event);
        dragging = false;
        placeControls();
        return true;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.isEscape() || dragging) return super.keyPressed(event);
        if (event.key() == InputConstants.KEY_TAB) {
            int step = event.hasShiftDown() ? -1 : 1;
            selected = HudPlacement.next(selected, step, layout, MinimapHud.settings().visible());
            triggerImmediateNarration(true);
            return true;
        }
        if (selected == NONE) return super.keyPressed(event);
        var b = bounds(selected, mapBox());
        switch (event.key()) {
            case InputConstants.KEY_R -> {
                if (selected == MAP) MinimapHud.change(MinimapHud.settings().resetPosition());
                else {
                    if (selected == PICKAXE) layout.resetPickaxePosition();
                    else if (selected == COMBAT) layout.resetCombatPosition();
                    else if (selected > MAP) layout.resetPosition(counter(selected));
                    else layout.resetPosition(MineHud.EVENTS[selected]);
                    dirty = true;
                }
            }
            case InputConstants.KEY_LEFT -> move(b.x() - 1, b.y());
            case InputConstants.KEY_RIGHT -> move(b.x() + 1, b.y());
            case InputConstants.KEY_UP -> move(b.x(), b.y() - 1);
            case InputConstants.KEY_DOWN -> move(b.x(), b.y() + 1);
            default -> { return super.keyPressed(event); }
        }
        placeControls();
        return true;
    }

    @Override public Component getNarrationMessage() {
        if (selected == NONE) return getTitle();
        if (selected == PICKAXE) return Component.literal("Move pickaxe HUD");
        if (selected == COMBAT) return Component.literal("Move combat timer");
        if (selected > MAP) return Component.literal("Move " + CounterHud.title(counter(selected)));
        return Component.literal("Move " + (selected == MAP ? "minimap" : MineHud.EVENTS[selected].title()));
    }

    @Override protected Component getUsageNarration() {
        return Component.literal("Tab selects a widget. Arrow keys move it. R resets its position. Escape finishes.");
    }

    @Override public void removed() {
        boolean mapSaved = MinimapHud.save();
        if (((dirty && !layout.save()) || !mapSaved) && minecraft.player != null) {
            minecraft.player.sendSystemMessage(Component.literal("Exiles+ could not save the HUD layout."));
        }
        dirty = false;
        super.removed();
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }
    @Override public boolean isInGameUi() { return minecraft.level != null; }
    @Override public boolean isPauseScreen() { return false; }
}
