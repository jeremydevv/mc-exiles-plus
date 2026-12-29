package dev.jeremydevv.exilesplus.pickaxe;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShardBalanceTest {
    private final ShardBalance balance = new ShardBalance();
    private final PickaxeReader.Enchantment blast = new PickaxeReader.Enchantment("Blast", 1);

    private static Component balances(String player, String shards) {
        return Component.literal("Balances (" + player + ")\n• ꑛ2.5K\n• ꑝ" + shards);
    }

    private boolean receive(Component message, long now) {
        return balance.receive(message, "Example", alias -> !alias.equals("Other"), now);
    }

    @Test void tabRequestsMissingCurrencyWithoutReplacingVisibleGems() {
        balance.observeGems(ShardBalance.amount("1.2K"), 10);
        assertFalse(balance.demand(false, false, 10));
        assertTrue(balance.demand(true, false, 11));
        assertFalse(balance.requestOnTab(12));
        assertTrue(receive(balances("Example", "5,000"), 13));
        assertEquals("1.2K", balance.gems().display());
        assertEquals(1150, balance.gems().low());
        assertEquals(1299, balance.gems().high());
        assertEquals(10, balance.gems().observedAt());
        assertTrue(balance.gems().live());
        assertEquals("5,000", balance.shards().display());
        assertFalse(balance.requestOnTab(14));
        balance.observeGems(null, 15);
        assertEquals("2.5K", balance.gems().display());
        assertEquals(13, balance.gems().observedAt());
        assertFalse(balance.gems().live());
        assertTrue(balance.requestOnTab(13 + ShardWallet.FRESHNESS));
        assertFalse(balance.gems().fresh());
        assertEquals("Last: 2.5K", balance.gems().display());
        balance.reset();
        assertNull(balance.gems());
        assertNull(balance.shards());
    }

    @Test void tabSkipsFreshVisiblePairAndRetriesOnlyAfterBackoff() {
        balance.observe(Component.literal("Gems: 200"));
        balance.observeHud(ShardBalance.amount("0"), 1);
        assertFalse(balance.requestOnTab(2));
        balance.observeGems(null, 3);
        assertEquals("Last: 200", balance.gems().display());
        assertFalse(balance.requestOnTab(ShardWallet.FRESHNESS - 1));
        assertTrue(balance.requestOnTab(ShardWallet.FRESHNESS));
        assertFalse(balance.requestOnTab(ShardWallet.FRESHNESS + ShardWallet.BACKOFF - 1));
        assertTrue(balance.requestOnTab(ShardWallet.FRESHNESS + ShardWallet.BACKOFF));
        assertEquals("0", balance.display());
    }

    @Test void tabReadsOnlyExplicitSelfFieldsAcrossHeaderAndFooter() {
        var fields = ShardBalance.tabFields(Component.literal("Other: Gems: 99\nYour gems: 1,000"),
                Component.literal("Price: 200 shards\nYour shards: 5K\nGems: 99"));
        assertEquals(1000, fields.gems.low());
        assertEquals("5K", fields.shards.display());
        assertNull(ShardBalance.tabFields(Component.literal("Your gems: 1"), Component.literal("Your gems: 2")).gems);
    }

    @Test void teamSidebarCanSplitTheLabelAndAmountWithoutTurningPricesIntoBalances() {
        var fields = new ShardBalance.Observations();
        fields.addSidebar(Component.literal("Your gems:"), Component.literal("1,250"));
        fields.addSidebar(Component.literal("Shard price:"), Component.literal("500"));
        assertEquals(1250, fields.gems.low());
        assertNull(fields.shards);
        var rounded = ShardBalance.amount("1.2K");
        assertEquals(fields.gems, ShardBalance.refineFromTab(rounded, fields.gems));
        assertEquals(rounded, ShardBalance.refineFromTab(rounded, ShardBalance.amount("500")));
    }

    @Test void exactResponseRefinesOnlyCompatibleUnchangedVisibleBounds() {
        var gems = ShardBalance.amount("1.2K");
        var shards = ShardBalance.amount("5K");
        balance.observeGems(gems, 1);
        balance.observeHud(shards, 1);
        assertTrue(balance.requestOnTab(2));
        assertTrue(receive(Component.literal("Balances (Example)\n• ꑛ1,234\n• ꑝ5,230"), 3));
        balance.observeGems(gems, 4);
        balance.observeHud(shards, 4);
        assertEquals(1234, balance.gems().low());
        assertEquals(3, balance.gems().observedAt());
        assertEquals("5,230", balance.display());
        assertFalse(balance.requestOnTab(5));
        balance.observeGems(ShardBalance.amount("2K"), 6);
        balance.observeHud(ShardBalance.amount("6K"), 6);
        assertEquals("2K", balance.gems().display());
        assertEquals("6K", balance.display());
        balance.observeGems(gems, 7);
        balance.observeHud(shards, 7);
        assertFalse(balance.gems().exact());
        assertFalse(balance.exact());
        assertFalse(balance.requestOnTab(8));
    }

    @Test void minebucksNeverFillMissingGemsInEitherGlyphOrder() {
        for (String text : List.of("\ue905100 \ue90325", "100\ue905 25\ue903", "\ue90325 \ue905100", "25\ue903 100\ue905")) {
            balance.observe(hud("hud_text_plain_h6_am606500", text));
            assertEquals("25", balance.display(), text);
            assertNull(balance.gems(), text);
        }
    }

    @Test void backgroundWalletExpiresAndRequotes() {
        assertTrue(balance.request(0));
        assertFalse(balance.request(1));
        assertTrue(receive(balances("Example", "4,300"), 2));
        assertEquals("4,300", balance.display());
        assertEquals(2, balance.upgrade(blast).count());
        assertFalse(balance.request(ShardWallet.REFRESH + 1));
        assertTrue(balance.request(ShardWallet.REFRESH + 2));
        assertEquals("4,300", balance.display());
        assertFalse(balance.request(ShardWallet.FRESHNESS + 2));
        assertEquals("Last: 4,300", balance.display());
        assertEquals(2, balance.upgrade(blast).count());
        assertFalse(balance.request(ShardWallet.REFRESH + ShardWallet.BACKOFF + 1));
        assertTrue(balance.request(ShardWallet.REFRESH + ShardWallet.BACKOFF + 2));
        assertEquals("Last: 4,300", balance.display());
        assertFalse(balance.request(ShardWallet.RETENTION + 2));
        assertNull(balance.display());
        assertEquals(-1, balance.upgrade(blast).count());
    }

    @Test void refreshRequotesWithoutAnUnknownInterval() {
        assertTrue(balance.request(0));
        assertTrue(receive(balances("Example", "4,300"), 1));
        assertTrue(balance.request(ShardWallet.REFRESH + 1));
        assertEquals(2, balance.upgrade(blast).count());
        assertTrue(receive(balances("Example", "0"), ShardWallet.REFRESH + 2));
        assertEquals("0", balance.display());
        assertEquals(0, balance.upgrade(blast).count());
        assertFalse(balance.request(ShardWallet.FRESHNESS + 1));
    }

    @Test void unrelatedCommandsCannotStarveBackgroundRefresh() {
        for (String command : List.of("warps", "collectibles", "ah", "spawn")) {
            balance.manualRequest(command, 0);
        }
        assertTrue(balance.request(1));
        balance.manualRequest("warps", 2);
        assertFalse(receive(balances("Example", "5K"), 3));
        assertEquals("5K", balance.display());
        balance.manualRequest("collectibles", ShardWallet.REFRESH + 2);
        assertTrue(balance.request(ShardWallet.REFRESH + 3));
    }

    @Test void ambiguousOverlapDisarmsHidingAndAliasLearningWithoutExtendingBackoff() {
        assertTrue(balance.request(0));
        assertTrue(balance.refreshing(1));
        balance.manualRequest("unknownAlias", 2);
        assertFalse(balance.refreshing(3));
        assertFalse(balance.receive(balances("Alias", "99K"), "Example", name -> true, 4));
        assertNull(balance.display());
        balance.manualRequest("warps", ShardWallet.BACKOFF - 1);
        assertTrue(balance.request(ShardWallet.BACKOFF));
        assertTrue(balance.refreshing(ShardWallet.BACKOFF + 1));
        assertFalse(balance.refreshing(ShardWallet.BACKOFF + ShardWallet.TIMEOUT));
        balance.manualRequest("balance", ShardWallet.BACKOFF + ShardWallet.TIMEOUT);
        assertTrue(balance.refreshing(ShardWallet.BACKOFF + ShardWallet.TIMEOUT + 1));
    }

    @Test void briefHudGapKeepsLastReadingAndAllowsBackgroundRefresh() {
        balance.observeHud(ShardBalance.parse(Component.literal("Shards: 4,300")), 1);
        assertFalse(balance.request(2));
        balance.observeHud(null, 3);
        assertEquals("Last: 4,300", balance.display());
        assertTrue(balance.request(4));
        assertTrue(balance.refreshing(5));
        assertTrue(receive(balances("Example", "0"), 6));
        assertEquals("0", balance.display());
        assertFalse(balance.refreshing(7));
    }

    @Test void targetedQueriesStayVisibleAndNeverBindTheirAccount() {
        assertTrue(balance.request(0));
        balance.manualRequest("bal Other", 1);
        assertFalse(balance.receive(balances("Other", "99K"), "Example", name -> true, 2));
        assertNull(balance.display());
        assertFalse(receive(balances("Example", "5K"), 3));
        assertEquals("5K", balance.display());
        balance.manualRequest("balance Other", 4);
        balance.manualRequest("bal", 5);
        assertFalse(balance.receive(balances("Other", "99K"), "Example", name -> true, 6));
        assertEquals("5K", balance.display());
    }

    @Test void delayedTargetedReplyCannotBindAnAliasDuringTheNextSelfQuery() {
        balance.manualRequest("bal Other", 0);
        long delayed = ShardWallet.TIMEOUT + 1;
        assertFalse(balance.request(delayed));
        balance.manualRequest("bal", delayed);
        assertFalse(balance.receive(balances("DifferentAlias", "99K"), "Example", name -> true, delayed + 1));
        assertNull(balance.display());
        balance.manualRequest("warps", ShardWallet.BACKOFF - 2);
        assertFalse(balance.request(ShardWallet.BACKOFF - 1));
        assertTrue(balance.request(ShardWallet.BACKOFF));
        assertTrue(balance.receive(balances("OwnAlias", "5K"), "Example", name -> true, ShardWallet.BACKOFF + 1));
        assertEquals("5K", balance.display());
    }

    @Test void switchingPickaxesRetainsFreshAccountReplyAndPendingCooldown() {
        assertTrue(balance.request(0));
        balance.clearReadings();
        assertFalse(balance.request(1));
        assertTrue(receive(balances("Example", "5K"), 2));
        balance.clearReadings();
        assertNull(balance.display());
        balance.observeMenu(null, 3);
        assertEquals("5K", balance.display());
        assertFalse(balance.request(3));
        balance.reset();
        balance.observeMenu(null, 4);
        assertNull(balance.display());
        assertTrue(balance.request(4));
    }

    @Test void onlyOwnCompleteWalletCanSatisfyBackgroundRequest() {
        assertTrue(balance.request(0));
        assertFalse(receive(balances("Other", "5K"), 1));
        for (String value : new String[]{"+500", "-10", "5,00", "500 shards", "5K\nCost: 20"}) {
            assertFalse(receive(balances("Example", value), 1));
        }
        assertFalse(receive(Component.literal("Shards: 400"), 1));
        assertNull(balance.display());
        assertTrue(receive(balances("Example", "1.2K"), 2));
        assertFalse(balance.exact());
        assertEquals("1.2K", balance.display());
        assertFalse(receive(balances("Example", "0"), 3));
        assertEquals("0", balance.display());
    }

    @Test void lateAndManualResponsesStayVisible() {
        assertTrue(balance.request(0));
        assertFalse(receive(balances("Example", "1"), ShardWallet.TIMEOUT));
        assertEquals("1", balance.display());
        balance.reset();
        assertTrue(balance.request(0));
        balance.manualRequest("bal", 1);
        assertFalse(receive(balances("Example", "2"), 2));
        assertEquals("2", balance.display());
        balance.reset();
        assertNull(balance.display());
        assertFalse(receive(balances("Example", "3"), 3));
    }

    @Test void freshAutomaticQueryLearnsOnlyAnExclusiveSelfAlias() {
        var reply = balances("Alias", "25K");
        assertFalse(balance.receive(reply, "Example", name -> true, 0));
        assertNull(balance.display());
        assertTrue(balance.request(1));
        assertFalse(balance.receive(balances("Other", "99K"), "Example", name -> false, 2));
        assertNull(balance.display());
        assertTrue(balance.receive(reply, "Example", name -> true, 3));
        assertEquals("25K", balance.display());
        assertFalse(balance.receive(balances("Other", "99K"), "Example", name -> true, 4));
        balance.manualRequest("bal", 5);
        assertFalse(balance.receive(balances("Other", "99K"), "Example", name -> true, 6));
        assertEquals("25K", balance.display());
    }

    @Test void bareSelfQueryLearnsWalletAliasForThisConnectionOnly() {
        var reply = Component.literal("Balances (Alias)\n• ꑛ1.25M\n• ꑝ25K");
        balance.manualRequest("bal", 1);
        assertFalse(receive(reply, 2));
        assertEquals("25K", balance.display());
        assertTrue(balance.upgrade(blast).count() > 0);
        assertTrue(balance.request(ShardWallet.FRESHNESS + 2));
        assertTrue(receive(reply, ShardWallet.FRESHNESS + 3));
        balance.reset();
        assertFalse(receive(reply, 4));
        assertNull(balance.display());
    }

    @Test void otherCommandsAndLateSelfQueriesCannotTeachAnAlias() {
        for (String command : new String[]{"bal Other", "balance Other", "ah"}) {
            balance.manualRequest(command, 0);
            assertFalse(balance.receive(balances("Other", "5K"), "Example", alias -> true, 1));
            assertNull(balance.display());
        }
        balance.manualRequest("balance", 0);
        assertFalse(balance.receive(balances("Other", "5K"), "Example", alias -> true, ShardWallet.TIMEOUT));
        assertNull(balance.display());
        balance.manualRequest("bal", 1);
        balance.manualRequest("bal Other", 2);
        assertFalse(balance.receive(balances("Other", "5K"), "Example", alias -> true, 3));
        assertNull(balance.display());
    }

    @Test void failedRequestsBackOffAndLiveMenuTakesPriority() {
        assertTrue(balance.request(0));
        assertFalse(balance.request(ShardWallet.BACKOFF - 1));
        assertTrue(balance.request(ShardWallet.BACKOFF));
        balance.observeMenu(ShardBalance.parse(Component.literal("Shards: 0")), ShardWallet.BACKOFF + 1);
        assertTrue(receive(balances("Example", "5K"), ShardWallet.BACKOFF + 2));
        assertEquals("0", balance.display());
        balance.observeMenu(null, ShardWallet.BACKOFF + 3);
        assertEquals("5K", balance.display());
    }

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
        assertEquals("345K", balance.gems().display());
        assertFalse(balance.gems().exact());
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
