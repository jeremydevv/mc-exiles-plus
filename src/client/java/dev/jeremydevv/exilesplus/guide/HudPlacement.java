package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.guide.MenuLayout.Box;
import dev.jeremydevv.exilesplus.counters.CounterKind;
import dev.jeremydevv.exilesplus.mines.MineEvent;
import dev.jeremydevv.exilesplus.mines.MineLayout;

/** Shared paint, hit testing and keyboard order for the HUD editor. */
final class HudPlacement {
    static final int NONE = -1;
    static final int MAP = MineEvent.values().length;

    static final CounterKind[] COUNTERS = CounterKind.values();
    static final int COMBAT = MAP + 1 + COUNTERS.length;
    static final int PICKAXE = COMBAT + 1;
    static final int COUNT = PICKAXE + 1;

    static int id(CounterKind kind) { return MAP + 1 + kind.ordinal(); }
    static CounterKind counter(int id) { return COUNTERS[id - MAP - 1]; }

    private HudPlacement() { }

    static MineLayout.Bounds timerBounds(MineLayout layout, MineEvent event, int w, int h) {
        return timerBounds(layout, event, w, h, MinimapHud.settings().visible() ? MinimapHud.bounds(w, h) : null);
    }

    static MineLayout.Bounds timerBounds(MineLayout layout, MineEvent event, int w, int h, Box map) {
        int inset = map != null && map.x() < 142 && map.y() < 24 ? map.bottom() + MinimapLayout.HINT_SPACE + 4 : 0;
        return layout.bounds(event, w, h, inset);
    }

    static MineLayout.Bounds bounds(int id, MineLayout layout, int w, int h, Box map, int mapRows, int contractRows) {
        return bounds(id, layout, w, h, map, mapRows, contractRows, 0, true);
    }

    static MineLayout.Bounds bounds(int id, MineLayout layout, int w, int h, Box map, int mapRows, int contractRows,
                                    int pickaxeRows, boolean combat) {
        return bounds(id, layout, w, h, map, mapRows, contractRows, pickaxeRows, combat, false);
    }

    static MineLayout.Bounds bounds(int id, MineLayout layout, int w, int h, Box map, int mapRows, int contractRows,
                                    int pickaxeRows, boolean combat, boolean expanded) {
        if (id == COMBAT) return layout.combatBounds(w, h);
        if (id > MAP) {
            if (placement == null || !placement.matches(layout, w, h, map, mapRows, contractRows, pickaxeRows, combat)) {
                placement = new CounterPlacement(layout, w, h, map, mapRows, contractRows, pickaxeRows, combat);
            }
            if (id == PICKAXE) return expanded ? placement.details : placement.pickaxe;
            return placement.bounds[counter(id).ordinal()];
        }
        if (id == MAP) return new MineLayout.Bounds(map.x(), map.y(), map.w(), map.h());
        return timerBounds(layout, MineHud.EVENTS[id], w, h, map);
    }

    static MineLayout.Bounds expandedPickaxe(MineLayout.Bounds compact, int width, int height, int rows) {
        int w = Math.min(250, width);
        int h = Math.min(height, 31 + 26 * Math.clamp(rows, 1, 8));
        return new MineLayout.Bounds(Math.clamp(compact.x(), 0, width - w),
                Math.clamp(compact.y(), 0, height - h), w, h);
    }

    private static CounterPlacement placement;

    /** Recompute only when the available space, row counts or a saved widget position changes. */
    private static final class CounterPlacement {
        final MineLayout layout;
        final int width, height, mapRows, contractRows, pickaxeRows, revision;
        final MineLayout.Bounds pickaxe, details;
        final Box map;
        final boolean combat;
        final MineLayout.Bounds[] bounds = new MineLayout.Bounds[COUNTERS.length];

        boolean matches(MineLayout layout, int w, int h, Box map, int maps, int contracts, int pickaxes, boolean combat) {
            return this.combat == combat && this.layout == layout && revision == layout.revision() && width == w && height == h
                    && mapRows == maps && contractRows == contracts && pickaxeRows == pickaxes
                    && java.util.Objects.equals(this.map, map);
        }

        CounterPlacement(MineLayout layout, int w, int h, Box map, int maps, int contracts, int pickaxes, boolean combat) {
            this.layout = layout;
            this.combat = combat;
            width = w;
            height = h;
            this.map = map;
            mapRows = maps;
            contractRows = contracts;
            pickaxeRows = pickaxes;
            revision = layout.revision();
            var obstacles = new Box[COUNT];
            if (combat) obstacles[COMBAT] = box(layout.combatBounds(w, h));
            if (map != null) obstacles[MAP] = MinimapLayout.footprint(map, h);
            if (layout.enabled()) {
                for (var event : MineHud.EVENTS) {
                    if (layout.visible(event)) obstacles[event.ordinal()] = box(timerBounds(layout, event, w, h, map));
                }
            }
            var tool = layout.pickaxeBounds(w, h, pickaxeRows);
            boolean showPickaxe = pickaxeRows > 0 && layout.pickaxeVisible();
            if (showPickaxe && layout.pickaxePositioned()) obstacles[PICKAXE] = box(tool);
            // Reserve saved positions first. A manually positioned counter never moves automatically.
            for (var kind : COUNTERS) {
                int rows = rows(kind);
                if (layout.positioned(kind)) {
                    var b = layout.counterBounds(kind, w, h, rows, 0, 0);
                    bounds[kind.ordinal()] = b;
                    if (layout.visible(kind) && rows > 0) obstacles[id(kind)] = box(b);
                }
            }
            for (var kind : COUNTERS) {
                if (bounds[kind.ordinal()] != null) continue;
                int rows = rows(kind);
                var size = layout.counterBounds(kind, w, h, rows, 0, 0);
                var b = find(size, obstacles);
                bounds[kind.ordinal()] = b;
                if (layout.visible(kind) && rows > 0) obstacles[id(kind)] = box(b);
            }
            boolean blocked = overlaps(obstacles, tool.x(), tool.y(), tool.width(), tool.height());
            pickaxe = showPickaxe && !layout.pickaxePositioned() && blocked ? find(tool, obstacles) : tool;
            details = expandedPickaxe(pickaxe, w, h, pickaxes);
        }

        private int rows(CounterKind kind) {
            return kind == CounterKind.MAP ? mapRows : contractRows;
        }

        private static Box box(MineLayout.Bounds b) {
            return new Box(b.x(), b.y(), b.width(), b.height());
        }

        private MineLayout.Bounds find(MineLayout.Bounds size, Box[] obstacles) {
            int w = size.width(), h = size.height();
            int left = map == null ? 6 : map.right() + 4;
            int below = map == null ? 6 : MinimapLayout.footprint(map, height).bottom() + 4;
            int[] columns = {6, left, (width - w) / 2, width - w - 6};
            for (int limit : new int[]{height - 64, height}) {
                for (int x : columns) {
                    if (x < 0 || x + w > width) continue;
                    int y = x == 6 ? below : 6;
                    while (y + h <= limit) {
                        int next = y;
                        for (Box obstacle : obstacles) {
                            if (obstacle != null && x < obstacle.right() + 3 && x + w > obstacle.x() - 3
                                    && y < obstacle.bottom() + 3 && y + h > obstacle.y() - 3) {
                                next = Math.max(next, obstacle.bottom() + 4);
                            }
                        }
                        if (next == y) return new MineLayout.Bounds(x, y, w, h);
                        y = next;
                    }
                }
            }
            // A crowded screen can have no free rectangle. Keep each counter within the window.
            return new MineLayout.Bounds(Math.max(0, (width - w) / 2), Math.min(6, height - h), w, h);
        }
    }

    static boolean visible(int id, MineLayout layout, boolean map) {
        if (id == PICKAXE) return layout.pickaxeVisible();
        if (id == COMBAT) return true;
        if (id > MAP) return layout.visible(counter(id));
        return id == MAP ? map : layout.visible(MineHud.EVENTS[id]);
    }

    static int next(int selected, int step, MineLayout layout, boolean map) {
        int id = selected == NONE && step < 0 ? 0 : selected;
        for (int i = 0; i < COUNT; i++) {
            id = Math.floorMod(id + step, COUNT);
            if (visible(id, layout, map)) return id;
        }
        return NONE;
    }

    static int hit(int selected, MineLayout layout, int w, int h, Box map, int mapRows, int contractRows, double x, double y) {
        return hit(selected, layout, w, h, map, mapRows, contractRows, 0, x, y);
    }

    static int hit(int selected, MineLayout layout, int w, int h, Box map, int mapRows, int contractRows,
                   int pickaxeRows, double x, double y) {
        if (selected == MAP && map != null && containsMap(map, h, x, y)) return MAP;
        if (selected != NONE && selected != MAP && visible(selected, layout, map != null)
                && (selected != PICKAXE || pickaxeRows > 0)
                && bounds(selected, layout, w, h, map, mapRows, contractRows, pickaxeRows, true).contains(x, y)) return selected;
        for (int id = COUNT - 1; id >= 0; id--) {
            if (id != MAP && (id != PICKAXE || pickaxeRows > 0) && visible(id, layout, map != null)
                    && bounds(id, layout, w, h, map, mapRows, contractRows, pickaxeRows, true).contains(x, y)) return id;
        }
        if (map != null && containsMap(map, h, x, y)) return MAP;
        return NONE;
    }

    private static boolean containsMap(Box map, int h, double x, double y) {
        var box = MinimapLayout.footprint(map, h);
        return x >= box.x() && x < box.right() && y >= box.y() && y < box.bottom();
    }

    static boolean overlaps(Box[] obstacles, int x, int y, int w, int h) {
        for (Box b : obstacles) {
            if (b != null && x < b.right()+3 && x+w > b.x()-3
                    && y < b.bottom()+3 && y+h > b.y()-3) return true;
        }
        return false;
    }

    /** First full-width opening above the crosshair, or the widest available gap. */
    static Box banner(int width, int height, int requested, Box[] obstacles) {
        return banner(width, height, requested, obstacles, 16);
    }

    static Box banner(int width, int height, int requested, Box[] obstacles, int bannerHeight) {
        int xBest = 5, yBest = 5, best = 0;
        for (int y = 5; y + bannerHeight + 4 <= height / 2;) {
            int nextY = height;
            for (int x = 5; x < width-5;) {
                int right = width-5, next = width;
                for (var b : obstacles) {
                    if (b == null || b.right()+3 <= x || b.y() >= y + bannerHeight + 3 || b.bottom()+3 <= y) continue;
                    nextY = Math.min(nextY, b.bottom()+3);
                    if (b.x()-3 < right) {
                        right = b.x()-3;
                        next = b.right()+3;
                    }
                }
                int span = right - x;
                if (span >= requested) return new Box(x,y,requested, bannerHeight);
                if (span > best) {
                    best = span;
                    xBest = x;
                    yBest = y;
                }
                x = next;
            }
            y = nextY;
        }
        return best < 3 * bannerHeight ? null : new Box(xBest, yBest, best, bannerHeight);
    }
}
