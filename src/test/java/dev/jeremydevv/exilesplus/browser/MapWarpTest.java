package dev.jeremydevv.exilesplus.browser;

import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MapWarpTest {
    private static WikiPoi mine(String id, String layer, String icon) {
        return new WikiPoi(id, "A fake name /warp xyz", layer, icon, 0, 70, 0, "Mine", "");
    }

    @Test void supportsOnlyKnownWaystonesAndStartsWithNoServerQuote() {
        for (char c = 'a'; c <= 'z'; c++) {
            var m = mine("waystone:" + c, "mines", Character.toString(c));
            assertEquals(Character.toString(c), MapWarp.key(m));
            assertTrue(MapWarp.offer(m).gems().isEmpty());
            assertFalse(MapWarp.offer(m).direct());
        }
        assertEquals("spawn", MapWarp.key(mine("warp:spawn", "spawn", "spawn")));
        for (String key : new String[]{"echo","delve","deadlands"}) {
            assertEquals(key, MapWarp.key(mine("waystone:" + key, "special", "special-mine")));
        }
        assertNull(MapWarp.offer(mine("elder:prestige-1","special","special-mine")));
        assertNull(MapWarp.offer(mine("config:mine-shimmer","special","special-mine")));
        assertNull(MapWarp.offer(mine("camp:a","mines","a")));
        assertNull(MapWarp.offer(mine("waystone:a","mines","b")));
    }

    @Test void aMapClickNeedsAnExplicitServerPriceIncludingFree() {
        assertFalse(new MapWarp.Offer(OptionalLong.empty(), "a").direct());
        assertTrue(new MapWarp.Offer(OptionalLong.of(0), "a").direct());
        assertTrue(new MapWarp.Offer(OptionalLong.of(1406), "a").direct());
        assertNotEquals(new MapWarp.Offer(OptionalLong.of(1406), "a"),
                new MapWarp.Offer(OptionalLong.of(1407), "a"));
    }
}
