package dev.jeremydevv.exilesplus.auction;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import dev.jeremydevv.exilesplus.guide.MenuArt;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.layouts.FrameLayout;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.layouts.SpacerElement;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.dialog.DialogConnectionAccess;
import net.minecraft.client.gui.screens.dialog.DialogControlSet;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.CommonDialogData;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.dialog.DialogListDialog;
import net.minecraft.server.dialog.MultiActionDialog;
import net.minecraft.server.dialog.NoticeDialog;
import net.minecraft.server.dialog.SimpleDialog;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.dialog.action.StaticAction;
import net.minecraft.server.dialog.input.TextInput;

/** A view of one server-supplied dialog. The next server response creates a new view. */
public final class AuctionScreen extends DialogScreen<NoticeDialog> {
    private final Dialog source;
    private final List<ActionButton> tabs = new ArrayList<>();
    private final List<ActionButton> filters = new ArrayList<>();
    private final List<ActionButton> actions = new ArrayList<>();
    private final List<ActionButton> footer = new ArrayList<>();
    private record Section(AuctionCanvas canvas, List<DialogBody> content) {}
    private final List<Section> sections = new ArrayList<>();
    private final List<LayoutElement> inputs = new ArrayList<>();
    private final AuctionDeepPanel deep = new AuctionDeepPanel(this);
    private AuctionCanvas board;
    private AuctionButton deepToggle;
    private Button viewToggle;
    private FrameLayout masthead;
    private LinearLayout body, footerRow;
    private HeaderAndFooterLayout layout;
    private DialogControlSet controls;
    private final DialogConnectionAccess transport;
    private Optional<EditBox> search = Optional.empty();
    private EditBox filterQuery;
    private int filterLimit;
    private final AuctionSuggestions.Popup suggestions = new AuctionSuggestions.Popup();
    private AuctionSpread spread;
    private final net.minecraft.client.multiplayer.ClientPacketListener server =
            net.minecraft.client.Minecraft.getInstance().getConnection();
    private LinearLayout toolbar;
    private LinearLayout header;
    private boolean initialized;
    private int usedWidth, usedHeight;
    private long lastWheel;
    private long actionTime;
    private int savedCursor;
    private String savedQuery;
    private boolean savedFocus;
    private int headerHeight, footerHeight;
    private AuctionDeepSearch.Loading modal;
    private boolean fromDeep, restoreFocus;
    private String navigationNotice = "";

    public AuctionScreen(Screen previous, Dialog source, DialogConnectionAccess connection) {
        super(previous, frame(source), connection);
        this.source = source;
        Screen predecessor = net.minecraft.client.Minecraft.getInstance().gui.screen();
        transport = connection;
        var remaining = new ArrayList<DialogBody>();
        for (var part : source.common().body()) {
            var decoded = part instanceof PlainMessage text
                    ? AuctionCanvas.decode(text.contents()) : Optional.<AuctionCanvas>empty();
            if (decoded.isPresent()) {
                if (!remaining.isEmpty()) { sections.add(new Section(null, List.copyOf(remaining))); remaining.clear(); }
                sections.add(new Section(decoded.get(), List.of()));
                if (board == null) board = decoded.get();
                AuctionSuggestions.observe(decoded.get());
            } else remaining.add(part);
        }
        if (!remaining.isEmpty()) sections.add(new Section(null, List.copyOf(remaining)));
        AuctionScreen old = predecessor instanceof AuctionScreen other ? other : null;
        // Transport adapters are created per packet. The listener identifies the game connection.
        AuctionSpread prior = old != null && old.server == server ? old.spread : null;
        if (old != null && old.server == server && board != null && AuctionDeepSearch.browse(board)) {
            if (old.modal != null) {
                fromDeep = old.fromDeep;
                if (fromDeep) deep.inherit(old.deep);
                restoreFocus = old.restoreFocus;
                if (old.actionTime == 0) modal = old.modal;
                else navigationNotice = "Review unavailable · select again";
            } else if (!old.navigationNotice.isBlank()) {
                if (old.fromDeep) deep.inherit(old.deep);
                navigationNotice = old.navigationNotice;
                restoreFocus = old.restoreFocus;
            }
        }
        spread = AuctionSpread.attach(board, prior, now(), AuctionPageCache.forConnection(server));
        if (spread != null && prior != null) {
            suggestions.inheritDismissal(old.suggestions);
            if (spread != prior && (prior.waiting() || AuctionDeepSearch.pending(old)
                    || old.modal != null || !navigationNotice.isEmpty())) spread.stop();
        }
        if (spread != null && spread == prior) {
            lastWheel = old.lastWheel;
            old.search.ifPresent(field -> {
                savedQuery = field.getValue();
                savedCursor = field.getCursorPosition();
                savedFocus = field.isFocused();
            });
        }
        if (source instanceof MultiActionDialog multi) {
            multi.actions().forEach(this::group);
            multi.exitAction().ifPresent(footer::add);
        } else if (source instanceof SimpleDialog simple) {
            footer.addAll(simple.mainActions());
        } else if (source instanceof DialogListDialog list) {
            for (var entry : list.dialogs()) {
                var data = new CommonButtonData(entry.value().common().computeExternalTitle(), list.buttonWidth());
                group(new ActionButton(data, Optional.of(new StaticAction(new ClickEvent.ShowDialog(entry)))));
            }
            list.exitAction().ifPresent(footer::add);
        }
    }

    public static boolean supports(Dialog dialog) {
        return (dialog instanceof SimpleDialog || dialog instanceof MultiActionDialog || dialog instanceof DialogListDialog)
                && AuctionText.matches(dialog);
    }

    // Vanilla owns Esc, the warning/info button, value binding and the after-action lifecycle.
    // Supply the body once through our layout while retaining the original cancellation action.
    private static NoticeDialog frame(Dialog source) {
        var original = source.common();
        String name = AuctionText.display(original.title());
        if (name.isBlank()) name = "Auction House";
        var title = Component.literal(name);
        var data = new CommonDialogData(title, original.externalTitle(), original.canCloseWithEscape(),
                original.pause(), original.afterAction(), List.of(), List.of());
        return new NoticeDialog(data, new ActionButton(new CommonButtonData(Component.empty(), 1), source.onCancel()));
    }

    private void group(ActionButton action) {
        String name = AuctionText.readable(action.button().label()).strip().toLowerCase(Locale.ROOT);
        if (List.of("browse", "my listings", "sell", "tax").contains(name)) tabs.add(action);
        else if (name.equals("search") || name.equals("refresh") || name.startsWith("sort:")
                || name.equals("sort") || name.startsWith("filter:") || name.equals("filters")) filters.add(action);
        else actions.add(action);
    }

    private static long now() { return System.nanoTime() / 1_000_000; }
    private int contentWidth() { return Math.clamp(width - 36, 80, spread != null ? 510 : 402); }
    private int browseMargin() { return Math.max(6, (height - 416) / 2); }
    private int resultsHeight() { return Math.max(40, height - 2 * browseMargin() - 62 - toolbar.getHeight()); }

    @Override protected LayoutElement createTitleWithWarningButton() {
        initialized = false;
        masthead = new FrameLayout(contentWidth(), 23);
        super.createTitleWithWarningButton().visitWidgets(widget -> {
            if (widget instanceof Button) masthead.addChild(widget,
                    s -> s.alignHorizontallyRight().alignVerticallyMiddle().paddingRight(24));
        });
        var close = sections.stream().map(Section::canvas).filter(java.util.Objects::nonNull)
                .flatMap(canvas -> canvas.controls().stream()).filter(AuctionBoard::close).findFirst();
        if (close.isPresent() || source.common().canCloseWithEscape()) {
            var label = Component.literal("Close");
            var button = new Button(0, 0, 18, 18, label, ignored -> {
                if (close.isPresent() && close.get().click() != null)
                    super.runAction(Optional.of(close.get().click()));
                else onClose();
            }, java.util.function.Supplier::get) {
                @Override protected void extractContents(GuiGraphicsExtractor g) {
                    int x = getX(), y = getY();
                    if (isHighlighted()) g.fill(x, y, x + 18, y + 18, MenuArt.HOT);
                    int ink = isHighlighted() ? MenuArt.WHITE : MenuArt.SILVER;
                    for (int i = 0; i < 7; i++) {
                        g.fill(x + 6 + i, y + 6 + i, x + 7 + i, y + 7 + i, ink);
                        g.fill(x + 12 - i, y + 6 + i, x + 13 - i, y + 7 + i, ink);
                    }
                }
            };
            button.setTooltip(net.minecraft.client.gui.components.Tooltip.create(label));
            masthead.addChild(button, s -> s.alignHorizontallyRight().alignVerticallyMiddle());
        }
        toolbar = LinearLayout.vertical().spacing(4);
        header = LinearLayout.vertical().spacing(3);
        header.addChild(masthead);
        header.addChild(toolbar);
        return header;
    }

    @Override protected void populateBodyElements(LinearLayout column, DialogControlSet bindings, NoticeDialog unused,
                                                  DialogConnectionAccess connection) {
        body = column;
        controls = bindings;
        inputs.clear();
        AuctionBrowse.attach(this, source, board, transport);
        if (board != null) AuctionDeepSearch.attach(this, board, transport);
        search = AuctionSearch.attach(this, source, transport, font, contentWidth());
        if (savedQuery != null && search.isPresent()) {
            search.get().setValue(savedQuery);
            search.get().setCursorPosition(savedCursor);
        }
        filterQuery = null;
        for (var input : source.common().inputs()) {
            controls.addInput(input, widget -> {
                inputs.add(widget);
                if (input.control() instanceof TextInput text && AuctionSuggestions.searchField(input, text)) {
                    widget.visitWidgets(child -> {
                        if (child instanceof EditBox field) {
                            filterQuery = field;
                            filterLimit = text.maxLength();
                        }
                    });
                }
            });
        }
        reflow();
    }

    String listedSearch() {
        if (board == null) return "";
        return board.controls().stream().filter(AuctionBoard::search).map(e -> AuctionText.display(e.title()))
                .filter(text -> !text.equalsIgnoreCase("Search or filter...") && !text.equalsIgnoreCase("Search or filter…"))
                .findFirst().orElse("");
    }

    Optional<EditBox> searchField() { return search; }
    private EditBox focusedSearch() {
        if (deep.open()) return deep.field().orElse(null);
        return search.orElse(filterQuery);
    }

    boolean permitsCompletion(String value) { return suggestions.permits(value); }

    void refreshView() {
        boolean hadFocus = focusedSearch() != null && focusedSearch().isFocused();
        reflow();
        repositionElements();
        if (hadFocus && focusedSearch() != null) focusField(focusedSearch());
    }

    @Override public void tick() {
        super.tick();
        if (actionTime != 0) {
            if (modal != null && now() - actionTime >= 6000) finishNavigation("No response · reopen /ah");
            return;
        }
        AuctionBrowse.tick(this);
        boolean sorting = AuctionBrowse.busy(this);
        if (!sorting && !AuctionSearch.busy(this)) deep.tick();
        if (actionTime != 0) return;
        boolean deepBusy = deep.open() || AuctionDeepSearch.busy(this) || AuctionDeepSearch.pending(this);
        if (spread != null && !sorting && !deepBusy) {
            if (!AuctionSearch.busy(this) && spread.refresh(now())) refreshView();
            spread.resolveSelection().ifPresent(this::openReview);
            if (actionTime == 0 && (!AuctionSearch.busy(this) || spread.waiting())) {
                var field = search.orElse(null);
                spread.next(now(), field == null || !field.isFocused())
                        .ifPresent(click -> transport.sendCustomAction(click.id(), click.payload()));
            }
        }
        if (modal != null && actionTime == 0) {
            var loading = currentLoading();
            if (loading != null) modal = loading;
            else {
                String reason = fromDeep ? AuctionDeepSearch.status(this) : spread == null ? "" : spread.notice();
                finishNavigation(reason.isBlank() ? "Page changed · select again" : reason);
            }
        }
        if (!AuctionSearch.expired(this)) {
            search.ifPresent(field -> field.setEditable(!sorting && !deepBusy && (spread == null || !spread.busy())));
        }
        if (!sorting && !deepBusy && (spread == null || !spread.busy())) AuctionSearch.tick(this);
        if (deepToggle != null) {
            boolean open = deep.open();
            String label = open ? "Browse" : "Deep search";
            if (!deepToggle.getMessage().getString().equals(label)) deepToggle.setMessage(Component.literal(label));
            deepToggle.active = !sorting && (spread == null || !spread.busy()) && !AuctionSearch.busy(this);
        }
        if (spread != null && rangeLabel != null) {
            if (backPage != null) backPage.active = !spread.busy() && spread.canTurn(-1) && !deepBusy && !sorting && !AuctionSearch.busy(this);
            if (nextPage != null) nextPage.active = !spread.busy() && spread.canTurn(1) && !deepBusy && !sorting && !AuctionSearch.busy(this);
        }
        if (viewToggle != null) viewToggle.active = !deep.open();
    }

    @Override public void removed() {
        AuctionBrowse.removed(this);
        AuctionDeepSearch.removed(this);
        super.removed();
    }

    @Override public void onClose() {
        AuctionSearch.cancel(this);
        AuctionDeepSearch.cancel(this);
        super.onClose();
    }

    void selectListing(AuctionCanvas.Entry entry) {
        if (spread == null) {
            if (entry.click() != null) runAction(Optional.of(entry.click()));
        } else if (!AuctionSearch.busy(this) && !AuctionBrowse.busy(this) && !deep.open()
                && !AuctionDeepSearch.pending(this) && !AuctionDeepSearch.busy(this)
                && (!spread.busy() || spread.waiting())) {
            spread.select(entry, now());
            beginNavigation(spread.loading(), false);
            if (spread.busy()) search.ifPresent(field -> field.setEditable(false));
            spread.resolveSelection().ifPresent(this::openReview);
        }
    }

    void openReview(ClickEvent action) {
        runAction(Optional.of(action));
        if (modal != null && actionTime != 0) {
            modal = new AuctionDeepSearch.Loading(modal.listing(), modal.listing().page(), 0);
        }
    }

    @Override public void runAction(Optional<ClickEvent> event) {
        if (actionTime != 0 || AuctionBrowse.busy(this) || spread != null && spread.busy() || AuctionSearch.busy(this) || AuctionDeepSearch.pending(this) || AuctionDeepSearch.busy(this)) return;
        navigationNotice = "";
        AuctionDeepSearch.cancel(this);
        AuctionSearch.cancel(this);
        AuctionBrowse.manual(this, event);
        if (source.common().afterAction() == net.minecraft.server.dialog.DialogAction.NONE
                && event.orElse(null) instanceof ClickEvent.Custom callback) {
            actionTime = now();
            transport.sendCustomAction(callback.id(), callback.payload());
        } else super.runAction(event);
    }

    void focusField(EditBox field) { focusInside(this, field); }

    private static boolean focusInside(ContainerEventHandler parent, GuiEventListener target) {
        for (var child : parent.children()) {
            if (child == target || child instanceof ContainerEventHandler group && focusInside(group, target)) {
                parent.setFocused(child);
                return true;
            }
        }
        return false;
    }

    private void reflow() {
        if (initialized) toolbar.visitWidgets(this::removeWidget);
        usedWidth = contentWidth();
        usedHeight = height;
        toolbar.removeChildren();
        if (spread != null && !deep.open()) AuctionBoard.toolbar(this, toolbar, board, usedWidth);
        toolbar.arrangeElements();
        if (initialized) toolbar.visitWidgets(this::addRenderableWidget);
        body.removeChildren();
        body.spacing(4);
        body.defaultCellSetting().alignHorizontallyLeft();
        if (!tabs.isEmpty()) addButtons(body, tabs, Math.min(4, tabs.size()), AuctionButton.Kind.TAB);
        for (int index = 0; index < inputs.size(); index++) {
            var input = inputs.get(index);
            input.visitWidgets(widget -> {
                if (!(widget instanceof StringWidget) && widget.getWidth() > usedWidth - 12)
                    widget.setWidth(usedWidth - 12);
            });
            body.addChild(input);

        }
        if (!filters.isEmpty()) addButtons(body, filters, Math.min(3, filters.size()), AuctionButton.Kind.CONTROL);
        if (deep.open()) deep.add(body, usedWidth, font);
        else {
            addSections();
            String navigation = AuctionDeepSearch.status(this);
            if (!navigation.isBlank()) body.addChild(new StringWidget(Component.literal(navigation).withColor(MenuArt.MUTED), font));
        }
        if (!actions.isEmpty()) addButtons(body, actions, 1, AuctionButton.Kind.ROW);
        if (spread == null || deep.open()) body.addChild(SpacerElement.width(usedWidth));
        masthead.setMinWidth(usedWidth);
    }

    private void addSections() {
        for (var section : sections) {
            if (spread != null && section.canvas() == board) {
                AuctionBoard.addListings(this, body, spread.display(), usedWidth, resultsHeight());
                if (board.entries().isEmpty()) {
                    String message = AuctionText.display(board.note());
                    body.addChild(new StringWidget(Component.literal(message.isEmpty() ? "No matching listings" : message).withColor(MenuArt.MUTED), font));
                }
            } else if (section.canvas() != null) AuctionBoard.add(this, body, section.canvas(), usedWidth);
            else AuctionBody.add(this, body, section.content(), usedWidth);
        }
    }

    private void addButtons(LinearLayout column, List<ActionButton> buttons, int columns, AuctionButton.Kind kind) {
        var grid = new net.minecraft.client.gui.layouts.GridLayout().spacing(3);
        int cellWidth = (usedWidth - 3 * (columns - 1)) / columns;
        for (int i = 0; i < buttons.size(); i++)
            grid.addChild(button(buttons.get(i), cellWidth, kind), i / columns, i % columns);
        column.addChild(grid);
    }

    private AuctionButton button(ActionButton data, int width, AuctionButton.Kind kind) {
        var bound = controls.bindAction(data.action());
        return new AuctionButton(font, data.button(), width, kind, () -> runAction(bound.get()));
    }

    @Override protected void updateHeaderAndFooter(HeaderAndFooterLayout layout, DialogControlSet bindings,
                                                    NoticeDialog unused, DialogConnectionAccess connection) {
        this.layout = layout;
        layout.setContentMarginTop(3);
        if (!footer.isEmpty()) {
            footerRow = LinearLayout.horizontal().spacing(5);
            int buttonWidth = Math.min(100, (Math.min(260, usedWidth) - (footer.size() - 1) * 5) / footer.size());
            for (var action : footer) footerRow.addChild(button(action, buttonWidth, AuctionButton.Kind.FOOTER));
            layout.addToFooter(footerRow);
        } else if (board != null && (AuctionView.eligible(board) || !board.pagination().isEmpty())) {
            footerRow = LinearLayout.horizontal().spacing(5);
            footerRow.defaultCellSetting().alignVerticallyMiddle();
            if (spread != null) {
                backPage = spreadButton(-1);
                nextPage = spreadButton(1);
                footerRow.addChild(backPage);
                rangeLabel = new StringWidget(Component.literal(spread.label()).withColor(MenuArt.SILVER), font);
                footerRow.addChild(rangeLabel);
                footerRow.addChild(nextPage);
            } else {
                for (var entry : board.pagination())
                    if (previous(entry)) footerRow.addChild(pageButton(entry, "‹"));
                if (!board.page().getString().isBlank())
                    footerRow.addChild(new StringWidget(Component.literal(board.page().getString()).withColor(MenuArt.SILVER), font));
                for (var entry : board.pagination())
                    if (!previous(entry)) footerRow.addChild(pageButton(entry, "›"));
            }
            if (AuctionView.eligible(board)) {
                viewToggle = AuctionView.toggle(this, board);
                footerRow.addChild(viewToggle);
            }
            if (AuctionDeepSearch.state(this) != null) {
                deepToggle = new AuctionButton(font, new CommonButtonData(Component.literal("Deep search"), 72), 72,
                        AuctionButton.Kind.CONTROL, deep::toggle);
                footerRow.addChild(deepToggle);
            }
            layout.addToFooter(footerRow);
        }
    }

    private StringWidget rangeLabel;
    private AuctionButton backPage, nextPage;
    private AuctionButton spreadButton(int direction) {
        var b = new AuctionButton(font, new CommonButtonData(Component.literal(direction < 0 ? "‹" : "›"),
                Optional.of(Component.literal(direction < 0 ? "Previous listings" : "Next listings")), 22), 22,
                AuctionButton.Kind.CONTROL, () -> turnSpread(direction));
        b.active = spread.canTurn(direction);
        return b;
    }

    private void turnSpread(int direction) {
        if (actionTime != 0 || AuctionSearch.busy(this) || AuctionBrowse.busy(this) || deep.open()
                || AuctionDeepSearch.busy(this) || AuctionDeepSearch.pending(this)) return;
        if (spread.turn(direction, now())) refreshView();
        if (spread.busy()) search.ifPresent(field -> field.setEditable(false));
    }

    private boolean previous(AuctionCanvas.Entry entry) {
        return AuctionBoard.controlLabel(entry).getString().toLowerCase(Locale.ROOT).contains("prev");
    }

    private Button pageButton(AuctionCanvas.Entry entry, String arrow) {
        var b = AuctionBoard.control(this, entry, 23, AuctionButton.Kind.CONTROL);
        b.setTooltip(net.minecraft.client.gui.components.Tooltip.create(AuctionBoard.controlLabel(entry)));
        b.setMessage(Component.literal(arrow));
        return b;
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (modal != null) return true;
        if (vertical != 0) navigationNotice = "";
        if (board == null || AuctionBrowse.busy(this) || deep.open() || AuctionSearch.busy(this) || AuctionDeepSearch.busy(this)
                || AuctionDeepSearch.pending(this)) return super.mouseScrolled(x, y, horizontal, vertical);
        for (var child : children()) {
            if (child instanceof net.minecraft.client.gui.components.AbstractScrollArea area
                    && (vertical < 0 && area.scrollAmount() < area.maxScrollAmount() - 0.5
                        || vertical > 0 && area.scrollAmount() > 0.5))
                return area.mouseScrolled(area.getX() + 1, area.getY() + 1, horizontal, vertical);
        }
        if (spread != null && vertical != 0) {
            long current = now();
            if (current - lastWheel > 220 && !spread.busy()) turnSpread(vertical < 0 ? 1 : -1);
            lastWheel = current;
            return true;
        }
        return AuctionView.wheel(this, board, vertical) || super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override protected void repositionElements() {
        if (usedWidth != contentWidth() || usedHeight != height) reflow();
        body.arrangeElements();
        int margin = Math.max(5, (height - Math.min(370, 34 + body.getHeight() + (footerRow == null ? 12 : 32))) / 2);
        if (spread != null) margin = browseMargin();
        headerHeight = margin + (spread != null && !deep.open() ? 32 + toolbar.getHeight() : 27);
        footerHeight = margin + (footerRow == null ? 7 : 28);
        layout.setHeaderHeight(headerHeight);
        layout.setFooterHeight(footerHeight);
        super.repositionElements();
        // Pin controls inside the panel even on an ultrawide or very tall window.
        header.setY(margin + 2);
        if (savedFocus && search.isPresent()) {
            focusField(search.get());
            savedFocus = false;
        }
        initialized = true;
        if (footerRow != null) footerRow.setY(height - footerHeight + 4);
        AuctionSearch.restoreFocus(this);
        if (modal == null && restoreFocus && !navigationNotice.isBlank() && focusedSearch() != null) {
            focusField(focusedSearch());
        }
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        if (modal != null) {
            drawNavigation(graphics);
            return;
        }
        var field = focusedSearch();
        suggestions.maxLength(deep.open() ? 64 : filterQuery != null ? filterLimit : 32);
        if (field != null && (deep.open() || field == filterQuery) && (field.getY() < headerHeight || field.getBottom() > height - footerHeight)) {
            field = null;
        }
        // Suppress deferred item tooltips behind the dropdown, without losing its own pointer.
        if (suggestions.covers(graphics, field)) {
            graphics.extractWithoutMouse(() -> super.extractRenderState(graphics));
        } else {
            super.extractRenderState(graphics);
        }
        suggestions.render(graphics, field);
    }

    void beginNavigation(AuctionDeepSearch.Loading loading, boolean deepSearch) {
        navigationNotice = "";
        if (loading == null || (loading.page() == loading.listing().page() && loading.expected() == 0)) return;
        fromDeep = deepSearch;
        modal = loading;
    }

    private AuctionDeepSearch.Loading currentLoading() {
        var scan = AuctionDeepSearch.state(this);
        if (fromDeep) return scan == null ? null : scan.loading();
        return spread == null ? null : spread.loading();
    }

    private void finishNavigation(String notice) {
        modal = null;
        navigationNotice = notice;
        var scan = AuctionDeepSearch.state(this);
        if (fromDeep && scan != null && !scan.expired) {
            scan.panel = true;
            scan.status = notice;
        }
        refreshView();
        if (spread != null) spread.stop();
    }

    private void cancelNavigation() {
        if (actionTime != 0) return;
        if (fromDeep) AuctionDeepSearch.stop(this);
        finishNavigation("Navigation cancelled");
    }

    private boolean cancelAt(double x, double y) {
        return Math.abs(x - width / 2) <= 42 && y >= height / 2 + 12 && y < height / 2 + 32;
    }

    private void drawNavigation(GuiGraphicsExtractor g) {
        int cx = width / 2, cy = height / 2;
        int half = Math.clamp((width - 12) / 2, 48, 124);
        int left = cx - half, right = cx + half;
        g.fill(0, 0, width, height, 0x99101516);
        g.fill(left, cy - 42, right, cy + 42, 0xff171b1c);
        g.outline(left, cy - 42, 2 * half, 84, MenuArt.EDGE);
        String title = font.plainSubstrByWidth(modal.listing().title(), 2 * half - 24);
        g.text(font, title, cx - font.width(title) / 2, cy - 28, MenuArt.WHITE, false);
        String status = font.plainSubstrByWidth(modal.progress(), 2 * half - 24);
        g.text(font, status, cx - font.width(status) / 2, cy - 10, MenuArt.GOLD, false);
        if (actionTime == 0) {
            boolean hover = cancelAt(g.mouseX(), g.mouseY());
            g.fill(cx - 42, cy + 12, cx + 42, cy + 32, hover ? MenuArt.HOT : MenuArt.ROW);
            g.outline(cx - 42, cy + 12, 84, 20, hover ? MenuArt.GOLD : MenuArt.EDGE);
            String cancel = "Cancel";
            g.text(font, cancel, cx - font.width(cancel) / 2, cy + 18, MenuArt.WHITE, false);
        }
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        if (AuctionDeepSearch.consumeKey(modal, event, this::cancelNavigation)) return true;
        restoreFocus = focusedSearch() != null && focusedSearch().isFocused();
        navigationNotice = "";
        return suggestions.keyPressed(focusedSearch(), event) || super.keyPressed(event);
    }

    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        if (modal != null) {
            if (event.isLeftMouse() && cancelAt(event.x(), event.y())) cancelNavigation();
            return true;
        }
        EditBox field = focusedSearch();
        restoreFocus = field != null && field.isFocused();
        navigationNotice = "";
        if (suggestions.mouseClicked(field, event)) return true;
        if (field != null && field.active) {
            boolean inside = field.isMouseOver(event.x(), event.y());
            // The borderless Browse edit box sits inside a larger search control with a magnifier.
            boolean inFrame = !field.isBordered() && field == search.orElse(null)
                    && event.x() >= field.getX() - 20 && event.x() < field.getRight() + 5
                    && event.y() >= field.getY() - 6 && event.y() < field.getY() + 14;
            if (inside || inFrame) {
                if (event.isLeftMouse()) {
                    suggestions.reopen();
                    if (!inside) {
                        focusField(field);
                        return true;
                    }
                }
            } else if (field.isFocused()) {
                suggestions.dismiss(field.getValue());
                field.setSuggestion(null);
                clearFocus();
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
        return modal != null || super.mouseReleased(event);
    }

    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dx, double dy) {
        return modal != null || super.mouseDragged(event, dx, dy);
    }

    @Override public boolean charTyped(net.minecraft.client.input.CharacterEvent event) {
        return modal != null || super.charTyped(event);
    }

    @Override public boolean keyReleased(net.minecraft.client.input.KeyEvent event) {
        return modal != null || super.keyReleased(event);
    }

    @Override public void extractBackground(GuiGraphicsExtractor g) {
        if (minecraft.level == null) extractPanorama(g);
        g.fill(0, 0, width, height, 0x24101516);
        minecraft.gui.hud.extractDeferredSubtitles();
        int left = (width - usedWidth) / 2 - 10, right = width - left;
        int top = header.getY() - 2, bottom = height - footerHeight + (footerRow == null ? 7 : 28);
        g.fill(left, top, right, bottom, 0xf5171b1c);
        g.fill(left, headerHeight - 1, right, headerHeight, MenuArt.EDGE);
        String heading = getTitle().getString();
        if (AuctionSearch.expired(this) || AuctionDeepSearch.expired(this) || spread != null && spread.expired()
                || actionTime != 0 && now() - actionTime > 6000) heading = "Reopen /ah";
        else if (!navigationNotice.isEmpty()) heading = navigationNotice;
        else if (spread != null && !spread.notice().isEmpty()) heading = spread.notice();
        else if (!deep.open() && AuctionDeepSearch.busy(this)) heading = AuctionDeepSearch.status(this);

        MenuArt.sectionHeader(font, g, left, top + 14, heading, right - 58);
        if (footerRow != null) g.fill(left, height - footerHeight, right, height - footerHeight + 1, MenuArt.EDGE);
    }
}
