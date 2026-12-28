package dev.jeremydevv.exilesplus.auction;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

public record AuctionCanvas(List<Entry> tabs, List<Entry> controls, List<Entry> entries,
                            List<Entry> pagination, Component page, Component heading, Component note,
                            List<Entry> actions, Optional<Review> review) {
    public record Review(Component price, Component balance, Component after, Component balanceLabel,
                         Component afterLabel) {}

    public record Entry(Component title, Component detail, Component price, ClickEvent click, HoverEvent hover,
                        boolean active, List<ClickEvent> alternateSurfaces) {
        public Entry(Component title, Component detail, Component price, ClickEvent click, HoverEvent hover,
                     boolean active) {
            this(title, detail, price, click, hover, active, List.of());
        }

        public Entry(Component title, Component detail, Component price, ClickEvent click, HoverEvent hover) {
            this(title, detail, price, click, hover, false);
        }
    }

    private static final Pattern ROW_FONT = Pattern.compile("dialog_text/([ns])(\\d{1,4})");
    private static final Pattern PAGE = Pattern.compile("\\d+\\s*/\\s*\\d+");

    private static String label(HoverEvent hover) {
        if (!(hover instanceof HoverEvent.ShowText tooltip)) return "";
        return AuctionText.display(tooltip.value().getString().lines().findFirst().orElse(""));
    }

    public static Optional<AuctionCanvas> decode(Component source) {
        var decoder = new Decoder();
        source.visitWithoutResult((style, text) -> {
            decoder.accept(style, text);
            return Optional.empty();
        }, Style.EMPTY);
        return decoder.finish();
    }

    private static final class Decoder {
        final List<Entry> tabs = new ArrayList<>();
        final List<Entry> controls = new ArrayList<>();
        final List<Entry> entries = new ArrayList<>();
        final List<Entry> pagination = new ArrayList<>();
        final List<Entry> buttons = new ArrayList<>();
        final Set<ClickEvent> actions = new HashSet<>();
        Component page = Component.empty();
        Component heading = Component.empty();
        final MutableComponent note = Component.empty();
        final MutableComponent reviewPrice = Component.empty();
        final MutableComponent balance = Component.empty();
        final MutableComponent after = Component.empty();
        Component balanceLabel = Component.empty();
        Component afterLabel = Component.empty();
        MutableComponent title = Component.empty();
        MutableComponent detail = Component.empty();
        MutableComponent price = Component.empty();
        boolean canvas;
        boolean active;
        boolean inventory;
        boolean manage;
        boolean purchase;
        boolean confirmation;
        int offset = -1;

        void accept(Style style, String text) {
            if (text.isEmpty()) return;
            if (style.getClickEvent() != null && actions.contains(style.getClickEvent())) return;
            // The pack draws four atlas sprites over each inventory target. Their
            // replacement characters are not visible text or additional rows.
            if (text.equals("\ufffc") && style.getClickEvent() == null) return;
            if (AuctionText.decoration(style)) {
                canvas = true;
                if (text.charAt(0) == 0xe001 || text.charAt(0) == 0xe004) {
                    flush();
                    active = text.charAt(0) == 0xe001;
                }
                if (style.getClickEvent() != null || style.getHoverEvent() != null) {
                    surface(text.charAt(0), style);
                }
                return;
            }
            if (style.getFont() instanceof FontDescription.Resource font && font.id().getNamespace().equals("minebounds")) {
                String path = font.id().getPath();
                if (path.equals("bp_space")) return;
                var match = ROW_FONT.matcher(path);
                if (match.matches()) {
                    int row = Integer.parseInt(match.group(2));
                    var part = Component.literal(text.replace("\ue0ff", "")).setStyle(style.withFont(FontDescription.DEFAULT));
                    if (purchase && (row == 84 || row == 102 || row == 120)) {
                        reviewAmount(row, part);
                        return;
                    }
                    if (match.group(1).equals("s")) {
                        detail.append(part);
                    // Browse rows repeat every 18 pixels. Price, name and seller
                    // are painted in that order, with the name three pixels higher.
                    } else if (!inventory && !confirmation && row >= 66 && (row - 66) % 18 == 0
                            && (text.codePoints().anyMatch(Character::isDigit) || !price.getSiblings().isEmpty())) {
                        if (offset != -1) flush();
                        price.append(part);
                    } else {
                        if (offset != row) flush();
                        offset = row;
                        if (confirmation && !title.getSiblings().isEmpty()) title.append(" ");
                        title.append(part);
                    }
                    if (style.getClickEvent() != null) surface(0, style);
                    return;
                }
            }
            if (!AuctionText.display(text).isBlank() || style.getClickEvent() != null) {
                title.append(Component.literal(text).setStyle(style));
                if (style.getClickEvent() != null) surface(0, style);
            }
        }

        void reviewAmount(int row, Component part) {
            if (row == 84) {
                if (!AuctionText.display(part).equalsIgnoreCase("Price")) reviewPrice.append(part);
            } else if (row == 102) {
                if (balanceLabel.getString().isBlank()) balanceLabel = part;
                else balance.append(part);
            } else {
                if (afterLabel.getString().isBlank()) afterLabel = part;
                else after.append(part);
            }
        }

        void surface(int glyph, Style style) {
            var click = style.getClickEvent();
            var hover = style.getHoverEvent();
            if (click != null && !actions.add(click)) return;
            if (glyph == 0xe007) {
                addTab(click, hover);
            } else if (hover instanceof HoverEvent.ShowItem item) {
                if (offset == 48) flush();
                if (click == null && title.getSiblings().isEmpty() && !entries.isEmpty()
                        && item.equals(entries.getLast().hover())) {
                    return;
                }
                if (AuctionText.display(title).isBlank()) {
                    var template = item.item();
                    var name = template.components().get(DataComponentMap.EMPTY, DataComponents.CUSTOM_NAME);
                    if (name == null) name = template.components().get(DataComponentMap.EMPTY, DataComponents.ITEM_NAME);
                    title = name == null ? Component.translatable(template.item().value().getDescriptionId()) : name.copy();
                }
                entries.add(new Entry(title, detail, price, click, hover));
            } else if (inventory && click == null && glyph >= 0xe016 && glyph <= 0xe032
                    && hover instanceof HoverEvent.ShowText tooltip) {
                if (offset == 48) flush();
                var lines = tooltip.value().getString().lines().toList();
                if (!lines.isEmpty()) {
                    entries.add(new Entry(Component.literal(lines.getFirst()),
                            Component.literal(String.join("\n", lines.subList(1, lines.size()))), price, click, hover));
                }
            } else {
                String hint = label(hover);
                Component name = AuctionText.display(title).isBlank() ? Component.literal(hint) : title;
                var target = (hint.toUpperCase(Locale.ROOT).endsWith(" PAGE") || AuctionNavigation.numbered(hint))
                        ? pagination : controls;
                if (confirmation && offset > 48) target = buttons;
                if ((glyph == 0xe00c || glyph == 0xe00d) && click != null && !controls.isEmpty()
                        && hint.equalsIgnoreCase("SEARCH AND FILTER")
                        && hint.equalsIgnoreCase(label(controls.getLast().hover()))) {
                    // These regions open the same search form. Keep the server's
                    // individual callbacks without exposing three search buttons.
                    var search = controls.removeLast();
                    var surfaces = new ArrayList<>(search.alternateSurfaces());
                    surfaces.add(click);
                    controls.add(new Entry(search.title(), search.detail(), search.price(), search.click(),
                            search.hover(), search.active(), List.copyOf(surfaces)));
                } else {
                    if (name.getString().isBlank() && click != null) name = Component.literal("Action");
                    if (!name.getString().isBlank()) target.add(new Entry(name, detail, price, click, hover));
                }
            }
            reset();
        }

        void addTab(ClickEvent click, HoverEvent hover) {
            String name = AuctionText.display(title).toUpperCase(Locale.ROOT);
            if (name.isBlank()) {
                title = Component.literal(label(hover));
                name = title.getString().toUpperCase(Locale.ROOT);
            }
            tabs.add(new Entry(title, detail, price, click, hover, active));
            inventory |= active && name.equals("SELL");
            manage |= active && name.startsWith("MY LISTINGS");
        }

        void flush() {
            if (AuctionText.display(title).isBlank()) return;
            if (PAGE.matcher(title.getString().strip()).matches()) {
                page = title;
            } else if (offset == 31) {
                addTab(null, null);
            } else if (offset == 48) {
                heading = title;
                String label = AuctionText.display(heading).toLowerCase(Locale.ROOT);
                purchase = label.equals("confirm purchase");
                confirmation = label.startsWith("confirm ") || label.startsWith("cancel listing");
            } else if (inventory || manage || confirmation) {
                if (!note.getSiblings().isEmpty()) note.append("\n");
                note.append(title);
            } else {
                entries.add(new Entry(title, detail, price, null, null));
            }
            reset();
        }

        void reset() {
            title = Component.empty();
            detail = Component.empty();
            price = Component.empty();
            offset = -1;
        }

        Optional<AuctionCanvas> finish() {
            flush();
            if (!canvas || tabs.isEmpty() && controls.isEmpty() && entries.isEmpty()) return Optional.empty();
            Optional<Review> review = Optional.empty();
            if (purchase) {
                review = Optional.of(new Review(reviewPrice, balance, after, balanceLabel, afterLabel));
                if (entries.size() == 1) {
                    var item = entries.getFirst();
                    entries.set(0, new Entry(item.title(), item.detail(), reviewPrice, item.click(), item.hover()));
                }
            }
            return Optional.of(new AuctionCanvas(List.copyOf(tabs), List.copyOf(controls), List.copyOf(entries),
                    List.copyOf(pagination), page, heading, note, List.copyOf(buttons), review));
        }
    }
}
