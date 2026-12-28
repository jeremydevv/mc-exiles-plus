package dev.jeremydevv.exilesplus.auction;

import dev.jeremydevv.exilesplus.guide.MenuArt;
import java.lang.ref.WeakReference;
import java.util.Comparator;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.dialog.Input;
import net.minecraft.server.dialog.input.TextInput;

/** Client-thread cache of item and seller suggestions from listings already shown to this player. */
final class AuctionSuggestions {
    static final int LIMIT = 256;
    private static final Pattern SELLER = Pattern.compile("(?i)^by\\s+([a-z0-9_]{1,16})(?:\\s|$)");
    private static final Pattern SEARCH = Pattern.compile(
            "(?:search|query|keyword|item name|seller name|seller)(?: (?:for )?(?:an? )?(?:items?|sellers?|term|query|name))?");
    private static final Index INDEX = new Index();

    private AuctionSuggestions() {}

    static void observe(AuctionCanvas canvas) {
        INDEX.observe(Minecraft.getInstance().getConnection(), canvas);
    }

    static String completion(String query, int maxLength) {
        if (query.isBlank()) return "";
        var found = INDEX.matches(Minecraft.getInstance().getConnection(), query, maxLength);
        return found.isEmpty() || !found.getFirst().regionMatches(true, 0, query, 0, query.length())
                ? "" : found.getFirst();
    }

    static boolean searchField(Input input, TextInput text) {
        if (text.multiline().isPresent()) return false;
        String key = normalize(input.key());
        String label = normalize(AuctionText.readable(text.label()));
        if (key.contains("price") || label.contains("price") || key.contains("amount") || label.contains("amount"))
            return false;
        return SEARCH.matcher(key).matches() || SEARCH.matcher(label).matches();
    }

    private static String normalize(String value) {
        return value.toLowerCase(Locale.ROOT).replaceAll("[_ .:-]+", " ").strip();
    }

    record Suggestion(String label, ItemStack stack, boolean seller) {}

    static final class Index {
        private WeakReference<Object> owner = new WeakReference<>(null);
        private final LinkedHashMap<String, Suggestion> terms = new LinkedHashMap<>();
        private String lastQuery;
        private int lastLength;
        private List<String> lastMatches = List.of();

        private LinkedHashMap<String, Suggestion> terms(Object connection) {
            if (connection == null || owner.get() != connection) {
                terms.clear();
                lastQuery = null;
                lastMatches = List.of();
                owner = new WeakReference<>(connection);
            }
            return terms;
        }

        void observe(Object connection, AuctionCanvas canvas) {
            terms(connection);
            if (connection == null) return;
            lastQuery = null;
            for (var entry : canvas.entries()) {
                String title = AuctionText.readable(entry.title());
                if (entry.hover() instanceof HoverEvent.ShowItem item) {
                    add(title, item.item().create(), false);
                } else {
                    add(title, ItemStack.EMPTY, false);
                }
                var seller = SELLER.matcher(AuctionText.readable(entry.detail()).replace("\ue0ff", "").strip());
                if (seller.find()) add(seller.group(1), ItemStack.EMPTY, true);
            }
        }

        private void add(String value, ItemStack stack, boolean seller) {
            String term = value.strip();
            if (term.isEmpty() || term.length() > 96 || term.codePoints().anyMatch(cp ->
                    Character.isISOControl(cp) || Character.getType(cp) == Character.PRIVATE_USE)) return;
            String key = term.toLowerCase(Locale.ROOT);
            var existing = terms.get(key);
            // A seller sharing a name with an item should not hide its real model.
            if (stack.isEmpty() && existing != null && !existing.stack().isEmpty()) return;
            terms.putLast(key, new Suggestion(term, stack, seller));
            if (terms.size() > LIMIT) terms.pollFirstEntry();
        }

        Suggestion suggestion(Object connection, String label) {
            return terms(connection).get(label.toLowerCase(Locale.ROOT));
        }

        List<String> matches(Object connection, String query, int maxLength) {
            // The dropdown and inline completion are drawn every frame. Only rescan after an input or listing change.
            if (terms(connection).isEmpty()) return List.of();
            if (maxLength == lastLength && query.equals(lastQuery)) return lastMatches;
            String prefix = query.strip().toLowerCase(Locale.ROOT);
            lastQuery = query;
            lastLength = maxLength;
            lastMatches = terms.reversed().entrySet().stream()
                    .filter(entry -> entry.getKey().contains(prefix) && !entry.getKey().equals(prefix))
                    .sorted(Comparator.comparing(entry -> !entry.getKey().startsWith(prefix)))
                    .map(entry -> entry.getValue().label())
                    .filter(term -> term.length() <= maxLength)
                    .limit(5).toList();
            return lastMatches;
        }
    }

    /** Use the observed stack, including its model and count, in search results. */
    private static void drawSuggestion(GuiGraphicsExtractor g, String label, int x, int y, int width, int color) {
        var client = Minecraft.getInstance();
        var suggestion = INDEX.suggestion(client.getConnection(), label);
        int textX = x + 5;
        if (suggestion != null && width >= 40) {
            if (!suggestion.stack().isEmpty()) {
                g.item(suggestion.stack(), x + 3, y);
                g.itemDecorations(client.font, suggestion.stack(), x + 3, y);
                textX = x + 23;
            } else if (suggestion.seller()) {
                // Sellers have no skin data in listing text. Use a neutral head and shoulders.
                g.fill(x + 8, y + 2, x + 14, y + 8, MenuArt.SILVER);
                g.fill(x + 6, y + 10, x + 16, y + 14, MenuArt.SILVER);
                textX = x + 23;
            }
        }
        int available = x + width - textX - 5;
        if (available < client.font.width("…")) return;
        if (client.font.width(label) > available)
            label = client.font.plainSubstrByWidth(label, available - client.font.width("…")) + "…";
        g.text(client.font, label, textX, y + 4, color, false);
    }

    /** Drawn after the scroll pane so it neither changes its layout nor steals text focus. */
    static final class Popup {
        record Bounds(int left, int top, int width, int count) {
            int row(double x, double y) {
                if (x < left || x >= left + width || y < top || y >= top + count * ROW_HEIGHT) return -1;
                return (int) (y - top) / ROW_HEIGHT;
            }
        }

        static Bounds bounds(int x, int y, int fieldWidth, int fieldHeight, int guiWidth, int guiHeight, int options) {
            int bottom = y + fieldHeight;
            if (options == 0 || y < 0 || bottom > guiHeight || guiWidth < 20) return null;
            int below = (guiHeight - bottom - 3) / ROW_HEIGHT;
            int above = (y - 3) / ROW_HEIGHT;
            boolean upwards = below < options && above > below;
            int count = Math.min(options, upwards ? above : below);
            if (count <= 0) return null;
            int width = Math.min(fieldWidth, guiWidth - 4);
            if (width < 16) return null;
            int left = Math.clamp(x, 2, guiWidth - width - 2);
            int top = upwards ? y - count * ROW_HEIGHT - 1 : bottom + 1;
            return new Bounds(left, top, width, count);
        }

        private static final int ROW_HEIGHT = 16;
        private String query = "";
        private boolean dismissed;
        private int selected;
        private Bounds drawn;
        private List<String> visible = List.of();

        // A page refresh rebuilds the widget tree. Carry only the dismissal, never stale hit boxes.
        void inheritDismissal(Popup previous) {
            query = previous.query;
            dismissed = previous.dismissed;
        }

        boolean permits(String value) {
            if (!query.equals(value)) {
                query = value;
                selected = 0;
                dismissed = false;
            }
            return !dismissed && !value.isBlank();
        }

        void dismiss(String value) {
            query = value;
            dismissed = true;
            visible = List.of();
            drawn = null;
        }

        void reopen() { dismissed = false; }

        private List<String> choices(EditBox field) {
            if (field == null || !field.active || !field.isFocused() || !permits(field.getValue())) return List.of();
            return INDEX.matches(Minecraft.getInstance().getConnection(), field.getValue(), maxLength);
        }

        private int maxLength = 32;
        void maxLength(int length) { maxLength = length; }

        private Bounds position(GuiGraphicsExtractor g, EditBox field, int options) {
            if (field == null || options == 0) return null;
            return bounds(field.getX(), field.getY(), field.getWidth(), field.getHeight(),
                    g.guiWidth(), g.guiHeight(), options);
        }

        boolean covers(GuiGraphicsExtractor g, EditBox field) {
            var bounds = position(g, field, choices(field).size());
            return bounds != null && bounds.row(g.mouseX(), g.mouseY()) >= 0;
        }

        void render(GuiGraphicsExtractor g, EditBox field) {
            visible = List.of();
            var matches = choices(field);
            drawn = position(g, field, matches.size());
            if (drawn == null) return;
            int left = drawn.left(), top = drawn.top(), width = drawn.width(), count = drawn.count();
            visible = matches.subList(0, count);
            selected = Math.min(selected, count - 1);
            g.nextStratum();
            g.fill(left, top, left + width, top + count * ROW_HEIGHT, MenuArt.PANEL | 0xff000000);
            for (int i = 0; i < count; i++) {
                int y = top + i * ROW_HEIGHT;
                boolean hovered = drawn.row(g.mouseX(), g.mouseY()) == i;
                int color = i == selected ? MenuArt.HOT : hovered ? MenuArt.ROW : MenuArt.PANEL;
                g.fill(left + 1, y, left + width - 1, y + ROW_HEIGHT, color);
                drawSuggestion(g, visible.get(i), left, y, width, i == selected ? MenuArt.MINT : MenuArt.WHITE);
            }
            g.outline(left, top, width, count * ROW_HEIGHT, MenuArt.EDGE);
        }

        boolean keyPressed(EditBox field, KeyEvent event) {
            if (event.modifiers() != 0 || choices(field).isEmpty()) return false;
            if (dismissKey(event.key())) {
                dismiss(field.getValue());
                field.setSuggestion(null);
                return true;
            }
            if (visible.isEmpty()) return false;
            switch (event.key()) {
                case InputConstants.KEY_UP -> selected = Math.floorMod(selected - 1, visible.size());
                case InputConstants.KEY_DOWN -> selected = (selected + 1) % visible.size();
                case InputConstants.KEY_TAB -> accept(field, selected);
                default -> { return false; }
            }
            return true;
        }

        static boolean dismissKey(int key) {
            return key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER || key == InputConstants.KEY_ESCAPE;
        }

        boolean mouseClicked(EditBox field, MouseButtonEvent event) {
            if (drawn == null || visible.isEmpty()) return false;
            int index = drawn.row(event.x(), event.y());
            if (index < 0 || choices(field).isEmpty()) return false;
            if (event.isLeftMouse()) accept(field, index);
            return true;
        }

        private void accept(EditBox field, int index) {
            var matches = choices(field);
            if (index >= matches.size() || !matches.get(index).equals(visible.get(index))) return;
            field.setValue(matches.get(index));
            field.moveCursorToEnd(false);
            dismiss(field.getValue());
            field.setSuggestion(null);
        }
    }
}
