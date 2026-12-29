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
                    && seller(detail).equals(seller(current.detail)) && item.equals(current.item);
        }

        private static String seller(String detail) {
            return AGE.matcher(detail).replaceFirst("");
        }
    }

    private record Position(int page, int slot) {}

    static final class Scan {
        final LinkedHashMap<Position, Result> matches = new LinkedHashMap<>();
        final Set<ClickEvent.Custom> sent = new HashSet<>();
        String query = "", status = "";
        int page, total, expected;
        long requested;
        final AuctionPageCache pages;
        final Set<Integer> visited = new HashSet<>();
        String context;
        int target, resultPage;
        Result destination;
        AuctionCanvas canvas;
        boolean searching, arrived, panel, expired;

        Scan() { this(new AuctionPageCache()); }

        Scan(AuctionPageCache pages) { this.pages = pages; }

        boolean busy() { return searching || destination != null; }

        void stop(String reason) {
            searching = false;
            destination = null;
            status = reason;
        }

        boolean attach(AuctionCanvas next) {
            var number = PAGE.matcher(AuctionText.display(next.page()));
            if (!number.matches() || next.review().isPresent()
                    || next.tabs().stream().noneMatch(tab -> tab.active()
                    && AuctionText.display(tab.title()).equalsIgnoreCase("Browse"))) return false;
            int actual = Integer.parseInt(number.group(1));
            int count = Integer.parseInt(number.group(2));
            if (actual < 1 || actual > count || expected != 0 && expected != actual) return false;
            String nextContext = AuctionPageCache.context(next);
            if (busy() && !nextContext.equals(context)) return false;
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
            if (destination != null && destination.page == page) verify();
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
            if (expired || expected != 0 || busy()) return;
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
            if (slot < 0 || slot >= canvas.entries().size()) return null;
            var entry = canvas.entries().get(slot);
            if (!(entry.hover() instanceof HoverEvent.ShowItem hover) || entry.click() == null) return null;
            return new Result(page, slot, AuctionText.display(entry.title()), AuctionText.display(entry.detail()),
                    AuctionText.display(entry.price()), hover.item());
        }

        boolean go(Result row) {
            if (expired || destination != null || !searching && expected != 0) return false;
            if (!matches.containsValue(row)
                    && !pages.pages(context, total, now()).getOrDefault(row.page, List.of()).contains(row)) {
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
            boolean present = destination.matches(resultAt(destination.slot));
            stop(present ? "Page " + page + " · listing " + (destination.slot + 1) + " verified"
                    : "Listing changed · check this page");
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
            if (link.isEmpty() || !sent.add(link.get().action())) {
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
                || state.scan.expected == 0 || state.scan.arrived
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
        return state != null && (state.scan.expected != 0 || state.scan.expired);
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
