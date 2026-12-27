package dev.jeremydevv.exilesplus.browser;

import dev.jeremydevv.exilesplus.poi.WikiMapData.Ground;
import java.io.IOException;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MapDetailTest {
    @Test void flatAreasStayUniformAndBordersAreOpaque() throws IOException {
        var ground = MapGround.decode(MapGroundTest.GRID, MapGroundTest.gzip(MapGroundTest.land()));
        var tile = MapDetail.build(ground, 0, 0);
        assertEquals(64, tile.width());
        assertEquals(64, tile.height());
        assertEquals(32, tile.metresWide());
        assertTrue(tile.warm(0, 0));
        assertTrue(tile.covers(-8,-12,24,20));
        assertFalse(tile.covers(-9,-12,24,20));
        for (int i=0; i<tile.rgba().length; i++) assertEquals(ground.pixels[i % 4], tile.rgba()[i]);
    }

    @Test void aNarrowBrightPathStaysCenteredAndSharpeningDoesNotCreateHalos() throws IOException {
        var data = MapGroundTest.land();
        for (int i=0; i<256; i++) {
            int v = i % 16 == 7 ? 200 : 20;
            Arrays.fill(data, 768+3*i, 771+3*i, (byte)v);
        }
        var ground = MapGround.decode(MapGroundTest.GRID, MapGroundTest.gzip(data));
        var tile = MapDetail.build(ground, 0, 0);
        int low = ground.pixels[0]&255, high = ground.pixels[28]&255;
        for (int x=0; x<64; x++) {
            int red = tile.rgba()[4*x]&255;
            assertTrue(red>=low && red<=high);
            assertEquals(x>=28 && x<32, red > (low+high)/2);
            if (x==29 || x==30) assertEquals(high,red);
        }
    }

    @Test void translatedHighResolutionWindowsShareIdenticalPixelsIncludingTheirEdges() throws IOException {
        var grid = new Ground("ground.test.bin", 384, 48, -512, -128);
        byte[] data = new byte[MapGround.byteLength(grid)];
        for (int i=0; i<384*48; i++) {
            data[i*3]=127;
            for (int k=0; k<3; k++) data[384*48*3+i*3+k]=(byte)((i*17+k*23)%211);
        }
        var ground = MapGround.decode(grid, MapGroundTest.gzip(data));
        var a = MapDetail.build(ground, -375, -100);
        var b = MapDetail.build(ground, 140, -100);
        assertTrue(a.warm(-375, -100));
        assertFalse(a.warm(-140, -100));
        assertTrue(a.covers(-268,-128,-12,-32));
        assertTrue(b.warm(140,-100));
        int delta = (b.x()-a.x()) / MapGround.CELL * MapDetail.SCALE;
        assertEquals(512, delta);
        for (int y=0; y<a.height(); y++) {
            int src = 4*(y*a.width()+delta);
            int dst = 4*y*b.width();
            int length = (a.width()-delta)*4;
            assertTrue(Arrays.equals(a.rgba(),src,src+length,b.rgba(),dst,dst+length));
        }
    }
}
