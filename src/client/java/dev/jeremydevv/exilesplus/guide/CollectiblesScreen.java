package dev.jeremydevv.exilesplus.guide;

import com.mojang.blaze3d.platform.InputConstants;
import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.guide.CollectibleBrowser.Filter;
import dev.jeremydevv.exilesplus.guide.CollectibleBrowser.Results;
import dev.jeremydevv.exilesplus.guide.CollectibleBrowser.Row;
import dev.jeremydevv.exilesplus.guide.CollectibleBrowser.State;
import dev.jeremydevv.exilesplus.guide.CollectibleLayout.Field;
import dev.jeremydevv.exilesplus.guide.MenuLayout.Box;
import dev.jeremydevv.exilesplus.poi.CollectibleKind;
import dev.jeremydevv.exilesplus.poi.CollectibleKind.Region;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import static dev.jeremydevv.exilesplus.guide.MenuArt.*;

/** Shared tracker for the home tile, single pins and multi-stop journeys. */
final class CollectiblesScreen extends MenuScreen {
    private final List<Item> items = new ArrayList<>();
    private final EnumMap<Field, MenuButton> fields = new EnumMap<>(Field.class);
    private final ArrayList<MenuButton> options = new ArrayList<>();
    private CollectibleLayout viewLayout;
    private CollectiblePicker picker;
    private Filter filter = Filter.DEFAULT;
    private Results result;
    private MenuButton previous, next, journey, sync, reset;
    private int page, pages;
    private long revision;
    private boolean problem;
    private String summary, empty, pageNumber;
    private CollectibleArt.Footer footer;

    CollectiblesScreen(Screen parent, GuideSession session) {
        super(parent, session, "Collectibles");
        var route = session.journey();
        if (route.active()) filter = filter.biome(route.region()).type(route.kind());
    }

    @Override MenuLayout menuLayout() { return CollectibleLayout.fit(width, height); }

    private boolean currentJourney() {
        var route = session.journey();
        return route.active() && route.region() == filter.biome() && route.kind() == filter.type();
    }

    private void journeyAction() {
        if (currentJourney()) session.skipCollectible(minecraft);
        else if (!session.startJourney(filter.biome(), filter.type(), minecraft)) return;
        minecraft.gui.setScreen(null);
    }

    @Override void buildContent() {
        items.clear();
        options.clear();
        fields.clear();
        picker = null;
        viewLayout = new CollectibleLayout(layout);
        sync = button(viewLayout.sync(), "Sync", () -> session.openCollectibleProgress(minecraft),
                (a,b,hot,active) -> a.action(b, MenuIcon.REFRESH, "Sync", hot, active, MINT));
        journey = button(viewLayout.journey(), "Start journey", this::journeyAction,
                (a,b,hot,active) -> CollectibleArt.journey(a, b, currentJourney(), hot, active));
        for (var f : Field.values()) {
            fields.put(f, button(viewLayout.field(f), f.title, () -> open(f),
                    (a,b,hot,active) -> CollectibleArt.field(a, b, f, label(f, b.w()), ink(f),
                            picker != null && picker.field == f, hot)));
        }
        for (int i = 0; i < viewLayout.rows(); i++) items.add(new Item(i));
        previous = button(layout.previousPage(), "Previous page", () -> turn(-1),
                (a,b,hot,active) -> a.action(b, MenuIcon.PREVIOUS, "", hot, active, SILVER));
        reset = button(viewLayout.reset(), "Reset filters", () -> apply(Filter.DEFAULT),
                (a,b,hot,active) -> a.action(b, MenuIcon.CLOSE, b.w() < 90 ? "Reset" : "Reset filters", hot, active, SILVER));
        reset.describe("Reset filters", "Show missing pins in all biomes, nearest first. Keeps all progress.");
        next = button(layout.nextPage(), "Next page", () -> turn(1),
                (a,b,hot,active) -> a.action(b, MenuIcon.NEXT, "", hot, active, SILVER));
    }

    private String label(Field f, int width) {
        return switch (f) {
            case BIOME -> width < 94 ? CollectibleBrowser.shortBiome(filter.biome()) : CollectibleBrowser.title(filter.biome());
            case TYPE -> width == Integer.MAX_VALUE || filter.type() == null
                    || font.width(filter.typeName()) <= width - 9 ? filter.typeName() : shortType(filter.type());
            case STATE -> filter.state().label;
            case ORDER -> filter.order().label;
        };
    }

    private static String shortType(CollectibleKind type) {
        return switch (type) {
            case FOSSIL_DRAGON_PLUSHIE -> "Plushie";
            case BABY_CROCODILE -> "Crocodile";
            case AMETHYST_BEETLE -> "Beetle";
            case DECORATIVE_FLOWER -> "Flower";
            case POTTED_AMETHYST -> "Amethyst";
            case FOREST_STATUE -> "Statue";
            case EGYPTIAN_POTTERY -> "Pottery";
            case LAVA_MUSHROOM, SCULK_MUSHROOM -> "Mushroom";
            case BABY_ENDERMITE -> "Endermite";
            case INFESTED_SKULL -> "Skull";
            case DAMAGED_SWORD_AND_SHIELD -> "Sword + Shield";
            default -> type.title;
        };
    }

    private int ink(Field f) {
        return switch (f) {
            case BIOME -> CollectibleArt.tone(filter.biome());
            case TYPE -> filter.type() == null ? WHITE : CollectibleArt.typeTone(filter.type());
            case STATE -> filter.state() == State.FOUND ? MINT : WHITE;
            case ORDER -> filter.order() == Filter.DEFAULT.order() ? WHITE : GOLD;
        };
    }

    private void apply(Filter value) {
        filter = value;
        page = 0;
        updateContent();
    }

    @Override void updateContent() {
        var data = session.collectibles();
        revision = data.revision();
        problem = data.problem();
        var p = connected && minecraft.player != null ? minecraft.player.position() : null;
        result = CollectibleBrowser.list(data, filter, destination == null ? null : destination.id(), p != null,
                p == null ? 0 : p.x, p == null ? 0 : p.y, p == null ? 0 : p.z);
        summary = problem ? "Progress file error" : !connected ? "Join MineBounds" : !data.ready()
                ? "Loading progress" : result.progress() + "/" + filter.total() + " found";
        empty = result.mapped() == 0 ? "No pins mapped in this selection"
                : filter.state() == State.FOUND ? "No confirmed pins here yet"
                : result.progress() == filter.total() ? "Collection complete" : "All mapped pins found";
        boolean running = currentJourney();
        for (var f : Field.values()) {
            String name = f.title + " · " + label(f, Integer.MAX_VALUE);
            fields.get(f).describe(name, switch (f) {
                case BIOME -> name + "\n" + result.mapped() + " mapped pins in this selection";
                case TYPE -> name + "\nChoose a collectible type for this list and journey.";
                case STATE -> name + "\nMissing includes pins you haven't verified yet.";
                case ORDER -> name + "\nChanges list order. Journeys always choose the nearest missing pin.";
            });
        }
        reset.active = !filter.equals(Filter.DEFAULT);
        sync.active = connected && data.ready();
        sync.describe("Sync collectibles", "Open /collectibles to sync counts. Open a biome there to sync its types.\n"
                + "Keep collected items visible in /toggle to recognize older finds nearby.");
        journey.active = connected && data.ready() && (running || result.missing() > 0);
        if (running) journey.describe("Skip " + session.journey().target().name(),
                "Skip " + session.journey().target().name() + " for this journey only. It stays missing.");
        else journey.describe("Start journey", !connected || !data.ready() ? summary : !journey.active ? empty :
                "Start with the nearest missing pin · " + filter.scope() + "\nRight-click it to continue.");
        int count = result.rows().size();
        footer = new CollectibleArt.Footer(result);
        pages = Math.max(1, Math.ceilDiv(count, items.size()));
        page = Math.min(page, pages - 1);
        updateRows();
    }

    @Override public void tick() {
        super.tick();
        var book = session.collectibles();
        if (revision != book.revision() || problem != book.problem()) {
            if (picker != null) closePicker();
            refresh();
        }
    }

    private void turn(int amount) {
        page = Math.clamp(page + amount, 0, pages - 1);
        updateRows();
    }

    private void updateRows() {
        previous.active = page > 0;
        next.active = page + 1 < pages;
        pageNumber = (page + 1) + " / " + pages;
        for (int i = 0; i < items.size(); i++) items.get(i).show(page * items.size() + i);
    }

    @Override void drawContent(MenuArt a) {
        CollectibleArt.progress(a, viewLayout.progress(), summary, result.progress(), filter.total(), problem);
        int x = layout.previousPage().right() + 7, y = layout.previousPage().cy();
        a.text(pageNumber, x, y, WHITE);
        int right = viewLayout.reset().x() - 7;
        a.right(footer.fit(a, right - x - a.width(pageNumber) - 5), right, y, MUTED);
        if (result.rows().isEmpty()) a.centered(empty, layout.panel().cx(),
                (viewLayout.listTop() + viewLayout.listBottom()) / 2, MUTED);
    }

    private void open(Field field) {
        picker = new CollectiblePicker(field, filter, session.collectibles(), viewLayout.capacity());
        for (int i = 0; i < picker.capacity; i++) {
            int slot = i;
            Box box = viewLayout.option(field, picker.options.size(), slot);
            var option = new MenuButton(font, box, "", () -> choose(picker.offset + slot),
                    (a, b, hot, enabled) -> picker.draw(a, b, slot, hot));
            options.add(addWidget(option));
        }
        focusOption();
    }

    private void focusOption() {
        for (int i = 0; i < options.size(); i++) {
            var item = picker.at(i);
            options.get(i).describe(item.description(), null);
        }
        setInitialFocus(options.get(picker.cursor - picker.offset));
    }

    private void closePicker() {
        var origin = fields.get(picker.field);
        picker = null;
        for (var option : options) removeWidget(option);
        options.clear();
        setInitialFocus(origin);
    }

    private void choose(int index) {
        var value = picker.options.get(index).filter();
        closePicker();
        apply(value);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (picker != null) {
            for (var option : options) if (option.mouseClicked(event, doubled)) return true;
            Field previous = picker.field;
            closePicker();
            for (var field : Field.values()) {
                if (field != previous && fields.get(field).mouseClicked(event, doubled)) break;
            }
            return true;
        }
        boolean handled = super.mouseClicked(event, doubled);
        if (picker != null) focusOption();
        return handled;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (picker == null) return super.keyPressed(event);
        if (event.key() == InputConstants.KEY_TAB) {
            closePicker();
            return super.keyPressed(event);
        }
        if (event.isEscape()) closePicker();
        else if (event.isUp() || event.isDown()) {
            picker.focus(picker.cursor + (event.isUp() ? -1 : 1));
            focusOption();
        } else if (event.isSelection() || event.isConfirmation()) choose(picker.cursor);
        return true;
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical == 0) return super.mouseScrolled(x,y,horizontal,vertical);
        int direction = vertical < 0 ? 1 : -1;
        if (picker != null) {
            picker.scroll(direction);
            focusOption();
        } else if (pages > 1) turn(direction);
        else return super.mouseScrolled(x,y,horizontal,vertical);
        return true;
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        if (picker == null) {
            super.extractRenderState(g);
            return;
        }
        // The covered list must not show its hover state or tooltips through a picker.
        g.extractWithoutMouse(() -> super.extractRenderState(g));
        var b = viewLayout.popup(picker.field, picker.options.size());
        g.nextStratum();
        g.fill(layout.panel().x(), viewLayout.listTop() - 3, layout.panel().right(), layout.bottom(), 0x9a080e0d);
        g.fill(b.x()+1, b.y()+2, b.right()+1, b.bottom()+2, 0x88081010);
        g.fill(b.x(), b.y(), b.right(), b.bottom(), 0xff59665e);
        for (var option : options) option.extractRenderState(g);
        picker.scrollbar(new MenuArt.Native(font, g), b);
    }

    private final class Item {
        private final MenuButton path, mark;
        private Row row;
        private CollectibleArt.Labels labels;

        Item(int index) {
            path = button(viewLayout.path(index), "", this::choose,
                    (a,b,hot,active) -> CollectibleArt.path(a,b,row,labels,hot));
            mark = button(viewLayout.mark(index), "", this::toggle,
                    (a,b,hot,active) -> CollectibleArt.mark(a,b,row,hot));
        }

        void show(int index) {
            row = index < result.rows().size() ? result.rows().get(index) : null;
            path.setVisible(row != null);
            mark.setVisible(row != null);
            if (row == null) return;
            labels = new CollectibleArt.Labels(row);
            var item = row.entry();
            mark.active = connected && session.collectibles().ready();
            path.active = mark.active && !row.found();
            String title = (row.found() ? "Found " : row.target() ? "Stop path to " : "Guide to ") + item.name();
            path.describe(title, title + "\n" + item.region() + " · " + labels.coordinates()
                    + (connected ? "" : "\nJoin MineBounds to start a path."));
            String action = (row.found() ? "Mark missing " : "Mark found ") + item.name();
            mark.describe(action, action + "\n" + (mark.active ? "Correct your local progress" : summary));
        }

        private void choose() {
            if (row != null && GuideActions.toggle(session, row.entry().point())) minecraft.gui.setScreen(null);
        }

        private void toggle() {
            if (row == null) return;
            session.collectibles().toggle(row.entry().id());
            updateContent();
        }
    }
}
