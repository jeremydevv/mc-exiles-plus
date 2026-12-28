package dev.jeremydevv.exilesplus.auction;

import dev.jeremydevv.exilesplus.GuideClient;
import java.lang.ref.WeakReference;
import java.util.HashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.dialog.DialogConnectionAccess;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.DialogListDialog;
import net.minecraft.server.dialog.body.PlainMessage;

/** Only a new, unfiltered Browse session can select the default sort. */
public final class AuctionBrowse {
    private static final long TIMEOUT_MS = 6_000;
    private static AuctionBrowse current;
    private static WeakReference<ClientPacketListener> manualForm = new WeakReference<>(null);
    private static long submitted;
    private final ClientPacketListener server;
    private final Sort sort = new Sort();
    private AuctionScreen screen;
    private DialogConnectionAccess connection;
    private boolean incoming;

    private AuctionBrowse(ClientPacketListener server) { this.server = server; }

    static final class Sort {
        private final Set<ClickEvent.Custom> used = new HashSet<>();
        private String expected;
        private ClickEvent.Custom next;
        private long requested;

        boolean busy() { return next != null || expected != null; }

        void stop() {
            expected = null;
            next = null;
        }

        void accept(AuctionCanvas board) {
            String waiting = expected;
            stop();
            if (board == null || board.review().isPresent() || !board.actions().isEmpty()
                    || !AuctionText.display(board.page()).matches("1\\s*/\\s*\\d+")
                    || board.tabs().stream().noneMatch(tab -> tab.active()
                    && AuctionText.display(tab.title()).equalsIgnoreCase("Browse"))
                    || board.controls().stream().noneMatch(entry ->
                    AuctionText.display(entry.title()).matches("(?i)search or filter(?:\\.\\.\\.|…)"))) return;
            var sorts = board.controls().stream().filter(entry ->
                    entry.hover() instanceof HoverEvent.ShowText hover
                            && hover.value().getString().startsWith("ꜱᴏʀᴛ: ")).toList();
            if (sorts.size() != 1) return;
            var entry = sorts.getFirst();
            String mode = AuctionText.display(entry.title()).toUpperCase(Locale.ROOT);
            if (waiting != null && !waiting.equals(mode)) return;
            String target = switch (mode) {
                case "PRICIEST" -> "NEWEST";
                case "NEWEST" -> "CHEAPEST";
                default -> null;
            };
            if (target == null || used.size() >= 2 || !(entry.click() instanceof ClickEvent.Custom action)
                    || !action.id().toString().equals("paper:click_callback") || action.payload().isEmpty()
                    || used.contains(action)) return;
            var tooltip = ((HoverEvent.ShowText) entry.hover()).value().getString();
            String confirmed = switch (mode) {
                case "PRICIEST" -> "ꜱᴏʀᴛ: ᴘʀɪᴄɪᴇꜱᴛ ꜰɪʀꜱᴛ\n→ ʟᴇꜰᴛ-ᴄʟɪᴄᴋ ꜰᴏʀ ɴᴇᴡᴇꜱᴛ ꜰɪʀꜱᴛ";
                case "NEWEST" -> "ꜱᴏʀᴛ: ɴᴇᴡᴇꜱᴛ ꜰɪʀꜱᴛ\n→ ʟᴇꜰᴛ-ᴄʟɪᴄᴋ ꜰᴏʀ ᴄʜᴇᴀᴘᴇꜱᴛ ꜰɪʀꜱᴛ";
                default -> "";
            };
            if (!tooltip.equals(confirmed)) return;
            next = action;
            expected = target;
        }

        Optional<ClickEvent.Custom> request(long now) {
            if (next == null) {
                if (expected != null && now - requested >= TIMEOUT_MS) stop();
                return Optional.empty();
            }
            var callback = next;
            used.add(callback);
            requested = now;
            next = null;
            return Optional.of(callback);
        }
    }

    /** Called before vanilla unwraps the previous dialog into its parent screen. */
    public static void incoming(Dialog dialog, Screen previous) {
        var server = Minecraft.getInstance().getConnection();
        boolean returning = server != null && server == manualForm.get() && now() - submitted < TIMEOUT_MS;
        manualForm.clear();
        if (returning || server == null || !GuideClient.onMineBounds() || !AuctionScreen.supports(dialog)) {
            current = null;
            return;
        }
        if (previous instanceof AuctionScreen old) {
            if (current != null && current.server == server && current.screen == old && current.sort.busy()) {
                current.incoming = true;
            } else current = null;
        } else {
            current = new AuctionBrowse(server);
            current.incoming = true;
        }
    }

    public static void attach(AuctionScreen screen, Dialog source, AuctionCanvas board, DialogConnectionAccess connection) {
        var session = current;
        if (session == null || !session.incoming || session.server != Minecraft.getInstance().getConnection()) return;
        session.incoming = false;
        session.screen = screen;
        session.connection = connection;
        if (!(source instanceof DialogListDialog list) || list.dialogs().size() != 0
                || source.common().afterAction() != DialogAction.NONE || !source.common().inputs().isEmpty()
                || source.common().body().size() != 1 || !(source.common().body().getFirst() instanceof PlainMessage)
                || AuctionSearch.browse(source).isEmpty()) {
            current = null;
            return;
        }
        session.sort.accept(board);
    }

    public static boolean busy(AuctionScreen screen) {
        return current != null && current.screen == screen && current.sort.busy();
    }

    public static void tick(AuctionScreen screen) {
        var session = current;
        if (session == null || session.screen != screen) return;
        var client = Minecraft.getInstance();
        if (client.getConnection() != session.server || !GuideClient.onMineBounds() || client.gui.screen() != screen
                || AuctionSearch.busy(screen) || AuctionDeepSearch.busy(screen) || AuctionDeepSearch.pending(screen)) {
            current = null;
            return;
        }
        session.sort.request(now())
                .ifPresent(action -> session.connection.sendCustomAction(action.id(), action.payload()));
    }

    private static long now() { return System.nanoTime() / 1_000_000; }

    public static void manual(AuctionScreen screen, Optional<ClickEvent> event) {
        // Native confirmation forms close before the server sends their reply.
        // A null previous screen in this case is still part of the same session.
        if (event.orElse(null) instanceof ClickEvent.Custom action
                && action.id().toString().equals("paper:dialog_click_callback")
                && AuctionText.display(screen.getTitle()).equalsIgnoreCase("Search the Auction House")) {
            manualForm = new WeakReference<>(Minecraft.getInstance().getConnection());
            submitted = now();
        }
        if (current != null && current.screen == screen) current = null;
    }

    public static void removed(AuctionScreen screen) {
        if (current != null && current.screen == screen && !current.incoming) current = null;
    }
}
