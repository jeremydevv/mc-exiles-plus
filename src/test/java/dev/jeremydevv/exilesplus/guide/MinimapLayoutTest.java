package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.mines.MineLayout;
import dev.jeremydevv.exilesplus.counters.CounterKind;
import dev.jeremydevv.exilesplus.mines.MineEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static dev.jeremydevv.exilesplus.guide.HudPlacement.*;

class MinimapLayoutTest {
    private static MineLayout timersOnly() {
        var layout = new MineLayout();
        layout.setPickaxeVisible(false);
        for (var kind : CounterKind.values()) layout.setVisible(kind, false);
        return layout;
    }

    @Test void pickaxeParticipatesInSelectionAndReservesItsSavedPosition() {
        var layout = new MineLayout();
        var map = MinimapLayout.DEFAULT.bounds(720, 480);
        assertEquals(PICKAXE, next(COMBAT, 1, layout, true));
        var tool = bounds(PICKAXE, layout, 720, 480, map, 1, 1, 8, true);
        assertEquals(PICKAXE, hit(NONE, layout, 720, 480, map, 1, 1, 8, tool.x(), tool.y()));
        var counter = bounds(id(CounterKind.MAP), layout, 720, 480, map, 1, 1, 8, true);
        layout.movePickaxe(counter.x(), counter.y(), 720, 480, 8);
        var moved = bounds(id(CounterKind.MAP), layout, 720, 480, map, 1, 1, 8, true);
        assertFalse(moved.contains(counter.x(), counter.y()));
        layout.setPickaxeVisible(false);
        assertEquals(counter, bounds(id(CounterKind.MAP), layout, 720, 480, map, 1, 1, 8, true));
        assertEquals(0, next(COMBAT, 1, layout, true));
    }

    @Test void defaultMapIsTopLeftInBothSizesAndLeavesRoomForTimers() {
        var layout = timersOnly();
        for (int width : new int[]{320, 420, 712, 960, 1920}) {
            for (int height = 150; height < 450; height++) {
                var full = MinimapLayout.DEFAULT.bounds(width, height);
                var small = MinimapLayout.DEFAULT.resize().bounds(width, height);
                assertTrue(full.w() > small.w());
                for (var map : new MenuLayout.Box[]{full, small}) {
                    assertEquals(6, map.x());
                    assertEquals(6, map.y());
                    assertEquals(map.w(), map.h());
                    for (var event : MineEvent.values()) {
                        if (!layout.visible(event)) continue;
                        var b = timerBounds(layout, event, width, height, map);
                        assertTrue(b.y() + b.height() <= height);
                        assertTrue(map.right() <= b.x() || map.bottom()+MinimapLayout.HINT_SPACE <= b.y(), event.name());
                        assertEquals(event.ordinal(), hit(NONE, layout, width, height, map, 1, 1, b.x()+1, b.y()+1));
                    }
                    assertEquals(MAP, hit(NONE, layout, width, height, map, 1, 1, map.cx(), map.cy()));
                    assertEquals(NONE, hit(NONE, layout, width, height, map, 1, 1, map.right(), map.bottom()));
                }
            }
        }
    }

    @Test void externalKeycapAndProgressBarTravelWithMapAndFlipAtTheBottom() {
        var timers = timersOnly();
        for (int w : new int[]{320, 420, 750, 960, 1920}) for (int h : new int[]{150, 240, 450, 1080}) {
            for (var layout : new MinimapLayout[]{MinimapLayout.DEFAULT, MinimapLayout.DEFAULT.resize()}) {
                var before = layout.bounds(w,h);
                var atTop = MinimapLayout.footprint(before,h);
                assertEquals(before.y(),atTop.y());
                assertEquals(before.bottom()+12, atTop.bottom());
                assertEquals(MAP, hit(NONE,timers,w,h,before, 1, 1,before.cx(),before.bottom()+5));
                var after = layout.move(w,h,w,h).bounds(w,h);
                var atBottom = MinimapLayout.footprint(after,h);
                assertEquals(w,atBottom.right());
                assertEquals(h,atBottom.bottom());
                assertEquals(after.y()-12,atBottom.y());
                assertEquals(MAP, hit(MAP,timers,w,h,after, 1, 1,after.cx(),after.y()-5));
                assertEquals(before, layout.bounds(w,h));
            }
        }
    }

    @Test void keyboardSelectionSkipsHiddenWidgetsAndWrapsInBothDirections() {
        var layout = timersOnly();
        assertEquals(COMBAT, next(NONE, -1, layout, true));
        assertEquals(MAP, next(MineEvent.DEADLANDS.ordinal(), 1, layout, true));
        assertEquals(COMBAT, next(MAP, 1, layout, true));
        assertEquals(COMBAT, next(MineEvent.DEADLANDS.ordinal(), 1, layout, false));
        for (var event : MineEvent.values()) layout.setVisible(event, false);
        assertEquals(MAP, next(NONE, 1, layout, true));
        assertEquals(COMBAT, next(NONE, 1, layout, false));
        assertEquals(NONE, hit(NONE, layout, 720, 480, null, 1, 1, 12, 12));
    }

    @Test void combatPreviewCanBeSelectedAndOnlyBlocksAutomaticCountersWhileActive() {
        var layout = new MineLayout();
        layout.setEnabled(false);
        layout.moveCombat(6, 6, 720, 480);
        assertEquals(COMBAT, hit(NONE, layout, 720, 480, null, 1, 1, 7, 7));
        assertEquals(PICKAXE, next(COMBAT, 1, layout, true));
        int maps = id(CounterKind.MAP);
        var active = bounds(maps, layout, 720, 480, null, 1, 1, 0, true);
        var inactive = bounds(maps, layout, 720, 480, null, 1, 1, 0, false);
        assertTrue(active.y() >= 22);
        assertEquals(6, inactive.y());
    }

    @Test void countersAreIndependentlySelectableAndUseTheirFullHeight() {
        var layout = new MineLayout();
        layout.setEnabled(false);
        var map = MinimapLayout.DEFAULT.bounds(720, 480);
        int maps = id(CounterKind.MAP), contracts = id(CounterKind.CONTRACT);
        var first = bounds(maps, layout, 720, 480, map, 5, 3);
        var second = bounds(contracts, layout, 720, 480, map, 5, 3);
        assertEquals(82, first.height());
        assertEquals(56, second.height());
        assertTrue(first.y() >= MinimapLayout.footprint(map, 480).bottom());
        assertTrue(second.y() >= first.y() + first.height());
        assertEquals(maps, hit(NONE, layout, 720, 480, map, 5, 3, first.x(), first.y() + 63));
        assertEquals(contracts, next(maps, 1, layout, true));
        layout.setVisible(CounterKind.CONTRACT, false);
        assertEquals(COMBAT, next(maps, 1, layout, true));
        assertEquals(NONE, hit(NONE, layout, 720, 480, map, 5, 3, second.x(), second.y()));
    }

    @Test void defaultCountersStayClearOfMapAndTimersAtCommonGuiScales() {
        for (int[] size : new int[][]{{320, 240}, {430, 265}, {512, 288}, {720, 450}, {1920, 1080}}) {
            int w = size[0], h = size[1];
            for (boolean combat : new boolean[]{false, true}) {
                var layout = new MineLayout();
                var map = MinimapLayout.DEFAULT.bounds(w, h);
                var occupied = new MenuLayout.Box[COUNT];
                occupied[MAP] = MinimapLayout.footprint(map, h);
                for (var event : MineEvent.values()) {
                    if (!layout.visible(event)) continue;
                    var b = timerBounds(layout, event, w, h, map);
                    occupied[event.ordinal()] = new MenuLayout.Box(b.x(), b.y(), b.width(), b.height());
                }
                if (combat) {
                    var banner = layout.combatBounds(w, h);
                    assertFalse(overlaps(occupied, banner.x(), banner.y(), banner.width(), banner.height()), "Combat at " + w);
                    assertTrue(banner.y() + banner.height() <= h - 64);
                    occupied[COMBAT] = new MenuLayout.Box(banner.x(), banner.y(), banner.width(), banner.height());
                }
                for (var kind : CounterKind.values()) {
                    int id = id(kind);
                    var b = bounds(id, layout, w, h, map, 1, 1, 0, combat);
                    assertFalse(overlaps(occupied, b.x(), b.y(), b.width(), b.height()), kind + " at " + w);
                    assertTrue(b.x() >= 0 && b.y() >= 0 && b.x() + b.width() <= w && b.y() + b.height() <= h - 64);
                    if (combat) assertEquals(id, hit(NONE, layout, w, h, map, 1, 1, b.x(), b.y()));
                    occupied[id] = new MenuLayout.Box(b.x(), b.y(), b.width(), b.height());
                }
                layout.move(CounterKind.MAP, 8, 8, w, h, 1);
                var moved = bounds(id(CounterKind.MAP), layout, w, h, map, 1, 1, 0, combat);
                assertEquals(8, moved.x());
                assertEquals(8, moved.y());
                layout.resetPosition(CounterKind.MAP);
                var reset = bounds(id(CounterKind.MAP), layout, w, h, map, 1, 1, 0, combat);
                assertEquals(occupied[id(CounterKind.MAP)].x(), reset.x());
                assertEquals(occupied[id(CounterKind.MAP)].y(), reset.y());
            }
        }
    }

    @Test void draggedPositionsAreNeverAutoRearrangedAndSelectedWidgetWinsOverlaps() {
        var layout = timersOnly();
        layout.move(MineEvent.LAKESIDE, 8, 8, 420, 240);
        var map = MinimapLayout.DEFAULT.bounds(420,240);
        assertEquals(8, timerBounds(layout, MineEvent.LAKESIDE, 420,240,map).y());
        assertEquals(0, hit(NONE, layout,420,240,map, 1, 1, 12,12));
        assertEquals(MAP, hit(MAP, layout,420,240,map, 1, 1, 12,12));
        assertEquals(0, hit(0, layout,420,240,map, 1, 1, 12,12));
    }

    @Test void edgesStayAnchoredAcrossScaleChangesAndPersistIndependentSettings(@TempDir Path folder) throws Exception {
        var file = folder.resolve("config/exiles-plus/minimap.json");
        var original = MinimapLayout.DEFAULT;
        var moved = original.move(900,800,720,450).togglePins().resize().toggle();
        assertFalse(moved.visible());
        assertFalse(moved.pins());
        assertTrue(moved.compact());
        moved.save(file);
        var loaded = MinimapLayout.load(file);
        assertEquals(moved, loaded);
        for (var map : new MinimapLayout[]{loaded, loaded.resize()}) {
            var b = map.bounds(320,240);
            assertEquals(320, b.right());
            assertEquals(240, b.bottom());
            var nudge = map.move(b.x()-1,b.y()-1,320,240).bounds(320,240);
            assertEquals(319, nudge.right());
            assertEquals(239, nudge.bottom());
            assertEquals(0, map.move(-3,-4,320,240).bounds(320,240).x());
            assertEquals(6, map.resetPosition().bounds(720,450).x());
            assertFalse(map.resetPosition().pins());
        }
        assertEquals(0, loaded.move(10,10,20,20).bounds(20,20).x());
    }

    @Test void damagedSettingsRecoverToSafeDefaults(@TempDir Path folder) throws Exception {
        var file = folder.resolve("minimap.json");
        for (String value : new String[]{"{}", "{", "null", "X".repeat(4097),
                "{\"pins\":true,\"visible\":true,\"compact\":true,\"x\":-1,\"y\":0.2}",
                "{\"pins\":true,\"visible\":true,\"compact\":true,\"x\":\"NaN\",\"y\":0.2}",
                "{\"pins\":true,\"visible\":7,\"compact\":true,\"x\":0.4,\"y\":1.2}"}) {
            Files.writeString(file, value);
            assertEquals(MinimapLayout.DEFAULT, MinimapLayout.load(file));
        }
        assertThrows(IllegalArgumentException.class, () -> new MinimapLayout(true,false,true,0,Double.NaN));
    }

    @Test void bannerUsesOnlyFreeSpaceAroundMapAndTimersAndDoesNotBlockHiddenLabels() {
        var layout = timersOnly();
        var boxes = new MenuLayout.Box[MAP+1];
        for (int w : new int[]{320,380,512,712,960}) for (int h : new int[]{150,180,240,270,340,450}) {
            var map = MinimapLayout.DEFAULT.bounds(w,h);
            boxes[MAP] = MinimapLayout.footprint(map,h);
            for (var event : MineEvent.values()) if (layout.visible(event)) {
                var b = timerBounds(layout, event, w,h,map);
                boxes[event.ordinal()] = new MenuLayout.Box(b.x(),b.y(),b.width(),b.height());
            }
            var banner = HudPlacement.banner(w,h,252,boxes);
            assertNotNull(banner);
            assertTrue(banner.right() <= w && banner.bottom() < h/2);
            assertFalse(overlaps(boxes,banner.x(),banner.y(),banner.w(),banner.h()));
            assertTrue(overlaps(boxes,w-30,10,12,5));
            assertTrue(overlaps(boxes,8,10,12,5));
            assertFalse(overlaps(new MenuLayout.Box[0],8,10,12,5));
        }
    }
}
