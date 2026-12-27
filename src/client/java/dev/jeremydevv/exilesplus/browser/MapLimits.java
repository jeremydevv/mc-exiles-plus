package dev.jeremydevv.exilesplus.browser;

import java.util.ArrayList;
import java.util.List;
import java.util.Comparator;
import java.util.PriorityQueue;
import dev.jeremydevv.exilesplus.poi.WikiMapData.Ground;

/** Maximal filled rectangles, computed once on the survey worker. The western peninsula
 * remains reachable by zooming in even though the south-west corner has no map data. */
final class MapLimits {
    record Region(double left, double top, double right, double bottom) {
        double area() { return (right - left) * (bottom - top); }
        double cover(int width, int height) {
            return Math.max((width + 2.0) / (right - left), (height + 2.0) / (bottom - top));
        }
    }

    private final int width, height, size;
    private final boolean[] empty;

    MapLimits(int columns, int rows) {
        size = Math.min(columns, rows) >= 256 ? 4 : 1;
        width = columns / size;
        height = rows / size;
        empty = new boolean[width * height];
    }

    void blank(int x, int y) {
        if (x < width * size && y < height * size) empty[(y / size) * width + x / size] = true;
    }

    List<Region> regions(Ground grid) {
        var best = new PriorityQueue<Region>(Comparator.comparingDouble(Region::area));
        int[] runs = new int[width + 1], below = new int[width + 1], stack = new int[width + 1];
        int cell = size * MapGround.CELL;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                runs[x] = empty[y * width + x] ? 0 : runs[x] + 1;
                below[x + 1] = below[x] + (y + 1 == height || empty[(y + 1) * width + x] ? 1 : 0);
            }
            // Each bar enters/leaves the monotonic stack once. Keep a rectangle only at
            // its last filled row, rather than generating one for every matching prefix.
            int n = 0;
            for (int right = 0; right <= width; right++) {
                while (n > 0 && runs[stack[n - 1]] > runs[right]) {
                    int h = runs[stack[--n]];
                    if (n > 0 && runs[stack[n - 1]] == h) continue;
                    int left = n == 0 ? 0 : stack[n - 1] + 1;
                    if (below[left] == below[right]) continue;
                    var rect = new Region(grid.x() + left * cell, grid.z() + (y + 1 - h) * cell,
                            grid.x() + right * cell, grid.z() + (y + 1) * cell);
                    if (best.size() < 512 || rect.area() > best.element().area()) {
                        best.add(rect);
                        if (best.size() > 512) best.remove();
                    }
                }
                stack[n++] = right;
            }
        }
        var regions = new ArrayList<>(best);
        regions.sort(Comparator.comparingDouble(Region::area).reversed());
        return List.copyOf(regions);
    }
}
