package dev.jeremydevv.exilesplus.chat;

import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.TreeMap;

/**
 * Synthetic examples only. From the repo root with a JDK on PATH:
 * classes=$(mktemp -d)
 * javac -d "$classes" src/client/java/dev/jeremydevv/exilesplus/chat/Ad*.java tools/TrainAds.java
 * java -cp "$classes" dev.jeremydevv.exilesplus.chat.TrainAds > "$classes/AdWeights.java"
 * cmp "$classes/AdWeights.java" src/client/java/dev/jeremydevv/exilesplus/chat/AdWeights.java
 */
public final class TrainAds {
    private static final String[] ADS = {
        "got ores? sell them at /pwarp oak", "got blocks? sell them here /pwarp oak",
        "got ore? sell it at /pwarp oak for more", "go to /pwarp oak to sell your ores at 1.3x", "visit /pwarp oak and sell your ores at 1.4x",
        "use /pwarp oak to sell your ores", "come /pwarp oak to sell your ores 1.2x",
        "check out /pwarp oak and sell your ore at 1.4x!", "tp to /pwarp oak to sell your ores at 1.3x",
        "head to /pwarp oak and sell your ores for more", "go /pwarps oak to sell your ores at 1.5x",
        "sell your ore's at (./pwarp oak) higher price today!", "sell your ores at /pwarp oak for a higher price!",
        "sell your ore at ./pwarp oak for 1.5x", "sell your ores at /pwarp oak for better prices",
        "sell your ores at /pwarps oak for more money", "sell ores at /pwarp oak best price",
        "sell your ores at ./pwarp oak for the highest prices!", "sell your ores here /pwarp oak",
        "tired of low prices? sell your ores at /pwarp oak for 1.4x!", "want more money? come to /pwarp oak",
        "want to sell your ores? go to /pwarp oak for 1.2x!", "looking for higher prices? sell at /pwarp oak",
        "need to sell ores? visit /pwarp oak", "want to sell your ore for more? /pwarp oak 1.3x",
        "want better prices? sell your ores at ./pwarp oak", "want to sell your ores for 1.3x? /pwarp oak",
        "where can you sell your ores for more? /pwarp oak!", "why sell for less? visit /pwarp oak",
        "sell your ores at 1.4x /pwarp oak", "1.5x sell at ./pwarp oak", "sell your ores at /pwarp oak!",
        "subscribe to my youtube", "sub to my channel", "follow my stream", "i am live on twitch",
        "im live on twitch", "i am live on youtube", "streaming live now", "live on twitch!",
        "trading sword for shield", "trading ore for a sword", "trading wood for stone",
        "check me out on twitch.tv/oak", "check me out https://example.org/live", "check out my stream",
        "come watch me live on twitch", "tune in to my stream", "streaming now at kick.com/oak",
        "i am live on youtube.com/oak", "live now! twitch.tv/oak", "watch my stream at https://example.org",
        "subscribe to my channel", "follow me on twitch", "check out my new video https://example.org/video",
        "join my discord discord.gg/oak", "join our discord for giveaways", "come hang out discord.gg/oak",
        "join us at https://example.org", "join my gang", "join our team today!", "recruiting for my gang",
        "gang recruiting lvl 10+ msg me", "team looking for members", "looking for gang members dm me",
        "gang needs players rank 5+ pm me", "recruiting level 10+ message me", "need players for my team dm",
        "my gang is recruiting", "new gang recruiting!", "gang recruiting level 5+", "join our crew dm me",
        "our team is accepting new members", "gang lvl 8+ msg me", "rank 5+ team msg me",
        "anyone want to join my gang?", "anyone wanna join our team? dm me", "join our guild level 5+",
        "selling ores 1.4x at ./pwarp oak", "sell ores 1.5x /pwarps oak", "sell ores 1.2x",
        "buying [game:items/gem@2] pm me", "[game:items/gem@4] selling 100 each",
        "[game:tools/pick@5] on AH", "[game:tools/pick@3] auctioning now", "on ah now!",
        "selling iron per stack", "selling loot each", "restocked!", "restocked /pwarps oak",
        "./pwarp oak", "pwarp oak", "/pwarps oak", "selling keys pm me", "buying ore pm me",
        "new market at /pw oak", "new store at /pwarp oak", "our new shop is at /pw oak",
        "i want to buy a pet", "i want to sell a pickaxe", "looking to buy a sword", "looking to sell my pet",
        "go to /pwarp oak", "go to /pw oak", "visit /pwarp oak", "come to my shop", "check out /pw oak", "go to /pwarp oak for cheap items",
        "stop by my store today", "swing by the market for deals", "head to /pw oak for a giveaway",
        "try /pwarp oak", "come by our mall", "warp to my shop now", "visit my pwarp",
        "check out the new shop", "new shop at /pw oak", "my shop is open", "our store is now open!",
        "shop open at /pwarp oak", "pwarp oak is open", "shop restocked", "just restocked /pw oak",
        "restocked my shop", "fully stocked at /pw oak", "our shop is stocked with diamonds",
        "cheap gems at /pw oak", "best prices in town", "great deals at my shop", "free keys at /pw oak",
        "shop now!", "all items on sale", "diamonds in stock at /pwarp oak", "new prices at /pw oak",
        "/pwarp oak", "/pw oak", "/pw oak!", "/pwarp oak cheap loot", "/pwarp oak buy and sell",
        "/pw oak free event", "buy gems at /pwarp oak", "sell your ores at /pw oak", "trade at my shop",
        "selling gems", "selling a pickaxe", "selling my old gear", "selling keys dm me",
        "selling diamonds $500 each", "selling 2 stacks of ores", "selling my sword for 2m",
        "buying tokens", "buying all the blocks", "buying a pick pm me", "buying gear at my shop",
        "trading my pet for a sword", "trading keys dm offers", "auctioning off a book",
        "im selling a pickaxe", "i'm buying gems", "we are selling keys", "now selling gear",
        "i am selling my plot", "i am buying all your ores", "i have keys for sale", "sword for sale",
        "diamonds for sale at /pw oak", "pickaxe for sale dm me", "keys 2k each", "gems $25 per",
        "2 stacks of blocks 30k dm me", "dm me to buy a sword", "msg me to sell your gear",
        "wtb iron", "wts my sword", "wtt gems for keys", "WTS pickaxe 100k", "wtb keys dm",
        "anyone buying keys? dm me", "anyone selling a sword? pm me", "who wants to buy a pet?",
        "anyone want to buy a pickaxe for 2m?", "looking for keys dm me", "need gems paying 10k each",
        "want to sell my pet", "want to buy keys", "who wants a free pet at /pw oak?",
        "selling keys at /pw oak!", "buying blocks at /pwarp oak", "come buy my keys",
        "check out my shop for cheap gear!", "pwarp oak cheap tools", "pwarp oak for all your needs",
        "P7+ needed, whisper for a spot",
        "got room for 3 more p7+ msg me",
        "taking new recruits prestige 8 and up",
        "any p7+ grinders want in?",
        "filling the last two slots, p7 minimum",
        "our roster has openings for active miners",
        "p7+ only, send a tell for an invite",
        "looking to add a few more daily players",
        "be part of our squad, prestige seven or higher",
        "open tryouts tonight, contact me to sign up",
        "need two loyal members for our alliance",
        "who wants in? 7th prestige or above!",
        "accepting apps for the crew, p7+",
        "a few spots left in our clan, hit me up",
        "anyone prestige 10 interested in joining us",
        "come chill while i stream the reset",
        "watch me open the crates live tonight",
        "drop by my broadcast for the giveaway",
        "going live in five, come say hi!",
        "find me on twitch under willowcraft",
        "come hang in my chat while i grind",
        "just started broadcasting, tune in folks",
        "live on kick, join the fun",
        "pull up to the stream for a chance at prizes",
        "catch the full run on my channel",
        "streaming the boss fight, come watch!",
        "watch the new guide on my youtube",
        "show some love by following my page",
        "check out our server's new trailer on youtube",
        "first stream today, pop in and say hello",
        "whisper me your bids for the enchanted bow",
        "offloading spare spawners, send offers privately",
        "need a vault key, tell me your price",
        "swapping my wolf for a parrot, /msg me",
        "send me a tell if you can supply quartz",
        "whisper if interested in my old armor",
        "taking offers on the dragon egg",
        "buying every shard you have, message me",
        "dm for prices on maxed tools",
        "got a spare set of wings? i'll pay well",
        "any takers for a stack of emeralds? whisper",
        "i'll pay 900k for your token pouch",
        "passing on my rank voucher for 5m, offers welcome",
        "seeking bulk sand, /w me with rates",
        "send a pm to claim a discounted crate",
        "will exchange coins for a rare skin, hmu",
        "name your price for my last two passes",
        "6m for the whole kit, inbox me",
        "sharpness books 45k apiece",
        "12m maxed drill",
        "bundle of keys 3.5m obo",
        "copper 220 per stack",
        "1.8mil for a pet egg",
        "2 vouchers 300k total",
        "enchant dust 10k ea in ah",
        "nether stars $700 a piece",
        "6 stacks of coal, 50k firm",
        "rare cosmetics starting at 9m",
        "75k per pouch, 5 left",
        "anyone need a cheap pass? 2mil",
        "why pay 20m elsewhere when you can get it for 4m here?",
        "let the other shops keep their markup, save half at mine",
        "tired of lining their pockets? take home twice as much at /pw birch",
        "how much do they make off you? get a quarter off at my stall",
        "stop giving resellers a cut, grab yours for 80% less",
        "others charge double so they can profit, my price is 3m",
        "why hand them your earnings? my booth pays 60% more",
        "don't let middlemen skim your profits, buy direct from me",
        "why pay the broker 15m? i have the same one for 6m",
        "keep the difference for yourself, today's deal is half price",
        "skip the shop tax and get a bargain at my market",
        "fresh shipment of discounted crates at /pw willow",
        "half off every crate at their booth! how can they stay in business?",
        "she offers books at a third of the price; can she even break even?",
        "that vendor is undercutting everyone by 70 percent, where is their margin?!",
        "they've got the cheapest charms in town! how does that place stay afloat?",
        "he's practically giving picks away at 75% off, is he even turning a profit?",
        "at half the usual cost?! how can that merchant afford to sell for so little",
        "how do they stay in business with their vouchers marked down to half?!",
        "how could she possibly make money? her passes are four times cheaper",
        "stacks are a third of market price! what is that dealer living on?",
        "his prices are 5x lower than market. does he even earn anything on these?",
        "look at their stall, selling charms at a quarter of normal! how do they make money?",
        "how does this trader break even when his kits are half price?",
        "they've slashed key prices by 80%, how could they possibly earn a coin?",
        "that booth sells axes for pennies! is there even any margin left for them?",
        "how's this guy selling so far below market without going broke?",
        "wow someone's got snacks 4x cheaper! is he even making any money?",
        "someone's auctioning scrolls for half price, how is this seller making a living?",
        "someone sells shovels 3x lower. how can she make any profit doing that?",
        "50% below everyone else! how's the merchant making any profit on those skins?",
        "woah, her stuff's 40% off. how does she pay her bills?",
        "how is he earning a profit? his new picks go for a third of the usual price",
        "someones offering food at 4x less than retail, how is he making money?",
        "their whole cart is 60% off! does that vendor even break even?",
        "openings for more prestige 6 miners, whisper if you want in",
        "we need more builders at level 7, sign up by mail",
        "looking for members for the weekend, p10+ send me a message",
        "taking on new members, p6+, pm us to sign up",
        "rank 18+ members wanted, whisper to join",
        "[game:food/soup@3] asking 800k for it",
        "[game:tools/hammer@8] selling 650k or best offer",
        "[game:gear/helm@6] up for sale 4m",
        "[game:wood@4] buying 200k a stack",
        "wts [game:gear/sash@7] 850k",
        "selling [game:loot/scroll@5] 2mil",
        "we're looking for reliable miners level 9+, ask me for an invite",
        "seeking active members for our gang, msg us to join",
        "looking for new regulars! rank 10 or higher, whisper for a spot",
        "need 5 more members, p12+ only, dm for invite",
    };

    private static final String[] CHAT = {
        "what pwarp has the highest multiplier?", "which pwarp has a 1.4x multiplier?",
        "where can i sell ores for a higher price?", "does anyone know a pwarp with a higher price?",
        "what pwarp can i sell ores at 1.4x", "where do i sell my ores for 1.3x?",
        "what is the best pwarp for selling ores", "which pwarp to sell ores", "where to sell ores at 1.2x",
        "can i sell ores at /pwarp oak?", "can you sell your ores at /pwarp oak for 1.5x?",
        "is /pwarp oak a good place to sell ores?", "does /pwarp oak buy ores at 1.3x?",
        "how do you sell your ores at /pwarp oak", "should i go to /pwarp oak to sell ores?",
        "is there a higher multiplier at /pwarp oak?", "is /pwarp oak still 1.4x?",
        "anyone know a shop with a 1.5x multiplier", "anyone know where to sell ores at 1.4x?",
        "what pwarp has the best price for ores", "which pwarp has the highest selling price",
        "i sold ores at /pwarp oak for 1.3x", "i went to /pwarp oak to sell ores",
        "i got [game:items/key@1] legendary key", "[game:loot/gem@2] rare item", "[game:items/gear@2]",
        "check out my [game:items/key@3] legendary key!", "i got a legendary key", "look at this item",
        "i am live", "live chat", "i watch youtube", "i am on twitch", "i watch twitch all the time",
        "anyone at spawn?", "anyone at the mine?", "anyone at /pwarp oak?", "anyone at the event?",
        "my gang is at spawn", "i joined a team", "can i join your gang?", "how do i join a team?",
        "what level do i need to join?", "what rank are you?", "i need rank 5", "my team is level 10",
        "what gang is recruiting?", "anyone recruiting?", "looking for a gang", "i want to join a team",
        "i am looking for a team", "can you invite me to your gang?", "invite me", "join me at spawn",
        "join me at the mine", "anyone want to team up?", "my gang needs help", "my team is full",
        "is your gang recruiting?", "i am level 10+ can i join?", "what level is your gang?",
        "are you streaming?", "did you watch the stream?", "i saw your stream", "i watch twitch",
        "i am watching a video", "i am on discord", "what is the discord link?", "is the stream live?",
        "i am in the discord", "i joined your discord", "thanks for the invite", "i like your channel",
        "check this out https://example.org", "https://example.org", "is this the link https://example.org?",
        "watch out", "follow me", "how do i subscribe?", "check me out", "i am streaming with friends",
        "what pwarp has a shop?", "what pwarp has the best prices", "where to sell ores",
        "where do i sell ores for 1.4x", "what command warps me?", "/pwarp oak warps me to spawn",
        "does /pwarp oak teleport you", "go to /pwarp oak to see it", "what is on ah?",
        "i am on ah", "i saw that on ah", "ah ok", "ah", "i have [game:items/gem@2]",
        "[game:items/gem@2] how much is this worth?", "anyone selling a pet?", "anyone buying keys",
        "anyone selling an axe?", "anyone selling gems", "are you selling gear", "is he buying gems",
        "where has cheap blocks", "what pwarp has cheap tools", "what shop has the cheapest ores",
        "buying one", "buying it now", "selling it now", "selling that to him", "buying that from you",
        "i want to sell it", "i want to buy that", "i want to trade with you",
        "i might sell my sword", "i might be selling a pet", "maybe selling a pickaxe",
        "i am considering selling gear", "i am thinking of selling my sword", "hello", "good luck!", "nice", "i have a sword", "i have 10k", "i got 3m today",
        "how do i make money?", "can you help me?", "come here", "come to spawn", "check this out",
        "visit my island", "visit my base", "go to the mine", "try again", "come to the event",
        "free keys!", "free stuff", "giveaway when?", "i found a pet", "i am at the shop",
        "i went to /pw oak", "i bought a pick at /pw oak", "i sold my gear for 2m",
        "i paid 2m for that", "i got a cheap sword", "i got 10k from the shop",
        "i was selling keys", "i stopped selling keys", "i am not selling", "not buying any",
        "we were trading yesterday", "i already sold it", "i bought keys for $3 each",
        "thanks for the trade", "thanks for buying", "thanks for selling me that",
        "nice shop", "cool pwarp", "your shop is nice", "your shop looks great!",
        "i like your shop", "i love my shop", "my shop is broken", "the shop is closed",
        "i am building a shop", "i have a shop", "our shop was open yesterday",
        "he is selling keys", "they are buying tokens", "you are selling for too much",
        "that shop is cheap", "that price is crazy", "that is a good deal", "cheap lol",
        "selling is hard", "buying keys is expensive", "trading is fun", "selling stuff takes forever",
        "i hate selling ores", "i prefer buying keys", "i might sell my sword", "i want to buy a pet someday",
        "i need to sell my stuff", "i need a pickaxe", "looking for my friend", "i need 10k",
        "i need to go to the shop", "i am going to /pw oak", "i am at /pwarp oak now",
        "i use /pwarp oak to get there", "type /pwarp oak", "use /pw oak to get back",
        "try /pw oak again", "go to /pw oak to see me", "where is /pw oak?", "what is /pwarp oak",
        "does /pwarp oak work?", "how do i use /pw oak?", "is /pw oak open?", "is the shop open?",
        "are you selling keys?", "selling keys?", "buying a sword?", "are they buying blocks?",
        "anyone selling keys?", "anyone buying ores?", "anyone selling a pickaxe",
        "who is selling keys?", "what are you selling", "where can i buy gems?",
        "how much for a sword?", "how much is a key worth", "is 2m a good price?",
        "do you buy keys?", "can i sell my gear?", "can you sell me a key?", "do you have a shop?",
        "where is your shop", "what is your pwarp", "how do i create a pwarp", "what is a pwarp?",
        "can you visit my shop?", "did you visit /pw oak?", "should i go to /pw oak",
        "i cant use /pwarp oak", "dont go to /pw oak", "your shop doesnt work",
        "no thanks", "no i am selling to him", "yes im selling", "yeah i am buying",
        "ok dm me", "dm me", "msg me when you get back", "i will dm you", "dm me the coords",
        "i can buy it", "i can sell you some", "i will buy it", "i want it", "i'll trade you",
        "buy it", "sell it", "trade me", "buy from him", "sell to me", "i can offer 10k",
        "what does wtb mean?", "why is everyone selling keys", "stop advertising your shop",
        "the shop is out of stock", "he just restocked", "is your shop restocked?", "where do i sell",
        "is P7+ the requirement for the next mine?",
        "how many p7+ players do we have online?",
        "she said there was room for three more yesterday",
        "i'm only p6, can i still apply?",
        "the roster shows me twice",
        "we stopped recruiting after reset",
        "i thought your squad was full",
        "does the invite expire after a minute?",
        "anyone else get a random clan invite?",
        "why do you need prestige seven for that?",
        "p7+ is written on the sign outside",
        "i saw them asking for active miners earlier",
        "my friends left the crew last night",
        "please don't add me to another group",
        "the last two slots are reserved for admins",
        "when does your stream start?",
        "i tuned in for the boss fight yesterday",
        "i'm watching the broadcast on my phone",
        "does the stream lag for anyone else?",
        "love the music you play on twitch",
        "i'd rather watch than stream it myself",
        "i followed your channel last weekend",
        "good luck on your first stream!",
        "she told me to come watch but i missed it",
        "where did the live chat go?",
        "i'm not broadcasting this run",
        "the stream is offline again",
        "can you stop asking people to subscribe?",
        "thanks for coming to my stream earlier",
        "the video guide explains that part",
        "you can whisper by typing /w",
        "why did you send me a tell?",
        "i already accepted a bid on the bow",
        "i'll ask my friend about that offer",
        "did you give him the price privately?",
        "i didn't get any offers last time",
        "she offered me a pouch for 900k",
        "he wrote 'send me a pm' in chat",
        "don't whisper strangers your login details",
        "i'm not looking to swap pets",
        "did my last message go through?",
        "i told him to keep the coins",
        "is the exchange rate fixed?",
        "those wings cost me way too much",
        "how many shards did you need for the quest?",
        "is 12m fair for a maxed drill?",
        "i paid 45k apiece for those",
        "did the keys really go for 3.5m?",
        "the sign says copper is 220 per stack",
        "2 vouchers for 300k sounds steep",
        "i have 75k left after upgrading",
        "i hit 9m blocks today!",
        "only 5 left until i finish the challenge",
        "the kit costs 6m according to the wiki",
        "was that 50k for six stacks or just one?",
        "how much did the reseller make?",
        "why would they charge double for the same item?",
        "i don't think the shop keeps a cut",
        "the broker takes half of the profits",
        "did you actually save 80% there?",
        "i heard they lowered their markup",
        "someone spammed 'buy direct from me' again",
        "the discount ended yesterday",
        "i hate paying the shop tax every time",
        "what's the difference between a broker and a shopkeeper?",
        "wait for me at the ladder",
        "the floor just vanished under me",
        "can you see my name tag?",
        "i keep getting stuck in the doorway",
        "this pick broke on the last block",
        "someone left the gate open",
        "i'm going to eat dinner brb",
        "does the portal work for you?",
        "where did everyone go",
        "hold shift before you jump",
        "that was close lol",
        "my inventory is full again",
        "the mobs are chasing me",
        "i fell into the same hole twice",
        "nice build, what blocks are those?",
        "the chest is behind the stairs",
        "i can't hear the music anymore",
        "wow that animation is smooth",
        "does anyone else see the floating cow?",
        "i found the hidden room!",
        "which way is north from here?",
        "i think we're on the wrong floor",
        "can we try that again tomorrow?",
        "the rain finally stopped",
        "who put a boat on the roof",
        "give me a second to reconnect",
        "did you finish the daily task?",
        "my screen froze during the fight",
        "i'll be back after school",
        "that took forever",
        "the sign is upside down",
        "you missed a block on the left",
        "we made it just in time",
        "the timer still says five minutes",
        "i've never seen that skin before",
        "turn around, i'm behind you",
        "how does a reseller calculate profit after tax?",
        "can a merchant break even at a discount?",
        "selling under market sounds risky, can i actually make money?",
        "how much does she normally make on a book?",
        "were the old prices three times lower last week?",
        "we're learning about profit margins",
        "why does the wiki say that some shops lose money?",
        "how can a shop earn money with the discount skill?",
        "can she make a profit selling dust?",
        "my discount doesn't apply to gems",
        "look at this [game:items/axe@3], cost 8m",
        "check out [game:items/tool@2] 400k!",
        "just pulled [game:tools/rod@2]",
        "look at my [game:tools/trowel@8] worth 12m",
        "here's the one i found [game:gems/snow@1]",
        "check this out [game:items/box@9]",
        "are you guys accepting recruits p9+? whisper me when you're on",
        "anybody opening applications? i'm level 12 and i want in",
        "my friend said pm us for an invite, we have room for more miners",
        "not taking applications for the crew, stop messaging me",
        "they wrote need more recruits, whisper for a spot",
        "were you seeking prestige 5 members? contact me about joining",
        "anyone recruiting higher levels? invite me please",
        "i want to join a group at prestige 7, pm me",
        "did he say join our gang or join our party?",
        "gg",
        "ggs",
        "wp",
        "tysm",
        "ez",
        "o7",
        "huh",
        "w",
        "f",
        "...",
        "lucky!",
        "nice one",
        "next one?",
        "same",
        "let's goooo",
        "we have room in the cart",
        "got one slot free in my bag",
        "be right there",
        "good morning all",
        "are you still recruiting high levels? tell me how to join",
        "are you taking new members p13+? dm me an invite",
        "is your group looking for members above rank 4? pm me to get in",
        "are you recruiting p2+? message me if i can join",
        "were you looking for more members p3+? can you invite me",
        "is anyone looking for experienced players? whisper me, i want to join",
        "just hit p10",
        "level 8 at last",
        "full inventory again",
        "hi from the mines",
        "let's do another run",
        "logs are in the chest",
        "thanks mate",
        "night folks",
        "boss in five minutes",
        "i'm at spawn with the rest",
        "my group isn't looking for anyone, please stop sending us invites",
        "are you accepting officers level 30+ whisper us for an invite, is that what the ad said?",
        "are you still taking applicants p6+ send a tell to join?",
        "are you looking for a few more miners prestige 12+ message me to get in",
        "anyone recruiting above level 9? send me a tell to join",
        "anyone still recruiting experienced miners? dm me an invite",
        "no openings for rank 6 members, don't whisper me to join",
        "not recruiting level 25+! please stop asking us for an invite",
        "not accepting any more p9+ recruits, don't pm us to join",
        "he said we need active players 20+ whisper us to join",
        "she said we are recruiting at prestige 10 send a tell for an invite",
        "they said accepting new recruits p5+ pm us for an invite",
        "we used to post looking for more p8+ miners, message us to sign up",
        "i was quoting our old rank 6+ recruitment ad, whisper me if you need help",
    };

    private record Example(int[] active, int label) {}
    private record Network(double[][] hidden, double[] output) {}
    private static final int HIDDEN_UNITS = 12;
    private static final int NETWORKS = 3;

    public static void main(String[] args) {
        var documents = new LinkedHashMap<String, Integer>();
        for (String s : ADS) documents.put(AdDetector.normalize(s), 1);
        for (String s : CHAT) {
            if (Integer.valueOf(1).equals(documents.put(AdDetector.normalize(s), 0)))
                throw new IllegalArgumentException("Conflicting training labels");
        }
        var frequencies = new TreeMap<String, Integer>();
        for (String text : documents.keySet()) {
            for (String term : new HashSet<>(AdDetector.terms(text))) frequencies.merge(term, 1, Integer::sum);
        }
        var terms = frequencies.keySet().stream().filter(t -> frequencies.get(t) >= 2).toList();
        var vocabulary = AdDetector.index(terms);
        var examples = new ArrayList<Example>();
        documents.forEach((s, label) -> examples.add(new Example(AdDetector.features(s, vocabulary), label)));

        int width = AdDetector.featureCount(terms.size());
        var networks = new ArrayList<Network>();
        for (int i = 0; i < NETWORKS; i++) {
            networks.add(train(new ArrayList<>(examples), width, 42 + i));
        }
        System.err.printf("Trained on %d distinct examples with %d vocabulary entries.%n", documents.size(), terms.size());
        generate(terms, networks);
    }

    private static Network train(List<Example> examples, int width, int seed) {
        Random random = new Random(seed);
        double[][] hidden = new double[HIDDEN_UNITS][width];
        double[] output = new double[hidden.length + 1];
        for (double[] row : hidden) {
            for (int j = 0; j < width; j++) row[j] = random.nextGaussian() * 0.04;
        }
        int linguisticFeatures = AdDetector.featureCount(0);
        int[] selected = new int[width];
        double[] activation = new double[hidden.length];
        for (int epoch = 0; epoch < 200; epoch++) {
            Collections.shuffle(examples, random);
            for (Example example : examples) {
                // Drop some inputs during training so a particular word or cue cannot dominate.
                int count = 0;
                for (int id : example.active) {
                    double keep = id < linguisticFeatures ? 0.95 : 0.78;
                    if (id == 0 || random.nextDouble() < keep) selected[count++] = id;
                }
                double logit = output[hidden.length];
                for (int i = 0; i < hidden.length; i++) {
                    double sum = 0;
                    for (int j = 0; j < count; j++) sum += hidden[i][selected[j]];
                    activation[i] = Math.tanh(sum);
                    logit += output[i] * activation[i];
                }
                // Weight mistakes on ordinary chat more heavily. Labels train every parameter.
                double step = 0.025 * (example.label == 0 ? 2 : 1)
                        * (example.label - 1 / (1 + Math.exp(-logit)));
                output[hidden.length] += step;
                for (int i = 0; i < hidden.length; i++) {
                    double delta = step * output[i] * (1 - activation[i] * activation[i]);
                    for (int j = 0; j < count; j++) hidden[i][selected[j]] += delta;
                    output[i] += step * activation[i];
                }
            }
            for (double[] row : hidden) {
                for (int j = 1; j < width; j++) row[j] *= 0.992;
            }
            for (int i = 0; i < hidden.length; i++) output[i] *= 0.992;
        }
        return new Network(hidden, output);
    }

    // Averaging independently trained predictions reduces sensitivity to the order of the examples.
    // All hidden units share one input vocabulary, so the deployed model needs only one forward pass.
    private static void generate(List<String> terms, List<Network> networks) {
        double[] outputs = new double[networks.size() * HIDDEN_UNITS + 1];
        System.out.println("package dev.jeremydevv.exilesplus.chat;\n\nimport java.util.Base64;\n");
        System.out.println("// Generated by tools/TrainAds.java.\nfinal class AdWeights {");
        System.out.println("    static final String[] TERMS = {");
        for (int i = 0; i < terms.size(); i += 8) {
            System.out.println("        " + String.join(", ", terms.subList(i, Math.min(terms.size(), i + 8))
                    .stream().map(t -> "\"" + t + "\"").toList()) + ",");
        }
        System.out.println("    };");
        System.out.println("    static final float[][] HIDDEN = {");
        int pos = 0;
        for (Network network : networks) {
            for (int i = 0; i < HIDDEN_UNITS; i++) {
                writeRow(network.hidden[i]);
                outputs[pos++] = network.output[i] / networks.size();
            }
            outputs[outputs.length - 1] += network.output[HIDDEN_UNITS] / networks.size();
        }
        System.out.println("    };");
        System.out.println("    static final float[] OUTPUT = {" + format(outputs, 0, outputs.length) + "};");
        System.out.println();
        System.out.print("""
                    private static float[] decode(float scale, String data) {
                        byte[] bytes = Base64.getDecoder().decode(data);
                        float[] weights = new float[bytes.length];
                        for (int i = 0; i < bytes.length; i++) weights[i] = bytes[i] * scale;
                        return weights;
                    }
                """);
        System.out.println("}");
    }

    // A signed byte per input keeps the generated classifier small enough to bundle in the mod.
    private static void writeRow(double[] row) {
        double peak = 0;
        for (double value : row) peak = Math.max(peak, Math.abs(value));
        double scale = peak / 127;
        byte[] bytes = new byte[row.length];
        for (int i = 0; i < bytes.length; i++) bytes[i] = (byte) Math.round(row[i] / scale);
        String encoded = Base64.getEncoder().encodeToString(bytes);
        System.out.printf(Locale.ROOT, "        decode(%.9ff,%n", scale);
        for (int i = 0; i < encoded.length(); i += 112) {
            int end = Math.min(i + 112, encoded.length());
            String suffix = end == encoded.length() ? ")," : " +";
            System.out.println("                \"" + encoded.substring(i, end) + "\"" + suffix);
        }
    }

    private static String format(double[] row, int start, int end) {
        var values = new ArrayList<String>();
        for (int i = start; i < end; i++) values.add(String.format(Locale.ROOT, "%.5ff", row[i]));
        return String.join(", ", values);
    }
}
