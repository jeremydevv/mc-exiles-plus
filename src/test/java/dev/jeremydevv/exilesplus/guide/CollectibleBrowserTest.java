package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.guide.CollectibleBrowser.*;
import dev.jeremydevv.exilesplus.guide.CollectibleLayout.Field;
import dev.jeremydevv.exilesplus.guide.MenuLayout.Box;
import dev.jeremydevv.exilesplus.poi.CollectibleJourney;
import dev.jeremydevv.exilesplus.poi.CollectibleKind;
import dev.jeremydevv.exilesplus.poi.CollectibleKind.Region;
import dev.jeremydevv.exilesplus.poi.Collectibles;
import dev.jeremydevv.exilesplus.poi.CollectibleFixtures;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static dev.jeremydevv.exilesplus.poi.CollectibleKind.*;
import static org.junit.jupiter.api.Assertions.*;

class CollectibleBrowserTest {
    @TempDir Path directory;
    private Collectibles book;
    @BeforeEach void setup() {
        book = CollectibleFixtures.book(directory);
        book.player(UUID.randomUUID());
    }

    private Results list(Filter filter) { return CollectibleBrowser.list(book, filter, null, true, 0, 0, 0); }

    @Test void bundledMapOffersUncheckedPinsWithPartialServerCounts() {
        book = new Collectibles(directory);
        book.player(UUID.randomUUID());
        var spawnPins = book.entries().stream().filter(pin -> pin.kind().region == Region.SPAWN).limit(9).toList();
        assertEquals(9, spawnPins.size());
        for (var pin : spawnPins) assertTrue(book.confirm(pin.id(), false));
        book.importCounts(Map.of(Region.SPAWN, 9, Region.FOREST, 4), Map.of());

        var missing = list(Filter.DEFAULT);
        assertEquals(13, missing.progress());
        assertEquals(276, missing.mapped());
        assertEquals(267, missing.rows().size());
        assertEquals(21, list(Filter.DEFAULT.biome(Region.SPAWN)).missing());
        assertEquals(9, list(Filter.DEFAULT.state(State.FOUND)).rows().size());
    }

    @Test void sparseMapWithThirteenFindsDoesNotClaimCompletion() {
        book = CollectibleFixtures.emptyBook(directory);
        book.player(UUID.randomUUID());
        for (int i = 0; i < 9; i++) {
            var item = book.discover(new Collectibles.Discovery(FOSSIL_DRAGON_PLUSHIE, i * 10, 64, 0));
            assertTrue(book.confirm(item.id(), false));
        }
        book.importCounts(Map.of(Region.SPAWN, 9, Region.FOREST, 4), Map.of());
        var result = list(Filter.DEFAULT);
        assertTrue(result.rows().isEmpty());
        assertEquals(9, result.marked());
        assertEquals(13, result.progress());
        assertEquals("No more known locations · 392 still to find", result.emptyMessage(Filter.DEFAULT));
        var found = list(Filter.DEFAULT.state(State.FOUND));
        assertEquals(9, found.rows().size());
        assertEquals(13, found.progress());
        var forest = Filter.DEFAULT.biome(Region.FOREST);
        assertEquals("No locations mapped here yet", list(forest).emptyMessage(forest));
        book.importCounts(Map.of(Region.SPAWN, 30), Map.of());
        var spawn = Filter.DEFAULT.biome(Region.SPAWN);
        assertEquals("Collection complete", list(spawn).emptyMessage(spawn));
    }

    @Test void biomeTypeAndStatusNarrowTheSamePinsWithoutEditingProgress() {
        assertEquals(103, list(Filter.DEFAULT).rows().size());
        var swamp = Filter.DEFAULT.biome(Region.SWAMP);
        var red = Filter.DEFAULT.type(RED_FROG);
        assertEquals(Region.SWAMP, red.biome());
        assertEquals(73, list(swamp).mapped());
        assertEquals(24, list(red).mapped());
        assertEquals(25, red.total());
        assertEquals(9, list(swamp.type(BLUE_FROG)).mapped());
        assertEquals(30, list(red.biome(Region.SPAWN)).mapped());
        assertNull(red.biome(Region.SPAWN).type());
        assertEquals(0, list(red.biome(Region.DESERT)).mapped());
        var id = list(red).rows().getFirst().entry().id();
        book.confirm(id, true);
        long revision = book.revision();
        assertEquals(23, list(red).rows().size());
        assertEquals(1, list(red.state(State.FOUND)).rows().size());
        assertEquals(24, list(red.state(State.ALL)).rows().size());
        assertEquals(1, list(red).progress());
        assertEquals(0, list(swamp.type(BLUE_FROG)).progress());
        assertEquals(revision, book.revision());
        assertTrue(book.found(id));
    }

    @Test void syncedAndMappedCountsRemainDistinctInThePickerAndRows() {
        book.importCounts(Map.of(Region.SWAMP, 73), Map.of(RED_FROG, 24, BLUE_FROG, 9));
        var red = list(Filter.DEFAULT.type(RED_FROG));
        assertEquals(24, red.progress());
        assertEquals(0, red.marked());
        assertEquals(24, red.missing());
        assertEquals(73, list(Filter.DEFAULT.biome(Region.SWAMP)).progress());
        book.importCounts(Map.of(Region.SWAMP, 75), Map.of());
        assertEquals(25, book.count(RED_FROG));
        assertEquals(10, book.count(BLUE_FROG));
        assertEquals(0, list(Filter.DEFAULT.type(RED_FROG)).missing());
        assertEquals(24, list(Filter.DEFAULT.type(RED_FROG)).marked());
    }

    @Test void distanceGroupingAndNaturalNumberSortHaveStableOrder() {
        var nearest = list(Filter.DEFAULT);
        var farthest = list(Filter.DEFAULT.order(Order.FARTHEST));
        assertEquals(nearest.rows().getFirst().squared(), farthest.rows().getLast().squared());
        assertEquals(nearest.rows().getLast().squared(), farthest.rows().getFirst().squared());
        var names = list(Filter.DEFAULT.biome(Region.SPAWN).order(Order.NAME));
        for (int i = 0; i < 30; i++) assertEquals(i + 1, names.rows().get(i).number());
        var grouped = list(Filter.DEFAULT.order(Order.BIOME));
        assertEquals(Region.SPAWN, grouped.rows().get(29).entry().kind().region);
        assertEquals(Region.SWAMP, grouped.rows().get(30).entry().kind().region);
        var byNumber = list(Filter.DEFAULT.order(Order.NUMBER));
        for (int i = 1; i < byNumber.rows().size(); i++)
            assertTrue(byNumber.rows().get(i-1).number() <= byNumber.rows().get(i).number());
        var goal = nearest.rows().getLast().entry().id();
        var active = CollectibleBrowser.list(book, Filter.DEFAULT, goal, true, 0, 0, 0);
        assertTrue(active.rows().getFirst().target());
        assertEquals(goal, active.rows().getFirst().entry().id());
        assertTrue(CollectibleBrowser.list(book, Filter.DEFAULT, null, false, 0, 0, 0)
                .rows().stream().allMatch(e -> e.distance().isEmpty()));
    }

    @Test void pickersLabelConfirmedTotalsAndMappedPinsSeparately() {
        book.importCounts(Map.of(Region.SWAMP, 73), Map.of(RED_FROG, 22));
        var biomes = new CollectiblePicker(Field.BIOME, Filter.DEFAULT, book, 8);
        assertEquals("Swamp · Wetlands 73/75 found 73 pins", biomes.options.stream()
                .filter(o -> o.filter().biome() == Region.SWAMP).findFirst().orElseThrow().description());
        var types = new CollectiblePicker(Field.TYPE, Filter.DEFAULT.biome(Region.SWAMP), book, 8);
        assertEquals("Red Frog 22/25 found 24 pins", types.options.get(1).description());
        assertEquals("Baby Crocodile 0/1 found 1 pin", types.options.getLast().description());
    }

    @Test void everyBiomeAndTypeCanBeSelectedAndScrolledWithTheKeyboard() {
        var biomes = new CollectiblePicker(Field.BIOME, Filter.DEFAULT, book, 7);
        assertEquals(7, biomes.options.size());
        int n = 0;
        for (var biome : biomes.options) {
            Region r = biome.filter().biome();
            if (r == Region.ALL) continue;
            var types = new CollectiblePicker(Field.TYPE, biome.filter(), book, 4);
            for (int i = 1; i < types.options.size(); i++) {
                types.focus(i);
                assertTrue(i >= types.offset && i < types.offset + types.capacity);
                assertEquals(r, types.at(i - types.offset).filter().type().region);
                n++;
            }
            types.focus(-1);
            assertEquals(types.options.size() - 1, types.cursor);
            types.scroll(-100);
            assertEquals(0, types.offset);
        }
        assertEquals(CollectibleKind.values().length, n);
        for (var order : Order.values()) {
            var picker = new CollectiblePicker(Field.ORDER, Filter.DEFAULT.order(order), book, 8);
            assertEquals(order, picker.options.get(picker.checked).filter().order());
        }
    }

    @Test void journeyVisitsOnlyMissingPinsOfTheSelectedTypeEvenWhenSortedFarthestFirst() {
        var j = new CollectibleJourney(book);
        var filter = Filter.DEFAULT.type(BLUE_BERRY).order(Order.FARTHEST);
        var berries = list(filter);
        assertTrue(j.start(filter.biome(), filter.type(), 0, 0, 0));
        assertEquals(berries.rows().getLast().entry().id(), j.target().id());
        assertFalse(j.start(Region.SPAWN, BLUE_FROG, 0, 0, 0));
        for (int i = 1; i <= 4; i++) {
            assertSame(BLUE_BERRY, book.entry(j.target().id()).kind());
            assertTrue(book.confirm(j.target().id(), true));
            assertEquals(i == 4 ? CollectibleJourney.Result.FINISHED : CollectibleJourney.Result.NEXT,
                    j.advance(false, 0, 0, 0));
        }
        assertEquals(69, list(Filter.DEFAULT.biome(Region.SWAMP)).missing());
        assertNull(j.kind());
    }

    @Test void controlsTagsAndPopupsStayInsideThePanelAtEveryGuiScale() {
        for (int width : new int[]{320, 341, 400, 446, 560, 960}) {
            for (int height : new int[]{240, 245, 273, 305, 600}) {
                var menu = CollectibleLayout.fit(width, height);
                var layout = new CollectibleLayout(menu);
                assertTrue(menu.panel().right() <= width && menu.panel().bottom() <= height);
                assertTrue(layout.progress().right() < layout.sync().x());
                assertTrue(layout.sync().right() < layout.journey().x());
                assertTrue(layout.journey().w() >= 99 && layout.journey().right() < menu.panel().right());
                assertTrue(layout.journey().bottom() < layout.field(Field.BIOME).y());
                int right = 0;
                for (var field : Field.values()) {
                    Box b = layout.field(field);
                    assertTrue(b.x() > right && b.w() >= 55 && b.bottom() < layout.listTop());
                    right = b.right();
                    Box popup = layout.popup(field, 32);
                    assertTrue(popup.x() >= menu.panel().x() && popup.right() <= menu.panel().right());
                    assertTrue(popup.y() > b.bottom() && popup.bottom() <= menu.bottom());
                    assertTrue(layout.capacity() >= 8);
                    assertTrue(layout.option(field, 32, layout.capacity()-1).bottom() < popup.bottom());
                }
                assertTrue(layout.rows() >= 4);
                for (int i = 0; i < layout.rows(); i++) {
                    assertTrue(layout.row(i).h() >= 27 && layout.row(i).bottom() <= layout.listBottom());
                    assertTrue(layout.path(i).right() < layout.mark(i).x());
                    assertTrue(layout.mark(i).right() < menu.panel().right());
                }
                assertTrue(layout.reset().right() < menu.nextPage().x());
            }
        }
    }
}
