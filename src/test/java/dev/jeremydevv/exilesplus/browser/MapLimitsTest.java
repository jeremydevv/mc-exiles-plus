package dev.jeremydevv.exilesplus.browser;

import java.util.Random;
import org.junit.jupiter.api.Test;
import static dev.jeremydevv.exilesplus.browser.MapGroundTest.*;
import static org.junit.jupiter.api.Assertions.*;

class MapLimitsTest {
    @Test void aNotchedMapKeepsItsOutlyingLandAndEveryViewportCornerOnSurveyedPixels() throws Exception {
        var raw = land();
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++)
            if (x < 5 && (y < 4 || y >= 9) || x == 8 && y < 4) raw[(y * 16 + x) * 3] = 0;
        var map = MapGround.decode(GRID, gzip(raw));
        assertFalse(map.regions().isEmpty());
        for (var area : map.regions()) {
            for (double x = area.left(); x < area.right(); x += 2) {
                for (double z = area.top(); z < area.bottom(); z += 2) {
                    assertNotEquals(0, map.height(map.index(x,z)));
                }
            }
        }
        var view = new MapViewport(320,240);
        view.bounds(map.regions());
        view.focus(-6,0,2.5);
        assertTrue(view.screenX(-6) > 8 && view.screenX(-6) < 312);
        assertTrue(view.screenY(0) > 8 && view.screenY(0) < 232);
        var random = new Random(1);
        for (int i=0; i<200; i++) {
            view.pan(random.nextInt(-500,500),random.nextInt(-300,300));
            view.zoom(120,110,i%2 == 0 ? 10 : .01);
            assertTrue(map.regions().stream().anyMatch(r -> view.worldX(0) >= r.left() && view.worldZ(0) >= r.top()
                    && view.worldX(320) <= r.right() && view.worldZ(240) <= r.bottom()));
        }
    }

    @Test void defaultZoomShowsThePlayerAtGreaterDetailThanOverview() {
        var view = new MapViewport(712,450);
        var wide = view.scale();
        view.local(30,300);
        assertTrue(view.scale() > wide * 1.5);
        assertEquals(356, view.screenX(30));
        assertEquals(225, view.screenY(300));
    }
}
