package dev.jeremydevv.exilesplus.poi;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumCacheTest {
    @Test void upcomingOpeningSurvivesRestartAndClearsWhenPortalCloses(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("cache/opening.txt");
        var cache = new MillenniumCache(file, Runnable::run);
        long opening = 1_777_000_000_000L;
        cache.update(opening);
        cache.update(opening + 500);
        assertEquals(opening, new MillenniumCache(file, Runnable::run).opening());
        cache.update(opening + 65_000);
        assertEquals(opening + 65_000, new MillenniumCache(file, Runnable::run).opening());
        cache.update(null);
        assertFalse(Files.exists(file));
    }
}
