package dev.jeremydevv.exilesplus.auction;

import dev.jeremydevv.exilesplus.auction.AuctionDeepSearch.Result;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.ClickEvent;

/** Complete browse pages for one connection and server filter, including empty pages. */
final class AuctionPageCache {
    static final long TTL_MS = 60_000;
    static final int MAX_PAGES = 128;

    private record Snapshot(long captured, List<Result> rows) {}

    private static WeakReference<ClientPacketListener> connection = new WeakReference<>(null);
    private static AuctionPageCache shared;

    static AuctionPageCache forConnection(ClientPacketListener server) {
        if (server == null) {
            connection.clear();
            shared = null;
            return new AuctionPageCache();
        }
        if (connection.get() != server) {
            connection = new WeakReference<>(server);
            shared = new AuctionPageCache();
        }
        return shared;
    }

    static String context(AuctionCanvas canvas) {
        var fields = new ArrayList<String>();
        fields.add(AuctionText.display(canvas.heading()));
        for (var control : canvas.controls()) {
            fields.add(AuctionText.display(control.title()));
            fields.add(AuctionText.display(control.detail()));
            fields.add(AuctionText.display(control.price()));
            fields.add(control.hover() instanceof HoverEvent.ShowText tooltip
                    ? tooltip.value().getString().strip() : "");
        }
        var key = new StringBuilder();
        for (String field : fields) key.append(field.length()).append(':').append(field);
        return key.toString();
    }

    private final java.util.LinkedHashSet<ClickEvent.Custom> used = new java.util.LinkedHashSet<>();
    private final LinkedHashMap<Integer, Snapshot> snapshots = new LinkedHashMap<>();
    private String context;
    private int total;

    // A callback belongs to a single server dialog, even if a replacement view
    // is constructed while the previous request is in flight.
    boolean claim(ClickEvent.Custom action) {
        if (!used.add(action)) return false;
        if (used.size() > MAX_PAGES * 4) used.removeFirst();
        return true;
    }

    void clear() {
        snapshots.clear();
    }

    private void refresh(String filter, int count, long now) {
        String key = filter.strip();
        if (!key.equals(context) || count != total) {
            clear();
            context = key;
            total = count;
        }
        snapshots.values().removeIf(snapshot -> now < snapshot.captured || now - snapshot.captured >= TTL_MS);
    }

    void put(String filter, int page, int count, List<Result> rows, long now) {
        refresh(filter, count, now);
        snapshots.remove(page);
        if (page < 1 || page > count || rows.stream().anyMatch(row -> row.page() != page)) return;
        snapshots.put(page, new Snapshot(now, List.copyOf(rows)));
        if (snapshots.size() > MAX_PAGES) snapshots.pollFirstEntry();
    }

    Map<Integer, List<Result>> pages(String filter, int count, long now) {
        refresh(filter, count, now);
        Map<Integer, List<Result>> pages = new TreeMap<>();
        snapshots.forEach((page, snapshot) -> pages.put(page, snapshot.rows));
        return pages;
    }

    static boolean matches(Result row, String query) {
        String term = normalize(query);
        return !term.isEmpty() && normalize(String.join(" ", row.title(), row.detail(), row.price())).contains(term);
    }

    private static String normalize(String text) {
        return text.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }
}
