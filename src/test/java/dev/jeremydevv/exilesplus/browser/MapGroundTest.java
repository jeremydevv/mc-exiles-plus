package dev.jeremydevv.exilesplus.browser;

import dev.jeremydevv.exilesplus.poi.WikiMapData.Ground;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MapGroundTest {
    static final Ground GRID = new Ground("ground.test.bin", 16, 16, -8, -12);

    static byte[] land() {
        byte[] data = new byte[MapGround.byteLength(GRID)];
        for (int i = 0; i < 256; i++) {
            data[3 * i] = 127;
            data[3 * i + 768] = 100;
            data[3 * i + 769] = 80;
            data[3 * i + 770] = 40;
        }
        return data;
    }

    static byte[] gzip(byte[] data) throws IOException {
        var output = new ByteArrayOutputStream();
        try (var stream = new GZIPOutputStream(output)) { stream.write(data); }
        return output.toByteArray();
    }

    @Test void decodesNorthUpRgbaAndTraversableSurface() throws IOException {
        var data = land();
        data[1] = (byte) 128;
        data[4] = 4;
        data[7] = 32;
        data[10] = 16;
        data[12] = 0;
        data[3 * 34 + 2] = 32;
        data[6 * 256 + 3 * 9] = 114;
        var map = MapGround.decode(GRID, gzip(data));
        assertEquals(0, map.index(-8, -12));
        assertEquals(-1, map.index(-8.01, -12));
        assertEquals(-1, map.index(24, 0));
        assertEquals(-1, map.index(0, Double.NaN));
        assertEquals(34, map.index(map.x(34), map.z(34)));
        assertArrayEquals(new byte[]{100, 81, 45, -1}, Arrays.copyOf(map.pixels, 4));
        assertEquals(1, map.cost(0));
        assertEquals(0, map.cost(1));
        assertEquals(0, map.cost(2));
        assertEquals(9, map.cost(3));
        assertEquals(0, map.cost(4));
        assertEquals(7, map.cost(34));
        assertEquals(50, map.height(34));
    }

    @Test void rejectsPartialOversizedEmptyAndCorruptSurveys() throws IOException {
        var data = land();
        for (int length : new int[]{data.length - 1, data.length + 1}) {
            assertThrows(IOException.class, () -> MapGround.decode(GRID, gzip(Arrays.copyOf(data, length))));
        }
        assertThrows(IOException.class, () -> MapGround.decode(GRID, gzip(new byte[data.length])));
        byte[] compressed = gzip(data);
        compressed[compressed.length - 8] ^= 1;
        assertThrows(IOException.class, () -> MapGround.decode(GRID, compressed));
    }

    @Test void usesADryDeckOverWaterButBlocksTheWaterUnderOtherOverhangs() throws IOException {
        var data = land();
        data[3 * 34 + 1] = (byte) 128;
        data[3 * 34 + 2] = 32;
        data[3 * 35 + 2] = 32;
        int lower = 6 * 256 + 3 * 9;
        data[lower] = 114;
        data[lower + 2] = 22;
        var map = MapGround.decode(GRID, gzip(data));
        assertEquals(63, map.height(34));
        assertTrue(map.cost(34) > 0);
        assertEquals(0, map.cost(35));
    }

    @Test void extendsTheDeckOverACoherentDryApproachWithoutJoiningACliff() throws IOException {
        var data = land();
        for (int cell : new int[]{34, 36, 37, 38}) data[3 * cell + 2] = 32;
        data[3 * 34 + 1] = (byte) 128;
        data[3 * 35 + 1] = (byte) 128;
        data[3 * 35 + 2] = 32;
        data[3 * 38] = (byte) 144;
        int lower = 6 * 256 + 3 * 9;
        data[lower] = 114;
        data[lower + 2] = 22;
        data[lower + 3] = 114;
        data[lower + 6] = 114;
        var map = MapGround.decode(GRID, gzip(data));
        assertEquals(63, map.height(36));
        assertEquals(63, map.height(37));
        assertEquals(50, map.height(38));
    }
}
