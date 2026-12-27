package dev.jeremydevv.exilesplus.auction;

import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.FocusableTextWidget;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.layouts.SpacerElement;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import net.minecraft.client.gui.screens.dialog.body.DialogBodyHandlers;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.dialog.body.ItemBody;
import net.minecraft.server.dialog.body.PlainMessage;

public final class AuctionBody {
    private AuctionBody() {}

    public static void add(DialogScreen<?> screen, LinearLayout column, List<DialogBody> body, int width) {
        if (body.isEmpty()) return;
        var content = LinearLayout.vertical().spacing(4);
        content.defaultCellSetting().alignHorizontallyLeft();
        for (var element : body) {
            if (element instanceof PlainMessage message) {
                addText(screen, content, message.contents(), width);
            } else if (element instanceof ItemBody item) {
                addItem(screen, content, item, width);
            } else {
                content.addChild(DialogBodyHandlers.createBodyElement(screen, element));
            }
        }
        // Keep short descriptions aligned with the left edge of the centered column.
        content.arrangeElements();
        if (content.getHeight() > 0) {
            content.addChild(SpacerElement.width(width));
            column.addChild(content);
        }
    }

    private static void addItem(DialogScreen<?> screen, LinearLayout content, ItemBody item, int width) {
        int size = Math.min(24, width);
        var icon = new ItemBody(item.item(), Optional.empty(), item.showDecorations(), item.showTooltip(), size, size);
        var row = LinearLayout.horizontal().spacing(6);
        row.defaultCellSetting().alignVerticallyMiddle();
        row.addChild(DialogBodyHandlers.createBodyElement(screen, icon));
        int remaining = width - size - 6;
        if (remaining >= 32) {
            item.description().ifPresent(message -> addText(screen, row, message.contents(), remaining));
        }
        content.addChild(row);
        if (remaining < 32) {
            item.description().ifPresent(message -> addText(screen, content, message.contents(), width));
        }
    }

    private static void addText(DialogScreen<?> screen, LinearLayout layout, Component source, int width) {
        if (AuctionText.furniture(source)) return;
        var text = Component.empty();
        // Resolve inherited styles before removing layout glyphs. The same run can carry
        // a custom font, a tooltip and an action, including on a single icon.
        source.visitWithoutResult((style, run) -> {
            if (!run.isEmpty() && (style.getClickEvent() != null || style.getHoverEvent() != null
                    || style.getInsertion() != null || !AuctionText.decoration(style))) {
                text.append(Component.literal(run).setStyle(style));
            }
            return Optional.empty();
        }, Style.EMPTY);
        if (text.getSiblings().isEmpty()) return;

        var widget = FocusableTextWidget.builder(text, Minecraft.getInstance().font, 2)
                .maxWidth(width)
                .alwaysShowBorder(false)
                .backgroundFill(FocusableTextWidget.BackgroundFill.NEVER)
                .build();
        widget.setCentered(false);
        widget.setComponentClickHandler(style -> {
            if (style.getClickEvent() != null) screen.runAction(Optional.of(style.getClickEvent()));
        });
        layout.addChild(widget);
    }
}
