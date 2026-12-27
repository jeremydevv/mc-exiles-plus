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
    private final AuctionSuggestions.Popup suggestions = new AuctionSuggestions.Popup();
    private int usedWidth;
    private int headerHeight, footerHeight;

    public AuctionScreen(Screen previous, Dialog source, DialogConnectionAccess connection) {
        super(previous, frame(source), connection);
        this.source = source;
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

    private int contentWidth() { return Math.clamp(width - 52, 80, 402); }

    @Override protected LayoutElement createTitleWithWarningButton() {
        masthead = new FrameLayout(contentWidth(), 24);
        // Keep the native information button, which opens Minecraft's server dialog information.
        super.createTitleWithWarningButton().visitWidgets(widget -> {
            if (widget instanceof Button) masthead.addChild(widget, s -> s.alignHorizontallyRight().alignVerticallyMiddle());
        });
        sections.stream().map(Section::canvas).filter(java.util.Objects::nonNull)
                .flatMap(canvas -> canvas.controls().stream()).filter(AuctionBoard::close).findFirst()
                .ifPresent(entry -> masthead.addChild(AuctionBoard.control(this, entry, 42, AuctionButton.Kind.CONTROL),
                        settings -> settings.alignHorizontallyRight().alignVerticallyMiddle().paddingRight(25)));
        return masthead;
    }

    @Override protected void populateBodyElements(LinearLayout column, DialogControlSet bindings, NoticeDialog unused,
                                                  DialogConnectionAccess connection) {
        body = column;
        controls = bindings;
        if (board != null) AuctionDeepSearch.attach(this, board, transport);
        search = AuctionSearch.attach(this, source, transport, font, contentWidth());
        for (var input : source.common().inputs()) controls.addInput(input, inputs::add);
        reflow();
    }

    String listedSearch() {
        if (board == null) return "";
        return board.controls().stream().filter(AuctionBoard::search).map(e -> AuctionText.display(e.title()))
                .filter(text -> !text.equalsIgnoreCase("Search or filter...") && !text.equalsIgnoreCase("Search or filter…"))
                .findFirst().orElse("");
    }

    Optional<EditBox> searchField() { return search; }
    private EditBox focusedSearch() { return deep.open() ? deep.field().orElse(null) : search.orElse(null); }

    void refreshView() {
        boolean hadFocus = focusedSearch() != null && focusedSearch().isFocused();
        reflow();
        repositionElements();
        if (hadFocus && focusedSearch() != null) focusField(focusedSearch());
    }

    @Override public void tick() {
        super.tick();
        deep.tick();
        if (!deep.open() && !AuctionDeepSearch.busy(this) && !AuctionDeepSearch.pending(this)) AuctionSearch.tick(this);
        if (deepToggle != null) {
            boolean open = deep.open();
            String label = open ? "Browse" : "Deep search";
            if (!deepToggle.getMessage().getString().equals(label)) deepToggle.setMessage(Component.literal(label));
            deepToggle.active = !AuctionSearch.busy(this);
        }
        if (viewToggle != null) viewToggle.active = !deep.open();
    }

    @Override public void removed() {
        AuctionDeepSearch.removed(this);
        super.removed();
    }

    @Override public void onClose() {
        AuctionSearch.cancel(this);
        AuctionDeepSearch.cancel(this);
        super.onClose();
    }

    @Override public void runAction(Optional<ClickEvent> event) {
        if (AuctionSearch.busy(this) || AuctionDeepSearch.pending(this) || AuctionDeepSearch.busy(this)) return;
        AuctionDeepSearch.cancel(this);
        AuctionSearch.cancel(this);
        super.runAction(event);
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
        usedWidth = contentWidth();
        body.removeChildren();
        body.spacing(5);
        body.defaultCellSetting().alignHorizontallyLeft();
        if (!tabs.isEmpty()) addButtons(body, tabs, Math.min(4, tabs.size()), AuctionButton.Kind.TAB);
        for (int index = 0; index < inputs.size(); index++) {
            var input = inputs.get(index);
            input.visitWidgets(widget -> {
                if (!(widget instanceof StringWidget) && widget.getWidth() > usedWidth - 12)
                    widget.setWidth(usedWidth - 12);
            });
            body.addChild(input);
            AuctionSuggestions.attach(body, source.common().inputs().get(index), input, usedWidth);
        }
        if (!filters.isEmpty()) addButtons(body, filters, Math.min(3, filters.size()), AuctionButton.Kind.CONTROL);
        if (deep.open()) deep.add(body, usedWidth, font);
        else {
            addSections();
            String navigation = AuctionDeepSearch.status(this);
            if (!navigation.isBlank()) body.addChild(new StringWidget(Component.literal(navigation).withColor(MenuArt.MUTED), font));
        }
        if (!actions.isEmpty()) addButtons(body, actions, 1, AuctionButton.Kind.ROW);
        body.addChild(SpacerElement.width(usedWidth));
        masthead.setMinWidth(usedWidth);
    }

    private void addSections() {
        for (var section : sections) {
            if (section.canvas() != null) AuctionBoard.add(this, body, section.canvas(), usedWidth);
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
            for (var entry : board.pagination())
                if (previous(entry)) footerRow.addChild(pageButton(entry, "‹"));
            if (!board.page().getString().isBlank())
                footerRow.addChild(new StringWidget(Component.literal(board.page().getString()).withColor(MenuArt.SILVER), font));
            for (var entry : board.pagination())
                if (!previous(entry)) footerRow.addChild(pageButton(entry, "›"));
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
        if (board == null || deep.open() || AuctionSearch.busy(this) || AuctionDeepSearch.busy(this)
                || AuctionDeepSearch.pending(this)) return super.mouseScrolled(x, y, horizontal, vertical);
        for (var child : children()) {
            if (child instanceof net.minecraft.client.gui.components.AbstractScrollArea area && area.isMouseOver(x, y)
                    && (vertical < 0 && area.scrollAmount() < area.maxScrollAmount() - 0.5
                        || vertical > 0 && area.scrollAmount() > 0.5))
                return super.mouseScrolled(x, y, horizontal, vertical);
        }
        return AuctionView.wheel(this, board, vertical) || super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override protected void repositionElements() {
        if (usedWidth != contentWidth()) reflow();
        body.arrangeElements();
        int margin = Math.max(5, (height - Math.min(370, 34 + body.getHeight() + (footerRow == null ? 12 : 32))) / 2);
        headerHeight = margin + 32;
        footerHeight = margin + (footerRow == null ? 7 : 28);
        layout.setHeaderHeight(headerHeight);
        layout.setFooterHeight(footerHeight);
        super.repositionElements();
        // Pin controls inside the panel even on an ultrawide or very tall window.
        masthead.setY(headerHeight - 27);
        if (footerRow != null) footerRow.setY(height - footerHeight + 4);
        AuctionSearch.restoreFocus(this);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        suggestions.render(graphics, focusedSearch());
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        return suggestions.keyPressed(focusedSearch(), event) || super.keyPressed(event);
    }

    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        return suggestions.mouseClicked(focusedSearch(), event) || super.mouseClicked(event, doubleClick);
    }

    @Override public void extractBackground(GuiGraphicsExtractor g) {
        if (minecraft.level == null) extractPanorama(g);
        g.fill(0, 0, width, height, 0x24101516);
        minecraft.gui.hud.extractDeferredSubtitles();
        int left = (width - usedWidth) / 2 - 10, right = width - left;
        int top = headerHeight - 32, bottom = height - footerHeight + (footerRow == null ? 7 : 28);
        g.fill(left, top, right, bottom, MenuArt.BASE);
        g.fill(left, headerHeight - 1, right, headerHeight, MenuArt.EDGE);
        String heading = getTitle().getString();
        if (AuctionSearch.expired(this) || AuctionDeepSearch.expired(this)) heading = "Reopen /ah";
        else if (AuctionSearch.busy(this)) heading = "Searching…";
        MenuArt.sectionHeader(font, g, left, top + 16, heading, right - 79);
        if (footerRow != null) g.fill(left, height - footerHeight, right, height - footerHeight + 1, MenuArt.EDGE);
    }
}
