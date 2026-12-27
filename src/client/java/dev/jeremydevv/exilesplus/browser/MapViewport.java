package dev.jeremydevv.exilesplus.browser;

import java.util.List;
import dev.jeremydevv.exilesplus.browser.MapLimits.Region;

/** One transform for terrain, pins, cursor picking and route animation. */
final class MapViewport {
    private final int width, height;
    private List<Region> regions;
    private Region lastInset;
    private double x, z, scale, min, max;

    MapViewport(int width, int height) {
        this.width = width;
        this.height = height;
        bounds(List.of(new Region(-1110, -660, 1310, 1580)));
        reset();
    }

    void bounds(List<Region> valid) {
        if (valid.isEmpty()) throw new IllegalArgumentException("Empty survey");
        regions = valid;
        lastInset = null;
        min = Double.POSITIVE_INFINITY;
        for (var r : valid) min = Math.min(min, r.cover(width, height));
        max = Math.max(min, 6);
        center(x, z, scale);
    }

    void reset() { center(0, 260, min); }
    void local(double x, double z) { focus(x, z, Math.max(min * 1.8, width / 1050.0)); }

    // A direct hold opens on the player at a useful local scale, with the full map controls.
    void nearby(double x, double z) {
        focus(x, z, Math.max(min, Math.max(width, height) / 320.0));
    }

    // If a narrow spur is too small at the requested scale, zoom in just enough
    // to keep the player or search result on screen with room for its badge.
    void follow(double cx, double cz, double zoom) {
        double rx = (width * .5 + 1) / zoom, rz = (height * .5 + 1) / zoom;
        if (lastInset == null || cx - rx < lastInset.left() || cx + rx > lastInset.right()
                || cz - rz < lastInset.top() || cz + rz > lastInset.bottom()) {
            lastInset = null;
            for (int i = 0; i < regions.size(); i++) {
                var r = regions.get(i);
                if (cx - rx >= r.left() && cx + rx <= r.right() && cz - rz >= r.top() && cz + rz <= r.bottom()) {
                    lastInset = r;
                    break;
                }
            }
            if (lastInset == null) { focus(cx, cz, zoom, 10); return; }
        }
        x = cx;
        z = cz;
        scale = zoom;
    }

    void focus(double cx, double cz, double zoom) { focus(cx, cz, zoom, 25); }

    private void focus(double cx, double cz, double zoom, int inset) {
        double cost = Double.POSITIVE_INFINITY;
        for (var r : regions) {
            double margin = Math.min(Math.min(cx - r.left(), r.right() - cx),
                    Math.min(cz - r.top(), r.bottom() - cz));
            if (margin <= 0) continue;
            double k = Math.max(r.cover(width, height), Math.min(max, Math.max(zoom, inset / margin)));
            double halfX = (width * .5 + .95) / k, halfZ = (height * .5 + .95) / k;
            double px = Math.clamp(cx, r.left() + halfX, r.right() - halfX);
            double pz = Math.clamp(cz, r.top() + halfZ, r.bottom() - halfZ);
            double score = Math.hypot(px - cx, pz - cz) * k + Math.max(0, k / zoom - 1) * width * .5;
            if (score >= cost) continue;
            cost = score;
            x = px;
            z = pz;
            scale = k;
        }
        if (!Double.isFinite(cost)) center(cx, cz, zoom);
    }

    void center(double cx, double cz, double zoom) {
        scale = Math.clamp(zoom, min, max);
        double halfX = (width * .5 + .95) / scale, halfZ = (height * .5 + .95) / scale;
        double best = Double.POSITIVE_INFINITY;
        for (int i = 0; i < regions.size(); i++) {
            Region r = regions.get(i);
            if (r.right() - r.left() < halfX * 2 || r.bottom() - r.top() < halfZ * 2) continue;
            double px = Math.clamp(cx, r.left() + halfX, r.right() - halfX);
            double pz = Math.clamp(cz, r.top() + halfZ, r.bottom() - halfZ);
            double score = (cx - px) * (cx - px) + (cz - pz) * (cz - pz);
            if (score >= best) continue;
            best = score;
            x = px;
            z = pz;
            if (score == 0) break;
        }
    }

    void fit(double x0, double z0, double x1, double z1, double maxScale) {
        if (x0 == x1 && z0 == z1) { focus(x0, z0, maxScale); return; }
        double target = Math.min((width - 88) / Math.max(1, Math.abs(x1 - x0)),
                (height - 112) / Math.max(1, Math.abs(z1 - z0)));
        double preferred = Math.clamp(Math.min(maxScale, target), min, max);
        // A region wide enough for the route may need a different zoom than the largest
        // region on the map. Keep both endpoints in the frame before optimizing the center.
        if (fitInside(x0, z0, x1, z1, preferred, 20, 34)) return;
        if (fitInside(x0, z0, x1, z1, preferred, 9, 9)) return;
        center((x0 + x1) / 2, (z0 + z1) / 2, preferred);
    }

    private boolean fitInside(double x0, double z0, double x1, double z1, double preferred, int ix, int iy) {
        double a = width * .5, b = height * .5;
        double cap = Math.min(max, Math.min((width - 2 * ix) / Math.max(.01, x1 - x0),
                (height - 2 * iy) / Math.max(.01, z1 - z0)));
        if (cap < min) return false;
        double cx = (x0+x1) * .5, cz = (z0+z1) * .5;
        double best = Double.POSITIVE_INFINITY;
        for (var r : regions) {
            double dx = Math.min(x0-r.left(), r.right()-x1);
            double dz = Math.min(z0-r.top(), r.bottom()-z1);
            if (dx <= 0 || dz <= 0) continue;
            double need = Math.max(r.cover(width, height), Math.max((ix+1)/dx, (iy+1)/dz));
            if (need > cap) continue;
            double k = Math.clamp(preferred, need, cap);
            double px = Math.clamp(cx, r.left()+(a+.95)/k, r.right()-(a+.95)/k);
            double pz = Math.clamp(cz, r.top()+(b+.95)/k, r.bottom()-(b+.95)/k);
            double cost = (Math.abs(px-cx) + Math.abs(pz-cz))*k + Math.abs(k/preferred-1)*a;
            if (cost >= best) continue;
            x = px;
            z = pz;
            scale = k;
            best = cost;
            if (cost == 0) break;
        }
        return Double.isFinite(best);
    }

    /** Segment from a visible origin to a target, clipped without changing its bearing. */
    static double edgeFraction(double x, double y, int u, int v, int left, int top, int right, int bottom) {
        double k = 1;
        if (u < left) k = (x - left) / (x - u);
        else if (u > right) k = (right - x) / (u - x);
        if (v < top) k = Math.min(k, (y - top) / (y - v));
        else if (v > bottom) k = Math.min(k, (bottom - y) / (v - y));
        return k;
    }
    int width() { return width; }
    int height() { return height; }

    record Marker(int x, int y, int edgeX, int edgeY) { }
    Marker marker(double wx, double wz) {
        int u = screenX(wx), v = screenY(wz);
        int left = 21, top = 21, right = width - 22, bottom = height - 49;
        double ox = (left + right)*.5, oy = (top + bottom)*.5;
        double k = edgeFraction(ox, oy, u, v, left, top, right, bottom);
        int px = (int) Math.round(ox+(u-ox)*k), py = (int) Math.round(oy+(v-oy)*k);
        int edgeX = k < 1 && (px == left || px == right) ? Integer.compare(u, px) : 0;
        int edgeY = k < 1 && (py == top || py == bottom) ? Integer.compare(v, py) : 0;
        return new Marker(px, py, edgeX, edgeY);
    }
    void pan(double dx, double dy) { center(x - dx / scale, z - dy / scale, scale); }
    void zoom(double px, double py, double factor) {
        double oldX = worldX(px), oldZ = worldZ(py);
        scale = Math.clamp(scale * factor, min, max);
        center(x + oldX - worldX(px), z + oldZ - worldZ(py), scale);
    }
    double scale() { return scale; }
    double worldX(double screenX) { return (screenX - width * .5) / scale + x; }
    double worldZ(double screenY) { return (screenY - height * .5) / scale + z; }
    int screenX(double worldX) { return (int) Math.round((worldX - x) * scale + width * .5); }
    int screenY(double worldZ) { return (int) Math.round((worldZ - z) * scale + height * .5); }
}
