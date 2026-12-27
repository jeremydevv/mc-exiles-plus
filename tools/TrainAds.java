package dev.jeremydevv.exilesplus.chat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;
import java.util.Random;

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
    };

    private record Example(double[] inputs, double target) {}

    public static void main(String[] args) {
        var examples = new ArrayList<Example>();
        for (String text : ADS) examples.add(new Example(AdDetector.features(AdDetector.normalize(text)), 1));
        for (String text : CHAT) examples.add(new Example(AdDetector.features(AdDetector.normalize(text)), 0));

        Random random = new Random(42);
        double[][] hidden = new double[8][examples.getFirst().inputs.length];
        double[] output = new double[hidden.length + 1];
        for (double[] row : hidden) {
            for (int j = 0; j < row.length; j++) row[j] = random.nextGaussian() * 0.2;
        }
        double[] activations = new double[hidden.length];
        for (int epoch = 0; epoch < 300; epoch++) {
            Collections.shuffle(examples, random);
            for (Example example : examples) {
                double logit = output[hidden.length];
                for (int i = 0; i < hidden.length; i++) {
                    double sum = 0;
                    for (int j = 0; j < example.inputs.length; j++) sum += hidden[i][j] * example.inputs[j];
                    activations[i] = Math.tanh(sum);
                    logit += output[i] * activations[i];
                }
                // Cross-entropy gradient with a small L2 penalty.
                double step = 0.04 * (example.target - 1 / (1 + Math.exp(-logit)));
                output[hidden.length] += step;
                for (int i = 0; i < hidden.length; i++) {
                    double delta = step * output[i] * (1 - activations[i] * activations[i]);
                    for (int j = 0; j < example.inputs.length; j++) {
                        hidden[i][j] = hidden[i][j] * 0.99996 + delta * example.inputs[j];
                    }
                    output[i] = output[i] * 0.99996 + step * activations[i];
                }
            }
        }
        System.out.println("package dev.jeremydevv.exilesplus.chat;\n\n// Generated by tools/TrainAds.java.\nfinal class AdWeights {");
        System.out.println("    static final double[][] HIDDEN = {");
        for (double[] row : hidden) System.out.println("        " + format(row) + ",");
        System.out.println("    };\n    static final double[] OUTPUT = " + format(output) + ";\n}");
    }

    private static String format(double[] row) {
        var values = new ArrayList<String>();
        for (double value : row) values.add(String.format(Locale.ROOT, "%.6f", value));
        return "{" + String.join(", ", values) + "}";
    }
}
