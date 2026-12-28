package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.guide.PoiFacts.Info;
import dev.jeremydevv.exilesplus.poi.PoiCatalog;
import dev.jeremydevv.exilesplus.poi.WikiPoi;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Group the public wiki facts by what the player wants, then resolve each match to real places. */
public final class PoiSearch {
    public enum Kind {
        ALL("All"), POI("POI"), MOB("Mob"), ITEM("Item"), BLOCK("Block");
        public final String label;
        Kind(String label) { this.label = label; }
        String prefix() { return this == ALL ? "" : label.toLowerCase(Locale.ROOT) + ": "; }
    }

    record Input(Kind kind, String body) {
        static Input read(String text) {
            int colon = text.indexOf(':');
            if (colon > 0) {
                Kind kind = switch (text.substring(0, colon).strip().toLowerCase(Locale.ROOT)) {
                    case "poi", "place", "places" -> Kind.POI;
                    case "mob", "mobs" -> Kind.MOB;
                    case "item", "items", "drop", "drops" -> Kind.ITEM;
                    case "block", "blocks", "ore", "ores" -> Kind.BLOCK;
                    default -> Kind.ALL;
                };
                if (kind != Kind.ALL) return new Input(kind, text.substring(colon + 1).strip());
            }
            return new Input(Kind.ALL, text.strip());
        }
    }

    public record Key(Kind kind, String name, String type, String pointId) {
        public Key(Kind kind, String name, String type) { this(kind, name, type, null); }

        public static Key exact(WikiPoi point) {
            return new Key(Kind.POI, PoiNames.display(point), point.type(), point.id());
        }
    }
    public record Choice(Key key, String completion, List<WikiPoi> points, int score) {
        public Kind kind() { return key.kind; }
        public String name() { return key.name; }
        public int count() { return points.size(); }
        public WikiPoi first() { return points.getFirst(); }
    }

    public static final class Results {
        static final Results EMPTY = new Results(Kind.ALL, List.of());
        final Kind filter;
        final List<Choice> choices;
        private final Map<String, Choice> byPlace;

        Results(Kind filter, List<Choice> choices) { this(filter, choices, false); }

        Results(Kind filter, List<Choice> choices, boolean exact) {
            this.filter = filter;
            this.choices = List.copyOf(choices);
            byPlace = new LinkedHashMap<>();
            for (Choice choice : choices) {
                if (exact && choice.score > choices.getFirst().score) break;
                for (var point : choice.points) byPlace.putIfAbsent(point.id(), choice);
            }
        }

        public Choice match(WikiPoi point) { return point == null ? null : byPlace.get(point.id()); }
        public Choice top() { return choices.isEmpty() ? null : choices.getFirst(); }
        public String term(WikiPoi point) {
            var choice = match(point);
            return choice == null ? "" : choice.name();
        }
        public List<WikiPoi> sorted(Comparator<WikiPoi> ties) {
            var places = new ArrayList<WikiPoi>(byPlace.size());
            for (var choice : choices)
                for (var p : choice.points) if (match(p) == choice) places.add(p);
            places.sort(Comparator.<WikiPoi>comparingInt(p -> match(p).score).thenComparing(ties));
            return List.copyOf(places);
        }
    }

    private static final class Entry {
        final Key key;
        List<WikiPoi> points = new ArrayList<>();
        final SearchText label, extra, identity;
        SearchText category;
        final char mine;

        Entry(Key key, WikiPoi point) {
            this.key = key;
            label = new SearchText(key.name);
            identity = key.kind == Kind.POI && point.layer().equals("npc") && !point.name().equals(key.name)
                    ? new SearchText(point.name()) : null;
            mine = key.kind == Kind.POI && point.layer().equals("mines") && point.icon().length() == 1
                    ? point.icon().charAt(0) : 0;
            if (key.kind == Kind.POI) {
                String role = switch (point.layer()) {
                    case "safe", "hostile" -> "";
                    default -> point.sub();
                };
                extra = new SearchText(point.type() + " " + point.layer() + " " + role + " " + key.name);
            } else if (key.kind == Kind.BLOCK) {
                String alias = key.name.replace("Lapis ", "Lapis Lazuli ");
                if (alias.endsWith(" Block")) alias = "Block of " + alias.substring(0, alias.length() - 6);
                extra = alias.equals(key.name) ? null : new SearchText(alias);
            } else extra = null;
        }

        int score(SearchText.Query query, boolean fuzzy) {
            if (query.empty()) return 0;
            if (mine != 0 && mine == query.mine) return -2;
            if (mine != 0 && query.mines()) return 0;
            int score = label.score(query, fuzzy);
            if (identity != null && score > 0) score = Math.min(score, identity.score(query, fuzzy));
            if (extra != null && score > 0) score = Math.min(score, extra.score(query, fuzzy) + 3);
            if (category != null && score > 0) score = Math.min(score, category.score(query, fuzzy) + 5);
            return score;
        }
    }

    private static final Comparator<Choice> ORDER = Comparator.comparingInt(Choice::score)
            .thenComparingInt(c -> switch (c.kind()) {
                case MOB -> 0;
                case POI -> c.first().layer().equals("flight") ? 4 : 1;
                case BLOCK -> 2;
                default -> 3;
            })
            .thenComparing(c -> c.first().layer().equals("mines") ? c.key.type : "")
            .thenComparing(Choice::name, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(c -> c.key.type);
    private static volatile PoiSearch cached;
    private final PoiCatalog catalog;
    private final Map<String,Info> details, raw;
    private final Map<Key, Entry> index = new LinkedHashMap<>();

    PoiSearch(PoiCatalog catalog, Map<String,Info> details, Map<String,Info> raw) {
        this.catalog = catalog;
        this.details = details;
        this.raw = raw;
        for (var point : catalog.points()) {
            add(Kind.POI, PoiNames.display(point), point.type(), point);
            Info info = details.getOrDefault(point.id(), raw.getOrDefault(point.id(), PoiFacts.EMPTY));
            for (var row : info.mobs()) {
                int count = row.name().indexOf("× ");
                add(Kind.MOB, count < 0 ? row.name() : row.name().substring(count + 2), "", point);
            }
            for (var row : info.items()) {
                switch (info.title()) {
                    case "Blocks" -> add(Kind.BLOCK, row.name(), "", point);
                    case "Furnisher" -> {
                        // A legacy disk cache contains prices but no Kind until its next successful refresh.
                        boolean tool = row.category().equals("Building Tools") || row.category().isEmpty()
                                && (row.name().endsWith(" Axe") || row.name().endsWith(" Hoe") || row.name().endsWith(" Shovel"));
                        Kind kind = tool || row.name().endsWith(" Dye") ? Kind.ITEM : Kind.BLOCK;
                        if (!row.name().isEmpty()) {
                            var entry = add(kind, row.name(), "", point);
                            if (!row.category().isEmpty()) entry.category = new SearchText(row.category());
                        }
                    }
                    case "Flights to" -> add(Kind.POI, "Flight to " + row.name(), "Flight route", point);
                    default -> add(Kind.ITEM, row.name(), "", point);
                }
            }
        }
        for (var entry : index.values()) entry.points = List.copyOf(entry.points);
    }

    private Entry add(Kind kind, String name, String type, WikiPoi point) {
        if (name.isBlank()) return null;
        var key = new Key(kind, name, type);
        var entry = index.computeIfAbsent(key, k -> new Entry(k, point));
        if (entry.points.isEmpty() || entry.points.getLast() != point) entry.points.add(point);
        return entry;
    }

    /** The wiki worker warms this once per publication. A cold/offline catalog can still be searched. */
    static void prepare(PoiCatalog catalog, Map<String,Info> details) {
        cached = new PoiSearch(catalog, details, PoiFacts.raw());
    }

    public static Results find(PoiCatalog catalog, String text, String layer, Key accepted) {
        if (text.isBlank() && accepted == null) return Results.EMPTY;
        var active = cached;
        var details = WikiTables.version();
        var raw = PoiFacts.raw();
        if (active == null || active.catalog != catalog || active.details != details || active.raw != raw)
            cached = active = new PoiSearch(catalog, details, raw);
        return active.search(text, layer, accepted);
    }

    Results search(String text, String layer, Key accepted) {
        Input input = Input.read(text);
        if (accepted != null) {
            if (accepted.pointId != null) {
                WikiPoi point = catalog.get(accepted.pointId);
                if (point == null || layer != null && !layer.equals(point.layer())) return Results.EMPTY;
                var choice = new Choice(accepted, accepted.name, List.of(point), 0);
                return new Results(Kind.POI, List.of(choice));
            }
            Entry entry = index.get(accepted);
            var exact = new ArrayList<Choice>();
            if (entry != null) collect(exact, entry, layer, 0, false);
            return new Results(input.kind, exact);
        }
        if (input.body.startsWith("#")) {
            String group = input.body.substring(1).toLowerCase(Locale.ROOT);
            if (layer != null && !group.equals(layer)) return Results.EMPTY;
            layer = group;
            input = new Input(Kind.POI, "");
        }
        var query = new SearchText.Query(input.body);
        if (query.empty() && (!input.body.isEmpty() || input.kind == Kind.ALL)) return Results.EMPTY;
        List<Choice> choices = lookup(query, input.kind, layer, false);
        boolean fuzzy = choices.isEmpty() && query.canCorrect();
        if (fuzzy) choices = lookup(query, input.kind, layer, true);
        choices.sort(ORDER);
        if (input.kind == Kind.ALL && choices.size() > 1) {
            // A camp named for its only mob needs one suggestion. Explicit POI searches keep the camp.
            var mobs = new HashMap<String, List<WikiPoi>>();
            for (var c : choices) if (c.kind() == Kind.MOB) mobs.put(c.name(), c.points);
            choices.removeIf(c -> c.kind() == Kind.POI && c.points.equals(mobs.get(c.name())));
        }
        // Exact mine shortcuts are destinations. In particular "Mine K" must never include flight origins.
        if (query.mine != 0 && !query.singleLetter() && !choices.isEmpty() && choices.getFirst().score == -2)
            return new Results(input.kind, List.of(choices.getFirst()));
        return new Results(input.kind, choices, fuzzy || !choices.isEmpty() && choices.getFirst().score <= 0);
    }

    private List<Choice> lookup(SearchText.Query query, Kind filter, String layer, boolean fuzzy) {
        var choices = new ArrayList<Choice>();
        for (Entry entry : index.values()) {
            if (filter != Kind.ALL && entry.key.kind != filter) continue;
            // A flight origin is relevant only when the player is looking for a connection.
            if (entry.key.type.equals("Flight route") && !query.flights()) continue;
            int score = entry.score(query, fuzzy);
            if (score < SearchText.MISS) collect(choices, entry, layer, score, score == -2);
        }
        return choices;
    }

    private static void collect(List<Choice> choices, Entry entry, String layer, int score, boolean shortcut) {
        var points = layer == null ? entry.points
                : entry.points.stream().filter(p -> p.layer().equals(layer)).toList();
        if (!points.isEmpty())
            choices.add(new Choice(entry.key, shortcut ? points.getFirst().type() : entry.key.name, points, score));
    }
}
