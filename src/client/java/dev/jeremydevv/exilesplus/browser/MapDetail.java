package dev.jeremydevv.exilesplus.browser;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/** A bounded, reusable 4x close-up. Only the immutable survey crosses onto the worker. */
final class MapDetail {
    static final int SCALE = 4, CELLS = 256;
    // Both HUD sizes fit the same patch. Request the next one before either view reaches the edge.
    private static final int PREFETCH = 160;
    private Tile current;
    private CompletableFuture<Tile> pending;
    private long retryAt;

    record Tile(MapGround source, int x, int z, int width, int height, byte[] rgba) {
        int metresWide() { return width / SCALE * MapGround.CELL; }
        int metresHigh() { return height / SCALE * MapGround.CELL; }
        boolean covers(double x0, double z0, double x1, double z1) {
            return x0 >= x && z0 >= z && x1 <= x + metresWide() && z1 <= z + metresHigh();
        }

        boolean warm(double cx, double cz) {
            var grid = source.grid;
            return covers(Math.max(grid.x(), cx - PREFETCH), Math.max(grid.z(), cz - PREFETCH),
                    Math.min(grid.x() + grid.columns() * MapGround.CELL, cx + PREFETCH),
                    Math.min(grid.z() + grid.rows() * MapGround.CELL, cz + PREFETCH));
        }
    }

    void clear() {
        current = null;
        pending = null;
        retryAt = 0;
    }

    // Called on the render thread. Never wait for a worker or remove a usable tile during a refresh.
    Tile lookup(MapGround ground, double x0, double z0, double x1, double z1) {
        if (pending != null && pending.isDone()) {
            try {
                Tile next = pending.getNow(null);
                if (next.source() == ground) current = next;
            } catch (CompletionException failed) {
                retryAt = System.nanoTime() + 30_000_000_000L;
            }
            pending = null;
        }
        double cx = (x0+x1)*.5, cz = (z0+z1)*.5;
        boolean valid = current != null && current.source() == ground;
        if (pending == null && (!valid || !current.warm(cx, cz))
                && (retryAt == 0 || System.nanoTime() - retryAt >= 0)) {
            pending = CompletableFuture.supplyAsync(() -> build(ground, cx, cz),
                    action -> Thread.ofVirtual().name("Exiles+ minimap detail").start(action));
        }
        return valid && current.covers(x0, z0, x1, z1) ? current : null;
    }

    static Tile build(MapGround ground, double cx, double cz) {
        var grid = ground.grid;
        int cols = Math.min(grid.columns(), CELLS), rows = Math.min(grid.rows(), CELLS);
        int left = Math.clamp((int)((cx-grid.x()) / MapGround.CELL) - cols/2, 0, grid.columns()-cols);
        int top = Math.clamp((int)((cz-grid.z()) / MapGround.CELL) - rows/2, 0, grid.rows()-rows);
        int width = cols * SCALE, height = rows * SCALE;
        byte[] rgba = new byte[width * height * 4];
        byte[] src = ground.pixels;
        // Work between survey sample centers. Read a one-cell halo so overlapping tiles match exactly.
        for (int row = -1; row < rows; row++) {
            int north = Math.max(0, top+row) * grid.columns();
            int south = Math.min(grid.rows()-1, top+row+1) * grid.columns();
            for (int col = -1; col < cols; col++) {
                int west = Math.max(0, left+col), east = Math.min(grid.columns()-1, left+col+1);
                int a = (north+west)*4, b = (north+east)*4, c = (south+west)*4, d = (south+east)*4;
                // Interpolate along the more continuous diagonal to keep narrow paths and coasts defined.
                int delta = contrast(src, b, c) - contrast(src, a, d);
                int diagonal = Math.clamp(delta, -64, 64);
                for (int v=0; v<SCALE; v++) {
                    int y = row * SCALE + 2 + v;
                    if (y < 0 || y >= height) continue;
                    int dy = 2*v+1;
                    for (int u=0; u<SCALE; u++) {
                        int x = col * SCALE + 2 + u;
                        if (x < 0 || x >= width) continue;
                        int dx = 2*u+1;
                        int wa = (8-dx)*(8-dy), wb = dx*(8-dy), wc = (8-dx)*dy, wd = dx*dy;
                        int bias = diagonal * (diagonal >= 0 ? Math.min(wb, wc) : Math.min(wa, wd)) / 64;
                        wa += bias; wd += bias; wb -= bias; wc -= bias;
                        int out = (y*width+x)*4;
                        for (int k=0; k<3; k++) {
                            int aa=src[a+k]&255, bb=src[b+k]&255, cc=src[c+k]&255, dd=src[d+k]&255;
                            int color = (aa*wa + bb*wb + cc*wc + dd*wd + 32) >> 6;
                            // Local contrast with no bright or dark halos outside the source range.
                            int lo = Math.min(Math.min(aa,bb), Math.min(cc,dd));
                            int hi = Math.max(Math.max(aa,bb), Math.max(cc,dd));
                            rgba[out+k] = (byte)Math.clamp(color + (color*2-lo-hi)/5, lo, hi);
                        }
                        rgba[out+3] = -1;
                    }
                }
            }
        }
        return new Tile(ground, grid.x()+left*MapGround.CELL, grid.z()+top*MapGround.CELL, width, height, rgba);
    }

    private static int contrast(byte[] src, int a, int b) {
        return Math.abs((src[a]&255)-(src[b]&255)) + 2*Math.abs((src[a+1]&255)-(src[b+1]&255))
                + Math.abs((src[a+2]&255)-(src[b+2]&255));
    }
}
