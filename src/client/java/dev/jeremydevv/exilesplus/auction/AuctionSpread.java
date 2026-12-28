package dev.jeremydevv.exilesplus.auction;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Pattern;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;

/** A two-page browse window. Only the currently open server page owns actionable rows. */
final class AuctionSpread {
    private static final Pattern PAGE = Pattern.compile("(\\d{1,8})\\s*/\\s*(\\d{1,8})");
    private static final long COOLDOWN = 600, TIMEOUT = 6000;
    private final TreeMap<Integer, List<AuctionCanvas.Entry>> rows = new TreeMap<>();
    private AuctionCanvas current;
    private int page, total, target, expected;
    private long requestTime, readyTime;
    private boolean automate = true, expired;
    private int selectionPage, selectionSlot;
    private AuctionCanvas.Entry selected;
    private String notice = "";

    static AuctionSpread attach(AuctionCanvas board, AuctionSpread prior, long now) {
        if (board == null || !AuctionView.eligible(board) || board.tabs().stream().noneMatch(
                e -> e.active() && AuctionText.display(e.title()).equalsIgnoreCase("Browse"))) return null;
        var match = PAGE.matcher(AuctionText.display(board.page()));
        if (!match.matches()) return null;
        int page = Integer.parseInt(match.group(1)), total = Integer.parseInt(match.group(2));
        if (page < 1 || total < page) return null;
        boolean continuing = prior != null && prior.expected == page
                && context(prior.current).equals(context(board));
        var spread = continuing ? prior : new AuctionSpread();
        if (first(page) != first(spread.page)) spread.rows.clear();
        spread.current = board;
        spread.page = page;
        spread.total = total;
        spread.rows.tailMap(total, false).clear();
        spread.rows.put(page, board.entries());
        spread.expected = 0;
        spread.readyTime = Math.max(now + 350, spread.requestTime + COOLDOWN);
        if (spread.target == page || spread.target > total) spread.target = 0;
        if (spread.selected != null && spread.selectionPage != page) spread.target = spread.selectionPage;
        return spread;
    }

    private static List<String> context(AuctionCanvas board) {
        return board.controls().stream().map(e -> AuctionText.display(e.title())).toList();
    }

    private static int first(int page) { return page - (page % 2 == 0 ? 1 : 0); }

    AuctionCanvas display() {
        var entries = new ArrayList<AuctionCanvas.Entry>();
        rows.values().forEach(entries::addAll);
        return new AuctionCanvas(current.tabs(), current.controls(), entries, current.pagination(), current.page(),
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
    boolean canTurn(int dir) { return dir < 0 ? first(page) > 1 : first(page) + 2 <= total; }

    void turn(int dir) {
        if (!busy() && canTurn(dir)) {
            target = dir < 0 ? first(page) - 1 : first(page) + 2;
            automate = true;
        }
    }

    void select(AuctionCanvas.Entry entry) {
        for (var saved : rows.entrySet()) {
            for (int slot = 0; slot < saved.getValue().size(); slot++) {
                if (saved.getValue().get(slot) == entry && entry.click() != null && entry.hover() instanceof HoverEvent.ShowItem) {
                    selectionPage = saved.getKey();
                    selectionSlot = slot;
                    selected = entry;
                    target = page == selectionPage ? 0 : selectionPage;
                    return;
                }
            }
        }
    }

    Optional<ClickEvent> resolveSelection() {
        if (selected == null || expected != 0 || selectionPage != page) return Optional.empty();
        var wanted = selected;
        selected = null;
        target = 0;
        if (selectionSlot < current.entries().size()) {
            var fresh = current.entries().get(selectionSlot);
            if (fresh.click() != null && identity(page, selectionSlot, wanted).matches(identity(page, selectionSlot, fresh)))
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
            next = page == first(page) ? page + 1 : page - 1;
            if (next > total) return Optional.empty();
        }
        if (next == 0 || next == page) return Optional.empty();
        int dir = Integer.compare(next, page);
        String name = dir > 0 ? "Next Page" : "Previous Page";
        var links = current.pagination().stream().filter(e -> AuctionText.display(e.title()).equalsIgnoreCase(name))
                .map(AuctionCanvas.Entry::click).filter(ClickEvent.Custom.class::isInstance)
                .map(ClickEvent.Custom.class::cast)
                .filter(e -> e.id().toString().equals("paper:click_callback") && e.payload().isPresent()).distinct().toList();
        if (links.size() != 1) {
            automate = false;
            target = 0;
            selected = null;
            return Optional.empty();
        }
        expected = page + dir;
        requestTime = now;
        return Optional.of(links.getFirst());
    }
}
