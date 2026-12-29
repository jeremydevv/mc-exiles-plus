package dev.jeremydevv.exilesplus.guide;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.joml.Matrix3x2f;

final class TurboHud {
    private static final int PURPLE = 0xa14bff;

    private TurboHud() {}

    static void draw(GuiGraphicsExtractor g, Font font, TurboCharge charge, long nowMs, boolean permanentDismiss) {
        float strength = charge.strength(nowMs);
        if (!(strength > 0)) return;
        int width = g.guiWidth(), height = g.guiHeight();
        int edge = edgeWidth(width);
        int color = Math.round(176 * Math.min(1f, strength)) << 24 | PURPLE;
        var pose = g.pose();
        pose.pushMatrix();
        try {
            rotate(pose, width);
            g.fillGradient(0, 0, height, edge, color, PURPLE);
            g.fillGradient(0, width - edge, height, width, PURPLE, color);
        } finally {
            pose.popMatrix();
        }

        String title = "Turbo imminent";
        String percentage = charge.percentage();
        int titleWidth = font.width(title);
        int warningWidth = titleWidth + 7 + font.width(percentage);
        String action = permanentDismiss ? "Shift + right-click to turn off" : "Dismiss";
        if (permanentDismiss && warningWidth + 38 + font.width(action) > width) action = "Shift + RMB";
        int labelWidth = warningWidth + 26 + font.width(action);
        int x = (width - labelWidth) / 2;
        int y = height / 2 + 28;
        g.fill(x - 6, y - 4, x + labelWidth + 6, y + 13, 0xdc211631);
        g.text(font, title, x, y, 0xfff8f4ff, false);
        g.text(font, percentage, x + titleWidth + 7, y, 0xffd1a0ff, false);
        int divider = x + warningWidth + 6;
        g.fill(divider, y - 1, divider + 1, y + 10, 0xff69547c);
        WaypointHud.drawMouse(g, divider + 6, y - 2, true);
        g.text(font, action, divider + 20, y, 0xffd9cee7, false);
        charge.shown();
    }

    static int edgeWidth(int width) {
        return Math.round(width * .14f);
    }

    // Minecraft gradients run vertically. Turn (u, v) into (width - v, u).
    static void rotate(Matrix3x2f pose, int width) {
        pose.translate(width, 0).rotate((float) (Math.PI / 2));
    }
}
