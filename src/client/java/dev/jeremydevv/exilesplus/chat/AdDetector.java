package dev.jeremydevv.exilesplus.chat;

import java.util.Locale;
import java.util.regex.Pattern;

/** Local intent classifier. Inputs are binary signals, with a tanh hidden layer and one output logit. */
public final class AdDetector {
    private static final Pattern ITEM_TAG = Pattern.compile("\\[[a-z0-9_.-]+:[^\\]\\r\\n]*\\]");
    private static final Pattern DISCOUNTED_OFFER = Pattern.compile(
            "\\b(?:selling|sellin|sells|for sale|on sale)\\b.{0,160}?\\b(?:"
                    + "(?:\\d+(?:[.,]\\d+)?\\s*(?:[x×]|times)|(?:two|three|four|five|ten) times)\\s+(?:cheaper|less)"
                    + "|\\d+(?:\\.\\d+)?\\s*%\\s*(?:off|cheaper|less)|half[- ](?:price|off)|half (?:the price|as much)"
                    + "|below market (?:price|value))\\b");
    private static final Pattern SELLER_PROFIT_QUESTION = Pattern.compile(
            "\\bhow(?:\\s+(?:is|are|does|do|can)|['’]?s)\\s+"
                    + "(?:he|she|they|(?:this|that|the) (?:seller|shop|guy|player))\\s+"
                    + "(?:(?:even|still|actually|possibly)\\s+)*"
                    + "(?:mak(?:e|ing)\\s+(?:(?:a|any)\\s+)?(?:profit|money)|profit(?:ing)?|not los(?:e|ing) money)\\b");
    // An item name, price, or mention of a team alone is insufficient to hide a message.
    private static final Pattern PITCH = Pattern.compile(
        "\\b(?:pwarps?|pw|player ?warp|shop|store|market|mall|chestshop|sell(?:ing|in)?|buy(?:ing)?|trad(?:e|ing)|"
            + "wt[bst]|auction(?:ing)?|ah|restock(?:ed)?|stocked|for sale|on sale|in stock|giveaway|"
            + "stream(?:ing)?|twitch|youtube|kick|channel|discord|tiktok|subscribe|live on|"
            + "recruit(?:ing|ment)?|join(?:ing)?|invite|gang|team|guild|clan|crew|faction)s?\\b"
            + "|(?:https?://|www\\.|youtu\\.be/)|\\b(?:dm|msg|pm|whisper|message|offer|bid)\\b");
    private static final Pattern[] SIGNALS = {
        Pattern.compile("/(?:pwarps?|pw|playerwarp|shop)\\s+\\w"),
        Pattern.compile("\\b(?:pwarps?|player ?warp|shop|store|market|mall|chestshop)s?\\b"),
        Pattern.compile("\\b(?:visit|come|check|stop by|head to|go to|try|use|tp to|warp to|swing by|come by)\\b"),
        Pattern.compile("\\b(?:selling|buying|trading|auctioning|renting|offering|advertising|restocked|stocked|open(?:ed)?|restock)\\b"),
        Pattern.compile("\\b(?:wt[bst]|sellin|lf|ah)\\b"),
        Pattern.compile("\\b(?:for sale|on sale|in stock|in bulk|cheap|cheapest|best prices?|discount|deals?|shop now|sale|clearance|limited time|great prices?|fully stocked|now available)\\b"),
        Pattern.compile("\\b(?:dm|msg|message|pm|whisper|contact|offer|offers|bid)\\b"),
        Pattern.compile("[$⛃]\\s*\\d|\\b\\d[\\d,.]*[kmb]?(?:\\s*(?:coins?|dollars?|each|per|ea|a stack)|\\s*/\\s*\\w)|\\b\\d[\\d,.]*[kmb]\\b"),
        Pattern.compile("\\b(?:buy|sell|trade|shop|purchase|stock|prices?|deals?)\\b"),
        Pattern.compile("\\b(?:my|our|we|i(?:'m|m)?|just|now|new|all|today|here|there|at|from)\\b"),
        Pattern.compile("\\b(?:anyone|anybody|who|what|when|where|why|how|can|could|does|do|did|is|are|should|would|which|looking for|need|want)\\b"),
        Pattern.compile("\\?"),
        Pattern.compile("\\b(?:thanks|thank|nice|lol|lmao|yeah|yes|no|okay|ok|sure|cool|sorry|rip|bro|ty|alright)\\b"),
        Pattern.compile("\\b(?:bought|sold|traded|went|was|were|had|got|found|saw|visited|paid|yesterday|earlier|last|already|used|stopped|closed)\\b"),
        Pattern.compile("\\b(?:not|never|don't|dont|can't|cant|won't|wont|isn't|isnt|no longer|broken|bugged|work|works|working|scam|scammed)\\b"),
        Pattern.compile("\\b(?:you|your|he|she|they|their|his|her|it|that|this|those|them)\\b"),
        Pattern.compile("!"),
        Pattern.compile("\\b(?:sell|buy)\\s+(?:your\\s+)?ores?\\b"),
        Pattern.compile("\\b(?:higher|better|best|top|great|good|cheap|cheapest)\\s+(?:prices?|rates?|multiplier)\\b"),
        Pattern.compile("\\b\\d+(?:\\.\\d+)?x\\b"),
        Pattern.compile("\\b(?:sell|buy|trade|prices?|cheap|cheapest|discount|deals?|stocked|restocked|sale)\\b"),
        Pattern.compile("\\b(?:visit|come|go|head|check|use|try|stop|swing|tp|warp)\\b.{0,24}/pwarps?\\b"),
        Pattern.compile("\\b(?:where|what|how|which|does|can|could|should|anyone know|anybody know)\\b"),
        Pattern.compile("\\b(?:more|higher|better|best|most)\\b"),
        Pattern.compile("\\b(?:want|tired|looking|ready|need)\\b.{0,30}\\?"),
        Pattern.compile("\\b(?:live on|streaming on|streaming live|live now|subscribe|sub to|follow my|follow me on)\\b"),
        Pattern.compile("\\bjoin (?:my|our|the|us)\\b"),
        Pattern.compile("(?:https?://|www\\.|(?:twitch\\.tv|youtube\\.com|youtu\\.be|kick\\.com|discord\\.gg|discord\\.com/invite|tiktok\\.com)/)"),
        Pattern.compile("\\b(?:stream(?:ing|er|s)?|twitch|youtube|kick|channel|live|discord|video|tiktok)\\b"),
        Pattern.compile("\\b(?:subscribe|sub to|follow|watch|tune in|check me out|come hang|join|join up|invite|check out)\\b"),
        Pattern.compile("\\b(?:gang|team|guild|clan|group|crew|faction)s?\\b"),
        Pattern.compile("\\b(?:recruit(?:ing|ment|s)?|join(?:ing)?|members?|applications?|apply|accepting|invites?)\\b"),
        Pattern.compile("\\b(?:lvl|level|rank|minimum|min|reqs?|requirements?|prestige)\\b|\\d+\\+"),
        Pattern.compile("\\b(?:looking for|need|want|seeking)\\b"),
        Pattern.compile("\\b(?:restocked|restock|stocked)\\b"),
        Pattern.compile("\\b(?:new|open|opened)\\s+(?:store|shop|market|mall|pwarp)\\b"),
        Pattern.compile("\\b(?:trading|trade|wtt)\\b.+\\bfor\\b"),
        Pattern.compile("\\b(?:might|maybe|possibly|thinking|considering|probably)\\b"),
        Pattern.compile("^(?:what|where|how|when|who|why|which|does|did|do|are|is|can|could|should|would)\\b"),
        Pattern.compile("^(?:\\.)?/(?:pwarps?|pw)\\s+\\w+\\s*$"),
        Pattern.compile("\\b(?:one|it|him|her|that|them|this|these|those)\\b"),
        Pattern.compile("\\b(?:selling|buying|trading)\\s+(?:a|an|my|your|the|all|some)\\s+\\w"),
        Pattern.compile("\\b(?:want|looking|need)\\s+to\\s+(?:sell|buy|trade)\\b"),
        Pattern.compile("\\b(?:each|per|ea|\\d+(?:\\.\\d+)?x)\\b"),
        Pattern.compile("\\b(?:has|have|warp|warps|warped|teleport|teleports|takes|took|sent|go|goes|going|bring|brings)\\b"),
        Pattern.compile("\\b(?:ore|ores|gems|keys|tokens|blocks|spawners)\\b"),
        Pattern.compile("\\b(?:anyone|anybody|who)\\s+(?:is\\s+)?(?:selling|buying)\\b"),
        Pattern.compile("\\b(?:free|giveaway|event|auction|casino|crates?|keys?|items?|tools?|gear|armor|ores?|blocks?|spawners?|stacks?|diamonds?|emeralds?|gems?|tokens?|runes?|pets?|books?)\\b"),
        Pattern.compile("\\b(?:at|on|in|to|by|from|via)\\s+(?:/)?(?:pw|pwarps?|shop)\\b"),
        Pattern.compile("^(?:i(?:'m|m)?\\s+|we(?:'re|re)?\\s+|now\\s+)?(?:selling|buying|trading|auctioning|wt[bst]|visit|come|check|restocked|new shop|\\.?/pw)"),
    };

    private AdDetector() {}

    static String normalize(String body) {
        return ITEM_TAG.matcher(body.toLowerCase(Locale.ROOT)).replaceAll(" item ").strip();
    }

    static double[] features(String normalized) {
        double[] inputs = new double[SIGNALS.length + 1];
        for (int i = 0; i < SIGNALS.length; i++) {
            inputs[i] = SIGNALS[i].matcher(normalized).find() ? 1 : 0;
        }
        inputs[SIGNALS.length] = 1;
        return inputs;
    }

    public static boolean isAd(String body) {
        // Keep regex work bounded even when a server sends an oversized component tree.
        if (body == null || body.length() > 1024 || body.isBlank()) return false;
        String normalized = normalize(body);
        if (!PITCH.matcher(normalized).find()) return false;
        // A spectator-style pitch can look like an ordinary price question to the classifier.
        if (SELLER_PROFIT_QUESTION.matcher(normalized).find() && DISCOUNTED_OFFER.matcher(normalized).find()) return true;
        double[] inputs = features(normalized);
        double score = AdWeights.OUTPUT[AdWeights.HIDDEN.length];
        for (int i = 0; i < AdWeights.HIDDEN.length; i++) {
            double activation = 0;
            for (int j = 0; j < inputs.length; j++) {
                activation += inputs[j] * AdWeights.HIDDEN[i][j];
            }
            score += Math.tanh(activation) * AdWeights.OUTPUT[i];
        }
        return score > 1.4;
    }
}
