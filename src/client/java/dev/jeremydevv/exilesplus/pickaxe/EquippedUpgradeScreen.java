package dev.jeremydevv.exilesplus.pickaxe;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractStringWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.dialog.DialogConnectionAccess;
import net.minecraft.client.gui.screens.dialog.DialogListDialogScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.CommonDialogData;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.dialog.DialogListDialog;
import net.minecraft.server.dialog.body.ItemBody;
import net.minecraft.server.dialog.body.PlainMessage;

/** Vanilla renders and lays out the entire server dialog, including its socket hit regions. */
public final class EquippedUpgradeScreen extends DialogListDialogScreen {
    private static final long HOLD = 650_000_000L;
    private static final long TIMEOUT = 5_000_000_000L;
    private final EnchantLoadout page;
    private final DialogConnectionAccess connection;
    private EnchantLoadout.Socket pressed;
    private long pressedAt;
    private UpgradeRequest pending;
    private long sentAt;
    private boolean waiting;
    private List<ClientTooltipComponent> hoverLines;
    private int hoverX, hoverY;
    private Identifier tooltipStyle;

    public static EquippedUpgradeScreen create(Dialog source, Screen previous, DialogConnectionAccess connection) {
        if (!(source instanceof DialogListDialog dialog) || dialog.common().body().size() != 1
                || !(dialog.common().body().getFirst() instanceof ItemBody body)
                || !EnchantLoadout.MODEL.equals(body.item().get(DataComponents.ITEM_MODEL))
                || body.description().isEmpty()) return null;
        var page = new EnchantLoadout(body);
        if (page.sockets.isEmpty()) return null;
        var message = body.description().get();
        var decorated = new PlainMessage(page.decorate(message.contents()), message.width());
        var item = new ItemBody(body.item(), Optional.of(decorated), body.showDecorations(), body.showTooltip(), body.width(), body.height());
        var common = dialog.common();
        var frame = new CommonDialogData(common.title(), common.externalTitle(), common.canCloseWithEscape(),
                common.pause(), common.afterAction(), List.of(item), common.inputs());
        var screen = new EquippedUpgradeScreen(previous, new DialogListDialog(frame, dialog.dialogs(),
                dialog.exitAction(), dialog.columns(), dialog.buttonWidth()), connection, page);
        if (Minecraft.getInstance().gui.screen() instanceof EquippedUpgradeScreen old && old.waiting) {
            screen.pending = old.pending;
            screen.sentAt = old.sentAt;
            old.pending = null;
        }
        return screen;
    }

    private EquippedUpgradeScreen(Screen parent, DialogListDialog dialog, DialogConnectionAccess connection, EnchantLoadout page) {
        super(parent, dialog, connection);
        this.page = page;
        this.connection = connection;
    }

    private EnchantLoadout.Socket socketAt(double x, double y) {
        GuiEventListener child = this;
        while (child instanceof ContainerEventHandler container) child = container.getChildAt(x, y).orElse(null);
        if (!(child instanceof AbstractStringWidget text)) return null;
        var finder = new ActiveTextCollector.ClickableStyleFinder(font, (int)x, (int)y);
        text.visitLines(finder);
        var style = finder.result();
        return style == null ? null : page.sockets.get(style.getClickEvent());
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (event.buttonInfo().isRightMouse() && pending != null) return true;
        pressed = null;
        pending = null;
        if (event.buttonInfo().isRightMouse()) {
            var target = socketAt(event.x(), event.y());
            if (target != null && target.level() < 100) {
                pressed = target;
                pressedAt = System.nanoTime();
                return true;
            }
        }
        return super.mouseClicked(event, twice);
    }

    @Override public void mouseMoved(double x, double y) {
        if (pressed != null && pressed != socketAt(x, y)) pressed = null;
        super.mouseMoved(x, y);
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (pressed != null && pressed != socketAt(event.x(), event.y())) pressed = null;
        return super.mouseDragged(event, dx, dy);
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (!event.buttonInfo().isRightMouse() || pressed == null) return super.mouseReleased(event);
        var target = pressed;
        pressed = null;
        if (minecraft.isWindowActive() && target == socketAt(event.x(), event.y()))
            send(UpgradeRequest.start(page, target, System.nanoTime() - pressedAt >= HOLD));
        return true;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        pressed = null;
        pending = null;
        return super.keyPressed(event);
    }

    @Override public void removed() {
        pressed = null;
        pending = null;
        super.removed();
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        int x = g.mouseX(), y = g.mouseY();
        if (x != hoverX || y != hoverY || hoverLines == null) {
            hoverX = x;
            hoverY = y;
            hoverLines = List.of();
            var target = socketAt(x, y);
            if (target != null && page.hints.containsKey(target.click())) {
                var stack = page.hints.get(target.click()).create();
                var lines = new ArrayList<ClientTooltipComponent>();
                var text = Screen.getTooltipFromItem(minecraft, stack);
                int end = text.size();
                while (end > 1 && text.get(end - 1).getString().isBlank()) end--;
                for (var line : text.subList(0, end))
                    lines.add(ClientTooltipComponent.create(line.getVisualOrderText()));
                stack.getTooltipImage().ifPresent(image -> lines.add(1, ClientTooltipComponent.create(image)));
                lines.add(new UpgradeHint(() -> pressed == target
                        ? Math.clamp((float)(System.nanoTime() - pressedAt) / HOLD, 0f, 1f) : -1));
                hoverLines = lines;
                tooltipStyle = stack.get(DataComponents.TOOLTIP_STYLE);
            }
        }
        if (!hoverLines.isEmpty()) {
            g.nextStratum();
            g.tooltip(font, hoverLines, x, y, DefaultTooltipPositioner.INSTANCE, tooltipStyle, 1);
        }
    }

    @Override protected void repositionElements() {
        super.repositionElements();
        hoverLines = null;
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        pressed = null;
        hoverLines = null;
        return super.mouseScrolled(x, y, dx, dy);
    }

    private void send(UpgradeRequest step) {
        if (step == null || !(step.click() instanceof ClickEvent.Custom callback)) return;
        waiting = step.reply() != UpgradeRequest.Reply.FINISHED;
        pending = waiting ? step : null;
        sentAt = System.nanoTime();
        connection.sendCustomAction(callback.id(), callback.payload());
    }

    @Override public void tick() {
        super.tick();
        if (!minecraft.isWindowActive() || minecraft.gui.overlay() != null) {
            pressed = null;
            pending = null;
            return;
        }
        long now = System.nanoTime();
        if (pressed != null && now - pressedAt >= HOLD) {
            var target = pressed;
            pressed = null;
            var mouse = minecraft.mouseHandler;
            if (target == socketAt(mouse.getScaledXPos(minecraft.getWindow()), mouse.getScaledYPos(minecraft.getWindow())))
                send(UpgradeRequest.start(page, target, true));
        }
        if (pending == null) return;
        if (now - sentAt > TIMEOUT) {
            pending = null;
            return;
        }
        if (waiting || now - sentAt < 150_000_000L) return;
        var request = pending;
        pending = null;
        send(request.next(page));
    }
}
