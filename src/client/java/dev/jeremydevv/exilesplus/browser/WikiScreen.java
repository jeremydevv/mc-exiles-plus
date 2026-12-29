package dev.jeremydevv.exilesplus.browser;

import com.mojang.blaze3d.platform.InputConstants;
import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.browser.MapRoute.Point;
import dev.jeremydevv.exilesplus.browser.MapSelection.Pin;
import dev.jeremydevv.exilesplus.guide.GuideActions;
import dev.jeremydevv.exilesplus.guide.MenuButton;
import dev.jeremydevv.exilesplus.guide.MinimapKey;
import dev.jeremydevv.exilesplus.guide.PoiAutocomplete;
import dev.jeremydevv.exilesplus.guide.PoiFacts;
import dev.jeremydevv.exilesplus.guide.PoiSearch;
import dev.jeremydevv.exilesplus.guide.PoiIcon;
import dev.jeremydevv.exilesplus.guide.PoiNames;
import dev.jeremydevv.exilesplus.guide.PoiTooltip;
import dev.jeremydevv.exilesplus.navigation.SurveyCorridor;
import dev.jeremydevv.exilesplus.poi.GuideSettings;
import dev.jeremydevv.exilesplus.poi.PoiCatalog;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;

/** Full-screen north-up map. Screen coordinates, selection and preview share the same viewport. */
final class WikiScreen extends Screen {
    private static final int INK = 0xff101619, PANEL = 0xf41a2024, GOLD = 0xffffd568, BLUE = 0xff92eaff;
    private static final int BACK_WIDTH = 35, SEARCH_X = 8 + BACK_WIDTH + 5;
    private final Screen parent;
    private final GuideSession session;
    private final PoiTooltip tooltip = new PoiTooltip();
    private MapViewport view;
    private MapGround ground;
    private MapSelection selection;
    private PoiCatalog catalog;
    private GuideSettings settings;
    private WikiPoi destination, held, chosen;
    private Object facts;
    private MapTrace trace;
    private record RightPress(MapWarp.Offer offer, ClientPacketListener connection) {}
    private RightPress rightPress;
    private WikiPoi hoverTarget, checkedHover;
    private long hoverSince, lastHoverRequest;
    private MapWarpShortcut shortcut;
    private long choiceStarted, offeredAt;
    private boolean submitted, nearbyRequested;
    private final PoiAutocomplete autocomplete = new PoiAutocomplete();
    private PoiSearch.Results results;
    private WikiPoi initialPoint;
    private EditBox search;
    private MenuButton locate, clear, skip;
    private int field, startX, startY;
    private String count = "", summary = "", scaleText = "";
    private int summaryColor, countWidth;
    private boolean pressed, dragging, moving, matched;
    private double lastX, lastY;
    private int scaleWidth;

    WikiScreen(Screen parent, GuideSession session, WikiPoi initialPoint) {
        super(Component.literal("Exiles+ / World map"));
        this.initialPoint = initialPoint;
        this.parent = parent;
        this.session = session;
    }

    boolean hasMatch() { return matched || trace != null; }
    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean isInputCaptured() { return true; }

    @Override protected void init() {
        session.repository().updateIfDue();
        MapWarp.inspect(minecraft, session);
        rightPress = null;
        view = new MapViewport(width, height);
        ground = MapBrowser.STORE.current();
        applyBounds();
        localView();
        moving = pressed = dragging = matched = false;
        if (trace != null) {
            trace.project(view);
            addSkipControl();
            return;
        }
        control(8, 8, BACK_WIDTH, parent == null ? "Close" : "Back", this::onClose);
        field = Math.min(218, width - SEARCH_X - 48);
        search = addRenderableWidget(new EditBox(font, SEARCH_X + 9, 15, field - 31, 12, Component.literal("Find places, mobs, items, blocks")));
        search.setBordered(false);
        search.setTextShadow(false);
        search.setTextColor(0xfff5f3ea);
        search.setHint(Component.literal("Find places, mobs, items, blocks"));
        int limit = SEARCH_X + field < width / 2 - 18 ? height - 40 : height / 2 - 13;
        autocomplete.bind(search, font, SEARCH_X, 30, field, limit, false, () -> rebuild(true));
        clear = control(SEARCH_X + field - 19, 8, 19, "×", () -> { autocomplete.clear(); setInitialFocus(search); });
        control(width - 42, 8, 34, "+", () -> zoom(width * .5, height * .5, 1.55));
        control(width - 42, 31, 34, "−", () -> zoom(width * .5, height * .5, 1 / 1.55));
        control(width - 42, 54, 34, "Wide", () -> {
            if (!autocomplete.value().isEmpty()) autocomplete.clear();
            view.reset();
            moving = false;
            position();
        });
        locate = control(width - 42, 77, 34, "Me", () -> {
            if (session.active() && minecraft.player != null) {
                view.focus(minecraft.player.getX(), minecraft.player.getZ(), Math.max(1.15, view.scale()));
                moving = true;
                position();
            }
        });
        locate.active = session.active();
        if (initialPoint != null) {
            autocomplete.select(initialPoint);
            initialPoint = null;
        }
        rebuild(!autocomplete.value().isBlank());
    }

    private MenuButton control(int x, int y, int w, String text, Runnable action) {
        return addRenderableWidget(MenuButton.mapAction(font, x, y, w, text, action));
    }

    private void applyBounds() {
        if (ground != null) view.bounds(ground.regions());
    }

    private void localView() {
        if (!session.active() || minecraft.player == null) view.local(0, 260);
        else if (parent == null) view.nearby(minecraft.player.getX(), minecraft.player.getZ());
        else view.local(minecraft.player.getX(), minecraft.player.getZ());
    }

    private void rebuild(boolean focus) {
        catalog = session.repository().view().catalog();
        settings = session.settings();
        facts = PoiFacts.version();
        destination = session.destination();
        results = autocomplete.update(catalog, null);
        selection = new MapSelection(catalog, settings, destination, autocomplete.value().isBlank() ? null : results);
        clear.setVisible(!autocomplete.value().isEmpty());
        if (focus) {
            if (autocomplete.value().isBlank()) localView();
            else selection.focus(view);
            moving = false;
        }
        int n = selection.matches.size();
        count = n == 0 ? catalog.empty() ? "No saved places" : "No matches" : n + (n == 1 ? " place" : " places");
        var top = results.top();
        summary = "";
        summaryColor = 0xffd5e1e7;
        if (top != null) {
            boolean single = top.count() == n;
            PoiSearch.Kind kind = top.kind();
            if (!single) for (var p : selection.matches) {
                if (results.match(p).kind() != kind) { kind = PoiSearch.Kind.ALL; break; }
            }
            summaryColor = PoiAutocomplete.tint(kind);
            String label = kind == PoiSearch.Kind.ALL ? "Mixed" : kind.label;
            if (single) label += " · " + top.name();
            summary = font.plainSubstrByWidth(label, Math.max(0, field - font.width(count) - 23));
        }
        countWidth = 10 + font.width(count) + (summary.isEmpty() ? 0 : 11 + font.width(summary));
        position();
    }

    private void position() {
        tooltip.clear();
        var player = session.active() ? minecraft.player : null;
        selection.layout(view, width, height, SEARCH_X + field + 1, Math.max(45, 30 + autocomplete.height()),
                player == null ? -100 : view.screenX(player.getX()),
                player == null ? -100 : view.screenY(player.getZ()));
        int metres = 5;
        for (int step = 0; metres < 2000 && metres * view.scale() < 26; step++)
            metres = step % 3 == 2 ? metres * 5 / 2 : metres * 2;
        scaleWidth = (int) Math.round(view.scale() * metres);
        scaleText = metres + " m";
    }

    private void zoom(double x, double y, double factor) {
        view.zoom(x, y, factor);
        moving = true;
        position();
    }

    @Override public void tick() {
        super.tick();
        if (trace != null) {
            tickPreview();
            return;
        }
        locate.active = session.active();
        var next = MapBrowser.STORE.current();
        if (next != null && next != ground) {
            ground = next;
            applyBounds();
            if (!moving && autocomplete.value().isBlank()) localView();
            position();
        }
        if (catalog != session.repository().view().catalog() || settings != session.settings()
                || destination != session.destination() || facts != PoiFacts.version())
            rebuild(!moving && !autocomplete.value().isBlank());
        checkHoveredWarp();
    }

    private void checkHoveredWarp() {
        var window = minecraft.getWindow();
        double x = minecraft.mouseHandler.getScaledXPos(window), y = minecraft.mouseHandler.getScaledYPos(window);
        var pin = session.active() && !dragging && !controls(x, y) ? selection.pick(x, y) : null;
        var point = pin == null ? null : pin.point();
        long now = System.nanoTime();
        if (!java.util.Objects.equals(point, hoverTarget)) {
            hoverTarget = point;
            checkedHover = null;
            hoverSince = now;
        }
        if (point == null || point.equals(checkedHover) || now - hoverSince < 350_000_000L
                || lastHoverRequest != 0 && now - lastHoverRequest < MapWarpRefresh.TIMEOUT) return;
        var offer = offer(point);
        if (offer != null && offer.canCheckPrice()
                && MapWarpRefresh.start(minecraft, session, this, point, -1, null)) {
            checkedHover = point;
            lastHoverRequest = now;
        }
    }

    private boolean controls(double x, double y) {
        return autocomplete.contains(x, y) || countArea(x, y)
                || x >= 7 && x <= SEARCH_X + field + 1 && y >= 7 && y <= 29
                || x >= width - 43 && y <= 98;
    }

    private boolean countArea(double x, double y) {
        return (!autocomplete.open() || selection.matches.isEmpty())
                && x >= SEARCH_X - 1 && x < SEARCH_X + countWidth && y >= 31 + autocomplete.height()
                && y < 45 + autocomplete.height();
    }

    private void tickPreview() {
        if (!session.active() || minecraft.player == null || !chosen.equals(session.destination())) {
            leaveTo(null);
            return;
        }
        long now = System.nanoTime();
        if (submitted) {
            if (!MapWarp.checking()) leaveTo(null);
            return;
        }
        if (shortcut == null && !MapWarp.checking()) {
            shortcut = new MapWarpShortcut(ground, catalog, chosen, minecraft.player.getX(), minecraft.player.getZ());
            if (nearbyRequested) shortcut.reviewNearby();
        }
        var suggestion = currentOffer();
        if (suggestion != null) {
            if (offeredAt == 0) offeredAt = now;
            if (!minecraft.isWindowActive() || minecraft.gui.overlay() != null
                    || !InputConstants.isKeyDown(InputConstants.KEY_R)) shortcut.release();
            if (shortcut.confirm(now)) {
                var via = suggestion.candidate();
                submitted = MapWarp.send(minecraft, session, via.mine(), via.offer(), suggestion);
                if (!submitted) leaveTo(null);
                return;
            }
            if (now - offeredAt < 6_000_000_000L || shortcut.holding()) return;
        } else {
            if (shortcut != null) shortcut.release();
            if ((shortcut == null || !shortcut.ready()) && now - choiceStarted < 8_000_000_000L) return;
        }
        if (trace.finished(now)) leaveTo(null);
    }

    boolean acceptWarpClick(WikiPoi via, MapWarpShortcut.Suggestion confirmed) {
        var live = session.repository().view().catalog();
        if (!session.active() || !via.equals(live.get(via.id()))) return false;
        if (confirmed == null) return !submitted && trace == null;
        if (!submitted || shortcut == null || shortcut.suggestion() != confirmed
                || !chosen.equals(live.get(chosen.id())) || session.combatSeconds() > 0
                || !confirmed.valid(session.destination(), via, MapWarp.offer(via))) return false;
        if (confirmed.nearby()) {
            var target = offer(chosen);
            if (!confirmed.target().equals(target))
                return false;
        }
        session.continueWalkAfterWarp(minecraft, chosen, via);
        return true;
    }

    private MapWarpShortcut.Suggestion currentOffer() {
        var suggestion = shortcut == null ? null : shortcut.suggestion();
        if (suggestion == null || submitted || session.combatSeconds() > 0) return null;
        var via = suggestion.candidate();
        if (suggestion.nearby() && !java.util.Objects.equals(suggestion.target(), offer(chosen))) return null;
        return suggestion.valid(session.destination(), via.mine(), offer(via.mine())) ? suggestion : null;
    }

    private void choose(WikiPoi point) {
        if (point == null || !session.active() || minecraft.player == null) return;
        boolean stop = GuideActions.isSelected(session.destination(), point);
        if (!stop || !nearbyRequested) {
            if (!GuideActions.toggle(session, point)) return;
            if (stop) { leaveTo(null); return; }
        }
        MapBrowser.notify(MapBrowser.Event.CHOICE);
        chosen = point;
        choiceStarted = System.nanoTime();
        var player = minecraft.player;
        var spawn = SurveyCorridor.spawn(catalog);
        trace = new MapTrace(ground, new Point(player.getX(), player.getZ()), new Point(point.x(), point.z()),
                spawn == null ? null : new Point(spawn.x(), spawn.z()), point.y(), player.getY(), SurveyCorridor.walkingApproach(catalog, point));
        trace.project(view);
        tooltip.clear();
        clearWidgets();
        addSkipControl();
    }

    private void addSkipControl() {
        String label = "Skip preview [Space]";
        int w = font.width(label) + 18;
        skip = control(width - w - 8, 8, w, label, () -> leaveTo(null));
        skip.active = !submitted;
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
        if (trace != null) {
            super.mouseClicked(e, doubled);
            return true;
        }
        if (autocomplete.click(e)) {
            held = null;
            pressed = dragging = false;
            rightPress = null;
            setInitialFocus(search);
            return true;
        }
        boolean fieldClick = e.x() >= SEARCH_X && e.x() < SEARCH_X + field - (autocomplete.value().isEmpty() ? 0 : 19)
                && e.y() >= 8 && e.y() < 28;
        if (fieldClick || countArea(e.x(), e.y())) {
            if (e.isLeftMouse()) {
                setInitialFocus(search);
                if (fieldClick) super.mouseClicked(e, doubled);
                autocomplete.expand();
                position();
            }
            return true;
        }
        autocomplete.dismiss();
        if (controls(e.x(), e.y())) return super.mouseClicked(e, doubled);
        if (e.isRightMouse()) {
            var pin = selection.pick(e.x(), e.y());
            if (pin == null || pressed || doubled) return false;
            var offer = offer(pin.point());
            if (offer == null) return tooltip.toggleDrops(pin.point());
            rightPress = new RightPress(offer, minecraft.getConnection());
            held = pin.point();
            startX = (int) Math.round(e.x());
            startY = (int) Math.round(e.y());
            return true;
        }
        if (!e.isLeftMouse()) return false;
        rightPress = null;
        setFocused(null);
        var pin = selection.pick(e.x(), e.y());
        held = pin == null ? null : pin.point();
        pressed = true;
        dragging = false;
        startX = (int) Math.round(e.x());
        startY = (int) Math.round(e.y());
        lastX = e.x();
        lastY = e.y();
        return true;
    }

    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (trace != null) return true;
        if (rightPress != null) {
            if (MapSelection.dragged(e.x(), e.y(), startX, startY)) rightPress = null;
            return true;
        }
        if (!pressed) return super.mouseDragged(e, dx, dy);
        if (dragging || MapSelection.dragged(e.x(), e.y(), startX, startY)) {
            moving = dragging = true;
            view.pan(e.x() - lastX, e.y() - lastY);
            lastX = e.x();
            lastY = e.y();
            position();
        }
        return true;
    }

    @Override public boolean mouseReleased(MouseButtonEvent e) {
        if (trace != null) {
            super.mouseReleased(e);
            return true;
        }
        if (e.isRightMouse() && rightPress != null) {
            var requested = rightPress;
            var target = held;
            rightPress = null;
            held = null;
            var pin = selection.pick(e.x(), e.y());
            if (requested.connection() == minecraft.getConnection() && pin != null && pin.point().equals(target)
                    && !controls(e.x(), e.y())
                    && !MapSelection.dragged(e.x(), e.y(), startX, startY))
                MapWarp.send(minecraft, session, target, requested.offer());
            return true;
        }
        if (!pressed || !e.isLeftMouse()) return super.mouseReleased(e);
        var pin = selection.pick(e.x(), e.y());
        boolean click = !dragging && !MapSelection.dragged(e.x(), e.y(), startX, startY);
        pressed = dragging = false;
        if (click && held != null && pin != null && held.equals(pin.point()) && !controls(e.x(), e.y())) choose(held);
        held = null;
        return true;
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (trace != null || vertical == 0) return true;
        rightPress = null;
        if (pressed) held = null;
        if (autocomplete.scroll(x, y, vertical)) return true;
        if (minecraft.hasShiftDown() && tooltip.scroll(vertical)) return true;
        zoom(x, y, Math.pow(1.23, Math.clamp(vertical, -4, 4)));
        return true;
    }

    @Override public boolean keyPressed(KeyEvent e) {
        if (trace != null) {
            if (e.isEscape() || e.key() == InputConstants.KEY_SPACE && !e.repeat() && !submitted) leaveTo(null);
            else if (e.key() == InputConstants.KEY_R && !e.repeat()) {
                var suggestion = currentOffer();
                if (suggestion != null) {
                    offeredAt = System.nanoTime();
                    shortcut.press(offeredAt, suggestion.nearby());
                }
            }
            return true;
        }
        if (e.key() == InputConstants.KEY_R && !e.repeat() && !search.isFocused() && !pressed && rightPress == null) {
            var window = minecraft.getWindow();
            double x = minecraft.mouseHandler.getScaledXPos(window);
            double y = minecraft.mouseHandler.getScaledYPos(window);
            var pin = controls(x, y) ? null : selection.pick(x, y);
            var target = pin == null ? null : offer(pin.point());
            if (target != null && target.status() == MapWarp.Status.LOCKED && target.key().length() == 1
                    && !MapWarp.checking()) {
                nearbyRequested = true;
                choose(pin.point());
                return true;
            }
        }
        if (parent == null && !search.isFocused()) {
            var key = MinimapKey.binding();
            if (key != null && key.matches(e)) {
                if (!e.repeat()) onClose();
                return true;
            }
        }
        int oldHeight = autocomplete.height();
        if (autocomplete.key(e, selection.matches.size() == 1)) {
            if (autocomplete.height() != oldHeight) position();
            return true;
        }
        if (PoiAutocomplete.enter(e) && search.isFocused() && selection.matches.size() == 1) {
            if (!e.repeat()) choose(selection.matches.getFirst());
            return true;
        }
        return super.keyPressed(e);
    }

    @Override public boolean keyReleased(KeyEvent event) {
        if (trace != null && event.key() == InputConstants.KEY_R && shortcut != null) {
            shortcut.release();
            return true;
        }
        return super.keyReleased(event);
    }

    @Override public void onClose() { leaveTo(trace == null ? parent : null); }

    void goToSpawn() {
        // Retire the map's price lookup before sending a command outside the warp inventory.
        var connection = minecraft.player.connection;
        leaveTo(null);
        if (minecraft.getConnection() == connection) connection.sendCommand("spawn");
    }

    private void leaveTo(Screen next) {
        if (shortcut != null) shortcut.cancel();
        minecraft.gui.setScreen(next);
    }

    @Override public void removed() {
        MapWarpRefresh.leaving(this);
        if (trace != null) trace.cancel();
        if (shortcut != null) shortcut.cancel();
        super.removed();
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        long now = System.nanoTime();
        if (trace != null) trace.update(view, now);
        g.fill(0, 0, width, height, MapGround.OCEAN);
        if (ground != null) {
            MapTexture.draw(minecraft, g, ground, view);
            MapBrowser.notify(MapBrowser.Event.TERRAIN);
        } else {
            for (int x=0; x<width; x+=28) g.fill(x, 0, x+1, height, 0x0bffffff);
            for (int y=0; y<height; y+=28) g.fill(0, y, width, y+1, 0x0bffffff);
        }
        if (trace != null) {
            preview(g, now);
            skip.active = !submitted;
            super.extractRenderState(g);
            MapBrowser.notify(MapBrowser.Event.PREVIEW);
            return;
        }
        int mx = g.mouseX(), my = g.mouseY();
        var hover = dragging || controls(mx, my) ? null : selection.pick(mx, my);
        matched = hover != null;
        var pins = selection.pins();
        for (int i = pins.size() - 1; i >= 0; i--) {
            var p = pins.get(i);
            if (p.radius() > 7) leader(g, p);
            if (p.compact() && p != hover) {
                g.fill(p.x()-2, p.y()-2, p.x()+2, p.y()+2, INK);
                g.fill(p.x()-1, p.y()-1, p.x()+1, p.y()+1, PoiIcon.forKey(p.point().icon()).tint());
            }
        }
        for (int i = pins.size() - 1; i >= 0; i--) {
            var p = pins.get(i);
            if (!p.compact() && p != hover) pin(g, p, false);
        }
        if (session.active() && minecraft.player != null) {
            var player = minecraft.player;
            player(g, view.screenX(player.getX()), view.screenY(player.getZ()), player.getYRot());
        }
        if (hover != null) pin(g, hover, true);
        controls(g);
        super.extractRenderState(g);
        autocomplete.render(g, font);
        tooltip.show(g, minecraft, hover == null ? null : hover.point(), mx, my, hover != null && hover.selected(),
                session.active(), false, hover == null ? "" : results.term(hover.point()), hover == null ? null : offer(hover.point()));
    }

    private MapWarp.Offer offer(WikiPoi point) {
        if (!session.active() || minecraft.player == null) return null;
        return MapWarp.offer(point);
    }

    // Keep the actual world location clear when badges would overlap. A result outside
    // the terrain viewport gets a short pointer instead of a line across the entire map.
    private void leader(GuiGraphicsExtractor g, Pin pin) {
        int x = view.screenX(pin.point().x()), y = view.screenY(pin.point().z());
        int dx = x - pin.x(), dy = y - pin.y();
        if (Math.abs(dx) <= pin.radius() && Math.abs(dy) <= pin.radius()) return;
        int color = pin.selected() ? GOLD : PoiAutocomplete.tint(results.match(pin.point()).kind());
        boolean outside = x < 0 || x >= width || y < 0 || y >= height;
        var pose = g.pose();
        pose.pushMatrix();
        try {
            pose.translate(pin.x(), pin.y()).rotate((float) Math.atan2(dy, dx));
            if (outside) {
                int start = pin.radius() + 2;
                for (int i = 0; i < 5; i++) g.fill(start + i, i-5, start + i+2, 6-i, INK);
                for (int i = 0; i < 4; i++) g.fill(start+i+1, i-3, start+i+2, 4-i, color);
            } else {
                int len = (int) Math.round(Math.hypot(dx, dy));
                g.fill(0, -1, len, 2, 0xb8101619);
                g.fill(0, 0, len, 1, color);
            }
        } finally { pose.popMatrix(); }
        if (!outside) {
            g.fill(x-2, y-2, x+3, y+3, INK);
            g.fill(x-1, y-1, x+2, y+2, color);
        }
    }

    private void pin(GuiGraphicsExtractor g, Pin p, boolean hot) {
        int x = p.x(), y = p.y();
        int r = Math.max(7, p.radius());
        var match = results.match(p.point());
        int edge = p.selected() ? GOLD : hot ? 0xffffffff
                : match == null ? 0xff67747a : PoiAutocomplete.tint(match.kind());
        if (hot || p.selected() || r > 7) g.fill(x-r-1, y-r-1, x+r+2, y+r+2, 0xaa101619);
        g.fill(x-r+1, y-r+1, x+r, y+r, edge);
        g.fill(x-r+2, y-r+2, x+r-1, y+r-1, p.selected() ? 0xff47351d : 0xff171d22);
        var icon = p.point().icon();
        if (r == 7) PoiIcon.forKey(icon).draw(g, font, icon, x-3, y-3);
        else {
            var pose = g.pose();
            pose.pushMatrix();
            try {
                pose.translate(x-7, y-7).scale(2);
                PoiIcon.forKey(icon).draw(g, font, icon, 0, 0);
            } finally { pose.popMatrix(); }
        }
    }

    private void controls(GuiGraphicsExtractor g) {
        g.fill(7,7,9+BACK_WIDTH,29,PANEL);
        g.fill(SEARCH_X-1,7,SEARCH_X+field+1,29,INK);
        g.fill(SEARCH_X,8,SEARCH_X+field,28,PANEL);
        g.fill(SEARCH_X,27,SEARCH_X+field,28,search.isFocused() ? GOLD : 0xff64717a);
        if (!autocomplete.open() || selection.matches.isEmpty()) {
            int top = 31 + autocomplete.height();
            g.fill(SEARCH_X - 1, top, SEARCH_X + countWidth, top + 14, PANEL);
            if (!summary.isEmpty()) {
                g.text(font, summary, SEARCH_X + 4, top + 3, summaryColor, false);
                int split = SEARCH_X + 9 + font.width(summary);
                g.fill(split, top + 3, split + 1, top + 11, 0xff52626b);
            }
            g.text(font, count, SEARCH_X + countWidth - 5 - font.width(count), top + 3,
                    selection.matches.isEmpty() ? GOLD : 0xffd5e1e7, false);
        }
        for (int i=0; i<4; i++) g.fill(width-43,7+i*23,width-7,29+i*23,PANEL);
        int right = width - 10, base = height - 11;
        int labelWidth = font.width(scaleText);
        int scaleSpan = Math.max(scaleWidth, labelWidth);
        int scaleLeft = right - scaleSpan - 5;
        g.fill(scaleLeft, base-16, right+4, base+4, PANEL);
        g.fill(right-scaleWidth,base-1,right,base,0xffe6eff5);
        g.fill(right-scaleWidth,base-4,right-scaleWidth+1,base,0xffe6eff5);
        g.fill(right-1,base-4,right,base,0xffe6eff5);
        g.text(font,scaleText,right-scaleSpan/2-labelWidth/2,base-13,0xffe6eff5,false);
        if (ground == null || MapBrowser.STORE.failed()) {
            String status = !MapBrowser.STORE.failed() ? "Loading terrain" : ground == null ? "Terrain unavailable" : "Saved terrain";
            caption(g, status, scaleLeft - 5);
        }
    }

    // Constant screen-space size. A white rim separates the cyan compass from snow, water and dense pins.
    private void player(GuiGraphicsExtractor g, int x, int y, float angle) {
        if (x < -12 || y < -12 || x > width + 12 || y > height + 12) return;
        MapCompass.draw(g, x, y, angle, 13);
        if (trace == null && x >= 17 && x < width - 17) {
            int baseline = y < 31 ? y + 15 : y - 24;
            int half = font.width("You") / 2;
            g.fill(x-half-4,baseline-2,x+half+5,baseline+10,0xf0112533);
            g.text(font,"You",x-half,baseline,0xffc9f8ff,false);
        }
    }

    private void preview(GuiGraphicsExtractor g, long now) {
        g.fill(0,0,width,height,0x6911181d);
        var dots = trace.dots();
        int end = (int) Math.ceil(dots.size() * trace.phase(now));
        for (int i=0; i<dots.size(); i++) {
            var d = dots.get(i);
            g.fill(d.x()-2,d.y()-2,d.x()+3,d.y()+3,i < end ? 0xa8291d0c : 0x4810181c);
        }
        for (int i=0; i<dots.size(); i++) {
            var d = dots.get(i);
            g.fill(d.x()-1,d.y()-1,d.x()+2,d.y()+2,i < end ? GOLD : 0x669eaeb4);
        }
        if (end > 0) {
            var d = dots.get(end-1);
            g.fill(d.x()-2,d.y()-2,d.x()+3,d.y()+3,0xfffffae9);
        }
        var start = trace.source();
        var goal = trace.destination();
        player(g, start.x(), start.y(), minecraft.player == null ? 0 : minecraft.player.getYRot());
        edge(g, start, 0xff94ecff);
        int x = goal.x(), y = goal.y();
        int size = 9 + (int) (trace.phase(now) * 9);
        g.outline(x-size,y-size,2*size+1,2*size+1,0xc0ffdf7a);
        pin(g, new Pin(chosen,x,y,false,true,7),true);
        edge(g, goal, GOLD);
        var suggestion = currentOffer();
        if (suggestion != null) {
            var via = suggestion.candidate();
            String label = PoiNames.display(via.mine()) + " · " + via.offer().gems().getAsLong() + " gems";
            String walk = "Then walk ~" + suggestion.walkingBlocks() + " blocks";
            String prompt = shortcut.holding() ? "Keep holding R to warp" : "Hold R to warp · Esc to walk";
            if (suggestion.nearby()) {
                label = "Arrive at " + label;
                prompt = "Warp near " + PoiNames.display(chosen);
                if (!shortcut.confirmingNearby()) prompt += " · Press R";
                else {
                    int top = height - 70;
                    g.fill(4, top, width - 4, height - 32, PANEL);
                    g.centeredText(font, font.plainSubstrByWidth(prompt, width - 16), width / 2, top + 4, dev.jeremydevv.exilesplus.guide.MenuArt.WHITE);
                    prompt = shortcut.holding() ? "Keep holding R to confirm" : "Hold R to confirm · Esc to walk";
                }
            }
            int x0 = Math.max(4, (width - Math.max(font.width(label), font.width(walk)) - 16) / 2);
            g.fill(x0, height - 58, width - x0, height - 32, PANEL);
            g.centeredText(font, font.plainSubstrByWidth(label, width - 2*x0 - 6), width / 2, height - 54, GOLD);
            g.centeredText(font, walk, width / 2, height - 43, BLUE);
            caption(g, prompt, width - 7);
        } else {
            var offer = offer(chosen);
            String status = trace.caption() + " · " + PoiNames.display(chosen);
            if (submitted || offer != null && MapWarp.checking()) status = "Checking warp price";
            else if (offer != null && !offer.direct()) status = offer.warning() + " · Walk only";
            caption(g, status, width - 7);
        }
    }

    private void edge(GuiGraphicsExtractor g, MapViewport.Marker m, int color) {
        int dx = m.edgeX(), dy = m.edgeY();
        if (dx == 0 && dy == 0) return;
        for (int i = 0; i < 4; i++) {
            int x = m.x() + dx * (20 - i), y = m.y() + dy * (20 - i);
            int w = dx == 0 ? i : 0, h = dy == 0 ? i : 0;
            g.fill(x-w, y-h, x+w+1, y+h+1, color);
        }
    }

    private void caption(GuiGraphicsExtractor g, String text, int right) {
        String label = font.plainSubstrByWidth(text, Math.max(0, right - 23));
        int labelWidth = font.width(label);
        int x = Math.min((width - labelWidth) / 2, right - labelWidth - 8);
        g.fill(x-8,height-30,x+labelWidth+8,height-9,PANEL);
        g.text(font,label,x,height-23,GOLD,false);
    }
}
