package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.guide.MenuLayout.Box;
import java.io.IOException;
import java.util.jar.JarFile;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MenuLayoutTest {
    @Test void playerJarContainsEveryNavigationSprite() throws IOException {
        try (var jar = new JarFile(System.getProperty("exiles.playerJar"))) {
            for (var badge : MenuBadge.values()) {
                var path = "assets/" + badge.sprite.getNamespace() + "/textures/gui/sprites/" + badge.sprite.getPath() + ".png";
                var entry = jar.getJarEntry(path);
                assertNotNull(entry, path);
                try (var stream = jar.getInputStream(entry)) {
                    var sprite = ImageIO.read(stream);
                    assertNotNull(sprite, path);
                    assertEquals(MenuBadge.SIZE, sprite.getWidth());
                    assertEquals(MenuBadge.SIZE, sprite.getHeight());
                }
            }
        }
    }

    @Test void waypointControlsKeepThePreviewAndRangeChoicesInsideShortWindows() {
        for (int height = 160; height <= 240; height++) {
            var layout = MenuLayout.fit(320, height);
            var controls = layout.waypoints(WaypointScreen.RANGES.size());
            assertTrue(controls.markers().right() < controls.range().x());
            assertTrue(controls.range().bottom() < controls.size().y());
            assertTrue(controls.size().bottom() < controls.fade().y());
            assertTrue(controls.fade().bottom() < controls.reset().y());
            assertTrue(controls.size().h() >= 26 && controls.fade().h() >= 26);
            contains(layout.panel(), controls.reset());
            var preview = controls.preview();
            if (height == 160 || height == 180) assertEquals(0, preview.h());
            if (height == 240) assertTrue(preview.h() >= 36);
            if (preview.h() != 0) {
                assertTrue(preview.h() >= 36 && controls.fade().bottom() < preview.y());
                assertTrue(preview.bottom() < controls.reset().y());
            }
            contains(layout.panel(), controls.dropdown());
            assertTrue(controls.dropdown().y() > controls.range().bottom());
            for (int i = 0; i < WaypointScreen.RANGES.size(); i++) {
                var option = controls.option(i);
                contains(controls.dropdown(), option);
                assertTrue(option.h() >= 18);
                if (i > 0) assertEquals(controls.option(i - 1).bottom(), option.y());
            }
        }
    }

    @Test void compactGridsAndDetachedSettingsFitAtEveryGameScale() {
        for (int width : new int[] {320, 353, 390, 427, 512, 720, 960, 1920}) {
            for (int height : new int[] {240, 256, 280, 300, 405, 768, 1080}) {
                var screen = new Box(0, 0, width, height);
                var home = MenuLayout.home(width, height);
                var tweaks = MenuLayout.tweaks(width, height);
                var turbo = MenuLayout.turbo(width, height);
                var navigation = MenuLayout.navigation(width, height);
                var detail = MenuLayout.fit(width, height);
                var generalSettings = MenuLayout.generalSettings(width, height);
                var settings = MenuLayout.settingsPage(width, height);
                for (var layout : new MenuLayout[]{tweaks, MenuLayout.warnings(width, height), turbo, navigation, detail, generalSettings, settings, MenuLayout.chat(width, height)}) {
                    contains(screen, layout.panel());
                    contains(screen, layout.back());
                    contains(layout.panel(), layout.close());
                    contains(layout.panel(), layout.stop(false));
                    contains(layout.panel(), layout.stop(true));
                    assertEquals(layout.panel().x() - layout.gap(), layout.back().right());
                    assertEquals(layout.panel().y(), layout.back().y());
                    assertTrue(layout.close().bottom() <= layout.top());
                    assertTrue(layout.stop(false).right() < layout.close().x());
                    assertEquals(layout.close().right(), layout.stop(true).right());
                    assertTrue(layout.back().right() < layout.stop(true).x());
                }

                var misc = MenuLayout.misc(width, height);
                contains(screen, misc.panel());
                contains(screen, misc.back());
                checkGrid(misc, 2, 3);
                checkGrid(MenuLayout.warnings(width, height), 2, 1);
                checkGrid(tweaks, 1, 2);
                checkGrid(turbo, 1, 3);
                checkGrid(generalSettings, 1, 3);
                var updates = MenuLayout.updates(width, height);
                contains(screen, updates.panel());
                contains(screen, updates.back());
                checkGrid(updates, 1, 3);
                checkGrid(MenuLayout.settingsPage(width, height, 216), 1, 5);
                contains(screen, home.updateAction());
                assertTrue(home.updateAction().y() > home.settings().bottom());
                checkGrid(settings, 1, 3);
                checkGrid(settings, 1, 4);
                assertEquals(settings.tile(2, 1, 4).y(), settings.tile(1, 1, 2).y());
                assertEquals(settings.tile(3, 1, 4).bottom(), settings.tile(1, 1, 2).bottom());
                checkGrid(home, 2, 2);
                checkGrid(navigation, 2, 3);
                contains(navigation.panel(), navigation.tile(2, 1, 3));
                var chat = MenuLayout.chat(width, height);
                contains(screen, chat.panel());
                checkGrid(chat, 2, 5);
                assertTrue(chat.tile(9, 2, 5).h() >= 30);
                assertTrue(home.tile(0, 2, 2).h() <= 44);
                assertTrue(navigation.tile(0, 2, 3).h() <= 40);
                contains(screen, home.settings());
                assertTrue(home.settings().y() > home.panel().bottom());
                assertEquals(home.panel().right(), home.settings().right());

                assertEquals(detail.panel().x() + detail.gap(), detail.previousPage().x());
                assertEquals(detail.close().right(), detail.nextPage().right());
                assertEquals(detail.previousPage().y(), detail.nextPage().y());
                assertTrue(detail.previousPage().y() > detail.listBottom());
                assertTrue(detail.capacity() >= 4);
                for (int i = 0; i < detail.capacity(); i++) {
                    var row = detail.row(i);
                    assertTrue(row.y() >= detail.listTop() && row.bottom() <= detail.listBottom() && row.h() >= 20);
                }
            }
        }
    }

    private static void checkGrid(MenuLayout layout, int columns, int rows) {
        int top = layout.top() + layout.gap();
        int bottom = layout.bottom() - layout.gap();
        Box previous = null;
        for (int i = 0; i < columns * rows; i++) {
            var tile = layout.tile(i, columns, rows);
            contains(layout.panel(), tile);
            assertTrue(tile.y() >= top && tile.bottom() <= bottom);
            assertTrue(tile.w() >= 72 && tile.h() >= 26);
            if (i % columns == 0) {
                assertEquals(layout.panel().x() + layout.gap(), tile.x());
                if (previous != null) assertEquals(previous.bottom() + layout.gap(), tile.y());
            } else {
                assertEquals(previous.right() + layout.gap(), tile.x());
                assertEquals(previous.y(), tile.y());
            }
            previous = tile;
        }
        assertEquals(bottom, previous.bottom());
    }

    private static void contains(Box outer, Box inner) {
        assertTrue(outer.x() <= inner.x() && outer.right() >= inner.right());
        assertTrue(outer.y() <= inner.y() && outer.bottom() >= inner.bottom());
    }
}
