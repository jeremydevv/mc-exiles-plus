package dev.jeremydevv.exilesplus.browser;

import dev.jeremydevv.exilesplus.poi.WikiMapData.Ground;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static dev.jeremydevv.exilesplus.browser.MapGroundTest.*;
import static org.junit.jupiter.api.Assertions.*;

class MapStoreTest {
    @TempDir Path directory;

    @Test void atomicallyReplacesTheCachedSurveyAndPreservesLastGoodOnFailure() throws IOException {
        Path file = directory.resolve("cache/terrain.bin");
        var compressed = gzip(land());
        MapStore.save(file, GRID, compressed);
        assertEquals(GRID, MapStore.read(file).grid);
        var replacement = new Ground("ground.next.bin", 16, 16, 8, 16);
        MapStore.save(file, replacement, compressed);
        assertThrows(IOException.class, () -> MapStore.save(file, GRID, new byte[4_000_001]));
        var map = MapStore.read(file);
        assertEquals(replacement, map.grid);
        assertArrayEquals(MapGround.decode(GRID, compressed).pixels, map.pixels);
    }

    @Test void rejectsTruncatedAndMalformedCacheEntries() throws IOException {
        Path file = directory.resolve("terrain.bin");
        MapStore.save(file, GRID, gzip(land()));
        var data = Files.readAllBytes(file);
        Files.write(file, Arrays.copyOf(data, data.length - 1));
        assertThrows(IOException.class, () -> MapStore.read(file));
        data[6] = '/';
        Files.write(file, data);
        assertThrows(IOException.class, () -> MapStore.read(file));
    }
}
