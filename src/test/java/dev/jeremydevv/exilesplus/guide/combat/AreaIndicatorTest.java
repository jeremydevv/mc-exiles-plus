package dev.jeremydevv.exilesplus.guide.combat;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.junit.jupiter.api.Test;
import static dev.jeremydevv.exilesplus.guide.combat.AreaIndicator.Kind.*;
import static org.junit.jupiter.api.Assertions.*;

class AreaIndicatorTest {
    @Test void landedGlimmerMoteUsesItsTwoBlockGroundCircle() {
        // Captured item-display rotation, light and tint from a Glimmerbug throw.
        // The origin is synthetic. The fuse sphere and the floor marker have different heights.
        var transform = new Matrix4f().translation(0, -128, 0)
                .rotate(new Quaternionf(-.5935f, -.1071f, 0, .7977f).normalize())
                .rotateY((float) Math.PI);
        int tint = 0x815f34;
        for (double[] edge : new double[][]{{1.99, 0}, {-1.99, 0}, {0, 1.99}, {0, -1.99}}) {
            assertTrue(AreaIndicator.contains(BASE, transform, 100, 63.7, -10, 8, tint, 60,
                    100 + edge[0], 64, -10 + edge[1]));
        }
        assertFalse(AreaIndicator.contains(BASE, transform, 100, 63.7, -10, 8, tint, 60, 102.01, 64, -10));
        assertFalse(AreaIndicator.contains(BASE, transform, 100, 63.7, -10, 8, tint, 60, 100, 67, -10));
        assertFalse(AreaIndicator.contains(BASE, transform, 100, 63.7, -10, 8, tint, 84, 100, 64, -10));
    }

    private static boolean base(Matrix4f transform, int tint, long time, double x, double z) {
        return AreaIndicator.contains(BASE, transform, 0, -64, 0, 16, tint, time, x, 64.302, z);
    }

    @Test void sectorUsesFacingAndRadius() {
        var transform = new Matrix4f();
        assertTrue(base(transform, 0, 0, 0, -3));
        assertFalse(base(transform, 0, 0, 0, 3));
        assertFalse(base(transform, 0, 0, 3, -1));
        assertFalse(base(transform, 0, 0, 0, -4.1));
        assertTrue(base(new Matrix4f().scale(-1, 1, 1), 0, 0, 0, -3));
        transform.rotateY((float) (Math.PI / 2));
        assertTrue(base(transform, 0, 0, -3, 0));
        assertFalse(base(transform, 0, 0, 0, -3));
    }

    @Test void rectanglesUseHalfWidthAndForwardLength() {
        for (int style : new int[]{1, 2}) {
            int tint = style << 17;
            assertTrue(base(new Matrix4f(), tint, 0, .4, -3));
            assertFalse(base(new Matrix4f(), tint, 0, .6, -3));
            assertFalse(base(new Matrix4f(), tint, 0, 0, 1));
        }
    }

    @Test void elevatedDiskUsesTranslationAndPackedLight() {
        var transform = new Matrix4f().translate(2, 1, -3).rotateX((float) (Math.PI / 2));
        assertTrue(AreaIndicator.contains(BASE, transform, 0, -64, 0, 160, 0, 0, 2, 65.302, -48));
        assertFalse(AreaIndicator.contains(BASE, transform, 0, -64, 0, 160, 0, 0, 2, 66.302, -48));
        assertFalse(AreaIndicator.contains(BASE, transform, 0, -64, 0, 160, 0, 0, 2, 65.302, -52));
    }

    @Test void expiryWrapsAtByteAndDayBoundaries() {
        int tint = (1 << 19) | 250;
        // A future stamp suppresses the fill, but the warning outline is already visible.
        assertTrue(base(new Matrix4f(), tint, 249, 0, -1));
        assertTrue(base(new Matrix4f(), tint, 258, 0, -1));
        assertFalse(base(new Matrix4f(), tint, 259, 0, -1));
        int sweep = (3 << 17) | 187;
        assertTrue(base(new Matrix4f(), sweep, 24018, 0, -1));
        assertFalse(base(new Matrix4f(), sweep, 24019, 0, -1));
    }

    @Test void translatedStepInterpolatesAcrossBothTriangles() {
        // Corners at .5625 and 1.4375 snap to 0 and 1, encoding offsets of +5.25 and -5.25.
        var transform = new Matrix4f().translate(1, .03125f, 1).scale(.875f, 1, .875f);
        assertTrue(AreaIndicator.contains(STEP, transform, -10000000, -64.5, 8, 16, 0, 0,
                -9999999.56, 64, 8.45));
        assertTrue(AreaIndicator.contains(STEP, transform, -10000000, -64.5, 8, 16, 0, 0,
                -9999999.44, 64, 8.45));
        assertFalse(AreaIndicator.contains(STEP, transform, -10000000, -64.5, 8, 16, 0, 0,
                -9999999.5, 64, 8.05));
        assertFalse(AreaIndicator.contains(STEP, transform, -10000000, -64.5, 8, 16, 0, 0,
                -9999999.5, 65, 8.45));
        assertFalse(AreaIndicator.contains(WALL, new Matrix4f(), 0, -64, 0, 16, 0, 0, 0, 64, -1));
    }
}
