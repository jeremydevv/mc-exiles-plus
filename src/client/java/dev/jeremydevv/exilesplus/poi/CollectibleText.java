package dev.jeremydevv.exilesplus.poi;

import dev.jeremydevv.exilesplus.poi.CollectibleKind.Region;
import java.text.Normalizer;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Match complete server messages and menu rows, never arbitrary chat containing a keyword. */
public final class CollectibleText {
    public enum Claim { NEW, PREVIOUS, NONE }
    private static final Pattern FORMAT = Pattern.compile("§[0-9a-fk-orx]|[\\p{Cf}\\p{Co}]");
    private static final Pattern DECORATION = Pattern.compile("^[^a-z0-9]+|[^a-z0-9]+$");
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final Pattern RATIO = Pattern.compile("(?<![\\d.,−-])([0-9]{1,3})\\s*(?:[/⁄]| (?:out )?of )\\s*(\\d{1,3})(?!\\d|[.,]\\d)");
    private static final Pattern NEGATIVE = Pattern.compile("\\b(?:not|never|unclaimed|uncollected|remaining)\\b");
    private static final Pattern MENU = Pattern.compile("\\bcollect[ia]bles?\\b");
    private static final String SMALL = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";

    private CollectibleText() { }

    private static String normalized(String text) {
        String value = Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        var out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            int index = SMALL.indexOf(ch);
            out.append(index < 0 ? ch : (char) ('a' + index));
        }
        return SPACES.matcher(FORMAT.matcher(out).replaceAll("")).replaceAll(" ");
    }

    static String plain(String text) {
        return DECORATION.matcher(normalized(text)).replaceAll("");
    }

    public static Claim message(String text) {
        if (text == null || text.length() > 180 || text.contains("\n")) return Claim.NONE;
        return switch (plain(text).replace("collectable", "collectible")) {
            case "found a new collectible", "you found a new collectible",
                 "you have found a new collectible" -> Claim.NEW;
            case "you have already claimed this collectible", "you already claimed this collectible",
                 "you have already collected this collectible", "you already collected this collectible" -> Claim.PREVIOUS;
            default -> Claim.NONE;
        };
    }

    public static boolean claimed(String text) {
        if (text == null || text.length() > 180 || NEGATIVE.matcher(plain(text)).find()) return false;
        return text.lines().anyMatch(line -> switch (plain(line)) {
            case "claimed", "already claimed", "collected", "already collected" -> true;
            default -> false;
        });
    }

    public record SlotText(String name, String model, List<String> lore) { }
    public record Counts(Map<Region, Integer> regions, Map<CollectibleKind, Integer> kinds) {
        public boolean empty() { return regions.isEmpty() && kinds.isEmpty(); }
    }

    public static boolean possibleMenu(String title) {
        String name = plain(title);
        return name.isEmpty() || MENU.matcher(name).find() || regionName(name) != null;
    }

    /** Custom pack menus can use a glyph for the entire title. Require corroborating slots in that case. */
    public static Counts menu(String title, List<SlotText> slots) {
        var regions = new EnumMap<Region, Integer>(Region.class);
        var kinds = new EnumMap<CollectibleKind, Integer>(CollectibleKind.class);
        String header = plain(title);
        boolean named = MENU.matcher(header).find();
        if (!named && !header.isEmpty() && regionName(header) == null) return new Counts(Map.of(), Map.of());
        int models = 0;
        for (var slot : slots) {
            var name = plain(slot.name).replace("collectables", "collectibles");
            var model = CollectibleKind.fromModel(slot.model);
            var namedKind = kindName(name);
            if (model != null && namedKind != null && model != namedKind) continue;
            var kind = model != null ? model : namedKind;
            var region = kind == null ? regionName(name) : null;
            if (region == null && kind == null) continue;
            int total = kind != null ? kind.total : region.total;
            int count = ratio(normalized(slot.name), total);
            for (String line : slot.lore) {
                count = combine(count, ratio(normalized(line), total));
            }
            if (count == -1) continue;
            if (model != null && count >= 0) models++;
            if (kind != null) kinds.merge(kind, count, CollectibleText::combine);
            else regions.merge(region, count, CollectibleText::combine);
        }
        regions.values().removeIf(n -> n < 0);
        kinds.values().removeIf(n -> n < 0);
        if (!named && regions.size() < 2 && models == 0 && kinds.size() < 2) return new Counts(Map.of(), Map.of());
        return new Counts(regions, kinds);
    }

    // A conflicting row stays invalid even if another copy of it appears later.
    private static int combine(int a, int b) {
        if (a == -1) return b;
        if (b == -1 || a == b) return a;
        return -2;
    }

    private static int ratio(String text, int total) {
        if (text.contains("remaining") || text.contains("missing") || text.contains("left")) return -1;
        int count = -1;
        var m = RATIO.matcher(text);
        while (m.find()) {
            int n = Integer.parseInt(m.group(1));
            if (Integer.parseInt(m.group(2)) == total && n <= total) count = combine(count, n);
        }
        return count;
    }

    private static String heading(String name) {
        return SPACES.matcher(RATIO.matcher(MENU.matcher(name).replaceAll("")).replaceAll("")
                .replaceAll("[^a-z0-9 ]", "")).replaceAll(" ").trim();
    }

    private static Region regionName(String name) {
        return switch (heading(name)) {
            case "wardenfall", "spawn" -> Region.SPAWN;
            case "wetlands", "swamp" -> Region.SWAMP;
            case "amethyst forest", "amethyst" -> Region.FOREST;
            case "desert" -> Region.DESERT;
            case "volcano" -> Region.VOLCANO;
            case "sculk city", "sculk" -> Region.SCULK;
            default -> null;
        };
    }

    private static CollectibleKind kindName(String name) {
        String key = heading(name).replace(' ', '_');
        if (key.equals("blueberry") || key.equals("blueberries") || key.equals("blue_berries"))
            return CollectibleKind.BLUE_BERRY;
        var kind = CollectibleKind.fromKey(key);
        if (kind == null && key.endsWith("s")) kind = CollectibleKind.fromKey(key.substring(0, key.length() - 1));
        return kind;
    }
}
