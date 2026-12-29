package dev.jeremydevv.exilesplus.items;

import dev.jeremydevv.exilesplus.items.ItemCatalog.Entry;
import dev.jeremydevv.exilesplus.items.ItemCatalog.Span;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Reverse links from a wiki topic to the items that mention it in the offline guide. */
record ItemGuideTopic(String name, String path, List<Entry> sources, List<Entry> related) {
    static ItemGuideTopic lookup(String path, String linkLabel) {
        String canonical = ItemCatalog.topicName(path);
        String name = canonical.isBlank() ? title(path, linkLabel) : canonical;
        return lookup(new Span(name, path), ItemCatalog.all());
    }

    static ItemGuideTopic lookup(Span link, List<Entry> entries) {
        String path = link.path();
        if (path.isBlank()) throw new IllegalArgumentException("Missing wiki path");
        var sources = new ArrayList<Entry>();
        var related = new ArrayList<Entry>();
        Set<String> seen = new HashSet<>();
        for (Entry entry : entries) {
            if (!seen.add(entry.id())) continue;
            if (references(entry.get(), path) || references(entry.otherSources(), path)) {
                sources.add(entry);
            } else if (references(entry.does(), path)) {
                related.add(entry);
            }
        }
        var order = Comparator.comparing(Entry::name).thenComparing(Entry::id);
        sources.sort(order);
        related.sort(order);
        return new ItemGuideTopic(link.text(), path, List.copyOf(sources), List.copyOf(related));
    }

    private static boolean references(List<Span> spans, String path) {
        return spans.stream().anyMatch(span -> span.path().equals(path));
    }

    static String title(String path, String label) {
        String name = label.strip();
        int separator = name.indexOf('·');
        if (separator >= 0) name = name.substring(0, separator).strip();
        if (name.startsWith("Trap ")) name = name.substring(5);
        if (!name.isEmpty() && !(separator >= 0 && path.startsWith("/wiki/npcs/"))) return name;

        String slug = path.substring(path.lastIndexOf('/') + 1).split("#", 2)[0];
        var title = new StringBuilder();
        for (String word : slug.split("[-_]+")) {
            if (word.isEmpty()) continue;
            if (!title.isEmpty()) title.append(' ');
            title.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return title.isEmpty() ? slug : title.toString();
    }
}
