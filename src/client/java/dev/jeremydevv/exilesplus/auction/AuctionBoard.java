package dev.jeremydevv.exilesplus.auction;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import dev.jeremydevv.exilesplus.guide.MenuArt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.FrameLayout;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.Identifier;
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
        if (AuctionSale.add(screen, body, canvas, width, gems)) return;
        toolbar(screen, body, canvas, width);
        boolean reviewMode = canvas.review().isPresent();
        String heading = AuctionText.display(canvas.heading());
        if (!heading.isBlank() && (canvas.review().isPresent() || canvas.entries().isEmpty()))
            body.addChild(new StringWidget(Component.literal(heading).withColor(MenuArt.GOLD), font));
        if (AuctionView.eligible(canvas)) {
            addListings(screen, body, canvas, width, screen.height - 120, gems);
        } else if (!canvas.entries().isEmpty()) {
            var rows = LinearLayout.vertical().spacing(1);
            for (var entry : canvas.entries()) {
                int height = entry.detail().getString().isBlank() && !(entry.hover() instanceof HoverEvent.ShowItem)
                        ? 19 : screen.height <= 245 && reviewMode ? 23 : 26;
                rows.addChild(new Listing(screen, entry, width, height, reviewMode, false, false, gems));
            }
            body.addChild(rows);
        }
        canvas.review().ifPresent(review -> {
            var amounts = LinearLayout.vertical();
            balance(amounts, font, width, Component.literal("Price"), review.price(), gems, GEM_COLOR);
            if (!AuctionText.display(review.balance()).isBlank()) {
                balance(amounts, font, width, review.balanceLabel(), review.balance(), gems, GEM_COLOR);
            } else {
                var reading = dev.jeremydevv.exilesplus.GuideClient.gemBalance();
                if (reading != null && reading.fresh() && !reading.display().startsWith("Last: ")) {
                    String value = (reading.exact() ? "" : "≈") + reading.display();
                    balance(amounts, font, width, Component.literal("Observed gems"), Component.literal(value), gems, GEM_COLOR);
                }
            }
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

    static void toolbar(AuctionScreen screen, LinearLayout body, AuctionCanvas canvas, int width) {
        var controls = canvas.controls().stream().filter(entry -> !close(entry)).toList();
        boolean inlineBack = canvas.review().isPresent() && !canvas.tabs().isEmpty() && controls.size() == 1 && width >= 244;
        if (inlineBack) {
            var bar = LinearLayout.horizontal().spacing(3);
            int backWidth = 43;
            addControls(screen, bar, canvas.tabs(), width - backWidth - 3, AuctionButton.Kind.TAB, 3);
            bar.addChild(control(screen, controls.getFirst(), backWidth, AuctionButton.Kind.TAB));
            body.addChild(bar);
            return;
        }
        strip(screen, body, canvas.tabs(), width, AuctionButton.Kind.TAB);
        var field = screen.searchField();
        if (field.isEmpty() || controls.stream().noneMatch(AuctionBoard::search)) {
            strip(screen, body, controls, width, AuctionButton.Kind.CONTROL);
            return;
        }
        var filters = controls.stream().filter(AuctionBoard::search).findFirst().orElseThrow();
        var buttons = new ArrayList<AuctionCanvas.Entry>();
        for (var entry : controls) {
            if (search(entry)) continue;
            if (controlLabel(entry).getString().equals("Clear")) buttons.addFirst(entry);
            else buttons.add(entry);
        }
        buttons.add(filters);
        var bar = LinearLayout.horizontal().spacing(4);
        int total = 0;
        for (var entry : buttons) total += toolbarWidth(screen.getFont(), entry) + 4;
        if (width - total < 100) {
            bar.addChild(searchBox(field.get(), width));
            body.addChild(bar);
            strip(screen, body, buttons, width, AuctionButton.Kind.CONTROL);
            return;
        }
        bar.addChild(searchBox(field.get(), width - total));
        for (var entry : buttons)
            bar.addChild(control(screen, entry, toolbarWidth(screen.getFont(), entry), AuctionButton.Kind.CONTROL));
        body.addChild(bar);
    }

    private static int toolbarWidth(Font font, AuctionCanvas.Entry entry) {
        String name = controlLabel(entry).getString();
        if (sort(name) || name.equals("Clear")) return 22;
        return Math.max(49, font.width(name) + 16);
    }

    private static boolean sort(String name) {
        return name.endsWith(" first") || name.startsWith("Sort:");
    }

    private static FrameLayout searchBox(EditBox field, int width) {
        var frame = new FrameLayout(width, 20);
        field.setBordered(false);
        field.setWidth(width - 25);
        field.setHeight(14);
        field.setTextColor(MenuArt.WHITE);
        frame.addChild(new StringWidget(0, 0, width, 20, Component.empty(), Minecraft.getInstance().font) {
            @Override public int getWidth() { return width; }
            @Override public boolean isMouseOver(double x, double y) { return false; }
            @Override public void extractWidgetRenderState(GuiGraphicsExtractor g) {
                int x = getX(), y = getY();
                int color = field.isFocused() ? MenuArt.GOLD : MenuArt.MUTED;
                g.fill(x, y, x + width, y + 20, MenuArt.DARK);
                g.outline(x, y, width, 20, field.isFocused() ? color : MenuArt.EDGE);
                g.outline(x + 6, y + 5, 7, 7, color);
                for (int i = 0; i < 4; i++) g.fill(x + 12 + i, y + 11 + i, x + 14 + i, y + 13 + i, color);
            }
        });
        frame.addChild(field, settings -> settings.alignHorizontallyLeft().alignVerticallyTop()
                .paddingLeft(20).paddingTop(6));
        return frame;
    }

    static void addListings(AuctionScreen screen, LinearLayout body, AuctionCanvas canvas, int width, int availableHeight) {
        addListings(screen, body, canvas, width, availableHeight, new Gems());
    }

    private static void addListings(AuctionScreen screen, LinearLayout body, AuctionCanvas canvas, int width,
                                    int availableHeight, Gems gems) {
        if (canvas.entries().isEmpty()) return;
        boolean grid = AuctionView.grid(canvas);
        int count = canvas.entries().size();
        if (canvas.tabs().stream().anyMatch(tab -> tab.active() && AuctionText.display(tab.title()).equalsIgnoreCase("Browse")))
            count = AuctionLayout.browseCapacity(count, AuctionText.display(canvas.page()));
        var size = AuctionLayout.fit(width, availableHeight, count, grid);
        var results = new GridLayout().columnSpacing(AuctionLayout.COLUMN_GAP).rowSpacing(size.gap());
        for (int i = 0; i < canvas.entries().size(); i++) {
            var listing = new Listing(screen, canvas.entries().get(i), size.cellWidth(), size.cellHeight(),
                    false, grid, true, gems);
            results.addChild(listing, i / size.columns(), i % size.columns());
        }
        body.addChild(results);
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

    static void strip(AuctionScreen screen, LinearLayout body, List<AuctionCanvas.Entry> entries,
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
        if ((lower.equals("x") || lower.startsWith("clear ")) && entry.hover() instanceof HoverEvent.ShowText)
            return Component.literal("Clear");
        if (lower.startsWith("sort: ")) lower = lower.substring("sort: ".length());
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
        if (kind == AuctionButton.Kind.CONTROL && sort(label.getString())) b.sortIcon();
        if (kind == AuctionButton.Kind.CONTROL && label.getString().equals("Clear")) b.clearIcon();
        b.select(entry.active());
        b.active = entry.click() != null;
        return b;
    }

    /** Prepare the local item tooltip once per hover, retaining vanilla images and styles. */
    static final class ItemPreview {
        private List<Component> lines;

        void show(GuiGraphicsExtractor graphics, Font font, ItemStack stack, boolean highlighted,
                  String detail, String price) {
            if (highlighted && lines == null) {
                lines = new ArrayList<>(Screen.getTooltipFromItem(Minecraft.getInstance(), stack));
                if (!detail.isBlank()) lines.add(Component.literal(detail).withColor(MenuArt.MUTED));
                if (!price.isBlank()) lines.add(Component.literal(price).withColor(MenuArt.GOLD));
            }
            show(graphics, font, stack, highlighted);
        }

        void show(GuiGraphicsExtractor graphics, Font font, ItemStack stack, boolean highlighted) {
            if (!highlighted) {
                lines = null;
                return;
            }
            if (lines == null) lines = Screen.getTooltipFromItem(Minecraft.getInstance(), stack);
            graphics.setTooltipForNextFrame(font, lines, stack.getTooltipImage(), graphics.mouseX(),
                    graphics.mouseY(), stack.get(DataComponents.TOOLTIP_STYLE));
        }
    }

    private static final class Listing extends Button {
        private final Font font;
        private final ItemStack stack;
        private final ItemPreview preview = new ItemPreview();
        private final String name, detail, price;
        private final boolean card;
        private final Gems gems;

        Listing(AuctionScreen screen, AuctionCanvas.Entry entry, int width, int height, boolean review,
                boolean card, boolean browse, Gems gems) {
            super(0, 0, width, height,
                    Component.literal(String.join(" ", entry.title().getString(), entry.detail().getString(),
                            entry.price().getString()).strip()), b -> {
                        if (browse) screen.selectListing(entry);
                        else if (entry.click() != null) screen.runAction(Optional.of(entry.click()));
                    }, DEFAULT_NARRATION);
            this.font = screen.getFont();
            this.card = card;
            this.gems = gems;
            stack = entry.hover() instanceof HoverEvent.ShowItem item ? item.item().create() : ItemStack.EMPTY;
            String label = AuctionText.display(entry.title());
            name = label.isEmpty() && !stack.isEmpty() ? stack.getHoverName().getString() : label;
            detail = AuctionText.display(entry.detail());
            price = review ? "" : AuctionText.display(entry.price());
            active = entry.click() != null || browse && entry.hover() instanceof HoverEvent.ShowItem;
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
            if (getHeight() < 49) {
                if (!stack.isEmpty()) icon(g, x, y + 4);
                int textX = stack.isEmpty() ? x + 7 : x + 31;
                g.text(font, fit(name, x + width - 7 - textX), textX, y + 4, MenuArt.WHITE, true);
                if (!price.isEmpty()) price(g, x + width - 7, y + 18);
                g.text(font, fit(detail, width - 14), x + 7, y + 27, MenuArt.MUTED, false);
                return;
            }
            int top = y + (getHeight() - 50) / 2;
            if (!stack.isEmpty()) icon(g, x, top + 4);
            if (!price.isEmpty()) price(g, x + width - 7, top + 12);
            g.text(font, fit(name, width - 14), x + 7, top + 27, MenuArt.WHITE, true);
            g.text(font, fit(detail, width - 14), x + 7, top + 38, MenuArt.MUTED, false);
        }

        private void icon(GuiGraphicsExtractor g, int x, int y) {
            g.fill(x + 5, y - 2, x + 25, y + 18, MenuArt.DARK);
            g.item(stack, x + 7, y);
            g.itemDecorations(font, stack, x + 7, y);
            preview.show(g, font, stack, isHighlighted());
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
