package dev.jeremydevv.exilesplus.chat;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** A small supervised text classifier. Every eligible message goes through the same learned decision. */
public final class AdDetector {
    private static final Pattern ITEM_TAG = Pattern.compile("\\[[a-z0-9_.-]+:[^\\]\\r\\n]*\\]");
    private static final Pattern TOKEN = Pattern.compile("[\\p{L}\\p{N}]+(?:'[\\p{L}\\p{N}]+)*|[?!]");
    private static final Pattern DIGITS = Pattern.compile("\\d+");
    private static final Pattern PLAYER_WARP = Pattern.compile(
            "(?<![\\p{L}\\p{N}_./-])\\.?/\\h*(?:pwarps?|pw)(?![\\p{L}\\p{N}_/-])");
    private static final Pattern WARP_SUPPORT_OR_DIRECTIONS = Pattern.compile(
            "\\b(?:stuck|broken|failed|error|timed out|not working|doesn't work|won't load|stopped (?:working|paying)"
                    + "|(?:sends?|sending|sent) me back|(?:turn|hang) (?:a )?(?:left|right)|after you (?:land|arrive))\\b");

    // A posted warp command adds a strong prior to the network's logit. Directions and
    // troubleshooting add less. Repeating the command never compounds the bonus.
    private static final double WARP_BOOST = 7.5;
    private static final double WARP_SUPPORT_BOOST = 1.0;

    // Language and game conventions supplement the learned word, word-pair and stem weights.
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
        Pattern.compile("\\b(?:p\\d+|(?:rank|prestige|level|lvl)\\s*\\d+)\\s*\\+|\\b(?:minimum|at least|and up|or higher)\\b"),
        Pattern.compile("\\b(?:roster|vacanc(?:y|ies)|openings?|tryouts?|squad|recruits?|slots?|members?|seats?|spots?|positions?)\\b"),
        Pattern.compile("\\b(?:dm|pm|msg|message|whisper|contact|tell|ping) (?:us|me)|\\b(?:hmu|hit me up|drop me a line|inbox me)\\b"),
        Pattern.compile("\\b(?:interested|to join|for an? invite|to sign up|to claim|with (?:bids|offers)|your bids)\\b"),
        Pattern.compile("\\b(?:said|heard|asked|told|posted|claimed|used to|was|yesterday|stopped|quit|example|mean by)\\b"),
        Pattern.compile("\\b(?:swap(?:ping)?|exchange|offload(?:ing)?|paying|taking bids|in return|asking price)\\b"),
        Pattern.compile("\\b(?:broadcast(?:ing)?|going live|tune in|come watch|come hang|on air|on camera)\\b"),
        Pattern.compile("\\b(?:cheaper|half[- ](?:price|off)|half the price|below market|discount|under market|markdown)\\b|%\\s*off\\b"),
        Pattern.compile("\\b(?:profit(?:ing)?|mak(?:e|ing) (?:any |a )?(?:money|profit)|break(?:ing)? even|not los(?:e|ing) money|stay afloat)\\b"),
        Pattern.compile("\\b(?:he|she|they|that seller|this seller|the seller|that vendor)\\b"),
        Pattern.compile("\\b(?:anyone|anybody|whoever|you|u)\\b.{0,32}\\b(?:want to sell|have (?:some|any)|interested in)\\b"),
        Pattern.compile("\\b(?:\\d+(?:[.,]\\d+)?\\s*(?:x|\u00d7|times)\\s*(?:less|lower|cheaper)|half (?:the |their |her |his )?(?:price|cost)|(?:quarter|third|fraction) of|\\d+\\s*(?:%|percent)\\s*(?:less|off|lower)|far below|for pennies)\\b"),
        Pattern.compile("\\b(?:how|can|could|is|does|what)\\b[^.!?]{0,35}\\b(?:he|she|they|that (?:seller|vendor|merchant|dealer)|this (?:guy|trader)|that place|them)\\b"),
        Pattern.compile("\\b(?:how|can|could|what|why)\\b[^.!?]{0,32}\\b(?:i|a (?:shop|merchant|reseller|store)|you|the wiki)\\b"),
        Pattern.compile("\\b(?:margin|earning|earn|break even|afford|profit|money|afloat|stay in business|going broke|living on)\\b"),
        Pattern.compile("^(?:they (?:said|wrote)|he (?:said|wrote)|she (?:said|wrote)|not |we (?:aren't|stopped)|i (?:was|want to join)|are you|anyone recruiting|can i join)\\b"),
    };

    private static final Map<String, Integer> VOCABULARY = index(List.of(AdWeights.TERMS));

    private AdDetector() {}

    static String normalize(String body) {
        String text = Normalizer.normalize(body, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replace('’', '\'');
        return ITEM_TAG.matcher(text).replaceAll(" item ").strip();
    }

    static List<String> terms(String text) {
        var terms = new ArrayList<String>();
        var tokens = TOKEN.matcher(text);
        String previous = "^";
        while (tokens.find()) {
            String word = tokens.group();
            if (word.chars().anyMatch(Character::isDigit)) word = DIGITS.matcher(word).replaceAll("#");
            terms.add(word);
            terms.add(previous + " " + word);
            if (word.length() >= 5) terms.add(word.substring(0, 4) + "*");
            previous = word;
        }
        return terms;
    }

    static Map<String, Integer> index(List<String> terms) {
        var index = new HashMap<String, Integer>();
        for (String term : terms) index.put(term, SIGNALS.length + 1 + index.size());
        return Map.copyOf(index);
    }

    static int featureCount(int words) { return 1 + SIGNALS.length + words; }

    static int[] features(String normalized, Map<String, Integer> vocabulary) {
        BitSet active = new BitSet();
        active.set(0); // Hidden-layer bias.
        for (int i = 0; i < SIGNALS.length; i++) {
            if (SIGNALS[i].matcher(normalized).find()) active.set(i + 1);
        }
        for (String term : terms(normalized)) {
            Integer id = vocabulary.get(term);
            if (id != null) active.set(id);
        }
        return active.stream().toArray();
    }

    public static boolean isAd(String body) {
        if (body == null || body.length() > 1024 || body.isBlank()) return false;
        String text = normalize(body);
        int[] active = features(text, VOCABULARY);
        double score = AdWeights.OUTPUT[AdWeights.HIDDEN.length];
        for (int i = 0; i < AdWeights.HIDDEN.length; i++) {
            double sum = 0;
            for (int id : active) sum += AdWeights.HIDDEN[i][id];
            score += Math.tanh(sum) * AdWeights.OUTPUT[i];
        }
        if (PLAYER_WARP.matcher(text).find()) {
            score += WARP_SUPPORT_OR_DIRECTIONS.matcher(text).find() ? WARP_SUPPORT_BOOST : WARP_BOOST;
        }
        return score > 1.4;
    }
}
