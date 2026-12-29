package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.browser.MapWarp;
import dev.jeremydevv.exilesplus.guide.PoiFacts.Info;
import dev.jeremydevv.exilesplus.guide.PoiFacts.Row;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.List;
import java.util.OptionalLong;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PoiTooltipTest {
    @Test void spawnActionIsVisibleDuringPriceRefreshWithoutAGemQuote() {
        var offer = new MapWarp.Offer(OptionalLong.empty(), "spawn", MapWarp.Status.SPAWN_COMMAND);
        var panel = PoiTooltip.WarpPanel.from(offer, true);
        assertEquals("Go to spawn", panel.action());
        assertEquals("/spawn", panel.price());
        assertEquals(panel, PoiTooltip.WarpPanel.from(offer, false));
    }
    @Test void knownUnlockedWarpCanRequestAPriceWithoutOfferingTravel() {
        var offer = new MapWarp.Offer(OptionalLong.empty(), "e", MapWarp.Status.UNLOCKED);
        assertFalse(offer.direct());
        var panel = PoiTooltip.WarpPanel.from(offer, false);
        assertEquals("Unlocked", panel.price());
        assertEquals("Check price", panel.action());
        assertNull(PoiTooltip.WarpPanel.from(offer, true).action());
    }

    private final MenuArt art = new MenuArt() {
        void fill(int x, int y, int end, int bottom, int color) { }
        void badge(MenuBadge badge, int x, int y) { fail("POI tooltip drew a menu badge"); }
        int width(String value) { return value.length() * 6; }
        String fit(String value, int max) { return value.substring(0, Math.min(value.length(), Math.max(0,max / 6))); }
        void poi(String key, int x, int y, int scale) { }
        void label(String value, int x, int y, int color, int scale) { }
    };
    private final WikiPoi camp = new WikiPoi("camp:1","North","safe","camp-safe",10,64,25,"Camp","");
    private final Info elk = new Info(List.of(new Row("3× Crystal Elk", "Lv 17")), "Possible drops", "Rarity",
            List.of(new Row("Shard", "Rare", 1)));
    private final PoiTooltip tip = new PoiTooltip();

    private PoiTooltip.Card show(Info facts, boolean hud) {
        return tip.layout(art, camp, facts, 192, 240, 73, false, true, hud, "");
    }

    @Test void lockedWarpHasNoRightClickAction() {
        var locked = new MapWarp.Offer(OptionalLong.empty(), "q", MapWarp.Status.LOCKED);
        var panel = PoiTooltip.WarpPanel.from(locked, false);
        assertEquals("Warp locked", panel.price());
        assertNull(panel.action());
        assertEquals("R · Check nearby", panel.hint());
        assertNull(PoiTooltip.WarpPanel.from(locked, true).hint());
        var unknown = new MapWarp.Offer(OptionalLong.empty(), "q");
        assertEquals("Checking…", PoiTooltip.WarpPanel.from(unknown, true).price());
        assertEquals("Unverified", PoiTooltip.WarpPanel.from(unknown, false).price());
    }

    @Test void secondaryClickOnlyOpensThisMenusDropList() {
        var folded = show(elk, false);
        assertEquals("Crystal Elk", folded.lines().get(2).image());
        assertEquals("Lv 17", folded.lines().get(2).value());
        assertTrue(folded.lines().stream().anyMatch(l -> l.value().equals("Right-click")));
        assertFalse(folded.lines().stream().anyMatch(l -> l.label().equals("Shard")));
        assertTrue(tip.toggleDrops(camp, elk));
        assertTrue(show(elk, false).lines().stream().anyMatch(l -> l.label().equals("Shard") && l.value().equals("Rare")));
        assertEquals(3, show(elk, true).lines().size());
        assertTrue(tip.toggleDrops(camp, elk));
        assertEquals(folded, show(elk, false));
        tip.toggleDrops(camp, elk);
        tip.clear();
        assertEquals(folded, show(elk, false));
    }

    @Test void inWorldCardsNeverExposeAnyItemLists() {
        for (String title : List.of("Blocks","Furnisher","Offers","Possible drops")) {
            var info = new Info(List.of(), title, "Gems each", List.of(new Row("Coal Ore", "4–6")));
            assertEquals(2, show(info, true).lines().size());
            if (title.equals("Blocks")) {
                assertFalse(tip.toggleDrops(camp, info));
                assertTrue(show(info, false).lines().stream().anyMatch(l -> l.block() && l.image().equals("Coal Ore")));
            }
        }
    }

    @Test void fourPortraitsAndExpandedDropsFitSmallMenusAndScroll() {
        var mobs = IntStream.range(1, 5).mapToObj(i -> new Row(i + "× Cod","Lv 1")).toList();
        var items = IntStream.range(0, 30).mapToObj(i -> new Row("Catch " + i, "Common")).toList();
        var info = new Info(mobs, "Possible drops","Rarity",items);
        assertFalse(tip.scroll(1));
        assertTrue(tip.toggleDrops(camp, info));
        var card = show(info, false);
        assertTrue(card.height() <= 230);
        assertEquals(4, card.lines().stream().filter(l -> "Cod".equals(l.image())).count());
        assertTrue(card.lines().stream().anyMatch(l -> l.value().contains("Shift")));
    }

    @Test void sheetUsesCrispPixelsAndDistinctFaces() {
        assertTrue(Portraits.count() >= 98);
        assertEquals(0, Portraits.index("Future monster"));
        int elk = Portraits.index("Crystal Elk");
        assertNotEquals(0, elk);
        assertNotEquals(elk, Portraits.index("Feral Elk"));
        for (int i = 0; i < Portraits.count(); i++) {
            int x0 = i % 16 * 16, y0 = i / 16 * 16, filled = 0;
            for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                int alpha = Portraits.argb(x0 + x, y0 + y) >>> 24;
                assertTrue(alpha == 0 || alpha == 255);
                if (alpha == 255) filled++;
            }
            assertTrue(filled > 24 && filled < 245, "Portrait " + i);
        }
    }
}
