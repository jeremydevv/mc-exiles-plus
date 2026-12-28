package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.counters.CounterKind;
import dev.jeremydevv.exilesplus.mines.MineEvent;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MineHudTest {
    private static final class Metrics extends MenuArt {
        int measurements;
        int width(String value) { measurements++; return value.length() * 6; }
        String fit(String value, int max) { return value; }
        void fill(int x, int y, int right, int bottom, int color) {}
        void badge(MenuBadge badge, int x, int y) { fail("Mine HUD drew a menu badge"); }
        void poi(String key, int x, int y, int scale) {}
        void label(String value, int x, int y, int color, int scale) {}
    }

    @Test void offlinePreviewsAvoidUnboundItemComponents() {
        assertNull(PickaxeHud.icon(null));
        for (var event : MineEvent.values()) assertNull(MineHud.icon(event));
        for (var kind : CounterKind.values()) assertNull(CounterHud.icon(kind));
        assertFalse(PoiImages.item(null, "Diamond Ore", 0, 0));
    }

    @Test void compactLabelsReuseMeasurementsAndKeepTimerPrecision() {
        var art = new Metrics();
        var event = MineEvent.LAKESIDE;
        var label = MineHud.label(art, event, "Opens in 9:14", true, 126, 1000);
        assertEquals("Opens in 9:14", label.value());
        int first = art.measurements;
        for (int frame = 1; frame < 144; frame++) {
            assertSame(label, MineHud.label(art, event, "Opens in 9:14", true, 126, 1000 + 6 * frame));
        }
        assertEquals(first, art.measurements);
        var next = MineHud.label(art, event, "Opens in 9:13", true, 126, 1900);
        assertEquals("Opens in 9:13", next.value());
        assertEquals("Opens in 9:14", MineHud.label(art, event, "Opens in 9:14", false, 136, 1900).value());
        assertEquals("End ≤0:59", MineHud.label(art, MineEvent.MILLENNIUM, "Closes within 0:59", true, 126, 1900).value());
        assertTrue(art.measurements > first);
    }

    @Test void namedElderMapsReserveTheirOwnMaterialLinesWithoutChangingOtherRows() {
        var lines = java.util.List.of("Elder · Andesite  11,999/12,000 · 99.9%",
                "Elder · Deepslate Diamond Ore  3/200 · 1.5%", "Elder  0/800 · 0%", "Standard  25%");
        assertEquals(new CounterHud.Label("Elder · Andesite", "11,999", "12,000", "99.9%", ""),
                CounterHud.label(lines.getFirst()));
        assertEquals("Elder · Deepslate Diamond Ore", CounterHud.label(lines.get(1)).name());
        assertFalse(CounterHud.label(lines.get(2)).namedElder());
        assertEquals(6, CounterHud.rowUnits(CounterKind.MAP, lines, 190));
        assertEquals(4, CounterHud.rowUnits(CounterKind.MAP, lines, 136));
        assertEquals(4, CounterHud.rowUnits(CounterKind.MAP, lines, 84));
    }

    @Test void counterLabelsKeepWholeNamesAndSeparateExactBlockColumns() {
        var luxury = CounterHud.label("Luxury  12,468/14,118 · 88.3%");
        assertEquals(new CounterHud.Label("Luxury", "12,468", "14,118", "88.3%", ""), luxury);
        var contract = CounterHud.label("Stonecutter  0/3,550 · 0%");
        assertEquals(new CounterHud.Label("Stonecutter", "0", "3,550", "0%", ""), contract);
        assertEquals("Ready to claim", CounterHud.label("Weathered  Ready to claim").other());
    }
}
