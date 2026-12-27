package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.guide.TrailGeometry.Sink;
import dev.jeremydevv.exilesplus.poi.CollectibleMatch.Spot;

/** Open corners leave the model and its click target clear, even at arm's length. */
final class CollectibleHighlight {
    private static final float R = .55f, LINE = .04f, ARM = .20f;
    private static final int MINT = 0xf080f5ce, GOLD = 0xfaffd478, WASH = 0x347aecce;

    private CollectibleHighlight() { }

    static void draw(Sink sink, Spot at, double eyeX, double eyeY, double eyeZ) {
        float x = (float) (at.x() - eyeX), y = (float) (at.y() - eyeY), z = (float) (at.z() - eyeZ);
        for (int side = 0; side < 4; side++) {
            int dx = side == 0 ? 1 : side == 2 ? -1 : 0;
            int dz = side == 1 ? 1 : side == 3 ? -1 : 0;
            float px = x - R * dz, pz = z + R * dx;
            strip(sink, px, y, pz, dx, dz, -R, R, .07f, .23f, WASH);
            strip(sink, px, y, pz, dx, dz, -R, R, .035f, .07f, MINT);
            for (int sign = -1; sign <= 1; sign += 2) {
                float corner = R * sign, inside = (R - LINE) * sign;
                strip(sink, px, y, pz, dx, dz, corner, inside, .07f, .30f, MINT);
                strip(sink, px, y, pz, dx, dz, corner, inside, .76f, .96f, GOLD);
                strip(sink, px, y, pz, dx, dz, corner, (R - ARM) * sign, .96f, 1, GOLD);
            }
        }
    }

    private static void strip(Sink sink, float x, float y, float z, int dx, int dz,
                              float from, float to, float low, float high, int color) {
        float a = Math.min(from, to), b = Math.max(from, to);
        sink.vertex(x + a * dx, y + low, z + a * dz, color);
        sink.vertex(x + b * dx, y + low, z + b * dz, color);
        sink.vertex(x + b * dx, y + high, z + b * dz, color);
        sink.vertex(x + a * dx, y + high, z + a * dz, color);
    }
}
