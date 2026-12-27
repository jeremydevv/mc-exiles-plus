package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.guide.MenuLayout.Box;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.locale.Language;
import static dev.jeremydevv.exilesplus.guide.MenuArt.*;

/** Small plate outside the terrain. Key names and measurements are cached across frames. */
final class MinimapHint {
    private static final int PLATE = 0xe5141d20, KEY = 0xff334147, RIM = 0xff788888;
    private String keyName, label;
    private Language language;
    private int side, capWidth, holdWidth, width;
    private float scale;

    void draw(GuiGraphicsExtractor g, Box map, Box footprint, float progress) {
        var binding = MinimapKey.binding();
        if (binding == null || binding.isUnbound() || footprint.h() == map.h()) return;
        var font = Minecraft.getInstance().font;
        if (side != map.w() || !binding.saveString().equals(keyName) || language != Language.getInstance()) {
            keyName = binding.saveString();
            language = Language.getInstance();
            side = map.w();
            measure(font, binding.getTranslatedKeyMessage().getString());
        }
        int x = map.cx() - Math.round(width * scale / 2);
        int y = footprint.y() < map.y() ? footprint.y() : map.bottom() + 2;
        var pose = g.pose();
        pose.pushMatrix();
        try {
            pose.translate(x, y).scale(scale);
            g.fill(0, 0, width, 15, PLATE);
            if (holdWidth > 0) g.text(font, "Hold", 3, 3, SILVER, false);
            int cap = 2 + holdWidth;
            g.fill(cap, 1, cap+capWidth, 13, progress >= 0 ? GOLD : RIM);
            g.fill(cap+1, 2, cap+capWidth-1, 11, KEY);
            g.text(font, label, cap+3, 3, GOLD, false);
            if (width > holdWidth + capWidth + 4) {
                int u = cap+capWidth+3;
                for (int i=0; i<4; i++) {
                    int dx = u+(i%2)*4, dy = 4+(i/2)*4;
                    g.fill(dx, dy+i/2*2, dx+3, dy+i/2*2+1, SILVER);
                    g.fill(dx+i%2*2, dy, dx+i%2*2+1, dy+3, SILVER);
                }
            }
            if (progress >= 0) {
                g.fill(0, 13, width, 15, KEY);
                g.fill(0, 13, Math.max(2, Math.round(width*progress)), 15, GOLD);
            }
        } finally {
            pose.popMatrix();
        }
    }

    private void measure(Font font, String translated) {
        // Preserve the whole key on compact layouts, dropping the decorative corners first.
        holdWidth = font.width("Hold")+4;
        int space = side*2;
        label = font.plainSubstrByWidth(translated, space-10);
        capWidth = Math.max(11, font.width(label)+6);
        if (capWidth + 4 + holdWidth > space) holdWidth = 0;
        width = capWidth + 4 + holdWidth;
        if (width+10 <= space) width += 10;
        scale = Math.min(2f/3f, (float)side / width);
    }
}
