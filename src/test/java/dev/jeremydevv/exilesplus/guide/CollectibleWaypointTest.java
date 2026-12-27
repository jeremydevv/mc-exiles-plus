package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.guide.CollectibleWaypoint.Direction;
import dev.jeremydevv.exilesplus.navigation.WalkingGuide;
import dev.jeremydevv.exilesplus.poi.CollectibleKind;
import dev.jeremydevv.exilesplus.poi.CollectibleMatch.Spot;
import dev.jeremydevv.exilesplus.poi.Collectibles;
import dev.jeremydevv.exilesplus.poi.CollectibleFixtures;
import dev.jeremydevv.exilesplus.poi.GuideSettings;
import dev.jeremydevv.exilesplus.poi.PoiCatalog;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class CollectibleWaypointTest {
    @Test void changingJourneyScopeUpdatesTheBadgeEvenAtTheSamePin(@TempDir Path directory) {
        var book = CollectibleFixtures.book(directory);
        book.player(UUID.randomUUID());
        var frog = CollectibleKind.BLUE_FROG;
        book.importCounts(Map.of(frog.region, 24), Map.of(frog, 3));
        var biome = CollectibleWaypoint.progress(book, frog, null);
        assertEquals("Swamp  24/75", biome.label());
        assertEquals(24, biome.count());
        assertEquals(75, biome.total());
        var filtered = CollectibleWaypoint.progress(book, frog, frog);
        assertEquals("Swamp · Type 3/10", filtered.label());
        assertEquals(3, filtered.count());
        assertEquals(10, filtered.total());
    }

    @Test void stationarySelectionRefreshesOncePlusIntentionalHudHeartbeats(@TempDir Path directory) {
        var book = CollectibleFixtures.book(directory);
        book.player(UUID.randomUUID());
        var hud = new WaypointHud();
        assertNull(book.point(null));
        assertNull(book.point("unknown"));
        WikiPoi previous = null;
        int changes = 0, refreshes = 0;
        var item = book.entries().getFirst();
        for (int tick = 0; tick < 200; tick++) {
            var goal = book.point(item.id());
            assertSame(item.point(), goal);
            if (goal != previous) changes++;
            previous = goal;
            if (hud.refreshDue(PoiCatalog.EMPTY, GuideSettings.DEFAULT, goal, WalkingGuide.Status.FOLLOW, 1, 2, 3))
                refreshes++;
        }
        assertEquals(1, changes);
        assertEquals(4, refreshes);
        var next = book.entries().get(1).point();
        assertTrue(hud.refreshDue(PoiCatalog.EMPTY, GuideSettings.DEFAULT, next, WalkingGuide.Status.FOLLOW, 1, 2, 3));
        assertFalse(GuideActions.arrived(next, next.x(), next.y(), next.z()));
    }

    @Test void projectionKeepsTheBadgeInsideTheGuiAndOffTheHotbarAtEveryEdge() {
        for (int width : new int[]{320, 480, 900}) {
            int height = Math.max(240, width / 2);
            for (float depth : new float[]{-2, 0, .01f, 1, 10}) {
                for (int x = -4; x <= 4; x++) for (int y = -4; y <= 4; y++) {
                    var p = CollectibleWaypoint.place(width, height, 147, x, y, depth, 25);
                    var box = p.box();
                    assertTrue(box.x() >= 7 && box.y() >= 7);
                    assertTrue(box.right() <= width - 7 && box.bottom() <= height - 50);
                    assertTrue(box.right() <= width / 2 - 10 || box.x() >= width / 2 + 10
                            || box.bottom() <= height / 2 - 10 || box.y() >= height / 2 + 10);
                    if (p.direction() == Direction.UP || p.direction() == Direction.DOWN)
                        assertTrue(p.pointer() >= box.x() + 5 && p.pointer() <= box.right() - 5);
                    else assertEquals(box.cy(), p.pointer());
                }
            }
        }
        assertEquals(Direction.LEFT, CollectibleWaypoint.place(320, 240, 110, -1, 0, -1, 13).direction());
        assertEquals(Direction.RIGHT, CollectibleWaypoint.place(320, 240, 110, 2, 0, 1, 13).direction());
        assertEquals(Direction.UP, CollectibleWaypoint.place(320, 240, 110, 0, 2, 1, 13).direction());
        var center = CollectibleWaypoint.place(320, 240, 110, 0, 0, 1, 25);
        assertEquals(Direction.DOWN, center.direction());
        assertEquals(160, center.pointer());
        assertEquals(95, center.box().bottom());
    }

    @Test void combatReservesTheScaledBadgeAndPreservesRelativeOpacity() {
        var normal = CollectibleWaypoint.place(320, 240, 147, 0, 0, 1, 25).box();
        var combat = CollectibleWaypoint.place(320, 240, 147, 0, 0, 1, 25, true).box();
        assertEquals((int) Math.ceil(normal.w() * GuideStyle.COMBAT_SCALE), combat.w());
        assertEquals((int) Math.ceil(normal.h() * GuideStyle.COMBAT_SCALE), combat.h());
        assertEquals(normal.bottom(), combat.bottom());
        assertEquals(0x3401070b, CollectibleWaypoint.fade(0x6801070b, .5f));
        assertEquals(0xff80f5ce, CollectibleWaypoint.fade(0xff80f5ce, 1));
    }

    @Test void worldHighlightIsCameraRelativeAndLeavesTheModelOpen() {
        var colors = new ArrayList<Integer>();
        var origin = new Spot(-300.5, 53, 401.25);
        CollectibleHighlight.draw((x, y, z, color) -> {
            assertTrue(Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z));
            assertEquals(.55f, Math.max(Math.abs(x - 1.5f), Math.abs(z + 2.75f)), .001f);
            assertTrue(y > 2 && y <= 3);
            assertTrue((color >>> 24) > 0);
            colors.add(color);
        }, origin, -302, 51, 404);
        assertFalse(colors.isEmpty());
        assertEquals(0, colors.size() % 4);
        assertEquals(3, colors.stream().distinct().count());
    }
}
