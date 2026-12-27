package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.navigation.TrailLine;
import dev.jeremydevv.exilesplus.navigation.TrailLine.Knot;

/** Camera-relative, depth-tested geometry. All terrain decisions have already been made on tick. */
final class TrailGeometry {
    @FunctionalInterface interface Sink {
        void vertex(float x, float y, float z, int color);
    }

    record Lead(double x, double y, double z, double dx, double dz) { }
    private static final double LEAD_DISTANCE = 2.65, TICK_SPACING = 1.15;
    private static final int GLOW = 0x54ffb226, CORE = 0xffffdf36, TICK = 0xffffe851;
    private TrailGeometry() { }

    // Keep the arrow glued to the polyline. Use the approach segment until the player rounds the corner.
    static Lead lead(TrailLine line, Knot previous, double px, double pz) {
        var path = line.knots();
        if (path.size() < 2) return null;
        Knot first = path.getFirst(), second = path.get(1);
        double x = px - first.x(), z = pz - first.z();
        double offset = project(first, second, x, z);
        if (previous != null) {
            double before = project(first, previous, x, z);
            if (before > 0 && before > offset) offset = -before;
        }
        double ahead = LEAD_DISTANCE + Math.clamp(offset, -.9, .9);
        for (int i = 1; i < path.size(); i++) {
            Knot a = path.get(i - 1), b = path.get(i);
            double dx = b.x() - a.x(), dz = b.z() - a.z();
            double length = Math.hypot(dx, dz);
            if (length == 0) return null; // A vertical run has its own climbing marks.
            if (ahead > length && i + 1 < path.size()) {
                ahead -= length;
                continue;
            }
            double t = Math.min(ahead / length, 1);
            double ax = a.x() + dx * t, az = a.z() + dz * t;
            if ((ax - px) * (ax - px) + (az - pz) * (az - pz) < 1.6 * 1.6) return null;
            // Blend only the heading at a turn, never cut a corner with the arrow's center.
            dx /= length;
            dz /= length;
            Knot other = t < .5 ? (i > 1 ? path.get(i - 2) : previous)
                    : i + 1 < path.size() ? path.get(i + 1) : null;
            double edge = Math.min(t, 1 - t) * length;
            if (other != null && edge < .45) {
                double ox = t < .5 ? a.x() - other.x() : other.x() - b.x();
                double oz = t < .5 ? a.z() - other.z() : other.z() - b.z();
                double otherLength = Math.sqrt(ox * ox + oz * oz);
                if (otherLength > 0 && dx * ox + dz * oz > -.99 * otherLength) {
                    double weight = .5 * (1 - edge / .45);
                    dx = dx * (1 - weight) + ox / otherLength * weight;
                    dz = dz * (1 - weight) + oz / otherLength * weight;
                    double norm = Math.sqrt(dx * dx + dz * dz);
                    dx /= norm;
                    dz /= norm;
                }
            }
            double y = a.y() + (b.y() - a.y()) * t;
            if (a.jump()) y += jumpLift(b.x() - a.x(), b.z() - a.z(), b.y() - a.y()) * t * (1 - t);
            return new Lead(ax, y + .86, az, dx, dz);
        }
        return null;
    }

    private static double project(Knot a, Knot b, double x, double z) {
        double dx = b.x() - a.x(), dz = b.z() - a.z();
        double length = Math.hypot(dx, dz);
        return length == 0 ? 0 : (x * dx + z * dz) / length;
    }

    static void draw(Sink v, TrailLine line, Lead arrow, double eyeX, double eyeY, double eyeZ) {
        var path = line.knots();
        double nextTick = .24;
        for (int i = 1; i < path.size(); i++) {
            Knot a = path.get(i - 1), b = path.get(i);
            float x = (float) (a.x() - eyeX), z = (float) (a.z() - eyeZ);
            float y = (float) (a.y() + .0625 - eyeY);
            float rise = (float) (b.y() - a.y());
            float dx = (float) (b.x() - a.x()), dz = (float) (b.z() - a.z());
            if (dx == 0 && dz == 0) {
                if (rise != 0) climb(v, x, y, z, rise);
                nextTick = .24;
                continue;
            }
            if (a.jump()) {
                jump(v, x, y, z, dx, dz, rise);
                nextTick = .24;
                continue;
            }
            float length = (float) Math.hypot(dx, dz);
            dx /= length;
            dz /= length;
            strip(v, x, y, z, dx, dz, length, rise, .060f, GLOW);
            strip(v, x, y + .004f, z, dx, dz, length, rise, .021f, CORE);
            // Carry spacing over fractional turns. Draw marks on each tread, clear of the riser.
            while (nextTick <= length) {
                float tip = (float) nextTick;
                float edge = length * .5f;
                if (rise == 0 || tip < edge - .02f || tip > edge + .23f) {
                    float tread = rise != 0 && tip > edge ? y + rise : y;
                    tick(v, x, tread + .009f, z, dx, dz, tip);
                }
                nextTick += TICK_SPACING;
            }
            nextTick -= length;
        }
        if (arrow != null) TrailArrow.draw(v, arrow, eyeX, eyeY, eyeZ);
    }

    private static void tick(Sink v, float x, float y, float z, float dx, float dz, float tip) {
        float back = tip - .15f;
        float mid = tip - .056f, tail = back - .056f, w = .148f;
        v.vertex(x + dx * tip, y, z + dz * tip, TICK);
        v.vertex(x + dx * back + dz * w, y, z + dz * back - dx * w, TICK);
        v.vertex(x + dx * tail + dz * w, y, z + dz * tail - dx * w, TICK);
        v.vertex(x + dx * mid, y, z + dz * mid, TICK);
        v.vertex(x + dx * mid, y, z + dz * mid, TICK);
        v.vertex(x + dx * tail - dz * w, y, z + dz * tail + dx * w, TICK);
        v.vertex(x + dx * back - dz * w, y, z + dz * back + dx * w, TICK);
        v.vertex(x + dx * tip, y, z + dz * tip, TICK);
    }

    private static double jumpLift(double dx, double dz, double rise) {
        return Math.max(Math.abs(dx), Math.abs(dz)) <= 1 ? Math.max(2.6, rise * 2.3) : 2.6;
    }

    /** Broken arc signals a jump. Its endpoints stay on the actual slab or block tops. */
    private static void jump(Sink out, float x, float y, float z, float dx, float dz, float rise) {
        float span = (float) Math.hypot(dx, dz);
        float sx = -dz / span, sz = dx / span;
        float lift = (float) jumpLift(dx, dz, rise);
        for (int i = 0; i < 9; i++) {
            float a = i / 9f, b = (i + (i == 8 ? 1f : .76f)) / 9f;
            float y0 = y + a * rise + lift * a * (1 - a), y1 = y + b * rise + lift * b * (1 - b);
            band(out, sx * .060f, sz * .060f, x + a * dx, y0, z + a * dz, x + b * dx, y1, z + b * dz, GLOW);
            band(out, sx * .027f, sz * .027f, x + a * dx, y0 + .004f, z + a * dz,
                    x + b * dx, y1 + .004f, z + b * dz, TICK);
        }
    }

    /** Vertical ribbon with two camera-facing gold strokes pointing up or down the ladder. */
    private static void climb(Sink out, float x, float y, float z, float rise) {
        float distance = (float) Math.sqrt(x * x + z * z);
        float sx = distance < .001f ? 1 : -z / distance;
        float sz = distance < .001f ? 0 : x / distance;
        float sign = Math.signum(rise);
        // Face the eye on either direction of travel.
        float bottom = Math.min(y, y + rise), top = Math.max(y, y + rise);
        band(out, sx * .054f, sz * .054f, x, bottom, z, x, top, z, GLOW);
        x -= sz * .005f;
        z += sx * .005f;
        band(out, sx * .021f, sz * .021f, x, bottom, z, x, top, z, CORE);
        float tip = y + rise * .5f + sign * .12f;
        for (int i = -1; i <= 1; i += 2) {
            float x0 = x + sx * i * .16f, z0 = z + sz * i * .16f;
            float low = tip - sign * .17f;
            if (i * sign > 0) {
                out.vertex(x, tip, z, TICK);
                out.vertex(x, tip - sign * .065f, z, TICK);
                out.vertex(x0, low - sign * .065f, z0, TICK);
                out.vertex(x0, low, z0, TICK);
            } else {
                out.vertex(x0, low, z0, TICK);
                out.vertex(x0, low - sign * .065f, z0, TICK);
                out.vertex(x, tip - sign * .065f, z, TICK);
                out.vertex(x, tip, z, TICK);
            }
        }
    }

    private static void strip(Sink out, float x, float y, float z, float dx, float dz,
                              float length, float rise, float w, int color) {
        float sx = -dz * w, sz = dx * w;
        float x0 = x - dx * w, z0 = z - dz * w;
        float endX = x + dx * (length + w), endZ = z + dz * (length + w);
        if (rise != 0) {
            // Wrap a stair edge instead of passing a diagonal line through solid blocks.
            float edge = length * .5f - Math.copySign(Math.min(length * .25f, color == CORE ? .014f : .010f), rise);
            float edgeX = x + dx * edge, edgeZ = z + dz * edge;
            band(out, sx, sz, x0, y, z0, edgeX, y, edgeZ, color);
            band(out, sx, sz, edgeX, y, edgeZ, edgeX, y + rise, edgeZ, color);
            x0 = edgeX;
            z0 = edgeZ;
        }
        band(out, sx, sz, x0, y + rise, z0, endX, y + rise, endZ, color);
    }

    private static void band(Sink out, float sx, float sz, float x, float y, float z,
                             float endX, float endY, float endZ, int color) {
        out.vertex(x - sx, y, z - sz, color);
        out.vertex(x + sx, y, z + sz, color);
        out.vertex(endX + sx, endY, endZ + sz, color);
        out.vertex(endX - sx, endY, endZ - sz, color);
    }
}
