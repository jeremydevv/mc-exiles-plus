package dev.jeremydevv.exilesplus.auction;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Pattern;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

/** A two-page browse window. Only the currently open server page owns actionable rows. */
final class AuctionSpread {
    private static final Pattern PAGE = Pattern.compile("(\\d{1,8})\\s*/\\s*(\\d{1,8})");
    private static final long COOLDOWN = 600, TIMEOUT = 6000;
    private final TreeMap<Integer, List<AuctionCanvas.Entry>> rows = new TreeMap<>();
    private final Map<AuctionCanvas.Entry, AuctionDeepSearch.Result> previews = new IdentityHashMap<>();
    private final AuctionPageCache cache;
    private String context;
    private int view;
    private AuctionCanvas current;
    private int page, total, target, expected;
    private long requestTime, readyTime, nextCacheCheck;
    private boolean automate = true, expired;
    private int selectionPage, selectionSlot;
    private AuctionCanvas.Entry selected;
    private String notice = "";

    private AuctionSpread(AuctionPageCache cache) { this.cache = cache; }

    static AuctionSpread attach(AuctionCanvas board, AuctionSpread prior, long now) {
        return attach(board, prior, now, prior == null ? new AuctionPageCache() : prior.cache);
    }

    static AuctionSpread attach(AuctionCanvas board, AuctionSpread prior, long now, AuctionPageCache cache) {
        if (board == null || !AuctionView.eligible(board) || board.tabs().stream().noneMatch(
                e -> e.active() && AuctionText.display(e.title()).equalsIgnoreCase("Browse"))) return null;
        var match = PAGE.matcher(AuctionText.display(board.page()));
        if (!match.matches()) return null;
        int page = Integer.parseInt(match.group(1)), total = Integer.parseInt(match.group(2));
        if (page < 1 || total < page) return null;
        String context = AuctionPageCache.context(board);
        boolean continuing = prior != null && prior.expected == page && prior.cache == cache
                && prior.context.equals(context) && prior.total == total;
        var spread = continuing ? prior : new AuctionSpread(cache);
        spread.context = context;
        spread.current = board;
        spread.page = page;
        spread.total = total;
        var snapshot = new ArrayList<AuctionDeepSearch.Result>();
        for (int slot = 0; slot < board.entries().size(); slot++) {
            var entry = board.entries().get(slot);
            if (entry.click() != null && entry.hover() instanceof HoverEvent.ShowItem)
                snapshot.add(identity(page, slot, entry));
        }
        cache.put(context, page, total, snapshot, now);
        spread.show(first(page), cache.pages(context, total, now));
        spread.expected = 0;
        spread.readyTime = Math.max(now + 350, spread.requestTime + COOLDOWN);
        if (spread.target == page || spread.target > total) spread.target = 0;
        if (spread.selected != null && spread.selectionPage != page) spread.target = spread.selectionPage;
        return spread;
    }

    private void show(int start, Map<Integer, List<AuctionDeepSearch.Result>> saved) {
        view = start;
        rows.clear();
        previews.clear();
        for (int number = start; number <= Math.min(start + 1, total); number++) {
            if (number == page) {
                rows.put(number, current.entries());
            } else if (saved.containsKey(number)) {
                var entries = new ArrayList<AuctionCanvas.Entry>();
                for (var row : saved.get(number)) {
                    var entry = new AuctionCanvas.Entry(Component.literal(row.title()), Component.literal(row.detail()),
                            Component.literal(row.price()), null, new HoverEvent.ShowItem(row.item()));
                    previews.put(entry, row);
                    entries.add(entry);
                }
                rows.put(number, entries);
            }
        }
    }

    boolean refresh(long now) {
        if (busy() || rows.size() == 1 && rows.containsKey(page) || now < nextCacheCheck) return false;
        nextCacheCheck = now + 500;
        var saved = cache.pages(context, total, now);
        if (rows.keySet().stream().allMatch(number -> number == page || saved.containsKey(number))) return false;
        show(first(page), saved);
        automate = false;
        return true;
    }

    private static int first(int page) { return page - (page % 2 == 0 ? 1 : 0); }

    AuctionCanvas display() {
        var entries = new ArrayList<AuctionCanvas.Entry>();
        rows.values().forEach(entries::addAll);
        return new AuctionCanvas(current.tabs(), current.controls(), entries, current.pagination(), Component.literal(label()),
                current.heading(), current.note(), current.actions(), current.review());
    }

    String label() {
        int a = rows.firstKey(), b = rows.lastKey();
        return (a == b ? Integer.toString(a) : a + "–" + b) + " / " + total;
    }

    String notice() { return notice; }
    boolean expired() { return expired; }
    boolean waiting() { return expected != 0; }
    boolean busy() { return expired || waiting() || target != 0 || selected != null; }
    boolean canTurn(int dir) { return dir < 0 ? view > 1 : view + 2 <= total; }

    boolean turn(int dir, long now) {
        if (busy() || !canTurn(dir)) return false;
        int start = view + (dir < 0 ? -2 : 2);
        var saved = cache.pages(context, total, now);
        notice = "";
        automate = true;
        if (saved.containsKey(start) || saved.containsKey(start + 1) || first(page) == start) {
            show(start, saved);
            automate = first(page) == start || rows.size() == 1 && rows.firstEntry().getValue().isEmpty();
            return true;
        }
        target = dir < 0 ? start + 1 : start;
        return false;
    }

    void select(AuctionCanvas.Entry entry, long now) {
        if (expired || selected != null || target != 0 || !(entry.hover() instanceof HoverEvent.ShowItem)) return;
        var preview = previews.get(entry);
        if (preview != null) {
            var saved = cache.pages(context, total, now).get(preview.page());
            if (saved == null || !saved.contains(preview)) return;
            selectionPage = preview.page();
            selectionSlot = preview.slot();
        } else {
            if (!rows.containsKey(page) || entry.click() == null) return;
            selectionPage = page;
            selectionSlot = -1;
            for (int i = 0; i < current.entries().size(); i++) {
                if (current.entries().get(i) == entry) selectionSlot = i;
            }
            if (selectionSlot < 0) return;
        }
        selected = entry;
        target = page == selectionPage ? 0 : selectionPage;
    }

    Optional<ClickEvent> resolveSelection() {
        if (selected == null || expected != 0 || selectionPage != page) return Optional.empty();
        var wanted = selected;
        selected = null;
        target = 0;
        if (selectionSlot < current.entries().size()) {
            var fresh = current.entries().get(selectionSlot);
            if (fresh.click() != null && fresh.hover() instanceof HoverEvent.ShowItem
                    && identity(page, selectionSlot, wanted).matches(identity(page, selectionSlot, fresh)))
                return Optional.of(fresh.click());
        }
        notice = "Listing changed. Select it again.";
        return Optional.empty();
    }

    private static AuctionDeepSearch.Result identity(int page, int slot, AuctionCanvas.Entry e) {
        return new AuctionDeepSearch.Result(page, slot, AuctionText.display(e.title()), AuctionText.display(e.detail()),
                AuctionText.display(e.price()), e.hover() instanceof HoverEvent.ShowItem item ? item.item() : null);
    }

    Optional<ClickEvent.Custom> next(long now, boolean allowPrefetch) {
        if (expired) return Optional.empty();
        if (waiting()) {
            if (now - requestTime >= TIMEOUT) {
                expected = 0;
                target = 0;
                selected = null;
                expired = true;
                notice = "Page timed out. Reopen /ah to refresh.";
            }
            return Optional.empty();
        }
        if (now < readyTime) return Optional.empty();
        int next = target;
        if (next == 0 && automate && allowPrefetch && rows.size() == 1 && selected == null) {
            next = rows.containsKey(view) ? view + 1 : view;
            if (next > total) return Optional.empty();
        }
        if (next == 0 || next == page) return Optional.empty();
        var link = AuctionNavigation.link(current, page, next);
        if (link.isEmpty()) {
            automate = false;
            target = 0;
            selected = null;
            return Optional.empty();
        }
        expected = link.get().page();
        requestTime = now;
        return Optional.of(link.get().action());
    }
}
