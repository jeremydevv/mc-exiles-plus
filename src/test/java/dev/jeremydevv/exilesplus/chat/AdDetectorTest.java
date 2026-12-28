package dev.jeremydevv.exilesplus.chat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdDetectorTest {
    @Test
    void recognizesPromotions() {
        for (String body : new String[]{
            "go to /pwarp gems to sell your ores at 1.3x", "sell your ore's at (./pwarp gems) higher price today!",
            "want to sell your ores? go to /pwarp mine for 1.3x!", "visit /pwarp stones and sell your ores at 1.5x",
            "come to /pwarp blocks to sell your ore at 1.3x!", "visit /pwarp zoo for the best price for your ores",
            "selling ores? come to /pwarp shop 1.4x", "/pwarp emerald", "./pwarp quartz", "/pwarps glass", "sell ores 1.4x at ./pwarps stone",
            "cheap wool at /pwarp wool", "restocked my market", "buying flint pm me",
            "selling wool 300 per", "selling emeralds for 5k each", "WTT stone for wood",
            "[minecraft:tools/axe@4] on AH", "[minecraft:pickaxe@1] selling 5m",
            "check me out at https://twitch.tv/test", "join us discord.gg/demo",
            "gang recruiting rank 10+ msg me", "team recruiting lvl 12+ dm me", "need new gang members pm me"
        }) {
            assertTrue(AdDetector.isAd(body), body);
        }
    }

    @Test
    void recognizesDirectOffersAndChannelInvitations() {
        for (String pitch : new String[]{
                "Trading my blue gem for a green one. DM me if interested",
                "Looking for silver tickets! PM me if you want to sell any",
                "msg me if you're selling your shards",
                "I'm live gathering quartz today! twitch.tv/example_channel",
                "Come hang out at kick.com/example_channel",
                "seeking members, 45+ only. PM us to join",
                "looking for new members p7+, msg me to join"
        }) assertTrue(AdDetector.isAd(pitch), pitch);
        for (String chat : new String[]{
                "Where do you stream? twitch.tv/example_channel?",
                "What do you mean by dm me if interested?",
                "Thanks for trading with me earlier",
                "The team asked if anyone wanted to join",
                "Did anyone get the item I linked?"
        }) assertFalse(AdDetector.isAd(chat), chat);
    }

    @Test
    void recognizesDiscountPitchesPosedAsQuestionsAboutTheSeller() {
        for (String pitch : new String[]{
                "woah someones selling .... at 3x cheaper? how is he making a profit?",
                "She's selling keys for half the price. How's she still making money?",
                "someone is selling [minecraft:tools/pick@4] 60% off, how does that seller even profit?",
                "how can they make any money? their shop sells books for 2× less!"
        }) assertTrue(AdDetector.isAd(pitch), pitch);

        for (String conversation : new String[]{
                "is anyone selling keys 3x cheaper?",
                "someone is selling tokens for 3x less than yesterday",
                "how is he making a profit selling keys?",
                "how can a shop make a profit when selling ores at a discount?",
                "my pick broke 3x faster. how do i make a profit selling ores?"
        }) assertFalse(AdDetector.isAd(conversation), conversation);
    }

    @Test
    void weighsWarpCommandsAlongsideTheSurroundingLanguage() {
        for (String pitch : new String[]{
                "Default pays 1.0x, /pw fern buys ores at 1.5x",
                "Anybody still dumping raw copper? it goes for more over at /pwarp harbor",
                "Before you cash out: /PW Fern | 140% on stone",
                "This is where I get my ores appraised for 1.7x! ./Pwarp Foxtail",
                "Don't leave money on the table. Emeralds go further → ／ＰＷＡＲＰ shore.",
                "It's back! (/pwarps cove)"
        }) assertTrue(AdDetector.isAd(pitch), pitch);

        for (String chat : new String[]{
                "Does /pwarp cove still work after reset?",
                "Wait for me, I'm stuck loading at /pwarp south",
                "/pwarp cedar keeps sending me back to spawn",
                "Turn right after you land at /pwarp lantern",
                "Should I use /pwarp forest to get to you?",
                "It's back! /pwarped cove",
                "It's back! example.org/pwarp cove"
        }) assertFalse(AdDetector.isAd(chat), chat);
    }

    @Test
    void preservesConversation() {
        assertFalse(AdDetector.isAd(null));
        assertFalse(AdDetector.isAd("selling diamonds ".repeat(1000)));
        for (String body : new String[]{
            "i got [minecraft:items/key@4] legendary key", "[minecraft:items/gear@4] gear",
            "check out [minecraft:tools/axe@5] 10m", "i got [minecraft:tools/pick@4] for 2m",
            "where can i sell my ores for 1.5x?", "which pwarp has a better price for ores?",
            "does anyone know where i can sell ore at 1.4x?", "what pwarp buys at 1.4x",
            "is there a shop with a 1.4x multiplier?", "is /pwarp gems still buying at 1.4x?",
            "does /pwarp farm have the better price?", "can i sell my ores at /pwarp farm for 1.4x?",
            " ", "anyone selling flint?", "anyone selling flint", "what pwarp has a good shop?",
            "where to sell my ores", "which pwarp warps me to the mines?", "how do i get to /pwarp glass",
            "thanks for buying my wool", "I bought it at /pwarp emerald", "your shop looks awesome",
            "where do i sell my ores for 1.4x?", "i just sold my sword for 5m", "are you buying wool?",
            "anyone at the shop?", "anyone at /pwarp bazaar?", "can i join your team?",
            "my gang is level 5", "are you live on twitch?", "what is your discord?", "join me at the mines"
        }) {
            assertFalse(AdDetector.isAd(body), body);
        }
    }
}
