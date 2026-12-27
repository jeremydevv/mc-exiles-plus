package dev.jeremydevv.exilesplus.auction;

import dev.jeremydevv.exilesplus.guide.MenuArt;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dialog.CommonButtonData;

/** Local controls for scanning Browse pages. The query never goes to the server. */
final class AuctionDeepPanel {
    private static final int PAGE_SIZE = 5;
    private final AuctionScreen screen;
    private EditBox field;
    private AuctionButton submit;
    private String previousStatus = "";

    AuctionDeepPanel(AuctionScreen screen) { this.screen = screen; }

    boolean open() {
        var state = AuctionDeepSearch.state(screen);
        return state != null && state.panel;
    }

    Optional<EditBox> field() { return open() ? Optional.ofNullable(field) : Optional.empty(); }

    void toggle() {
        var state = AuctionDeepSearch.state(screen);
        if (state == null) return;
        if (state.busy()) AuctionDeepSearch.stop(screen);
        state.panel = !state.panel;
        screen.refreshView();
    }

    void tick() {
        var state = AuctionDeepSearch.state(screen);
        if (state == null) return;
        AuctionDeepSearch.tick(screen);
        if (!previousStatus.equals(state.status)) {
            previousStatus = state.status;
            screen.refreshView();
        }
        if (submit != null && state.panel) {
            submit.active = !state.expired && (state.busy() || state.expected == 0 && !field.getValue().isBlank());
        }
    }

    void add(LinearLayout body, int width, Font font) {
        var state = AuctionDeepSearch.state(screen);
        if (state == null || !state.panel) return;
        int buttonWidth = Math.min(66, width / 3);
        var toolbar = LinearLayout.horizontal().spacing(4);
        if (field == null) {
            field = new EditBox(font, width - buttonWidth - 4, 20, Component.literal("Deep search"));
            field.setMaxLength(64);
            field.setHint(Component.literal("Item, seller or price").withColor(MenuArt.MUTED));
            field.setValue(state.query);
        }
        field.setWidth(width - buttonWidth - 4);
        field.active = !state.expired && !state.busy() && state.expected == 0;
        field.setEditable(field.active);
        toolbar.addChild(field);
        submit = button(font, state.busy() ? "Stop" : "Scan", buttonWidth, AuctionButton.Kind.PRIMARY, () -> {
            if (state.busy()) AuctionDeepSearch.stop(screen);
            else AuctionDeepSearch.start(screen, field.getValue());
            screen.refreshView();
        });
        submit.active = !state.expired && (state.busy() || state.expected == 0 && !field.getValue().isBlank());
        toolbar.addChild(submit);
        body.addChild(toolbar);
        previousStatus = state.status;
        String status = state.status.isBlank() ? "Scan every Browse page for matches" : state.status;
        body.addChild(new StringWidget(Component.literal(status).withColor(MenuArt.MUTED), font).setMaxWidth(width));

        var rows = AuctionDeepSearch.results(screen);
        int pages = (rows.size() + PAGE_SIZE - 1) / PAGE_SIZE;
        state.resultPage = Math.clamp(state.resultPage, 0, Math.max(0, pages - 1));
        int from = state.resultPage * PAGE_SIZE;
        var gems = new AuctionBoard.Gems();
        for (var entry : rows.subList(from, Math.min(rows.size(), from + PAGE_SIZE))) {
            var line = LinearLayout.horizontal().spacing(4);
            var action = new ResultRow(font, gems, entry, width - buttonWidth - 4, () -> go(entry));
            action.active = !state.expired && state.destination == null;
            line.addChild(action);
            var go = button(font, "Go " + entry.page(), buttonWidth, AuctionButton.Kind.CONTROL, () -> go(entry));
            go.active = action.active;
            line.addChild(go);
            body.addChild(line);
        }
        if (pages > 1) {
            var pager = LinearLayout.horizontal().spacing(5);
            pager.defaultCellSetting().alignVerticallyMiddle();
            var back = button(font, "Prev", buttonWidth, AuctionButton.Kind.CONTROL, () -> {
                state.resultPage--;
                screen.refreshView();
            });
            back.active = state.resultPage > 0;
            pager.addChild(back);
            pager.addChild(new StringWidget(Component.literal((state.resultPage + 1) + "/" + pages)
                    .withColor(MenuArt.SILVER), font));
            var next = button(font, "Next", buttonWidth, AuctionButton.Kind.CONTROL, () -> {
                state.resultPage++;
                screen.refreshView();
            });
            next.active = state.resultPage + 1 < pages;
            pager.addChild(next);
            body.addChild(pager);
        }
    }

    private static final class ResultRow extends Button {
        private final Font font;
        private final AuctionBoard.Gems gems;
        private final AuctionDeepSearch.Result entry;

        ResultRow(Font font, AuctionBoard.Gems gems, AuctionDeepSearch.Result entry, int width, Runnable action) {
            super(0, 0, width, 20, Component.literal(entry.title() + "\n" + entry.detail() + "\n" + entry.price()),
                    ignored -> action.run(), DEFAULT_NARRATION);
            this.font = font;
            this.gems = gems;
            this.entry = entry;
            setTooltip(Tooltip.create(getMessage()));
        }

        @Override protected void extractContents(GuiGraphicsExtractor graphics) {
            int x = getX(), y = getY(), right = getRight() - 6;
            boolean hot = active && isHighlighted();
            graphics.fill(x, y, getRight(), getBottom(), hot ? MenuArt.HOT : MenuArt.ROW);
            if (hot) graphics.fill(x, y, x + 2, getBottom(), MenuArt.GOLD);
            if (!entry.price().isBlank()) {
                right = gems.draw(graphics, font, entry.price(), right, y + 10, AuctionBoard.GEM_COLOR);
            }
            int available = right - x - 6;
            if (available <= 0) return;
            String name = entry.title();
            if (font.width(name) > available) {
                name = font.plainSubstrByWidth(name, Math.max(0, available - font.width("…"))) + "…";
            }
            graphics.text(font, name, x + 6, y + 6, MenuArt.WHITE, false);
        }
    }

    private void go(AuctionDeepSearch.Result result) {
        var state = AuctionDeepSearch.state(screen);
        if (state == null || state.destination != null) return;
        AuctionDeepSearch.go(screen, result);
        state.panel = false;
        screen.refreshView();
    }

    private static AuctionButton button(Font font, String text, int width, AuctionButton.Kind kind, Runnable action) {
        return new AuctionButton(font, new CommonButtonData(Component.literal(text), width), width, kind, action);
    }
}
