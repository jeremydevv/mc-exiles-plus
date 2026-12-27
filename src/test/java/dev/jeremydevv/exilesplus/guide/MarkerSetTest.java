package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.poi.GuideSettings;
import dev.jeremydevv.exilesplus.poi.PoiCatalog;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MarkerSetTest {
    @Test void fadesTheWholeMarkerOnApproachAndReversesOnDeparture() {
        assertEquals(0, MarkerSet.opacity(0));
        assertEquals(0, MarkerSet.opacity(10 * 10));
        assertEquals(128, MarkerSet.opacity(12.5 * 12.5));
        assertEquals(255, MarkerSet.opacity(15 * 15));
        assertEquals(255, MarkerSet.opacity(70 * 70));
        assertEquals(0x60abcdef, MarkerSet.fade(0xc0abcdef, 128));
    }

    @Test void distanceScaleShrinksMonotonicallyWithReadableFloors() {
        var style = GuideStyle.DEFAULT;
        assertTrue(style.scale(8, false) > style.scale(50, false));
        assertTrue(style.scale(50, false) > style.scale(150, false));
        assertEquals(.56f, style.scale(4096, false));
        assertEquals(.64f, style.scale(4096, true));
        for (int i = 0; i < 4000; i++) {
            assertTrue(style.scale(i + 1, false) <= style.scale(i, false));
        }
    }

    private static WikiPoi point(int x) {
        return new WikiPoi("place-" + x, "Camp", "safe", "camp-safe", x, 64, 0, "Safe Camp", "");
    }

    @Test void rangeUsesAllThreeDimensionsAndFiltersAreIndependent() {
        var near = point(3);
        var edge = point(150);
        var catalog = new PoiCatalog(List.of(edge, near, point(200)));
        var settings = GuideSettings.DEFAULT;
        var markers = MarkerSet.nearby(catalog, settings, null, 0, 68, 0);
        assertEquals(1, markers.size());
        assertEquals(5, markers.getFirst().metres());
        assertEquals(2, MarkerSet.nearby(catalog, settings, null, 0, 64, 0).size());
        assertEquals(edge, MarkerSet.nearby(catalog, settings.togglePoint(near.id()), null, 0, 64, 0).getFirst().point());
        assertTrue(MarkerSet.nearby(catalog, settings.toggleLayer("safe"), null, 0, 64, 0).isEmpty());
        assertTrue(MarkerSet.nearby(catalog, settings.toggleMarkers(), near, 0, 64, 0).isEmpty());
    }

    @Test void maximumRangeIncludes300MetresAndExcludesFartherNearbyMarkers() {
        var settings = GuideSettings.DEFAULT.cycleRadius();
        assertEquals(300, settings.radius());
        assertEquals(50, settings.cycleRadius().radius());
        assertThrows(IllegalArgumentException.class, () -> new GuideSettings(true, true, 301,
                settings.hiddenLayers(), settings.hiddenPoints()));
        var catalog = new PoiCatalog(List.of(point(300), point(301)));
        var markers = MarkerSet.nearby(catalog, settings, null, 0, 64, 0);
        assertEquals(List.of(point(300)), markers.stream().map(MarkerSet.Marker::point).toList());
    }

    @Test void selectedMarkerBypassesChosenRangeOnlyWithinTheAbsoluteLimit() {
        var catalog = new PoiCatalog(List.of(point(300), point(301)));
        var settings = GuideSettings.DEFAULT;
        assertEquals(1, MarkerSet.nearby(catalog, settings, point(300), 0, 64, 0).size());
        assertTrue(MarkerSet.nearby(catalog, settings, point(301), 0, 64, 0).isEmpty());
        assertFalse(MarkerSet.withinLimit(300.01 * 300.01));
    }

    @Test void prioritizesExplicitDestinationAndBoundsWorkPerFrame() {
        var catalog = new PoiCatalog(IntStream.range(0, 1000).mapToObj(MarkerSetTest::point).toList());
        var far = point(300);
        var settings = GuideSettings.DEFAULT.togglePoint(far.id());
        var markers = MarkerSet.nearby(catalog, settings, far, 0, 64, 0);
        assertEquals(MarkerSet.LIMIT, markers.size());
        assertEquals(far, markers.getFirst().point());
        assertEquals(point(0), markers.get(1).point());
        assertEquals(1, MarkerSet.nearby(catalog, settings.toggleLayer("safe"), far, 0, 64, 0).size());
    }

    @Test void coversAllPublishedIconTypesAndHasAFallback() {
        for (String key : List.of("camp-hostile", "camp-safe", "flight", "boss", "special-mine", "npc",
                "npc-buy", "npc-sell", "npc-special", "spawn", "portal")) {
            assertNotEquals(PoiIcon.PIN, PoiIcon.forKey(key));
        }
        for (char key = 'a'; key <= 'z'; key++) assertEquals(PoiIcon.MINE, PoiIcon.forKey("" + key));
        assertEquals(PoiIcon.PIN, PoiIcon.forKey("future"));
    }
}
