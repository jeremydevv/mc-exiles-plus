package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.guide.MenuLayout.Box;
import dev.jeremydevv.exilesplus.poi.PoiRepository;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import static dev.jeremydevv.exilesplus.guide.MenuArt.*;

/** A bounded, reusable set of list widgets. Distance changes never move a row under the pointer. */
final class PoiScreen extends MenuScreen {
    private final PoiTooltip tooltip = new PoiTooltip();
    private Map<String, PoiFacts.Info> facts = Map.of();
    private final List<Row> rows = new ArrayList<>();
    private List<WikiPoi> matches = List.of();
    private List<String> layers = List.of();
    private final Map<String, Integer> counts = new TreeMap<>();
    private int page, pages, ticks, pagerY;
    private boolean layerMode;
    private final PoiAutocomplete autocomplete = new PoiAutocomplete();
    private PoiSearch.Results found = PoiSearch.Results.EMPTY;
    private String layerFilter;
    private int pageSize, rowTop, rowHeight;
    private String result, pageLabel, empty;
    private EditBox search;
    private Box field;
    private MenuButton mode, previous, next, reload, clear;

    PoiScreen(Screen parent, GuideSession session) {
        super(parent, session, "Points of interest");
    }

    static String layerIcon(String layer) {
        return switch (layer) {
            case "safe", "hostile" -> "camp-" + layer;
            case "special" -> "special-mine";
            case "mines" -> "a";
            default -> layer;
        };
    }

    static String layerName(String layer) {
        return Component.translatableWithFallback("exiles_plus.layer." + layer, layer).getString();
    }

    @Override void buildContent() {
        rows.clear();
        int gap = layout.gap(), top = layout.top() + gap;
        int left = layout.panel().x() + gap, right = layout.panel().right() - gap;
        field = new Box(left, top, right - left - 79, 20);
        search = addRenderableWidget(new EditBox(font, left + 19, top + 6, field.w() - 42, 12,
                Component.literal(text("search"))));
        search.setBordered(false);
        search.setTextShadow(false);
        search.setTextColor(WHITE);
        autocomplete.bind(search, font, left, layout.listTop(), right - left, layout.listBottom(), true, () -> {
            page = 0;
            updateContent();
        });
        clear = button(new Box(field.right() - 20, top, 20, 20), "Clear search", () -> {
            layerFilter = null;
            autocomplete.clear();
            setInitialFocus(search);
        }, (a, b, hot, active) -> a.action(b, MenuIcon.CLOSE, "", hot, active, MUTED));
        mode = button(new Box(right - 73, top, 73, 20), "", () -> changeMode(!layerMode, null),
                (a, b, hot, active) -> a.action(b, layerMode ? MenuIcon.PIN : MenuIcon.LAYERS,
                        layerMode ? "Places" : "Groups", hot, active, GOLD));
        for (int i = 0; i < layout.capacity(); i++) rows.add(new Row(layout.row(i)));
        pagerY = layout.previousPage().cy();
        previous = button(layout.previousPage(), "Previous page", () -> turn(-1),
                (a, b, hot, active) -> a.action(b, MenuIcon.PREVIOUS, "", hot, active, SILVER));
        next = button(layout.nextPage(), "Next page", () -> turn(1),
                (a, b, hot, active) -> a.action(b, MenuIcon.NEXT, "", hot, active, SILVER));
        reload = button(new Box(layout.nextPage().x() - gap - 78, layout.nextPage().y(), 78, 20), "Refresh wiki data", () -> {
            session.repository().refresh();
            refresh();
        }, (a, b, hot, active) -> a.action(b, MenuIcon.REFRESH, "Refresh", hot, active, SILVER));
        reload.describe("Refresh wiki data", "Refresh wiki data");
    }

    @Override protected void setInitialFocus() {
        if (!layerMode && search != null) setInitialFocus(search);
        else super.setInitialFocus();
    }

    private void changeMode(boolean layers, String filter) {
        layerMode = layers;
        layerFilter = filter;
        page = 0;
        autocomplete.dismiss();
        if (!layers && filter != null) autocomplete.clear();
        else updateContent();
        if (!layers) setInitialFocus(search);
        else setInitialFocus(mode);
    }

    @Override public void onClose() {
        if (layerFilter != null) changeMode(true, null);
        else super.onClose();
    }

    private void turn(int by) {
        page = Math.clamp(page + by, 0, pages - 1);
        updateRows();
    }

    @Override void updateContent() {
        search.setVisible(!layerMode);
        String hint = layerFilter == null ? text("search") : "Search " + layerName(layerFilter) + "...";
        search.setHint(Component.literal(WaypointHud.clip(font, hint, search.getWidth() - 4)));
        clear.setVisible(!layerMode && (layerFilter != null || !autocomplete.value().isEmpty()));
        mode.describe(layerMode ? "Places" : "Groups", layerMode ? "All points of interest" : "Filter or hide a group of places");
        reload.active = view.status() != PoiRepository.Status.LOADING;
        var all = view.catalog().points();
        counts.clear();
        for (var p : all) counts.merge(p.layer(), 1, Integer::sum);
        layers = List.copyOf(counts.keySet());
        if (!layerMode) {
            found = autocomplete.update(view.catalog(), layerFilter);
            Comparator<WikiPoi> order = Comparator.comparing(PoiNames::display, String.CASE_INSENSITIVE_ORDER);
            if (connected && minecraft.player != null) {
                var player = minecraft.player.position();
                order = Comparator.comparingDouble(p -> p.distanceSquared(player.x, player.y, player.z));
            }
            matches = autocomplete.value().isBlank()
                    ? all.stream().filter(p -> layerFilter == null || p.layer().equals(layerFilter)).sorted(order).toList()
                    : found.sorted(order);
        }
        int count = layerMode ? layers.size() : matches.size();
        rowTop = layout.listTop() + (layerMode || !autocomplete.open() ? 0 : autocomplete.height() + 3);
        int available = layout.listBottom() - rowTop;
        boolean details = !layerMode && !autocomplete.value().isBlank();
        pageSize = Math.clamp(available / (details ? 27 : 21), 1, rows.size());
        rowHeight = Math.min(details ? 43 : 24, available / Math.clamp(count, 1, pageSize));
        pages = Math.max(1, Math.ceilDiv(count, pageSize));
        page = Math.min(page, pages - 1);
        result = layerMode ? count + " groups" : text("results", count);
        empty = count > 0 ? null : view.catalog().empty() ? mapStatus() : text("empty");
        updateRows();
    }

    private void updateRows() {
        previous.active = page > 0;
        next.active = page + 1 < pages;
        pageLabel = (page + 1) + " / " + pages;
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            if (i < pageSize) row.place(rowTop + i * rowHeight, rowHeight - 1);
            row.show(i < pageSize ? page * pageSize + i : Integer.MAX_VALUE);
        }
    }

    @Override public void tick() {
        super.tick();
        if (facts != WikiTables.version()) {
            facts = WikiTables.version();
            if (!autocomplete.value().isBlank()) updateContent();
        }
        if (++ticks % 10 == 0 && connected && !layerMode) rows.forEach(Row::distance);
    }

    @Override void drawContent(MenuArt a) {
        if (layerMode) a.text(a.fit("Choose a group to filter", field.w() - 6), field.x() + 3, field.cy(), SILVER);
        else {
            a.rect(field, DARK);
            a.fill(field.x(), field.bottom() - 1, field.right(), field.bottom(), search.isFocused() ? GOLD : EDGE);
            MenuIcon.SEARCH.draw(a, field.x() + 10, field.cy(), 1, MUTED);
        }
        if (empty != null) a.centered(empty, layout.panel().cx(), (rowTop + layout.listBottom()) / 2, MUTED);
        int left = layout.previousPage().right();
        int end = reload.getX() - layout.gap();
        a.centered(pageLabel, left + 30, pagerY, WHITE);
        a.centered(a.fit(result, end - left - 65), (left + 60 + end) / 2, pagerY, MUTED);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        if (!layerMode) autocomplete.render(g, font);
        for (var row : rows) {
            if (row.point != null && row.open.isMouseOver(g.mouseX(), g.mouseY())) {
                tooltip.show(g, minecraft, row.point, g.mouseX(), g.mouseY(), row.selected, connected, false, found.term(row.point));
                return;
            }
        }
        tooltip.clear();
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (!layerMode && search.isFocused()) {
            int oldHeight = autocomplete.height();
            if (autocomplete.key(event, matches.size() == 1)) {
                if (oldHeight != autocomplete.height()) updateContent();
                return true;
            }
            if (PoiAutocomplete.enter(event) && matches.size() == 1 && !autocomplete.value().isBlank()) {
                if (!event.repeat() && connected) rows.getFirst().choose();
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (!layerMode && autocomplete.click(event)) {
            setInitialFocus(search);
            updateContent();
            return true;
        }
        if (!layerMode && event.isLeftMouse() && event.y() >= field.y() && event.y() < field.bottom()
                && event.x() >= field.x() && event.x() < field.right() - 20) {
            setInitialFocus(search);
            super.mouseClicked(event, doubled);
            autocomplete.expand();
            updateContent();
            return true;
        }
        if (event.isRightMouse()) {
            for (var row : rows) {
                if (row.point != null && row.open.isMouseOver(event.x(), event.y()))
                    return tooltip.toggleDrops(row.point);
            }
        }
        return super.mouseClicked(event, doubled);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (!layerMode && autocomplete.scroll(x, y, vertical)) return true;
        if (minecraft.hasShiftDown() && tooltip.scroll(vertical)) return true;
        if (vertical == 0 || pages == 1) return super.mouseScrolled(x, y, horizontal, vertical);
        turn(vertical < 0 ? 1 : -1);
        return true;
    }

    private final class Row {
        final MenuButton open, toggle;
        WikiPoi point;
        String layer, name, iconKey, metres, detail;
        PoiSearch.Choice match;
        boolean selected, visible, parentHidden;

        Row(Box row) {
            open = button(new Box(row.x(), row.y(), row.w() - 38, row.h()), "", this::choose, this::paint);
            toggle = button(new Box(row.right() - 37, row.y(), 37, row.h()), "", this::toggle, (a, b, hot, active) -> {
                a.rect(b, hot ? HOT : PANEL);
                a.toggle(b.cx(), b.cy(), visible, hot);
            });
        }

        void place(int y, int height) {
            var slot = layout.row(0);
            open.bounds(new Box(slot.x(), y, slot.w() - 38, height));
            toggle.bounds(new Box(slot.right() - 37, y, 37, height));
        }

        void show(int index) {
            layer = layerMode && index < layers.size() ? layers.get(index) : null;
            point = !layerMode && index < matches.size() ? matches.get(index) : null;
            boolean shown = layer != null || point != null;
            open.setVisible(shown);
            toggle.setVisible(shown);
            if (!shown) { selected = false; return; }
            match = found.match(point);
            detail = match == null ? "" : match.kind() == PoiSearch.Kind.POI ? point.type() : match.name();
            open.active = layer != null || connected;
            selected = GuideActions.isSelected(destination, point);
            parentHidden = point != null && settings.hiddenLayers().contains(point.layer());
            if (layer != null) {
                name = layerName(layer);
                iconKey = layerIcon(layer);
                open.describe(name, text("filter", name));
                visible = !settings.hiddenLayers().contains(layer);
                metres = Integer.toString(counts.get(layer));
            } else {
                name = PoiNames.display(point);
                iconKey = point.icon();
                String action = !connected ? "" : selected ? "Stop path" : "Start path";
                open.describe(action + " " + name + (match == null ? "" : " · " + match.kind().label + " · " + detail), null);
                visible = !settings.hiddenPoints().contains(point.id());
                distance();
            }
            toggle.describe((visible ? "Hide " : "Show ") + name, parentHidden ? "Enable this group in Groups" : text("visibility"));
        }

        void distance() {
            if (point == null) return;
            var player = minecraft.player;
            metres = !connected || player == null ? "" : Math.round(Math.sqrt(
                    point.distanceSquared(player.getX(), player.getY(), player.getZ()))) + " m";
        }

        void paint(MenuArt a, Box b, boolean hot, boolean active) {
            a.rect(b, hot ? HOT : selected ? 0xff403623 : PANEL);
            if (selected) a.fill(b.x(), b.y(), b.x() + 2, b.bottom(), GOLD);
            boolean rich = match != null && b.h() >= 24;
            int left = b.x() + (rich ? 32 : 22);
            if (rich) {
                a.fill(b.x() + 5, b.cy() - 10, b.x() + 25, b.cy() + 10, DARK);
                a.poi(iconKey, b.x() + 8, b.cy() - 7, 2);
            } else a.poi(iconKey, b.x() + 7, b.cy() - 4, 1);
            int end = b.right() - 9;
            if (layer != null) {
                MenuIcon.NEXT.draw(a, end - 2, b.cy(), 1, MUTED);
                end -= 14;
            } else if (selected || hot) {
                String action = selected ? "Stop" : "Path";
                a.right(action, end, b.cy(), selected ? CORAL : GOLD);
                end -= a.width(action) + 10;
            }
            a.right(metres, end, b.cy(), SILVER);
            int room = end - a.width(metres) - left - 7;
            a.text(a.fit(name, room), left, b.cy() - (rich ? 5 : 0), selected ? GOLD : parentHidden || !visible ? MUTED : WHITE);
            if (rich) {
                String label = match.kind().label;
                int tag = a.width(label) + 6;
                a.fill(left, b.cy() + 1, left + tag, b.cy() + 12, DARK);
                a.text(label, left + 3, b.cy() + 7, PoiAutocomplete.tint(match.kind()));
                a.text(a.fit(detail, room - tag - 5), left + tag + 5, b.cy() + 7, SILVER);
            }
        }

        void choose() {
            if (layer != null) changeMode(false, layer);
            else if (point != null && GuideActions.toggle(session, point)) minecraft.gui.setScreen(null);
        }

        void toggle() {
            if (layer != null) change(s -> s.toggleLayer(layer));
            else if (point != null) change(s -> s.togglePoint(point.id()));
        }
    }
}
