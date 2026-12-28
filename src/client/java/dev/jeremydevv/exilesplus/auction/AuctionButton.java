package dev.jeremydevv.exilesplus.auction;

import dev.jeremydevv.exilesplus.guide.MenuArt;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dialog.CommonButtonData;

/** Native input/focus behavior with a compact auction-specific face. */
final class AuctionButton extends Button {
    enum Kind { TAB, CONTROL, ROW, FOOTER, PRIMARY }

    private final Font font;
    private final Kind kind;
    private boolean selected;
    private enum Icon { SORT, CLEAR }
    private Icon icon;

    void sortIcon() {
        icon = Icon.SORT;
        Component label = Component.literal("Sort: " + getMessage().getString());
        setMessage(label);
        setTooltip(Tooltip.create(label));
    }

    void clearIcon() {
        icon = Icon.CLEAR;
        setMessage(Component.literal("Clear search"));
        setTooltip(Tooltip.create(getMessage()));
    }

    void select(boolean value) { selected = value; }

    AuctionButton(Font font, CommonButtonData data, int width, Kind kind, Runnable action) {
        super(0, 0, width, kind == Kind.ROW ? 23 : kind == Kind.TAB ? 18 : 20, data.label(), ignored -> action.run(), DEFAULT_NARRATION);
        this.font = font;
        this.kind = kind;
        data.tooltip().ifPresent(text -> setTooltip(Tooltip.create(text)));
        if (data.tooltip().isEmpty() && font.width(data.label()) > width - 14)
            setTooltip(Tooltip.create(data.label()));
    }

    @Override protected void extractContents(GuiGraphicsExtractor g) {
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        boolean hot = active && isHighlighted();
        boolean tab = kind == Kind.TAB;
        int accent = kind == Kind.FOOTER ? MenuArt.MINT : MenuArt.GOLD;
        int background = switch (kind) {
            case TAB -> selected ? MenuArt.HOT : MenuArt.BAR;
            case CONTROL -> MenuArt.PANEL;
            case ROW -> MenuArt.ROW;
            case FOOTER -> MenuArt.PANEL;
            case PRIMARY -> MenuArt.GOLD;
        };
        if (!active) background = MenuArt.DARK;
        if (hot) background = kind == Kind.PRIMARY ? MenuArt.MINT : MenuArt.HOT;
        g.fill(x, y, x + w, y + h, background);
        if (tab && selected) g.fill(x, y + h - 2, x + w, y + h, accent);
        if (hot) g.outline(x, y, w, h, accent);
        if (icon != null) {
            drawIcon(g, x + w / 2, y + h / 2, active ? MenuArt.GOLD : MenuArt.MUTED);
            return;
        }
        String label = getMessage().getString();
        if (tab && label.startsWith("My listings ") && font.width(label) > w - 8)
            label = "My listings";
        if (kind == Kind.CONTROL && label.endsWith(" first") && font.width(label) > w - 8)
            label = label.substring(0, label.length() - " first".length());
        if (font.width(label) > w - 8) {
            label = font.plainSubstrByWidth(label, Math.max(0, w - 8 - font.width("…"))) + "…";
        }
        int start = kind == Kind.ROW ? x + 7 : x + (w - font.width(label)) / 2;
        int color = tab ? MenuArt.SILVER : MenuArt.WHITE;
        if (selected) color = MenuArt.GOLD;
        if (kind == Kind.PRIMARY) color = MenuArt.BASE;
        if (!active) color = MenuArt.MUTED;
        g.text(font, label, start, y + (h - font.lineHeight) / 2 + 1, color, false);
    }

    private void drawIcon(GuiGraphicsExtractor g, int x, int y, int ink) {
        if (icon == Icon.CLEAR) {
            for (int i = -4; i <= 4; i++) {
                g.fill(x + i, y + i, x + i + 1, y + i + 1, ink);
                g.fill(x + i, y - i, x + i + 1, y - i + 1, ink);
            }
            return;
        }
        for (int i = 0; i < 3; i++) {
            int top = y - 5 + i * 4;
            g.fill(x - 5, top, x + 5 - i * 3, top + 2, ink);
        }
    }
}
