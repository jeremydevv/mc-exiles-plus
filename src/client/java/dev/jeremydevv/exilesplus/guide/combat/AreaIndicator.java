package dev.jeremydevv.exilesplus.guide.combat;

import org.joml.Matrix4fc;

/** Ground contact with the visible area indicator, independent of server damage checks. */
public final class AreaIndicator {
    public enum Kind { BASE, STEP, WALL }

    private AreaIndicator() {}

    /** The affine transform maps centered item coordinates in blocks relative to the entity origin. */
    public static boolean contains(Kind kind, Matrix4fc transform,
            double originX, double originY, double originZ, int lightByte, int tint, long dayTime,
            double feetX, double feetY, double feetZ) {
        if (lightByte <= 0 || lightByte > 255) return false;
        int style = tint >>> 17 & 3;
        int duration = tint >>> 19 & 31;
        int tick = Math.floorMod(dayTime, 24000);
        int age = (tick - tint) & 255;
        if (age > 192) age -= 256;
        else if (age > tick) age = (age + 192) & 255;
        if (style == 3 ? age >= 24 : duration > 0 && age >= 4 * Math.pow(1.135, duration - 1) + 5) {
            return false;
        }

        double radius = Math.max(lightByte / 4.0, lightByte / 2.0 - 32);
        // The renderer uses an inverse-transpose normal, including for mirrored displays.
        boolean step = kind == Kind.STEP;
        double ux = transform.m00(), uy = transform.m01(), uz = transform.m02();
        double vx = step ? transform.m20() : transform.m10();
        double vy = step ? transform.m21() : transform.m11();
        double vz = step ? transform.m22() : transform.m12();
        double nx = uz * vy - uy * vz;
        double ny = ux * vz - uz * vx;
        double nz = uy * vx - ux * vy;
        if (transform.determinant3x3() < 0) {
            nx = -nx;
            ny = -ny;
            nz = -nz;
        }
        double length = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (!(length > 0)) return false;
        double horizontal = Math.hypot(nx, nz);
        double ax = horizontal / length > .01 ? nx / horizontal : 0;
        double az = horizontal / length > .01 ? nz / horizontal : 1;
        double x = originX + transform.m30();
        double y = originY + transform.m31();
        double z = originZ + transform.m32();
        if (kind == Kind.BASE) {
            // The north face starts at the item center and spans .01 model units.
            double dx = feetX - x, dz = feetZ - z;
            return Math.abs(feetY - (y + 128.302)) <= .5
                    && inside(style, radius, Math.round(127 * ny / length),
                            dx * az - dz * ax, dx * ax + dz * az);
        }

        // The upper face is at +.5 Y, the north face at -.5 Z.
        x += .5 * (step ? transform.m10() : -transform.m20());
        y += .5 * (step ? transform.m11() : -transform.m21());
        z += .5 * (step ? transform.m12() : -transform.m22());
        double offset = ny / length > .7 ? .002 : 0;
        if (offset == 0) {
            feetX -= .002 * ax;
            feetZ -= .002 * az;
        }
        return tile(x, y, z, ux, uy, uz, vx, vy, vz, feetX, feetY - 128 - offset, feetZ,
                style, radius);
    }

    private static boolean tile(double x, double y, double z, double ux, double uy, double uz,
            double vx, double vy, double vz, double feetX, double feetY, double feetZ,
            int style, double radius) {
        // Each corner snaps independently. Interpolate the packed offsets on the two triangles.
        double x0 = x - (ux + vx) / 2, y0 = y - (uy + vy) / 2, z0 = z - (uz + vz) / 2;
        double x2 = x + (ux + vx) / 2, y2 = y + (uy + vy) / 2, z2 = z + (uz + vz) / 2;
        double dx = Math.floor(x2) - Math.floor(x0), dz = Math.floor(z2) - Math.floor(z0);
        double px = feetX - Math.floor(x0), pz = feetZ - Math.floor(z0);
        for (int triangle = 0; triangle < 2; triangle++) {
            double x1 = x0 + (triangle == 0 ? ux : vx);
            double y1 = y0 + (triangle == 0 ? uy : vy);
            double z1 = z0 + (triangle == 0 ? uz : vz);
            double bx = Math.floor(x1) - Math.floor(x0), bz = Math.floor(z1) - Math.floor(z0);
            double determinant = bx * dz - bz * dx;
            if (determinant == 0) continue;
            double b = (px * dz - pz * dx) / determinant;
            double c = (bx * pz - bz * px) / determinant;
            double a = 1 - b - c;
            if (a < -1e-8 || b < -1e-8 || c < -1e-8) continue;
            double surface = (a * Math.floor(y0 * 16) + b * Math.floor(y1 * 16)
                    + c * Math.floor(y2 * 16)) / 16;
            if (Math.abs(feetY - surface) > .25) continue;
            double localX = 84 * (a * fraction(x0) + b * fraction(x1) + c * fraction(x2) - .5);
            double localZ = 84 * (a * fraction(z0) + b * fraction(z1) + c * fraction(z2) - .5);
            double s0 = shape(y0), s1 = shape(y1), s2 = shape(y2);
            if (style == 1 || style == 2) {
                double width = a * halfWidth(s0) + b * halfWidth(s1) + c * halfWidth(s2);
                if (Math.abs(localX) < width && localZ > 0 && localZ < radius) return true;
            } else {
                double angle0 = angle(s0), angle1 = angle(s1), angle2 = angle(s2);
                double sine = a * Math.sin(angle0) + b * Math.sin(angle1) + c * Math.sin(angle2);
                double cosine = a * Math.cos(angle0) + b * Math.cos(angle1) + c * Math.cos(angle2);
                if (sector(radius, localX, localZ, sine, cosine)) return true;
            }
        }
        return false;
    }

    private static double fraction(double value) {
        return value - Math.floor(value);
    }

    private static double shape(double y) {
        return Math.floor(fraction(y * 16) * 256) - 128;
    }

    private static boolean inside(int style, double radius, double shape, double x, double y) {
        if (style == 1 || style == 2) {
            return Math.abs(x) < halfWidth(shape) && y > 0 && y < radius;
        }
        double angle = angle(shape);
        return sector(radius, x, y, Math.sin(angle), Math.cos(angle));
    }

    private static double halfWidth(double shape) {
        return .5 * Math.pow(2, shape / 24);
    }

    private static double angle(double shape) {
        return Math.toRadians(Math.clamp(60 + shape, 1, 180));
    }

    private static boolean sector(double radius, double x, double y, double sine, double cosine) {
        return x * x + y * y < radius * radius
                && (cosine <= -.99999 || y * sine > Math.abs(x) * cosine);
    }
}
