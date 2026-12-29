package dev.jeremydevv.exilesplus.auction;

import dev.jeremydevv.exilesplus.GuideClient;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.dialog.DialogConnectionAccess;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.world.item.ItemStackTemplate;

/** A player-initiated, connection-local scan. Only fresh page links can be sent. */
public final class AuctionDeepSearch {
    private static final long DELAY_MS = 500;
    private static final long TIMEOUT_MS = 6_000;
    private static final Pattern PAGE = Pattern.compile("(\\d{1,8})\\s*/\\s*(\\d{1,8})");
    private static final Pattern AGE = Pattern.compile("\\s+-\\s+.*?\\s+ago$", Pattern.CASE_INSENSITIVE);
    private static AuctionDeepSearch current;

    private final ClientPacketListener server;
    private final Scan scan;
    private AuctionScreen screen;
    private DialogConnectionAccess transport;

    private AuctionDeepSearch(ClientPacketListener server) {
        this.server = server;
        scan = new Scan(AuctionPageCache.forConnection(server));
    }

    public record Result(int page, int slot, String title, String detail, String price, ItemStackTemplate item) {
        boolean matches(Result current) {
            return current != null && page == current.page && slot == current.slot
                    && title.equals(current.title) && price.equals(current.price)
                    && seller(detail).equals(seller(current.detail)) && item != null && item.equals(current.item);
        }

        private static String seller(String detail) {
            return AGE.matcher(detail).replaceFirst("");
        }
    }

    static boolean browse(AuctionCanvas board) {
        if (!AuctionView.eligible(board)) return false;
        var active = board.tabs().stream().filter(AuctionCanvas.Entry::active).toList();
        return active.size() == 1 && AuctionText.display(active.getFirst().title()).equalsIgnoreCase("Browse");
    }

    static Result listing(AuctionCanvas board, int page, int slot) {
        if (slot < 0 || slot >= board.entries().size()) return null;
        var row = board.entries().get(slot);
        if (!(row.hover() instanceof HoverEvent.ShowItem item)
                || !(row.click() instanceof ClickEvent.Custom action)
                || !action.id().toString().equals("paper:click_callback") || action.payload().isEmpty()) return null;
        String title = AuctionText.display(row.title());
        String price = AuctionText.display(row.price());
        if (title.isBlank() || price.isBlank()) return null;
        return new Result(page, slot, title, AuctionText.display(row.detail()), price, item.item());
    }

    static Optional<ClickEvent.Custom> review(AuctionCanvas board, int page, Result wanted) {
        if (!browse(board) || !wanted.matches(listing(board, page, wanted.slot))) return Optional.empty();
        var action = (ClickEvent.Custom) board.entries().get(wanted.slot).click();
        if (board.entries().stream().filter(row -> action.equals(row.click())).count() != 1
                || board.pagination().stream().anyMatch(row -> action.equals(row.click()))
                || board.controls().stream().anyMatch(row -> action.equals(row.click()))
                || board.tabs().stream().anyMatch(row -> action.equals(row.click()))) return Optional.empty();
        return Optional.of(action);
    }

    record Loading(Result listing, int page, int expected) {
        String progress() {
            if (expected == 0 && page == listing.page()) return "Opening review…";
            String status = "Page " + page + " → " + listing.page();
            if (expected != 0 && expected != listing.page()) status += " · Loading " + expected;
            return status;
        }
    }

    static boolean consumeKey(Loading modal, net.minecraft.client.input.KeyEvent event, Runnable cancel) {
        if (modal == null) return false;
        if (event.isEscape()) cancel.run();
        return true;
    }

    private record Position(int page, int slot) {}

    static final class Scan {
        final LinkedHashMap<Position, Result> matches = new LinkedHashMap<>();
        String query = "", status = "";
        int page, total, expected;
        long requested;
        final AuctionPageCache pages;
        final Set<Integer> visited = new HashSet<>();
        String context;
        int target, resultPage;
        Result destination;
        Result verified;
        AuctionCanvas canvas;
        boolean searching, arrived, panel, expired;

        Scan() { this(new AuctionPageCache()); }

        Scan(AuctionPageCache pages) { this.pages = pages; }

        boolean busy() { return searching || destination != null; }

        Loading loading() {
            Result listing = destination == null ? verified : destination;
            return listing == null ? null : new Loading(listing, page, expected);
        }

        void stop(String reason) {
            searching = false;
            destination = null;
            verified = null;
            status = reason;
        }

        boolean attach(AuctionCanvas next) {
            var number = PAGE.matcher(AuctionText.display(next.page()));
            if (!number.matches() || !browse(next)) return false;
            int actual = Integer.parseInt(number.group(1));
            int count = Integer.parseInt(number.group(2));
            if (actual < 1 || actual > count || expected != 0 && expected != actual) return false;
            String nextContext = AuctionPageCache.context(next);
            if (busy() && !nextContext.equals(context)) return false;
            if (destination != null && count != total) return false;
            if (verified != null) stop("Listing changed · check this page");
            if (!nextContext.equals(context) || count != total && !searching) {
                matches.clear();
                visited.clear();
                status = "";
                verified = null;
            }
            context = nextContext;
            page = actual;
            total = count;
            canvas = next;
            expected = 0;
            arrived = false;
            var rows = liveRows();
            pages.put(context, page, total, rows, now());
            if (searching) {
                collect(page, rows);
                updateSearch();
            }
            if (destination != null) {
                if (destination.page == page) verify();
                else status = "Page " + page + " → " + destination.page;
            }
            return true;
        }

        private List<Result> liveRows() {
            var rows = new ArrayList<Result>();
            for (int slot = 0; slot < canvas.entries().size(); slot++) {
                var row = resultAt(slot);
                if (row != null) rows.add(row);
            }
            return rows;
        }

        void start(String value) {
            if (expired || expected != 0 || busy() || verified != null) return;
            matches.clear();
            query = value.strip();
            searching = true;
            resultPage = 0;
            visited.clear();
            pages.pages(context, total, now()).forEach(this::collect);
            if (!visited.contains(page)) collect(page, liveRows());
            updateSearch();
        }

        void collect(int number, List<Result> rows) {
            visited.add(number);
            if (query.isEmpty()) return;
            matches.keySet().removeIf(position -> position.page == number);
            for (var row : rows) {
                if (AuctionPageCache.matches(row, query)) matches.put(new Position(number, row.slot), row);
            }
        }

        void updateSearch() {
            visited.removeIf(number -> number > total);
            matches.keySet().removeIf(position -> position.page > total);
            target = page + 1;
            while (target <= total && visited.contains(target)) target++;
            if (target > total) {
                target = page - 1;
                while (target > 0 && visited.contains(target)) target--;
            }
            status = progress();
            if (target == 0) stop(status);
        }

        String progress() {
            String pagesSeen = visited.size() + "/" + total + " pages";
            return query.isEmpty() ? "Visited " + pagesSeen : matches.size() + " matches · " + pagesSeen;
        }

        static List<Result> localResults(Map<Integer, List<Result>> snapshots, String query) {
            if (query.isBlank()) return List.of();
            return snapshots.values().stream().flatMap(List::stream)
                    .filter(row -> AuctionPageCache.matches(row, query)).toList();
        }

        Result resultAt(int slot) {
            return listing(canvas, page, slot);
        }

        boolean go(Result row) {
            if (expired || destination != null || verified != null || !searching && expected != 0) return false;
            if (matches.get(new Position(row.page, row.slot)) != row
                    && pages.pages(context, total, now()).getOrDefault(row.page, List.of()).stream()
                            .noneMatch(saved -> saved == row)) {
                status = "Preview expired · scan again";
                return false;
            }
            searching = false;
            destination = row;
            status = "Going to page " + row.page;
            if (expected == 0 && page == row.page) verify();
            return true;
        }

        void verify() {
            var wanted = destination;
            boolean present = review(canvas, page, wanted).isPresent();
            stop(present ? "Page " + page + " · listing " + (wanted.slot + 1) + " verified"
                    : "Listing changed · check this page");
            if (present) verified = wanted;
        }

        Optional<ClickEvent.Custom> resolveSelection() {
            if (verified == null) return Optional.empty();
            var wanted = verified;
            verified = null;
            var action = review(canvas, page, wanted);
            if (action.isPresent() && pages.claim(action.get())) return action;
            status = "Listing unavailable · select again";
            return Optional.empty();
        }

        Optional<ClickEvent.Custom> next(long now) {
            if (expected != 0) {
                if (now - requested >= TIMEOUT_MS) {
                    expected = 0;
                    expired = true;
                    stop("No response · reopen the Auction House");
                }
                return Optional.empty();
            }
            if (!busy() || now - requested < DELAY_MS) return Optional.empty();
            int goal = destination == null ? target : destination.page;
            if (goal < 1 || goal > total) {
                stop("Page unavailable");
                return Optional.empty();
            }
            var link = AuctionNavigation.link(canvas, page, goal);
            if (link.isEmpty() || !pages.claim(link.get().action())) {
                stop("Page link unavailable");
                return Optional.empty();
            }
            requested = now;
            expected = link.get().page();
            return Optional.of(link.get().action());
        }
    }

    private static long now() { return System.nanoTime() / 1_000_000; }

    private static AuctionDeepSearch active(AuctionScreen screen) {
        var state = current;
        if (state == null || state.screen != screen) return null;
        var client = Minecraft.getInstance();
        if (client.getConnection() != state.server || !GuideClient.onMineBounds()) {
            current = null;
            return null;
        }
        return state;
    }

    public static void attach(AuctionScreen screen, AuctionCanvas canvas, DialogConnectionAccess transport) {
        var server = Minecraft.getInstance().getConnection();
        if (server == null || !GuideClient.onMineBounds()) {
            current = null;
            return;
        }
        if (current != null && current.screen == screen && current.server == server) return;
        if (current == null || current.server != server || !current.scan.arrived) current = new AuctionDeepSearch(server);
        if (!current.scan.attach(canvas)) {
            current = null;
            return;
        }
        current.screen = screen;
        current.transport = transport;
    }

    public static void receive(Dialog dialog) {
        var state = current;
        if (state == null) return;
        var client = Minecraft.getInstance();
        if (active(state.screen) == null || client.gui.screen() != state.screen
                || state.scan.expected == 0 || state.scan.arrived || now() - state.scan.requested >= TIMEOUT_MS
                || dialog.common().body().stream().noneMatch(PlainMessage.class::isInstance)) {
            current = null;
            return;
        }
        state.scan.arrived = true;
    }

    public static void tick(AuctionScreen screen) {
        var state = active(screen);
        if (state == null) return;
        if (Minecraft.getInstance().gui.screen() != screen || AuctionSearch.busy(screen)) {
            current = null;
            return;
        }
        var review = state.scan.resolveSelection();
        if (review.isPresent()) {
            screen.openReview(review.get());
            return;
        }
        state.scan.next(now()).ifPresent(callback -> state.transport.sendCustomAction(callback.id(), callback.payload()));
    }

    public static void start(AuctionScreen screen, String query) {
        var state = active(screen);
        if (state != null && !AuctionSearch.busy(screen)) state.scan.start(query);
    }

    public static void stop(AuctionScreen screen) {
        var state = active(screen);
        if (state != null) state.scan.stop("Stopped · " + state.scan.progress());
    }

    public static boolean go(AuctionScreen screen, Result result) {
        var state = active(screen);
        return state != null && !AuctionSearch.busy(screen) && state.scan.go(result);
    }

    public static void cancel(AuctionScreen screen) {
        if (current != null && current.screen == screen) current = null;
    }

    static void removed(AuctionScreen screen) {
        if (current != null && current.screen == screen && !current.scan.arrived) current = null;
    }

    public static boolean busy(AuctionScreen screen) {
        var state = active(screen);
        return state != null && state.scan.busy();
    }

    public static boolean pending(AuctionScreen screen) {
        var state = active(screen);
        return state != null && (state.scan.expected != 0 || state.scan.expired || state.scan.verified != null);
    }

    static boolean expired(AuctionScreen screen) {
        var state = active(screen);
        return state != null && state.scan.expired;
    }

    public static String query(AuctionScreen screen) {
        var state = active(screen);
        return state == null ? "" : state.scan.query;
    }

    public static String status(AuctionScreen screen) {
        var state = active(screen);
        return state == null ? "" : state.scan.status;
    }

    public static List<Result> results(AuctionScreen screen) {
        var state = active(screen);
        return state == null ? List.of() : List.copyOf(state.scan.matches.values());
    }

    static Map<Integer, List<Result>> pages(AuctionScreen screen) {
        var scan = state(screen);
        return scan == null ? Map.of() : scan.pages.pages(scan.context, scan.total, now());
    }

    static Scan state(AuctionScreen screen) {
        var state = active(screen);
        return state == null ? null : state.scan;
    }
}
