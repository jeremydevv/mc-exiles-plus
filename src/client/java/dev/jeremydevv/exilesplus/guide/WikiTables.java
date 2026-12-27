package dev.jeremydevv.exilesplus.guide;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import dev.jeremydevv.exilesplus.guide.PoiFacts.Info;
import dev.jeremydevv.exilesplus.guide.PoiFacts.Row;
import dev.jeremydevv.exilesplus.poi.PoiCatalog;
import dev.jeremydevv.exilesplus.poi.WikiMapData;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

/** Auxiliary wiki tables refresh independently. Never request a page as a result of a hover. */
final class WikiTables {
    private static final Pattern TABLE = Pattern.compile("(?s)<table\\b[^>]*>(.*?)</table>");
    private static final Pattern TR = Pattern.compile("(?s)<tr\\b[^>]*>(.*?)</tr>");
    private static final Pattern TD = Pattern.compile("(?s)<t[hd]\\b[^>]*>(.*?)</t[hd]>");
    private static final Pattern TAG = Pattern.compile("<[^>]*>");
    private static final Pattern RANGE = Pattern.compile("\\d{1,6}(?: to \\d{1,6})?");
    private static final long TTL = Duration.ofHours(6).toMillis();
    private static final long RETRY = Duration.ofMinutes(5).toMillis();
    private static final AtomicBoolean busy = new AtomicBoolean();
    private static volatile Map<String,Info> details = Map.of();
    private static volatile Map<String,Info> previous;
    private static volatile PoiCatalog lastCatalog;
    private static volatile long next;
    private static Saved saved;
    private static int check;

    record Saved(long updated, Map<String,Info> map, Map<String,String> gems, Map<String,Info> shops) {
        Saved {
            if (map.size() > 4096 || gems.size() > 1024 || shops.size() > 512) throw new IllegalArgumentException();
            map = Map.copyOf(map);
            gems = Map.copyOf(gems);
            gems.values().forEach(PoiFacts::safe);
            shops = Map.copyOf(shops);
        }
    }
    private WikiTables() { }

    static Info info(WikiPoi point) {
        return details.getOrDefault(point.id(), PoiFacts.raw().getOrDefault(point.id(), PoiFacts.EMPTY));
    }

    static Map<String,Info> version() { return details; }

    static void tick(Path game, PoiCatalog catalog) {
        if (--check > 0) return;
        check = 20;
        if (busy.get() || previous == PoiFacts.raw() && catalog == lastCatalog && System.currentTimeMillis() < next) return;
        if (!busy.compareAndSet(false, true)) return;
        Thread.ofVirtual().name("Exiles+ wiki tables").start(() -> {
            try { refresh(game.resolve("exiles-plus/cache/details.json"), catalog); }
            finally { busy.set(false); }
        });
    }

    private static void refresh(Path path, PoiCatalog catalog) {
        long now = System.currentTimeMillis();
        if (saved == null) {
            saved = new Saved(0, Map.of(), Map.of(), Map.of());
            try {
                if (Files.isRegularFile(path) && Files.size(path) <= 3_000_000) {
                    var cached = new Gson().fromJson(Files.readString(path), Saved.class);
                    if (cached != null && cached.updated <= now) saved = cached;
                }
            } catch (IOException | RuntimeException invalid) { /* Fetch clean data. */ }
        }
        var current = PoiFacts.raw();
        boolean changed = !current.isEmpty() && !current.equals(saved.map);
        if (changed) saved = new Saved(saved.updated, current, saved.gems, saved.shops);
        previous = current;
        lastCatalog = catalog;
        publish(catalog, combine(catalog, saved));
        Info stock = saved.shops.get("Sawyer");
        boolean legacyStock = stock != null && stock.title().equals("Furnisher")
                && !stock.items().isEmpty() && stock.items().getFirst().category().isEmpty();
        if (now >= next && (now - saved.updated >= TTL || legacyStock)) {
            Map<String,String> gems = saved.gems;
            Map<String,Info> shops = saved.shops;
            boolean success = true;
            try { gems = prices(WikiMapData.article("mines")); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
            catch (IOException | RuntimeException error) { success = false; }
            try { shops = shops(WikiMapData.article("shops")); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
            catch (IOException | RuntimeException error) { success = false; }
            saved = new Saved(success ? now : saved.updated, saved.map, gems, shops);
            next = now + (success ? TTL : RETRY);
            publish(catalog, combine(catalog, saved));
            changed = true;
        } else if (next == 0) next = saved.updated + TTL;
        if (changed) {
            try { save(path, saved); }
            catch (IOException ignored) { /* In-memory data still works. */ }
        }
    }

    static void save(Path path, Saved data) throws IOException {
        Files.createDirectories(path.getParent());
        var tmp = Files.createTempFile(path.getParent(), "details-", ".part");
        try {
            Files.writeString(tmp, new Gson().toJson(data));
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally { Files.deleteIfExists(tmp); }
    }

    private static void publish(PoiCatalog catalog, Map<String,Info> next) {
        PoiSearch.prepare(catalog, next);
        details = next;
    }

    static Map<String,Info> combine(PoiCatalog catalog, Saved saved) {
        var index = new HashMap<String,Info>();
        for (var p : catalog.points()) {
            var facts = saved.map.get(p.id());
            if (p.layer().equals("npc")) {
                String key = p.name().startsWith("?") ? p.sub() : p.name();
                facts = saved.shops.getOrDefault(key, facts);
            }
            if (facts == null) continue;
            if (facts.title().equals("Blocks") && !saved.gems.isEmpty()) {
                var rows = facts.items().stream().map(r -> new Row(r.name(), saved.gems.getOrDefault(r.name(), ""))).toList();
                if (rows.stream().anyMatch(r -> !r.amount().isEmpty())) {
                    facts = new Info(facts.mobs(), facts.title(), "Gems each", rows);
                }
            }
            index.put(p.id(), facts);
        }
        return Map.copyOf(index);
    }

    static Map<String,String> prices(String html) throws IOException {
        var prices = new HashMap<String,String>();
        for (var row : table(html, List.of("Block", "Gems Each", "Mines"))) {
            String block = row.get(0).replace("Lapis Lazuli", "Lapis");
            if (block.startsWith("Block of ")) block = block.substring(9) + " Block";
            if (RANGE.matcher(row.get(1)).matches()) prices.put(block, row.get(1).replace(" to ", "–"));
        }
        if (prices.isEmpty()) throw new IOException("Unknown mine prices");
        return Map.copyOf(prices);
    }

    static Map<String,Info> shops(String html) throws IOException {
        var shops = new HashMap<String,Info>();
        for (var row : table(html, List.of("Merchant", "What You Get", "You Pay With"))) {
            var items = new ArrayList<Row>();
            for (String item : row.get(1).split(", ")) {
                if (!item.startsWith("at a new place") && !item.startsWith("made from ")) items.add(new Row(item, ""));
            }
            shops.put(row.get(0), new Info(List.of(), "Offers", row.get(2), items));
        }
        try {
            // The visible table includes only the first page. Read the full, server-rendered
            // shop table, following just these references rather than evaluating Nuxt code.
            var stock = furnisher(html);
            if (!stock.isEmpty() && shops.containsKey("Sawyer"))
                shops.put("Sawyer", new Info(List.of(), "Furnisher", "Stock · Gems", stock));
        } catch (RuntimeException invalid) { /* Keep the verified merchant summary. */ }
        return Map.copyOf(shops);
    }

    private static List<Row> furnisher(String html) {
        int tag = html.indexOf("id=\"__NUXT_DATA__\"");
        if (tag < 0) return List.of();
        int start = html.indexOf('>', tag) + 1;
        var data = JsonParser.parseString(html.substring(start, html.indexOf("</script>", start))).getAsJsonArray();
        var values = new ArrayList<Row>();
        for (var element : data) {
            if (!element.isJsonObject() || !element.getAsJsonObject().has("wiki-table-furnisher")) continue;
            var object = data.get(element.getAsJsonObject().get("wiki-table-furnisher").getAsInt()).getAsJsonObject();
            JsonArray columns = data.get(object.get("columns").getAsInt()).getAsJsonArray();
            if (columns.size() < 5 || !data.get(columns.get(0).getAsInt()).getAsString().equals("Block")
                    || !data.get(columns.get(1).getAsInt()).getAsString().equals("Kind")
                    || !data.get(columns.get(3).getAsInt()).getAsString().equals("Gems")
                    || !data.get(columns.get(4).getAsInt()).getAsString().equals("Stock")) break;
            var rows = data.get(object.get("rows").getAsInt()).getAsJsonArray();
            if (rows.size() > 1024) break;
            for (var entry : rows) {
                var row = data.get(entry.getAsInt()).getAsJsonArray();
                String name = data.get(row.get(0).getAsInt()).getAsString();
                String category = data.get(row.get(1).getAsInt()).getAsString();
                int gems = PoiFacts.number(data.get(row.get(3).getAsInt()), 0, 100000000);
                int stock = PoiFacts.number(data.get(row.get(4).getAsInt()), 0, 1000000);
                values.add(new Row(name, stock + " · " + gems, -1, category));
            }
            break;
        }
        return values;
    }

    private static List<List<String>> table(String html, List<String> expected) throws IOException {
        var table = TABLE.matcher(html);
        while (table.find()) {
            var rows = TR.matcher(table.group(1));
            var result = new ArrayList<List<String>>();
            boolean header = false;
            while (rows.find() && result.size() < 1024) {
                var fields = TD.matcher(rows.group(1));
                var row = new ArrayList<String>();
                while (row.size() < expected.size() && fields.find()) {
                    String col = TAG.matcher(fields.group(1)).replaceAll("").strip()
                            .replace("&#39;", "'").replace("&amp;", "&").replace("&quot;", "\"");
                    row.add(col);
                }
                if (!header) {
                    if (!row.equals(expected)) break;
                    header = true;
                } else if (row.size() == expected.size()) result.add(row);
            }
            if (!result.isEmpty()) return result;
        }
        throw new IOException("Wiki table changed");
    }
}
