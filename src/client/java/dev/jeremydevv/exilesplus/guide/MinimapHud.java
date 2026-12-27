package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.browser.MapInset;
import dev.jeremydevv.exilesplus.guide.MenuLayout.Box;
import dev.jeremydevv.exilesplus.navigation.TrailLine;
import java.io.IOException;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** One HUD and one layout, shared by the normal overlay and the draggable timer editor. */
final class MinimapHud {
    private static final MapInset MAP = new MapInset();
    private static final MinimapHint HINT = new MinimapHint();
    private static MinimapLayout settings;
    private static MinimapLayout saved;
    private static Box last, footprint;
    private static int width, height;
    private static Path file;

    private MinimapHud() { }

    static MinimapLayout settings() {
        if (settings == null) {
            file = Minecraft.getInstance().gameDirectory.toPath().resolve("config/exiles-plus/minimap.json");
            settings = saved = MinimapLayout.load(file);
        }
        return settings;
    }

    static void change(MinimapLayout next) {
        settings = next;
        last = null;
    }

    static boolean save() {
        if (settings == null || settings.equals(saved)) return true;
        try {
            settings.save(file);
            saved = settings;
            return true;
        } catch (IOException failure) {
            return false;
        }
    }

    static Box bounds(int w, int h) {
        if (last == null || width != w || height != h) {
            width = w;
            height = h;
            last = settings().bounds(w, h);
            footprint = MinimapLayout.footprint(last, h);
        }
        return last;
    }

    static Box render(GuiGraphicsExtractor g, GuideSession session, TrailLine route, float progress) {
        if (!settings().visible()) return null;
        draw(g, session, route, false, progress);
        return footprint;
    }

    static void draw(GuiGraphicsExtractor g, GuideSession session, TrailLine route, boolean selected, float progress) {
        if (!settings().visible()) return;
        var b = bounds(g.guiWidth(), g.guiHeight());
        MAP.draw(g, session, route, b.x(), b.y(), b.w(), settings.pins(), selected);
        HINT.draw(g, b, footprint, progress);
    }
}
