package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.navigation.WalkingGuide.Status;
import dev.jeremydevv.exilesplus.poi.GuideSettings;
import dev.jeremydevv.exilesplus.poi.PoiCatalog;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import static dev.jeremydevv.exilesplus.guide.MarkerSet.fade;

/** Measure and sort on ticks. Per frame we only project the shortlist and lay out visible labels. */
final class WaypointHud {
    private record Label(WikiPoi point, PoiIcon icon, String name, String range,
                         int rangeOffset, int width, boolean selected) { }
    private static final int MAX_LABELS = 7;
    private static final int GOLD = 0xffffd66a;
    private final int[] left = new int[MAX_LABELS], top = new int[MAX_LABELS], right = new int[MAX_LABELS],
            bottom = new int[MAX_LABELS];
    private final Matrix4f matrix = new Matrix4f();
    private final Vector4f clip = new Vector4f();
    private List<Label> labels = List.of();
    private GuideSettings lastSettings;
    private GuideStyle style = GuideStyle.DEFAULT;
    private PoiCatalog lastCatalog;
    private WikiPoi lastGoal;
    private Status lastStatus;
    private String banner;
    private int bannerWidth, fittedWidth;
    private String fitted, compactBanner;
    private int ticks;
    private int size;
    private WikiPoi aimed;
    private final PoiTooltip tooltip = new PoiTooltip();
    private double lastX, lastY, lastZ;

    void clear() {
        lastGoal = null;
        lastCatalog = null;
        banner = null;
        labels = List.of();
        tooltip.clear();
    }

    boolean refreshDue(PoiCatalog catalog, GuideSettings settings, WikiPoi goal, Status status,
                       double x, double y, double z) {
        boolean changed = settings != lastSettings || lastCatalog != catalog || lastGoal != goal || status != lastStatus;
        if (!changed && (++ticks % 4 != 0 || (x == lastX && y == lastY && z == lastZ && ticks % 60 != 0))) return false;
        lastX = x;
        lastY = y;
        lastZ = z;
        lastSettings = settings;
        lastCatalog = catalog;
        lastGoal = goal;
        lastStatus = status;
        return true;
    }

    void tick(Minecraft client, PoiCatalog catalog, GuideSettings settings, WikiPoi goal, Status status, GuideStyle appearance) {
        style = appearance;
        var player = client.player;
        double x = player.getX(), y = player.getY(), z = player.getZ();
        if (!refreshDue(catalog, settings, goal, status, x, y, z)) return;
        var font = client.font;
        labels = MarkerSet.nearby(catalog, settings, goal, x, y, z).stream().map(marker -> {
            var point = marker.point();
            String name = clip(font, PoiNames.display(point), point.layer().equals("npc") ? 152 : 106);
            String range = marker.metres() + " m";
            int offset = font.width(name) + 21;
            return new Label(point, PoiIcon.forKey(point.icon()), name, range,
                    offset, offset + font.width(range) + 5, marker.selected());
        }).toList();
        banner = null;
        if (goal != null && !goal.layer().equals("collectible") && (settings.trail() || settings.markers())) {
            int metres = (int) Math.round(Math.sqrt(goal.distanceSquared(x, y, z)));
            String info = Component.translatable("exiles_plus.route." + status.name().toLowerCase(Locale.ROOT)).getString();
            banner = clip(font, PoiNames.display(goal), 152) + "  " + metres + " m  ·  " + info;
            bannerWidth = font.width(banner) + 12;
            compactBanner = metres + " m · " + info;
            fittedWidth = -1;
        }
    }

    static String clip(Font font, String text, int width) {
        if (font.width(text) <= width) return text;
        return font.plainSubstrByWidth(text, Math.max(1, width - font.width("..."))) + "...";
    }

    int count() { return size; }
    WikiPoi aimed() { return aimed; }

    void render(Minecraft client, GuiGraphicsExtractor g, MenuLayout.Box reserved, MenuLayout.Box[] obstacles, boolean combat) {
        size = 0;
        aimed = null;
        if (labels.isEmpty() && banner == null || client.player == null) return;
        int w = g.guiWidth(), h = g.guiHeight();
        var font = client.font;
        var player = client.player;
        double px = player.getX(), py = player.getY(), pz = player.getZ();
        float hudScale = combat ? GuideStyle.COMBAT_SCALE : 1f;
        int scaledWidth = (int) Math.ceil(bannerWidth * hudScale);
        var box = banner == null ? null : HudPlacement.banner(w, h, scaledWidth, obstacles,
                (int) Math.ceil(16 * hudScale));
        if (box != null) {
            int bannerX = box.x(), bannerY = box.y();
            int available = (int) (box.w() / hudScale);
            if (fittedWidth != available) {
                fittedWidth = available;
                fitted = fittedWidth >= bannerWidth ? banner : clip(font, compactBanner, fittedWidth - 12);
            }
            int alpha = GuideStyle.opacity(MarkerSet.opacity(lastGoal.distanceSquared(px, py, pz)), combat);
            if (alpha >= 5) {
                g.fill(bannerX, bannerY, box.right(), box.bottom(), fade(0xe0181b20, alpha));
                g.fill(bannerX, bannerY, bannerX + Math.round(2 * hudScale), box.bottom(), fade(GOLD, alpha));
                if (combat) {
                    var pose = g.pose();
                    pose.pushMatrix();
                    try {
                        pose.translate(bannerX, bannerY).scale(hudScale);
                        g.text(font, fitted, 7, 4, fade(GOLD, alpha), false);
                    } finally {
                        pose.popMatrix();
                    }
                } else {
                    g.text(font, fitted, bannerX + 7, bannerY + 4, fade(GOLD, alpha), false);
                }
            }
        }
        if (labels.isEmpty()) return;
        var camera = client.gameRenderer.mainCamera();
        camera.getViewRotationProjectionMatrix(matrix);
        var eye = camera.position();
        for (int i = 0; i < labels.size() && size < MAX_LABELS; i++) {
            Label label = labels.get(i);
            WikiPoi p = label.point;
            double squared = p.distanceSquared(px, py, pz);
            if (!MarkerSet.withinLimit(squared)) continue;
            double distance = Math.sqrt(squared);
            int alpha = GuideStyle.opacity(style.alpha(distance, label.selected), combat);
            if (alpha < 5) continue;
            matrix.transform(clip.set((float) (p.x() - eye.x), (float) (p.y() + 2.3 - eye.y),
                    (float) (p.z() - eye.z), 1f));
            if (clip.w <= .05f || Math.abs(clip.x) > clip.w || Math.abs(clip.y) > clip.w) {
                if (label.selected) {
                    boolean west = clip.x < 0;
                    var pose = g.pose();
                    pose.pushMatrix();
                    try {
                        pose.translate(west ? 6 : w - 6 - 12 * hudScale, h / 2 - 4 * hudScale).scale(hudScale);
                        g.text(font, west ? "<<" : ">>", 0, 0, fade(GOLD, alpha));
                    } finally {
                        pose.popMatrix();
                    }
                }
                continue;
            }
            // Follow the projected world anchor even when the crosshair passes through a marker.
            // Only the final coordinates are rounded. Neither axis is pinned to a screen position.
            float scale = style.scale(distance, label.selected, combat);
            int width = Math.round(label.width * scale);
            int height = Math.round(15 * scale);
            int x = Math.round((1 + clip.x / clip.w) * .5f * w - width * .5f);
            int y = Math.round((1 - clip.y / clip.w) * .5f * h - 16 * scale);
            if (y < 3 || y > h - 60 || overlaps(x, y, width, height)) continue;
            if (reserved != null && x < reserved.right() + 8 && x + width > reserved.x() - 8
                    && y < reserved.bottom() + 8 && y + height > reserved.y() - 8) continue;
            if (HudPlacement.overlaps(obstacles, x, y, width, height)) continue;
            if (box != null && x < box.right() && x + width > box.x()
                    && y < box.bottom() && y + height > box.y()) continue;
            left[size] = x;
            right[size] = x + width;
            bottom[size] = y + height;
            top[size++] = y;
            boolean hovered = !combat && alpha >= 50 && w / 2 >= x && w / 2 < x + width && h / 2 >= y && h / 2 < y + height;
            if (hovered) aimed = p;
            var pose = g.pose();
            pose.pushMatrix();
            try {
                pose.translate(x, y).scale(scale);
                g.fill(0, 0, label.width, 14, fade(label.selected ? 0xf2312715 : 0xd0151921, alpha));
                if (hovered || label.selected) g.fill(0, 14, label.width, 15, fade(hovered ? 0xffffffff : GOLD, alpha));
                label.icon.draw(g, font, p.icon(), 4, 3, alpha);
                g.text(font, label.name, 15, 3, fade(label.selected ? GOLD : 0xfff9fafc, alpha), false);
                g.text(font, label.range, label.rangeOffset, 3, fade(0xffc1cedc, alpha), false);
            } finally {
                pose.popMatrix();
            }
        }
        if (combat) {
            tooltip.clear();
            return;
        }
        boolean stop = GuideActions.isSelected(lastGoal, aimed);
        if (aimed != null) drawPathHint(g, font, w / 2, h / 2, stop);
        tooltip.show(g, client, aimed, w / 2, h / 2, stop, true, true, "");
    }

    private static void drawPathHint(GuiGraphicsExtractor g, Font font, int cx, int cy, boolean active) {
        String label = active ? "Stop path" : "Path";
        int span = font.width(label) + 24;
        int x = cx - span / 2, y = cy - 38;
        g.fill(x + 1, y, x + span - 1, y + 18, 0xe4161920);
        g.fill(x, y + 1, x + 1, y + 17, 0xe4161920);
        g.fill(x + span - 1, y + 1, x + span, y + 17, 0xe4161920);
        g.text(font, label, x + 18, y + 5, 0xfff8f7f3, false);
        drawMouse(g, x + 5, y + 3);
    }

    // Nine by twelve mouse with the relevant control highlighted.
    static void drawMouse(GuiGraphicsExtractor g, int mx, int my) {
        drawMouse(g, mx, my, false);
    }

    static void drawMouse(GuiGraphicsExtractor g, int mx, int my, boolean right) {
        int light = 0xffe9edf0, dark = 0xff252832;
        g.fill(mx + 2, my, mx + 7, my + 12, light);
        g.fill(mx + 1, my + 1, mx + 8, my + 11, light);
        g.fill(mx, my + 2, mx + 9, my + 10, light);
        g.fill(mx + 1, my + 6, mx + 8, my + 9, dark);
        g.fill(mx + 2, my + 9, mx + 7, my + 11, dark);
        g.fill(mx + 3, my, mx + 6, my + 6, dark);
        if (right) {
            g.fill(mx + 1, my + 2, mx + 4, my + 5, dark);
            g.fill(mx + 2, my + 1, mx + 4, my + 2, dark);
            g.fill(mx + 5, my + 1, mx + 7, my + 5, GOLD);
            g.fill(mx + 7, my + 2, mx + 8, my + 5, GOLD);
            g.fill(mx + 5, my + 5, mx + 8, my + 6, dark);
            return;
        }
        g.fill(mx + 3, my + 1, mx + 6, my + 5, GOLD);
        g.fill(mx + 4, my + 1, mx + 5, my + 3, 0xfffff4b8);
    }

    private boolean overlaps(int x, int y, int width, int height) {
        for (int i = 0; i < size; i++) {
            if (y < bottom[i] + 3 && y + height + 3 > top[i]
                    && x < right[i] + 3 && x + width + 3 > left[i]) return true;
        }
        return false;
    }
}
