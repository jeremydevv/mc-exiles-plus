package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.GuideSession;
import dev.jeremydevv.exilesplus.guide.MenuLayout.Box;
import dev.jeremydevv.exilesplus.poi.CollectibleKind;
import dev.jeremydevv.exilesplus.poi.CollectibleMatch.Spot;
import dev.jeremydevv.exilesplus.poi.Collectibles;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** One persistent marker shared by a single pin and the current stop of a journey. */
final class CollectibleWaypoint {
    enum Direction { LEFT, RIGHT, UP, DOWN }
    record Placement(Box box, Direction direction, int pointer) { }
    private static final int MINT = 0xff80f5ce, GOLD = 0xffffd478, HEIGHT = 29, EDGE = 11;
    private final Matrix4f projection = new Matrix4f();
    private final Vector4f clip = new Vector4f();
    private WikiPoi goal;
    private CollectibleKind filter;
    private Spot anchor, block;
    private long revision;
    private String name, progress, distance;
    private int metres = -1, width, count, total;

    void clear() { goal = null; anchor = null; }

    record Progress(String label, int count, int total) { }

    static Progress progress(Collectibles book, CollectibleKind item, CollectibleKind filter) {
        if (filter == item) {
            int count = book.count(item);
            return new Progress(CollectibleBrowser.shortBiome(item.region) + " · Type " + count + "/" + item.total,
                    count, item.total);
        }
        int count = book.count(item.region);
        return new Progress(item.region.title + "  " + count + "/" + item.region.total, count, item.region.total);
    }

    void tick(Minecraft client, GuideSession session, WikiPoi point) {
        if (point == null || !point.layer().equals("collectible")) {
            clear();
            return;
        }
        var book = session.collectibles();
        var model = session.collectibleAnchor();
        if (goal != point || filter != session.journey().kind() || revision != book.revision()) {
            goal = point;
            filter = session.journey().kind();
            block = new Spot(point.x() + .5, point.y(), point.z() + .5);
            revision = book.revision();
            var status = progress(book, book.entry(point.id()).kind(), filter);
            name = WaypointHud.clip(client.font, point.name(), 143);
            count = status.count;
            total = status.total;
            progress = status.label;
            metres = -1;
        }
        anchor = model != null ? model : block;
        int range = (int) Math.round(Math.sqrt(client.player.distanceToSqr(anchor.x(), anchor.y(), anchor.z())));
        if (range != metres) {
            metres = range;
            distance = metres + " m";
            width = Math.max(client.font.width(name), client.font.width(progress)
                    + 10 + client.font.width(distance)) + 25;
        }
    }

    Spot highlight() { return anchor != null && metres <= 40 ? anchor : null; }

    /** Keep the label away from the hotbar and point along the nearest screen edge when off-camera. */
    static Placement place(int w, int h, int width, float x, float y, float depth, int gap) {
        return place(w, h, width, x, y, depth, gap, false);
    }

    static Placement place(int w, int h, int width, float x, float y, float depth, int gap, boolean combat) {
        float scale = combat ? GuideStyle.COMBAT_SCALE : 1;
        width = (int) Math.ceil(width * scale);
        int height = (int) Math.ceil(HEIGHT * scale);
        int right = w - width - EDGE, bottom = h - 53 - height;
        int cx = w / 2, cy = h / 2;
        if (depth <= .05f || Math.abs(x) > depth && Math.abs(x) >= Math.abs(y)) {
            int top = Math.clamp(EDGE + width >= cx - 10 ? cy - height - 12 : cy - height / 2, EDGE, bottom);
            return new Placement(new Box(x < 0 ? EDGE : right, top, width, height),
                    x < 0 ? Direction.LEFT : Direction.RIGHT, top + height / 2);
        }
        int px = Math.round((1 + x / depth) * .5f * w);
        int py = Math.round((1 - y / depth) * .5f * h);
        int left = Math.clamp(px - width / 2, EDGE, right);
        int pointer = Math.clamp(px, left + 6, left + width - 6);
        boolean above = py < EDGE + height + gap;
        int top = Math.clamp(above ? py + gap : py - gap - height, EDGE, bottom);
        if (left < cx + 10 && left + width > cx - 10 && top < cy + 10 && top + height > cy - 10) {
            // Give the crosshair a clear 21px square. Keep the triangle facing the target.
            top = above ? cy + 11 : cy - height - 11;
        }
        return new Placement(new Box(left, top, width, height), above ? Direction.UP : Direction.DOWN, pointer);
    }

    Box render(Minecraft client, GuiGraphicsExtractor g, boolean combat) {
        if (anchor == null) return null;
        var camera = client.gameRenderer.mainCamera();
        var eye = camera.position();
        camera.getViewRotationProjectionMatrix(projection);
        projection.transform(clip.set((float) (anchor.x() - eye.x), (float) (anchor.y() + .45 - eye.y),
                (float) (anchor.z() - eye.z), 1));
        var placement = place(g.guiWidth(), g.guiHeight(), width, clip.x, clip.y, clip.w,
                metres <= 5 ? 25 : 13, combat);
        var box = placement.box;
        float scale = combat ? GuideStyle.COMBAT_SCALE : 1;
        int origin = placement.direction == Direction.UP || placement.direction == Direction.DOWN ? box.x() : box.y();
        var local = new Placement(new Box(0, 0, width, HEIGHT), placement.direction,
                Math.round((placement.pointer - origin) / scale));
        var pose = g.pose();
        pose.pushMatrix();
        try {
            pose.translate(box.x(), box.y()).scale(scale);
            draw(new MenuArt.Native(client.font, g), local, name, progress, distance, count, total,
                    combat ? GuideStyle.COMBAT_OPACITY : 1);
        } finally {
            pose.popMatrix();
        }
        return box;
    }

    static int fade(int color, float opacity) {
        return (color & 0xffffff) | Math.round((color >>> 24) * opacity) << 24;
    }

    static void draw(MenuArt a, Placement p, String name, String progress, String distance, int count, int total,
                     float opacity) {
        int mint = fade(MINT, opacity), gold = fade(GOLD, opacity);
        var b = p.box;
        int x = b.x(), y = b.y(), right = b.right(), bottom = b.bottom();
        a.fill(x + 1, y + 2, right + 1, bottom + 2, fade(0x6801070b, opacity));
        a.fill(x + 1, y, right - 1, bottom, fade(0xee0e2426, opacity));
        a.fill(x, y + 1, x + 1, bottom - 1, fade(0xee0e2426, opacity));
        a.fill(right - 1, y + 1, right, bottom - 1, fade(0xee0e2426, opacity));
        a.fill(x + 1, y, right - 1, y + 1, fade(0xff467973, opacity));
        a.fill(x + 1, bottom - 2, right - 1, bottom, fade(0xff305352, opacity));
        if (count > 0) a.fill(x + 1, bottom - 2, x + 1 + Math.max(1, (b.w() - 2) * count / total), bottom, mint);
        MenuIcon.GEM.draw(a, x + 10, y + 9, 1, mint);
        a.text(name, x + 19, y + 9, fade(MenuArt.WHITE, opacity));
        a.text(progress, x + 19, y + 20, mint);
        a.right(distance, right - 5, y + 20, gold);
        for (int i = 0; i < 5; i++) {
            int lo = p.pointer - 4 + i, hi = p.pointer + 5 - i;
            int color = i == 0 ? mint : gold;
            switch (p.direction) {
                case UP -> a.fill(lo, y - 3 - i, hi, y - 2 - i, color);
                case DOWN -> a.fill(lo, bottom + 2 + i, hi, bottom + 3 + i, color);
                case LEFT -> a.fill(x - 3 - i, lo, x - 2 - i, hi, color);
                case RIGHT -> a.fill(right + 2 + i, lo, right + 3 + i, hi, color);
            }
        }
    }
}
