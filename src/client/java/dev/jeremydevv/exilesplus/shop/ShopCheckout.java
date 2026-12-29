package dev.jeremydevv.exilesplus.shop;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import dev.jeremydevv.exilesplus.auction.AuctionText;

final class ShopCheckout {
    private static final String SMALL = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";
    private static final Pattern BUY = Pattern.compile(
            "(?:confirm )?(?:buy|purchase)(?: (?:now|all|a stack|stack|blocks?|items?|[0-9][0-9,.kmb ]*(?:x| stacks?| blocks?| items?)?)(?: for [0-9,.kmb ]+(?: gems?)?)?)?");
    private static final Pattern CLICK_BUY = Pattern.compile(".*\\b(?:click|click here) to (?:confirm (?:the |this )?purchase|buy|purchase)\\b.*");
    private static final Pattern NAV = Pattern.compile("\\b(?:search|browse|find shops?|my shops?|manage|edit|set (?:buy |sell )?price|switch|tab|teleport|visit|configure|filter|sort)\\b|click to (?:view|choose|select)");
    private static final Pattern PRICE = Pattern.compile("\\b(?:price|cost|total|per block|each|gems?|quantity|amount)\\b");
    private static final Pattern ADMIN = Pattern.compile("^(?:manage shop|create shop|delete shop|shop settings|search|search results|my shops)$");

    private ShopCheckout() {}

    static boolean buy(List<String> action, List<String> context) {
        var labels = action.stream().map(ShopCheckout::plain).toList();
        if (labels.stream().anyMatch(s -> NAV.matcher(s).find())) return false;
        if (labels.stream().anyMatch(s -> CLICK_BUY.matcher(s).matches())) return true;
        String buy = labels.stream().filter(s -> BUY.matcher(s).matches()).findFirst().orElse(null);
        if (buy == null || context.stream().map(ShopCheckout::plain).anyMatch(s -> ADMIN.matcher(s).matches())) return false;
        if (!buy.equals("buy") && !buy.equals("purchase")) return true;
        if (action.stream().anyMatch(ShopCheckout::price)) return true;
        // The directory's Buy tab finds sellers. A physical shop offers a quantity or a quoted price.
        return context.stream().anyMatch(s -> {
            String text = plain(s);
            return text.startsWith("buy price") || text.startsWith("quantity") || text.startsWith("amount")
                    || text.startsWith("total") || text.contains(" per block") || text.contains(" each");
        });
    }

    private static boolean price(String line) {
        return PRICE.matcher(plain(line)).find() || line.indexOf('\uA45B') >= 0;
    }

    static String plain(String value) {
        String text = AuctionText.display(value).toLowerCase(Locale.ROOT);
        var result = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            int index = SMALL.indexOf(c);
            result.append(index < 0 ? c : (char) ('a' + index));
        }
        return result.toString().replaceAll("[^a-z0-9,. ]", " ").strip().replaceAll(" +", " ");
    }
}
