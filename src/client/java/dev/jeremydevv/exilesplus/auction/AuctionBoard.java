package dev.jeremydevv.exilesplus.auction;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.Optional;
import dev.jeremydevv.exilesplus.guide.MenuArt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.FrameLayout;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.world.item.ItemStack;

/** Reflows a resource-pack auction page using the server's text, item models and click events. */
final class AuctionBoard {
    static final int GEM_COLOR = 0xffa42bbf;
    private static final Identifier GEM = Identifier.fromNamespaceAndPath("minebounds",
            "textures/gui/normal/leaderboards/lbicon_gems.png");
    private static final Pattern CAPACITY = Pattern.compile("(\\d+)\\s*(?:/|of)\\s*(\\d+)", Pattern.CASE_INSENSITIVE);

    static void add(AuctionScreen screen, LinearLayout body, AuctionCanvas canvas, int width) {
        var font = screen.getFont();
        var gems = new Gems();
        var controls = canvas.controls().stream().filter(entry -> !close(entry)).toList();
        var field = screen.searchField();
        boolean reviewMode = canvas.review().isPresent();
        boolean inlineBack = reviewMode && !canvas.tabs().isEmpty() && controls.size() == 1 && width >= 244;
        if (inlineBack) {
            var bar = LinearLayout.horizontal().spacing(3);
            int backWidth = 43;
            addControls(screen, bar, canvas.tabs(), width - backWidth - 3, AuctionButton.Kind.TAB, 3);
            bar.addChild(control(screen, controls.getFirst(), backWidth, AuctionButton.Kind.TAB));
            body.addChild(bar);
        } else {
            strip(screen, body, canvas.tabs(), width, AuctionButton.Kind.TAB);
        }
        if (field.isPresent() && controls.stream().anyMatch(AuctionBoard::search)) {
            var toolbar = LinearLayout.horizontal().spacing(4);
            int fieldWidth = width / 2;
            var search = field.get();
            search.setWidth(fieldWidth);
            toolbar.addChild(search);
            var filters = controls.stream().filter(AuctionBoard::search).findFirst().orElseThrow();
            var buttons = controls.stream().filter(entry -> !search(entry) || entry == filters).toList();
            if (width >= 250 && buttons.size() == 2) {
                int available = width - fieldWidth - 8;
                int first = Math.clamp(font.width(controlLabel(buttons.getFirst())) + 14, 48, available - 48);
                toolbar.addChild(control(screen, buttons.getFirst(), first, AuctionButton.Kind.CONTROL));
                toolbar.addChild(control(screen, buttons.getLast(), available - first, AuctionButton.Kind.CONTROL));
                body.addChild(toolbar);
            } else {
                search.setWidth(width);
                body.addChild(toolbar);
                strip(screen, body, buttons, width, AuctionButton.Kind.CONTROL);
            }
        } else if (!inlineBack) {
            strip(screen, body, controls, width, AuctionButton.Kind.CONTROL);
        }
        String heading = AuctionText.display(canvas.heading());
        if (!heading.isBlank() && (canvas.review().isPresent() || canvas.entries().isEmpty()))
            body.addChild(new StringWidget(Component.literal(heading).withColor(MenuArt.GOLD), font));
        boolean compact = screen.height <= 245 && (canvas.entries().size() >= 5 || reviewMode);
        if (!canvas.entries().isEmpty()) {
            if (AuctionView.grid(canvas)) {
                int columns = Math.clamp((width + 4) / 120, 1, 3);
                int cell = (width - 4 * (columns - 1)) / columns;
                var cards = new GridLayout().columnSpacing(4).rowSpacing(compact ? 2 : 4);
                for (int i = 0; i < canvas.entries().size(); i++) {
                    var listing = new Listing(screen, canvas.entries().get(i), cell, false, compact, true, gems);
                    cards.addChild(listing, i / columns, i % columns);
                }
                body.addChild(cards);
            } else {
                var rows = LinearLayout.vertical().spacing(compact ? 1 : 2);
                for (var entry : canvas.entries()) {
                    rows.addChild(new Listing(screen, entry, width, reviewMode, compact, false, gems));
                }
                body.addChild(rows);
            }
        }
        canvas.review().ifPresent(review -> {
            var amounts = LinearLayout.vertical();
            balance(amounts, font, width, Component.literal("Price"), review.price(), gems, GEM_COLOR);
            balance(amounts, font, width, review.balanceLabel(), review.balance(), gems, GEM_COLOR);
            String after = AuctionText.display(review.after());
            int afterColor = after.startsWith("-") || after.startsWith("−") ? MenuArt.CORAL : GEM_COLOR;
            balance(amounts, font, width, review.afterLabel(), review.after(), gems, afterColor);
            body.addChild(amounts);
        });
        String note = AuctionText.display(canvas.note());
        if (!note.isBlank())
            body.addChild(new net.minecraft.client.gui.components.MultiLineTextWidget(
                    Component.literal(note).withColor(MenuArt.MUTED), font).setMaxWidth(width));
        strip(screen, body, canvas.actions(), width, AuctionButton.Kind.PRIMARY);
    }

    private static void balance(LinearLayout body, Font font, int width, Component label, Component amount,
                                Gems gems, int color) {
        var row = new FrameLayout(width, 12);
        row.addChild(new StringWidget(Component.literal(AuctionText.display(label)).withColor(MenuArt.SILVER), font),
                s -> s.alignHorizontallyLeft().alignVerticallyMiddle().paddingLeft(7));
        String value = AuctionText.display(amount);
        row.addChild(new StringWidget(Component.literal(value), font) {
            @Override public void extractWidgetRenderState(GuiGraphicsExtractor g) {
                gems.draw(g, font, value, getX() + getWidth(), getY() + getHeight() / 2, color);
            }
        }, s -> s.alignHorizontallyRight().alignVerticallyMiddle().paddingRight(8));
        body.addChild(row);
    }

    private static void strip(AuctionScreen screen, LinearLayout body, List<AuctionCanvas.Entry> entries,
                              int width, AuctionButton.Kind kind) {
        if (entries.isEmpty()) return;
        int columns = Math.max(1, width / 65);
        for (int i = 0; i < entries.size(); i += columns) {
            var row = LinearLayout.horizontal().spacing(3);
            addControls(screen, row, entries.subList(i, Math.min(i + columns, entries.size())), width, kind, 3);
            body.addChild(row);
        }
    }

    private static void addControls(AuctionScreen screen, LinearLayout row, List<AuctionCanvas.Entry> entries,
                                    int width, AuctionButton.Kind kind, int gap) {
        int available = width - gap * (entries.size() - 1);
        for (int i = 0; i < entries.size(); i++) {
            int cell = available / (entries.size() - i);
            row.addChild(control(screen, entries.get(i), cell, kind));
            available -= cell;
        }
    }

    static boolean close(AuctionCanvas.Entry entry) {
        return AuctionText.display(entry.title()).equalsIgnoreCase("close");
    }

    static boolean search(AuctionCanvas.Entry entry) {
        if (entry.hover() instanceof HoverEvent.ShowText hint) {
            String heading = AuctionText.display(hint.value().getString().lines().findFirst().orElse(""));
            if (heading.equalsIgnoreCase("Search and Filter")) return true;
        }
        return AuctionText.display(entry.title()).toLowerCase(Locale.ROOT).startsWith("search");
    }

    static Component controlLabel(AuctionCanvas.Entry entry) {
        String text = AuctionText.display(entry.title()).strip();
        if (text.isBlank() && entry.hover() instanceof HoverEvent.ShowText hover)
            text = AuctionText.display(hover.value()).strip();
        text = text.lines().findFirst().orElse("");
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.startsWith("my listings")) {
            String count = "";
            if (entry.hover() instanceof HoverEvent.ShowText tip) {
                var matcher = CAPACITY.matcher(AuctionText.display(tip.value()));
                if (matcher.find()) count = " " + matcher.group(1) + "/" + matcher.group(2);
            }
            return Component.literal("My listings" + count);
        }
        if (search(entry)) return Component.literal("Filters");
        if (lower.equals("x") && entry.hover() instanceof HoverEvent.ShowText) return Component.literal("Clear");
        if (List.of("cheapest", "priciest", "newest", "oldest", "most expensive").contains(lower))
            lower += " first";
        if (lower.isEmpty()) return Component.empty();
        return Component.literal(Character.toUpperCase(lower.charAt(0)) + lower.substring(1));
    }

    static AuctionButton control(AuctionScreen screen, AuctionCanvas.Entry entry, int width, AuctionButton.Kind kind) {
        var label = controlLabel(entry);
        var tip = entry.hover() instanceof HoverEvent.ShowText text ? Optional.of(text.value()) : Optional.<Component>empty();
        var b = new AuctionButton(screen.getFont(), new CommonButtonData(label, tip, width), width, kind,
                () -> { if (entry.click() != null) screen.runAction(Optional.of(entry.click())); });
        b.select(entry.active());
        b.active = entry.click() != null;
        return b;
    }

    private static final class Listing extends Button {
        private final Font font;
        private final ItemStack stack;
        private final String name, detail, price;
        private final boolean card;
        private final Gems gems;

        Listing(AuctionScreen screen, AuctionCanvas.Entry entry, int width, boolean review, boolean compact, boolean card, Gems gems) {
            super(0, 0, width, card ? (compact ? 39 : 54) : entry.detail().getString().isBlank() && !(entry.hover() instanceof HoverEvent.ShowItem)
                            ? 19 : compact ? 23 : 26,
                    Component.literal(String.join(" ", entry.title().getString(), entry.detail().getString(),
                            entry.price().getString()).strip()), b -> {
                        if (entry.click() != null) screen.runAction(Optional.of(entry.click()));
                    }, DEFAULT_NARRATION);
            this.font = screen.getFont();
            this.card = card;
            this.gems = gems;
            stack = entry.hover() instanceof HoverEvent.ShowItem item ? item.item().create() : ItemStack.EMPTY;
            String label = AuctionText.display(entry.title());
            name = label.isEmpty() && !stack.isEmpty() ? stack.getHoverName().getString() : label;
            detail = AuctionText.display(entry.detail());
            price = review ? "" : AuctionText.display(entry.price());
            active = entry.click() != null;
            if (entry.hover() instanceof HoverEvent.ShowText text) setTooltip(Tooltip.create(text.value()));
        }

        @Override protected void extractContents(GuiGraphicsExtractor g) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            boolean hot = active && isHighlighted();
            g.fill(x, y, x + w, y + h, hot ? MenuArt.HOT : MenuArt.ROW);
            if (hot) g.fill(x, y, x + 2, y + h, MenuArt.GOLD);
            if (card) {
                extractCard(g, x, y, w);
                return;
            }
            int textX = x + 7;
            if (!stack.isEmpty()) {
                int iconY = y + (h - 16) / 2;
                icon(g, x, iconY);
                textX = x + 31;
            }
            int right = x + w - 8;
            int titleY = y + h / 2 - (detail.isEmpty() ? 4 : 9);
            if (!price.isEmpty()) {
                right = price(g, right, titleY + 4);
            }
            g.text(font, fit(name, right - textX), textX, titleY, MenuArt.WHITE, true);
            if (!detail.isEmpty())
                g.text(font, fit(detail, x + w - 8 - textX), textX, y + h / 2 + 1, MenuArt.MUTED, false);
        }

        private void extractCard(GuiGraphicsExtractor g, int x, int y, int width) {
            if (getHeight() == 39) {
                if (!stack.isEmpty()) icon(g, x, y + 4);
                int textX = stack.isEmpty() ? x + 7 : x + 31;
                g.text(font, fit(name, x + width - 7 - textX), textX, y + 4, MenuArt.WHITE, true);
                if (!price.isEmpty()) price(g, x + width - 7, y + 18);
                g.text(font, fit(detail, width - 14), x + 7, y + 27, MenuArt.MUTED, false);
                return;
            }
            if (!stack.isEmpty()) icon(g, x, y + 6);
            if (!price.isEmpty()) price(g, x + width - 7, y + 14);
            g.text(font, fit(name, width - 14), x + 7, y + 29, MenuArt.WHITE, true);
            g.text(font, fit(detail, width - 14), x + 7, y + 40, MenuArt.MUTED, false);
        }

        private void icon(GuiGraphicsExtractor g, int x, int y) {
            g.fill(x + 5, y - 2, x + 25, y + 18, MenuArt.DARK);
            g.item(stack, x + 7, y);
            g.itemDecorations(font, stack, x + 7, y);
            if (isHighlighted()) g.setTooltipForNextFrame(font, stack, g.mouseX(), g.mouseY());
        }

        private int price(GuiGraphicsExtractor g, int right, int cy) {
            return gems.draw(g, font, price, right, cy, GEM_COLOR);
        }

        private String fit(String value, int width) {
            if (width <= 0) return "";
            if (font.width(value) <= width) return value;
            return font.plainSubstrByWidth(value, Math.max(0, width - font.width("…"))) + "…";
        }
    }

    /** Resolve the pack image once per layout, never in a render loop. */
    static final class Gems {
        private final boolean texture = Minecraft.getInstance().getResourceManager().getResource(GEM).isPresent();

        int draw(GuiGraphicsExtractor g, Font font, String amount, int right, int cy, int color) {
            if (amount.isBlank()) return right;
            int px = right - font.width(amount);
            if (texture) {
                g.blit(GuiPipeline.TEXTURED, GEM, px - 15, cy - 6, 0, 0, 12, 12, 32, 32, 32, 32);
            } else {
                int x = px - 9;
                g.fill(x - 2, cy - 4, x + 2, cy + 4, 0xff9a67dc);
                g.fill(x - 3, cy - 3, x + 3, cy + 3, 0xffb77cf4);
                g.fill(x - 4, cy - 2, x + 4, cy + 2, 0xffce9cff);
                g.fill(x - 2, cy - 2, x, cy, 0xfff2e3ff);
                g.fill(x + 1, cy, x + 3, cy + 2, 0xffa16ade);
            }
            g.text(font, amount, px, cy - 4, color, true);
            return px - 18;
        }
    }
}
