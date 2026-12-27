package dev.jeremydevv.exilesplus.guide;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.jeremydevv.exilesplus.poi.PoiCatalog;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Public map facts indexed by stable POI ID. No network, layout or JSON work when a pin is drawn. */
public final class PoiFacts {
    private static final Pattern SYMBOLS = Pattern.compile("rarities:([\\w$]{1,48}),markers:[\\w$]+,regions:[\\w$]+,items:([\\w$]{1,48}),routes:");
    static final Info EMPTY = new Info(List.of(), "", "", List.of());
    private static volatile Map<String, Info> raw = Map.of();

    record Row(String name, String amount, int grade, String category) {
        Row {
            name = safe(name);
            amount = safe(amount);
            category = category == null ? "" : safe(category);
            if (grade < -1 || grade > 12) throw new IllegalArgumentException("Invalid rarity");
        }
        Row(String name, String amount, int grade) { this(name, amount, grade, ""); }
        Row(String name, String amount) { this(name, amount, -1); }
    }

    record Info(List<Row> mobs, String title, String column, List<Row> items) {
        Info {
            mobs = List.copyOf(mobs);
            title = safe(title);
            column = safe(column);
            items = List.copyOf(items);
            if (mobs.size() > 32 || items.size() > 1024) throw new IllegalArgumentException("Too many resources");
        }

        boolean hasDrops() { return title.equals("Possible drops") && !items.isEmpty(); }

        boolean contains(String query) {
            for (var row : mobs) if (row.name.toLowerCase(Locale.ROOT).contains(query)) return true;
            for (var row : items) if (row.name.toLowerCase(Locale.ROOT).contains(query)) return true;
            return false;
        }
    }

    private PoiFacts() { }

    static String safe(String value) {
        if (value.length() > 160 || value.codePoints().anyMatch(c -> c == 0xa7 || Character.isISOControl(c)))
            throw new IllegalArgumentException("Invalid wiki data");
        return value.strip();
    }

    /** Called on the wiki worker. Bad optional facts must never remove working pins or routes. */
    public static void accept(String source, JsonArray markers, PoiCatalog catalog) {
        try {
            var result = parse(source, markers, catalog);
            if (!result.isEmpty()) raw = result;
        } catch (RuntimeException ignored) { /* Preserve the last valid index. */ }
    }

    static Map<String,Info> raw() { return raw; }
    public static Object version() { return WikiTables.version(); }
    static Info forPoint(WikiPoi point) { return WikiTables.info(point); }

    static Map<String,Info> parse(String source, JsonArray markers, PoiCatalog catalog) {
        var result = new HashMap<String,Info>();
        var refs = SYMBOLS.matcher(source);
        List<String> grades = List.of(), items = List.of();
        if (refs.find()) {
            grades = dictionary(source, refs.group(1), 13);
            items = dictionary(source, refs.group(2), 8192);
        }
        for (var json : markers) {
            try {
                JsonObject entry = json.getAsJsonObject();
                WikiPoi point = catalog.get(string(entry.get("id")));
                if (point == null) continue;
                var mobs = new ArrayList<Row>();
                var goods = new ArrayList<Row>();
                String title = "", column = "";
                if (entry.has("mobs")) {
                    for (var mob : array(entry, "mobs", 32)) {
                        var tuple = mob.getAsJsonArray();
                        int count = number(tuple.get(1), 1, 10000);
                        int level = tuple.size() >= 3 && !tuple.get(2).isJsonNull() ? number(tuple.get(2), 0, 10000) : 0;
                        mobs.add(new Row(count + "× " + string(tuple.get(0)), level == 0 ? "" : "Lv " + level));
                    }
                }
                if (entry.has("drops") && !grades.isEmpty() && !items.isEmpty()) {
                    title = "Possible drops";
                    column = "Rarity";
                    for (var drop : array(entry, "drops", 1024)) {
                        var pair = drop.getAsJsonArray();
                        // The second value is a rarity index, never a stack size.
                        int grade = number(pair.get(1), 0, grades.size() - 1);
                        goods.add(new Row(items.get(number(pair.get(0), 0, items.size()-1)), grades.get(grade), grade));
                    }
                } else if (entry.has("blocks")) {
                    title = "Blocks";
                    for (var block : array(entry, "blocks", 256)) goods.add(new Row(string(block), ""));
                } else if (entry.has("flights")) {
                    title = "Flights to";
                    for (var flight : array(entry, "flights", 256)) {
                        var other = catalog.get(string(flight));
                        if (other != null) goods.add(new Row(other.name(), ""));
                    }
                }
                if (point.layer().equals("boss") && mobs.isEmpty()) {
                    String boss = point.id().startsWith("camp:") && !point.sub().isBlank() ? point.sub() : point.name();
                    mobs.add(new Row(boss, "Boss"));
                }
                if (!mobs.isEmpty() || !goods.isEmpty()) {
                    result.put(point.id(), new Info(mobs, title, column, goods));
                }
            } catch (RuntimeException invalid) { /* An incomplete row can't relabel a different location. */ }
        }
        return Map.copyOf(result);
    }

    static int number(JsonElement value, int min, int max) {
        if (!value.getAsJsonPrimitive().isNumber()) throw new IllegalArgumentException();
        int result = value.getAsBigDecimal().intValueExact();
        if (result < min || result > max) throw new IllegalArgumentException();
        return result;
    }

    private static String string(JsonElement value) {
        if (!value.getAsJsonPrimitive().isString()) throw new IllegalArgumentException();
        return safe(value.getAsString());
    }

    private static JsonArray array(JsonObject row, String field, int max) {
        var result = row.getAsJsonArray(field);
        if (result.size() > max) throw new IllegalArgumentException();
        return result;
    }

    private static List<String> dictionary(String source, String name, int max) {
        var pattern = Pattern.compile("(?:^|[;,\\s])" + Pattern.quote(name) + "=(?=\\[\\x22)");
        var match = pattern.matcher(source);
        if (!match.find()) return List.of();
        int end = source.indexOf(']', match.end());
        if (end < 0 || end - match.end() > 524288) return List.of();
        var data = JsonParser.parseString(source.substring(match.end(), end + 1)).getAsJsonArray();
        if (data.size() > max) return List.of();
        var strings = new ArrayList<String>(data.size());
        for (var value : data) strings.add(string(value));
        return List.copyOf(strings);
    }
}
