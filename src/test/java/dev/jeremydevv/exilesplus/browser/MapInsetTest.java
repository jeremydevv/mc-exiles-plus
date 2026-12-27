package dev.jeremydevv.exilesplus.browser;

import dev.jeremydevv.exilesplus.poi.GuideSettings;
import dev.jeremydevv.exilesplus.poi.PoiCatalog;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MapInsetTest {
    @Test void pinBudgetUsesNearestVisiblePointsAndRefreshesWhenMovingOrChangingSettings() {
        var places = new ArrayList<WikiPoi>();
        for (int x = 40; x >= 0; x--)
            places.add(new WikiPoi("camp:"+x,"Camp "+x,"safe","camp-safe",x,88,0,"Camp",""));
        var catalog = new PoiCatalog(places);
        var inset = new MapInset();
        var prefs = GuideSettings.DEFAULT.togglePoint("camp:1");
        inset.nearby(catalog, prefs, catalog.get("camp:0"), 0, 0);
        assertEquals(16, inset.pinCount());
        for (int i=0; i<16; i++) assertEquals("camp:"+(i+2),inset.pin(i).id());
        inset.nearby(catalog, prefs, null, 0, 0);
        assertEquals("camp:0",inset.pin(0).id());
        inset.nearby(catalog, prefs, null, 40, 0);
        assertEquals("camp:40",inset.pin(0).id());
        inset.nearby(catalog, prefs.toggleLayer("safe"), null, 40, 0);
        assertEquals(0,inset.pinCount());
        inset.nearby(catalog, prefs, null, 400, 0);
        assertEquals(0,inset.pinCount());
    }

    @Test void aDistantGoalKeepsItsBearingAndStaysInsideTheFrame() {
        assertEquals(1, MapViewport.edgeFraction(50,50,21,77,4,4,96,96));
        assertEquals(.25, MapViewport.edgeFraction(20,80,324,0,4,4,96,96));
        for (int size : new int[]{28, 48, 68, 99, 100}) {
            for (int x = -2000; x < 2000; x += 91) for (int z = -2000; z < 2000; z += 197) {
                double k = MapViewport.edgeFraction(size*.5,size*.5,x,z,4,4,size-4,size-4);
                double u = size*.5 + (x-size*.5)*k, v = size*.5 + (z-size*.5)*k;
                assertTrue(k > 0 && k <= 1);
                assertTrue(Math.round(u) >= 4 && Math.round(u) <= size-4);
                assertTrue(Math.round(v) >= 4 && Math.round(v) <= size-4);
            }
        }
    }

    @Test void holdStartsOnThePlayerAtDetailScaleAndRetainsNormalMapControls() {
        for (int[] screen : new int[][]{{320,240},{712,450},{1000,550},{360,790},{1920,1080}}) {
            int w=screen[0], h=screen[1];
            var view = new MapViewport(w,h);
            view.nearby(40,250);
            assertEquals(40, view.worldX(w/2), .01);
            assertEquals(250, view.worldZ(h/2), .01);
            assertEquals(320, Math.max(view.worldX(w)-view.worldX(0), view.worldZ(h)-view.worldZ(0)), .01);
            double initial = view.scale();
            view.zoom(w*.5,h*.5,.8);
            assertTrue(view.scale() < initial);
        }
    }

    @Test void followsThePlayerAndDoesNotZoomToInfinityNearTheBoundary() {
        var view = new MapViewport(100,100);
        view.bounds(List.of(new MapLimits.Region(0,0,500,500)));
        for (double x : new double[]{220,220.25,282.9,413,499.9999999,480,275,142,0.000003,173}) {
            view.follow(x, 210, 100/132.0);
            assertTrue(view.worldX(0) >= 0 && view.worldX(100) <= 500);
            assertTrue(view.scale() <= 6);
            if (x>=70 && x<=430) {
                assertEquals(x, view.worldX(50), .00001);
                assertEquals(210, view.worldZ(50), .00001);
                assertEquals(132,view.worldX(100)-view.worldX(0),.00001);
            }
        }
    }
}
