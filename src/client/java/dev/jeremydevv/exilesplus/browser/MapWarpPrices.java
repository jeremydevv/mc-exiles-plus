package dev.jeremydevv.exilesplus.browser;

import java.util.List;
import java.util.Locale;
import java.util.OptionalLong;
import java.util.regex.Pattern;

/** Strict slot parsing for the warp list. Callers must exclude player inventory slots. */
public final class MapWarpPrices {
    private static final Pattern MENU = Pattern.compile(
            "(?:exiles [|:»-] )?(?:warps?|waystones|warp (?:menu|list|selection)|waystone warps)"
            + "(?: (?:[-|»] )?(?:page )?[1-9][0-9]*(?:/[1-9][0-9]*)?)?");
    private static final Pattern DESTINATION = Pattern.compile(
            "(?:(?:warp to|destination:|warp:|waystone:?) )?"
            + "(?:(?:mine:? )?([a-z])(?: mine)?|(echo|delve)(?: mines?)?|(deadlands))(?: waystone)?");
    private static final String NUMBER = "(?:[0-9]+|[0-9]{1,3}(?:,[0-9]{3})+)";
    private static final Pattern PRICE = Pattern.compile(
            "(?:(?:final|total|current) )?(?:warp (?:cost|price)|cost(?: to warp)?|price) *[:=-] *"
            + "(?:free|(" + NUMBER + ") gems?)");
    // MineBounds can render a single Unicode character as a custom gem or click icon.
    // The exact Price, Distance and warp-action fields identify these resource-pack listings.
    private static final Pattern ICON_PRICE = Pattern.compile(
            "price: *(?:(?:[^\\p{ASCII}\\p{N}\\s]\\uFE0F?) *)?(" + NUMBER + ")");
    private static final Pattern WARP_ACTION = Pattern.compile(
            "(?:[^\\p{ASCII}\\p{N}]|[> -])*left[- ‑]click to warp[.!]?");
    private static final Pattern FORMATTING = Pattern.compile("(?i)§[0-9a-fk-orx]");
    private static final Pattern CUSTOM_TITLE = Pattern.compile("[\\p{Co}\\p{S}\\p{P}\\s]*");
    private static final Pattern LOCKED = Pattern.compile("\\b(?:locked|undiscovered|unavailable)\\b");
    private static final Pattern DISTANCE = Pattern.compile("distance: *" + NUMBER + " blocks?");
    private static final String SMALL_CAPS = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";

    private MapWarpPrices() { }

    private static String clean(String text) {
        String normalized = FORMATTING.matcher(text).replaceAll("").replace('\u00a0', ' ')
                .strip().toLowerCase(Locale.ROOT).replaceAll("[ \\t]+", " ");
        for (int i = 0; i < SMALL_CAPS.length(); i++) {
            normalized = normalized.replace(SMALL_CAPS.charAt(i), (char) ('a' + i));
        }
        return normalized;
    }

    // The server composes the mine/special background and offset using several fonts.
    private static final String SPACING = "[\uE101-\uE10A\uE110\uE112-\uE119\uE120-\uE12A\uE153-\uE158\uE201\uAA92 ]*";
    private static final Pattern WARP_BACKGROUND = Pattern.compile(SPACING + "[\uA991\uA992]" + SPACING);

    static boolean namedMenu(String title) {
        String label = clean(title);
        return MENU.matcher(label).matches() || WARP_BACKGROUND.matcher(label).matches();
    }

    public static boolean menu(String title) {
        String label = clean(title);
        return namedMenu(title) || CUSTOM_TITLE.matcher(label).matches();
    }

    static boolean navigation(String name, List<String> lore, boolean next) {
        String label = next ? "next page" : "previous page";
        if (!clean(name).equals(label)) return false;
        // Some packs render the entire page control as its display name with an empty lore.
        if (lore.isEmpty()) return true;
        for (String line : lore) {
            String action = clean(line);
            if (action.contains("warp") || action.contains("price") || action.contains("disabled")) return false;
        }
        return lore.stream().map(MapWarpPrices::clean).anyMatch(action -> action.endsWith("click to go to the " + label)
                || action.endsWith("click to view the " + label) || action.endsWith("click for " + label));
    }

    public static OptionalLong listedPrice(List<String> lore) {
        return warpDetails(lore) ? cost(lore) : OptionalLong.empty();
    }

    private static boolean warpDetails(List<String> lore) {
        boolean distance = false;
        boolean action = false;
        for (String line : lore) {
            String label = clean(line);
            if (LOCKED.matcher(label).find()
                    || label.contains("not unlocked") || label.contains("not activated")) return false;
            if (DISTANCE.matcher(label).matches()) distance = true;
            if (WARP_ACTION.matcher(label).matches()) action = true;
        }
        return distance && action;
    }

    private static String destination(String line) {
        var match = DESTINATION.matcher(line);
        if (!match.matches()) return null;
        for (int i = 1; i <= match.groupCount(); i++) {
            if (match.group(i) != null) return match.group(i);
        }
        return null;
    }

    public static String key(String name, List<String> lore) {
        String key = destination(clean(name));
        for (String line : lore) {
            String label = clean(line);
            if (label.length() == 1) continue;
            String candidate = destination(label);
            if (candidate == null) continue;
            if (key != null && !key.equals(candidate)) return null;
            key = candidate;
        }
        return key;
    }

    public static OptionalLong cost(List<String> lore) {
        OptionalLong price = OptionalLong.empty();
        for (String line : lore) {
            String label = clean(line);
            var match = PRICE.matcher(label);
            if (!match.matches()) {
                match = ICON_PRICE.matcher(label);
                if (!match.matches() || !warpDetails(lore)) continue;
            }
            long gems;
            try {
                gems = match.group(1) == null ? 0 : Long.parseLong(match.group(1).replace(",", ""));
            } catch (NumberFormatException overflow) {
                return OptionalLong.empty();
            }
            if (price.isPresent() && price.getAsLong() != gems) return OptionalLong.empty();
            price = OptionalLong.of(gems);
        }
        return price;
    }
}
