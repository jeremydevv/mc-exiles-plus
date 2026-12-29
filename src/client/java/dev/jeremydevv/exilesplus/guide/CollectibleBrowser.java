package dev.jeremydevv.exilesplus.guide;

import dev.jeremydevv.exilesplus.poi.CollectibleKind;
import dev.jeremydevv.exilesplus.poi.CollectibleKind.Region;
import dev.jeremydevv.exilesplus.poi.Collectibles;
import dev.jeremydevv.exilesplus.poi.Collectibles.Entry;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** A menu snapshot. Filtering, distance measurement and sorting never run in the draw loop. */
final class CollectibleBrowser {
    enum State {
        MISSING("Missing"), FOUND("Found"), ALL("All");
        final String label;
        State(String label) { this.label = label; }
        boolean includes(boolean found) { return this == ALL || (this == FOUND) == found; }
    }

    enum Order {
        NEAREST("Nearest"), FARTHEST("Farthest"), BIOME("Biome"), NAME("Name"), NUMBER("Number");
        final String label;
        Order(String label) { this.label = label; }
    }

    record Filter(Region biome, CollectibleKind type, State state, Order order) {
        static final Filter DEFAULT = new Filter(Region.ALL, null, State.MISSING, Order.NEAREST);
        Filter {
            if (type != null && !biome.includes(type.region)) throw new IllegalArgumentException("Type outside biome");
        }
        Filter biome(Region value) { return new Filter(value, value == biome ? type : null, state, order); }
        Filter type(CollectibleKind value) { return new Filter(value == null ? biome : value.region, value, state, order); }
        Filter state(State value) { return new Filter(biome, type, value, order); }
        Filter order(Order value) { return new Filter(biome, type, state, value); }
        boolean includes(CollectibleKind kind) { return biome.includes(kind.region) && (type == null || type == kind); }
        int total() { return type == null ? biome.total : type.total; }
        String scope() { return type == null ? title(biome) : type.title; }
        String typeName() { return type == null ? "All types" : type.title; }
    }

    record Row(Entry entry, boolean found, boolean target, double squared, int number) {
        String distance() { return squared < 0 ? "" : Math.round(Math.sqrt(squared)) + " m"; }
        String xyz() { return entry.x() + ", " + entry.y() + ", " + entry.z(); }
    }
    record Results(List<Row> rows, int mapped, int marked, int progress) {
        int missing() { return mapped - marked; }

        String emptyMessage(Filter filter) {
            if (filter.state == State.FOUND) return "No confirmed pins here yet";
            if (progress == filter.total()) return "Collection complete";
            if (mapped == 0) return "No locations mapped here yet";
            return "No more known locations · " + (filter.total() - progress) + " still to find";
        }
    }

    private static final Comparator<Row> NUMBER = Comparator.comparingInt(Row::number);
    private static final Comparator<Row> NAME = Comparator.comparing((Row r) -> r.entry.kind().title)
            .thenComparing(NUMBER).thenComparing(r -> r.entry.id());

    private CollectibleBrowser() { }

    static String pins(int count) { return count + (count == 1 ? " pin" : " pins"); }
    static String title(Region r) { return r == Region.ALL ? "All biomes" : r.title; }
    static String shortBiome(Region r) {
        return switch (r) {
            case FOREST -> "Forest";
            case SCULK -> "Sculk";
            default -> title(r);
        };
    }

    static String subtitle(Region r) {
        return switch (r) {
            case SPAWN -> "Wardenfall";
            case SWAMP -> "Wetlands";
            case ALL -> "All six areas";
            default -> r.title;
        };
    }

    /** The number belongs to the public marker name. Never treat a discovered coordinate as its number. */
    static int number(Entry item) {
        String name = item.name();
        int start = name.lastIndexOf(' ') + 1;
        if (name.contains("·") || start == 0 || start >= name.length()) return Integer.MAX_VALUE;
        int n = 0;
        for (int i = start; i < name.length(); i++) {
            char ch = name.charAt(i);
            if (ch < '0' || ch > '9') return Integer.MAX_VALUE;
            n = 10 * n + ch - '0';
        }
        return n;
    }

    static Results list(Collectibles book, Filter filter, String destination,
                        boolean located, double x, double y, double z) {
        var rows = new ArrayList<Row>();
        int mapped = 0, marked = 0;
        for (var e : book.entries()) {
            if (!filter.includes(e.kind())) continue;
            boolean found = book.found(e.id());
            mapped++;
            if (found) marked++;
            if (!filter.state.includes(found)) continue;
            rows.add(new Row(e, found, e.id().equals(destination), located ? e.distanceSquared(x, y, z) : -1, number(e)));
        }
        Comparator<Row> order = switch (filter.order) {
            case NEAREST -> Comparator.comparingDouble(Row::squared);
            case FARTHEST -> Comparator.comparingDouble(Row::squared).reversed();
            case BIOME -> Comparator.comparing(r -> r.entry.kind().region);
            case NAME -> NAME;
            case NUMBER -> NUMBER;
        };
        // Keep the active stop visible without changing which pins belong to a filter.
        rows.sort(Comparator.comparing(Row::target).reversed().thenComparing(order).thenComparing(NAME));
        int progress = filter.type == null ? book.count(filter.biome) : book.count(filter.type);
        return new Results(List.copyOf(rows), mapped, marked, progress);
    }
}
