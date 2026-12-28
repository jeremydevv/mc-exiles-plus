package dev.jeremydevv.exilesplus.browser;

import dev.jeremydevv.exilesplus.browser.MapRoute.Point;
import dev.jeremydevv.exilesplus.guide.PoiSearch;
import dev.jeremydevv.exilesplus.poi.GuideSettings;
import dev.jeremydevv.exilesplus.poi.PoiCatalog;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MapSelectionTest {
    private final WikiPoi a = new WikiPoi("camp:a","Meadow","safe","camp-safe",21,88,20,"Camp","");
    private final WikiPoi b = new WikiPoi("camp:b","Meadow","safe","camp-safe",105,88,22,"Camp","");
    private final WikiPoi shop = new WikiPoi("shop:id","Sawyer","npc","npc-buy",21,77,20,"Shop","Furnisher");
    private final PoiCatalog catalog = new PoiCatalog(List.of(a,b,shop));

    @Test void linkedMineFocusesOnlyTheVerifiedPointEvenWithDuplicateLabels() {
        var mine = new WikiPoi("waystone:a", "Mine A", "mines", "a", 100, 65, 200, "Mine", "");
        var duplicate = new WikiPoi("camp:other", "Mine A", "safe", "camp-safe", 800, 65, 700, "Mine", "");
        var catalog = new PoiCatalog(List.of(duplicate, mine));
        var results = PoiSearch.find(catalog, mine.name(), null, PoiSearch.Key.exact(mine));
        var selection = new MapSelection(catalog, GuideSettings.DEFAULT, null, results);
        var view = new MapViewport(480, 360);
        selection.focus(view);
        selection.layout(view, 480, 360);
        assertEquals(List.of(mine), selection.matches);
        assertEquals(2.5, view.scale());
        assertEquals(240, view.screenX(mine.x()));
        assertEquals(180, view.screenY(mine.z()));
        assertEquals(mine, selection.pick(240, 180).point());
    }

    @Test void pickFollowsZoomPanAndDuplicateNames() {
        var view = new MapViewport(480,360);
        var selection = new MapSelection(catalog, GuideSettings.DEFAULT, a, "meadow");
        selection.focus(view);
        selection.layout(view,480,360);
        assertEquals(2,selection.pins().size());
        assertEquals(a,selection.pick(view.screenX(a.x()),view.screenY(a.z())).point());
        var x = view.screenX(b.x());
        var z = view.screenY(b.z());
        view.zoom(x,z,1.2);
        assertEquals(x,view.screenX(b.x()),1);
        assertEquals(z,view.screenY(b.z()),1);
        view.pan(-28,20);
        selection.layout(view,480,360);
        assertNull(selection.pick(x,z));
        assertEquals(b, selection.pick(view.screenX(b.x()),view.screenY(b.z())).point());
    }

    @Test void selectedPinWinsAnOverlapButSearchCanExposeHiddenPins() {
        var view = new MapViewport(480,360);
        view.center(21,20,1);
        var hidden = GuideSettings.DEFAULT.toggleLayer("safe");
        var pins = new MapSelection(catalog, hidden, a, "");
        pins.layout(view,480,360);
        assertEquals(a,pins.pick(240,180).point());
        assertEquals(2,pins.pins().size());
        assertTrue(pins.pins().getLast().compact());
        assertEquals(List.of(a,b),new MapSelection(catalog,hidden,null,"meadow").matches);
        assertEquals(List.of(shop),new MapSelection(catalog,hidden,null,"furnisher").matches);
        assertTrue(new MapSelection(catalog,hidden,null,"nothing").matches.isEmpty());
    }

    @Test void sparseSearchUsesTheEnlargedHitBoxAndClearingRestoresNormalSize() {
        var view = new MapViewport(480, 360);
        var found = new MapSelection(catalog, GuideSettings.DEFAULT, null, "sawyer");
        found.focus(view);
        found.layout(view, 480, 360);
        var pin = found.pins().getFirst();
        assertEquals(13, pin.radius());
        assertSame(shop, found.pick(pin.x() + 12, pin.y() - 9).point());
        assertNull(found.pick(pin.x() + 14, pin.y()));
        var normal = new MapSelection(catalog, GuideSettings.DEFAULT, shop, "");
        normal.layout(view, 480, 360);
        assertEquals(7, normal.pins().getFirst().radius());
        assertNull(normal.pick(pin.x() + 12, pin.y() - 9));
    }

    @Test void overlappingSearchResultsKeepSeparateFullTargetsAroundThePlayer() {
        var points = new java.util.ArrayList<WikiPoi>();
        for (int i = 0; i < 8; i++)
            points.add(new WikiPoi("camp:" + i, "Meadow", "safe", "camp-safe", 21, 80+i, 20, "Camp", ""));
        var view = new MapViewport(320, 240);
        var found = new MapSelection(new PoiCatalog(points), GuideSettings.DEFAULT, points.getLast(), "meadow");
        found.focus(view);
        found.layout(view, 320, 240, 267, 106, 160, 120);
        assertEquals(8, found.pins().size());
        assertTrue(found.pins().getFirst().selected());
        for (var pin : found.pins()) {
            assertFalse(pin.compact());
            assertEquals(10, pin.radius());
            assertTrue(pin.y() - pin.radius() > 106);
            assertTrue(Math.abs(pin.x() - 160) > 26 || pin.y() > 143);
            for (int dx : new int[]{-10, 0, 10}) for (int dy : new int[]{-10, 0, 10})
                assertSame(pin, found.pick(pin.x() + dx, pin.y() + dy));
        }
    }

    @Test void widelySeparatedSearchResultsStayReachableAtBothMapEdgesAfterPanning() {
        var view = new MapViewport(320, 240);
        var found = new MapSelection(catalog, GuideSettings.DEFAULT, null, "meadow");
        view.center(70, 20, 6);
        for (int shift : new int[]{0, 660, -1320}) {
            view.pan(shift, 0);
            found.layout(view, 320, 240);
            assertEquals(2, found.pins().size());
            for (var pin : found.pins()) {
                assertTrue(pin.x() >= 22 && pin.x() < 320-22);
                assertTrue(pin.y() >= 22 && pin.y() < 240-22);
                assertSame(pin, found.pick(pin.x(), pin.y()));
                assertEquals(13, pin.radius());
            }
        }
    }

    @Test void aDragDoesNotTurnIntoAPathClick() {
        assertFalse(MapSelection.dragged(12.1,10,10,10));
        assertTrue(MapSelection.dragged(10,13,10,10));
        assertTrue(MapSelection.dragged(8,7,10,10));
    }

    @Test void traceKeepsItsSpacingAroundCornersAndNeverInventsAnUnknownSegment() {
        var view = new MapViewport(480,360);
        view.center(0,0,1);
        var dots = MapTrace.sample(view,List.of(new Point(0,0),new Point(10,0),new Point(10,10)));
        assertEquals(List.of(new MapTrace.Dot(240,180),new MapTrace.Dot(244,180),new MapTrace.Dot(248,180),
                new MapTrace.Dot(250,182),new MapTrace.Dot(250,186)),dots);
        assertTrue(MapTrace.sample(view,List.of()).isEmpty());
        assertTrue(MapTrace.sample(view,List.of(new Point(0,0),new Point(90000,0))).size() <= 768);
    }

    @Test void previewFitsAThinnerRegionWhenTheOverviewCannotShowBothEnds() {
        var v = new MapViewport(480, 360);
        v.bounds(List.of(new MapLimits.Region(0,0,800,1200), new MapLimits.Region(-400,300,800,600)));
        v.fit(-200,410,50,490,3);
        for (int x : new int[]{-200,50}) {
            var badge = v.marker(x,450);
            assertEquals(0,badge.edgeX());
            assertEquals(0,badge.edgeY());
            assertEquals(v.screenX(x),badge.x());
        }
        assertTrue(v.worldX(0) >= -400 && v.worldX(480) <= 800);
        assertTrue(v.worldZ(0) >= 300 && v.worldZ(360) <= 600);
    }

    @Test void offscreenEndpointsHaveVisibleDirectionCuesAndDoNotConsumeTheDotBudget() {
        var v = new MapViewport(480,360);
        v.center(0,0,1);
        assertEquals(-1,v.marker(-9000,0).edgeX());
        assertEquals(1,v.marker(9000,0).edgeX());
        assertEquals(-1,v.marker(0,-9000).edgeY());
        assertEquals(1,v.marker(0,9000).edgeY());
        assertEquals(0,v.marker(0,0).edgeY());
        var dots = MapTrace.sample(v,List.of(new Point(-90000,0),new Point(90000,0)));
        assertEquals(120,dots.size());
        assertEquals(0,dots.getFirst().x());
        assertEquals(476,dots.getLast().x());
        assertTrue(MapTrace.sample(v,List.of(new Point(0,700), new Point(10,700))).isEmpty());
    }
}
