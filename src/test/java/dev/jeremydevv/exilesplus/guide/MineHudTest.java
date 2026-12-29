package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.counters.CounterKind;
import dev.jeremydevv.exilesplus.mines.MineEvent;
import dev.jeremydevv.exilesplus.pickaxe.PickaxeReader.Enchantment;
import dev.jeremydevv.exilesplus.pickaxe.ShardBalance.Status;
import dev.jeremydevv.exilesplus.pickaxe.ShardBalance.Upgrade;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MineHudTest {
    private static final class Metrics extends MenuArt {
        int measurements;
        final java.util.List<String> labels = new java.util.ArrayList<>();
        int width(String value) { measurements++; return value.length() * 6; }
        String fit(String value, int max) { return value; }
        void fill(int x, int y, int right, int bottom, int color) {}
        void badge(MenuBadge badge, int x, int y) { fail("Mine HUD drew a menu badge"); }
        void poi(String key, int x, int y, int scale) {}
        void label(String value, int x, int y, int color, int scale) { labels.add(value); }
    }

    @Test void offlinePreviewsAvoidUnboundItemComponents() {
        assertNull(PickaxeHud.icon(null));
        for (var event : MineEvent.values()) assertNull(MineHud.icon(event));
        for (var kind : CounterKind.values()) assertNull(CounterHud.icon(kind));
        assertFalse(PoiImages.item(null, "Diamond Ore", 0, 0));
    }

    @Test void expandedPickaxeStaysAnchoredAndFitsAllEightDetailRows() {
        var compact = new dev.jeremydevv.exilesplus.mines.MineLayout.Bounds(165, 100, 150, 143);
        var full = HudPlacement.expandedPickaxe(compact, 320, 240, 8);
        assertEquals(70, full.x());
        assertEquals(1, full.y());
        assertEquals(250, full.width());
        assertEquals(239, full.height());
        var smaller = HudPlacement.expandedPickaxe(compact, 200, 120, 8);
        assertEquals(0, smaller.x());
        assertEquals(0, smaller.y());
        assertEquals(200, smaller.width());
        assertEquals(120, smaller.height());
        var shortList = HudPlacement.expandedPickaxe(compact, 960, 540, 1);
        assertEquals(compact.x(), shortList.x());
        assertEquals(compact.y(), shortList.y());
        assertEquals(57, shortList.height());
    }

    @Test void pickaxeRowsShowMutationSeparatelyFromLevelAndBonus() {
        var art = new Metrics();
        PickaxeHud.drawRow(art, new dev.jeremydevv.exilesplus.pickaxe.PickaxeReader.Enchantment("Arc", 42, 2, 3),
                0, 150, 0);
        assertEquals(java.util.List.of("+2", "Mut. 3", "Arc", "Lv. 42"), art.labels);
        art.labels.clear();
        PickaxeHud.drawRow(art, new dev.jeremydevv.exilesplus.pickaxe.PickaxeReader.Enchantment("Arc", 100, 2),
                0, 150, 0);
        assertEquals(java.util.List.of("+2", "Arc", "Lv. 100"), art.labels);
    }

    @Test void pickaxeUpgradeDetailsPairEachPriceWithItsOwnAffordableSpend() {
        var art = new Metrics();
        var enchant = new Enchantment("Arc", 42, 2, 3);
        var price = PickaxeHud.price(new Upgrade(1_200, Status.AVAILABLE, 3, 4_500, 0), true);
        PickaxeHud.drawUpgrade(art, null, enchant, price, 0, 250, 0);
        assertEquals(java.util.List.of("1,200", "+2", "Mut. 3", "Arc", "Lv. 42", "4,500 (x3)", "Total", "Quest/level"), art.labels);
        var estimate = PickaxeHud.price(new Upgrade(1_200, Status.AVAILABLE, 2, 2_500, 0, 3, 4_500), false);
        assertEquals("", estimate.detail());
        assertEquals("2,500–4,500 (x2–3)", estimate.total());
        var uncertain = PickaxeHud.price(new Upgrade(700, Status.UNKNOWN, 0, 0, -1, 1, 700), true);
        assertEquals("Quest/level", uncertain.detail());
        assertEquals("0–700 (x0–1)", uncertain.total());
        assertEquals("700 (x1)", PickaxeHud.price(new Upgrade(700, Status.AVAILABLE, 1, 700, 0), false).total());
        assertEquals("0 (x0)", PickaxeHud.price(new Upgrade(700, Status.UNAVAILABLE, 0, 0, 200), false).total());
        assertEquals("Insufficient", PickaxeHud.price(new Upgrade(700, Status.UNAVAILABLE, 0, 0, -1), false).detail());
        assertEquals("Next upgrade", PickaxeHud.price(new Upgrade(700, Status.UNKNOWN, -1, -1, -1), false).detail());
        assertEquals("Price unavailable", PickaxeHud.price(new Upgrade(-1, Status.UNKNOWN, -1, -1, -1), false).detail());
        assertEquals("Max", PickaxeHud.price(new Upgrade(0, Status.MAX, 0, 0, 0), false).next());
    }

    @Test void upgradeMultiplierStaysVisibleWhenTheTotalCannotFit() {
        var art = new Metrics();
        var quote = new Upgrade(1_200, Status.AVAILABLE, 2, 2_500, 0, 3, 4_500);
        var price = PickaxeHud.price(quote, false);
        PickaxeHud.drawUpgrade(art, null, new Enchantment("Arc", 42), price, 0, 110, 0);
        assertTrue(art.labels.contains("(x2–3)"));
        assertFalse(art.labels.contains("Total"));
    }

    @Test void currentShardHeaderFitsTheBalanceAndAvoidsOverflow() {
        var art = new Metrics();
        int left = PickaxeHud.drawBalance(art, null, "19.2K", false, 29, 244, 19);
        assertEquals(java.util.List.of("Current Shards", "19.2K"), art.labels);
        assertTrue(left > 29);
        art.labels.clear();
        PickaxeHud.drawBalance(art, null, null, true, 29, 244, 19);
        assertEquals(java.util.List.of("Shards", "Checking…"), art.labels);
        art.labels.clear();
        PickaxeHud.drawBalance(art, null, null, false, 29, 244, 19);
        assertEquals(java.util.List.of("Shards", "Awaiting refresh"), art.labels);
        art.labels.clear();
        PickaxeHud.drawBalance(art, null, "19.2K", false, 29, 88, 19);
        assertEquals(java.util.List.of("19.2K"), art.labels);
    }

    @Test void pickaxeHintReservesSpaceForTheBoundKey() {
        var art = new Metrics();
        int end = PickaxeHud.holdHint(art, "Tab", 29, 144, 19);
        assertTrue(end >= 29);
        assertEquals(java.util.List.of("Upgrades", "Tab", "Hold"), art.labels);
        art.labels.clear();
        assertEquals(65, PickaxeHud.holdHint(art, "Extra long binding", 29, 65, 19));
        assertTrue(art.labels.isEmpty());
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
