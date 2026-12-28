package dev.jeremydevv.exilesplus.auction;

import dev.jeremydevv.exilesplus.GuideClient;
import dev.jeremydevv.exilesplus.guide.MenuArt;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.dialog.DialogConnectionAccess;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.dialog.ConfirmationDialog;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.dialog.DialogListDialog;
import net.minecraft.server.dialog.action.Action.ValueGetter;
import net.minecraft.server.dialog.action.CustomAll;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.dialog.input.SingleOptionInput;
import net.minecraft.server.dialog.input.TextInput;

/** One outstanding request per visible browse screen. Each server callback is single-use. */
public final class AuctionSearch {
    private static AuctionSearch current;
    private final ClientPacketListener server;
    private final Query query = new Query();
    private AuctionScreen screen;
    private EditBox field;
    private boolean focus;
    private int cursor;
    private DialogConnectionAccess connection;
    private ClickEvent.Custom open;

    private AuctionSearch(ClientPacketListener server) {
        this.server = server;
    }

    static final class Query {
        enum Phase { IDLE, FORM, RESULTS }
        Phase phase = Phase.IDLE;
        String typed = "", applied = "", submitted;
        long changed, requested;

        void edit(String value, long now) {
            typed = value;
            changed = now;
        }

        boolean busy() {
            return phase != Phase.IDLE || !typed.equals(applied);
        }

        boolean request(long now) {
            if (phase != Phase.IDLE || !busy() || now - changed < 250) return false;
            requested = now;
            phase = Phase.FORM;
            return true;
        }

        void submit() {
            submitted = typed;
            phase = Phase.RESULTS;
        }

        void result() {
            applied = submitted;
            phase = Phase.IDLE;
        }
    }

    private static long clock() {
        return System.nanoTime() / 1_000_000;
    }

    private boolean active() {
        var client = Minecraft.getInstance();
        return server == client.getConnection() && GuideClient.onMineBounds() && client.gui.screen() == screen;
    }

    public static Optional<EditBox> attach(AuctionScreen screen, Dialog source, DialogConnectionAccess connection,
                                           Font font, int width) {
        var callback = browse(source);
        var server = Minecraft.getInstance().getConnection();
        if (callback.isEmpty() || server == null || !GuideClient.onMineBounds()) {
            current = null;
            return Optional.empty();
        }
        if (current == null || current.server != server) {
            current = new AuctionSearch(server);
            String applied = screen.listedSearch();
            current.query.typed = applied;
            current.query.applied = applied;
            current.cursor = applied.length();
        }
        var state = current;
        if (state.screen != screen || state.field == null) {
            state.screen = screen;
            state.open = callback.get();
            state.connection = connection;
            state.field = new EditBox(font, width, 20, Component.literal("Search the Auction House")) {
                @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
                    boolean complete = event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT
                            || event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_TAB;
                    if (complete && screen.permitsCompletion(getValue()) && event.modifiers() == 0 && getCursorPosition() == getValue().length()
                            && getHighlighted().isEmpty()) {
                        String suggestion = AuctionSuggestions.completion(getValue(), 32);
                        if (!suggestion.isBlank()) {
                            setValue(suggestion);
                            moveCursorToEnd(false);
                            return true;
                        }
                    }
                    return super.keyPressed(event);
                }
            };
            state.field.setHint(Component.literal("Search items or sellers").withColor(MenuArt.MUTED));
            state.field.setMaxLength(32);
            state.field.setValue(state.query.typed);
            state.field.setCursorPosition(state.cursor);
            state.field.setResponder(value -> state.query.edit(value, clock()));
        }
        state.field.setWidth(width);
        return Optional.of(state.field);
    }

    public static void restoreFocus(AuctionScreen screen) {
        if (current != null && current.screen == screen && current.focus) {
            screen.focusField(current.field);
            current.focus = false;
        }
    }

    public static boolean busy(AuctionScreen screen) {
        return current != null && current.screen == screen && (current.query.busy() || expired(screen));
    }

    static boolean expired(AuctionScreen screen) {
        return current != null && current.screen == screen && !current.field.active;
    }

    public static void cancel(AuctionScreen screen) {
        if (current != null && current.screen == screen) current = null;
    }

    public static void tick(AuctionScreen screen) {
        var state = current;
        if (state == null || state.screen != screen || !state.active()) return;
        String value = state.field.getValue();
        String suggestion = state.field.isFocused() && screen.permitsCompletion(value) && state.field.getCursorPosition() == value.length()
                ? AuctionSuggestions.completion(value, 32) : "";
        state.field.setSuggestion(suggestion.length() > value.length() ? suggestion.substring(value.length()) : null);
        if (state.query.phase != Query.Phase.IDLE && clock() - state.query.requested > 6000) {
            // Only a fresh dialog can make the previous rows safe to use again.
            state.field.setValue(state.query.applied);
            state.query.phase = Query.Phase.IDLE;
            state.field.setHint(Component.literal("Reopen the Auction House"));
            state.field.active = false;
            state.field.setEditable(false);
            return;
        }
        if (state.open == null || AuctionBrowse.busy(screen)) return;
        if (state.query.request(clock())) {
            var callback = state.open;
            state.open = null;
            state.connection.sendCustomAction(callback.id(), callback.payload());
        }
    }

    /** Consume only an expected intermediate form before vanilla resets the GUI. */
    public static boolean interceptForm(Dialog dialog, DialogConnectionAccess connection) {
        var state = current;
        if (state == null || !state.active() || state.query.phase != Query.Phase.FORM) return false;
        var action = search(dialog, state.query.typed);
        if (action.isEmpty()) return false;
        state.query.submit();
        state.query.requested = clock();
        var callback = action.get();
        connection.sendCustomAction(callback.id(), callback.payload());
        return true;
    }

    public static void receive(Dialog dialog) {
        var state = current;
        if (state == null) return;
        if (state.active() && state.query.phase == Query.Phase.RESULTS && browse(dialog).isPresent()) {
            state.focus = state.field.isFocused();
            state.cursor = state.field.getCursorPosition();
            state.query.result();
            state.screen = null;
            state.field = null;
        } else current = null;
    }

    static Optional<ClickEvent.Custom> browse(Dialog dialog) {
        if (!(dialog instanceof DialogListDialog list) || list.dialogs().size() != 0
                || !list.common().inputs().isEmpty()) return Optional.empty();
        var callbacks = new HashSet<ClickEvent.Custom>();
        for (var row : list.common().body()) {
            if (!(row instanceof PlainMessage text)) continue;
            text.contents().visitWithoutResult((style, span) -> {
                if (AuctionText.decoration(style) && span.startsWith("\ue00b")
                        && style.getHoverEvent() instanceof HoverEvent.ShowText hover
                        && hover.value().getString().startsWith("ꜱᴇᴀʀᴄʜ ᴀɴᴅ ꜰɪʟᴛᴇʀ\nFind items or sellers by name,")
                        && style.getClickEvent() instanceof ClickEvent.Custom custom
                        && custom.id().toString().equals("paper:click_callback") && custom.payload().isPresent())
                    callbacks.add(custom);
                return Optional.empty();
            }, Style.EMPTY);
        }
        return callbacks.size() == 1 ? Optional.of(callbacks.iterator().next()) : Optional.empty();
    }

    static Optional<ClickEvent.Custom> search(Dialog dialog, String query) {
        if (!(dialog instanceof ConfirmationDialog form)
                || !AuctionText.readable(form.common().title()).strip().equals("Search the Auction House")
                || !form.yesButton().button().label().getString().equals("Search")
                || !(form.yesButton().action().orElse(null) instanceof CustomAll action)
                || !action.id().toString().equals("paper:dialog_click_callback")) return Optional.empty();
        var inputs = form.common().inputs();
        if (inputs.size() != 3 || !inputs.get(0).key().equals("query")
                || !(inputs.get(0).control() instanceof TextInput text) || query.length() > text.maxLength()
                || !inputs.get(1).key().equals("type") || !(inputs.get(1).control() instanceof SingleOptionInput type)
                || !inputs.get(2).key().equals("levels") || !(inputs.get(2).control() instanceof SingleOptionInput levels))
            return Optional.empty();
        var category = type.initial().orElse(null);
        var level = levels.initial().orElse(null);
        if (category == null || level == null) return Optional.empty();
        var values = Map.of("query", ValueGetter.of(query), "type", ValueGetter.of(category.id()),
                "levels", ValueGetter.of(level.id()));
        return action.createAction(values).filter(ClickEvent.Custom.class::isInstance).map(ClickEvent.Custom.class::cast);
    }
}
