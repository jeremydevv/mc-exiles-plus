package dev.jeremydevv.exilesplus.browser;

/** Place up to eight search badges without covering another result or a map control. */
final class MapPinLayout {
    static final int LIMIT = 8;
    private static final int CONTROLS = 4;
    private record Area(int left, int top, int right, int bottom) { }

    // The nearest unobstructed center is either the projection or immediately beside a rectangle.
    // This bounds the work by the result count, even on a large display or a long pan.
    private final Area[] areas = new Area[LIMIT + CONTROLS];
    private final int[] xs = new int[1 + 2 * areas.length], ys = new int[xs.length];
    private final int left, top, right, bottom, radius;
    private int count;

    MapPinLayout(int width, int height, int radius, int panelRight, int panelBottom, int playerX, int playerY) {
        this.radius = radius;
        left = Math.min(radius + 9, (width - 1) / 2);
        top = Math.min(radius + 9, (height - 1) / 2);
        right = width - 1 - left;
        bottom = height - 1 - top;
        reserve(0, 0, panelRight, panelBottom);
        reserve(width - 44, 0, width, 99);
        reserve(width - 88, height - 28, width, height);
        if (playerX >= -12 && playerX < width + 12 && playerY >= -12 && playerY < height + 12)
            reserve(playerX - 16, playerY - 26, playerX + 16, playerY + (playerY < 31 ? 26 : 13));
    }

    private void reserve(int x0, int y0, int x1, int y1) {
        int pad = radius + 3;
        var a = new Area(x0 - pad, y0 - pad, x1 + pad, y1 + pad);
        areas[count] = a;
        int i = 1 + 2 * count++;
        xs[i] = a.left - 1;
        xs[i + 1] = a.right + 1;
        ys[i] = a.top - 1;
        ys[i + 1] = a.bottom + 1;
    }

    private boolean free(int x, int y) {
        for (int i = 0; i < count; i++) {
            Area a = areas[i];
            if (x >= a.left && x <= a.right && y >= a.top && y <= a.bottom) return false;
        }
        return true;
    }

    record Position(int x, int y) { }

    Position place(int x, int y) {
        double cx = (left + right) * .5, cy = (top + bottom) * .5;
        double k = MapViewport.edgeFraction(cx, cy, x, y, left, top, right, bottom);
        int px = xs[0] = (int) Math.round(cx + (x - cx) * k);
        int py = ys[0] = (int) Math.round(cy + (y - cy) * k);
        if (!free(px, py)) {
            long best = Long.MAX_VALUE;
            for (int i = 0; i <= 2 * count; i++) {
                int u = xs[i];
                if (u < left || u > right) continue;
                for (int j = 0; j <= 2 * count; j++) {
                    int v = ys[j];
                    if (v < top || v > bottom) continue;
                    long dx = u - xs[0], dy = v - ys[0];
                    long score = dx * dx + dy * dy;
                    if (score < best && free(u, v)) {
                        px = u;
                        py = v;
                        best = score;
                    }
                }
            }
        }
        reserve(px - radius - 3, py - radius - 3, px + radius + 3, py + radius + 3);
        return new Position(px, py);
    }
}
