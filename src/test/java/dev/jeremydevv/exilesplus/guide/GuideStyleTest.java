package dev.jeremydevv.exilesplus.guide;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class GuideStyleTest {
    @Test void combatScalesExistingAppearanceForSelectedAndOrdinaryMarkers() {
        var style = new GuideStyle(150, 75, true);
        for (boolean selected : new boolean[]{false, true}) {
            for (double metres : new double[]{10, 12.5, 15, 150}) {
                float scale = style.scale(metres, selected);
                int alpha = style.alpha(metres, selected);
                assertEquals(scale, style.scale(metres, selected, false));
                assertEquals(scale * .70f, style.scale(metres, selected, true));
                assertEquals(alpha, GuideStyle.opacity(alpha, false));
                assertEquals(Math.round(alpha * .40f), GuideStyle.opacity(alpha, true));
            }
        }
    }

    @Test void nearFadeAndDistantControlsAreIndependent() {
        for (double percent : new double[]{100.0 / 3, 50, 100, 150, 300}) {
            GuideStyle s = new GuideStyle(percent, percent, true);
            assertEquals(1f, s.scale(15, false));
            assertEquals(0, s.alpha(10, false));
            assertEquals(128, s.alpha(12.5, false));
            assertEquals(255, s.alpha(15, false));
            assertEquals(.56 * percent / 100, s.scale(150, false), .0001);
            assertEquals(Math.round(255 * (1 - .25 * percent / 100)), s.alpha(150, false));
            assertTrue(s.alpha(150, true) > s.alpha(150, false));
        }
        assertThrows(IllegalArgumentException.class, () -> new GuideStyle(301, 50, true));
        assertThrows(IllegalArgumentException.class, () -> new GuideStyle(100, 33, false));
    }

    @Test void signedAdjustmentsHaveANeutralMidpointAndReversibleEndpoints() {
        assertEquals(100.0 / 3, GuideStyle.strengthAt(-200));
        assertEquals(100, GuideStyle.strengthAt(0));
        assertEquals(300, GuideStyle.strengthAt(200));
        for (int adjustment = -200; adjustment <= 200; adjustment++) {
            assertEquals(adjustment, GuideStyle.adjustmentFor(GuideStyle.strengthAt(adjustment)));
            assertEquals(10000, GuideStyle.strengthAt(adjustment) * GuideStyle.strengthAt(-adjustment), .0001);
        }
    }

    @Test void oldAppearanceFileKeepsItsExactMarkerStyle(@TempDir Path directory) throws Exception {
        var file = directory.resolve("config/exiles-plus/appearance.json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{\"size\":66,\"fade\":123,\"leadArrow\":false}");
        var prefs = new StylePreferences(directory);
        prefs.sync();
        assertEquals(new GuideStyle(66, 123, false), prefs.get());
        prefs.change(prefs.get().withSize(GuideStyle.strengthAt(-200)).withFade(GuideStyle.strengthAt(200)));
        prefs.sync();
        var reopened = new StylePreferences(directory);
        reopened.sync();
        assertEquals(prefs.get(), reopened.get());
    }

    @Test void turboGradientRunsInwardFromBothSides() {
        for (int width : new int[]{320, 430, 1920}) {
            int edge = TurboHud.edgeWidth(width);
            assertTrue(edge > 0 && edge * 2 < width);
            var pose = new org.joml.Matrix3x2f();
            TurboHud.rotate(pose, width);
            var point = new org.joml.Vector2f();
            assertEquals(width, pose.transformPosition(0, 0, point).x, .001f);
            assertEquals(width - edge, pose.transformPosition(240, edge, point).x, .001f);
            assertEquals(240, point.y, .001f);
            assertEquals(edge, pose.transformPosition(240, width - edge, point).x, .001f);
            assertEquals(0, pose.transformPosition(0, width, point).x, .001f);
        }
    }

    @Test void turboSettingMigratesIndependentlyOfAttackWarning(@TempDir Path directory) throws Exception {
        var file = directory.resolve("config/exiles-plus/appearance.json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{\"size\":100,\"fade\":100,\"leadArrow\":true,\"attackWarning\":false}");
        var prefs = new StylePreferences(directory);
        prefs.sync();
        assertTrue(prefs.get().turboWarning());
        assertFalse(prefs.get().attackWarning());
        assertFalse(prefs.get().permanentTurboDismiss());
        prefs.change(prefs.get().toggleTurboDismiss().toggleTurboWarning().withFade(90).toggleArrow().toggleAttackWarning());
        prefs.sync();
        var reopened = new StylePreferences(directory);
        reopened.sync();
        assertFalse(reopened.get().turboWarning());
        assertTrue(reopened.get().permanentTurboDismiss());
        assertTrue(reopened.get().attackWarning());
        assertEquals(prefs.get(), reopened.get());
        Files.writeString(file, Files.readString(file).replace("\"turboWarning\":false", "\"turboWarning\":0"));
        reopened.sync();
        assertTrue(reopened.problem());
        assertEquals(prefs.get(), reopened.get());
    }

    @Test void turboThresholdPersistsAndRejectsInvalidValues(@TempDir Path directory) throws Exception {
        var prefs = new StylePreferences(directory);
        prefs.sync();
        assertEquals(98, prefs.get().turboThreshold());
        prefs.change(prefs.get().withTurboThreshold(42).toggleArrow().toggleTurboDismiss().withFade(90));
        prefs.sync();
        var reopened = new StylePreferences(directory);
        reopened.sync();
        assertEquals(42, reopened.get().turboThreshold());
        var file = directory.resolve("config/exiles-plus/appearance.json");
        String valid = Files.readString(file);
        for (String invalid : new String[]{"0", "101", "99.5", "\"50\"", "null"}) {
            Files.writeString(file, valid.replace("\"turboThreshold\":42", "\"turboThreshold\":" + invalid));
            reopened.sync();
            assertTrue(reopened.problem());
            assertEquals(42, reopened.get().turboThreshold());
        }
    }

    @Test void preferencesRoundTripAndKeepLastGoodSnapshot(@TempDir Path directory) throws Exception {
        var prefs = new StylePreferences(directory);
        var custom = new GuideStyle(66, 123, false);
        prefs.change(custom);
        prefs.sync();
        var next = new StylePreferences(directory);
        next.sync();
        assertEquals(custom, next.get());
        var file = directory.resolve("config/exiles-plus/appearance.json");
        String valid = Files.readString(file);
        Files.writeString(file, "{");
        next.sync();
        assertTrue(next.problem());
        assertEquals(custom, next.get());
        Files.writeString(file, valid);
        next.sync();
        assertFalse(next.problem());
    }
}
