package dev.jeremydevv.exilesplus.chat;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ChatLineTest {
    private static final String RANK = "\uE001\uA8EC [SampleMiner Head] \uE003Nick\uE004: ";

    @Test void reportsOnlyAdsHiddenByTheAdSetting() {
        var ad = ChatLine.fromGame(RANK + "Trading my gem for an axe. DM me if interested");
        var settings = ChatSettings.DEFAULT.toggleAds();
        assertEquals(ChatLine.Visibility.SHOW, ad.visibility(ChatSettings.DEFAULT));
        assertEquals(ChatLine.Visibility.BLOCKED_AD, ad.visibility(settings));
        assertEquals(ChatLine.Visibility.BLOCKED_AD, ad.visibility(settings.toggleShowBlockedAds()));
        assertEquals(ChatLine.Visibility.HIDE, ad.visibility(settings.toggle(ChatCategory.PUBLIC)));
        assertEquals(ChatLine.Visibility.HIDE, ad.visibility(settings.withPhrases(List.of("gem"))));
        assertEquals(ChatLine.Visibility.SHOW, new ChatLine(ChatCategory.PRIVATE, ad.body()).visibility(settings));
    }

    @Test void readsResourcePackChatAndIgnoresTheDecoratedSender() {
        var line = ChatLine.fromGame("§a" + RANK + "buying flint: pm me");
        assertEquals(new ChatLine(ChatCategory.PUBLIC, "buying flint: pm me"), line);
        assertTrue(line.visible(ChatSettings.DEFAULT.withPhrases(List.of("SampleMiner"))));
        assertFalse(line.visible(ChatSettings.DEFAULT.withPhrases(List.of("flint"))));
        assertTrue(line.visible(ChatSettings.DEFAULT));
        assertFalse(line.visible(ChatSettings.DEFAULT.toggleAds()));
        assertTrue(ChatLine.fromGame(RANK + "Which pwarp sells flint?").visible(ChatSettings.DEFAULT.toggleAds()));
    }

    @Test void directChatCanBeHiddenSeparatelyAndNeverTriggersPublicAdMuting() {
        for (String header : List.of("< [.Sample Head] .Sample » me > ", "< me » [Sample Head] Sample > ")) {
            var line = ChatLine.fromGame(header + "/pwarp quartz");
            assertEquals(new ChatLine(ChatCategory.PRIVATE, "/pwarp quartz"), line);
            assertTrue(line.visible(ChatSettings.DEFAULT.toggleAds().toggle(ChatCategory.PUBLIC)));
            assertFalse(line.visible(ChatSettings.DEFAULT.toggle(ChatCategory.PRIVATE)));
            assertFalse(line.visible(ChatSettings.DEFAULT.withPhrases(List.of("quartz"))));
        }
    }

    @Test void mutesTheIndirectPitchOnlyInPublicChatWithMuteAdsEnabled() {
        String body = "woah someones selling keys at 3x cheaper? how is he making a profit?";
        var publicLine = ChatLine.fromGame(RANK + body);
        assertTrue(publicLine.visible(ChatSettings.DEFAULT));
        assertFalse(publicLine.visible(ChatSettings.DEFAULT.toggleAds()));
        assertTrue(ChatLine.fromGame("< [Miner Head] Miner » me > " + body)
                .visible(ChatSettings.DEFAULT.toggleAds()));
    }

    @Test void keepsServerAnnouncementsDistinctFromTheirMentionInPlayerChat() {
        String prestige = "✦ [Miner Head] Miner reached prestige 42";
        String purchase = "\n✦ Store purchases\n\n          Miner bought Quarrier rank\n          from minebounds.com/shop.\n";
        assertEquals(ChatCategory.PROGRESS, ChatLine.fromGame(prestige).category());
        assertEquals(ChatCategory.PROGRESS, ChatLine.fromGame("You ranked up to G.").category());
        assertEquals(ChatCategory.STORE, ChatLine.fromGame(purchase).category());
        assertEquals(ChatCategory.SERVER, ChatLine.fromGame("Usage: /shop <name>").category());
        assertEquals(ChatCategory.SERVER, ChatLine.fromGame("Echo Shifted: Echo 6").category());
        assertTrue(ChatLine.fromGame("The Millennium Mine portal is now open!")
                .visible(ChatSettings.DEFAULT.withPhrases(List.of("mine")).toggleAds()));
        assertEquals(ChatCategory.PUBLIC, ChatLine.fromGame(RANK + prestige).category());
        assertEquals(ChatCategory.PUBLIC, ChatLine.fromGame(RANK + purchase).category());
        assertFalse(ChatLine.fromGame(prestige).visible(ChatSettings.DEFAULT.toggle(ChatCategory.PROGRESS)));
        assertTrue(ChatLine.fromGame("A teleport request is waiting.").visible(ChatSettings.DEFAULT.toggle(ChatCategory.PROGRESS)));
    }
}
