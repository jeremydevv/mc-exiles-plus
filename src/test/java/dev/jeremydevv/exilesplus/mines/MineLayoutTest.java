package dev.jeremydevv.exilesplus.mines;

import dev.jeremydevv.exilesplus.counters.CounterKind;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class MineLayoutTest {
    @Test void pickaxeVisibilityAndPositionSurviveReloadAndResize(@TempDir Path game) {
        var layout = MineLayout.load(game);
        assertTrue(layout.pickaxeVisible());
        layout.setPickaxeVisible(false);
        layout.movePickaxe(720, 480, 720, 480, 1);
        assertTrue(layout.save());
        var restored = MineLayout.load(game);
        assertFalse(restored.pickaxeVisible());
        assertEquals(new MineLayout.Bounds(250, 97, 150, 143), restored.pickaxeBounds(400, 240, 8));
        restored.resetPickaxePosition();
        assertEquals(new MineLayout().pickaxeBounds(400, 240, 8), restored.pickaxeBounds(400, 240, 8));
    }

    @Test void combatPositionSurvivesReloadAndResizingUntilReset(@TempDir Path game) {
        var layout = MineLayout.load(game);
        layout.moveCombat(720, 480, 720, 480);
        assertTrue(layout.save());
        var restored = MineLayout.load(game);
        assertEquals(new MineLayout.Bounds(316, 224, 84, 16), restored.combatBounds(400, 240));
        restored.resetCombatPosition();
        assertEquals(new MineLayout().combatBounds(400, 240), restored.combatBounds(400, 240));
    }

    private final MineEvent event = MineEvent.values()[0];

    @Test
    void defaultsWrapIntoColumnsOnShortScreens() {
        checkDefaults(150, 54);
        checkDefaults(180, 60);
    }

    private void checkDefaults(int height, int reserve) {
        MineLayout layout = new MineLayout();
        assertEquals(8, java.util.Arrays.stream(MineEvent.values()).filter(layout::visible).count());
        for (MineEvent current : MineEvent.values()) {
            if (!layout.visible(current)) continue;
            var bounds = layout.bounds(current, 320, height);
            assertFalse(bounds.contains(160, height / 2));
            assertTrue(bounds.x() >= 0 && bounds.x() + bounds.width() <= 320);
            assertTrue(bounds.y() >= 0 && bounds.y() + bounds.height() <= height - reserve);
            for (MineEvent other : MineEvent.values()) {
                if (other == current || !layout.visible(other)) continue;
                var next = layout.bounds(other, 320, height);
                assertTrue(Math.abs(bounds.x() - next.x()) >= bounds.width()
                        || Math.abs(bounds.y() - next.y()) >= bounds.height());
            }
        }
    }

    @Test
    void customPositionsScaleAndClamp() {
        MineLayout layout = new MineLayout();
        layout.move(event, 132, 88, 400, 200);
        assertEquals(new MineLayout.Bounds(332, 188, 136, 24), layout.bounds(event, 800, 400));
        layout.move(event, -20, 800, 400, 200);
        layout.setCompact(event, true);
        assertEquals(new MineLayout.Bounds(0, 86, 126, 14), layout.bounds(event, 200, 100));
        assertEquals(new MineLayout.Bounds(0, 0, 50, 10), layout.bounds(event, 50, 10));
        layout.resetPosition(event);
        var compactDefault = new MineLayout();
        compactDefault.setCompact(event, true);
        assertEquals(compactDefault.bounds(event, 400, 200), layout.bounds(event, 400, 200));
    }

    @Test
    void preferencesSurviveReloadAndReset(@TempDir Path game) {
        MineLayout layout = MineLayout.load(game);
        assertFalse(layout.visible(MineEvent.ECHO));
        layout.setVisible(MineEvent.ECHO, true);
        layout.setEnabled(false);
        layout.setVisible(event, false);
        layout.setCompact(event, true);
        layout.move(event, 17, 55, 400, 200);
        assertTrue(layout.save());
        MineLayout restored = MineLayout.load(game);
        assertTrue(restored.visible(MineEvent.ECHO));
        assertFalse(restored.enabled());
        assertFalse(restored.visible(event));
        assertTrue(restored.compact(event));
        assertEquals(layout.bounds(event, 400, 200), restored.bounds(event, 400, 200));
        restored.reset();
        assertTrue(restored.save());
        MineLayout defaults = MineLayout.load(game);
        assertTrue(defaults.enabled());
        assertTrue(defaults.visible(event));
        assertFalse(defaults.compact(event));
        assertEquals(new MineLayout().bounds(event, 400, 200), defaults.bounds(event, 400, 200));
    }

    @Test
    void countersRetainIndependentVisibilityAndAnchors(@TempDir Path game) {
        var layout = MineLayout.load(game);
        layout.setVisible(CounterKind.MAP, false);
        layout.move(CounterKind.CONTRACT, 400, 200, 400, 200, 1);
        assertTrue(layout.save());
        var restored = MineLayout.load(game);
        assertFalse(restored.visible(CounterKind.MAP));
        assertTrue(restored.visible(CounterKind.CONTRACT));
        var anchored = restored.counterBounds(CounterKind.CONTRACT, 800, 400, 3, 6, 6);
        assertEquals(new MineLayout.Bounds(610, 344, 190, 56), anchored);
        restored.resetPosition(CounterKind.CONTRACT);
        assertEquals(new MineLayout.Bounds(6, 6, 190, 56),
                restored.counterBounds(CounterKind.CONTRACT, 800, 400, 3, 6, 6));
        restored.reset();
        assertTrue(restored.visible(CounterKind.MAP));
    }

    @Test
    void malformedCoordinatesLeaveOtherPreferencesIntact(@TempDir Path game) throws Exception {
        Path file = game.resolve("config/exiles-plus/mines.properties");
        Files.createDirectories(file.getParent());
        Files.writeString(file, event.name() + ".x=NaN\n" + event.name() + ".y=0.5\nenabled=false");
        MineLayout layout = MineLayout.load(game);
        assertFalse(layout.enabled());
        assertEquals(new MineLayout().bounds(event, 400, 200), layout.bounds(event, 400, 200));
    }
}
