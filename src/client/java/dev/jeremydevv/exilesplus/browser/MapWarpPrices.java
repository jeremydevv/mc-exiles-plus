package dev.jeremydevv.exilesplus.browser;

import com.google.gson.JsonParser;
import java.io.Reader;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
    private static final String PENALTY = "(?: +\\(frequency penalty [0-9]+(?:\\.[0-9]+)?x\\))?";
    private static final Pattern PRICE = Pattern.compile(
            "(?:(?:final|total|current) )?(?:warp (?:cost|price)|cost(?: to warp)?|price) *[:=-] *"
            + "(?:free|(" + NUMBER + ") gems?)" + PENALTY);
    // MineBounds can render a single Unicode character as a custom gem or click icon.
    // The exact Price, Distance and warp-action fields identify these resource-pack listings.
    private static final Pattern ICON_PRICE = Pattern.compile(
            "price: *(?:(?:[^\\p{ASCII}\\p{N}\\s]\\uFE0F?) *)?(" + NUMBER + ")" + PENALTY);
    private static final Pattern WARP_ACTION = Pattern.compile(
            "(?:[^\\p{ASCII}\\p{N}]|[> -])*left[- ‑]click to warp[.!]?");
    private static final Pattern FORMATTING = Pattern.compile("(?i)§[0-9a-fk-orx]");
    private static final Pattern CUSTOM_TITLE = Pattern.compile("[\\p{Co}\\p{S}\\p{P}\\s]*");
    private static final Pattern LOCKED = Pattern.compile(
            "(?:(?:this |the )?(?:warp|waystone|mine) (?:is )?|status: *)?"
            + "(?:locked|undiscovered|not unlocked|not activated)(?: until .+)?[.!]?");
    private static final Pattern DISTANCE = Pattern.compile("distance: *" + NUMBER + " blocks?");
    private static final String SMALL_CAPS = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";

    private MapWarpPrices() { }

    private static String clean(String text) {
        String normalized = FORMATTING.matcher(text).replaceAll("").replace('\u00a0', ' ').replace('\uE114', ' ')
                .strip().toLowerCase(Locale.ROOT).replaceAll("[ \\t]+", " ");
        for (int i = 0; i < SMALL_CAPS.length(); i++) {
            normalized = normalized.replace(SMALL_CAPS.charAt(i), (char) ('a' + i));
        }
        return normalized;
    }

    // The server composes the mine/special background and offset using several fonts.
    private static final String SPACING = "[\uE101-\uE10A\uE110\uE112-\uE119\uE120-\uE12A\uE153-\uE158\uE201\uAA92 ]*";
    record Glyphs(Map<Character, String> icons) {
        static final Glyphs EMPTY = new Glyphs(Map.of());

        static Glyphs read(Reader source) {
            var icons = new HashMap<Character, String>();
            var providers = JsonParser.parseReader(source).getAsJsonObject().getAsJsonArray("providers");
            for (var element : providers) {
                var provider = element.getAsJsonObject();
                if (!provider.has("chars")) continue;
                var file = provider.has("file") ? provider.get("file").getAsString() : "";
                var chars = new StringBuilder();
                for (var row : provider.getAsJsonArray("chars")) chars.append(row.getAsString());
                if (file.equals("minebounds:ranks/prison_ranks.png") && chars.length() == 26) {
                    for (int i = 0; i < chars.length(); i++)
                        add(icons, chars.charAt(i), String.valueOf((char) ('a' + i)));
                } else if (chars.length() == 1) {
                    String key = switch (file) {
                        case "minebounds:gui/warps/mine_warps_gui.png" -> "mines";
                        case "minebounds:gui/warps/special_warps_gui.png" -> "special";
                        case "minebounds:gui/sprites/hud/locator_bar_dot/deadlands.png" -> "deadlands";
                        case "minebounds:gui/sprites/hud/locator_bar_dot/delves.png" -> "delve";
                        case "minebounds:gui/sprites/hud/locator_bar_dot/echo.png" -> "echo";
                        case "minebounds:gui/sprites/hud/locator_bar_dot/spawn.png" -> "spawn";
                        default -> null;
                    };
                    add(icons, chars.charAt(0), key == null ? "" : key);
                } else {
                    for (int i = 0; i < chars.length(); i++) add(icons, chars.charAt(i), "");
                }
            }
            return new Glyphs(Map.copyOf(icons));
        }

        Glyphs overlay(Glyphs higher) {
            var merged = new HashMap<>(icons);
            merged.putAll(higher.icons);
            return new Glyphs(Map.copyOf(merged));
        }

        private static void add(Map<Character, String> icons, char glyph, String key) {
            // Minecraft uses the first provider within a pack and the highest-priority pack.
            icons.putIfAbsent(glyph, key);
        }

        String rank(char glyph) {
            String key = icons.get(glyph);
            return key != null && key.length() == 1 ? key : null;
        }

        boolean namedMenu(String title) {
            String label = clean(title);
            if (MENU.matcher(label).matches()) return true;
            String key = background(title);
            return "mines".equals(key) || "special".equals(key);
        }

        String background(String title) {
            String token = clean(title).replaceAll(SPACING, "");
            return token.length() == 1 ? icons.get(token.charAt(0)) : null;
        }

        boolean menu(String title) {
            return namedMenu(title) || CUSTOM_TITLE.matcher(clean(title)).matches();
        }
    }

    public static boolean menu(String title) {
        return Glyphs.EMPTY.menu(title);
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

    static OptionalLong listedPrice(String key, List<String> lore) {
        // Wardenfall lists an explicit free warp without a distance field.
        if (blocked(lore) != MapWarp.Status.UNKNOWN) return OptionalLong.empty();
        if ("spawn".equals(key) && lore.stream().map(MapWarpPrices::clean)
                .anyMatch(line -> WARP_ACTION.matcher(line).matches())) {
            var price = cost(lore);
            if (price.orElse(-1) == 0) return price;
        }
        return listedPrice(lore);
    }

    static MapWarp.Status blocked(List<String> lore) {
        for (String line : lore) {
            String label = clean(line);
            if (LOCKED.matcher(label).matches()) return MapWarp.Status.LOCKED;
            if (label.contains("unavailable")) return MapWarp.Status.UNAVAILABLE;
        }
        return MapWarp.Status.UNKNOWN;
    }

    private static boolean warpDetails(List<String> lore) {
        if (blocked(lore) != MapWarp.Status.UNKNOWN) return false;
        boolean distance = false;
        boolean action = false;
        for (String line : lore) {
            String label = clean(line);

            if (DISTANCE.matcher(label).matches()) distance = true;
            if (WARP_ACTION.matcher(label).matches()) action = true;
        }
        return distance && action;
    }

    // The pack's prison_ranks bitmap assigns consecutive glyphs to A through Z.
    private static String destination(String line, Glyphs glyphs) {
        if (line.isEmpty()) return null;
        String iconKey = glyphs.icons.get(line.charAt(0));
        if ("".equals(iconKey)) iconKey = null;
        if (iconKey != null) {
            line = line.substring(1).strip();
            if (iconKey.length() == 1 && line.equals("mine")) return iconKey;
        }
        if (line.equals("wardenfall")) return iconKey == null || iconKey.equals("spawn") ? "spawn" : null;
        var match = DESTINATION.matcher(line);
        if (!match.matches()) return null;
        for (int i = 1; i <= match.groupCount(); i++) {
            String key = match.group(i);
            if (key != null) return iconKey == null || iconKey.equals(key) ? key : null;
        }
        return null;
    }

    public static String key(String name, List<String> lore) {
        return key(name, lore, Glyphs.EMPTY);
    }

    static String key(String name, List<String> lore, Glyphs glyphs) {
        String key = destination(clean(name), glyphs);
        for (String line : lore) {
            String label = clean(line);
            if (label.length() == 1) continue;
            String candidate = destination(label, glyphs);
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
