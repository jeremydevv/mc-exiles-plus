package dev.jeremydevv.exilesplus.pickaxe;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShardBalanceTest {
    private final ShardBalance balance = new ShardBalance();
    private final PickaxeReader.Enchantment blast = new PickaxeReader.Enchantment("Blast", 1);

    @Test void zeroIsDistinctFromUnknownAndClearsOnWorldChange() {
        assertNull(balance.display());
        assertEquals(ShardBalance.Status.UNKNOWN, balance.upgrade(blast).status());
        balance.observe(Component.literal("Shards: 0"));
        assertEquals("0", balance.display());
        assertTrue(balance.exact());
        assertEquals(ShardBalance.Status.UNAVAILABLE, balance.upgrade(blast).status());
        assertEquals(balance.upgrade(blast).cost(), balance.upgrade(blast).missing());
        balance.reset();
        assertNull(balance.display());
        assertEquals(-1, balance.upgrade(blast).count());
    }

    @Test void exactBalanceQuotesConsecutiveLevelsWithoutSpendingBonusLevels() {
        int cost = EnchantCosts.next("Blast", 1, 0) + EnchantCosts.next("Blast", 2, 0);
        balance.observe(Component.literal("Your shards: " + cost));
        var upgrade = balance.upgrade(new PickaxeReader.Enchantment("Blast", 1, 4));
        assertEquals(2, upgrade.count());
        assertEquals(cost, upgrade.total());
        assertEquals(ShardBalance.Status.AVAILABLE, upgrade.status());
        assertSame(upgrade, balance.upgrade(new PickaxeReader.Enchantment("Blast", 1, 4)));
        assertEquals(ShardBalance.Status.MAX, balance.upgrade(new PickaxeReader.Enchantment("Blast", 100)).status());
    }

    @Test void readsMappedGlyphAndAvoidsFalsePrecision() {
        var font = new FontDescription.Resource(Identifier.parse("minebounds:hud_text_plain_h8_am751500"));
        balance.observe(Component.literal("\ue903").withStyle(style -> style.withFont(font)).append("1.2K"));
        assertEquals("1.2K", balance.display());
        assertFalse(balance.exact());
        assertEquals(-1, balance.upgrade(blast).missing());
        balance.observe(Component.literal("\ue903 4,000"));
        assertNull(balance.display());
    }

    @Test void rejectsPricesAndRewardsAndMalformedValues() {
        for (String text : new String[]{"Cost: 400 shards", "+3,000 shards", "Shards: +400",
                "Shards: 1,00", "Reward: Shards: 20", "Shards: 3.5", "Shards: 999999999999999999T"}) {
            balance.observe(Component.literal(text));
            assertNull(balance.display(), text);
        }
    }

    @Test void isolatesShardsInThreeCurrencyStrip() {
        var font = new FontDescription.Resource(Identifier.parse("minebounds:hud_text_plain_h8_am751500"));
        var strip = Component.literal("\ue904 750\ue101\ue903 12,345\ue102\ue905 99")
                .withStyle(style -> style.withFont(font));
        balance.observe(strip);
        assertEquals("12,345", balance.display());
        balance.observe(Component.literal("750\ue904 12,345\ue903 99\ue905").withStyle(style -> style.withFont(font)));
        assertEquals("12,345", balance.display());
        balance.observe(Component.literal("Turbo 73% ").append(strip).append("  Rank B"));
        assertEquals("12,345", balance.display());
        balance.observe(Component.literal("\ue904 750\ue903 12,345\ue905 99"));
        assertNull(balance.display());
    }

    private static Component hud(String font, String text) {
        var resource = new FontDescription.Resource(Identifier.parse("minebounds:" + font));
        return Component.literal(text).withStyle(style -> style.withFont(resource));
    }

    @Test void readsMiddleAmountFromTheActualBossHudCurrencyBar() {
        String digits = "hud_text_plain_h6_am606500";
        var bar = Component.empty()
                .append(hud("hud_glyphs_6", "\uefcd"))
                .append(hud("hud", "\uf066"))
                .append(hud(digits, "345K"))
                .append(hud("hud", "\ue010"))
                .append(hud(digits, "12.3K"))
                .append(hud("hud", "\ue017"))
                .append(hud(digits, "17"))
                .append(hud("hud", "\uf06e"))
                .append(hud("hud_glyphs_7", "\udb81\ude1b"));
        balance.observe(bar);
        assertEquals("12.3K", balance.display());
        assertFalse(balance.exact());
        balance.observe(Component.empty().append(bar).append(bar));
        assertNull(balance.display());
        balance.observe(Component.empty().append(hud("hud_glyphs_6", "\uefcd"))
                .append(hud(digits, "345K")).append(hud("hud", "\ue010")).append(hud(digits, "12.3K")));
        assertNull(balance.display());
        balance.observe(Component.empty().append(Component.literal("\uefcd")).append(hud(digits, "345K 12.3K 17")));
        assertNull(balance.display());
    }

    @Test void readsAlternateHudFontsAndRefreshesAffordabilityWhenShardsChange() {
        var bar = Component.empty()
                .append(hud("hud_glyphs_6", "\uefcd"))
                .append(hud("hud", "\uf066"))
                .append(hud("hud_text_plain_h6_am752500", "345K"))
                .append(hud("hud", "\ue010"))
                .append(hud("hud_text_plain_h6_am753500", "1,900"))
                .append(hud("hud", "\ue017"))
                .append(hud("hud_text_plain_h6_am754500", "17"));
        balance.observe(bar);
        assertEquals("1,900", balance.display());
        assertEquals(1, balance.upgrade(blast).count());
        balance.observe(Component.literal("Shards: 0"));
        assertEquals(0, balance.upgrade(blast).count());
        balance.observe(Component.literal("Shards: 4,300"));
        assertEquals(2, balance.upgrade(blast).count());
        balance.observe(Component.empty().append(hud("hud_glyphs_6", "\uefcd"))
                .append(hud("hud_text_plain_h6_am752500", "345K 1,900 17 888")));
        assertNull(balance.display());
    }

    @Test void unrelatedMenusDoNotEraseOrExtendAnObservedBalance() {
        var amount = ShardBalance.parse(Component.literal("Shard balance: 4,300"));
        balance.observeMenu(amount, 100);
        assertEquals(2, balance.upgrade(blast).count());
        balance.observeMenu(null, 1_000_000_000L);
        assertEquals("Last: 4,300", balance.display());
        assertEquals(2, balance.upgrade(blast).count());
        balance.observeMenu(null, 30_000_000_100L);
        assertNull(balance.display());
        assertEquals(-1, balance.upgrade(blast).count());
        balance.observeMenu(amount, 40_000_000_000L);
        balance.reset();
        balance.observeMenu(null, 41_000_000_000L);
        assertNull(balance.display());
    }

    @Test void reportsBoundsForCompactBalances() {
        balance.observe(Component.literal("Shards: 2K"));
        var quote = balance.upgrade(blast);
        assertEquals(EnchantCosts.quote("Blast", 1, 0, 1500).count(), quote.affordable());
        assertEquals(EnchantCosts.quote("Blast", 1, 0, 2999).count(), quote.maxAffordable());
        assertEquals(EnchantCosts.quote("Blast", 1, 0, 2999).total(), quote.maxTotal());
        balance.observe(Component.literal("Shards: 1.234K"));
        assertTrue(balance.exact());
    }
}
