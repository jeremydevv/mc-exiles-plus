package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.guide.MenuLayout.Box;
import java.time.Duration;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

/** Keep Minecraft's focus, hit-testing, keyboard handling, click sound and screen reader support. */
public final class MenuButton extends AbstractButton {
    @FunctionalInterface
    interface Paint {
        void draw(MenuArt art, Box box, boolean hot, boolean enabled);
    }

    private final Font font;
    private Box box;
    private final Runnable action;
    private final Paint paint;

    MenuButton(Font font, Box box, String name, Runnable action, Paint paint) {
        super(box.x(), box.y(), box.w(), box.h(), Component.literal(name));
        this.font = font;
        this.box = box;
        this.action = action;
        this.paint = paint;
        setTooltipDelay(Duration.ofMillis(430));
    }

    public static MenuButton mapAction(Font font, int x, int y, int width, String label, Runnable action) {
        Box box = new Box(x, y, width, 20);
        return new MenuButton(font, box, label, action, null);
    }

    void bounds(Box next) {
        if (next.equals(box)) return;
        box = next;
        setX(next.x());
        setY(next.y());
        setSize(next.w(), next.h());
    }

    void describe(String label, String tooltip) {
        setMessage(Component.literal(label));
        setTooltip(tooltip == null || tooltip.isBlank() ? null : Tooltip.create(Component.literal(tooltip)));
    }

    @Override protected void extractContents(GuiGraphicsExtractor g) {
        var art = new MenuArt.Native(font, g);
        boolean hot = active && isHighlighted();
        if (paint != null) paint.draw(art, box, hot, active);
        else art.action(box, null, getMessage().getString(), hot, active, MenuArt.GOLD);
    }

    @Override public void onPress(InputWithModifiers input) { if (active) action.run(); }
    @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
}
