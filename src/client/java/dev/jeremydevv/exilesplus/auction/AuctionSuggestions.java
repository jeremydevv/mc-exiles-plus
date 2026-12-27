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
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dialog.Input;
import net.minecraft.server.dialog.input.TextInput;

/** Client-thread cache of plain search terms from listings already shown to this player. */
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

    static void attach(LinearLayout body, Input input, LayoutElement element, int width) {
        if (!(input.control() instanceof TextInput text) || !searchField(input, text)) return;
        if (INDEX.terms(Minecraft.getInstance().getConnection()).isEmpty()) return;
        element.visitWidgets(widget -> {
            if (widget instanceof EditBox field) {
                var row = LinearLayout.horizontal().spacing(3);
                int cell = (width - 3) / 2;
                row.addChild(new Choice(field, text.maxLength(), cell, 0));
                row.addChild(new Choice(field, text.maxLength(), cell, 1));
                body.addChild(row);
            }
        });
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

    static final class Index {
        private WeakReference<Object> owner = new WeakReference<>(null);
        private final LinkedHashMap<String, String> terms = new LinkedHashMap<>();
        private String lastQuery;
        private int lastLength;
        private List<String> lastMatches = List.of();

        private LinkedHashMap<String, String> terms(Object connection) {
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
                add(AuctionText.readable(entry.title()));
                var seller = SELLER.matcher(AuctionText.readable(entry.detail()).replace("\ue0ff", "").strip());
                if (seller.find()) add(seller.group(1));
            }
        }

        private void add(String value) {
            String term = value.strip();
            if (term.isEmpty() || term.length() > 96 || term.codePoints().anyMatch(cp ->
                    Character.isISOControl(cp) || Character.getType(cp) == Character.PRIVATE_USE)) return;
            terms.putLast(term.toLowerCase(Locale.ROOT), term);
            if (terms.size() > LIMIT) terms.pollFirstEntry();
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
                    .map(java.util.Map.Entry::getValue)
                    .filter(term -> term.length() <= maxLength)
                    .limit(5).toList();
            return lastMatches;
        }
    }

    /** Drawn after the scroll pane so it neither changes its layout nor steals text focus. */
    static final class Popup {
        private static final int ROW_HEIGHT = 16;
        private String query = "";
        private boolean dismissed;
        private int selected;
        private int left, top, width;
        private List<String> visible = List.of();

        private List<String> choices(EditBox field) {
            if (field == null || !field.active || !field.isFocused()) return List.of();
            String value = field.getValue();
            if (!query.equals(value)) {
                query = value;
                selected = 0;
                dismissed = false;
            }
            if (dismissed || value.isBlank()) return List.of();
            return INDEX.matches(Minecraft.getInstance().getConnection(), value, 32);
        }

        void render(GuiGraphicsExtractor g, EditBox field) {
            visible = List.of();
            var matches = choices(field);
            if (matches.isEmpty()) return;
            int bottom = field.getY() + field.getHeight();
            int below = (g.guiHeight() - bottom - 3) / ROW_HEIGHT;
            int above = (field.getY() - 3) / ROW_HEIGHT;
            boolean upwards = below < matches.size() && above > below;
            int count = Math.min(matches.size(), upwards ? above : below);
            if (count <= 0 || field.getY() < 0 || bottom > g.guiHeight()) return;
            visible = matches.subList(0, count);
            selected = Math.min(selected, count - 1);
            width = Math.min(field.getWidth(), g.guiWidth() - 4);
            left = Math.clamp(field.getX(), 2, g.guiWidth() - width - 2);
            top = upwards ? field.getY() - count * ROW_HEIGHT - 1 : bottom + 1;
            var font = Minecraft.getInstance().font;
            g.nextStratum();
            g.fill(left, top, left + width, top + count * ROW_HEIGHT, MenuArt.PANEL | 0xff000000);
            for (int i = 0; i < count; i++) {
                int y = top + i * ROW_HEIGHT;
                boolean hovered = row(g.mouseX(), g.mouseY()) == i;
                int color = i == selected ? MenuArt.HOT : hovered ? MenuArt.ROW : MenuArt.PANEL;
                g.fill(left + 1, y, left + width - 1, y + ROW_HEIGHT, color);
                String text = visible.get(i);
                if (font.width(text) > width - 12)
                    text = font.plainSubstrByWidth(text, width - 12 - font.width("…")) + "…";
                g.text(font, text, left + 6, y + 4, i == selected ? MenuArt.MINT : MenuArt.WHITE, false);
            }
            g.outline(left, top, width, count * ROW_HEIGHT, MenuArt.EDGE);
        }

        private int row(double x, double y) {
            if (x < left || x >= left + width || y < top || y >= top + visible.size() * ROW_HEIGHT) return -1;
            return (int) (y - top) / ROW_HEIGHT;
        }

        boolean keyPressed(EditBox field, KeyEvent event) {
            if (event.modifiers() != 0 || choices(field).isEmpty() || visible.isEmpty()) return false;
            switch (event.key()) {
                case InputConstants.KEY_UP -> selected = Math.floorMod(selected - 1, visible.size());
                case InputConstants.KEY_DOWN -> selected = (selected + 1) % visible.size();
                case InputConstants.KEY_TAB -> accept(field, selected);
                case InputConstants.KEY_ESCAPE -> dismissed = true;
                default -> { return false; }
            }
            return true;
        }

        boolean mouseClicked(EditBox field, MouseButtonEvent event) {
            int index = row(event.x(), event.y());
            if (index < 0 || choices(field).isEmpty()) return false;
            if (event.button() == 0) accept(field, index);
            return true;
        }

        private void accept(EditBox field, int index) {
            var matches = choices(field);
            if (index >= matches.size() || !matches.get(index).equals(visible.get(index))) return;
            field.setValue(matches.get(index));
            field.moveCursorToEnd(false);
            query = field.getValue();
            dismissed = true;
            visible = List.of();
        }
    }

    // Keep native responder, focus traversal and command binding intact. Only an explicit
    // activation changes the value. Recompute on demand as the server can update the index.
    private static final class Choice extends Button {
        private final EditBox field;
        private final int maxLength;
        private final int position;

        Choice(EditBox field, int maxLength, int width, int position) {
            super(0, 0, width, 17, Component.empty(), ignored -> {}, DEFAULT_NARRATION);
            this.field = field;
            this.maxLength = maxLength;
            this.position = position;
            refresh();
        }

        private void refresh() {
            var matches = INDEX.matches(Minecraft.getInstance().getConnection(), field.getValue(), maxLength);
            active = position < matches.size() && field.active;
            String value = active ? matches.get(position) : "";
            if (!value.equals(getMessage().getString())) {
                setMessage(Component.literal(value));
                setTooltip(active ? Tooltip.create(getMessage()) : null);
            }
        }

        @Override public void onPress(net.minecraft.client.input.InputWithModifiers input) {
            String displayed = getMessage().getString();
            refresh();
            if (active && displayed.equals(getMessage().getString())) field.setValue(displayed);
        }

        @Override protected void extractContents(GuiGraphicsExtractor graphics) {
            refresh();
            if (!active) return;
            int x = getX(), y = getY();
            var font = Minecraft.getInstance().font;
            graphics.fill(x, y, x + getWidth(), y + getHeight(), isHighlighted() ? 0xff43534e : 0xff303d39);
            String value = getMessage().getString();
            String label = font.width(value) <= getWidth() - 10 ? value
                    : font.plainSubstrByWidth(value, getWidth() - 10 - font.width("…")) + "…";
            graphics.text(font, label, x + 5, y + 4, 0xffa6cebb, false);
        }
    }
}
