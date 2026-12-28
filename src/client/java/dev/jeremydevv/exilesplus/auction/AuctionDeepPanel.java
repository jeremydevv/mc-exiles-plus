package dev.jeremydevv.exilesplus.auction;

import dev.jeremydevv.exilesplus.guide.MenuArt;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.world.item.ItemStack;

/** Local controls for scanning Browse pages. The query never goes to the server. */
final class AuctionDeepPanel {
    private static final int PAGE_SIZE = 5;
    private final AuctionScreen screen;
    private EditBox field;
    private AuctionButton submit;
    private String previousStatus = "";
    private String previousQuery = "";
    private List<Integer> cachedPages = List.of();
    private int cachedPage;
    private int cachedOffset;
    private long nextCacheCheck;
    private boolean filterCached, localQuery;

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
        cachedPage = 0;
        state.panel = !state.panel;
        screen.refreshView();
    }

    void tick() {
        var state = AuctionDeepSearch.state(screen);
        if (state == null) return;
        AuctionDeepSearch.tick(screen);
        long now = System.nanoTime();
        boolean queryChanged = state.panel && !previousQuery.equals(field.getValue());
        boolean cacheChanged = queryChanged;
        if (state.panel && now >= nextCacheCheck) {
            nextCacheCheck = now + 500_000_000L;
            cacheChanged |= !cachedPages.equals(List.copyOf(AuctionDeepSearch.pages(screen).keySet()));
        }
        if (cacheChanged || !previousStatus.equals(state.status)) {
            if (cacheChanged) {
                cachedOffset = 0;
                if (queryChanged) {
                    localQuery = true;
                    state.resultPage = 0;
                    cachedPage = 0;
                }
            }
            previousStatus = state.status;
            screen.refreshView();
        }
        if (submit != null && state.panel) {
            submit.active = !state.expired && (state.busy() || state.expected == 0);
        }
    }

    void add(LinearLayout body, int width, Font font) {
        var state = AuctionDeepSearch.state(screen);
        if (state == null || !state.panel) return;
        int buttonWidth = Math.min(66, width / 3);
        var snapshots = AuctionDeepSearch.pages(screen);
        cachedPages = List.copyOf(snapshots.keySet());
        if (!snapshots.containsKey(cachedPage) || state.busy()) cachedPage = 0;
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
        String action = state.busy() ? "Stop" : field.getValue().isBlank() ? "Load all" : "Scan";
        submit = button(font, action, buttonWidth, AuctionButton.Kind.PRIMARY, () -> {
            cachedPage = 0;
            localQuery = false;
            if (state.busy()) AuctionDeepSearch.stop(screen);
            else AuctionDeepSearch.start(screen, field.getValue());
            screen.refreshView();
        });
        submit.active = !state.expired && (state.busy() || state.expected == 0);
        toolbar.addChild(submit);
        body.addChild(toolbar);
        previousStatus = state.status;
        previousQuery = field.getValue();
        var controls = LinearLayout.horizontal().spacing(4);
        controls.defaultCellSetting().alignVerticallyMiddle();
        boolean cached = cachedPage != 0;
        var toggle = button(font, cached ? "Results" : "Cached", buttonWidth, AuctionButton.Kind.CONTROL, () -> {
            filterCached = true;
            if (cached) preview(0);
            else preview(cachedPages.contains(state.page) ? state.page : cachedPages.getFirst());
        });
        toggle.active = !state.busy() && state.expected == 0 && !cachedPages.isEmpty();
        controls.addChild(toggle);
        boolean local = !state.busy() && localQuery;
        var matches = cached ? List.<AuctionDeepSearch.Result>of()
                : local ? AuctionDeepSearch.Scan.localResults(snapshots, previousQuery)
                : AuctionDeepSearch.results(screen);
        String status = state.status;
        if (cached) status = "Page " + cachedPage + " · Read only";
        else if (local && !previousQuery.isBlank()) {
            status = matches.size() + " matches · " + cachedPages.size() + "/" + state.total + " cached";
        } else if (status.isBlank() || local) {
            status = cachedPages.size() + "/" + state.total + " pages cached";
        } else if (state.query.isBlank() && !state.busy()) {
            status += " · " + cachedPages.size() + " cached";
        }
        controls.addChild(new StringWidget(Component.literal(status).withColor(MenuArt.MUTED), font)
                .setMaxWidth(width - buttonWidth - 4));
        body.addChild(controls);
        if (cached) {
            var rows = snapshots.get(cachedPage);
            if (filterCached && !previousQuery.isBlank()) {
                rows = rows.stream().filter(row -> AuctionPageCache.matches(row, previousQuery)).toList();
            }
            addRows(body, width, font, buttonWidth, state, rows, true);
            addCachedPager(body, font, buttonWidth);
            return;
        }
        addRows(body, width, font, buttonWidth, state, matches, false);
    }

    private void preview(int page) {
        cachedPage = page;
        cachedOffset = 0;
        screen.refreshView();
    }

    private void addCachedPager(LinearLayout body, Font font, int width) {
        if (cachedPages.size() < 2) return;
        int index = cachedPages.indexOf(cachedPage);
        var pager = LinearLayout.horizontal().spacing(4);
        var back = button(font, "Prev page", width, AuctionButton.Kind.CONTROL,
                () -> preview(cachedPages.get(index - 1)));
        back.active = index > 0;
        pager.addChild(back);
        var next = button(font, "Next page", width, AuctionButton.Kind.CONTROL,
                () -> preview(cachedPages.get(index + 1)));
        next.active = index + 1 < cachedPages.size();
        pager.addChild(next);
        body.addChild(pager);
    }

    private void addRows(LinearLayout body, int width, Font font, int buttonWidth,
                         AuctionDeepSearch.Scan state, List<AuctionDeepSearch.Result> rows, boolean cached) {
        if (cached && rows.isEmpty()) {
            body.addChild(new StringWidget(Component.literal("No matches on this page").withColor(MenuArt.MUTED), font));
        }
        int pages = (rows.size() + PAGE_SIZE - 1) / PAGE_SIZE;
        int index = Math.clamp(cached ? cachedOffset : state.resultPage, 0, Math.max(0, pages - 1));
        int from = index * PAGE_SIZE;
        var gems = new AuctionBoard.Gems();
        for (var entry : rows.subList(from, Math.min(rows.size(), from + PAGE_SIZE))) {
            var line = LinearLayout.horizontal().spacing(4);
            var action = new ResultRow(font, gems, entry, cached ? width : width - buttonWidth - 4,
                    () -> {
                        filterCached = false;
                        preview(entry.page());
                    });
            action.active = !cached && !state.busy() && cachedPages.contains(entry.page());
            line.addChild(action);
            if (!cached) {
                var go = button(font, "Go " + entry.page(), buttonWidth, AuctionButton.Kind.CONTROL, () -> go(entry));
                go.active = !state.expired && state.destination == null && (state.busy() || state.expected == 0);
                line.addChild(go);
            }
            body.addChild(line);
        }
        if (pages > 1) {
            var pager = LinearLayout.horizontal().spacing(5);
            pager.defaultCellSetting().alignVerticallyMiddle();
            var back = button(font, "Prev", buttonWidth, AuctionButton.Kind.CONTROL, () -> {
                if (cached) cachedOffset = index - 1;
                else state.resultPage = index - 1;
                screen.refreshView();
            });
            back.active = index > 0;
            pager.addChild(back);
            pager.addChild(new StringWidget(Component.literal((index + 1) + "/" + pages)
                    .withColor(MenuArt.SILVER), font));
            var next = button(font, "Next", buttonWidth, AuctionButton.Kind.CONTROL, () -> {
                if (cached) cachedOffset = index + 1;
                else state.resultPage = index + 1;
                screen.refreshView();
            });
            next.active = index + 1 < pages;
            pager.addChild(next);
            body.addChild(pager);
        }
    }

    private static final class ResultRow extends Button {
        private final Font font;
        private final AuctionBoard.Gems gems;
        private final AuctionDeepSearch.Result entry;
        private final ItemStack stack;
        private final AuctionBoard.ItemPreview preview = new AuctionBoard.ItemPreview();

        ResultRow(Font font, AuctionBoard.Gems gems, AuctionDeepSearch.Result entry, int width, Runnable action) {
            super(0, 0, width, 20, Component.literal(entry.title() + "\n" + entry.detail() + "\n" + entry.price()),
                    ignored -> action.run(), DEFAULT_NARRATION);
            this.font = font;
            this.gems = gems;
            this.entry = entry;
            stack = entry.item().create();
        }

        @Override protected void extractContents(GuiGraphicsExtractor graphics) {
            int x = getX(), y = getY(), right = getRight() - 6;
            boolean hot = active && isHighlighted();
            graphics.fill(x, y, getRight(), getBottom(), hot ? MenuArt.HOT : MenuArt.ROW);
            if (hot) graphics.fill(x, y, x + 2, getBottom(), MenuArt.GOLD);
            graphics.item(stack, x + 4, y + 2);
            preview.show(graphics, font, stack, isHighlighted(), entry.detail(), entry.price());
            if (!entry.price().isBlank()) {
                right = gems.draw(graphics, font, entry.price(), right, y + 10, AuctionBoard.GEM_COLOR);
            }
            if (active) {
                String label = "View";
                right -= font.width(label) + 6;
                graphics.text(font, label, right, y + 6, MenuArt.GOLD, false);
                right -= 6;
            }
            int available = right - x - 24;
            if (available <= 0) return;
            String name = entry.title();
            if (font.width(name) > available) {
                name = font.plainSubstrByWidth(name, Math.max(0, available - font.width("…"))) + "…";
            }
            graphics.text(font, name, x + 24, y + 6, MenuArt.WHITE, false);
        }
    }

    private void go(AuctionDeepSearch.Result result) {
        var state = AuctionDeepSearch.state(screen);
        if (state == null || state.destination != null) return;
        if (AuctionDeepSearch.go(screen, result)) {
            state.panel = false;
        }
        localQuery = false;
        screen.refreshView();
    }

    private static AuctionButton button(Font font, String text, int width, AuctionButton.Kind kind, Runnable action) {
        return new AuctionButton(font, new CommonButtonData(Component.literal(text), width), width, kind, action);
    }
}
