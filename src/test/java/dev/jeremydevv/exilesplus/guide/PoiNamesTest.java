package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.poi.WikiPoi;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PoiNamesTest {
    private static WikiPoi npc(String name, String role, String icon) {
        return new WikiPoi("npc-test", name, "npc", icon, 0, 0, 0, "NPC", role);
    }

    @Test void shopFirstWithoutChangingTheWikiIdentity() {
        var shop = npc("Sawyer", "Furnisher", "npc-buy");
        assertEquals("Furnisher - Sawyer", PoiNames.display(shop));
        assertEquals("Sawyer", shop.name());
        assertTrue(PoiNames.matches(shop, "sawyer"));
        assertTrue(PoiNames.matches(shop, "furnisher"));
        assertTrue(PoiNames.matches(shop, "furnisher - sawyer"));
        assertTrue(PoiNames.matches(shop, "#npc"));
        assertFalse(PoiNames.matches(shop, "#shop"));
        assertEquals("Stock Market - Reginald", PoiNames.display(npc("Reginald", "Stock Market", "npc-sell")));
    }

    @Test void neverShowMysteryNamesOrDanglingSeparators() {
        assertEquals("Black Market", PoiNames.display(npc("???????", "Black Market", "npc-buy")));
        assertEquals("Gemologist", PoiNames.display(npc("Gemologist", "", "npc-sell")));
        assertEquals("Armory", PoiNames.display(npc("Armory", "Armory", "npc-buy")));
        assertEquals("Tessa", PoiNames.display(npc("Tessa", "Guide", "npc-special")));
        assertEquals("Architect", PoiNames.display(npc("???????", "Architect", "npc-special")));
    }
}
