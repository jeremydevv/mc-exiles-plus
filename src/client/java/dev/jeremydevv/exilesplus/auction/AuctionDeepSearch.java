package dev.jeremydevv.exilesplus.auction;

import dev.jeremydevv.exilesplus.GuideClient;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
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
    private static final long DELAY_MS = 1_500;
    private static final long TIMEOUT_MS = 6_000;
    private static final Pattern PAGE = Pattern.compile("(\\d{1,8})\\s*/\\s*(\\d{1,8})");
    private static final Pattern AGE = Pattern.compile("\\s+-\\s+.*?\\s+ago$", Pattern.CASE_INSENSITIVE);
    private static AuctionDeepSearch current;

    private final ClientPacketListener server;
    private final Scan scan = new Scan();
    private AuctionScreen screen;
    private DialogConnectionAccess transport;

    private AuctionDeepSearch(ClientPacketListener server) { this.server = server; }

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
        boolean searching, arrived, rewinding, panel, expired;
        int resultPage;
        Result destination;
        AuctionCanvas canvas;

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
            page = actual;
            total = count;
            canvas = next;
            expected = 0;
            arrived = false;
            if (searching) updateSearch();
            if (destination != null && destination.page == page) verify();
            return true;
        }

        void start(String value) {
            if (expired || expected != 0 || busy() || value.isBlank()) return;
            matches.clear();
            query = value.strip();
            searching = true;
            rewinding = page > 1;
            resultPage = 0;
            updateSearch();
        }

        void updateSearch() {
            if (rewinding && page > 1) {
                status = "Returning to page 1 · " + page + "/" + total;
                return;
            }
            rewinding = false;
            collect();
        }

        void collect() {
            String term = query.toLowerCase(Locale.ROOT);
            for (int i = 0; i < canvas.entries().size(); i++) {
                var row = resultAt(i);
                if (row == null) continue;
                String text = String.join(" ", row.title, row.detail, row.price).toLowerCase(Locale.ROOT);
                if (text.contains(term)) matches.put(new Position(page, i), row);
            }
            status = matches.size() + " matches · " + page + "/" + total + " pages";
            if (page >= total) stop(status);
        }

        Result resultAt(int slot) {
            if (slot < 0 || slot >= canvas.entries().size()) return null;
            var entry = canvas.entries().get(slot);
            if (!(entry.hover() instanceof HoverEvent.ShowItem hover) || entry.click() == null) return null;
            return new Result(page, slot, AuctionText.display(entry.title()), AuctionText.display(entry.detail()),
                    AuctionText.display(entry.price()), hover.item());
        }

        void go(Result row) {
            if (expired || destination != null || !matches.containsValue(row)) return;
            searching = false;
            rewinding = false;
            destination = row;
            status = "Going to page " + row.page;
            if (expected == 0 && page == row.page) verify();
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
            int direction = (rewinding && searching || destination != null && destination.page < page) ? -1 : 1;
            int target = page + direction;
            if (target < 1 || target > total) {
                stop("Page unavailable");
                return Optional.empty();
            }
            String label = direction == 1 ? "Next Page" : "Previous Page";
            var links = canvas.pagination().stream()
                    .filter(entry -> AuctionText.display(entry.title()).equalsIgnoreCase(label))
                    .map(AuctionCanvas.Entry::click).filter(ClickEvent.Custom.class::isInstance)
                    .map(ClickEvent.Custom.class::cast)
                    .filter(action -> action.id().toString().equals("paper:click_callback") && action.payload().isPresent())
                    .distinct().toList();
            if (links.size() != 1 || !sent.add(links.getFirst())) {
                stop("Page link unavailable");
                return Optional.empty();
            }
            requested = now;
            expected = target;
            return Optional.of(links.getFirst());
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
        if (state != null) state.scan.stop("Stopped · " + state.scan.matches.size() + " matches");
    }

    public static void go(AuctionScreen screen, Result result) {
        var state = active(screen);
        if (state != null && !AuctionSearch.busy(screen)) state.scan.go(result);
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

    static Scan state(AuctionScreen screen) {
        var state = active(screen);
        return state == null ? null : state.scan;
    }
}
